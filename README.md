# Java Native Navigator

An IntelliJ IDEA plugin for back and forth navigation between Java `native` (or Kotlin `external`)
declarations and standard exported JNI names in project C and C++ sources. 

FFM navigation is not yet supported.

Marketplace listing (awaiting JetBrains approval):
[Java Native Navigator](https://plugins.jetbrains.com/plugin/37185-java-native-navigator).

> [!IMPORTANT]
> In order to work properly, this plugin requires, the following set of plugin
> to be installed and enabled:
> * [Java](https://plugins.jetbrains.com/plugin/27368-java) (which is quite likely active on IntelliJ IDEA)
> * [CLion C and C++](https://plugins.jetbrains.com/plugin/28804-clion-c-and-c-)
> 
> Likely others like
> * [Compilation Database](https://plugins.jetbrains.com/plugin/28800-compilation-database)
> * [CMake](https://plugins.jetbrains.com/plugin/28794-cmake)
> * [Native Build Tools](https://plugins.jetbrains.com/plugin/28796-native-build-tools)
>
> Currently tested only on JDK project with IntelliJ IDEA and the above plugins.


Features:

- Navigation to JNI Candidate
- Java and Kotlin gutter markers on `native` and `external` declarations using
  the standard _Go to_ Implementation navigation and shortcut.
- An optional C/C++ gutter marker when the Nova plugin is installed.
- JVM _Go to_ Implementation candidates through the platform definition search.
- Native Go to Super navigation from exported JNI identifiers to matching Java
  or Kotlin declarations.

JNI is matched against source candidates, using relying on JNI conventions.
At this time, this plugin supports standard exported JNI names only, `RegisterNatives` and
FFM are not resolved.

- [Contributing](CONTRIBUTING.md): development setup, checks, and project conventions.
- [Releasing](RELEASING.md): packaging and Marketplace publishing.
- [Gradle Native project model](docs/GRADLE-NATIVE.md): supported mixed
  JVM/native layouts, limitations, and alternative setups.

## License

Project-authored files are licensed under the [Mozilla Public License 2.0](LICENSE).
The generated Gradle wrapper retains its upstream license notices.
OpenJDK implementation files are not vendored here.
