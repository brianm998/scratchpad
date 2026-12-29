# 4384 — Sign macOS installers in Release

Keep signing opt-in for Package. Release enables it for tags and dry runs.
Ordinary CI receives no signing secrets. Require a single matching Developer
ID Application identity in a temporary keychain and remove it after signing.

Use Compose 1.8.2 for the app and embedded libraries. Its jar processor
signs both .jnilib (JNA) and .dylib (SQLite) entries. Use notarytool directly
on the final signed disk image so only the notarization step needs Apple
account credentials and can retrieve Apple's issues on rejection. Require
an accepted verdict and a validated staple before uploading the installer.
