# ViceOnline invitation interface

ViceOnline is a two-player story-mode session in the original Misc menu. This note is the phone-side contract. It does not join a session, list sessions, or send a multiplayer command.

The implementation is `ViceInvite` in the protocol module. It builds and parses text only. The accepted text is the same password-free string the hub parser accepts.

## Limits established from the supplied archive

| Fact | Evidence | Phone behavior |
| --- | --- | --- |
| 2 players | Changelog, and the menu strings "Waiting for players" / "of 2" | Reject any invite that claims a roster or a third player |
| Sessions are not listed | Changelog: nobody can browse or count them | No directory, search, or count API |
| Create | Menu row "Create session (name, password)" | Console keyboard until the original author exposes the local operation below |
| Join | Menu row "Join session (ID, password)". The ID "is a number" | The phone may carry the number. The password stays on the console |
| ID width | Log format `session %08x` | Decimal integer `0` through `4294967295`. A shared link uses the canonical form, with no leading zeros except `0` |
| Password required by the menu | "a session needs a password" and "Wrong ID or password" | The combined error is not an oracle. The phone does not probe IDs |
| Chat | "Send message" opens the console keyboard | No phone chat command in this repository |
| Leave, nickname, host world, sync area, shared-world distance, friendly fire, teleport, bring player, name tag, map blip, waypoint share | Menu rows | Console only |
| NAT | Menu string "Could not connect (NAT)". Logs also say a peer is punching and a link can be "relayed" | Do not implement punch, UPnP, or a relay |
| Author session server | Strings: online is off when the pinned server key is missing; DNS falls back to a pinned address; a lost heartbeat of 15 seconds does not by itself end an established link | Do not extract, publish, or replace that server |
| Reconnect | No invitation token or resume API is documented | The same ID is entered again, and the password is typed on the console |
| QR | Not provided by the original menu | A QR picture may encode the password-free invitation below |

Loader self-test failure turns ViceOnline off. Both consoles need the v0.6 loader. External infrastructure is part of the original loader's session setup. The phone does not need a server to hand an invitation from one person to another.

## No external session API in v0.6

The supplied v0.6 archive has no documented or developer-supported external interface for hosting, joining, session status, or chat.

The check covered the loader text, the supplied readme, config, changelog, translation note, community-XML note, and the PC web-server sources:

- The loader contains one "Create session" row, one "Join session" row, one "Leave session" row, and one "Send message" row. Those are console menu actions.
- No `/api/` path appears in the loader or in those documents.
- No path under `/data/leonida` names a ViceOnline, session, or co-op file. Session state is not a settings file.
- The loader's `http` and `https` strings do not use a `session`, `join`, `chat`, `vice`, or `api` path segment.
- Strings that contain "companion" do not name a session or an HTTP route. One of them mentions a player, and the others do not name ViceOnline.
- The PC web renderer on port 9050 and the FTP file drop do not mention ViceOnline. `CONFIG.md` mentions co-op as a test setting that releases leave off. That mention is not an API.
- The language file and the root readme name ViceOnline. They do not describe a request format.

The loader's own session client remains inside the original menu. Its address, keys, and packet format stay unpublished. This repository does not speak that protocol, open a relay, or scan for sessions.

## Companion interface the original author could expose

This is a proposal for a small addition to the original menu. It is not implemented here, and a phone build must not pretend these operations exist.

The interface would be local to the console the person is using. Every mutating call would require the password that person types for that call. The result would describe only that console's current session. It would not list other sessions, check guessed passwords, or return a peer address.

| Operation | Input typed for this call | Result shown to this console's user |
| --- | --- | --- |
| Status | None | Outside a session, hosting, or joined. Player count from 0 to 2. Connection is direct, relayed, failed, or unknown. The session ID is included only when this console is the host. The password is omitted |
| Create | Session name and password | The new session ID. The password is omitted from the result, from logs, and from any invitation |
| Join | Session ID and password | Success, or one combined failure for a wrong ID or a wrong password |
| Leave | None | This console leaves its current session |
| Chat | Message text, and only while status says this console is in the session | Accepted or refused. The call does not return a transcript from any other session |

Until the original author ships that interface, create, join, leave, chat, and status stay on the console menu. An unavailable status is shown as unknown.

## Invitation format

The hub and this parser accept one string:

```text
leonidaremote://vice/join?v=1&id=123456
```

| Piece | Rule |
| --- | --- |
| Scheme, host, and path | `leonidaremote`, `vice`, and `/join` |
| Query | Exactly `v=1&id=` plus the canonical decimal ID. No extra field, no reordered field, and no percent-encoded ID |
| Fragment, user info, and port | Rejected. A password, label, host, relay, or roster cannot be attached |
| Whole text | At most 160 characters, with no spaces or control characters |
| Typed ID | `sessionId` accepts `0` through `4294967295` and removes leading zeros before `link` builds the string. `parse` accepts only the canonical link |

`0` and `4294967295` are valid. `000123` may be typed into `sessionId`, and the shared link then uses `123`. The console limits for the session name and password were not published. Those values are never part of the link.

Share the link or the ID. Tell the other person the password in person, and have them type it on the console Join session row. Do not put the password in the link, a QR payload, a log, or stored session notes. Do not upload the ID to a matchmaking service. Do not read `loader.log` to harvest an ID or a password.

## What the phone can automate

- Build, parse, and validate the password-free invitation.
- Tell the two people which console rows to use: create, then read the ID; join with that ID and the password; leave from "Leave session".
- Keep the password off the invitation and out of normal logs.

## Friends and matchmaking

Do not add a service that stores or lists session IDs. A local note may remember a display name and a session ID the user chose to keep. It must omit the password and must not present that note as proof the session is online. A later friend channel, if it is ever built, may carry this password-free invitation between two people who already chose each other. It must not enumerate sessions, check passwords, or open ports 9021, 744, 2121, or 9050. Until that exists, the invitation string itself is the whole sharing mechanism, and no extra infrastructure is required for it.
