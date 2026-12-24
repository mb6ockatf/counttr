plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

android {
    namespace = "dev.counttr"
    compileSdk { version = release(37) { minorApiLevel = 2 } }
    buildToolsVersion = "37.0.0"
    defaultConfig {
        applicationId = "dev.counttr"
        minSdk = 26
        targetSdk = 37
        versionCode = 3
        versionName = "1.2"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    buildTypes.getByName("release") {
        optimization { enable = true }
        proguardFiles("proguard-rules.pro")
    }
    val signingDirectory = file(providers.gradleProperty("counttrSigningDir")
        .getOrElse("${System.getProperty("user.home")}/.local/share/counttr/release-signing"))
    if (signingDirectory.exists() || providers.gradleProperty("counttrSigningDir").isPresent) {
        val releaseSigner = signingConfigs.create("counttrRelease") {
            storeFile = signingDirectory.resolve("counttr.p12")
            storeType = "PKCS12"
            storePassword = signingDirectory.resolve("store.pass").readText().trimEnd()
            keyAlias = "counttr-release"
            keyPassword = storePassword
            enableV2Signing = true
            enableV3Signing = true
        }
        buildTypes.getByName("release").signingConfig = releaseSigner
    }
    buildFeatures { compose = true }
    sourceSets.getByName("androidTest").assets.directories.add("schemas")
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
kotlin {
    compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
}
ksp { arg("room.schemaLocation", "$projectDir/schemas") }

dependencies {
    constraints {
        libs.bundles.android.tooling.get().forEach { add("androidLintTool", it) }
        add("ksp", libs.guava)
    }
    implementation(project(":domain"))
    implementation(platform(libs.compose.bom))
    implementation(libs.activity.compose)
    implementation(libs.compose.material3)
    implementation(libs.compose.ui)
    implementation(libs.room.runtime)
    ksp(libs.room.compiler)
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.test.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.compose.test.junit4)
    debugImplementation(libs.compose.test.manifest)
}
