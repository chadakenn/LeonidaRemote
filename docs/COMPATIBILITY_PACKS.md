# Compatibility packs

LeonidaRemote can update release fingerprints and supported resource layouts independently of Android APK updates. Packs contain JSON data only. They cannot install plugins, scripts, native libraries, arbitrary memory writes, or executable command handlers. Existing command adapters remain part of the app and retain their runtime identity checks.

The built-in profiles are available without internet access. A downloaded pack is accepted only after its signature, envelope and profile schemas, release fingerprints, resource bounds and review state pass validation. Unknown signing keys and unreviewed candidates are refused. An invalid download leaves the current pack intact.

## Availability

This build pins the `maintainer-2026` RSA public key. Its SHA-256 fingerprint is `44e3db2a42e18386f7150755b8f191010253f357f950151e2c19988bf6935c57`. The private key is held separately in the maintainer's local configuration directory with restricted access and must be backed up securely outside the repository. Compatibility pack signing is separate from permanent Android app signing; the APK signing configuration does not change.

Pack version 1 is prepared in `compatibility/packs/compatibility-pack.json`. Committing that signed data file does not publish a GitHub release. Until a compatibility release is published, checking GitHub can report that no pack is available; built-in profiles remain available offline.

Pack version 2 is prepared in `compatibility/packs/v2/compatibility-pack.json`. It carries v0.5b profile revision 2 for the reviewed tenth table, descriptor views and Player library. Each profile has an independent positive `revision` (default 1). The app chooses the highest reviewed revision for an original fingerprint, so an older cached pack cannot replace newer support bundled with an APK. A newer signed revision can still update that support independently. Rollback changes the selected pack; it does not downgrade compiled app code or newer bundled profiles.

## Publishing a pack

Use a dedicated GitHub release in `chadakenn/LeonidaRemote` tagged `compatibility-vN`, where `N` is a positive, increasing integer, and attach one asset named `compatibility-pack.json`. The release must be published and not marked prerelease. Checking packs does not check for or install an APK.

Prepare a pack locally with an existing external signing key:

```text
python tools/sign_compatibility_pack.py --openssl /path/to/openssl --private-key /private/location/maintainer-private.pem --public-key android/protocol/src/main/resources/compatibility/maintainer-2026-public.der --profiles android/protocol/src/main/resources/compatibility/profiles.json --pack-version 2 --key-id maintainer-2026 --output /staging/compatibility-pack.json
```

The signing tool validates reviewed profiles, schema bounds, fingerprints and command adapter restrictions, matches the private key to the pinned DER public key, signs the exact payload, and verifies its own signature before writing a new output file. It refuses to overwrite any existing output, accepts private keys only outside the repository, never generates keys, and never publishes. The current local helper expects a key accessible without an interactive passphrase prompt; keep it in protected external storage. Review and publication remain separate steps.

The UTF-8 envelope has exactly these fields:

```json
{
  "schemaVersion": 1,
  "keyId": "maintainer-key-1",
  "payload": "BASE64_OF_EXACT_PAYLOAD_BYTES",
  "signature": "BASE64_RSA_SHA256_SIGNATURE_OF_PAYLOAD_BYTES"
}
```

The decoded payload is UTF-8 JSON with exactly `schemaVersion` (currently `1`), `packVersion` (matching `N`) and `profiles` (one to 64 reviewed compatibility profiles). Sign the exact payload bytes using RSA PKCS#1 v1.5 with SHA-256 and a 2048-bit or stronger key; JSON whitespace matters because the raw bytes are signed. The verifier supports RSA keys up to 8192 bits. Do not include proprietary files, assets, archives, signing credentials or executable code in a profile or pack.

The envelope limit is 2 MiB and decoded payload limit is 1 MiB. Unknown schema versions, unknown fields, duplicate JSON members (including escaped equivalent names), duplicate profile identifiers, ambiguous loader fingerprints and unsupported adapters are refused. JSON nesting is bounded. The app fetches release metadata only from its fixed GitHub repository and follows asset redirects only to GitHub's HTTPS asset hosts.

## Offline use and rollback

Verified envelopes are cached in app-private storage using their SHA-256 hashes. An atomic index selects the active and previous packs. Every cache read repeats signature and profile verification. An interrupted install cannot select a partially written pack. If active cached bytes are damaged, the previous pack is used only if it also passes verification.

A damaged cache index is refused; built-in compatibility remains the fallback. The app does not silently reset the recorded highest installed version or select unreferenced cache files.

Rollback selects the previous verified pack without internet access. The highest installed pack version is retained, so a rollback does not permit an older downloaded pack to be installed again as an update. A subsequent update must be newer than every previously installed version. Profiles describe compatibility with the user's locally imported original resources; a pack does not supply those resources or prove the PS5 is running that release.

Static compatibility and successful unit tests do not prove gameplay behavior. Changed or uncertain command mappings require separate review and an app-supported, verified command adapter.

Pack version 3 is prepared in `compatibility/packs/v3/compatibility-pack.json`. Its v0.5b revision 3 selects the compiled `v05-basic` adapter for seven experimental boolean player/vehicle settings. It contains no code or command addresses. Older APKs without this adapter reject the pack rather than activating it; installing this implementation requires an APK update. A committed pack file is not automatically published as a GitHub release. Existing packs remain intact.

Pack version 4 is prepared in `compatibility/packs/v4/compatibility-pack.json`. It retains the v0.4b1 and v0.5b profiles and adds reviewed v0.6 original fingerprints and byte-identical shared resources with no command adapter. The APK update supplies the ViceOnline and Community Studio interfaces and version-aware console paths; data packs cannot add those implementations. Pack 4 is signed with the existing pinned key, not published. Original resources and private keys are never included.
