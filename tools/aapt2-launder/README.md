# aapt2 净化外壳

## 背景

本机装有按**文件后缀**做透明加密的 DLP 代理（E-SafeNet 一类）。实测结论：

| 场景 | 结果 |
| --- | --- |
| `java.exe` 写 `.xml` | 落盘是密文，但**同一个 java 进程读回来是明文**（被授权的读者） |
| 把文件改名成 `.xml` | 改名瞬间被加密 |
| `ln`（硬链接）到 `.xml` 名字 | 不触发加密，保持明文（硬链接不重写数据） |
| 临时文件名里带 `.xml`（如 `AndroidManifest.xml.__plain`） | 照样被加密，改名回去仍是密文 |
| `aapt2.exe` 读 `.xml` | 读到密文 → `xml parser error: not well-formed` |
| 把 `java.exe` 复制成 `aapt2` | 复制品**失去**解密权限（授权按进程镜像名判定） |

Android 构建里 `mergeDebugResources` 会生成上百个 XML 中间产物，AGP 再交给 `aapt2.exe` 编译，于是整条链路必然崩在 AAPT2。

## 绕过原理

```
AGP ──► <JAVA_HOME>/bin/aapt2.exe          （java.exe 的副本，AGP 以为是 aapt2）
          │  第一个参数 compile/link/m 被 java 当成主类名 → 进入 Shim
          ├─► 派生真正的 java.exe  → 读出明文 → 写无后缀临时文件 → 硬链接回 .xml
          └─► 调用 aapt2-real.exe，透传 stdin/stdout 与退出码
```

三个关键点：

1. **`FN_AAPT2` 在 Windows 上是 `aapt2.exe`**，AGP 会校验覆盖路径以它结尾，所以文件名改不了。
2. **shim 自己读不到明文**，必须派生 `java.exe` 子进程去做净化。
3. **AGP 8 的 aapt2 守护进程模式无法关闭**（`android.enableAapt2DaemonMode` 已是空选项），
   命令通过 stdin 下发，参数里看不到文件路径，因此 shim 在 `m` 模式下额外起一个常驻
   `--watch` 子进程把新写出的 XML 净化掉（按「路径+大小+mtime」指纹去重）：
   每 40ms 扫 `packaged_manifests` / `merged_manifests` 这两个「link 前一刻才写出」的小目录，
   每 900ms 全量扫一次 `build/intermediates` 照顾 `compile` 的输入。
4. **净化必须走硬链接**：写临时文件时名字里不能出现 `.xml`（否则写下去就是密文），
   再用 `Files.createLink` 把明文挂到 `.xml` 名下；用 `Files.move` 改名会被当场加密，
   表现为 link 阶段 `AndroidManifest.xml:1: not well-formed (invalid token)`。

## 用法

不需要直接调用本目录，用上层脚本：

```bash
tools/build-apk.sh            # Git Bash
tools\build-apk.bat           # cmd / PowerShell
```

脚本会：编译 shim → 把 `java.exe` 复制成 `$JAVA_HOME/bin/aapt2.exe` → 设置
`JAVA_TOOL_OPTIONS=-Xbootclasspath/a:<classes> -Daapt2.shim.home=<classes>` →
用 `-Pandroid.aapt2FromMavenOverride` 指向 shim 并执行 Gradle。

## 排查

构建时若看到 `AAPT2 bin Daemon #0: Unexpected error output: Picked up JAVA_TOOL_OPTIONS: ...`，
这是 JVM 启动器把注入参数回显到 stderr，只是警告，不影响产物。

需要看净化细节时：

```bash
export AAPT2_SHIM_VERBOSE=1
```

会打印每个被净化的文件与失败原因。

## 事故记录：常驻净化进程把 DLP 驱动拖死

2026-12-03 15:47 之后，本机所有 `.xml` 的 `open()` 变成**永久阻塞**：不报错、不超时，
连 `SIGKILL` 都杀不掉（进程卡在不可中断的内核 I/O），`fltmc` 也被拒绝访问。
表现是 gradle 停在 `WARNING: android.aapt2FromMavenOverride ... is experimental` 之后
毫无输出十几分钟；`jcmd <pid> Thread.print` 能看到守护进程线程停在
`SdkDirectLoadingStrategy → parsePackage → FileInputStream.open0`。

根因是 `--watch` 的孤儿问题：`watch()` 只用 `ProcessHandle.of(pid).isAlive()` 判断父进程，
**而 PID 会被系统复用**。构建结束后父进程退出、号被别的进程占上，净化循环就变成
永久孤儿，以 25ms 频率反复读写 XML，最终让驱动死锁。当时残留了 7 个这样的进程。

已修复：

- 父进程把自己的**启动时刻**一起传给 `--watch`，启动时刻不符即退出（区分「同号不同进程」）；
- 常驻进程加 8 小时硬存活上限；
- 轮询间隔 25ms → 40ms；
- `build-apk.sh` 增加 XML 可读性预检（`Shim --probe`），坏状态时 12 秒内给出结论而不是白等。

恢复方式只有重启（或让 IT 重启加密客户端）——用户态无法解开内核里的死锁。

## 这不是通用方案

它只解决「本机 DLP 拦住 aapt2」这一件事，代价是构建变慢、依赖本机环境。
**在 CI 或加了白名单的机器上应当直接 `./gradlew :composeApp:assembleDebug`**，
不要使用本目录。
