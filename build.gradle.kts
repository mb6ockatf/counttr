buildscript {
    dependencies {
        constraints {
            libs.bundles.android.tooling.get().forEach { add("classpath", it) }
        }
    }
}

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.ksp) apply false
}
