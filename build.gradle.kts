plugins {
    id("com.android.application") version "9.5.3" apply false
    // 声明 Compose 插件后，AGP 的内置 Kotlin 会自动对齐到这个 Kotlin 版本
    id("org.jetbrains.kotlin.plugin.compose") version "2.5.0" apply false
}
