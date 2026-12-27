# Damz IFP Studio

Android-first animation workspace for GTA San Andreas IFP modding.

**Current version:** 0.1.0-alpha01  
**Application ID:** `net.damz.ifpstudio`  
**Minimum Android:** 6.0 (API 23)  
**Build:** Android Gradle Plugin 8.7.3, Kotlin 2.0.21, Gradle 8.9, JDK 17

## Current alpha features

- Open local files through Android Storage Access Framework (no broad storage permission).
- Parse ANP3 package header, animation names, bone/sequence records and keyframe payloads.
- Read the four ANP3 frame record variants: uncompressed/compressed, with or without translation.
- Decode compressed quaternion, delta-time and root-translation values into inspectable keyframe data.
- Display animation names, bone names/IDs, track type, frame counts and the first keyframe sample.
- Export an unchanged copy of the original imported file.
- Create a local animation draft with FPS, frame count, bone labels and rotation keyframes.
- Save editable drafts as `.ifpstudio.json`.
- Run synthetic parser tests in GitHub Actions.

## Format coverage and safety

The current reader targets **GTA SA ANP3**. It is bounds-checked and read-only. It does not yet support the legacy tagged ANPK reader, DFF skeleton/model loading, a 3D character preview, or a writer that turns draft keyframes into a game-ready IFP. An imported source can be exported unchanged, but draft JSON is not an IFP file.

ANP3 track record types:
- `1`: uncompressed rotation
- `2`: uncompressed rotation + translation
- `3`: compressed rotation
- `4`: compressed rotation + translation

Compressed rotation uses signed 16-bit components scaled by 4096; delta time uses 60; translation uses 1024. ANP3 frame records are stored as quaternion, delta time, then optional translation.

The reader's structure and record layouts are based on the publicly documented GTA SA format and the reverse-engineered GTA SA animation loader. See:
- https://github.com/gta-reversed/gta-reversed/blob/master/source/game_sa/Animation/AnimManager.cpp
- https://github.com/gta-reversed/gta-reversed/blob/master/source/game_sa/Animation/AnimSequenceFrames.h
- https://thegta.wiki/wiki/ifp/

## Next milestones

1. Validate the reader against additional real Android ANP3 files and known expected animation/track counts.
2. Add ANPK legacy parsing.
3. Add editable import-to-draft mapping and per-bone quaternion editing.
4. Add a DFF/skin skeleton loader and 3D preview.
5. Implement an ANP3 writer and round-trip tests before exposing IFP export for edited animations.

## Build locally

Open this repository in Android Studio with JDK 17 and allow Gradle to sync. To run parser tests and build APKs:

```bash
gradle --no-daemon clean testDebugUnitTest assembleDebug assembleRelease
```

The debug APK is produced at `app/build/outputs/apk/debug/app-debug.apk`.

## GitHub Actions

Every push or pull request to `main` runs parser unit tests and builds debug/release APKs. The workflow uploads APKs as the artifact `Damz-IFP-Studio-v0.1.0-alpha01`.

## License

Project source is provided for modding development. Add a project license before redistributing third-party animation assets or libraries.
