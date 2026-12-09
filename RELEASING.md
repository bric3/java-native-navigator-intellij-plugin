# Releasing

Initial Marketplace setup and the first manual upload are tracked in
[#1](https://github.com/bric3/java-native-navigator-intellij-plugin/issues/1).

Marketplace: [Java Native Navigator](https://plugins.jetbrains.com/plugin/37185-java-native-navigator).

## Versioning

- Choose versions manually: patch for fixes, minor for features, major for
  breaking changes. During `0.x`, use a minor bump for breaking changes.
- Keep the next version with `-SNAPSHOT` in `gradle.properties`. The tag
  `v0.1.12` makes CI override it with `-Pversion=0.1.12`.
- Use a new version for each publication.

## Release notes

Add a matching `[0.1.12]` entry to [CHANGELOG.md](CHANGELOG.md), keeping
`Unreleased` for later work. The plugin descriptor uses the entry matching the
plugin version and falls back to `Unreleased` when none exists.

## Release

1. Commit and push the release's changelog entry and sources to `main`. Wait for
   the Build workflow to pass.
2. From the clean, checked commit, create and push a signed tag, then publish
   its GitHub Release:

   ```shell
   git tag -s v0.1.12 -m "Release 0.1.12"
   git push origin v0.1.12
   gh release create v0.1.12 --verify-tag --title "0.1.12"
   ```

   Provide the changelog entry as release notes when prompted. Alternatively,
   after pushing the tag, use GitHub **Releases > Draft a new release**, select
   the existing tag, add the notes and choose **Publish release**.
3. Check the Release workflow: publishing the GitHub Release starts verification,
   Marketplace publication and ZIP attachment.
4. After Marketplace approval, verify the IDE update. Commit and push the next
   development version, for example `version=0.1.13-SNAPSHOT`.

For a beta, use `v0.1.12-beta.1` and mark the GitHub Release as a pre-release
(`--prerelease` with the CLI). The tag suffix selects the `beta` Marketplace
channel; plain versions use the default channel.
