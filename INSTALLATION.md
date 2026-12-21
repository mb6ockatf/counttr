# Android build environment

## This host

| Component | Installation method and location |
| --- | --- |
| OpenJDK 21.0.13.1 development kit | Downloaded Devuan's matching `openjdk-21-jdk-headless` Debian package through nala. The system package transaction was already interrupted, so the JDK was privately extracted into `~/.local/opt/counttr-openjdk21` and completed with the existing matching JRE. |
| Android command-line tools 19.0 | Downloaded Google's Linux archive `commandlinetools-linux-13114758_latest.zip`, checked its digest against Google's repository index, and extracted it under `~/Android/Sdk/cmdline-tools/19.0`. |
| Android SDK platform 35 revision 2, build-tools 35.0.0 and platform-tools 37.0.3 | Installed with Google's `sdkmanager` in `~/Android/Sdk`. |
| Gradle 8.11.1 | Downloaded the official binary distribution, verified its published SHA-256, and generated the project wrapper. The bootstrap copy was unpacked under `/tmp/counttr-setup`. Gradle caches dependencies in `~/.gradle`. |
| Android emulator 37.3.10 and Android 35 x86_64 AOSP image revision 2 | Installed with `sdkmanager` for the `counttr-api35` test device. The AVD definition is in `~/.android/avd`. |

The initial command was `sudo -A nala install -y openjdk-21-jdk-headless`. It downloaded the compiler package and exited with “dpkg was interrupted”. The private installation used the following commands with the downloaded package path as `$jdk_archive`:

```sh
jdk_archive=/var/cache/apt/archives/openjdk-21-jdk-headless_21.0.13.1+2-1~deb13u1_amd64.deb
private_root="$HOME/.local/opt/counttr-openjdk21"
mkdir -p "$private_root"
dpkg-deb -x "$jdk_archive" "$private_root"
export JAVA_HOME="$private_root/usr/lib/jvm/java-21-openjdk-amd64"
cp -an /usr/lib/jvm/java-21-openjdk-amd64/. "$JAVA_HOME/"
"$JAVA_HOME/bin/javac" -version
```

The SDK and emulator setup used these packages. On this host sdkmanager used the existing HTTP proxy by adding `--proxy=http --proxy_host=127.0.0.1 --proxy_port=7890`.

```sh
export ANDROID_HOME="$HOME/Android/Sdk"
sdkbin="$ANDROID_HOME/cmdline-tools/19.0/bin"
"$sdkbin/sdkmanager" --sdk_root="$ANDROID_HOME" 'platform-tools' 'platforms;android-35' 'build-tools;35.0.0'
"$sdkbin/sdkmanager" --sdk_root="$ANDROID_HOME" 'emulator' 'system-images;android-35;default;x86_64'
"$sdkbin/avdmanager" create avd -n counttr-api35 -k 'system-images;android-35;default;x86_64' -d pixel_4
```

The upgrade to Android SDK Platform 37.2 and Build-Tools 37.0.0 used the
existing SDK manager. These packages coexist with the API 35 test device.

```sh
"$sdkbin/sdkmanager" --sdk_root="$ANDROID_HOME" 'platforms;android-37.2' 'build-tools;37.0.0'
```

## Building again

```sh
export JAVA_HOME="$HOME/.local/opt/counttr-openjdk21/usr/lib/jvm/java-21-openjdk-amd64"
export ANDROID_HOME="$HOME/Android/Sdk"
export GRADLE_OPTS="-Dhttps.proxyHost=127.0.0.1 -Dhttps.proxyPort=7890 -Dhttp.proxyHost=127.0.0.1 -Dhttp.proxyPort=7890"
./gradlew :domain:test :app:testDebugUnitTest :app:assembleDebug
```

The Gradle wrapper downloads Gradle 9.9.4 and verifies its checksum. See
[the version catalog](gradle/libs.versions.toml) for plugin and dependency versions.
The Android plugin provides Kotlin support for the app. The JVM and Compose
plugins share one Kotlin version, and Room uses one version for its runtime
and compiler.

The original Gradle 8.11.1 distribution SHA-256 is `f397b287023acdba1e9f6fc5ea72d22dd63669d59ed4a289a29b1a76eee151c6`. Google's repository digest for the command-line tools archive is SHA-1 `5fdcc763663eefb86a5b8879697aa6088b041e70`.

The bootstrapping downloads came from the [Android command-line tools archive](https://dl.google.com/android/repository/commandlinetools-linux-13114758_latest.zip), [Android package index](https://dl.google.com/android/repository/repository2-3.xml), [Gradle distribution](https://services.gradle.org/distributions/gradle-8.11.1-bin.zip), and [Gradle checksum](https://services.gradle.org/distributions/gradle-8.11.1-bin.zip.sha256).

## Signing a release

The counttr release identity uses ECDSA P-521 with SHA-512. OpenJDK's `keytool` generated the private key under alias `counttr-release` in a PKCS#12 keystore. OpenSSL generated the random keystore password. These tools were already installed.

The local signing directory is `~/.local/share/counttr/release-signing/`. It holds `counttr.p12` and `store.pass` and is accessible only to the account owner. Keep an encrypted backup of both files. Android uses the release certificate to recognize subsequent updates.

The release certificate's SHA-256 fingerprint is `ba299be2e28e911f574623e4e961e4b4eab879511bae9ae715002688532b0a25`.

```sh
./gradlew :app:assembleRelease
"$ANDROID_HOME/build-tools/37.0.0/apksigner" verify --verbose --print-certs \
    --min-sdk-version 33 --max-sdk-version 33 app/build/outputs/apk/release/app-release.apk
```

On another signing machine, restore the directory and pass its location with `-PcounttrSigningDir=/path/to/release-signing`. A checkout without signing credentials produces an unsigned release artifact. The debug and release variants use different certificates, so Android requires a fresh installation when switching from debug to release. Uninstalling the debug app erases its local training history.

Release builds use R8 to optimize code and remove unused code and resources. Archive `app/build/outputs/mapping/release/mapping.txt` alongside each distributed APK so that its crash traces can be decoded. Gradle's local build cache reuses eligible task outputs, including R8 output, when their inputs match.

## Testing on this host

The test AVD uses KVM, two virtual cores and 1,536 MB of RAM. To start it again, use the following command in a separate terminal.

```sh
"$ANDROID_HOME/emulator/emulator" -avd counttr-api35 -port 5580 -no-window -no-audio -no-snapshot -gpu software -memory 1536 -cores 2
```

Once Android has booted, `ANDROID_SERIAL=emulator-5580 ./gradlew :app:connectedDebugAndroidTest` exercises the keypad, saved state, charts, themes, and database. Use `"$ANDROID_HOME/platform-tools/adb" -s emulator-5580 emu kill` to close this AVD.
