# Contributing

Read [AGENTS.md](AGENTS.md) before implementation. They describe the
project scope, development conventions, and investigation cases.

## Development setup

Build and check the plugin archive:

```shell
./gradlew :core:check :kotlin:check :nova:check :buildPlugin :core:verifyPluginProjectConfiguration :verifyPluginStructure
./gradlew :verifyPlugin
```

The composed plugin archive is written to `build/distributions/`.

The [Build workflow](.github/workflows/build.yml) runs these checks on pushes to
`main` and on pull requests. It also validates the Gradle wrapper and uploads the
plugin archive and reports.

## Development IDE

To use a
[local IDE dependency](https://plugins.jetbrains.com/docs/intellij/tools-intellij-platform-gradle-plugin-dependencies-extension.html#custom-target-platforms),
set `ideaHome` on the command line or in your user-level
`~/.gradle/gradle.properties`. Keep machine-specific paths out of version control.
On macOS, pass the `.app` directory. Plugin Verifier checks the selected IDE.

To start a separate development IDE sandbox:

```shell
./gradlew "-PideaHome=$HOME/Applications/IntelliJ IDEA.app" :runIde
```

Currently, interactive navigation, Java/native module integration, cross-version
compatibility, and behavior with other native engine builds still require manual
verification. Building the archive does not verify those behaviors.

To add the exact locally installed Nova plugins to the development sandbox, pass
their locations without committing machine-specific paths:

```shell
./gradlew \
  "-PideaHome=$HOME/Applications/IntelliJ IDEA.app" \
  "-PnativeBuildToolsHome=$HOME/Library/Application Support/JetBrains/IntelliJIdea2026.3/plugins/clion" \
  "-PnativeDebuggerHome=$HOME/Library/Application Support/JetBrains/IntelliJIdea2026.3/plugins/nativeDebug-plugin" \
  "-PcppPluginHome=$HOME/Library/Application Support/JetBrains/IntelliJIdea2026.3/plugins/clion-radler" \
  :runIde
```

See [Releasing](RELEASING.md) for publishing the plugin.
