// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at https://mozilla.org/MPL/2.0/.

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.licenser)
    alias(libs.plugins.intellij.module)
}

dependencies {
    implementation(project(":core")) {
        intellijPlatformPluginModule(this)
    }

    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit4)
    testRuntimeOnly(libs.junit.platform.launcher)

    intellijPlatform {
        bundledPlugin("com.intellij.java")
        bundledPlugin("org.jetbrains.kotlin")
        testFramework(org.jetbrains.intellij.platform.gradle.TestFrameworkType.JUnit5)
        testFramework(org.jetbrains.intellij.platform.gradle.TestFrameworkType.Platform)
        testFramework(org.jetbrains.intellij.platform.gradle.TestFrameworkType.Plugin.Java)
    }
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
}

tasks.test {
    useJUnitPlatform {
        excludeEngines("junit-vintage", "engine_junit-vintage")
    }
}
