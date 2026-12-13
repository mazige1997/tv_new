@file:Suppress("DEPRECATION")

import java.io.File

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// ---------- 路径约定 ----------
// E:/new_tv/android/app -> E:/new_tv
val projectRoot = rootProject.projectDir.parentFile
val rustProjectDir = File(projectRoot, "rust")
val frontendDir = File(projectRoot, "frontend")
val rustLibName = "libtvbox_core.so"     // crate 名沿用,避免 Cargo.lock 大改
val rustAbis = listOf("arm64-v8a", "armeabi-v7a")
val rustOutDir = File(rootProject.projectDir, "build/rust")
val rustTargetDir = File(rootProject.projectDir, "build/rust-target")

// ---------- Rust 核心交叉编译 ----------
val buildRustCore by tasks.registering {
    group = "build"
    description = "cargo-ndk 交叉编译 Rust 核心到 jniLibs"
    outputs.dir(rustOutDir)
    inputs.dir(File(rustProjectDir, "core/src"))
    inputs.dir(File(rustProjectDir, "jni/src"))
    inputs.dir(File(projectRoot, "quickjs-rust/crates/quickjs/src"))
    inputs.file(File(rustProjectDir, "Cargo.toml"))
    inputs.file(File(rustProjectDir, "Cargo.lock"))

    doLast {
        val isWindows = org.gradle.internal.os.OperatingSystem.current().isWindows
        val cargoHome = System.getenv("CARGO_HOME") ?: "${System.getProperty("user.home")}/.cargo"
        val cargo = File("$cargoHome/bin", if (isWindows) "cargo.exe" else "cargo")
        if (!cargo.isFile) throw GradleException("未找到 cargo,请先安装 Rust 工具链")

        val ndkDir = try {
            val d = android.ndkDirectory
            if (d.isDirectory) d else null
        } catch (t: Throwable) { null }
            ?: throw GradleException("未找到 Android NDK(需 25.2.9519653)")

        val ndkBin = ndkDir.resolve("toolchains/llvm/prebuilt")
            .listFiles()?.firstOrNull()?.resolve("bin")
            ?: throw GradleException("Android NDK 缺少 LLVM 工具链")

        rustAbis.forEach { abi ->
            val triple = when (abi) {
                "arm64-v8a" -> "aarch64-linux-android21"
                "armeabi-v7a" -> "armv7a-linux-androideabi21"
                else -> throw GradleException("不支持的 ABI: $abi")
            }
            val target = when (abi) {
                "arm64-v8a" -> "aarch64-linux-android"
                else -> "armv7-linux-androideabi"
            }
            val clang = ndkBin.resolve("$triple-clang${if (isWindows) ".cmd" else ""}")
            val pb = ProcessBuilder(
                listOf(
                    cargo.absolutePath, "build", "--release",
                    "--target", target,
                    "--manifest-path", File(rustProjectDir, "jni/Cargo.toml").absolutePath
                )
            )
            pb.environment()["CC"] = clang.absolutePath
            pb.environment()["AR"] = ndkBin.resolve("llvm-ar${if (isWindows) ".exe" else ""}").absolutePath
            pb.environment()["CARGO_TARGET_AARCH64_LINUX_ANDROID_LINKER"] = clang.absolutePath
            pb.environment()["CARGO_TARGET_ARMV7_LINUX_ANDROIDEABI_LINKER"] = clang.absolutePath
            pb.environment()["CARGO_TARGET_DIR"] = rustTargetDir.absolutePath
            val flagsKey = "CARGO_TARGET_${target.uppercase().replace('-', '_')}_RUSTFLAGS"
            pb.environment()[flagsKey] = listOfNotNull(
                pb.environment()[flagsKey]?.takeIf { it.isNotBlank() },
                "-C link-arg=-Wl,-z,max-page-size=16384"
            ).joinToString(" ")
            pb.directory(rustProjectDir)
            pb.inheritIO()
            if (pb.start().waitFor() != 0) throw GradleException("Rust 编译失败: $abi")

            val so = File(rustTargetDir, "$target/release/$rustLibName")
            if (!so.isFile) throw GradleException("Rust 未生成 $abi/$rustLibName")
            val dest = File(rustOutDir, abi).apply { mkdirs() }
            so.copyTo(File(dest, rustLibName), overwrite = true)

            val symbols = String(File(dest, rustLibName).readBytes(), Charsets.ISO_8859_1)
            listOf(
                "Java_com_newtv_core_NativeCore_md5Hex",
                "Java_com_newtv_core_NativeCore_startServer",
                "Java_com_newtv_core_NativeCore_stopServer",
                "JNI_OnLoad",
                "Java_com_whl_quickjs_wrapper_QuickJSContext_createContext"
            ).forEach { symbol ->
                if (!symbols.contains(symbol)) throw GradleException("$abi/$rustLibName 缺少 JNI 导出 $symbol")
            }
        }
    }
}

// ---------- ReactLynx bundle ----------
val prepareLynxBundle by tasks.registering {
    group = "build"
    description = "把 frontend/dist/main.lynx.bundle 拷进 Android assets"
    val bundle = File(frontendDir, "dist/main.lynx.bundle")
    inputs.file(bundle)
    val output = File(projectDir, "src/main/assets/main.lynx.bundle")
    outputs.file(output)
    doLast {
        if (!bundle.isFile) {
            throw GradleException("缺少 ${bundle.absolutePath},请先执行 cd frontend && npm install && npm run build")
        }
        output.parentFile.mkdirs()
        bundle.copyTo(output, overwrite = true)
    }
}

tasks.matching { it.name.startsWith("merge") && it.name.endsWith("Assets") }.configureEach {
    dependsOn(prepareLynxBundle)
}
tasks.matching { it.name.contains("Release") || it.name.contains("Debug") }.configureEach {
    if (name.startsWith("merge") && name.endsWith("JniLibFolders")) dependsOn(buildRustCore)
}

android {
    namespace = "com.newtv.app"
    // :player 的 AAR 元数据要求 compileSdk>=37.2,media3 1.11.1 要求>=36。
    // API 37 起包名带小版本,AGP 9 用结构化 DSL 声明 minorApiLevel。
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }

    defaultConfig {
        // 单个 applicationId:手机和电视安装同一个 APK,UI 在运行时自适应。
        applicationId = "com.newtv.app"
        minSdk = 24                                   // :player AAR(media3 1.11.1) 要求 minSdk>=24,与旧工程一致
        targetSdk = 28
        versionCode = 1
        versionName = "0.1.0-lynx"
        ndkVersion = "25.2.9519653"
    }

    // 只按 ABI 出 32/64 位包,不再按 mobile/tv 拆包。
    // 两份 APK 共用同一份代码、同一份 Lynx bundle 和同一个 applicationId。
    flavorDimensions += listOf("abi")
    productFlavors {
        create("arm64") {
            dimension = "abi"
            ndk { abiFilters += listOf("arm64-v8a") }
        }
        create("v7a") {
            dimension = "abi"
            ndk { abiFilters += listOf("armeabi-v7a") }
        }
    }

    // 公开签名:keystore 和密码都随仓库发布,方便任何人用同一把签名覆盖安装。
    signingConfigs {
        create("release") {
            storeFile = file("keystore/newtv-release.jks")
            storePassword = "newtv123456"
            keyAlias = "newtv"
            keyPassword = "newtv123456"
        }
    }

    buildTypes {
        debug { isMinifyEnabled = false }
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("release")
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    // 禁用 release lint:避免 lintVital 任务读取 prepareLynxBundle 写入的 assets 时
    // Gradle 9 隐式依赖校验报 error(与旧工程一致)。
    lint {
        checkReleaseBuilds = false
        abortOnError = false
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    sourceSets {
        getByName("main") {
            jniLibs.srcDir(rustOutDir)
        }
    }

    packaging {
        jniLibs {
            pickFirsts += listOf("lib/*/libc++_shared.so")
        }
    }

    // 只按 ABI 命名,便于上传与分发;不再出现 mobile/tv 区分。
    applicationVariants.configureEach {
        val variant = this
        outputs.configureEach {
            (this as? com.android.build.gradle.internal.api.BaseVariantOutputImpl)?.let { impl ->
                val abi = if (variant.flavorName.contains("arm64", ignoreCase = true)) {
                    "arm64-v8a"
                } else {
                    "armeabi-v7a"
                }
                impl.outputFileName = "NewTV_${variant.buildType.name}-lynx-${abi}.apk"
            }
        }
    }
}

// KGP 2.5 / AGP 9:kotlinOptions DSL 已废弃并提升为 error,改用顶层 compilerOptions DSL。
// jvmTarget 需与上方 compileOptions 的 Java 17 对齐。
kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

// 版本仲裁:统一到 okhttp 4.9.0。
// - Lynx 核心不依赖 okhttp;
// - player 模块的 HttpUrl.parse / RequestBody.create 等 3.x 静态 API 在 4.9.0 中保留为
//   废弃兼容方法,可编译可运行;
// - wrapper-java 传递的旧版本也强制到 4.9.0,避免 3/4 混用导致 NoSuchMethodError。
configurations.all {
    resolutionStrategy.force("com.squareup.okhttp3:okhttp:4.9.0")
}

dependencies {
    // 播放器框架(DKPlayer VideoView/Exo/IJK 等),复用旧工程已验证模块
    implementation(project(":player"))

    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("androidx.core:core-ktx:1.13.1")

    // Lynx 引擎与服务(版本来自 lynxjs.org 官方 Android 集成文档)
    implementation("org.lynxsdk.lynx:lynx:4.2.0")
    implementation("org.lynxsdk.lynx:lynx-jssdk:4.2.0")
    implementation("org.lynxsdk.lynx:lynx-trace:4.2.0")
    implementation("org.lynxsdk.lynx:primjs:4.2.1")
    implementation("org.lynxsdk.lynx:lynx-service-image:4.2.0")
    implementation("org.lynxsdk.lynx:lynx-service-log:4.2.0")
    implementation("org.lynxsdk.lynx:lynx-service-http:4.2.0")

    // 内置元素(input/textarea/image 等)的 Behavior:
    // 不引入会导致 <input> 报 "No BehaviorController defined for class input",
    // 弹出配置地址面板时 UI 树插入失败、点击看起来"没反应"。
    // XElementBehaviors 由 xelement 提供,组件实现由 xelement-input 提供,
    // 再在 MainActivity 的 LynxViewBuilder 上 addBehaviors(XElementBehaviors().create())。
    implementation("org.lynxsdk.lynx:xelement:4.2.0")
    implementation("org.lynxsdk.lynx:xelement-input:4.2.0")

    implementation("com.facebook.fresco:fresco:2.3.0")
    implementation("com.facebook.fresco:animated-gif:2.3.0")
    implementation("com.facebook.fresco:animated-webp:2.3.0")
    implementation("com.facebook.fresco:webpsupport:2.3.0")
    implementation("com.squareup.okhttp3:okhttp:4.9.0")
    // 远程搜索/配置二维码:复用旧工程验证过的 zxing core(纯 Java,无 Android 依赖)。
    implementation("com.google.zxing:core:3.3.0")

    // ---- spider 爬虫引擎依赖 ----
    // QuickJS Java 包装层(AAR):Rust so 提供 com.whl.quickjs.wrapper.QuickJSContext 的 JNI 实现
    implementation("wang.harlon.quickjs:wrapper-java:2.1.0")
    implementation("com.google.code.gson:gson:2.10.1")
    implementation("com.thoughtworks.xstream:xstream:1.4.15") {
        exclude(group = "xmlpull", module = "xmlpull")
        exclude(group = "xpp3", module = "xpp3_min")
    }
    implementation("org.jsoup:jsoup:1.14.1")
}
