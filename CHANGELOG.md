# Java Native Navigator Changelog

## [Unreleased]

- Navigate between Java `native` or Kotlin `external` declarations and standard
  exported JNI names in project C/C++ sources and headers.
- Show a chooser when several source candidates match.
- Add C/C++ gutter markers when the Nova plugin is installed.

Navigation identifies source candidates. `RegisterNatives`, FFM, and bindings
selected by a running JVM are outside the supported scope.
