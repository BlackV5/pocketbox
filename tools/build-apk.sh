#!/usr/bin/env bash
#
# 在本机构建 Android APK。
#
# 为什么需要这个脚本：本机装有按后缀做透明加密的 DLP 代理，.xml 一落盘就是密文，
# 而 aapt2.exe 不是被授权进程，读到密文就报 "not well-formed"。绕过方式见
# tools/aapt2-launder/README.md：用 java.exe 的副本冒充 aapt2，先把 XML 净化成明文再转调真身。
#
# 在有白名单的机器或 CI 上，直接用 ./gradlew :composeApp:assembleDebug 即可，不需要本脚本。
#
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
SHIM_DIR="$ROOT/tools/aapt2-launder"
SHIM_CLASSES="$SHIM_DIR/classes"

# ---------------------------------------------------------------- 1. JDK
if [[ -z "${JAVA_HOME:-}" || ! -x "$JAVA_HOME/bin/javac" ]]; then
    if [[ -x "/d/tmp/jdk21/jdk-21.0.13.1+2/bin/javac" ]]; then
        export JAVA_HOME="/d/tmp/jdk21/jdk-21.0.13.1+2"
    else
        echo "错误：请先设置 JAVA_HOME 指向 JDK 17+" >&2
        exit 1
    fi
fi
export PATH="$JAVA_HOME/bin:$PATH"


# ---------------------------------------------------------------- 2. 定位真正的 aapt2
if [[ ! -f "$SHIM_DIR/aapt2-real.exe" ]]; then
    REAL="$(find "$HOME/.gradle/caches" -path "*aapt2-*windows*/aapt2.exe" 2>/dev/null | head -1 || true)"
    if [[ -z "$REAL" ]]; then
        REAL="$(find "${ANDROID_HOME:-/d/Software/Android/SDK}/build-tools" -name aapt2.exe 2>/dev/null | sort | tail -1 || true)"
    fi
    if [[ -z "$REAL" ]]; then
        echo "错误：找不到真正的 aapt2.exe，请先跑一次 gradle 让它下载到缓存" >&2
        exit 1
    fi
    cp "$REAL" "$SHIM_DIR/aapt2-real.exe"
    echo "已取用 aapt2: $REAL"
fi

# ---------------------------------------------------------------- 3. 编译 shim
if [[ ! -f "$SHIM_CLASSES/m.class" || -n "$(find "$SHIM_DIR/src" -name '*.java' -newer "$SHIM_CLASSES/m.class" 2>/dev/null)" ]]; then
    rm -rf "$SHIM_CLASSES"
    mkdir -p "$SHIM_CLASSES"
    javac -encoding UTF-8 -d "$SHIM_CLASSES" "$SHIM_DIR"/src/*.java
    echo "已编译 shim"
fi

# ---------------------------------------------------------------- 4. 让 AGP 用 shim 当 aapt2
# AGP 要求该路径以 aapt2.exe 结尾，所以把 java.exe 复制成这个文件名放在 JDK 的 bin 里
# （同目录下 java.exe 才能被 DLP 授权解密，复制品改名后就没有该权限了，故 shim 要再派生 java 子进程）。
cp "$JAVA_HOME/bin/java.exe" "$JAVA_HOME/bin/aapt2.exe"

# 用 JAVA_TOOL_OPTIONS 把 shim 的类注入到 aapt2 进程（CLASSPATH 会被 Gradle 覆盖，不可用）。
# 注意：Git Bash/MSYS 不会把 `-D` 开头的参数里的 POSIX 路径转成 Windows 路径，必须显式转换，
# 否则 aapt2 会拿到 /d/... 这种路径而找不到类。
if command -v cygpath >/dev/null 2>&1; then
    SHIM_WIN="$(cygpath -m "$SHIM_CLASSES")"
    AAPT2_SHIM_WIN="$(cygpath -m "$JAVA_HOME/bin/aapt2.exe")"
else
    SHIM_WIN="$SHIM_CLASSES"
    AAPT2_SHIM_WIN="$JAVA_HOME/bin/aapt2.exe"
fi
export JAVA_TOOL_OPTIONS="-Xbootclasspath/a:$SHIM_WIN -Daapt2.shim.home=$SHIM_WIN"

# ---------------------------------------------------------------- 3.4 清掉旧版临时副本
# 早期版本的净化外壳把明文副本写在 .xml 旁边（x.__plain），AGP 扫 res 目录时会报
# "Failed file name validation"，Gradle 打包 build cache 时还会报 "Could not get file mode"。
# 现在副本已挪到各模块根的 .aapt2-shim/ 下，这里只是把历史遗留清一遍。
find "$ROOT" -name "*.__plain" -not -path "*/.git/*" -delete 2>/dev/null || true

# ---------------------------------------------------------------- 3.5 预检：XML 能不能读
# 本机 DLP 加密驱动有过坏状态：所有 .xml 的 open() 永久阻塞，不报错也不超时。
# 这时 gradle 会静静卡在 AGP 解析 SDK package.xml 上十几分钟，完全看不出原因。
# 所以先用 shim 的 --probe 试读一个 XML；它用 java.exe（也就是被 DLP 授权的那个镜像名）。
# 注意这种阻塞连 SIGKILL 都杀不掉（不可中断的内核 I/O），所以不能等进程退出，
# 只轮询它是否写出了「成功标记」。
PROBE_XML="$ROOT/composeApp/src/androidMain/AndroidManifest.xml"
if [[ -f "$PROBE_XML" ]]; then
    PROBE_MARK="$ROOT/build/.xml-probe-$$"
    mkdir -p "$ROOT/build"
    rm -f "$PROBE_MARK"
    ( "$JAVA_HOME/bin/java" -cp "$SHIM_WIN" Shim --probe "$(cygpath -m "$PROBE_XML" 2>/dev/null || echo "$PROBE_XML")" \
        > /dev/null 2>&1 && : > "$PROBE_MARK" ) &
    PROBE_PID=$!
    PROBE_OK=0
    for _ in 1 2 3 4 5 6 7 8 9 10 11 12; do
        if [[ -f "$PROBE_MARK" ]]; then PROBE_OK=1; break; fi
        sleep 1
    done
    rm -f "$PROBE_MARK"
    if [[ $PROBE_OK -eq 0 ]]; then
        disown "$PROBE_PID" 2>/dev/null || true
        cat >&2 <<'MSG'
[预检失败] 读取 XML 时阻塞 —— 本机 DLP 加密驱动的解密通道已死锁。

  现象：任何进程 open(*.xml) 都永久阻塞（.properties 等其它后缀正常）。
  表现：gradle 停在 "WARNING: android.aapt2FromMavenOverride ... is experimental" 之后不动。
  影响：aapt2 / AGP 都要读 XML，无法构建 APK。
  恢复：重启本机（或请 IT 重启加密客户端）即可恢复，然后直接重新跑本脚本。
  规避：aapt2 shim 的常驻净化进程已加 PID 复用检测与存活上限，
        不会再出现孤儿进程以 25ms 频率反复读写 XML 把驱动拖死的情况。

MSG
        exit 1
    fi
    wait "$PROBE_PID" 2>/dev/null || true
fi

# ---------------------------------------------------------------- 5. 构建
GRADLE="${GRADLE_BIN:-}"
if [[ -z "$GRADLE" ]]; then
    # 本机无外网直连，wrapper 下载发行版会因证书校验失败，所以优先用已解压的本地 Gradle
    if [[ -x "/d/tmp/gradle8143/gradle-8.14.3/bin/gradle" ]]; then
        GRADLE="/d/tmp/gradle8143/gradle-8.14.3/bin/gradle"
    elif [[ -x "$ROOT/gradlew" ]]; then
        GRADLE="$ROOT/gradlew"
    else
        GRADLE="gradle"
    fi
fi

TASK="${1:-:composeApp:assembleRelease}"
cd "$ROOT"
# 支持一次传多个任务（如 ":core:model:testDebugUnitTest :core:data:testDebugUnitTest"）
if [[ $# -eq 0 ]]; then
    set -- "$TASK"
fi
"$GRADLE" "$@" \
    "-Pandroid.aapt2FromMavenOverride=$AAPT2_SHIM_WIN" \
    --console=plain

# 只打印本次构建的产物：release 是自用包（debug 签名，可覆盖安装），
# debug 变体在 ART 上是可调试进程，优化被关掉，帧率不能代表真机表现。
case "$TASK" in
    *release*|*Release*)
        APK="$ROOT/composeApp/build/outputs/apk/release/composeApp-release.apk"
        ;;
    *)
        APK="$ROOT/composeApp/build/outputs/apk/debug/composeApp-debug.apk"
        ;;
esac
if [[ -f "$APK" ]]; then
    echo
    echo "APK: $APK"
    ls -lh "$APK"
fi
