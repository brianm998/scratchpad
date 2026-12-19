plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.kotlinSerialization)
    alias(libs.plugins.sqldelight)
}

kotlin {
    jvmToolchain(21)
    jvm()

    sourceSets {
        commonMain.dependencies {
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.sqldelight.coroutines)
            implementation(libs.kotlinx.serialization.json)
        }
        jvmMain.dependencies {
            implementation(libs.sqldelight.sqlite.driver)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
    }
}

// Make `./gradlew test` run the JVM tests of this multiplatform module too.
tasks.register("test") {
    dependsOn("jvmTest")
}

sqldelight {
    databases {
        create("ScratchPadDatabase") {
            packageName.set("scratchpad.shared.db")
            deriveSchemaFromMigrations.set(true)
            verifyMigrations.set(true)
        }
    }
}
