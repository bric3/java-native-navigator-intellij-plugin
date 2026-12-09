// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at https://mozilla.org/MPL/2.0/.

import org.jetbrains.changelog.Changelog

plugins {
    java
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.licenser)
    alias(libs.plugins.changelog)
    alias(libs.plugins.intellij.module)
    alias(libs.plugins.intellij.platform)
}

dependencies {
    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit4)
    testRuntimeOnly(libs.junit.platform.launcher)

    intellijPlatform {
        bundledPlugin("com.intellij.java")
        testFramework(org.jetbrains.intellij.platform.gradle.TestFrameworkType.JUnit5)
        testFramework(org.jetbrains.intellij.platform.gradle.TestFrameworkType.Platform)
        testFramework(org.jetbrains.intellij.platform.gradle.TestFrameworkType.Plugin.Java)
    }
}

java {
    toolchain.languageVersion = JavaLanguageVersion.of(25)
}

kotlin {
    jvmToolchain(25)
}

license {
    rule(rootProject.file("codeformat/HEADER"))
    exclude("**/*.properties")
}

intellijPlatform {
    buildSearchableOptions = false
    instrumentCode = false
    pluginConfiguration {
        name = "Java Native Navigator"
        version = rootProject.version.toString()
        val changelog = project.changelog
        changeNotes = providers.gradleProperty("version").map { releaseVersion ->
            with(changelog) {
                renderItem(
                    (getOrNull(releaseVersion) ?: getUnreleased())
                        .withHeader(false)
                        .withEmptySections(false),
                    Changelog.OutputType.HTML,
                )
            }
        }
        ideaVersion {
            sinceBuild = libs.versions.intellij.since.build
            untilBuild = libs.versions.intellij.until.build
        }
    }
}

changelog {
    path = rootProject.file("CHANGELOG.md").path
    repositoryUrl = "https://github.com/bric3/java-native-navigator-intellij-plugin"
    groups = emptyList()
}

tasks.test {
    useJUnitPlatform {
        excludeEngines("junit-vintage", "engine_junit-vintage")
    }
}
