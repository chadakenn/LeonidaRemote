# 0.3.0 consolidated beta

[Release notes](RELEASE_NOTES.md) · [Signing](SIGNING.md) · [Checklist](RELEASE_CHECKLIST.md)

The goal is a single versioned APK, followed by issue-driven updates. Build #335 passed CI; it includes automatic category loading, one-tap model/weapon actions, shared local resource import and fewer confirmation steps. The next beta also moves God Mode into Player controls.

Original resource counts: 327 vehicles, 1,664 character models, 111 weapons, 70,119 animation dictionaries, 13,412 catalog objects, 377 effects and 2,129 destinations. Live controls include 152 typed settings plus God Mode. Catalog availability and automated tests do not establish actual gameplay behavior.

Direct mapped game commands use the original script, not a PBS controller. Remaining experimental areas include dynamic animation/wardrobe/entity actions, object spawning and audio receiver compatibility. Original scaling is temporary; native Google Cast and unrestricted object names outside the catalog are not supported.

Release workflow is configured for a permanent signing key, a pinned certificate fingerprint and versioned prerelease publication. Repository secrets, visibility, distribution review, and the actual release run remain maintainer-controlled. See SIGNING.md.
