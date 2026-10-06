// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at https://mozilla.org/MPL/2.0/.

plugins {
    kotlin("jvm") version "2.4.10" apply false
    id("dev.yumi.gradle.licenser") version "4.0.0" apply false
    id("org.jetbrains.intellij.platform")
    id("org.jetbrains.intellij.platform.module") apply false
}

dependencies {
    val coreModule = implementation(project(":core"))
    val kotlinModule = implementation(project(":kotlin"))
    val novaModule = implementation(project(":nova"))

    intellijPlatform {
        local(providers.gradleProperty("ideaHome"))
        bundledPlugin("com.intellij.java")
        bundledPlugin("org.jetbrains.kotlin")
        providers.gradleProperty("nativeBuildToolsHome").orNull?.let { localPlugin(it) }
        providers.gradleProperty("nativeDebuggerHome").orNull?.let { localPlugin(it) }
        providers.gradleProperty("cppPluginHome").orNull?.let { localPlugin(it) }
        pluginComposedModule(coreModule)
        pluginComposedModule(kotlinModule)
        pluginComposedModule(novaModule)
    }
}

intellijPlatform {
    buildSearchableOptions = false
    instrumentCode = false
    pluginConfiguration {
        name = "Java Native Navigator"
        version = project.version.toString()
        ideaVersion {
            sinceBuild = "263.6259.32"
            untilBuild = "263.*"
        }
    }
    pluginVerification {
        ides {
            local(providers.gradleProperty("ideaHome"))
        }
    }
}

tasks.jar {
    from("LICENSE") {
        into("META-INF")
    }
}

tasks.test {
    enabled = false
}
