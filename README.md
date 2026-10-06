# Java Native Navigator

An IntelliJ IDEA plugin for navigation between Java `native` or Kotlin `external`
declarations and standard exported JNI names in project C and C++ sources. FFM
navigation remains a later investigation.

The feasibility implementation provides:

- Navigate to JNI Candidate in the Navigate menu and editor context menu.
- Java and Kotlin gutter markers on `native` and `external` declarations using
  the standard Go to Implementation navigation and shortcut.
- An optional C/C++ gutter marker when the Nova plugin is installed.
- JVM Go to Implementation candidates through the platform definition search.
- Native Go to Super navigation from exported JNI identifiers to matching Java
  or Kotlin declarations.

Matches are source candidates, not proof of the binding selected by a running
JVM. The plugin supports standard exported JNI names only; `RegisterNatives` and
FFM are not resolved.

- [Agent instructions](AGENTS.md): scope and development conventions.

## Development setup

Initial target: IntelliJ IDEA 2026.3 EAP, build `263.6259.32`, with Java 25.
The Gradle wrapper is pinned to `9.8.0`; the IntelliJ Platform Gradle plugin is
pinned to `2.18.1`. These are bootstrap versions, not a verified support matrix.

Open this directory as a Gradle project in IntelliJ. Select Java 25 as the Gradle
JVM. Set `ideaHome` to your installed IDE, either through the command line below
or in your user-level `~/.gradle/gradle.properties`. Keep machine-specific paths
out of version control. On macOS, pass the `.app` directory.

Build and check the plugin archive:

```shell
mise exec java@corretto-25.0.4.7.1 -- build-brief ./gradlew \
  "-PideaHome=$HOME/Applications/IntelliJ IDEA 2026.3 EAP.app" \
  buildPlugin verifyPluginStructure
```

The archive is written to `build/distributions/`. The build uses a
[local IDE dependency](https://plugins.jetbrains.com/docs/intellij/tools-intellij-platform-gradle-plugin-dependencies-extension.html#custom-target-platforms)
so this EAP does not need to be downloaded separately.

To start a separate development IDE sandbox:

```shell
mise exec java@corretto-25.0.4.7.1 -- build-brief ./gradlew \
  "-PideaHome=$HOME/Applications/IntelliJ IDEA 2026.3 EAP.app" \
  runIde
```

Auto-reload is enabled by default. Keep the sandbox IDE running, run
`buildPlugin` after changes, then focus the sandbox to reload the plugin. On the
target `263.6259.32` EAP, replacing an already installed plugin through "Install
Plugin from Disk" always schedules a restart, even when the plugin is dynamically
unloadable; it is not a valid test of restart-free updates.

Interactive navigation, Java/native module integration, cross-version
compatibility, and behavior with other native engine builds still require manual
verification. Building the archive does not verify those behaviors.

To add the exact locally installed Nova plugins to the development sandbox, pass
their locations without committing machine-specific paths:

```shell
mise exec java@corretto-25.0.4.7.1 -- build-brief ./gradlew \
  "-PideaHome=$HOME/Applications/IntelliJ IDEA 2026.3 EAP.app" \
  "-PnativeBuildToolsHome=$HOME/Library/Application Support/JetBrains/IntelliJIdea2026.3/plugins/clion" \
  "-PnativeDebuggerHome=$HOME/Library/Application Support/JetBrains/IntelliJIdea2026.3/plugins/nativeDebug-plugin" \
  "-PcppPluginHome=$HOME/Library/Application Support/JetBrains/IntelliJIdea2026.3/plugins/clion-radler" \
  runIde
```

## License

Project-authored files are licensed under the [Mozilla Public License 2.0](LICENSE).
The generated Gradle wrapper retains its upstream license notices. OpenJDK
implementation files are not vendored here.
