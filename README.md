# DECtalk for Android

The classic **DECtalk** formant speech synthesizer — Dennis Klatt's Perfect
Paul, Beautiful Betty, and friends — running natively on **Android**, both as a
standalone app and as a **system text-to-speech engine** for TalkBack / Select
to Speak / any TTS client.

(Often confused with Stephen Hawking's voice, which was a Speech Plus CallText
5010 — same Klatt lineage, different synthesizer.)

The Android sibling of [DECtalk for Apple](../DECTalkApple), built the same way:
wrapping the [`dectalk/dectalk`](https://github.com/dectalk/dectalk) C engine
with the self-contained, statically-linked configuration from its
emscripten/WASM port.

## Architecture

```
libdectalk.so               ~90 dapi/src/*.c compiled with the NDK (gnu89)
        ▲                   + dtk_shim.c (clean C API) + dtk_jni.c (JNI bridge)
:dectalk (library module)   DECtalkSynthesizer: text → ShortArray / SampleSink PCM
        ▲                        ▲
DECtalk app (:app)          DECtalkTtsService (TextToSpeechService)
  speak box, voice, rate      registers 9 DECtalk voices as a system TTS engine
```

| Layer | Path |
|-------|------|
| Engine source list + patches | `engine/sources.txt`, `engine/patches/` |
| NDK/CMake engine build | `dectalk/src/main/cpp/CMakeLists.txt` |
| C shim (clean API over `ttsapi.h`) | `dectalk/src/main/cpp/dtk_shim.{h,c}` |
| JNI bridge | `dectalk/src/main/cpp/dtk_jni.c` |
| Kotlin wrapper + bundled dictionary | `dectalk/src/main/java/`, `dectalk/src/main/assets/` |
| Demo app + TTS engine service | `app/src/main/java/me/brynify/dectalk/app/` |
| Dependency bootstrap | `scripts/bootstrap.sh` |

The DECtalk engine sources and the `.dic` dictionary are **not** committed
(proprietary + large). `bootstrap.sh` fetches them.

## Getting started

```sh
git clone https://github.com/masonasons/DECTalkAndroid.git && cd DECTalkAndroid
./scripts/bootstrap.sh              # clones the engine, applies patches,
                                    # installs the dictionary asset
./gradlew assembleDebug             # build the APK (needs Android SDK + NDK 27)
./gradlew installDebug              # install on a connected device
```

On-device engine tests (renders real, non-silent audio — the counterpart of the
Apple project's `swift test`):

```sh
./gradlew :dectalk:connectedDebugAndroidTest
```

## Using the system voice

After installing, the nine voices (Perfect Paul, Beautiful Betty, Huge Harry,
Frail Frank, Doctor Dennis, Kit the Kid, Uppity Ursula, Rough Rita, Whispering
Wendy) are available to any TTS client:

1. **Settings → Accessibility → Text-to-speech output** (wording varies by
   OEM; on Samsung it's under **General management → Text-to-speech**).
2. Select **DECtalk** as the preferred engine.
3. TalkBack, Select to Speak, and any app using `TextToSpeech` now speak
   through DECtalk. Clients select voices by name (`dectalk-paul`,
   `dectalk-betty`, …); the Android speech-rate slider maps onto DECtalk's
   words-per-minute rate.

Inline DECtalk commands (`[:np]`, `[:rate 300]`, `[:dv ap 90]`, phonemic
`[hxae<300,10>piy]` singing, …) work in any text handed to the engine.

## Settings & voices

DECtalk control is split the same way as the
[DECtalk NVDA add-on](https://github.com/masonasons/DECTalkNVDA), and
everything is **shared between the app and the system voice** (same process,
same store). Opened from the app or the gear icon next to the DECtalk engine
in the system TTS settings:

- **Settings — global (all voices):** Rate `[:rate]`, Volume `[:vo set]`, SPF
  `[:spf]`, Sentence pause `[:pp]`, Comma pause `[:cp]`, and the mixed-case
  splitting toggle. A TTS client's speech-rate and pitch settings scale the
  configured base rate and the voice's average pitch.
- **Voice Manager — custom voices:** rather than a screen full of sliders, you
  design named **custom voices**. A custom voice is a base built-in plus a
  value for every one of the 28 `[:dv]` parameters (pitch, pitch range,
  assertiveness, head size, smoothness, richness, breathiness, formants,
  source gains, …). Saved voices appear in the app's voice picker and as
  system TTS voices next to the built-ins, and can be **tested, exported, and
  imported** as `.dtv` files.

### `.dtv` voice files

The exchange format is identical to the NVDA add-on's, so a voice designed in
either place loads in the other:

```json
{ "format": "dectalk-voice", "version": 1,
  "name": "Deep Paul", "base": "paul",
  "params": { "ap": 90, "hs": 130, "...": 0 } }
```

## Continuous integration

`.github/workflows/ci.yml` runs on every push/PR/tag: bootstraps the engine,
runs the unit tests, builds the APK, and uploads it as a workflow artifact.
(On-device engine tests — `:dectalk:connectedDebugAndroidTest` — need real
hardware and run locally.)

## Downloads

Each **[Release](../../releases)** has a ready-to-sideload
`DECtalk-vX.Y.Z.apk` (debug-signed). Install it with
`adb install DECtalk-vX.Y.Z.apk` or any APK installer, then pick DECtalk as
the system TTS engine as described above. Cutting a release is just pushing a
tag — CI builds and publishes it:

```sh
git tag v0.1.0 && git push origin v0.1.0
```

## Notes & limits

- **License:** the upstream engine (`upstream/LICENCE`) is **proprietary
  FONIX**, provided "as is" with no distribution grant — which is why it's
  fetched, not committed. Fine for personal/experimental builds; **Play Store
  or other distribution requires rights clearance.**
- Currently ships **US English** (`dtalk_us.dic`); the engine also builds
  UK / SP / GR / LA / FR dictionaries.
- Engine output is 11025 Hz 16-bit mono, streamed to the TTS framework and to
  `AudioTrack` in the demo app.
- ABIs: `arm64-v8a` and `x86_64` (the engine configuration assumes 64-bit,
  matching the Apple build). ELF segments are 16 KB-aligned for Android 15+
  page-size requirements.
- The engine is ASCII-era: the Kotlin wrapper folds smart punctuation and
  accents to ASCII before synthesis (`DECtalkSynthesizer.engineAscii`).
