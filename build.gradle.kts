import groovy.json.JsonOutput
import groovy.json.JsonSlurper
import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import java.io.*
import java.util.*

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.compose)
    alias(libs.plugins.koin.compiler)
    alias(libs.plugins.aboutlibraries)
    alias(libs.plugins.testballoon)
}

group = "com.thomaskuenneth.monicopy"
val properties = Properties()
val file = rootProject.file("src/main/resources/version.properties")
if (file.isFile) {
    InputStreamReader(FileInputStream(file), Charsets.UTF_8).use { reader ->
        properties.load(reader)
    }
} else error("${file.absolutePath} not found")
version = properties.getProperty("VERSION")
    ?: error("VERSION not found in ${file.absolutePath}")
val buildVersion = properties.getProperty("BUILD_VERSION")
    ?: error("BUILD_VERSION not found in ${file.absolutePath}")

repositories {
    google()
    mavenCentral()
}

kotlin {
    jvmToolchain(21)
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_21)
    }
}

tasks.processResources {
    from("whatsnew.md")
}

dependencies {
    implementation(libs.compose.components.resources)
    implementation(libs.compose.runtime)
    implementation(libs.compose.foundation)
    implementation(libs.compose.animation)
    implementation(libs.compose.material3)
    implementation(libs.compose.ui)
    implementation(project.dependencies.platform(libs.koin.bom))
    implementation(libs.koin.core)
    implementation(libs.koin.core.viewmodel)
    implementation(libs.koin.annotations)
    implementation(libs.koin.compose)
    implementation(libs.koin.compose.viewmodel)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.compose.adaptive)
    implementation(libs.compose.adaptive.layout)
    implementation(libs.compose.adaptive.navigation)
    implementation(libs.kotlinx.coroutines.swing)
    implementation(libs.aboutlibraries.compose.m3)
    implementation(libs.filekit.dialogs)
    testImplementation(libs.testballoon.framework.core)
    testImplementation(libs.compose.ui.test)
    testImplementation(kotlin("test"))
}

compose.resources {
    publicResClass = true
    packageOfResClass = "com.thomaskuenneth.monicopy.generated.resources"
}

abstract class GenerateAboutLibrariesConfig : DefaultTask() {

    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val thirdParty: DirectoryProperty

    @get:OutputDirectory
    abstract val config: DirectoryProperty

    @TaskAction
    fun generate() {
        val libraries = config.get().dir("libraries").asFile
        val licenses = config.get().dir("licenses").asFile
        config.get().asFile.deleteRecursively()
        libraries.mkdirs()
        licenses.mkdirs()
        thirdParty.get().asFile.listFiles(File::isDirectory).orEmpty().forEach { component ->
            File(component, LIBRARY).copyTo(File(libraries, "${component.name}.json"))
            val text = component.listFiles { file -> file.isFile && !file.isHidden && file.name !in setOf(LIBRARY, LICENSE) }.orEmpty().single()
            val details = JsonSlurper().parse(File(component, LICENSE)) as Map<*, *>
            File(licenses, "${component.name}.json").writeText(JsonOutput.toJson(details + ("content" to text.readText())))
        }
    }

    private companion object {
        const val LIBRARY = "library.json"
        const val LICENSE = "license.json"
    }
}

val generateAboutLibrariesConfig = tasks.register<GenerateAboutLibrariesConfig>("generateAboutLibrariesConfig") {
    thirdParty = layout.projectDirectory.dir("third_party")
    config = layout.buildDirectory.dir("generated/aboutLibrariesConfig")
}

aboutLibraries {
    collect {
        configPath = generateAboutLibrariesConfig.flatMap { it.config }
        fetchRemoteLicense = true
        gitHubApiToken = providers.gradleProperty("github.pat")
    }
    export {
        prettyPrint = true
        outputFile = file("src/main/composeResources/files/aboutlibraries.json")
    }
}

tasks.withType<Test>().configureEach {
    maxHeapSize = "1g"
    inputs.dir("artwork").withPathSensitivity(PathSensitivity.RELATIVE)
    inputs.files("articles/render_cover_20261230.py", "articles/cover_20261230.svg").withPathSensitivity(PathSensitivity.RELATIVE)
    inputs.file(".idea/icon.svg").withPathSensitivity(PathSensitivity.RELATIVE)
}

tasks.register<JavaExec>("prepareScreenshots") {
    description = "Creates the screenshot test data and writes matching MoniCopy preferences."
    classpath = sourceSets["test"].runtimeClasspath
    mainClass = "com.thomaskuenneth.monicopy.screenshots.ScreenshotSetupKt"
}

compose.desktop {
    application {
        mainClass = "com.thomaskuenneth.monicopy.MainKt"
        javaHome = javaToolchains.launcherFor(java.toolchain).get().metadata.installationPath.asFile.absolutePath
        jvmArgs("-Xms1g")
        buildTypes.release.proguard {
            optimize.set(false)
            configurationFiles.from(project.file("proguard-rules.pro"))
        }
        nativeDistributions {
            targetFormats(TargetFormat.Dmg, TargetFormat.Msi, TargetFormat.Deb)
            packageName = "MoniCopy"
            packageVersion = version.toString()
            description = "An easy-to-use folder copy app"
            copyright = "Copyright 2017 - 2026 Thomas Kuenneth"
            vendor = "Thomas Kuenneth"
            licenseFile.set(project.file("LICENSE"))
            modules("java.instrument", "java.prefs", "jdk.accessibility", "jdk.unsupported")
            macOS {
                bundleID = "com.thomaskuenneth.monicopy"
                iconFile.set(project.file("artwork/MoniCopy.icns"))
                packageBuildVersion = buildVersion
                appCategory = "public.app-category.utilities"
                signing {
                    sign.set(
                        providers.environmentVariable("CI")
                            .map { it == "true" }
                            .orElse(false)
                    )
                    identity.set("Developer ID Application: Thomas Kuenneth (5DM49G5542)")
                }
            }
            windows {
                iconFile.set(project.file("artwork/MoniCopy.ico"))
                menuGroup = "Thomas Kuenneth"
                upgradeUuid = "7a7524f4-596b-44d2-82c2-8551c0e3fff9"
                shortcut = true
            }
            linux {
                modules("jdk.security.auth")
                iconFile.set(project.file("src/main/composeResources/drawable/app_icon.png"))
            }
        }
    }
}
