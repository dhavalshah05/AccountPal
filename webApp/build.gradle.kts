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
        jsTest.dependencies {
            implementation(kotlin("test"))
        }
        jsMain.dependencies {
            implementation(project(":feature:accounts"))
            implementation(project(":implementation"))
        }
    }
}
