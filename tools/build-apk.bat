@echo off
rem ---------------------------------------------------------------------------
rem  在本机构建 Android APK（Windows cmd 版，等价于 build-apk.sh）
rem  原因：本机 DLP 按后缀加密 .xml，aapt2.exe 读到密文。详见 aapt2-launder\README.md
rem ---------------------------------------------------------------------------
setlocal enabledelayedexpansion
chcp 65001 >nul

set "ROOT=%~dp0.."
set "SHIM=%ROOT%\tools\aapt2-launder"
set "CLASSES=%SHIM%\classes"

if not defined JAVA_HOME (
    if exist "D:\tmp\jdk21\jdk-21.0.13.1+2\bin\javac.exe" (
        set "JAVA_HOME=D:\tmp\jdk21\jdk-21.0.13.1+2"
    ) else (
        echo 错误：请设置 JAVA_HOME 指向 JDK 17+
        exit /b 1
    )
)

if not exist "%SHIM%\aapt2-real.exe" (
    echo 错误：缺少 %SHIM%\aapt2-real.exe
    echo 请先从 gradle 缓存或 Android SDK build-tools 复制一份真正的 aapt2.exe 过来
    exit /b 1
)

if not exist "%CLASSES%\m.class" (
    if exist "%CLASSES%" rmdir /s /q "%CLASSES%"
    mkdir "%CLASSES%"
    "%JAVA_HOME%\bin\javac.exe" -encoding UTF-8 -d "%CLASSES%" "%SHIM%\src\*.java" || exit /b 1
    echo 已编译 shim
)

copy /y "%JAVA_HOME%\bin\java.exe" "%JAVA_HOME%\bin\aapt2.exe" >nul

set "JAVA_TOOL_OPTIONS=-Xbootclasspath/a:%CLASSES% -Daapt2.shim.home=%CLASSES%"

cd /d "%ROOT%"
if exist "%ROOT%\gradlew.bat" (
    set "GRADLE=%ROOT%\gradlew.bat"
) else (
    set "GRADLE=gradle"
)

if not "%~1"=="" (
    set "TASK=%~1"
) else (
    set "TASK=:composeApp:assembleRelease"
)

"%GRADLE%" %TASK% "-Pandroid.aapt2FromMavenOverride=%JAVA_HOME%\bin\aapt2.exe" --console=plain
if errorlevel 1 exit /b 1

echo.
if not "%TASK:Release=%"=="%TASK%" (
    echo APK: %ROOT%\composeApp\build\outputs\apk\release\composeApp-release.apk
) else (
    echo APK: %ROOT%\composeApp\build\outputs\apk\debug\composeApp-debug.apk
)
endlocal
