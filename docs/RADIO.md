# Phone music and radio

The original v0.4b1 loader includes the LeonidaVI AirPlay-compatible receiver. In Mods > Radio, enable the custom phone music station directly, select it on the in-game vehicle radio wheel, and try Play local music or Stream phone audio. The app has a native experimental RAOP sender and optional receiver discovery. Android 10+ playback capture requires explicit OS consent; source apps may prohibit capture. No guarantee for arbitrary streaming services. Do not bypass restrictions.

Use the same trusted LAN. If the receiver is not available, check the original loader's prerequisites; it reports that kernel-copy support is needed for its receiver. Do not force the receiver flag. Google Cast is not implemented, and its official receiver SDK does not target PS5. Actual audio delivery still needs console testing.

The following sections retain technical implementation history; earlier external-only milestones do not describe the current UI.

## Native local WAV sender (experimental)

The actual loader symbol table and disassembly confirm default RTSP port 5000, PCM L16 mode (2048-frame buffer), RTP payload 96 with a 12-byte header, and big-endian stereo PCM decoding. The receiver accepts zero timing/control sender ports and optional encryption; the initial native sender uses unencrypted UDP on the confirmed private Wi-Fi subnet. It sends an RTSP OPTIONS/ANNOUNCE/SETUP/RECORD sequence, validates responses, streams paced 44.1 kHz stereo signed 16-bit WAV frames, and sends TEARDOWN on stop. It does not change the original loader. Packet size is 8204 bytes, so IPv4 fragmentation/loss on Wi-Fi remains a concern; no retransmission or clock synchronization is implemented. Requires hardware testing. No arbitrary streaming-app audio capture or metadata/artwork yet. Native sender is restricted to the visible page and user-selected local file. Use low in-game volume initially.

## Native Android playback capture (experimental)

The companion now also decodes supported local MP3/AAC/M4A/FLAC/WAV files and offers Stream phone audio on Android 10+. It requests OS playback-capture consent and uses a foreground mediaProjection service, streaming permitted media/game audio through the same RAOP sender. It does not record the microphone or save captured audio. Switch to the music app after granting consent; stop from LeonidaRemote or the system capture control. Apps may prohibit capture, and no restrictions are bypassed. This is AirPlay-compatible sending, not a Google Cast receiver. Console compatibility, latency and audio quality remain unverified.
