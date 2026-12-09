// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at https://mozilla.org/MPL/2.0/.

plugins {
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.licenser) apply false
    alias(libs.plugins.changelog) apply false
    alias(libs.plugins.intellij.platform)
    alias(libs.plugins.intellij.module) apply false
}

dependencies {
    val coreModule = implementation(project(":core"))
    val kotlinModule = implementation(project(":kotlin"))
    val novaModule = implementation(project(":nova"))

    intellijPlatform {
        val ideaHome = providers.gradleProperty("ideaHome")
        if (ideaHome.isPresent) {
            local(ideaHome)
        } else {
            intellijIdea(providers.gradleProperty("platformVersion").orElse(libs.versions.intellij.idea))
        }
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
            sinceBuild = libs.versions.intellij.since.build
            untilBuild = libs.versions.intellij.until.build
        }
    }
    pluginVerification {
        ides {
            current()
        }
    }
    publishing {
        token = providers.environmentVariable("PUBLISH_TOKEN").filter { it.isNotBlank() }
        channels = providers.gradleProperty("version").map {
            listOf(it.substringAfter('-', "").substringBefore('.').ifEmpty { "default" })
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
