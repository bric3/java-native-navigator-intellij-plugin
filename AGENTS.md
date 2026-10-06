# Project instructions

Read [README.md](README.md), [the planning brief](docs/PLANNING.md), and
[the JDK examples](docs/JDK-EXAMPLES.md) before implementation.

## Current scope

- This is a bootstrap and planning repository. Implement navigation only when
  that work is requested; turn unknowns into investigation tasks first.
- Preserve the distinction between source navigation candidates and bindings
  established by a running JVM. Do not claim universal JNI or FFM resolution.
- Keep the scaffold small. Prefer existing IntelliJ APIs before adding parsers,
  persistent caches, background services, or native engine dependencies.
- Verify public API availability against the exact IDE and native engine build.
  Do not assume Classic C++ PSI APIs exist in Nova.
- Keep JDK references pinned to a commit. Add small, original MPL-2.0 fixtures
  when implementation needs tests; do not copy OpenJDK implementation files.

## Development

- Use Java or Kotlin with JBang for non-trivial scripts; simple shell commands
  are fine. Prefer an installed Java 25 distribution selected with mise.
- Use `build-brief ./gradlew ...` for Gradle, and retain raw logs for failures.
- Add MPL-2.0 headers to new source and build files. Preserve third-party notices.
- Use ASCII punctuation in authored prose, preserving meaningful Unicode in
  names, source, and tests.
- Use conventional commits if commits are requested. Do not commit, push, or
  publish without authorization.
- Keep Markdown tables aligned when changing a cell.
- Before reporting completion, inspect the diff and run the relevant checks.
  Separate archive/build verification from runtime behavior and performance.
