# Leonida radio and Android

The v0.4b1 author announcement describes an AirPlay receiver named LeonidaVI, built into loader 1.7. In the original menu, Radio Menu > Custom station on the wheel enables the station. The author documents iPhone/iPad AirPlay output, track artwork/metadata, and car-radio behavior.

Android does not have a universal native AirPlay sender. For a first compatibility test use a local AirPlay sender such as [AirMusic](https://www.airmusic.app/) or [Lampan](https://f-droid.org/packages/com.egron.lampan/). With your own phone and receiver on the same trusted network, enable the original station and see if the sender discovers LeonidaVI. Test an authorized audio file first; no compatibility result has been recorded.

Potential native integration requires discovery of the actual receiver service (RAOP/AirPlay), compatible transport and negotiation, playback capture or an in-app player, audio timing and metadata. Android playback capture (API 29+) requires explicit user consent via MediaProjection, and individual music apps may disallow capture. See [Android playback capture documentation](https://developer.android.com/media/platform/av-capture). Do not bypass capture restrictions. A sender for permitted local media may be a simpler first milestone. No radio sender, receiver scan or capture permission has been added to LeonidaRemote in this update.

## Android companion approach (beta)

The supplied v0.4b1 loader (SHA-256 dd965f19b3da7ae409fa0b73bcfbbe11d144b419355d14400f0da5efde3a88f7) contains strings for LeonidaVI, _raop._tcp.local, RTSP, ALAC, PCM L16, metadata, volume, artwork, and /data/leonida/airplay_rx.log. These identify the existing receiver path, not proof of protocol compatibility. It also reports that the receiver needs kernel copies and will not start when using game memory via ps5debug alone. Do not change the loader or force its receiver flag.

The Radio page searches for the named RAOP advertisement and provides Lampan / AirMusic handoff. This is discovery and external sender integration, not an in-app sender. It needs a real console test. For Android, first try [Lampan](https://f-droid.org/packages/com.egron.lampan/) or [AirMusic](https://www.airmusic.app/). Playback capture is subject to app restrictions and user consent. Confirm audio and in-car fading; metadata and artwork are separate tests.

Google's [Cast SDK](https://developers.google.com/cast/docs/overview) supplies sender SDKs and Web/Android TV receiver applications, not a PS5 receiver implementation. Replacing the receiver would require a new console-side receiver and an integration with the original audio path. A native Android RAOP sender is preferable; assess a compatible licensed implementation before integrating it. No claim that arbitrary Spotify or YouTube Music playback is supported.

## Native local WAV sender (experimental)

The actual loader symbol table and disassembly confirm default RTSP port 5000, PCM L16 mode (2048-frame buffer), RTP payload 96 with a 12-byte header, and big-endian stereo PCM decoding. The receiver accepts zero timing/control sender ports and optional encryption; the initial native sender uses unencrypted UDP on the confirmed private Wi-Fi subnet. It sends an RTSP OPTIONS/ANNOUNCE/SETUP/RECORD sequence, validates responses, streams paced 44.1 kHz stereo signed 16-bit WAV frames, and sends TEARDOWN on stop. It does not change the original loader. Packet size is 8204 bytes, so IPv4 fragmentation/loss on Wi-Fi remains a concern; no retransmission or clock synchronization is implemented. Requires hardware testing. No arbitrary streaming-app audio capture or metadata/artwork yet. Native sender is restricted to the visible page and user-selected local file. Use low in-game volume initially.

## Native Android playback capture (experimental)

The companion now also decodes supported local MP3/AAC/M4A/FLAC/WAV files and offers Stream phone audio on Android 10+. It requests OS playback-capture consent and uses a foreground mediaProjection service, streaming permitted media/game audio through the same RAOP sender. It does not record the microphone or save captured audio. Switch to the music app after granting consent; stop from LeonidaRemote or the system capture control. Apps may prohibit capture, and no restrictions are bypassed. This is AirPlay-compatible sending, not a Google Cast receiver. Console compatibility, latency and audio quality remain unverified.
