# Building AbsentMotion

From a fresh checkout to a running Android app and the release files. The project is a Kotlin/Compose user interface
with a C++ engine on top of Skia, which is built from source.

> macOS builds and the Debian CI build are supported. A fresh checkout still needs the SDK, NDK, JDK and native libraries described below.

## 1. What you can build, and where

The repository has `shared/` (the Kotlin UI, the C++ engine, assets and texts), `android/` (the Android app, Gradle module
`:app`) and `third_party/` (the native libraries: Skia, ncnn, whisper.cpp and others).

The Android app (`android/`) builds to one universal APK holding all three ABIs — `arm64-v8a`, `armeabi-v7a` and `x86_64` —
for Android 8 and newer (section 6). The maintainer builds it on macOS (Apple silicon).

The build scripts support macOS and Linux with the Android NDK. CI builds the universal APK on Debian. Windows hosts are not supported.

## 2. Disk space

About 15 GB free (Skia with its dependencies, the Gradle cache, the Android SDK and NDK).

## 3. Tools to install

| Tool | Version | Used for |
|---|---|---|
| JDK | **21** | Gradle and Kotlin. A newer JDK (Homebrew's default is 27) does not work with the Android Gradle Plugin. |
| Android SDK | platform **37** (`android-37.0`), build-tools **37.0.0** | The Android app (`compileSdk = 37`). Install with Android Studio's SDK Manager or the command-line SDK tools. |
| Android NDK | **30.0.16248370** (r30) | The engine for Android (`ndkVersion` in `android/build.gradle.kts`). |
| CMake (Android SDK package) | **3.31.6** | Pinned in `android/build.gradle.kts` for the Android engine. |
| Ninja | any recent (1.13 used) | Skia (`ninja` must be on `PATH`). |
| Python | 3 | The Skia dependency sync and the helper scripts in `tools/`. `tools/check.sh` also needs the packages `numpy`, `Pillow` and `fontTools`. |
| C++ compiler | `clang++` (the Xcode command line tools, or the `clang` package) | The host tests in `tools/check.sh`. |
| git | system | Fetching Skia and its dependencies. |

The Gradle wrapper downloads **Gradle 9.8.2** itself. The build files pin the Android Gradle Plugin 9.4.1, Kotlin 2.4.21
and the Compose BOM 2026.09.00.

**Homebrew:**

```
brew install openjdk@21 ninja
```

**JDK.** Set `JAVA_HOME` to JDK 21. The scripts in `tools/` source `tools/env.sh`, which takes a JetBrains Runtime 21 when
one is installed, otherwise `JAVA_HOME` if set, and otherwise looks for a JDK 21 (including Homebrew's).

**Android SDK location.** Create `local.properties` in the project root (it is git-ignored):

```
sdk.dir=/path/to/Android/sdk
```

Set `ANDROID_NDK` to the NDK directory if it is not at `~/Library/Android/sdk/ndk/30.0.16248370`.

## 4. Third-party sources in `third_party/`

| Directory | What | State |
|---|---|---|
| `third_party/whisper.cpp` | whisper.cpp / ggml **1.9.5** (MIT), for on-device captions | Pinned git submodule; initialise it with `git submodule update --init --recursive`. |
| `third_party/ncnn` | ncnn **20261020** (BSD-3-Clause) with its glslang copy, the on-device AI runtime | Pinned git submodule with a nested glslang submodule; `git submodule update --init --recursive` fetches both. |
| `third_party/rife_warp` | The `rife.Warp` layer from rife-ncnn-vulkan (MIT) | Vendored copy, unchanged, with its licence. |
| `third_party/rnnoise` | RNNoise (BSD-3-Clause), for noise reduction | Vendored copy in the tree. Meant to become a pinned submodule; the upstream commit is not recorded yet. |
| `third_party/skia` | Skia | **Not in the repository** (git-ignored). Fetched by `tools/build_skia.sh`. |

Nothing else needs to be fetched by hand. The Whisper speech models and the AI Enhance and AI Smooth models are not part
of the build: the app downloads each one the first time it is used.

## 5. Skia

Skia is pinned to **branch `chrome/m156`, commit `95ee33d7ec7791ab9c071675710a14fe6408ae4f`**, plus two local patches
(`tools/skia-patches/vulkan-dst-read-copy.patch` for Graphite and `vulkan-ganesh-dst-read-copy.patch` for Ganesh, which
make the Vulkan back ends copy the destination for blend modes instead of reading it as an input attachment).

```
tools/build_skia.sh
```

What the script does, in order:

1. Fetches Skia into `third_party/skia` (if the directory is absent): a shallow fetch of the pinned commit or, if that
   fails, a shallow clone of the branch `chrome/m156`. It stops with an error if `third_party/skia` is not at the
   pinned commit.
2. Writes `DEPS.filtered`: Skia's dependency list without the parts an Android Vulkan build does not use (Dawn,
   ANGLE, SwiftShader, emsdk and others).
3. Fetches the pinned source dependencies with `tools/skia_sync.py`. Builds the pinned `gn` tool from source with `tools/build_gn.sh`.
4. Applies the patches in `tools/skia-patches/` if they are not applied yet.
5. Writes `third_party/skia/out/android-arm64/args.gn` (the NDK path plus `tools/skia-args.gn`), runs `gn gen` and
   `ninja`, then packs the path-operation objects into `libpathops.a` with the NDK's `llvm-ar` (from the host's `darwin-x86_64` or `linux-x86_64`
   directory).

`tools/build_skia.sh compat` builds the same Skia a second time with `ndk_api = 28` instead of the value in
`tools/skia-args.gn` into `third_party/skia/out/android-arm64-compat/` (about 180 MB), which the universal flavour links for `arm64-v8a`. The symbols it uses
only need Android 8, which `tools/api_floor.py --min 26` checks. `tools/build_skia.sh compat32` builds it for
32-bit ARM (`target_cpu = "arm"`, `ndk_api = 26`) into `third_party/skia/out/android-arm-compat/`, which the universal flavour links for `armeabi-v7a`.
`tools/build_skia.sh compat-x64` builds it for `target_cpu = "x64"` into `out/android-x64-compat/`
(about 180 MB), which the universal flavour links for `x86_64`.

**Output:** `third_party/skia/out/android-arm64/` holds the static libraries the Android engine links
(`libskia.a`, `libpathops.a`, `libskparagraph.a`, `libskshaper.a`, `libskunicode_core.a`, `libskunicode_icu.a` and the
libraries of Skia's own dependencies). `shared/cpp/CMakeLists.txt` reads them from there.

**The pin.** If the script stops because `third_party/skia` is at another commit, check out the pinned commit in it
(`git -C third_party/skia fetch --depth 1 origin 95ee33d7ec7791ab9c071675710a14fe6408ae4f` and
`git -C third_party/skia checkout FETCH_HEAD`) and run the script again.

If Skia's server refuses to fetch the commit by hash, the script falls back to the tip of the branch and stops if that
is another commit.

## 6. Android app

```
./gradlew :app:assembleUniversalDebug     # debug APK: the one universal build for every Android device (needs the three compat Skia builds first)
./gradlew :app:assembleUniversalRelease   # release APK of the universal build
```

Gradle runs CMake for you (`externalNativeBuild`): it builds the engine (`libamengine.so`), the speech library
(`libwhisper_jni.so`, from `third_party/whisper.cpp`), the AI runtime (`libabsent_ai.so`, ncnn from `third_party/ncnn`
with the layer in `third_party/rife_warp`) and RNNoise (from `third_party/rnnoise`), for all three ABIs (`arm64-v8a`, `armeabi-v7a`, `x86_64`).
Skia from section 5 must be in place first.

The universal APK holds all three ABIs, so it installs on 64-bit ARM phones, 32-bit ARM phones and x86_64 Chromebooks
and emulators alike; Android loads the libraries for the device's own ABI and ignores the rest. CMake picks the matching
compat Skia output (`out/android-arm64-compat`, `out/android-arm-compat` or `out/android-x64-compat`) by `ANDROID_ABI`. On x86_64 the engine's NEON paths (`absent_bg`) fall back to
plain C++, `libwhisper_jni.so` uses the x86_64 baseline (SSE4.2) and `libwhisper_jni_fast.so` is built with AVX2, FMA and F16C and is only
loaded when the CPU has them (`nativeFastCaptionCpu`); ncnn picks its SSE, AVX, FMA and AVX-512 code at run time (its int8 and bf16 variants are off, as on ARM). The Video Downloader stays
off on x86_64 because its Python bundle is aarch64 only. The emulators on Apple silicon cannot run x86_64: check the APK with
`tools/apk_check.py` and `tools/api_floor.py --abi x86_64`, and test it on an x86_64 machine (a ChromeOS or x86_64 Android emulator on a PC).

Outputs: `android/build/outputs/apk/<flavour>/<type>/app-<flavour>-<type>.apk`, for example `android/build/outputs/apk/universal/debug/app-universal-debug.apk`. The universal flavour adds its own offline background remover (`android/src/universal`).

- **Requirements of the app:** Android 8 (API 26) or newer (`minSdk = 26` in the universal flavour), `targetSdk = 37`,
  any ABI — the universal APK carries `arm64-v8a`, `armeabi-v7a` and `x86_64` — Vulkan 1.1 or OpenGL ES 3.0 (`tools/api_floor.py` lists the Android version the native libraries need).
- **Release signing:** `assembleUniversalRelease` signs with the key named in a git-ignored `signing.properties` in the project root
  (`storeFile`, `storePassword`, `keyAlias`, `keyPassword`); without that file the release APK is left unsigned (`app-<flavour>-release-unsigned.apk`),
  and you sign it yourself with `apksigner`. Debug builds (`assembleUniversalDebug`) are signed with the debug key for your own phone. Make a release key with
  `keytool -genkeypair -v -keystore release.jks -alias absentmotion -keyalg RSA -keysize 4096 -validity 10000` and never
  commit it.
- **The Universal build (`universal`):** the one Android build, for Android 8 and newer (`minSdk = 26`) on every ABI. It uses the universal
  sources and assets under `android/src/universal`, links the API 28
  Skia (CMake option `AM_COMPAT`), and gates the features it leaves out with `Tier` (`shared/kotlin/app/absentmotion/Tier.kt`: every `Feature`
  says whether it is in Universal; left-out ones are shown locked with "Needs Android 13 (Latest version)"). Below Android 13 video export renders
  into its own GPU buffer and copies it into the encoder with OpenGL ES (`encoder_copy.cpp`), because the encoder's input surface cannot always be a
  Vulkan swapchain there; with the OpenGL back end the engine draws into the encoder's surface directly at every Android version. Below Android 9
  `Image.getHardwareBuffer` does not exist, so the video decoder gets its frames from the NDK `AImageReader` (`cpp/ndk_images.cpp`,
  `media/DecodedFrames.kt`), whose `AImage_getHardwareBuffer` works from Android 8; Vulkan 1.1 functions are looked up at run time so the engine
  still loads where `libvulkan` is older. `tools/api_floor.py --min 26` checks its native API floor and `tools/compat/tier_check.py` checks the feature gating.
- **32-bit ARM:** the universal APK carries `armeabi-v7a` libraries built from the same sources; the NEON paths of `absent_bg` and the faster
  caption library are arm64 only, so 32-bit runs the portable code. Apple silicon cannot run 32-bit ARM, so emulators there cannot run it: check it
  with `tools/api_floor.py --abi armeabi-v7a --min 26` and `tools/apk_check.py`, and test it on a real 32-bit phone.
- **Drawing back ends:** the engine (`shared/cpp/engine.cpp`) starts Skia's Graphite on Vulkan 1.1. When Vulkan cannot start, or when
  **Settings**, **Graphics** is set to **OpenGL**, it uses Skia's Ganesh on OpenGL ES 3.0 instead (`Backend::kGaneshGL`: an EGL context with a
  1 x 1 pbuffer, window surfaces for the preview and the encoder, `eglPresentationTimeANDROID` for export timestamps, and
  `SkSurfaces::WrapAndroidHardwareBuffer` for encoder buffers). Video frames on OpenGL go through `gl_yuv.cpp` when the driver has
  `GL_EXT_YUV_target`: it samples the raw Y, Cb and Cr and converts them with the stream's own matrix and range, as the Vulkan path does, because some
  drivers (Adreno 610) read full-range BT.709 as limited range; without the extension the driver converts the frame. Before it draws it unbinds the
  sampler object on texture unit 0 and clears the instancing divisor of attribute 0, which Skia leaves behind (a mipmapped sampler from a
  zoomed-out picture makes the external texture incomplete, and the frame comes out solid green), and when the driver refuses the frame's
  EGLImage it returns nothing so Skia's own import draws the frame. On Vulkan the cached imported frames are handed back to the decoder
  (`VK_QUEUE_FAMILY_FOREIGN_EXT`, layout kept) after each copy, so the next use of the same buffer keeps its layout instead of starting again from
  `UNDEFINED`. Debug builds run both checks on the device with `--ez framecheck true` (log tag `AMFrames`: poisoned GL state, colours against the
  BT.709 values written into a YUV buffer, and the layout and queue of reused Vulkan frames); `--ei yuvpoison <bits>` keeps the poisoned state on
  for the whole run (1 mipmapped sampler, 2 mirrored wrap, 4 border wrap, 8 attribute divisor, 16 refused EGLImage). `EngineThread.startEngine` tries the preferred back end first and the other second, and
  the setting restarts the engine through the same path as GPU-loss recovery. Optical flow, Smooth, motion blur and Datamosh take a `GpuContext`
  (`interpolation.h`) and run on either back end. On OpenGL `Tier.openGl` locks AI Smooth, AI Enhance, AI background removal 2.0 and Optical flow
  High ("Needs a phone with Vulkan graphics"), and the AI models run on the CPU. Debug builds take `--ez gl true` on the launch intent to force OpenGL
  on a phone or emulator that has Vulkan. Test OpenGL on an emulator started with `-feature -Vulkan`; `python3 tools/gl_compare.py --work <folder>
  [--motions <folder of scene XML>]` renders every effect, text preset, test scene, extra scene and blend mode with both back ends on one emulator
  (debug build, Vulkan available) and writes `report.json` and `worst.png` with the pairs that differ. Known differences: the ray-marched 3D effects
  (Star Prism, Hex Prism) and noise effects such as VHS differ slightly between GPUs, and the emulators' own drivers get some video colours wrong
  (OpenGL: BT.709 decoded as BT.601; Vulkan on some images: swapped chroma), which `tools/video_color_check.py` shows.
- Install with `adb install -r <apk>`. Emulators work for development (arm64 image, Android 13 or newer gets every feature unlocked; Android 8 to 12 images
  run through OpenGL when the image has no working Vulkan; `tools/smoke_check.py` renders a still on whichever device `ANDROID_SERIAL` names).
  `AM_PACKAGE=<app id>` points the device tools at a debug copy installed under another app id (an `applicationIdSuffix`), so a
  device that has the real app can be tested without touching it.
- **A test copy beside the real app:** add `-PamTest=true` to any Android build (for example
  `./gradlew -PamTest=true :app:assembleUniversalDebug`). The APK is `app.absentmotion.test`, named **AbsentMotion Test**, with `-test` after the
  version. It installs next to the normal app with its own projects and settings, so a test build never touches the real one, and it cannot
  update itself. Pair it with `AM_PACKAGE=app.absentmotion.test` for the device tools.

- **Assets in the APK:** the task `packLanguages` (`android/build.gradle.kts`) copies `shared/assets` into the APK without the translated help pages
  and effect names, and adds one gzip pack per language (`assets/langpacks/<tag>.pack`), which the app unpacks the first time that language is
  used. The universal flavour uses `packLanguagesCompat`, which also lays `android/src/universal/slow-assets` over that copy: the 12 fps versions of
  the moving effect pictures, which `tools/effect_thumbs.py` writes next to the 30 fps ones in `shared/assets/effects/thumb`. A unit test
  (`EffectPackTest`) fails when a moving picture has no 12 fps copy, and `tools/apk_check.py` refuses an APK without language packs, with
  translated pages outside their pack, or a universal APK that carries a 30 fps picture. `tools/effect_thumbs.py` saves every picture again at a
  slightly lower quality when its bytes happen to spell a word that `tools/publish_check.sh` refuses.
- **Baseline profile:** `android/src/main/baseline-prof.txt` names the app's own classes that run when the app starts, a project opens and the
  editor is used: one `HSPL<class>*;->**(**)**` rule and one `L<class>*;` rule for each outer class under `app/absentmotion`. The Android
  Gradle plugin merges it with the profiles the libraries bring and puts the result in the APK (`assets/dexopt/baseline.prof`), and the phone
  compiles those methods ahead of time instead of interpreting them (in the background after the first start; it costs about 13 MB of storage
  for compiled code). To refresh the list, install a release build on a rooted emulator, run
  `adb shell cmd package compile --reset app.absentmotion`, use the app (start it, open a project, play, select a layer, open the panels and the
  **+** menu, export, visit the Home tabs and Settings), save the profile with `adb shell kill -USR1 <pid>` and dump it:
  `adb shell cmd package dump-profiles --dump-classes-and-methods app.absentmotion` on Android 14 (it prints where it saved the text), or
  `profman --dump-classes-and-methods --profile-file=/data/misc/profiles/cur/0/app.absentmotion/primary.prof --apk=<base.apk> --dex-location=<base.apk>`
  on Android 8.1. Write the two rules for every outer class under `app/absentmotion` in the dump. A rule for a class that no longer exists
  does nothing.

The signing helper uses each APK's manifest minimum Android version and build-tools 37.0.0. `python3 tools/apk_check.py <apk> [<apk> ...]` checks signatures at every supported API through 37, resource-table and native-library packaging, ELF alignment (16 KB pages on arm64 and x86_64, 4 KB on 32-bit ARM), and matching app IDs, versions and certificates across the supplied APKs. Use `--unsigned` for unsigned CI output and `--libraries <folder>` to check only the 16 KB alignment of built `.so` files. Signed APKs must carry the release certificate pinned as `RELEASE_SIGNER` in `UpdateSource.kt`, the key the in-app updater accepts. This validates packaging; installation and runtime testing on emulators and real devices remain necessary.

## 7. Checking a change, and releases

`tools/check.sh [--quick|--full]` is the check to run before every commit; without an argument it is the full one. Both modes start, in the
background, the static checks (generated files up to date, translations, effect lint, every effect shader compiles, no comments, the publish
check, UI contracts, tool regressions, feature parity) and the host tests of the C++ code (cut-out clean-up, text animation, particles, warp,
easing, and on a Mac with the host Skia build the 3D pieces, crossing layers, Puppet Pin, Crop and Rays checks, which share one engine build in
`build/render_bench/current` that only compiles what changed). Both also build the three host libraries the unit tests load
(`tools/audio_dsp.sh --lib`, `tools/pivot.sh --lib`, `tools/tracker_check.sh --lib`). `--quick` then compiles `universal` and runs its unit tests. `--full` compiles `universal`, runs its unit tests and lint, and checks the native API
floor and page alignment of the release libraries (when they are not built it ends as INCOMPLETE with exit code 3).
Logs are in `build/check/`. Two runs can work in the same folder at the same time: each keeps its own results, and the second waits
while the first runs its Gradle build (a second Gradle build in the same folder deletes class files the first one is using). A check that cannot run on this machine prints a line that starts
with `skipped:` (the shader check needs `tools/sksl_check/build.sh` once, the publish check needs the private word list); in `--full`
any skipped check except the publish check ends it as INCOMPLETE with exit code 3.

The unit test tasks name what the tests read as inputs (the shared assets and texts, `testdata/`, the 12 fps pictures, the host libraries,
`version.properties`), so Gradle runs the tests again when one of those changes and skips them otherwise. A test that reads another file needs
its own `inputs` line in `android/build.gradle.kts` or `pc/build.gradle.kts`.

`tools/publish_check.sh` also refuses a commit or tag that is not signed as `AbsentMotion <noreply@absentmotion.invalid>` (commits made on
GitHub's website carry GitHub as committer), an attribution line (`Co-Authored-By:`) in a commit or tag message, a link whose target names a
refused word, and a file name it cannot read back (a quote, a backslash or a control character).

`tools/release.sh [patch|minor|major]` needs `signing.properties`. It bumps `version.properties` (with no argument it keeps the current
version), runs `tools/check.sh --quick` so that a missing changelog or a failing test stops it before the long builds, then on a Mac the
playback speed check (`tools/render_bench/run.py --base <last release tag> --playing --gpu --gate 1.15` draws the bench scenes on the GPU the
way the preview draws them while playing, with the last release's engine and the current one, and stops the release when a scene is more
than 15% slower; run it yourself after any change that adds work per frame), builds the release APKs
of the universal flavour (signed as described in section 6), runs the full `tools/check.sh` against that build, and then `tools/api_floor.py`,
`tools/apk_check.py` and `tools/publish_check.sh --apk` on every APK. When a step fails, a bumped version is put back. Results:

- `build/release/AbsentMotion-<version>-universal.apk` (the universal flavour: one APK for every Android device)

The in-app updater downloads the same universal APK on every device, whatever its ABI.

The `play` flavour ended with 4.4. Old Play installs cannot update in place; they install the universal APK by hand
(it must be signed with the release key).

## 8. CI and reproducible builds

`.github/workflows/build.yml` builds the universal APK in a Debian trixie container on pull requests,
manual runs and version tags. It installs JDK 21 and the pinned Android SDK, NDK and CMake, builds the three compat
Skia variants from source, checks the unsigned release APK with `tools/apk_check.py --multi-abi` and `tools/api_floor.py`
for every ABI, then rebuilds the release APK with apktool, signs it with the debug key and uploads the `universal-apktool`
artifact (and the plain Gradle debug build as `universal-apk`).

Two builds of the same commit must produce byte-identical unsigned APKs. Compare the downloaded artifacts with
`cmp first.apk second.apk` before a release. Keep the Gradle wrapper, Android plugin, Kotlin, NDK, Skia and native
source pins stable. The build disables VCS and dependency metadata and maps native source paths to stable values;
changes to those settings can break reproducibility. Release signing is a separate step.

Device scripts use only the device named by `ANDROID_SERIAL` (default `emulator-5554`). They are optional for the
build; use an emulator for development checks. `tools/smoke_check.py` runs
the smoke, memory-pressure, engine, device export, audio export, export and speed checks on one emulator and writes a JSON
report outside the repository. Make the emulators you need with Android Studio or `avdmanager`. RNNoise is still vendored and its upstream commit is not recorded.
