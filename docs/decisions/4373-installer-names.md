# 4373 — Identify native installers by version and target

Callers of package.yml can supply a version for Gradle and the installer
filename. Omitting it keeps the project default in gradle.properties.

Upload each installer directly as `ScratchPad-<version>-<target>.<format>`.
The targets are `macos-arm64`, `macos-x64` (DMG), `windows-x64` (MSI) and
`linux-x64` (DEB). This lets both Mac downloads coexist and keeps runner
image numbers out of filenames when the build hosts change.
