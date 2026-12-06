# Draft announcement: LeonidaRemote 0.6.0

This file is an unpublished draft for a later public post. It is not a GitHub Release. The publish workflow reads `docs/RELEASE_NOTES.md` only from `main`, and only after physical PS5 validation is confirmed. Do not post this text, merge it to `main`, or attach an APK.

---

LeonidaRemote 0.6.0 is ready for review as a private development build. Public installation still waits on a physical PS5 pass.

This update recognizes original Leonida v0.6 / Loader 1.9 beside v0.4b1 and v0.5b. One installer covers all three releases. Keep both is the default, and replacing a version asks for confirmation first.

ViceOnline now has its own Online tab, between Mods and Updates. You can share a private invitation, open an Android link, scan an image or use the live-camera scanner, keep local friends, and save a reconnect note. Image scanning was confirmed in user phone testing; live-camera decoding still needs physical verification. The original PS5 menu still hosts and joins the session. Automatic host, join, leave, status, and chat stay unavailable, and an invitation never carries a password or a console address.

Community Studio imports documented outfits, garage cars, model favorites, Spooner maps, vehicle builds, and version-2 teleport name and author metadata. You can preview, search, organize, favorite, back up, restore, export, and share those files. Validated XML can be transferred through the documented ftpsrv service on port 2121, then reloaded manually in the original menu. The transfer preserves existing files and verifies bytes by SHA-256; it does not apply the file. A full library stays within the 512 KiB index. Teleport coordinates stay opaque.

The IPL browser lists all 1,729 interior labels in 11 groups. Forty extra listings of repeated records stay in every group they belong to. Map actions stay disabled.

Favorites, signed compatibility updates, offline pack cache, and rollback remain. Compatibility pack 4 is prepared and is not published with this draft. v0.6 gameplay studios are browse-only until a reviewed command interface exists.

A saved original archive stays as the file you imported when the phone also has a loader from another release. The app keeps an additional v0.4b1 loader only when that legacy original is not already cached.

The private test build is `0.6.0-dev`. It is not the permanent public APK. See the draft changelog beside this file and the physical checklist in `docs/PS5_TESTING.md`.
