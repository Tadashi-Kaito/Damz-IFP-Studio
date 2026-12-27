# Damz IFP Studio

Android-first animation workspace for GTA San Andreas IFP modding.

**Current version:** 0.1.0-alpha01  
**Application ID:** `net.damz.ifpstudio`  
**Minimum Android:** 6.0 (API 23)  
**Build:** Android Gradle Plugin 8.7.3, Kotlin 2.0.21, Gradle 8.9, JDK 17

## Current alpha features

- Open local files with Android Storage Access Framework (no broad storage permission).
- Check the `ANP3` header and safely scan recognizable chunk containers.
- Display detected `NAME` entries and a chunk directory for inspection.
- Export an unchanged copy of the imported source file.
- Create a local animation draft with FPS, frame count, selected bone labels and rotation keyframes.
- Save the editable draft as `.ifpstudio.json`.

## Important format status

This alpha is **not yet a game-ready IFP authoring tool**. The importer is a defensive, read-only chunk inspector; it does not yet decode GTA SA compressed quaternion/translation tracks or reconstruct the complete animation hierarchy. Draft projects are saved in Damz's JSON project format, not as `.ifp` files. The app intentionally does not generate a misleading or potentially corrupted IFP.

The next implementation milestones are:
1. Validate the ANP3 chunk tree against real GTA SA Android IFP samples.
2. Decode animation names, bone hierarchy, frame timing, and compressed tracks.
3. Add a skeleton/3D preview and interpolation.
4. Implement a round-trip-safe IFP writer and verify exported files in GTA SA Android.

## Build locally

Open this repository in Android Studio with JDK 17 and allow Gradle to sync. The CI workflow installs Gradle 8.9 directly and builds:

```bash
gradle --no-daemon assembleDebug
```

The debug APK is produced at `app/build/outputs/apk/debug/app-debug.apk`.

## GitHub Actions

Every push or pull request to `main` runs the Android build workflow. The workflow uploads debug and unsigned release APKs as an artifact named `Damz-IFP-Studio-v0.1.0-alpha01`.

## License

Project source is provided for modding development. Add a project license before redistributing third-party animation assets or libraries.
