# Animation browser (Kotlin handoff)

> Historical research snapshot for an earlier release. For the current v0.4b1 beta, see the [app guide](APP_GUIDE.md) and [direct migration notes](DIRECT_COMMAND_MIGRATION.md).

Import a user-selected original Leonida v0.3 beta ELF locally through an InputStream. AnimationLibrary.importElf validates exact size and SHA-256 before extracting 70,119 display entries from the embedded LAN1 tree (14 roots, 108,114 reachable nodes). It does not execute the ELF, perform network I/O, export runtime command parameters, or bundle the original resources. Node ordinals are local display IDs bound to the fingerprint, not execution arguments.

Search supports case-insensitive multiword matching over the breadcrumb path, exact category filtering, optional favorite IDs and paginated results (default 50, maximum 200). Truncated labels retain their original marker. Do import and searching off the UI thread; debounce query changes and discard stale search results. The current search is a bounded linear scan over pre-normalized text, not a database or inverted index.

AnimationFavorites stores up to 4096 local IDs in an app-private file, bound to the exact loader fingerprint. Use a single instance with context.filesDir.toPath().resolve("animation-favorites-v1.txt"), serialized on an I/O dispatcher. Invalid or incompatible data is rejected without replacing it. Atomic replacement is required; no silent fallback. Not a crash-durable backup or multi-process database.

Compose: search field, category filter, lazy list with stable node ID keys, path subtitle, favorite star, favorites-only filter, load-more pagination. Keep Play disabled: dictionary/clip execution semantics are still unresolved. No console playback, loop, stop, target or radius control verified. No changes to existing Compose or Grok's branch.

Host smoke test from repository root with kotlinc and Java, using user's original ELF:

    ROOT=android/protocol/src/main/kotlin/dev/leonidaremote/research
    kotlinc "$ROOT/AnimationLibrary.kt" "$ROOT/AnimationFavorites.kt" tools/animation-smoke/Smoke.kt -include-runtime -d /tmp/animation-smoke.jar
    java -jar /tmp/animation-smoke.jar /path/to/LeonidaLoader_v0.3_beta.elf

21 checks passed locally on the original ELF. The query walk matched 4488 paths and took approximately 32 ms in one host measurement; not an Android benchmark. Full Gradle build and physical phone/console tests pending.
