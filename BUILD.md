# Building and Installing ProbKey Keyboard

This guide covers setting up the build toolchain on **RPM-based Linux** (Fedora, RHEL, Rocky Linux, AlmaLinux, CentOS Stream, openSUSE), **Debian/Ubuntu Linux**, or **Windows 11**, running the unit test suite, compiling the APK, and installing ProbKey Keyboard on an Android device or emulator.

---

## 1. Prerequisites

ProbKey Keyboard targets **Android Gradle Plugin (AGP) 8.5.2**, **Kotlin 1.9.25**, **compileSdk / targetSdk 34**, and **minSdk 26** (Android 8.0+).

### A. Java Development Kit (JDK 17 or 21)

Gradle 8.8 and this project (`JavaVersion.VERSION_17` / `jvmTarget = "17"`) work with **OpenJDK 17** or **OpenJDK 21**. Make sure you install the development package that includes `javac` (`-devel` on RPM distros, `-jdk` on Debian/Ubuntu).

**RPM-based Linux (Fedora / RHEL / Rocky / AlmaLinux / CentOS Stream):**
```bash
sudo dnf install java-17-openjdk-devel curl zip unzip
# Or for JDK 21: sudo dnf install java-21-openjdk-devel curl zip unzip
```

**openSUSE:**
```bash
sudo zypper install java-17-openjdk-devel curl zip unzip
# Or for JDK 21: sudo zypper install java-21-openjdk-devel curl zip unzip
```

*(On RPM distros, `-devel` is required for `javac`; plain `java-17-openjdk` only installs the runtime JRE.)*

**Ubuntu / Debian:**
```bash
sudo apt update
sudo apt install openjdk-17-jdk curl zip unzip
# Or on Ubuntu 24.04+: sudo apt install openjdk-21-jdk curl zip unzip
```

Verify both `java` and `javac`:
```bash
java -version
javac -version
```

If multiple JDKs are installed, select JDK 17 (or 21) as the default:
```bash
# RPM-based (Fedora / RHEL / Rocky / Alma / openSUSE)
sudo alternatives --config java
sudo alternatives --config javac

# Ubuntu / Debian
sudo update-alternatives --config java
sudo update-alternatives --config javac
```

### B. Gradle (8.7+ required; verified with 8.8)

> **Note:** Avoid distro packages (`dnf install gradle` / `apt install gradle`) — they are often missing or outdated (Gradle 4.x–6.x) and incompatible with AGP 8.5.2.

**Option 1 — SDKMAN! (recommended on both RPM and Debian/Ubuntu distros):**
```bash
curl -s "https://get.sdkman.io" | bash
source "$HOME/.sdkman/bin/sdkman-init.sh"
sdk install gradle 8.8
```

**Option 2 — Official Binary Archive (clean for enterprise RPM/RHEL/Rocky/Fedora servers):**
```bash
curl -LO https://services.gradle.org/distributions/gradle-8.8-bin.zip
sudo unzip -d /opt/gradle gradle-8.8-bin.zip
export PATH="/opt/gradle/gradle-8.8/bin:$PATH"
# Persist in ~/.bashrc:
echo 'export PATH="/opt/gradle/gradle-8.8/bin:$PATH"' >> ~/.bashrc
```

**Option 3 — Snap (Ubuntu, or Fedora/RHEL with `snapd` enabled):**
```bash
sudo snap install gradle --classic
```
Snap installs the executable at `/snap/bin/gradle` (mounted under `/snap/gradle/current/`) and stores Gradle caches in `$HOME/.gradle/`. Ensure `/snap/bin` is in your `$PATH`.

Verify Gradle:
```bash
which gradle
gradle --version
```

**Option 4 — Android Studio (GUI IDE):**
Install [Android Studio](https://developer.android.com/studio) (tar.gz for any Linux distro, Flatpak via `flatpak install flathub com.google.AndroidStudio` on Fedora/RPM desktops, or `sudo snap install android-studio --classic` on Ubuntu). Android Studio manages Gradle and the Android SDK automatically—simply open the `ProbKeyKeyboard` folder.

### C. Android SDK (API 34) & `adb`

You need Android SDK Platform **34**, Build Tools **34.0.0** (or **35.0.0**), and Platform Tools (`adb`).

- **With Android Studio**: Open **Settings ? Languages & Frameworks ? Android SDK** and ensure **Android 14.0 (API 34)** and **Android SDK Platform-Tools** are installed (default path on Linux: `$HOME/Android/Sdk`).
- **Command-line only (`sdkmanager`)**:
  ```bash
  sdkmanager "platforms;android-34" "build-tools;34.0.0" "platform-tools"
  ```
- **Standalone `adb` on RPM distros** (optional, also sets up USB udev rules on Fedora/EPEL):
  ```bash
  sudo dnf install android-tools
  ```

Point Gradle to your Android SDK using **either** an environment variable:
```bash
export ANDROID_HOME="$HOME/Android/Sdk"
export PATH="$ANDROID_HOME/platform-tools:$PATH"
```
**or** a git-ignored `local.properties` file in the project root:
```properties
sdk.dir=/home/<your-user>/Android/Sdk
```

---

## 2. Clone the Repository

```bash
git clone https://github.com/megacoder/ProbKeyKeyboard.git
cd ProbKeyKeyboard
```

*(Optional)* Once Gradle 8.8 is installed, you can generate a Gradle Wrapper so subsequent builds work anywhere without a global Gradle install:
```bash
gradle wrapper --gradle-version 8.8
# Then build using ./gradlew instead of gradle
```

---

## 3. Run Unit Tests and Build Debug / Release Packages

### Debug Build & Unit Tests

Run the full JVM unit test suite (**34 tests** covering `NextLetterPredictor`, `KeyScaleCalculator`, `KeyboardLayoutDefinitions`, `RomanceLanguages`, `HangulAutomaton`, `PinyinEngine`, and `AutoCapEvaluator`) and assemble the debug APK:

```bash
gradle testDebugUnitTest assembleDebug --no-daemon
```

Or run them separately:
```bash
# Run JVM unit tests only
gradle testDebugUnitTest

# Build debug APK only
gradle assembleDebug
```

### Signed Release Build (R8-Shrunk APK & Play App Bundle `.aab`)

Release builds enable R8 code minification and resource shrinking (reducing the APK from ~5.5 MB to **~1.8 MB**).

1. **Generate a release keystore once** (keep it **outside** the Git repository; `*.jks`, `*.keystore`, and `keystore.properties` are git-ignored):
   ```bash
   keytool -genkeypair -v \
     -keystore "$HOME/.android/probkey-release.jks" \
     -alias probkey \
     -keyalg RSA -keysize 2048 -validity 10000
   chmod 600 "$HOME/.android/probkey-release.jks"
   ```

2. **Supply signing credentials** via either environment variables or a git-ignored `keystore.properties` file in the project root:
   ```properties
   # keystore.properties (git-ignored)
   storeFile=/home/<your-user>/.android/probkey-release.jks
   storePassword=<your-store-password>
   keyAlias=probkey
   keyPassword=<your-key-password>
   ```
   *(Or export `PROBKEY_KEYSTORE_PATH`, `PROBKEY_KEYSTORE_PASSWORD`, `PROBKEY_KEY_ALIAS`, and `PROBKEY_KEY_PASSWORD`.)*

3. **Run release tests and build both APK and AAB**:
   ```bash
   gradle testReleaseUnitTest assembleRelease bundleRelease --no-daemon
   ```

4. **Verify the APK signature** with `apksigner`:
   ```bash
   "$ANDROID_HOME/build-tools/34.0.0/apksigner" verify --verbose --print-certs \
     app/build/outputs/apk/release/app-release.apk
   ```

### Build Outputs
- **Debug APK**: `app/build/outputs/apk/debug/app-debug.apk`
- **Signed Release APK**: `app/build/outputs/apk/release/app-release.apk`
- **Signed Release AAB**: `app/build/outputs/bundle/release/app-release.aab`
- **Unit Test Reports**: `app/build/reports/tests/testDebugUnitTest/index.html` (or `testReleaseUnitTest`)

---

## 4. Install and Enable on Android

### Option A — Install via ADB (Linux or Windows 11)

Enable **USB Debugging** on your Android device (or start an Android Emulator), connect it, and install:
```bash
# If switching between debug-signed and release-signed builds, uninstall the prior build first:
adb uninstall com.probkey.ime

# Install the signed release APK (or app-debug.apk for debug builds)
adb install -r app/build/outputs/apk/release/app-release.apk
```

### Option B — Direct Sideload on Device

1. Copy `app-release.apk` (or `ProbKeyKeyboard-v1.3.0-release.apk`) to your Android device.
2. Tap the APK in your device's file manager to install (allow installing from unknown sources if prompted).

### Activating ProbKey Keyboard

1. Open the **ProbKey Keyboard** app.
2. Tap **1. Enable ProbKey in Settings** and toggle **ProbKey Adaptive Keyboard** on.
3. Return to the app and tap **2. Switch to ProbKey** to select it as your active keyboard.
4. Use the built-in **Live Preview & Test Pad** or open **Keyboard Settings** (also reachable via the `?` key on the keyboard) to configure all 10 layouts (`EN`, `DV`, `FR`, `ES`, `PT`, `IT`, `RO`, `RU`, `KO`, `ZH`), color themes, key-top styles, Latin-1 vs. ISO-8859-15 character set, auto-capitalization rules (including **After Period + 2 Spaces**), keytop size morphing on/off, scaling intensity, character morphing distortion, classical keypress sounds, and haptic strength.

---

## 5. Publishing a GitHub Release (Optional)

Using the [GitHub CLI (`gh`)](https://cli.github.com/):
```bash
# Authenticate once if needed
gh auth login

# Tag and upload the signed release APK & AAB as release assets
gh release create v1.3.0 \
  app/build/outputs/apk/release/app-release.apk#ProbKeyKeyboard-v1.3.0-release.apk \
  app/build/outputs/bundle/release/app-release.aab#ProbKeyKeyboard-v1.3.0-release.aab \
  --title "v1.3.0" \
  --notes "ProbKey Adaptive Keyboard v1.3.0 signed release"
``
