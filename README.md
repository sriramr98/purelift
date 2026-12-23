# PureLift (`com.purelift`)

Personal, offline-first, zero-social Android + Wear OS workout tracker tailored for the **Samsung Galaxy S25 Ultra** and **Samsung Galaxy Watch Ultra**, featuring structured **Warm-up → Main → Cool-down** phases, hybrid live-synced & standalone Watch Ultra tracking, and **Android Health Connect** sync (bridging to Samsung Health).

## Key Features
- **Zero social, zero login, 100% local-first** Room/SQLite database with full ZIP backup/restore (DB + app-private progress photos) and Hevy-compatible CSV import/export.
- **Structured 3-Phase Workouts (`Warm-up → Main → Cool-down`)**:
  - Smart muscle-based auto-suggestions drawn from ~72 curated dynamic warm-up drills and static cool-down stretches.
  - Inline timed holds with **L/R unilateral per-side countdown & haptic transition**.
  - Reusable Warm-up & Cool-down presets, plus end-of-workout **"Update Routine"** prompt.
  - Clean analytics separation: included in workout duration, Watch HR/calories, and Health Connect session; excluded from strength PRs, lifted volume, and weekly hypertrophy set targets.
- **Full Hevy-Plus Strength Tracker**:
  - ~435 strength & cardio exercises (~507 total with mobility drills) aligned with Hevy naming/aliases, plus custom exercises.
  - Previous-session ghost values, `Normal`/`Warm-up`/`Drop`/`Failure` set types, supersets, toggleable `RPE`/`RIR`, per-exercise `kg`/`lb` override, pinned exercise notes, barbell plate calculator, and warm-up ramp generator.
  - Persistent rest timer notification (`-15s / +15s / Skip`) synced with Watch Ultra haptics.
  - Interactive **Front/Back anatomical muscle heatmap**, editable weekly sets-per-muscle tracker (`primary=1.0`, `secondary=0.5`), 28-day consistency grid, mobility adherence card, and Epley 1RM progression charts.
- **Body Metrics & Private Progress Photos**:
  - Two-way Health Connect sync (`WeightRecord` read/write, `BodyFatRecord` read).
  - App-private photo storage (hidden from Samsung Gallery via `.nomedia`) with optional `BiometricPrompt` lock and side-by-side Before/After comparison.
- **Galaxy Watch Ultra Companion (`:wear`)**:
  - Shares `applicationId = "com.purelift"` with `:app` for Wearable Data Layer sync.
  - Hybrid mode: mirror live S25 Ultra sessions OR run routines offline directly on the watch (with quick-add ad-hoc exercises).
  - Wear Health Services (`ExerciseClient`) live HR & active/total calories + Ongoing Activity pill.
  - Always-On Display (burn-in-safe Ambient Mode), touch-bezel / rotary scrolling (`onRotaryScrollEvent`), Wear OS Tile for one-tap routine start, and Watch Face Complication.

## Module Architecture
- `:core:model` — Pure JVM domain models & enums
- `:core:domain` — Catalog (~507 items), PR/Epley engine, Muscle volume & mobility calculator, Smart mobility recommender, Plate calculator, Warm-up generator, Hevy CSV importer/exporter
- `:core:database` — Room DB (15 tables), DAOs, DataStore preferences, idempotent seeder, repositories
- `:core:sync` — Wearable Data Layer DTOs, client, and deterministic per-set Last-Write-Wins `SessionMerger`
- `:core:health` — Android Health Connect integration
- `:core:backup` — Full ZIP backup/restore (with Zip Slip protection) and CSV export
- `:app` — Jetpack Compose Material 3 AMOLED phone app (S25 Ultra)
- `:wear` — Compose for Wear OS companion app (Watch Ultra)

## Installing APKs
Download `purelift-phone-debug.apk` and `purelift-wear-debug.apk` from the latest **Actions** run artifact (or build locally with `./gradlew :app:assembleDebug :wear:assembleDebug`).

### 1. Samsung Galaxy S25 Ultra
Install `purelift-phone-debug.apk` directly on the phone, or via ADB:
```bash
adb install -r purelift-phone-debug.apk
```

### 2. Samsung Galaxy Watch Ultra (Wireless Debugging / Wear Installer)
1. On Watch Ultra: **Settings → About watch → Software info → tap Software version 7×** to enable Developer Options.
2. **Developer options → Wireless debugging → Pair new device**.
3. From your computer (or Wear Installer 2 on your S25 Ultra):
```bash
adb pair <WATCH_IP>:<PAIR_PORT> <6_DIGIT_CODE>
adb connect <WATCH_IP>:<CONNECT_PORT>
adb install -r purelift-wear-debug.apk
```

### 3. Health Connect ↔ Samsung Health Setup
1. Open **PureLift → Settings → Grant Health Connect Permissions**.
2. Open **Samsung Health → Settings → Health Connect** and allow PureLift workouts & body metrics.
3. Because PureLift writes your completed workout **once** (with Watch Ultra HR + calories attached), you do **not** need to start a separate strength workout inside Samsung Health.
