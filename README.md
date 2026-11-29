# ZoneCapture

A neon Xonix territory-capture arcade game for Android built with **libGDX 1.14.2** and **Kotlin**. Carve paths across the playfield to claim territory, trap or dodge bouncing orbs and border-patrolling tracers, and reach the target percentage to advance through progressively harder levels.

## Screenshots

| Title | Gameplay | Paused | Game Over |
|---|---|---|---|
| ![Title](screenshots/title.png) | ![Playing](screenshots/playing.png) | ![Paused](screenshots/paused.png) | ![Game Over](screenshots/gameover.png) |

## Features

- **Classic Xonix gameplay, modern arcade feel:** Claim 75% of the field per level with multi-region flood fill, combo multipliers for big slices, danger-proximity pulses when orbs near your trail, claim-wave animations, burst particles, and camera shake.
- **Two mobile-first control modes:**
  - **Swipe anywhere:** Density-scaled directional swipes with instant origin reset for continuous multi-turn carving without lifting your thumb.
  - **Bottom touch pad:** Full-width touch-sensitive control pad below the playfield with a centered D-pad graphic that tracks your swipes in real time.
- **Difficulty & progression:** Easy, Normal, and Hard modes with scaling orb counts, orb speeds, and Level 3+ border-patrolling `TracerEnemy` units.
- **Audio & haptics:** 8 lightweight procedural retro-neon `.wav` sound effects (`122 KB` total, enabled by default) paired with Android haptics and cooldown throttling, plus a Reduced Motion accessibility option.
- **Compact footprint:** Ultra-lean dependency set (libGDX only, zero AndroidX/Compose overhead) producing a ~1.9 MiB R8-minified release APK with `targetSdk = 36` and 16 KB ELF-aligned native libraries (`arm64-v8a` + `x86_64`).

## Architecture

```text
app/src/main/java/com/happypuppy/zonecapture/
├── core/       # 100% pure-Kotlin simulation (zero Android or libGDX imports)
│               #   - Flat ByteArray ZoneGrid with version dirty counter
│               #   - BFS ZoneFillAlgorithm, CollisionDetection, PlayerController
│               #   - EnemySpawner, EnemyUpdater, fixed-timestep (1/60s) ZoneCaptureEngine
├── render/     # GPU BoardRenderer (cached Pixmap -> Texture rebuilt only on grid change)
├── audio/      # ZoneAudioController (cooldown-throttled SFX + haptics)
├── input/      # GameInputController (swipe-anywhere + full-width bottom touch pad)
├── ui/         # Option A dark-neon HUD, Title, Pause, Level Complete, Game Over, Settings, About
├── data/       # Corruption-safe GameRepository & GameSettings
└── AndroidLauncher.kt / ZoneCaptureGdxGame.kt
```

## Build & Test

Requires JDK 17+ (e.g., Android Studio's bundled JBR) and Android SDK 36.

```bash
# Run all 124 pure-JVM unit tests
./gradlew :app:testDebugUnitTest

# Run Android lint checks
./gradlew :app:lintDebug

# Build debug APK
./gradlew :app:assembleDebug

# Build R8-minified release APK (arm64-v8a + x86_64, 16 KB aligned)
./gradlew :app:assembleRelease
```

`app/src/main/jniLibs/` is automatically populated from libGDX's `natives-arm64-v8a` and `natives-x86_64` artifacts during `:app:copyAndroidNatives` (`preBuild`).

## Tech Stack

- **Engine:** libGDX `1.14.2`
- **Language:** Kotlin (JVM 17 target)
- **Android SDK:** `minSdk = 31`, `compileSdk = 36`, `targetSdk = 36`
- **Build:** Android Gradle Plugin `9.5.2`, Gradle `9.9.2`, R8 minification + resource shrinking
- **Testing:** JUnit `4.13.2` (124 JVM unit tests)

## License

MIT License - see [LICENSE](LICENSE) for details.
