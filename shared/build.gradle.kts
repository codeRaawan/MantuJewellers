plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    androidLibrary {
        namespace = "com.mantujewellers.billing.shared"
        compileSdk = 37
        minSdk = 26
    }

    jvm("desktop") {
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_11)
        }
    }

    sourceSets {
        val commonMain = getByName("commonMain") {
            dependencies {
                implementation("org.jetbrains.compose.runtime:runtime:${libs.versions.composeMultiplatform.get()}")
                implementation("org.jetbrains.compose.foundation:foundation:${libs.versions.composeMultiplatform.get()}")
                implementation("org.jetbrains.compose.material3:material3:1.9.0")
                implementation("org.jetbrains.compose.material:material-icons-extended:1.7.3")
                implementation("org.jetbrains.compose.ui:ui:${libs.versions.composeMultiplatform.get()}")
                implementation(libs.kotlinx.serialization.json)
                implementation(libs.kotlinx.coroutines.core)
            }
        }
        val jvmShared = create("jvmShared") {
            dependsOn(commonMain)
            dependencies {
                implementation(libs.androidx.room.common)
            }
        }
        getByName("androidMain") {
            dependsOn(jvmShared)
            dependencies {
                implementation(libs.kotlinx.coroutines.android)
                implementation(libs.androidx.room.ktx)
                implementation(libs.androidx.activity.compose)
            }
        }
        getByName("desktopMain") {
            dependsOn(jvmShared)
            dependencies {
                implementation(libs.kotlinx.coroutines.swing)
                implementation(libs.openhtmltopdf.core)
                implementation(libs.openhtmltopdf.pdfbox)
                implementation(libs.jsoup)
            }
        }
    }
}
