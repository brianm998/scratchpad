# 4384 — Sign macOS installers in Release

Keep signing opt-in for Package. Release enables it for tags and dry runs.
Ordinary CI receives no signing secrets. Require a single matching Developer
ID Application identity in a temporary keychain and remove it after signing.

Use Compose 1.8.2 for the app and embedded libraries. Its jar processor
signs both .jnilib (JNA) and .dylib (SQLite) entries. Use notarytool directly
on the final signed disk image so only the notarization step needs Apple
account credentials and can retrieve Apple's issues on rejection. Require
an accepted verdict and a validated staple before uploading the installer.

The temporary signing keychain must be on the user's keychain search list:
`man codesign` says a `--keychain` file "will not be searched to resolve the
signing identity's certificate chain unless it is also on the user's keychain
search list". `scripts/ci/import-macos-certificate.sh` prepends it to the
user list after the import, keeping every existing entry; the default
keychain is untouched and `security delete-keychain` takes it off the list
again. Because Compose writes codesign's own error output to
`desktopApp/build/compose/logs/createDistributable/codesign-*-err.txt` and
never prints it, the Package workflow has a step that prints each
`codesign-*` log in a group when the packaging step fails on macOS; it exits
0 when there are no logs and leaves the job red.
