# Aurasona · Source and license notices

This inventory covers the application foundation and the Square runtime integration. Other dependencies retain their own terms. See the notices in individual files and the original projects.

## BitChord

Aurasona is an independent modification of [BitChord](https://github.com/TeamBitChord/BitChord) by the Aurasona contributors. Changes include network speaker output, Spotify integration, player layouts and localization. See the [GPL v3 text](LICENSE) and [dated revision history](https://github.com/wjd557-arch/Aurasona/commits/main/). Original copyrights remain with their respective holders.

## Square

Upstream [Square v2.14.1](https://github.com/Lelonio/Square/tree/d4a624329d7c83d0f444a03d1c2f678595d9e5d8) by Lelonio and contributors is distributed under GPL-3.0-or-later, with separate terms for third-party components. Aurasona uses the GPL v3 option for its adaptations.

Aurasona contributors adapted SoloistRuntime.kt, SoloistDownload.kt and ZeroConf.kt on 2026-12-30 for this app's playback and discovery. See the [originals](https://github.com/Lelonio/Square/tree/d4a624329d7c83d0f444a03d1c2f678595d9e5d8/app/src/main/java/dev/lelonio/square/playback/soloist) and the [integration](app/src/main/java/com/music/bitchord/ui/screens).

The [Android build](app/build.gradle.kts) selects these ARM64 libraries from the Square release. The terms vary by file.

| Libraries | Origin and terms |
| --- | --- |
| libsqlaunch.so, libsqpulse.so, libsqaudit.so, libsqguard.so | Square launch, audio and runtime helpers. [C sources and build notes](third_party/square-2.14.1/soloist/README.md), [GPL](third_party/square-2.14.1/LICENSE). |
| libsqld.so, libsqc.so, libsqm.so, libsqpthread.so, libsqdl.so, libsqrt.so | GNU C Library, Free Software Foundation and contributors. Debian arm64 glibc 2.41-12+deb13u5, including Square's changes to the loader and libc. [LGPL-2.1-or-later](app/src/main/assets/aurasona_licenses/LGPL-2.1.txt). |
| libsqgcc.so, libsqatomic.so | GNU Compiler Collection runtime libraries, Free Software Foundation and contributors. [GPL v3](LICENSE) with the [GCC Runtime Library Exception 3.1](app/src/main/assets/aurasona_licenses/GCC-exception-3.1.txt). |

The [Debian source package](https://snapshot.debian.org/package/glibc/2.41-12%2Bdeb13u5/) and Square's loader and libc modifications are both relevant to rebuilding the runtime. Consult the source bundle for the release you installed. The C helpers alone do not include glibc.

Spotify Soloist itself is obtained separately from Spotify on the device and is subject to Spotify's terms.

## Melo

Thanks to [Melo](https://github.com/aarush-io/melo) for player design inspiration. This acknowledgement describes the design reference. It does not assign ownership of shared upstream code.

## Distribution

License texts are also provided in the Android assets under aurasona_licenses. The software is provided without warranty to the extent permitted by applicable law. See the individual license texts for details.

## ARM64 source archive

For releases using Square v2.14.1, look for `Aurasona-Runtime-Sources-2.14.1.zip` alongside the APK on the [matching release page](https://github.com/wjd557-arch/Aurasona/releases). SHA-256: `12928d55306623ceb9ce44f254a4aae91faaa6ce3e50e4a368dbda110e54ec40`.

This companion archive contains Debian glibc 2.41-12+deb13u5 and gcc-14 14.2.0-19 source packages, Square's helper sources, Debian notices and an ARM64 reproduction script. The [reference hashes](third_party/square-2.14.1/arm64.sha256) identify the 12 files selected from Square. The app source and build scripts must also be available for the release tag.
