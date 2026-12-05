# v0.6 integration review

The original archive is user-supplied and stays outside Git. [Static review metadata](../../compatibility/v06-static-review.json) records its exact fingerprints and resource bounds. No original loader/server code, resource labels, session service endpoints, keys or credentials are redistributed.

Grok's `feature/v06-analysis` commits `6b0a96c` and `8d507ac` supplied archive discovery, format research, boundary tests and interface findings. The selected analyzer, tests, inactive candidate and resource notes were integrated after comparison with the local original. The candidate remains `reviewed: false`; the runtime profile was reviewed separately and selects no v0.6 command adapter.

Independent checks established:

- The archive/loader/language fingerprints, Loader 1.9 and the 15,808,504-byte loader size.
- LAN1, LDT1 and LSP1 bytes match the reviewed v0.5b resources. Existing bounded parsers and verified resource/per-record favorite identities are reused.
- The separate LHM1 block has 11 groups, 1,729 rows and 2,526 links. The compiled reader validates group/row bounds and UTF-8 labels against the exact block fingerprint. It exposes only labels and version-scoped ordinal identities. Remaining fields/links are opaque. This reader requires an APK update; the current data-pack schema cannot supply new executable readers.
- Three v0.6 identity windows lie within the original embedded ELF's executable PT_LOAD and do not intersect RELR relocation targets. Synthetic dispatcher tests identify v0.6 without enabling older command adapters or readiness-field reads. Physical mapping/startup validation is pending.
- CONFIG.md and TRANSLATING.md establish the config/ and lang/ paths. Migration belongs to the original loader; the app retains staged writes, backups, readback and existing-file preservation.
- The changelog establishes two-player private sessions. Original text establishes numeric IDs, and the `session %08x` log format supports the 32-bit envelope bound. These facts do not validate a session server, an authentication flow, a live status API or command forwarding. IDs are never probed by the phone.
- XML_COMMUNITY.md supplies five complete managed file families. The separately checked original writer template establishes `Teleports` version 2 with `Location` name/author metadata. Other teleport data remains opaque. No coordinate schema was inferred from unrelated map formats.

The active invitation format is the credential-free `leonidaremote://vice/join` scheme described in [ViceOnline](../VICEONLINE.md). The app has no production console-session adapter. Private sharing uses Android's chooser; QR generation/decoding and local friends/session records require no service or account. `ViceDirectoryService` and `ViceConsoleIntegration` reserve optional future service/console boundaries without starting networking or granting capabilities.

Android Expat rejected the optional JAXP secure-processing flag during emulator import. The implementation uses explicit independent input/tree limits, lexical DTD/entity/CDATA rejection, mandatory disabled external-entity features and a rejecting resolver. A valid XML import and a DTD/entity rejection were then verified on Android. The original XML bytes survived export with an identical SHA-256.

Garage XML, existing customization/character/animation catalogs, IPL labels and Player library management provide useful browsing/management. Separate wrap/livery tables, full interior runtime fields, expanded bodyguard/walking controls, performance telemetry, TV and browser control remain unvalidated. The original PC web renderer is a picture transport and does not establish gameplay or ViceOnline control. Current author documentation supports manual setup guidance only.
