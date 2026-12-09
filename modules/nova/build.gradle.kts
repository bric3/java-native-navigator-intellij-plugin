// SPDX-License-Identifier: MPL-2.0

plugins {
    java
    alias(libs.plugins.licenser)
    alias(libs.plugins.intellij.module)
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
