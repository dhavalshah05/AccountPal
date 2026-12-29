plugins {
    alias(libs.plugins.kotlin.multiplatform)
}

kotlin {
    js {
        browser {
            testTask {
                useKarma {
                    useChromeHeadless()
                }
            }
        }
        useEsModules()
        binaries.library()
        generateTypeScriptDefinitions()
        compilerOptions {
            target.set("es2020")
        }
    }

    sourceSets {
        jsTest {
            kotlin.srcDir(rootProject.file("implementation/src/commonTest/fixtures"))
            dependencies {
                implementation(kotlin("test"))
                implementation(libs.kotlinx.coroutines.test)
            }
        }
        jsMain.dependencies {
            implementation(project(":feature:accounts"))
            implementation(project(":feature:transactions"))
            implementation(project(":feature:reports"))
            implementation(project(":implementation"))
        }
    }
}
