# The signing key

Android only installs an update if it is signed with the same key as the version already on the phone.
Make one key, once, and keep it for as long as the app exists.

**Never** put the key or its password in the repo, a chat or an email.

## 1. Make the key (on your PC, once)

In Android Studio, with this project open:

1. **Build > Generate Signed App Bundle or APK**, choose **APK**, then **Next**.
2. Under *Key store path*, choose **Create new**.
3. Save it somewhere outside this project as `tile-and-error.jks`.
4. Set a password, use `tileanderror` as the alias, and use the same password for the key.
5. Choose **OK**, then **Cancel**. The key is made, and GitHub does the building.

Keep a copy of the file and the password somewhere safe, such as a password manager.
If you lose them, you can't update the app on phones that already have it.

## 2. Turn it into text

In Windows PowerShell, in the folder with the key:

    [Convert]::ToBase64String([IO.File]::ReadAllBytes("$PWD\tile-and-error.jks")) | Set-Clipboard

The text is now on your clipboard.

## 3. Add the secrets on GitHub

In this repo: **Settings > Secrets and variables > Actions > New repository secret**.

| Name | Value |
| --- | --- |
| `KEYSTORE_BASE64` | the text from step 2 |
| `KEYSTORE_PASSWORD` | the password |
| `KEY_ALIAS` | `tileanderror` |

If you gave the key its own password, also add it as `KEY_PASSWORD`.

## 4. Release

Merge a pull request with a version in its title, such as `v1.0.0: ...`. About 20 minutes later the
APK is on the repo's **Releases** page.

The `.aab` file on the same page is for Google Play. Play re-signs apps with its own key by default, so someone
moving from the GitHub version to the Play version has to uninstall first: they should copy their code from
**Menu > Backup** before they do.

Already merged? Open **Actions > Release on merge**, choose the failed run, then **Re-run jobs**.
