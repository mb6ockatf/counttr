# counttr

An offline Android mental arithmetic trainer. One English-language course takes you from interview arithmetic to three-digit multiplication, approximate roots, mental reciprocals, calendar calculations, and mixed problems. Open any of the 28 techniques or follow the course in order.

## Train

1. Open **Train → Learn technique** for a recognition cue and a worked example. In practice, enter a numeric answer and read the solution. The phone keypad supports digits, sign, decimal point, fractions, backspace, and Enter. A physical keyboard also works.
2. Practice ten answers, take a sixty-second sprint on one technique, or choose the three-minute mixed interview benchmark. The full-course mix draws ten problems from across the curriculum.
3. Choose any inclusive range from 1 to 100 for squares, cubes and their inverse drills. Two consecutive correct answers at target speed mark a table entry as reliably recalled. The next practice round brings back entries that still need work.
4. Open **Progress** to see rating history, personal bests, average time per correct answer, accuracy, and estimation error. Select a mode and table range to compare like sessions. Tap a point for its result.
5. Choose one of ten palettes in **Appearance**. Sunlight favors high contrast. Night uses a black background and warm text. Your selection persists between launches.

### Solo rating

You start at 1,000. Every submitted answer updates the same rating. A correct answer earns more when the problem is difficult relative to your rating, and a slower correct answer earns fewer points. A mistake costs more on an easier problem. Lesson reading is untimed. An expired timed set counts an unanswered prompt as a miss when it was available for its target time, or when the whole set went unanswered. Ending a round early keeps recorded answers. Only completed rounds qualify for personal bests.

## Build and test

Use a JDK 21 and the Android SDK with platform 35 and build-tools 35.0.0. Set `JAVA_HOME` to the JDK and `ANDROID_HOME` to the SDK. Gradle is pinned in the wrapper. See [installation log](INSTALLATION.md) for this host's paths and commands.

```sh
./gradlew :domain:test :app:testDebugUnitTest :app:assembleDebug
./gradlew :app:connectedDebugAndroidTest
```

The second command uses an emulator or connected Android device. Install the debug APK with `adb install -r app/build/outputs/apk/debug/app-debug.apk`. The app supports Android 8.0 and later.

## Source

- `domain/` contains the course, generators, exact numeric comparison, approximation grading, and rating algorithm.
- `app/` contains the Compose UI, timer and saved drill state, and Room history database.
- [COPYING](COPYING) contains the GNU Affero General Public License. counttr is distributed under version 3 or later.
