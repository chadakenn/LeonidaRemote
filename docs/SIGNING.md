# Permanent Android release signing

The public beta must use a single privately controlled signing key for every version. CI debug APKs are temporary and cannot reliably update each other. Never commit a keystore, password, or base64 key to GitHub, a chat, an issue, or a build artifact.

## One-time maintainer setup (Windows PowerShell, Java 17 and GitHub CLI)

Run this on your trusted computer. Store the keystore in a private folder outside the repository, with a protected offline backup. Choose a strong unique password when prompted. Do not overwrite an existing release key.

```powershell
$repo = "chadakenn/LeonidaRemote"
$key = Join-Path $HOME "LeonidaRemote-release.p12"
if (Test-Path $key) { throw "Existing key found. Do not overwrite it." }
keytool -genkeypair -storetype PKCS12 -keystore $key -alias leonidaremote -keyalg RSA -keysize 3072 -validity 10000 -dname "CN=LeonidaRemote"
if ($LASTEXITCODE -ne 0) { throw "Key generation failed" }
gh auth status
[Convert]::ToBase64String([IO.File]::ReadAllBytes($key)) | gh secret set ANDROID_RELEASE_KEYSTORE_B64 --repo $repo
gh secret set ANDROID_RELEASE_PASSWORD --repo $repo
keytool -list -v -storetype PKCS12 -keystore $key -alias leonidaremote
```

Enter the keystore password at the secret prompt. PKCS12 uses the same password for the key and store. Copy the **SHA256 certificate fingerprint** (not the file hash) shown by keytool, and set the repository variable:

```powershell
gh variable set ANDROID_RELEASE_CERT_SHA256 --repo $repo --body (Read-Host "Certificate SHA256")
```

Alternatively use [Actions secrets and variables](https://github.com/chadakenn/LeonidaRemote/settings/secrets/actions) for the two secrets and one variable. Never disclose either secret. Only the fingerprint is public information.

## Publish

1. Review release contents, third-party distribution permissions and screenshots before publishing. The project is independent, and does not grant rights to the original loader or game assets.
2. Complete the physical PS5 installation, selected-version startup and gameplay checks in [the testing checklist](PS5_TESTING.md). Merge reviewed changes to main after CI passes. In Actions choose **Publish signed Android beta**, Run workflow, branch main, and confirm the physical validation input only after those checks pass.
3. The workflow tests, builds, signs, verifies the certificate pin, and publishes a versioned GitHub prerelease with APK and SHA256SUMS.txt. Missing secrets or certificate mismatch abort publication. The release job never runs for pull requests.
4. Check the published release and download it to a test phone. Debug builds signed with a different key need one final uninstall; future signed releases update in place when the application ID, key and increasing versionCode are retained.

Increment versionName and versionCode for each release. Keep the same key and fingerprint; losing the key prevents normal updates. Do not replace an existing release asset with another build.
