import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.kotlinJvm)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
}

kotlin {
    jvmToolchain(21)
}

dependencies {
    implementation(project(":shared"))
    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
    implementation(compose.materialIconsExtended)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.coroutines.swing)
    implementation(libs.jna)

    testImplementation(kotlin("test"))
    @OptIn(org.jetbrains.compose.ExperimentalComposeLibrary::class)
    testImplementation(compose.uiTest)
}

val stageLicense by tasks.registering(Sync::class) {
    from(rootProject.file("LICENSE")) {
        into("common")
    }
    into(layout.buildDirectory.dir("appResources"))
}

fun macSetting(name: String) = providers.gradleProperty(name).orElse(providers.environmentVariable(name))

// scratchpad.version is any semantic version. The installers' own version fields
// take numbers only, so they get its X.Y.Z part, without -pre-release or +build.
val installerVersion = providers.gradleProperty("scratchpad.version").get().substringBefore('+').substringBefore('-')

compose.desktop {
    application {
        mainClass = "scratchpad.desktop.MainKt"
        if (System.getProperty("os.name").startsWith("Mac")) {
            // Gradle's run task starts a bare java process; name the Dock entry.
            jvmArgs(
                "-Xdock:name=ScratchPad",
                "-Xdock:icon=${project.file("icons/icon.png").absolutePath}",
            )
        }
        nativeDistributions {
            appResourcesRootDir.set(layout.dir(stageLicense.map { it.destinationDir }))
            targetFormats(TargetFormat.Dmg, TargetFormat.Msi, TargetFormat.Deb)
            packageName = "ScratchPad"
            packageVersion = installerVersion
            description = "A scratchpad for notes, with attachments and editing modes"
            vendor = "ScratchPad"
            modules("java.sql", "jdk.unsupported")

            macOS {
                bundleID = "io.github.brianm998.scratchpad"
                dockName = "ScratchPad"
                iconFile.set(project.file("icons/icon.icns"))
                val signingIdentity = macSetting("MACOS_SIGNING_IDENTITY")
                if (signingIdentity.isPresent && signingIdentity.get().isNotBlank()) {
                    signing {
                        sign.set(true)
                        identity.set(signingIdentity)
                        keychain.set(macSetting("MACOS_KEYCHAIN"))
                    }
                    notarization {
                        appleID.set(macSetting("APPLE_ID"))
                        password.set(macSetting("APPLE_APP_PASSWORD"))
                        teamID.set(macSetting("APPLE_TEAM_ID"))
                    }
                }
                // Compose and jpackage refuse a macOS version that starts with 0, though
                // macOS itself allows one. Give them 1.Y.Z to build with, and put the real
                // version in Info.plist below.
                val isZeroMajor = installerVersion.startsWith("0.")
                if (isZeroMajor) packageVersion = "1." + installerVersion.removePrefix("0.")
                infoPlist {
                    // jpackage writes no display name, and dockName only sets CFBundleName.
                    val displayName = "<key>CFBundleDisplayName</key><string>ScratchPad</string>"
                    // These keys follow the ones Compose writes, and the last of two equal keys
                    // counts. scripts/ci/smoke-macos.sh checks the version of the installed app.
                    val realVersion = listOf("CFBundleShortVersionString", "CFBundleVersion")
                        .joinToString("") { "<key>$it</key><string>$installerVersion</string>" }
                    extraKeysRawXml = if (isZeroMajor) displayName + realVersion else displayName
                }
            }
            windows {
                menu = true
                shortcut = true
                upgradeUuid = "6b1f0c52-3d1e-4f0a-9a57-5c0d7e8b2a41"
                iconFile.set(project.file("icons/icon.ico"))
            }
            linux {
                menuGroup = "Office"
                iconFile.set(project.file("icons/icon.png"))
            }
        }
    }
}
