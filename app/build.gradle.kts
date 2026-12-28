plugins { id("com.android.application") }

val appVersion = rootProject.file("VERSION").readText().trim()
val versionParts = appVersion.split(".").map { it.toIntOrNull() }
require(versionParts.size == 4 && versionParts.all { it != null && it in 0..99 }) {
    "VERSION must contain exactly four numeric components from 0 to 99"
}
val appVersionCode = versionParts.filterNotNull().fold(0) { code, part -> code * 100 + part }
require(appVersionCode in 1..2_100_000_000) { "VERSION produces an invalid Android versionCode" }

android {
    namespace = "org.zerodot1.zoomcraft"
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }
    buildToolsVersion = "37.0.0"

    defaultConfig {
        applicationId = "org.zerodot1.zoomcraft"
        minSdk = 37
        targetSdk = 37
        versionCode = appVersionCode
        versionName = appVersion
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildTypes {
        debug { isMinifyEnabled = false }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    dependenciesInfo { includeInApk = false; includeInBundle = false }
}
