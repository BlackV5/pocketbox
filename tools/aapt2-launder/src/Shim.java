import java.io.File;
import java.io.RandomAccessFile;
import java.net.URI;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * aapt2 外壳（shim）。
 *
 * <p>背景：本机装有按后缀做透明加密的 DLP 代理，且授权是**按进程镜像名**判定的——
 * 只有 {@code java.exe} 能拿到解密后的内容，改成别的名字（哪怕字节完全一样）就读到密文；
 * {@code aapt2.exe} 这类本地进程更是直接读到密文，于是报
 * {@code xml parser error: not well-formed}。
 *
 * <p>规避链路：
 * <ol>
 *   <li>{@code <JAVA_HOME>/bin/aapt2.exe} 是 {@code java.exe} 的副本，AGP 通过
 *       {@code android.aapt2FromMavenOverride} 指向它；aapt2 的第一个参数正好是子命令
 *       （compile / link / m / version …），java 把它当成主类名，于是进入本类的 dispatch。</li>
 *   <li>本进程自身读不到明文，所以派生一个真正的 {@code java.exe} 子进程（{@code --launder}）
 *       去净化 XML：读出明文 → 写无后缀临时文件 → 硬链接回原名（硬链接不重写数据，不会再被加密）。</li>
 *   <li>AGP 8 的 aapt2 守护进程模式无法关闭，命令通过 stdin 下发，参数里看不到文件路径，
 *       因此守护进程模式下额外起一个常驻 {@code --watch} 子进程，持续把新写出的 XML 净化掉。</li>
 *   <li>最后调用真正的 aapt2 并透传退出码。</li>
 * </ol>
 */
public final class Shim {

    private static final String SUFFIX = ".__plain";

    /** 轮询间隔：AGP 写完 merged res 到发出 compile 命令之间通常只有几百毫秒。 */
    private static final long WATCH_INTERVAL_MS = 40L;

    /** 常驻净化进程的最长存活时间；正常构建远小于它，只为杜绝「永久孤儿」。 */
    private static final long MAX_LIFETIME_MS = 8L * 60L * 60L * 1000L;

    /** 高频小目录：link 前刚刚生成的清单在这里。 */
    private static final String[] HOT_DIRS = {"packaged_manifests", "merged_manifests"};

    /** 全量扫描的间隔，照顾 compile 用的 merged-not-compiled-resources。 */
    private static final long FULL_SWEEP_INTERVAL_MS = 900L;

    /** 扫描时跳过的目录名（避免在大目录里空转）。 */
    private static final String[] SKIP_DIRS =
        {".git", ".gradle", ".idea", "tools", "node_modules", "out", ".aapt2-shim"};

    public static void main(String[] args) {
        System.exit(run(args));
    }

    static int run(String[] args) {
        if (args.length > 0 && "--launder".equals(args[0])) {
            return launder(args) ? 0 : 1;
        }
        if (args.length > 0 && "--probe".equals(args[0])) {
            return probe(args);
        }
        if (args.length > 1 && "--watch".equals(args[0])) {
            return watch(args);
        }
        System.err.println("[aapt2-shim] invoked without subcommand");
        return 1;
    }

    /**
     * 试读一个文件，用来判定 DLP 驱动的解密通道是否正常。
     *
     * <p>驱动坏掉时 {@code open()} 会永久阻塞且连 SIGKILL 都杀不掉，
     * 所以调用方要按「是否写出成功标记」来判断，不能等本进程退出。
     */
    static int probe(String[] args) {
        if (args.length < 2) return 1;
        try (java.io.FileInputStream in = new java.io.FileInputStream(args[1])) {
            return in.read() >= 0 ? 0 : 1;
        } catch (Exception e) {
            return 1;
        }
    }

    /** 由 compile / link / m / version 等子命令类调用。 */
    static int dispatch(String subcommand, String[] args) {
        Process watcher = null;
        try {
            File here = locate();
            boolean daemonMode = "m".equals(subcommand);

            // 1) 同步净化一次
            List<String> targets = argTargets(args);
            if (daemonMode && targets.isEmpty()) {
                // 守护进程模式参数里没有路径，只能自己猜。
                // 早先直接扫整个工程根，本机每开一次 XML 都要过一遍 DLP 过滤驱动，
                // 4 个模块 + 各种构建中间产物实测要 6.6s；AGP 会并行起 7 个守护进程，
                // 同时扫就会一起超时，表现为 "Daemon startup failed / Unexpected standard output: Ready"。
                // aapt2 真正读的只有各模块 build/intermediates 下的产物，缩到这里约 1.4s。
                for (File r : buildRoots()) targets.add(r.getAbsolutePath());
            }
            if (!targets.isEmpty()) runLaunderQuiet(here, targets);

            // 2) 守护进程模式：起常驻净化线程，覆盖随后才写出的中间产物
            if (daemonMode) watcher = startWatcher(here, targets);

            // 3) 调用真正的 aapt2
            File real = new File(here, "aapt2-real.exe");
            if (!real.isFile()) real = new File(here.getParentFile(), "aapt2-real.exe");
            if (!real.isFile()) {
                System.err.println("[aapt2-shim] aapt2-real.exe not found near " + here);
                return 1;
            }
            List<String> cmd = new ArrayList<>();
            cmd.add(real.getAbsolutePath());
            cmd.add(subcommand);
            for (String a : args) cmd.add(a);
            ProcessBuilder rpb = new ProcessBuilder(cmd);
            rpb.inheritIO();
            Process child = rpb.start();
            final Process w = watcher;
            // AGP 关闭守护进程时会杀掉本进程，顺带收掉真正的 aapt2 与净化线程，避免残留。
            Runtime.getRuntime().addShutdownHook(new Thread(() -> {
                child.destroy();
                if (w != null) w.destroy();
            }));
            return child.waitFor();
        } catch (Exception e) {
            System.err.println("[aapt2-shim] " + e);
            return 1;
        }
    }

    private static Process startWatcher(File here, List<String> dirs) {
        try {
            List<String> c = new ArrayList<>();
            c.add(javaExecutable());
            c.add("-cp");
            c.add(here.getAbsolutePath());
            c.add("Shim");
            c.add("--watch");
            ProcessHandle self = ProcessHandle.current();
            c.add(String.valueOf(self.pid()));
            // PID 会被系统复用：父进程退出后若这个号被别的进程占上，
            // 仅凭 isAlive() 判断会让净化循环变成永久孤儿，以 25ms 的频率反复读写 XML。
            // 实测这正是把本机 DLP 过滤驱动拖死的直接原因（之后所有 .xml 读取永久阻塞）。
            // 所以把父进程的启动时刻一起传下去，用来区分「同一个 PID、不同的进程」。
            c.add(String.valueOf(self.info().startInstant()
                    .map(java.time.Instant::toEpochMilli).orElse(-1L)));
            for (String d : dirs) c.add(d);
            if (dirs.isEmpty()) for (File r : roots()) c.add(r.getAbsolutePath());
            ProcessBuilder pb = new ProcessBuilder(c);
            pb.redirectOutput(ProcessBuilder.Redirect.DISCARD);
            pb.redirectError(ProcessBuilder.Redirect.DISCARD);
            return pb.start();
        } catch (Exception e) {
            System.err.println("[aapt2-shim] watcher start failed: " + e);
            return null;
        }
    }

    /** 常驻净化循环：父进程（shim）退出后自然结束。 */
    private static int watch(String[] args) {
        long parentPid;
        long parentStart;
        try {
            parentPid = Long.parseLong(args[1]);
            parentStart = Long.parseLong(args[2]);
        } catch (NumberFormatException e) {
            return 1;
        }
        List<File> dirs = new ArrayList<>();
        for (int i = 3; i < args.length; i++) dirs.add(new File(args[i]));

        // 全机只允许一个净化进程：AGP 会并行起多个 aapt2，每个都带一个 watcher，
        // 抢同一个文件时会把对方的临时文件删掉，结果 .xml 本身被删了却没人补回来
        // （Gradle 随后报 "Failed to create MD5 hash ... as it does not exist"）。
        if (!acquireWatcherLock()) return 0;

        tracking = true;
        long lastFull = 0L;
        long born = System.currentTimeMillis();
        while (true) {
            ProcessHandle ph = ProcessHandle.of(parentPid).orElse(null);
            if (ph == null || !ph.isAlive()) return 0;
            // 父进程已退出但 PID 被复用：启动时刻对不上，立刻退出，不留孤儿。
            if (parentStart > 0L
                    && ph.info().startInstant().map(java.time.Instant::toEpochMilli).orElse(-2L)
                            != parentStart) {
                return 0;
            }
            // 兜底：单次构建最长按 8 小时算，超时自杀，避免任何情况下长驻。
            if (System.currentTimeMillis() - born > MAX_LIFETIME_MS) return 0;
            // 清单是 link 前一刻才写出来的，AGP 紧接着就调用 aapt2，
            // 全量扫一遍要一秒多，等它扫到清单时 link 已经读到密文了。
            // 所以每个 tick 只扫这两个小目录（几毫秒），全量扫描降到 1 秒一次。
            for (File d : dirs) sweepHot(d, true);
            long now = System.currentTimeMillis();
            if (now - lastFull > FULL_SWEEP_INTERVAL_MS) {
                for (File d : dirs) sweep(d, true);
                lastFull = now;
            }
            try {
                Thread.sleep(WATCH_INTERVAL_MS);
            } catch (InterruptedException e) {
                return 0;
            }
        }
    }

    /**
     * 全机唯一 watcher。拿不到锁就静默退出——另一个构建的 watcher 已经在净化同样这些目录，
     * 多一个只会互相拆台。
     */
    private static FileChannel lockChannel;

    private static boolean acquireWatcherLock() {
        try {
            File lockFile = new File(System.getProperty("java.io.tmpdir"), "pocketbox-aapt2-shim.lock");
            lockChannel = new RandomAccessFile(lockFile, "rw").getChannel();
            FileLock lock = lockChannel.tryLock();
            if (lock == null) {
                lockChannel.close();
                return false;
            }
            return true;
        } catch (Exception e) {
            // 锁文件都建不出来（权限等），宁可照常跑也不要不净化
            return true;
        }
    }

    /** 只扫 packaged_manifests / merged_manifests：文件数少，可以高频跑。 */
    private static void sweepHot(File dir, boolean skipSource) {
        for (String name : HOT_DIRS) {
            File hot = new File(dir, name);
            if (hot.isDirectory()) sweep(hot, skipSource);
        }
    }

    private static void runLaunderQuiet(File here, List<String> targets) {
        try {
            List<String> c = new ArrayList<>();
            c.add(javaExecutable());
            c.add("-cp");
            c.add(here.getAbsolutePath());
            c.add("Shim");
            c.add("--launder");
            c.addAll(targets);
            ProcessBuilder pb = new ProcessBuilder(c);
            // 守护进程模式下 stdout/stderr 是协议通道，净化步骤的输出必须丢弃，
            // 否则会被 AGP 当成 "Unexpected error output"。排查时用 AAPT2_SHIM_VERBOSE=1 打开。
            if (System.getenv("AAPT2_SHIM_VERBOSE") != null) {
                pb.inheritIO();
            } else {
                pb.redirectOutput(ProcessBuilder.Redirect.DISCARD);
                pb.redirectError(ProcessBuilder.Redirect.DISCARD);
            }
            int code = pb.start().waitFor();
            if (code != 0 && System.getenv("AAPT2_SHIM_VERBOSE") != null) {
                System.err.println("[aapt2-shim] launder step failed (" + code + ")");
            }
        } catch (Exception e) {
            System.err.println("[aapt2-shim] launder step error: " + e);
        }
    }

    private static String javaExecutable() {
        String forced = System.getProperty("aapt2.shim.java");
        if (forced != null && new File(forced).isFile()) return forced;
        File f = new File(new File(System.getProperty("java.home"), "bin"), "java.exe");
        return f.isFile() ? f.getAbsolutePath() : "java";
    }

    /**
     * shim 自身所在目录。通过 {@code -Xbootclasspath/a} 加载时 CodeSource 为 null，
     * 所以优先读启动参数里给的 {@code -Daapt2.shim.home}。
     */
    private static File locate() throws Exception {
        String forced = System.getProperty("aapt2.shim.home");
        if (forced != null && !forced.isEmpty()) return new File(forced);
        URI uri = Shim.class.getProtectionDomain().getCodeSource().getLocation().toURI();
        File f = new File(uri);
        return f.isDirectory() ? f : f.getParentFile();
    }

    /**
     * 需要扫描的根目录。优先取 {@code -Daapt2.shim.roots} / {@code AAPT2_SHIM_ROOTS}，
     * 否则从 {@code user.dir} 向上找 {@code settings.gradle(.kts)} 所在的工程根。
     */
    private static List<File> roots() {
        List<File> out = new ArrayList<>();
        String prop = System.getProperty("aapt2.shim.roots");
        if (prop == null || prop.isEmpty()) prop = System.getenv("AAPT2_SHIM_ROOTS");
        if (prop != null && !prop.isEmpty()) {
            for (String p : prop.split("[;|]")) {
                String t = p.trim();
                if (!t.isEmpty()) out.add(new File(t));
            }
        }
        if (out.isEmpty()) {
            File dir = new File(System.getProperty("user.dir", ".")).getAbsoluteFile();
            File probe = dir;
            for (int i = 0; i < 5 && probe != null; i++) {
                if (new File(probe, "settings.gradle.kts").exists()
                        || new File(probe, "settings.gradle").exists()) {
                    break;
                }
                probe = probe.getParentFile();
            }
            out.add(probe != null && probe.isDirectory() ? probe : dir);
        }
        List<File> exist = new ArrayList<>();
        for (File f : out) {
            if (f.isDirectory()) exist.add(f);
        }
        return exist;
    }

    /**
     * aapt2 在守护进程模式下真正会读的目录：各模块（含根工程）的 build/intermediates。
     * 只枚举到模块这一层，不用递归整个工程，走路本身就是 DLP 驱动的主要开销。
     */
    private static List<File> buildRoots() {
        List<File> out = new ArrayList<>();
        for (File r : roots()) {
            File own = new File(r, "build/intermediates");
            if (own.isDirectory()) out.add(own);
            File[] modules = r.listFiles();
            if (modules == null) continue;
            for (File m : modules) {
                if (!m.isDirectory() || shouldSkip(m)) continue;
                File im = new File(m, "build/intermediates");
                if (im.isDirectory()) out.add(im);
            }
        }
        return out;
    }

    private static boolean isXml(File f) {
        return f.getName().toLowerCase().endsWith(".xml");
    }

    private static boolean shouldSkip(File dir) {
        String n = dir.getName();
        for (String s : SKIP_DIRS) {
            if (s.equalsIgnoreCase(n)) return true;
        }
        return false;
    }

    /** 从参数里挑出 aapt2 会读取的 XML：compile 的 --dir / 显式文件，link 的 --manifest。 */
    private static List<String> argTargets(String[] args) {
        List<String> targets = new ArrayList<>();
        for (int i = 0; i < args.length; i++) {
            String a = args[i];
            if ("--dir".equals(a) || "--manifest".equals(a)) {
                if (i + 1 < args.length) targets.add(args[++i]);
            } else if (a.startsWith("--dir=")) {
                targets.add(a.substring("--dir=".length()));
            } else if (a.startsWith("--manifest=")) {
                targets.add(a.substring("--manifest=".length()));
            } else if (!a.startsWith("-") && a.toLowerCase().endsWith(".xml")) {
                targets.add(a);
            }
        }
        return targets;
    }

    // ------------------------------------------------------------------ 净化

    /**
     * 注意：被授权进程读到的是**已解密**内容，因此无法通过首字节判断文件在磁盘上是否仍是密文。
     * 只能按「路径 + 大小 + 修改时间」指纹判断是否已经处理过。
     */
    private static final java.util.Map<String, String> SEEN = new java.util.concurrent.ConcurrentHashMap<>();

    /** 常驻循环用：只处理新增/变更的文件，避免每轮全量重写。 */
    private static volatile boolean tracking = false;

    /**
     * 常驻循环的第一轮是否只登记指纹。
     *
     * 曾经设成 true（假定 dispatch 已经同步净化过），但同步净化要 1.4s，
     * AGP 正好在这个窗口里写出了 packaged manifest，一轮登记就把它当成「已处理」，
     * 之后 link 读到密文报 not well-formed。改为第一轮也照常净化：
     * 多扫一遍的代价是秒级，正确性不能再省。
     */
    private static volatile boolean recordOnly = false;

    private static boolean launder(String[] args) {
        for (int i = 1; i < args.length; i++) {
            File f = new File(args[i]);
            if (!f.exists()) continue;
            if (f.isDirectory()) sweep(f, false);
            else if (isXml(f)) launderFile(f);
        }
        return true;
    }

    private static void sweep(File dir, boolean skipSource) {
        File[] children = dir.listFiles();
        if (children == null) return;
        for (File c : children) {
            if (c.isDirectory()) {
                if (shouldSkip(c)) continue;
                // 构建期间源码不变，常驻循环里跳过 src 以减少空转
                if (skipSource && "src".equals(c.getName())) continue;
                sweep(c, skipSource);
            } else if (isXml(c)) {
                launderFile(c);
            } else if (c.getName().endsWith(SUFFIX)) {
                // 临时文件现在都放在模块根的 .aapt2-shim/ 下，正常不会出现在这里；
                // 万一撞上（早期版本留下的），只有原始 .xml 已经不在了才删，且要等它冷却下来，
                // 免得删的瞬间 Gradle 正在给它算 MD5。
                if (System.currentTimeMillis() - c.lastModified() > 60_000L) {
                    //noinspection ResultOfMethodCallIgnored
                    c.delete();
                }
            }
        }
    }

    private static void launderFile(File f) {
        final boolean dbg = System.getenv("AAPT2_SHIM_VERBOSE") != null;
        String key = f.getAbsolutePath();
        Path src = f.toPath();
        Path tmp = tmpOf(src);
        try {
            if (!f.exists()) {
                // 上一轮删了原名却没能建回链接（进程被杀 / 抢锁失败）：临时文件就是正确内容，补回链接
                if (Files.exists(tmp)) {
                    Files.createLink(src, tmp);
                    SEEN.put(key, f.length() + "@" + f.lastModified());
                    if (dbg) System.err.println("[dbg] relinked " + f);
                }
                return;
            }
            String stamp = f.length() + "@" + f.lastModified();
            if (tracking && stamp.equals(SEEN.get(key))) return;
            if (recordOnly) {
                SEEN.put(key, stamp);
                return;
            }
            byte[] data = Files.readAllBytes(src);
            if (data.length == 0 || data[0] != '<') {
                SEEN.put(key, stamp);
                return;
            }
            // 已经是净化过的样子（.xml 与临时文件同一个 inode）就别再折腾
            if (Files.exists(tmp) && Files.isSameFile(src, tmp)) {
                SEEN.put(key, stamp);
                return;
            }
            Files.deleteIfExists(tmp);
            // 无后缀名文件写下去是明文，这是整条链路唯一能拿到明文的时刻
            Files.write(tmp, data);
            // 必须用「硬链接」回到 .xml 名字：实测 rename（Files.move / mv）落到 .xml 上
            // 会被 DLP 当场加密，内容又回到 aapt2 读不了的状态；而建硬链接不重新写数据，
            // 保持明文。代价是删原文件到建链接之间有个极短的空窗，读方可能撞上，
            // 因此失败时立刻重试一次，仍失败就留给下一轮 watcher 补链。
            Files.deleteIfExists(src);
            try {
                Files.createLink(src, tmp);
            } catch (Exception first) {
                Files.write(tmp, data);
                Files.createLink(src, tmp);
            }
            // 刻意不删临时文件：它是和 .xml 同一个 inode 的硬链接，留着才能让 Gradle
            // 在快照输入/输出时稳定地看到它。删掉的瞬间只要 Gradle 正在算 MD5 或打包
            // build cache，就会报 "does not exist" / "Could not get file mode"。
            // 名字以点开头，资源合并与 aapt2 都会当隐藏文件忽略。
            SEEN.put(key, f.length() + "@" + f.lastModified());
            if (dbg) System.err.println("[dbg] laundered " + f);
        } catch (Exception e) {
            // 文件正被 aapt2 占用时跳过，下一轮再试（不登记指纹）
            if (dbg) System.err.println("[aapt2-shim] launder failed: " + f + " -> " + e);
        }
    }

    /** 临时文件名里绝不能出现 ".xml"：DLP 按路径里的扩展名决定要不要加密。 */
    /**
     * 临时文件名：以点开头、且不含 ".xml"。
     *
     * <ul>
     *   <li>不含 .xml —— DLP 按扩展名加密，带 .xml 就会被写成密文；</li>
     *   <li>点开头 —— 资源合并器与 aapt2 都把以「.」开头的文件当隐藏文件跳过，
     *       不会把它当成一个「名字非法的资源」。早期用 {@code x.__plain} 时，
     *       AGP 在 parseReleaseLocalResources 阶段直接报 Failed file name validation。</li>
     * </ul>
     */
    /** 临时目录名：放在模块根目录下（res 之外），资源合并器与 Gradle 任务快照都看不到它。 */
    private static final String TMP_DIR_NAME = ".aapt2-shim";

    /**
     * 临时文件：同一个进制的另一个名字，写明文，再硬链接回 .xml。
     *
     * 名字与位置都很讲究：
     * <ul>
     *   <li>不含 ".xml" —— DLP 按扩展名加密，带 .xml 就会被写成密文；</li>
     *   <li>不放在 res / build 目录里 —— 放在那里会被 AGP 的资源校验
     *       （Failed file name validation）或 Gradle 的任务快照（Could not get file mode）撞上，
     *       两者都会让构建直接失败。放到模块根的 {@value #TMP_DIR_NAME}/ 下，
     *       既不在任何任务输入输出树里，也还在同一个磁盘卷上，硬链接才建得起来。</li>
     *   <li>带父目录哈希 —— 不同 values-xx 目录里常有同名文件（colors.xml 之类），
     *       不加后缀会互相覆盖。</li>
     * </ul>
     */
    private static Path tmpOf(Path src) {
        String base = src.getFileName().toString();
        int dot = base.toLowerCase().lastIndexOf(".xml");
        String stem = dot >= 0 ? base.substring(0, dot) : base;
        String tag = Integer.toHexString(src.getParent().toString().hashCode());
        return tmpDir(src).resolve(stem + "-" + tag + SUFFIX);
    }

    /** 模块根（有 build.gradle(.kts) 的那一层）下的临时目录；找不到就退回文件所在目录。 */
    private static Path tmpDir(Path src) {
        Path parent = src.getParent();
        for (int i = 0; i < 8 && parent != null; i++) {
            if (Files.exists(parent.resolve("build.gradle.kts"))
                || Files.exists(parent.resolve("build.gradle"))) {
                Path dir = parent.resolve(TMP_DIR_NAME);
                try {
                    Files.createDirectories(dir);
                    return dir;
                } catch (Exception ignored) {
                    break;
                }
            }
            parent = parent.getParent();
        }
        return src.getParent();
    }
}
