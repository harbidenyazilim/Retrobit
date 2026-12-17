import java.security.MessageDigest

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

// Play release builds require the licensing key from Play Console -> Monetization setup.
// Pass it with -PbillingPublicKey=... / RETROBIT_BILLING_KEY.
val billingPublicKey = ((project.findProperty("billingPublicKey") as? String)
    ?: System.getenv("RETROBIT_BILLING_KEY").orEmpty())
    .replace("\\", "\\\\")
    .replace("\"", "\\\"")
// CD-key entry is a sideload/testing path. Play release builds hide it unless explicitly
// enabled with -PallowCdKey=true for an internal test.
val cdKeyEntryOverride = (project.findProperty("allowCdKey") as? String)?.toBooleanStrictOrNull()
val releaseStoreFile = System.getenv("RETROBIT_STORE_FILE")
val releaseStorePassword = System.getenv("RETROBIT_STORE_PASSWORD")
val releaseKeyAlias = System.getenv("RETROBIT_KEY_ALIAS")
val releaseKeyPassword = System.getenv("RETROBIT_KEY_PASSWORD")
val releaseSigningValues = listOf(
    releaseStoreFile,
    releaseStorePassword,
    releaseKeyAlias,
    releaseKeyPassword
)
val hasReleaseSigning = releaseSigningValues.all { !it.isNullOrBlank() }
if (!hasReleaseSigning && releaseSigningValues.any { !it.isNullOrBlank() }) {
    throw GradleException("Set all RETROBIT_STORE_* and RETROBIT_KEY_* signing variables together.")
}

val appVersionCode = 103
val appVersionName = "1.25.8"
// 32-bit x86 is gone from Play's device fleets; keep only 64-bit x86_64 for emulator/Chromebook
// installs. This trims the upload payload without touching what ARM devices receive.
val packagedAbis = listOf("arm64-v8a", "armeabi-v7a", "x86_64")
val supporterTestUnlock = (project.findProperty("supporterTestUnlock") as String?)?.toBoolean() ?: false
val localTestApplicationId = (project.findProperty("localTestApplicationId") as? String) ?: "com.retrobit.testapp"
require(localTestApplicationId.startsWith("com.retrobit.test") && localTestApplicationId != "com.retrobit.app")
val localTestName = when (localTestApplicationId) {
    "com.retrobit.testapp" -> "Retrobit Test"
    "com.retrobit.testfix" -> "Retrobit Test Düzeltme"
    "com.retrobit.testlab" -> "Retrobit Lab"
    else -> "Retrobit Test Yeni"
}
val releaseVariantLabel = if (supporterTestUnlock) "test-unlocked" else "store"

android {
    namespace = "com.retrobit.app"
    compileSdk = 36
    buildToolsVersion = "35.0.0"
    ndkVersion = "28.0.13004108"

    splits {
        abi {
            isEnable = true
            reset()
            include(*packagedAbis.toTypedArray())
            isUniversalApk = true
        }
    }

    androidResources {
        ignoreAssetsPatterns += listOf("!.svn", "!.git", "!.ds_store", "!*.scc", ".*",
            "<dir>_*", "!CVS", "!thumbs.db", "!picasa.ini", "!*~", "*.map")
    }

    defaultConfig {
        applicationId = "com.retrobit.app"
        minSdk = 26
        targetSdk = 36
        versionCode = appVersionCode
        versionName = appVersionName
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        resourceConfigurations += listOf("en", "tr", "es", "pt-rBR", "de", "fr", "ja", "it")
        vectorDrawables.useSupportLibrary = true
        buildConfigField("String", "BILLING_PUBLIC_KEY", "\"$billingPublicKey\"")
        // Only local or closed-track tests may opt in; production stays locked.
        buildConfigField(
            "boolean",
            "SUPPORTER_TEST_UNLOCK",
            "$supporterTestUnlock"
        )
    }

    flavorDimensions += "distribution"
    productFlavors {
        // Store build: no all-files access, folder import goes through SAF and backups
        // are written to the same visible Download/Retrobit_Backups folder via MediaStore.
        create("play") {
            dimension = "distribution"
            buildConfigField("boolean", "ALL_FILES_ACCESS", "false")
            buildConfigField("boolean", "PLAY_BILLING", "true")
            buildConfigField("boolean", "CD_KEY_ENTRY", "${cdKeyEntryOverride ?: false}")
        }
        // Direct APK build: keeps broad storage access and the in-app folder browser.
        create("sideload") {
            dimension = "distribution"
            buildConfigField("boolean", "ALL_FILES_ACCESS", "true")
            buildConfigField("boolean", "PLAY_BILLING", "false")
            buildConfigField("boolean", "CD_KEY_ENTRY", "${cdKeyEntryOverride ?: true}")
        }
    }

    sourceSets.getByName("play").java.srcDir(
        if (cdKeyEntryOverride == true) "src/cdkey/java" else "src/noCdkey/java"
    )
    sourceSets.getByName("sideload").java.srcDir("src/cdkey/java")

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = file(checkNotNull(releaseStoreFile))
                storePassword = checkNotNull(releaseStorePassword)
                keyAlias = checkNotNull(releaseKeyAlias)
                keyPassword = checkNotNull(releaseKeyPassword)
            }
        }
    }

    buildTypes {
        debug {
            // The local test application ID is set independently in androidComponents below.
            resValue("string", "app_name", localTestName)
            buildConfigField("boolean", "SUPPORTER_TEST_UNLOCK", "true")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            if (supporterTestUnlock) {
                resValue("string", "app_name", localTestName)
            }
            signingConfig = signingConfigs.findByName("release")
                ?: if (supporterTestUnlock) signingConfigs.getByName("debug") else null
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    // Only test-unlocked packages are profileable by adb; store builds stay closed.
    if (supporterTestUnlock) {
        sourceSets.getByName("play").manifest.srcFile("src/profiling/AndroidManifest.xml")
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources.excludes += setOf(
            "/META-INF/{AL2.0,LGPL2.1}",
            "META-INF/DEPENDENCIES",
            "META-INF/LICENSE*",
            "META-INF/NOTICE*"
        )
        // LibretroDroid dlopen()s cores by file path, so they must be extracted to nativeLibraryDir.
        jniLibs.useLegacyPackaging = true
    }
}

androidComponents {
    onVariants(selector().all()) { variant ->
        if (variant.buildType == "debug" || supporterTestUnlock) {
            variant.applicationId.set(localTestApplicationId)
        }
    }
}

// Test (unlocked) and store artifacts are copied into separate, explicitly named folders so an
// unlocked build can never be mistaken for a store upload.
val stagedPlayDir = layout.buildDirectory.dir("outputs/staged/play-$releaseVariantLabel")
val expectedPpssppHashes = mapOf(
    "arm64-v8a" to "896479e3aac859428726e2b2a7a2cab82d199ba0e51c7a48038bfebdba51304f",
    "armeabi-v7a" to "c2366d40299c9f657205c2122983ccf960573e0ee315254b3c32f9b66967fa15",
    "x86_64" to "4d5390e947dff933df1652454e6bcb8689ae4baae3ada80bfe47b0dcd3931a90",
)
val expectedSnesCoreHashes = mapOf(
    "arm64-v8a" to "a0b62ad2518d81601b76f1c7c2a4ff520aabff7e376d824a6462e14eda3c2aa7",
    "armeabi-v7a" to "c5eab7a642c307ca947107c2e19af1315c9b6dae8ff12d45212a9a3663231b75",
    "x86_64" to "718016147176c428ed3dace7115ce80802e09783d21849c85d821feac3c63ecb",
)
val expectedCxxRuntimeHashes = mapOf(
    "arm64-v8a" to "b17919df195f29b0a238468c04171b93cedcdffbe0d30cdc634327cf7f7889bc",
    "armeabi-v7a" to "4c8188135d5927f49a2eb5fff96714c5c5ea12e1f09ebbabe3d04aab25b0bd6a",
    "x86_64" to "d6bceb7915ddb75ec4f96f97837efd80cf6084b00ad38e2666728f6cc24a9f68",
)
val verifyPlayDistribution = tasks.register("verifyPlayDistribution") {
    group = "distribution"
    description = "Verifies bundled native provenance and blocks unresolved distribution rights."
    val bundledCores = fileTree("src/main/jniLibs")
    val bundledPspFonts = fileTree("src") { include("**/assets/**/*.pgf") }
    doLast {
        fun sha256(file: File): String = MessageDigest.getInstance("SHA-256")
            .digest(file.readBytes())
            .joinToString("") { "%02x".format(it.toInt() and 0xff) }

        val blockers = buildList {
            if (bundledCores.matching { include("**/libbsnes_mercury_performance_libretro_android.so") }.files.isNotEmpty()) {
                add("bsnes-mercury: redistribution rights for the embedded SNES audio IPL are unverified.")
            }
            val snesCoresByAbi = bundledCores.matching {
                include("**/libbsnes_mercury_performance_openipl_libretro_android.so")
            }.files.groupBy { it.parentFile.name }
            if (snesCoresByAbi.keys != expectedSnesCoreHashes.keys) {
                add("SNES: expected the verified OpenIPL core for each packaged ABI.")
            }
            for ((abi, expectedHash) in expectedSnesCoreHashes) {
                val core = snesCoresByAbi[abi]?.singleOrNull()
                if (core == null || sha256(core) != expectedHash) {
                    add("SNES: unverified core for $abi.")
                }
            }
            val ppssppCores = bundledCores.matching { include("**/libppsspp_libretro_android.so") }.files
            val coresByAbi = ppssppCores.groupBy { it.parentFile.name }
            if (coresByAbi.keys.any { it !in packagedAbis }) {
                add("PPSSPP: unexpected ABI directories: ${coresByAbi.keys.filter { it !in packagedAbis }.sorted()}")
            }
            for (abi in packagedAbis) {
                val core = coresByAbi[abi]?.singleOrNull()
                if (core == null) {
                    add("PPSSPP: expected exactly one verified core for $abi.")
                    continue
                }
                val actualHash = sha256(core)
                if (actualHash != expectedPpssppHashes[abi]) {
                    add("PPSSPP: $abi hash mismatch: expected ${expectedPpssppHashes[abi]}, found $actualHash.")
                }
            }
            val cxxRuntimes = bundledCores.matching { include("**/libc++_shared.so") }.files
            val runtimesByAbi = cxxRuntimes.groupBy { it.parentFile.name }
            if (runtimesByAbi.keys.any { it !in packagedAbis }) {
                add("libc++: unexpected ABI directories: ${runtimesByAbi.keys.filter { it !in packagedAbis }.sorted()}")
            }
            for (abi in packagedAbis) {
                val runtime = runtimesByAbi[abi]?.singleOrNull()
                if (runtime == null) {
                    add("libc++: expected exactly one NDK r28 runtime for $abi.")
                    continue
                }
                val actualHash = sha256(runtime)
                if (actualHash != expectedCxxRuntimeHashes[abi]) {
                    add("libc++: $abi hash mismatch: expected ${expectedCxxRuntimeHashes[abi]}, found $actualHash.")
                }
            }
            if (bundledPspFonts.files.isNotEmpty()) {
                add("PPSSPP: redistribution rights for the bundled PSP fonts are unverified.")
            }
        }
        if (blockers.isNotEmpty()) throw GradleException(blockers.joinToString("\n"))
    }
}

tasks.matching { it.name in setOf("packagePlayRelease", "packagePlayReleaseBundle") }.configureEach {
    dependsOn(verifyPlayDistribution)
    if (!supporterTestUnlock) dependsOn("verifyStorePackage")
}

tasks.register<Copy>("stagePlayApk") {
    group = "distribution"
    description = "Copies the Play release APK into a $releaseVariantLabel folder."
    dependsOn("assemblePlayRelease", verifyPlayDistribution)
    if (!supporterTestUnlock) dependsOn("verifyStorePackage")
    from(layout.buildDirectory.dir("outputs/apk/play/release")) { include("*.apk") }
    into(stagedPlayDir)
    rename { filename ->
        val abi = packagedAbis.firstOrNull { it in filename }
        val suffix = abi?.let { "-$it" }.orEmpty()
        "retrobit-$appVersionName-play-$releaseVariantLabel$suffix.apk"
    }
}

tasks.register<Copy>("stagePlayBundle") {
    group = "distribution"
    description = "Copies the Play release bundle into a $releaseVariantLabel folder."
    dependsOn("bundlePlayRelease", verifyPlayDistribution)
    if (!supporterTestUnlock) dependsOn("verifyStorePackage")
    from(layout.buildDirectory.dir("outputs/bundle/playRelease")) { include("*.aab") }
    into(stagedPlayDir)
    rename { "retrobit-$appVersionName-play-$releaseVariantLabel.aab" }
}

tasks.register("verifyStorePackage") {
    group = "distribution"
    description = "Blocks store packaging for non-production packages, test unlocks, or missing signing."
    dependsOn(verifyPlayDistribution, "generatePlayReleaseBuildConfig")
    doLast {
        if (android.defaultConfig.applicationId != "com.retrobit.app") {
            throw GradleException("Mağaza yayını için com.retrobit.app uygulama kimliği gerekir.")
        }
        if (supporterTestUnlock) {
            throw GradleException(
                "supporterTestUnlock=true: bu paket yalnız test içindir, mağazaya yüklenemez."
            )
        }
        if (cdKeyEntryOverride == true) {
            throw GradleException("allowCdKey=true: CD-key girişi üretim paketinde kullanılamaz.")
        }
        if (!hasReleaseSigning) {
            throw GradleException(
                "RETROBIT_STORE_* / RETROBIT_KEY_* imza değişkenleri tanımlı değil; mağaza paketi imzalanamaz."
            )
        }
        if (billingPublicKey.isBlank()) {
            throw GradleException(
                "RETROBIT_BILLING_KEY / -PbillingPublicKey tanımlı değil; mağaza satın alma imzası doğrulanamaz."
            )
        }
        val buildConfig = layout.buildDirectory.file(
            "generated/source/buildConfig/play/release/com/retrobit/app/BuildConfig.java"
        ).get().asFile
        if (!buildConfig.exists()) {
            throw GradleException("Önce assemblePlayRelease veya bundlePlayRelease çalıştırılmalı.")
        }
        if (buildConfig.readText().contains("SUPPORTER_TEST_UNLOCK = true")) {
            throw GradleException("BuildConfig test kilidi açık; mağaza paketi üretilemez.")
        }
    }
}

dependencies {
    implementation("com.google.zxing:core:3.5.3")
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.core:core-splashscreen:1.0.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.navigation:navigation-compose:2.8.3")
    implementation("androidx.datastore:datastore-preferences:1.1.1")
    implementation("androidx.documentfile:documentfile:1.0.1")

    implementation(platform("androidx.compose:compose-bom:2024.10.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
    testImplementation("junit:junit:4.13.2")
    androidTestImplementation(platform("androidx.compose:compose-bom:2024.10.01"))
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.6.1")

    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation(files("libs/libretrodroid-0.14.0-retrobit.aar"))
    implementation("org.apache.commons:commons-compress:1.26.2")
    implementation("org.tukaani:xz:1.9")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    "playImplementation"("com.android.billingclient:billing:9.1.0")
    "playImplementation"("com.google.android.play:review-ktx:2.0.2")
}
