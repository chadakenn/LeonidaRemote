# ViceOnline invitation interface

ViceOnline is a two-player story-mode session in the original Misc menu. This note is the phone-side contract. It does not join a session, list sessions, or send a multiplayer command.

The implementation is `ViceInvite` in the protocol module. It builds and parses text only.

## Limits established from the supplied archive

| Fact | Evidence | Phone behavior |
| --- | --- | --- |
| 2 players | Changelog, and the menu strings "Waiting for players" / "of 2" | Reject any invite that claims a roster or a third player |
| Sessions are not listed | Changelog: nobody can browse or count them | No directory, search, or count API |
| Create | Menu row "Create session (name, password)" | Console keyboard only |
| Join | Menu row "Join session (ID, password)". The ID "is a number" | Phone may carry the number. Joining stays on the console |
| ID width | Log format `session %08x` | Decimal integer `0` through `4294967295`, no leading zeros except `0` |
| Password required by the menu | "a session needs a password" and "Wrong ID or password" | The combined error is not an oracle. The phone does not probe IDs |
| Chat | "Send message" opens the console keyboard | No phone chat command |
| Leave, nickname, host world, sync area, shared-world distance, friendly fire, teleport, bring player, name tag, map blip, waypoint share | Menu rows | Console only |
| NAT | Menu string "Could not connect (NAT)". Logs also say a peer is punching and a link can be "relayed" | Do not implement punch, UPnP, or a relay |
| Author session server | Strings: online is off when the pinned server key is missing; DNS falls back to a pinned address; a lost heartbeat of 15 seconds does not by itself end an established link | Do not extract, publish, or replace that server |
| Reconnect | No invitation token or resume API is documented | The same ID and password are entered again on the console |
| QR | Not provided by the original menu | A QR picture may encode the invitation string below. The phone does not scan a console screen by itself |

Loader self-test failure turns ViceOnline off. Both consoles need the v0.6 loader. External infrastructure is part of the original loader's session setup. The phone does not need a server to hand an invitation from one person to another.

## Invitation format

```text
leonida://vice/join?v=1&id=123456789&label=Beach#pw=secret
```

| Piece | Rule |
| --- | --- |
| `v` | Required. Only `1` |
| `id` | Required canonical decimal session ID |
| `label` | Optional. At most 64 UTF-8 bytes. Not the session ID |
| `pw` | Optional. Only in the fragment, so it is not a query parameter. At most 128 UTF-8 bytes. Omit it when the friend will type the password |
| Other fields | Rejected. This includes `password`, `host`, `ip`, `port`, `relay`, `server`, and `roster` |
| Whole text | At most 2048 characters. No spaces or control characters |
| `toString` | Prints `password=redacted` or `password=absent` |

`label` and `pw` use percent-encoding. The console limits for the session name and password were not published; the numbers above are invitation limits, not a claim about the menu's maximum.

Share the ID, and the label if you want. Put the password in the fragment only when the person receiving it is meant to see it, such as a QR code shown in the room. Do not upload either value to a matchmaking service. Do not read `loader.log` to harvest an ID or a password.

A custom scheme can be claimed by another installed app, so the default share path should omit `#pw`. `ViceInvite` still accepts the fragment so an in-room QR can be validated and redacted in logs. The Codex hub uses a different, stricter text: `leonidaremote://vice/join?v=1&id=123456`, with no label and no fragment. The two strings are not interchangeable. Keep the hub format free of passwords.

## What the phone can automate

- Build, parse, and validate an invitation.
- Tell the two people which console rows to use: create, then read the ID; join with that ID and the password; leave from "Leave session".
- Keep the password out of query strings and out of normal logs.

## What stays on the console

Create, join, leave, chat, status, nickname, and every session option. There is no reviewed local file or command that performs those actions. An unavailable status is shown as unknown, not guessed from a log.

## Friends and matchmaking

Do not add a service that stores or lists session IDs. A later friend channel, if it is ever built, may carry an encrypted copy of an invitation between two people who already chose each other. It must not be able to enumerate sessions, check passwords, or open ports 9021, 744, 2121, or 9050. Until that exists, the invitation string itself is the whole sharing mechanism, and no extra infrastructure is required for it.
