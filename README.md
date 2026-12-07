# ZoneCapture

A 16-bit SNES/Neo-Geo arcade Xonix territory-capture game for Android built with **libGDX 1.14.2** and **Kotlin**. Pilot a plasma-cutter starfighter across four looping sci-fi sectors to carve territory, dodge bouncing plasma sentinels and border-patrolling buzzsaw tracers, and claim 75% of the playfield to advance.

## Screenshots

| Cyber Grid | Solar Forge | Emerald Nexus | Nebula Core | Touch-Pad Controls | Title | Settings |
|---|---|---|---|---|---|---|
| ![Cyber Grid](screenshots/cyber_grid.png) | ![Solar Forge](screenshots/solar_forge.png) | ![Emerald Nexus](screenshots/emerald_nexus.png) | ![Nebula Core](screenshots/nebula_core.png) | ![Touch-Pad Controls](screenshots/dpad_controls.png) | ![Title](screenshots/title.png) | ![Settings](screenshots/settings.png) |

## Features

- **16-Bit SNES/Neo-Geo Graphics & Animations:**
  - **4 Looping Sectors:** Progress through **Cyber Grid**, **Emerald Nexus**, **Solar Forge**, and **Nebula Core**, each with a custom 16-bit perimeter backdrop, tiled claimed metallic floor panels, raised bevel coastlines, riveted border blocks, and sector-tinted HUD chrome.
  - **Animated Sprites & Pooled VFX:** Multi-frame plasma-cutter starfighter (idle hover, dual-frame thruster jets, smooth heading turns, cutting sparks), 3-frame fiery sentinel orbs with motion ghosts and wall-bounce squash-and-stretch, 2-frame rotating buzzsaw tracers, 3-frame burst explosions, claim-wave sweeps, shockwaves, danger-proximity vignette pulses, and damped camera shake.
  - **Crisp Arcade Typography:** 36px anti-aliased `arcade_ui.fnt` bitmap font with fixed-width tabular digits across HUD, modals, Settings, and floating combo popups.
- **Classic Xonix Gameplay & Dual Mobile Controls:**
  - Claim 75% of the field per level with multi-region flood fill and combo multipliers for big slices.
  - **Swipe anywhere:** Density-scaled directional swipes with instant origin reset for continuous multi-turn carving without lifting your thumb.
  - **Bottom touch pad:** Full-width touch-sensitive control pad below the playfield with a centered D-pad graphic that tracks your swipes in real time.
- **Difficulty, Audio & Accessibility:**
  - Easy, Normal, and Hard modes with scaling orb counts, speeds, and Level 3+ `TracerEnemy` patrols.
  - 8 peak-normalized (`-0.7 dB`) retro arcade `.wav` sound effects plus a seamless looping 128 BPM chiptune BGM track (`zone_theme.wav`, `-6.0 dB` peak) with independent Sound, Music, Haptics, and Reduced Motion toggles.
- **Compact Footprint & Play Readiness:** ~4.8 MiB R8-minified release APK with `targetSdk = 36` and 16 KB ELF-aligned native libraries (`arm64-v8a` + `x86_64`).

## Architecture

```text
app/src/main/
├── assets/
│   ├── fonts/          # 36px anti-aliased BMFont with fixed-width digits (arcade_ui.fnt + .png)
│   ├── images/         # Happy Puppy Apps brand badge
│   ├── music/          # Looping 128 BPM 16-bit chiptune BGM (zone_theme.wav)
│   ├── sfx/            # 8 peak-normalized retro arcade WAV SFX
│   └── sprites/        # 4 sector backdrops, 4 claimed tiles, animated ship/orb/tracer/burst sprites
└── java/com/happypuppy/zonecapture/
    ├── core/           # 100% pure-Kotlin simulation (zero Android or libGDX imports)
    ├── render/         # SectorTheme + SpriteAnimMath, ZoneSprites, BoardRenderer (320x480 Pixmap)
    ├── audio/          # ZoneAudioController (cooldown-throttled SFX, looping BGM, haptics)
    ├── input/          # GameInputController (swipe-anywhere + full-width bottom touch pad)
    ├── ui/             # Option A dark-arcade HUD, Title, Pause, Level Complete, Game Over, Settings, About
    ├── data/           # Corruption-safe GameRepository & GameSettings
    └── AndroidLauncher.kt / ZoneCaptureGdxGame.kt
```

## Build & Test

Requires JDK 17+ (e.g., Android Studio's bundled JBR) and Android SDK 36.

```bash
# Run pure-JVM unit tests
JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home" \
  ./gradlew :app:testDebugUnitTest

# Run Android lint checks
JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home" \
  ./gradlew :app:lintDebug

# Build debug APK
JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home" \
  ./gradlew :app:assembleDebug

# Build R8-minified release APK (arm64-v8a + x86_64, 16 KB aligned)
JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home" \
  ./gradlew :app:assembleRelease
```

`app/src/main/jniLibs/` is automatically populated from libGDX's `natives-arm64-v8a` and `natives-x86_64` artifacts during `:app:copyAndroidNatives` (`preBuild`).

## Tech Stack

- **Engine:** libGDX `1.14.2`
- **Language:** Kotlin (JVM 17 target)
- **Android SDK:** `minSdk = 31`, `compileSdk = 36`, `targetSdk = 36`
- **Build:** Android Gradle Plugin `9.5.2`, Gradle `9.9.2`, R8 minification + resource shrinking
- **Testing:** JUnit 4 (pure-JVM unit tests)

## License

MIT License - see [LICENSE](LICENSE) for details.
