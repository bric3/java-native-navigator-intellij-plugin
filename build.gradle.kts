// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at https://mozilla.org/MPL/2.0/.

plugins {
    java
    kotlin("jvm") version "2.4.10"
    id("dev.yumi.gradle.licenser") version "4.0.0"
    id("org.jetbrains.intellij.platform") version "2.18.1"
}

repositories {
    mavenCentral()
    intellijPlatform {
        defaultRepositories()
    }
}

dependencies {
    testImplementation(platform("org.junit:junit-bom:6.1.3"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("junit:junit:4.13.2")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")

    intellijPlatform {
        local(providers.gradleProperty("ideaHome"))
        bundledPlugin("com.intellij.java")
        bundledPlugin("org.jetbrains.kotlin")
        providers.gradleProperty("nativeBuildToolsHome").orNull?.let { localPlugin(it) }
        providers.gradleProperty("nativeDebuggerHome").orNull?.let { localPlugin(it) }
        providers.gradleProperty("cppPluginHome").orNull?.let { localPlugin(it) }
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
    rule(file("codeformat/HEADER"))
    exclude("**/*.properties")
}

intellijPlatform {
    buildSearchableOptions = false
    pluginConfiguration {
        name = "Java Native Navigator"
        version = project.version.toString()
        ideaVersion {
            sinceBuild = "263.6259.32"
            untilBuild = "263.*"
        }
    }
}

tasks.jar {
    from("LICENSE") {
        into("META-INF")
    }
}

tasks.test {
    useJUnitPlatform {
        excludeEngines("junit-vintage", "engine_junit-vintage")
    }
}
