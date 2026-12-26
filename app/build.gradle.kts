plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// GitHub builds of a tag such as v1.2.0 pass the version in. The version code is worked out from it
// (1.2.0 is 10200), so a newer version always installs over an older one.
val appVersion: String = System.getenv("TILE_VERSION_NAME")?.takeIf { it.isNotBlank() } ?: "1.0.0"

fun versionCodeFor(v: String): Int {
    val p = v.split('.', '-').mapNotNull { it.toIntOrNull() } + listOf(0, 0, 0)
    return p[0] * 10000 + p[1] * 100 + p[2]
}

android {
    namespace = "uk.titanejstudios.tileanderror"
    compileSdk = 36

    defaultConfig {
        applicationId = "uk.titanejstudios.tileanderror"
        minSdk = 26
        targetSdk = 36
        versionCode = versionCodeFor(appVersion)
        versionName = appVersion
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    // Two versions of the same app: the one on GitHub can update itself; Google Play updates its own.
    flavorDimensions += "store"
    productFlavors {
        create("github") { dimension = "store" }
        create("play") { dimension = "store" }
    }
    buildFeatures {
        buildConfig = true
    }

    // The release key comes from GitHub secrets (see docs/signing.md). It is never stored in the repo.
    val keyFile = System.getenv("TILE_KEYSTORE")
    if (!keyFile.isNullOrBlank()) {
        signingConfigs {
            create("release") {
                storeFile = file(keyFile)
                storePassword = System.getenv("TILE_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("TILE_KEY_ALIAS")
                keyPassword = System.getenv("TILE_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        debug {
            // Test builds install next to the real app instead of clashing with it.
            applicationIdSuffix = ".test"
        }
        release {
            isMinifyEnabled = false
            // Without the key this stays unsigned, so it can't be installed or released by mistake.
            signingConfig = signingConfigs.findByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-ktx:1.10.1")
    implementation("androidx.webkit:webkit:1.12.1")

    androidTestImplementation("androidx.test:core-ktx:1.6.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test.uiautomator:uiautomator:2.3.0")
}
