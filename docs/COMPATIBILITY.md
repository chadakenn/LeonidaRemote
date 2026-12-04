# Leonida compatibility

LeonidaRemote checks the SHA-256 fingerprint of your original loader before selecting a compatibility profile. Renaming a file or changing its version label cannot make an unknown loader supported. Compatibility profiles contain resource metadata and capability declarations; they do not contain executable code.

| Original release | Loader version | Static resources | Android commands |
| --- | --- | --- | --- |
| v0.4b1 | 1.7 | Reviewed animation, object and first nine paged-data tables | Existing v0.4b1 controls retained with their current per-action experimental limits and runtime checks |
| v0.5b | 1.8 | Reviewed animation, object and first nine paged-data tables | Unsupported: original changelog removes the phone remote; no independently reviewed replacement mapping |
| Unknown or modified release | Any | Requires a reviewed profile and supported resource format | Blocked |

## What changed in v0.5b

Static analysis of the supplied originals verified that the animation and object resource bytes are identical across these releases. They contain 70,119 animation leaves and 13,412 objects in 103 groups. Their offsets inside the loader changed, which the compatibility profiles account for.

The paged data resource changed. Its first wardrobe table grew from 12,337 to 12,352 garment records. Tables 1 through 8 are byte-identical, including 1,404 outfit records, 1,664 character records, 1,563 places, 566 secrets and 377 effects. A tenth table was added; its record format has not been reviewed and it is unavailable in Android.

The original changelog also announces an MP3 player, AirPlay playback improvements, vehicle stance and traffic options, aimbot, paired animations, worn wardrobe items, UFO tools and VI-Patches. These announcements do not establish an Android command interface. Their Android controls remain unsupported until independent mapping and behavior validation are available.

The changelog removes the phone remote and several original menu functions, including inventory clearing, garage slots, automatic cutscene skipping, vehicle free-look, freeze, on-foot shoulder options, strong aim assist, auto-drive speed selections, the Test Menu and alternate GUI styles. LeonidaRemote does not reuse v0.4b1 addresses for v0.5b.

## Favorites and validation

Favorites retain their original release when an item's identity cannot be established across releases. Animation dictionary entries and object catalog entries can share identity when their complete resource fingerprints match. Similar names alone do not make two favorites equivalent. Saving, removing or browsing a favorite sends no command.

Static validation proves file identity and supported resource parsing. It does not prove a game effect, console connection or hardware behavior. Existing experimental v0.4b1 controls still require their original runtime verification. v0.5b's new gameplay features and additional data table remain unverified.

Use [Update Studio](UPDATE_STUDIO.md) to analyze later originals locally. [Signed compatibility packs](COMPATIBILITY_PACKS.md) can add reviewed metadata for formats already supported by the app without replacing the APK. New formats or executable behavior require an app update.
