# counttr

An offline Android mental arithmetic trainer. One English-language course takes you from interview arithmetic to three-digit multiplication, approximate roots, mental reciprocals, calendar calculations, and mixed problems. Open any of the 28 techniques or follow the course in order.

## Study and Drills

- Open **Study** to read a technique, its recognition cue and a worked example at your own pace. Choose **More practice** on a lesson to open Drills with that topic selected.
- Open **Drills** directly to practice one topic or all 28. Untimed rounds contain ten problems. Timed rounds start at one or three minutes and can add five seconds for every correct answer. The three-minute interview benchmark uses a fixed mix of interview topics.
- Enter answers on the phone keypad. The fraction bar sits at the top left, backspace at the top right, and Enter spans the bottom row. A physical keyboard also works.
- For squares, cubes, and their inverses, choose any inclusive range from 1 to 100. Two consecutive correct answers within the target time mark an entry as reliably recalled.
- **Progress** shows rating history, PBs, speed, accuracy and estimation error. Timed PBs are grouped by duration and clock bonus so that sessions with different rules have separate records. Tap a point to inspect the result.
- **Appearance** offers ten palettes, including Sunlight for high contrast and Night for a dark room.

### Solo rating

You start at 1,000. Every submitted drill answer affects the same rating. Once you have three correct answers on a topic, your usual pace is the median of your last seven correct response times on that topic (or all available if fewer than seven). The reference time stays between one third and three times the technique's target. Until you have enough history, the target itself is used.

A correct answer at your usual pace earns 1–20 points depending on difficulty. Beyond that pace the reward falls, reaching an eight-point loss at twice your usual time. Wrong answers and scored timeouts cost 20–40 points, with larger penalties for easier problems. The optional clock bonus changes the available seconds only.

Timed drills score an unanswered final prompt as a miss if it was available for its target time or the whole set went unanswered. Ending early keeps the ratings from submitted answers. Only completed rounds qualify for PBs.

## Build and test

To run counttr from source, clone this repository and open its top-level folder in Android Studio. Set the Gradle JDK to JDK 21, let Gradle sync, select the `app` configuration and an Android 8.0 or newer device or emulator, then click **Run**. Android Studio builds and installs a debug version with its own local signing key.

Use a JDK 21 and the Android SDK with platform 35 and build-tools 35.0.0. Set `JAVA_HOME` to the JDK and `ANDROID_HOME` to the SDK. Gradle is pinned in the wrapper. See [installation log](INSTALLATION.md) for this host's paths and commands.

```sh
./gradlew :domain:test :app:testDebugUnitTest :app:assembleDebug
./gradlew :app:connectedDebugAndroidTest
```

The second command uses an emulator or connected Android device. Install the debug APK with `adb install -r app/build/outputs/apk/debug/app-debug.apk`. The app supports Android 8.0 and later.

For distribution, use `./gradlew :app:assembleRelease` on the signing machine. The signed APK is written to `app/build/outputs/apk/release/app-release.apk`. [Release signing and verification](INSTALLATION.md#signing-a-release)

## Source

- `domain/` contains the course, generators, exact numeric comparison, approximation grading, and rating algorithm.
- `app/` contains the Compose UI, timer and saved drill state, and Room history database.
- [COPYING](COPYING) contains the GNU Affero General Public License. counttr is distributed under version 3 or later.
