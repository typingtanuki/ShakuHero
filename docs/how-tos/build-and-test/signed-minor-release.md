---

id: "signed-minor-release"
title: "Prepare a signed minor-release pull request"
revision: 1
trailingNewlines: 0
---

# Prepare a signed minor-release pull request

Run **Actions → Prepare signed minor release** manually and choose the branch to use as the PR base. The workflow increments Android `versionName` to the next minor version and increments `versionCode`, then creates or updates the `automation/minor-v<version>` pull-request branch. It builds and signature-verifies the release APK from that branch, and uploads `shakuhero-v<version>-signed-apk` as an artifact on the workflow run for 30 days.

Before the first run, add these repository Actions secrets: `ANDROID_KEYSTORE_BASE64` (one-line Base64 of the release JKS keystore), `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, and `ANDROID_KEY_PASSWORD`. For example, encode the JKS file with `base64 -w 0 release.jks` on Linux. Do not commit the keystore or put its credentials in the workflow. The release APK is signed with this key; retain a secure backup and use the key expected for app updates.

The signing job checks that the PR branch changes only the expected version fields before it loads the signing secrets. If the secrets are absent or the branch includes any other changes, the signed build fails.
