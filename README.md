<div align="center">
  <img src="docs/aurasona/logo.svg" width="64" alt="">
  <h1>Aurasona</h1>
  <p><strong>Spotify and YouTube Music in one Android player</strong></p>
  <p><a href="https://github.com/wjd557-arch/Aurasona/releases">Releases</a> · <a href="#getting-started">Getting started</a> · <a href="https://github.com/wjd557-arch/Aurasona/issues">Report an issue</a> · <a href="README.ko.md">한국어</a></p>
</div>

<table>
<tr><th width="33%">Home</th><th width="33%">Spotify style player</th><th width="33%">Apple music style player</th></tr>
<tr>
<td valign="top"><picture><source media="(prefers-color-scheme: dark)" srcset="docs/aurasona/dark.webp"><img src="docs/aurasona/light.webp" width="100%" alt="Speed dial, mini player and glass navigation"></picture></td>
<td valign="top"><img src="docs/aurasona/full.webp" width="100%" alt="Spotify-style player with shuffle and repeat"></td>
<td valign="top"><img src="docs/aurasona/lyrics.webp" width="100%" alt="Apple Music-style player showing a synced line and Sonos output"></td>
</tr>
</table>

Connect either service or both. Pick an album from **Speed dial**, find a track across your connected services, or start a station from Home. Tap the source below the artist in **Now Playing** to look for another version of the track.

<details>
<summary>Explore Home · Recommended Stations, Trending and Jump back in</summary>
<p align="center"><img src="docs/aurasona/stations.webp" width="340" alt="Artist radio stations, trending songs and recent albums"></p>
</details>

## Make the player yours

- **Choose a layout.** Keep shuffle and repeat at your fingertips in the Spotify-style player, or follow a line of synced lyrics in the Apple Music-style player. Both layouts work independently of the music source.
- **Choose the backdrop.** Fill the screen with album art or use Spotify Canvas when a clip is available.
- **Choose the audio source.** Set a playback priority or try an optional source add-on. Lossless playback depends on the recording, source and output device.

<table>
<tr><th width="33%">Playback source</th><th width="33%">Synced lyrics &amp; credits</th><th width="33%">Cast devices</th></tr>
<tr>
<td valign="top"><img src="docs/aurasona/source.webp" width="100%" alt="Playback source"></td>
<td valign="top"><img src="docs/aurasona/synced.webp" width="100%" alt="Synced lyrics &amp; credits"></td>
<td valign="top"><img src="docs/aurasona/cast.png" width="100%" alt="Cast devices"></td>
</tr>
<tr><td valign="top">Choose Spotify via Soloist or YouTube Music for just this track.</td><td valign="top">Follow the highlighted words and explore the album credits below.</td><td valign="top">Find Google Cast, Sonos and DLNA devices, or reconnect to the last speaker on first play.</td></tr>
</table>

## Getting started

**Upgrading from the 1.12 phone preview**

Install the signed 1.0.0 phone APK manually from Releases once. The preview compares version names and will skip 1.0.0. The Android version code increases from 67 to 68. Back up locally first. An in-place update requires the same package and signing key.

1. On **Android 8.0 or later**, open [Releases](https://github.com/wjd557-arch/Aurasona/releases) and choose a phone APK if available. The source archives contain code. If Android rejects an update because the signatures differ, export a local backup before uninstalling.
2. Sign in to YouTube Music or use Spotify web login for personalized recommendations. You can add the other service later.
3. Play a track and check the source under the artist. To play through Spotify itself, follow the optional setup below.

<details>
<summary>Set up Spotify playback with Soloist on ARM64</summary>

Spotify web login and Spotify playback are separate steps. Check that your account has the required Spotify Premium and developer access.

1. Open Spotify setup in Aurasona and copy the **Redirect URI** shown there.
2. Register an app in the [Spotify Developer Dashboard](https://developer.spotify.com/dashboard). Add the exact URI, select **Web API** and save.
3. Copy the **Client ID** into Aurasona and authorize your account. Leave the Client Secret in the dashboard.
4. If your account has access, create a separate [Soloist API key](https://developer.spotify.com/dashboard/soloist). Paste it into Aurasona and finish device registration.
5. If prompted, open the device picker in Spotify and choose **Aurasona** as the receiver.

Keep keys and login details out of screenshots, commits and issue reports.

</details>

## Listen on a network speaker

Connect your phone and speaker to the same local network. Tap the device icon on **Home** or in **Now Playing**, then choose a DLNA / UPnP device under **Audio output**. Select **This phone** to switch back.

**Why did the source change to YouTube?** Soloist plays Spotify audio on your phone. For DLNA, Aurasona needs a stream the speaker can open. It may find a matching recording on YouTube Music or another compatible source. If no match is available, the track may only play locally.

Tested setups include a Sonos Era 300 stereo pair, a first-generation Sonos Beam and a FiiO SR11. Format support varies by device.

## Project

Aurasona is an independently maintained Android client based on [BitChord](https://github.com/TeamBitChord/BitChord). Thanks to the original developers and contributors. See the [GNU GPL v3 license](LICENSE) and the copyright notices in the source.

Aurasona is independent of Spotify, YouTube, Google, Apple, Sonos and the BitChord team.

---

## 💛 Credits & Special Thanks

Aurasona is an independently maintained open-source project
built upon the work of the following projects.

| Project | Contribution | License |
| :--- | :--- | :--- |
| [BitChord](https://github.com/TeamBitChord/BitChord) | Original application foundation, core architecture, playback engine and user interface. | [GPL-3.0](https://github.com/TeamBitChord/BitChord/blob/HEAD/LICENSE) |
| [Square](https://github.com/Lelonio/Square) | Adapted Spotify Connect and Soloist integration code, including runtime components and device discovery. | [GPL-3.0-or-later](https://github.com/Lelonio/Square/blob/HEAD/LICENSE) |
| [Melo](https://github.com/aarush-io/melo) | Inspiration for immersive player design, playback controls and the listening experience. | [GPL-3.0](https://github.com/aarush-io/melo/blob/HEAD/LICENSE) |

Special thanks to the original developers, maintainers,
and contributors of these projects.

### Third-Party Components

[Third-party notices and licenses](THIRD_PARTY_NOTICES.md) · [Runtime sources and build notes](third_party/square-2.14.1/soloist/README.md)

Aurasona incorporates adapted components from
[Square v2.14.1](https://github.com/Lelonio/Square/tree/v2.14.1),
including its Soloist runtime integration.

These components include third-party libraries distributed
under their respective licenses, including LGPL-2.1-or-later
and GPL-3.0 with the GCC Runtime Library Exception.

For upstream implementation details and licensing information,
see the [Square Soloist runtime documentation](https://github.com/Lelonio/Square/blob/v2.14.1/soloist/README.md).

Spotify Soloist itself is downloaded separately from Spotify
and is subject to Spotify's applicable terms.

All original copyrights remain with their respective owners.
