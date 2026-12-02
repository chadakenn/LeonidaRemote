# Leonida radio and Android

The v0.4b1 author announcement describes an AirPlay receiver named LeonidaVI, built into loader 1.7. In the original menu, Radio Menu > Custom station on the wheel enables the station. The author documents iPhone/iPad AirPlay output, track artwork/metadata, and car-radio behavior.

Android does not have a universal native AirPlay sender. For a first compatibility test use a local AirPlay sender such as [AirMusic](https://www.airmusic.app/) or [Lampan](https://f-droid.org/packages/com.egron.lampan/). With your own phone and receiver on the same trusted network, enable the original station and see if the sender discovers LeonidaVI. Test an authorized audio file first; no compatibility result has been recorded.

Potential native integration requires discovery of the actual receiver service (RAOP/AirPlay), compatible transport and negotiation, playback capture or an in-app player, audio timing and metadata. Android playback capture (API 29+) requires explicit user consent via MediaProjection, and individual music apps may disallow capture. See [Android playback capture documentation](https://developer.android.com/media/platform/av-capture). Do not bypass capture restrictions. A sender for permitted local media may be a simpler first milestone. No radio sender, receiver scan or capture permission has been added to LeonidaRemote in this update.
