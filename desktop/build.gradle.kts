import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import java.util.Properties

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

java {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_11)
    }
}

dependencies {
    implementation(project(":shared"))
    implementation(compose.desktop.currentOs)
    implementation("org.jetbrains.compose.material3:material3:1.9.0")
    implementation("org.jetbrains.compose.material:material-icons-extended:1.7.3")
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.coroutines.swing)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.sqlite.bundled)
    implementation(libs.openhtmltopdf.core)
    implementation(libs.openhtmltopdf.pdfbox)
    implementation(libs.jsoup)
    ksp(libs.androidx.room.compiler)
    testImplementation(kotlin("test"))
}

val generatedSupabaseResDir = layout.buildDirectory.dir("generated/supabaseResources")

val generateSupabaseProperties by tasks.registering {
    val localPropsFile = rootProject.file("local.properties")
    val outDir = generatedSupabaseResDir
    inputs.file(localPropsFile).optional()
    outputs.dir(outDir)
    doLast {
        val props = Properties()
        if (localPropsFile.exists()) {
            localPropsFile.inputStream().use { props.load(it) }
        }
        val outFile = outDir.get().file("supabase.properties").asFile
        outFile.parentFile.mkdirs()
        val url = props.getProperty("SUPABASE_URL", "")
        val anonKey = props.getProperty("SUPABASE_ANON_KEY", "")
        outFile.writeText("SUPABASE_URL=$url\nSUPABASE_ANON_KEY=$anonKey\n", Charsets.UTF_8)
    }
}

sourceSets.main {
    resources.srcDir(generateSupabaseProperties.map { generatedSupabaseResDir })
}

compose.desktop {
    application {
        mainClass = "com.mantujewellers.billing.desktop.MainKt"

        nativeDistributions {
            targetFormats(TargetFormat.Msi, TargetFormat.Exe)
            packageName = "MantuJewellers"
            packageVersion = "1.0.6"
            description = "Mantu Jewellers Billing & Inventory"
            vendor = "Mantu Jewellers"

            windows {
                iconFile.set(project.file("src/main/resources/app_icon.ico"))
                menuGroup = "Mantu Jewellers"
                shortcut = true
                perUserInstall = true
                upgradeUuid = "8f4c2b6a-9d3e-4b1a-8c7d-2e5f1a9b3c4d"
            }
        }
    }
}
