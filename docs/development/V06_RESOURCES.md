# v0.6 resource notes

Research snapshot from Grok commit `6b0a96c`. The active candidate now adds independently verified label browsing for LHM1; see [integration review](V06_INTEGRATION_REVIEW.md) and [validation](../V06_VALIDATION.md) for current implementation status.

These notes describe static files and menu behavior documented by the supplied v0.6 archive. They are not physical console results, and they do not add command mappings.

## Configuration directories

The changelog documents a move into:

| Path | Role |
| --- | --- |
| `/data/leonida/config/` | `config.json`, `garage.cfg`, `outfits.cfg`, `theme.cfg`, `layout.cfg`, `vipatch.cfg` |
| `/data/leonida/lang/language.json` | Translation. An old `/data/leonida/language.json` is still read |
| `/data/leonida/logs/` | `loader.log` and `menu.log` |
| `/data/leonida/xml/` | Community files. See [community XML](COMMUNITY_XML.md) |
| `/data/leonida/music/` and `/data/leonida/player/` | Unchanged radio folders |
| `/data/leonida/tv.m3u` | Television playlist |
| `/data/leonida/webrender.cfg` | Local web-render client configuration |

`config.json` still does not save co-op, online, or actions. Bodyguard toggles that are ordinary settings use the existing settings keys. ViceOnline session state is not a settings file.

## Static catalogs and menu-only actions

| Area | What the archive supports | Android contract |
| --- | --- | --- |
| Animation, wardrobe, outfit, place, effect and object catalogs | Byte-identical to v0.5b | Existing reviewed v0.5b display identities can be reused after a reviewed v0.6 profile exists. No new command |
| IPL and interiors | New `LHM1` block: 11 groups, 1,729 rows, 2,526 links. Separate from the changelog's 1,692 / 9-category sentence | Counts and fingerprint only. Loading a map stays on the IPL Menu |
| Garage | Old 10-slot `garage.cfg` plus one XML file per car | Parse and validate XML. Spawning stays on the Vehicle Menu |
| Wraps, liveries, paint, wheels | Changelog describes shop lists, including 551 wraps. No separate archive table was identified | Do not send a customization command |
| Vehicle handling inside a saved car | `0xFEEC....` part tags in garage XML | Metadata only |
| Bodyguards, walk styles, mission replay, performance overlay | Menu rows and a few saved bodyguard settings. Walk style is documented as 16 moods. Mission replay changes story data | Menu only. No new memory writes |
| Music | Existing `/data/leonida/player` MP3 flow | Unchanged. Rescan and playback stay on the console |
| Television | Local `tv.m3u`. HLS/MPEG-TS H.264 is the documented set | Do not fetch or launch streams from the phone |
| Web browser | Separate PC `LeonidaWebServer` on port 9050. `webrender.token` is the password. The supplied readme says to keep it on the home network | Not ViceOnline and not a gameplay command API. Do not publish port 9050 or the token |

The web-render server and the original FTP service are file or picture transports. They are not a remote command channel for v0.6 gameplay.
