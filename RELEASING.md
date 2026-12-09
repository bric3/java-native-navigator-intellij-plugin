# Releasing

Distribution setup is tracked in
[#1](https://github.com/bric3/java-native-navigator-intellij-plugin/issues/1).

## Release notes

Release notes come from [CHANGELOG.md](CHANGELOG.md). The plugin descriptor uses
the entry matching the plugin version, falling back to `Unreleased` for snapshots
or a first release.

## Publishing credentials

Configure the GitHub Actions repository secret `PUBLISH_TOKEN` with a JetBrains
Marketplace token for publishing updates. The same environment variable
configures local publishing.

## Subsequent releases

Add the release's entry to the changelog and publish a GitHub Release from its
tag. The [Release workflow](.github/workflows/release.yml) removes the leading `v`
from the tag to set the plugin version, reruns the checks, publishes to
Marketplace, and attaches the root ZIP files to the GitHub Release. Use a new
version for each update. For example, `v0.1.12` publishes version `0.1.12` to the
default channel; `v0.1.12-beta.1` publishes to the `beta` channel. The tag determines
the Marketplace channel.
