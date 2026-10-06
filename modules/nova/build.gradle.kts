// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at https://mozilla.org/MPL/2.0/.

plugins {
    java
    id("dev.yumi.gradle.licenser")
    id("org.jetbrains.intellij.platform.module")
}

dependencies {
    implementation(project(":core")) {
        intellijPlatformPluginModule(this)
    }

    intellijPlatform {
        bundledPlugin("com.intellij.java")
        providers.gradleProperty("cppPluginHome").orNull?.let { localPlugin(it) }
    }
}

java {
    toolchain.languageVersion = JavaLanguageVersion.of(25)
}

license {
    rule(rootProject.file("codeformat/HEADER"))
}

intellijPlatform {
    buildSearchableOptions = false
    instrumentCode = false
}
