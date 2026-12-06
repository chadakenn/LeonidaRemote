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

1. Complete and privately record every required physical PS5 check in [the testing checklist](PS5_TESTING.md), including the production-signed update-in-place check. Emulator results do not satisfy this gate.
2. After physical validation, review release contents, distribution permissions, screenshots, and the public release notes. Change only production `versionName` from `0.6.0-dev` to `0.6.0`; retain application ID `dev.leonidaremote`, versionCode `600`, the permanent keystore, alias, and certificate fingerprint. Run the full validation suite and confirm CI passes on the reviewed commit.
3. Merge the approved candidate to `main` only after the physical evidence and CI review. In Actions select **Publish signed Android beta**, choose branch `main`, and set `physical_ps5_validated` to true only after the checklist is complete.
4. The workflow audits files, tests, builds, signs, verifies the pinned certificate, and publishes a versioned GitHub prerelease with the APK and `SHA256SUMS.txt`. It refuses development version names, missing secrets, or certificate mismatch. The release job never runs for pull requests.
5. Verify the published APK signature, certificate fingerprint, package/version and checksum. Install it over the existing permanently signed production app and confirm local data remains. A debug-signed test app may require a one-time uninstall; that does not establish production update behavior.

## Production update-in-place check

The permanent-certificate update test remains a release blocker. Create and transfer the `dev.leonidaremote` test APK through a private maintainer-controlled process, verify its package/version/certificate and checksum locally, then install it over the existing production app and check local data preservation. Do not place a production-signed APK in a public repository artifact: people with repository read access can download Actions artifacts. The release workflow stays restricted to `main` and requires the explicit physical-validation gate.

Never change or regenerate the permanent key. For later releases, use a new versionName and an increasing versionCode. Do not replace an existing release asset with another build.
