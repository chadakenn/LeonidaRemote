# Console-stored payloads

Extends LOADER_DASHBOARD.md with the user's request to support either a console-resident or phone-resident ELF. Prefer the existing installed payload manager (PLDMGR) over another custom service.

Upstream: https://github.com/itsPLK/ps5-payload-manager
HTTP contract: https://github.com/itsPLK/ps5-payload-manager/blob/main/DEVELOPMENT.md
Background ELF loader: https://github.com/ps5-payload-dev/elfldr

PLDMGR documents an HTTP UI/API on port 8084, managed local payload storage under /data/pldmgr/payloads/local/, listing, explicit launch and upload actions. It relies on a separate ELF loader. The installed version and exact compatibility must be checked; current upstream is not evidence of the user's installed API.

Android requirements:
- Source selector: PS5 storage (preferred after configuration) or phone storage (existing fallback).
- Detect installed manager/version and list existing managed payloads using its documented read API. Let the user select and remember the actual returned payload identity. Never guess an absolute file path.
- Optional upload of the user's imported ELF through the manager's supported upload interface, then refresh the list and verify the saved identity; never overwrite silently.
- Explicit launch of the selected saved payload through the manager's documented API, without downloading it back to the phone.
- Preserve the existing direct ELF transfer option for compatible loaders. Do not silently fall back after an ambiguous launch, and do not auto-launch Leonida on game foreground detection.
- Require ps5debug readiness and manual confirmation of controllable story mode before either Leonida launch path. Keep request acceptance separate from verified menu initialization. Do not autoload Leonida at console startup.
- If the manager or background loader is unavailable, show the unmet prerequisite. Only use the user's trusted isolated LAN. PLDMGR's documented browser request checks are not LAN authentication; never forward these services to the Internet.
- Test both sources against mocks before console testing. Neither path has been tested on this user's PS5.

No third-party payloads are included. This is an Android feature specification, not a completed implementation.
