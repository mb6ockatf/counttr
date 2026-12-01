# counttr Android stack and ECC skills

The Android app will use Kotlin for the training engine and UI, Jetpack Compose for screens and plots, Room over SQLite for local progress, and Gradle with Kotlin DSL.

The following installed ECC skills were enabled and verified in the user-wide Codex configuration at `~/.codex/config.toml`.

| Skill | Use in counttr |
| --- | --- |
| `ecc:kotlin-patterns` | Kotlin arithmetic, drill generation, and rating code |
| `ecc:kotlin-coroutines-flows` | Session state and updates from saved practice history |
| `ecc:kotlin-testing` | Tests for generators, answer tolerances, and rating updates |
| `ecc:android-clean-architecture` | Boundaries between the trainer, local storage, and Android screens |
| `ecc:compose-multiplatform-patterns` | Jetpack Compose state, navigation, and themes on Android |
| `ecc:source-command-gradle-build` | Gradle and Kotlin compilation diagnostics |

## Product decisions

- One English-language course with one personal rating. Every drill and exercise contributes, including practice with a newly introduced technique.
- The user enters every answer on a phone-style numeric keypad, with symbols for signed numbers, decimals, and fractions as needed.
- The path starts with interview mental arithmetic and advances to complex exact calculations and approximations. It includes squares and cubes of 1 through 100 in both directions.
- Progress plots cover personal bests, speed and accuracy by drill, and rating history.
- Ten colorschemes include dedicated sunlight and dark-room palettes.
