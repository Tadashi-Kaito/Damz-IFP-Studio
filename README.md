# Damz IFP Studio

Android-first animation workspace for GTA San Andreas IFP modding.

**Current version:** 0.3.0-alpha04  
**Application ID:** `net.damz.ifpstudio`  
**Minimum Android:** 6.0 (API 23)  
**Build:** Android Gradle Plugin 8.7.3, Kotlin 2.0.21, Gradle 8.9, JDK 17

## Minimum device requirements

- **Android 6.0 (API 23) or newer** (`minSdk = 23` in the app build).
- **OpenGL ES 2.0 GPU support** for the 3D mannequin viewport.
- **RAM:** no fixed runtime minimum is enforced; 3 GB or more is a practical recommendation for smoother multitasking.
- **Storage:** keep at least 500 MB free as a practical allowance for the APK, imported animation files and saved projects; this is not an app-enforced threshold.
- **Internet:** not required for the core local editing workflow.

## Current alpha features

- Open each new or imported animation in a dedicated scene editor workspace with a quick return to the workshop.

- Open IFP and project files through Android Storage Access Framework.
- Parse GTA SA ANP3 package headers, animation names, bone/sequence records and keyframe payloads.
- Read all four ANP3 frame record variants: uncompressed/compressed, with/without translation.
- Decode compressed quaternion, delta-time and translation values.
- Inspect animation names, bone names/IDs, track types, frame counts and keyframe samples.
- Convert an imported ANP3 animation into an editable draft.
- Create, edit and delete Euler rotation keyframes with a touch timeline.
- Undo and redo the last 25 keyframe changes, including translation-track state.
- Duplicate a complete multi-bone pose to another frame with collision checks.
- Move a complete multi-bone pose to another frame atomically, with confirmation and Undo.
- Clear all keyframes on the selected frame, with confirmation and Undo.
- Duplicate a selected bone keyframe to another frame without silently overwriting an existing pose.
- Search keyframes by bone-name substring or exact frame number, with pagination applied to filtered results.
- Set optional per-track translation values and retain them in project JSON.
- Save and reopen `.ifpstudio.json` projects (version 1 and 2), with standalone schema validation and size/keyframe limits.
- Export a new experimental ANP3 IFP containing compressed rotation-only (type 3) and optional rotation+translation (type 4) tracks.
- Render a shaded, rotatable 3D humanoid mannequin in an OpenGL ES 2.0 viewport.
- Select reference bones by tapping the model, pinch to zoom, orbit the camera, and drag selected bones in pose-edit mode.
- Reflect selected-bone rotations in the keyframe editor and timeline.
- Interpolate rotations with shortest-path quaternion SLERP between keyframes while preserving continuous Euler readouts.
- Copy an imported IFP unchanged.
- Run parser and writer round-trip tests in GitHub Actions.

## Format coverage and safety

The reader targets **GTA SA ANP3** and validates record bounds before reading. The experimental writer produces one animation block per exported file. It supports compressed rotation and optional translation tracks, with 1/60-second time quantization and an export limit of 60 FPS.

This remains an alpha modding tool. ANPK parsing, DFF mesh/skeleton loading, exact model-specific bone hierarchy mapping, full 3D skin deformation, editing multiple animations while preserving an imported source pack, and game-tested compatibility across GTA SA Android builds are not complete. The included preview is a generated reference mannequin, not a loaded GTA SA DFF character. It is useful for drafting poses but does not reproduce model-specific skin weights or every GTA skeleton hierarchy. Every exported IFP must be tested in-game before being used in a released mod.

ANP3 frame types:
- `1`: uncompressed rotation
- `2`: uncompressed rotation + translation
- `3`: compressed rotation
- `4`: compressed rotation + translation

Compressed quaternion components use signed 16-bit values scaled by 4096; delta time uses 60; translation uses 1024. Compressed frame records store quaternion, delta time, then optional translation.

The format reader/writer is based on the documented GTA SA layout and reverse-engineered animation loader structures:
- https://github.com/gta-reversed/gta-reversed/blob/master/source/game_sa/Animation/AnimManager.cpp
- https://github.com/gta-reversed/gta-reversed/blob/master/source/game_sa/Animation/AnimSequenceFrames.h
- https://thegta.wiki/wiki/ifp/

## Next milestones

1. Validate new rotation/translation exports in GTA SA Android and compare more real Android ANP3 samples.
2. Add DFF frame hierarchy and model skeleton import.
3. Add a RenderWare DFF/Clump loader, extract the frame hierarchy and skin data, then bind imported IFP tracks to the exact DFF skeleton.
4. Add ANPK parsing and multi-animation/source-pack editing.
5. Expand interpolation and animation playback, then stabilize IFP export.

## Testing the alpha build

Follow the Indonesian smoke-test checklist in [`TESTING-ID.md`](TESTING-ID.md). Download the **debug APK** artifact for installation. The release APK from CI is unsigned and is provided only as a build output, not as the recommended install package. CI debug builds may use a different debug signing key on each run; uninstall an older CI debug build before installing a new one if Android reports a signature conflict.

## Build locally

Open this repository in Android Studio with JDK 17 and allow Gradle to sync.

```bash
gradle --no-daemon clean testDebugUnitTest assembleDebug assembleRelease
```

The debug APK is produced at `app/build/outputs/apk/debug/app-debug.apk`.

## GitHub Actions

Every push or pull request to `main` runs unit tests and builds debug/release APKs. The Actions run uploads two separate artifacts: `Damz-IFP-Studio-v0.3.0-alpha02-debug` (installable test APK) and `Damz-IFP-Studio-v0.3.0-alpha02-release-unsigned` (unsigned release output).

## License

Project source is provided for modding development. Add a project license before redistributing third-party animation assets or libraries.
