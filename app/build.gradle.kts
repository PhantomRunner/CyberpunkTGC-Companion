plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
    id("androidx.room")
}

val catalogAssetsDir = providers.gradleProperty("catalogAssetsDir").map { rootProject.file(it) }

// The repository contains no publication keys. Build secrets are read only at build time.
val releaseStore = providers.environmentVariable("TCG_KEYSTORE")
val verifyReleaseInputs by tasks.registering {
    group = "verification"
    doLast {
        val root = requireNotNull(catalogAssetsDir.orNull) {
            "A release needs -PcatalogAssetsDir pointing to a private catalog. See README."
        }
        val collection = root.resolve("collection")
        val response = groovy.json.JsonSlurper().parse(collection.resolve("catalog.json")) as Map<*, *>
        val cards = response["cards"] as? List<*> ?: error("No cards in catalog")
        require(response["game"] == "cyberpunk" && response["version"] == "v1" &&
            cards.isNotEmpty() && cards.size == response["count"]) { "Invalid or demo catalog" }
        val numbers = mutableSetOf<String>()
        val editions = mutableSetOf<String>()
        val expected = mutableSetOf("collection/catalog.json")
        val pattern = Regex("https://img[.]deckodex[.]com/([a-zA-Z0-9_-]+[.]webp)")
        for (row in cards) {
            val card = row as Map<*, *>
            require(numbers.add(card["cardNumber"] as String) && (card["name"] as String).isNotBlank())
            val prints = card["prints"] as List<*>
            require(prints.isNotEmpty())
            for (record in prints) {
                val print = record as Map<*, *>
                require(editions.add(print["cardId"] as String))
                val match = requireNotNull(pattern.matchEntire(print["imageUrl"] as String))
                val name = "collection/card-images/" + match.groupValues[1]
                val file = root.resolve(name)
                require(file.isFile && file.length() in 32L..1_000_000L) { "Invalid thumbnail: $name" }
                expected += name
            }
        }
        require(root.walkTopDown().filter { it.isFile }.all { it.relativeTo(root).invariantSeparatorsPath in expected }) {
            "Unexpected files in catalogAssetsDir. Only the snapshot and its thumbnails belong here."
        }
        require(releaseStore.isPresent && file(releaseStore.get()).isFile &&
            !System.getenv("TCG_STORE_PASSWORD").isNullOrEmpty()) { "Configure private signing before creating a release." }
        logger.lifecycle("Private catalog: ${numbers.size} cards and ${editions.size} printings")
    }
}

val packageNotices by tasks.registering(Sync::class) {
    from(rootProject.file("LICENSE"), rootProject.file("NOTICE.md"))
    into(layout.buildDirectory.dir("generated/companionNotices"))
}

tasks.matching { it.name == "preBuild" }.configureEach { dependsOn(packageNotices) }

tasks.matching { it.name == "mergeReleaseAssets" || it.name == "packageRelease" }.configureEach {
    dependsOn(verifyReleaseInputs)
}

android {
    namespace = "com.example.cyberpunktcg"
    bundle { language { enableSplit = false } }
    compileSdk = 36

    defaultConfig {
        applicationId = "io.github.phantomrunner.tcgcompanion"
        minSdk = 24
        targetSdk = 36
        val candidate = providers.gradleProperty("releaseCandidate").orNull == "true"
        // Raise both for every release. Installed apps update only to a higher version and code.
        versionCode = if (candidate) 5 else 6
        versionName = if (candidate) "1.2.0-rc.1" else "1.2.0"
        // The app looks for its updates in the releases of this repository.
        buildConfigField("String", "UPDATE_OWNER", "\"PhantomRunner\"")
        buildConfigField("String", "UPDATE_REPOSITORY", "\"CyberpunkTGC-Companion\"")
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    signingConfigs {
        if (releaseStore.isPresent) {
            create("privateRelease") {
                storeFile = file(releaseStore.get())
                storePassword = System.getenv("TCG_STORE_PASSWORD")
                keyAlias = System.getenv("TCG_ALIAS") ?: "companion"
                keyPassword = System.getenv("TCG_KEY_PASSWORD") ?: storePassword
            }
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.findByName("privateRelease")
        }
        debug {
            applicationIdSuffix = if (catalogAssetsDir.isPresent) ".preview" else ".demo"
            versionNameSuffix = if (catalogAssetsDir.isPresent) "-preview" else "-demo"
        }
    }

    val catalogAssets = catalogAssetsDir.orNull
    // Optional local reference lists are test-only and never enter an application APK.
    sourceSets.named("androidTest") { assets.srcDir(rootProject.file("local-assets/qa")) }
    sourceSets.named("main") {
        assets.srcDir(layout.buildDirectory.dir("generated/companionNotices"))
    }
    defaultConfig {
        buildConfigField("boolean", "SAMPLE_CATALOG", (catalogAssets == null).toString())
    }
    if (catalogAssets == null) {
        sourceSets.named("debug") {
            assets.srcDir(file("sample"))
        }
    } else {
        val catalog = catalogAssets.resolve("collection/catalog.json")
        require(catalog.isFile && catalog.length() > 0) {
            "-PcatalogAssetsDir must contain a nonempty collection/catalog.json (checked $catalog)"
        }
        sourceSets.named("main") {
            assets.srcDir(catalogAssets)
        }
    }
}

room {
    schemaDirectory("$projectDir/schemas")
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.exifinterface:exifinterface:1.4.2")
    implementation(platform("androidx.compose:compose-bom:2025.08.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")

    implementation("androidx.navigation:navigation-compose:2.9.8")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.0")
    implementation("androidx.room:room-runtime:2.8.5")
    implementation("io.coil-kt:coil-compose:2.7.0")
    ksp("androidx.room:room-compiler:2.8.5")

    val cameraVersion = "1.5.3"
    implementation("androidx.camera:camera-camera2:$cameraVersion")
    implementation("androidx.camera:camera-lifecycle:$cameraVersion")
    implementation("androidx.camera:camera-view:$cameraVersion")
    implementation("com.google.mlkit:text-recognition:16.0.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.9.0")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.9.0")
    // Android supplies org.json on the device but not in local tests.
    testImplementation("org.json:json:20240303")
    androidTestImplementation("androidx.test.ext:junit:1.3.0")
    androidTestImplementation("androidx.test:runner:1.7.0")
    androidTestImplementation(platform("androidx.compose:compose-bom:2025.08.00"))
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
}
