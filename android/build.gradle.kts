// AGP 9 + Kotlin 2.5,与现有 E:/tv 工程保持一致(云端 Action 已验证)。
// 关闭 AGP 内置 Kotlin 与新 DSL,避免与 KGP 插件冲突。
plugins {
    id("com.android.application") version "9.4.1" apply false
    id("com.android.library") version "9.4.1" apply false
    id("org.jetbrains.kotlin.android") version "2.5.0" apply false
    // Compose Compiler 与 Kotlin 2.5.0 同版本（Kotlin 2.0 起 compose compiler 随 Kotlin 发布）。
    // 版本锚点来自 E:/tv（同工具链 AGP9/Kotlin2.5/compileSdk37.2，已验证可编译）。
    id("org.jetbrains.kotlin.plugin.compose") version "2.5.0" apply false
}

tasks.register<Delete>("clean") {
    delete(rootProject.layout.buildDirectory)
}
