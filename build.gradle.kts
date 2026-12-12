plugins {
    id("com.android.application") version "8.7.3" apply false
    id("org.jetbrains.kotlin.android") version "2.0.21" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.0.21" apply false
    // Room 的注解处理器。缺了它 Room 不会生成 XxxDatabase_Impl，
    // App 启动到 Application.onCreate 就会抛 "cannot find implementation" 直接闪退。
    // Kotlin 2.0.21 必须配对 KSP 2.0.21-<build>。
    id("com.google.devtools.ksp") version "2.0.21-1.0.28" apply false
}
