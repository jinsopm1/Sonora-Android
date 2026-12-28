# Sonora Android

Android application port workspace for [Sonora](https://github.com/sonorahq/sonora).

## Status

**Foundation stage — not a playable build yet.** This repository is being prepared as a native Android client. The official shared engine lives in [sonorahq/sonora-core](https://github.com/sonorahq/sonora-core), in particular `crates/mobile`; the Android client must link the matching published UniFFI/Kotlin bindings and native libraries. A UI shell alone is not a substitute for that engine.

## Build

Requirements: JDK 17 and Android SDK (API 35).

```bash
./gradlew assembleDebug
```

The debug APK is produced at `app/build/outputs/apk/debug/app-debug.apk`.

## Planned integration

1. Pin a published `sonora-core` mobile package revision.
2. Add the generated Kotlin bindings and Android native libraries for supported ABIs.
3. Implement account/provider setup, library, search, queue and playback against the UniFFI API.
4. Add device playback/session tests before calling a release playable.

## Licensing

Sonora is GPL-3.0-or-later. This port must preserve upstream notices, include the applicable GPL license and provide corresponding source for distributed binaries. See [COPYING](https://github.com/sonorahq/sonora-core/blob/main/COPYING) and upstream repositories for their notices and third-party licenses.

This project is unofficial and is not affiliated with music services or the Sonora maintainers.
