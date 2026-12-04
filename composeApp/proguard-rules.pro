# ---------------------------------------------------------------------------
# R8 / 资源压缩规则
#
# 目标是「dex 只留真正被调用到的代码」。本项目的反射面很窄，只有三处：
#  1) kotlinx.serialization 的 reified 取序列化器（decodeFromString<T>）；
#  2) SQLDelight 生成的 Database 用 Class.newInstance(driver) 拿单例；
#  3) Android 框架按类名实例化 Activity。
# 其余（Compose、Miuix）都是静态调用，不需要额外规则。
# ---------------------------------------------------------------------------

# 行号对崩溃栈有用，注解与泛型签名是序列化解析所必需
-keepattributes *Annotation*, InnerClasses, Signature, EnclosingMethod
-keepattributes SourceFile, LineNumberTable
-renamesourcefileattribute SourceFile

# --- kotlinx.serialization -------------------------------------------------
# 序列化器是编译期生成的伴生对象，reified 取用时靠反射找 serializer()，
# 一旦被裁掉就会在「检查更新」「导出备份」时抛 SerializationException。
-keepclassmembers class com.pocketbox.** {
    *** Companion;
}
-keepclasseswithmembers class com.pocketbox.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.pocketbox.**$$serializer { *; }
-dontnote kotlinx.serialization.**

# --- SQLDelight -----------------------------------------------------------
# 生成的 Database 实现通过反射读 INSTANCE 字段构造，类名必须保留。
-keep class com.pocketbox.core.data.db.** { *; }
-keep class app.cash.sqldelight.** { *; }
-dontwarn app.cash.sqldelight.**

# --- 平台入口 -------------------------------------------------------------
# Activity / FileProvider 由系统按清单里的类名实例化。
-keep class com.pocketbox.app.MainActivity { *; }
-keep class * extends android.content.ContentProvider { *; }

# 备份/更新用的数据模型字段名就是 JSON 的键，混淆字段会写出错位的备份文件
-keepclassmembers class com.pocketbox.core.data.backup.** { <fields>; }
-keepclassmembers class com.pocketbox.core.data.update.** { <fields>; }

# Compose / Kotlin 元数据噪声
-dontwarn org.jetbrains.annotations.**
-dontwarn kotlinx.coroutines.**
-dontwarn kotlin.**
