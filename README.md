# ProbKey Keyboard

An adaptive Android keyboard Input Method (`InputMethodService`) written in Kotlin where key icons and keytops dynamically resize and morph at 60fps based on the predicted probability of each letter being typed next.

## Features

- **Probability-Driven Key Icon & Keytop Morphing**
  - Offline next-letter prediction engine (`NextLetterPredictor`) combining a frequency-weighted prefix Trie, character trigram/bigram/unigram backoff, and on-device personal vocabulary learning.
  - Smooth 60fps animations with three scaling modes: **Icon + Key Cap**, **Icon Only**, and **Elastic Row**.
  - Independent sliders for **Key Icon Size Intensity** and **Character Morphing Distortion** (horizontal glyph stretch/condensation, weight emphasis, and subtle opacity contrast), plus a one-tap **Enable Keytop Size Morphing** on/off toggle.
- **Scrollable Clickable Word Candidate Panel**
  - Displays up to 18 probability-ranked word completions (including OOV probability-spelled candidates) in a horizontally scrollable bar above the keyboard.
  - Tap any candidate pill to automatically insert/complete the word with capitalization preserved.
- **3 Complete Keyboard Pages + Prominent Backspace**
  - `ABC`: Adaptive QWERTY layout with auto-capitalization, Caps Lock (double-tap Shift), and press-and-hold Backspace.
  - `?123`: Numbers `1–0` and core programming/punctuation symbols.
  - `~À`: All remaining ASCII programming characters (32/32 standard ASCII programming & punctuation characters covered with zero omissions) plus selectable **Latin-1 (ISO-8859-1)** or **ISO-8859-15 (ISO Latin-9)** special characters.
- **Dedicated Settings Page (`SettingsActivity`)**
  - **6 Color Themes**: Classic Indigo, Midnight OLED, Emerald Slate, Warm Amber, Rose Quartz, and High Contrast.
  - **5 Key Top Styles**: Modern Rounded, Flat Square, Pill / Capsule, 3D Typewriter Bevel, and Borderless Minimal.
  - **Classical Typing Keypress Sounds**: Synthesized low-latency `Classical Typewriter` (with mechanical clack & carriage-return bell), `Crisp Mechanical Click`, `Android System Click`, or `Off`.
  - **Configurable Haptics**: `Off`, `Light`, `Medium`, or `Strong`.
  - Live interactive keyboard preview inside both the main app sandbox and Settings.

## Building from Source

Requires JDK 17+ and Android SDK (API 34).

```bash
# Run JVM unit tests
gradle testDebugUnitTest

# Build debug APK
gradle assembleDebug
```

The debug APK is generated at `app/build/outputs/apk/debug/app-debug.apk`.

## Installing on Android

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Open **ProbKey Keyboard**, tap **1. Enable ProbKey in Settings**, then **2. Switch to ProbKey**.
