# Damz IFP Studio

Android-first animation workspace for GTA San Andreas IFP modding.

**Current version:** 0.2.0-alpha01  
**Application ID:** `net.damz.ifpstudio`  
**Minimum Android:** 6.0 (API 23)  
**Build:** Android Gradle Plugin 8.7.3, Kotlin 2.0.21, Gradle 8.9, JDK 17

## Current alpha features

- Open local files through Android Storage Access Framework (no broad storage permission).
- Parse ANP3 package header, animation names, bone/sequence records and keyframe payloads.
- Read the four ANP3 frame record variants: uncompressed/compressed, with or without translation.
- Decode quaternion, delta-time and root-translation values into inspectable keyframe data.
- Display animation names, bone names/IDs, track type, frame counts and first-keyframe samples.
- Export an unchanged copy of the original imported file.
- Create animation drafts with FPS, frame count, bone labels and Euler rotation keyframes.
- Save editable drafts as `.ifpstudio.json`.
- Export a new **experimental, rotation-only ANP3 IFP** from a draft.
- Run parser and writer round-trip unit tests in GitHub Actions.

## Format coverage and safety

The current reader targets **GTA SA ANP3**. It is bounds-checked. The experimental writer outputs a single ANP3 animation using compressed rotation-only tracks (frame type 3). It does not yet write root translation, preserve/modify an imported animation, or guarantee correct gameplay on every Android game build. Every exported IFP must be tested in GTA SA before being used as a released mod.

The app does not yet support the legacy tagged ANPK reader, DFF skeleton/model loading, a 3D character preview, or editing imported tracks. Draft JSON is a project format, not an IFP file.

ANP3 track record types:
- `1`: uncompressed rotation
- `2`: uncompressed rotation + translation
- `3`: compressed rotation
- `4`: compressed rotation + translation

Compressed rotation uses signed 16-bit components scaled by 4096; delta time uses 60; translation uses 1024. The ANP3 frame record layout is quaternion, delta time, then optional translation. The writer currently uses frame type 3 and 1/60-second time quantization, so export is limited to 60 FPS.

The format reader/writer is based on the documented GTA SA layout and reverse-engineered animation loader structures:
- https://github.com/gta-reversed/gta-reversed/blob/master/source/game_sa/Animation/AnimManager.cpp
- https://github.com/gta-reversed/gta-reversed/blob/master/source/game_sa/Animation/AnimSequenceFrames.h
- https://thegta.wiki/wiki/ifp/

## Next milestones

1. Test exported rotation-only IFPs in GTA SA Android and compare more real Android ANP3 samples.
2. Add root translation editing/export.
3. Add ANPK legacy parsing.
4. Add editing of imported animations and quaternion controls.
5. Add a DFF/skin skeleton loader, 3D preview and timeline playback.

## Build locally

Open this repository in Android Studio with JDK 17 and allow Gradle to sync. To run parser/writer tests and build APKs:

```bash
gradle --no-daemon clean testDebugUnitTest assembleDebug assembleRelease
```

The debug APK is produced at `app/build/outputs/apk/debug/app-debug.apk`.

## GitHub Actions

Every push or pull request to `main` runs unit tests and builds debug/release APKs. The workflow uploads APKs as the artifact `Damz-IFP-Studio-v0.2.0-alpha01`.

## License

Project source is provided for modding development. Add a project license before redistributing third-party animation assets or libraries.
