# Gym Buddy

A gym, calorie and habit tracker for Android, built for Indian food and air-fryer cooking. Everything runs on your phone: no account, no ads and no cloud. Your data stays on the device.

<p>
  <img src="docs/screenshots/home.jpg" width="200" alt="Home: calories left, macros, water and level">
  <img src="docs/screenshots/train.jpg" width="200" alt="Train: Buddy's workout pick for the week">
  <img src="docs/screenshots/logger.jpg" width="200" alt="Workout logger with targets and plate maths">
  <img src="docs/screenshots/thali.jpg" width="200" alt="Thali builder with a live plate">
</p>

## Features

**Training**
- Workout logger with 200 exercises (images and demo videos), rest timer, supersets, plate and warm-up calculators.
- A progressive overload coach suggests each lift's next target. Also: RPE/RIR, a PR wall, and ghost mode to race your last session.
- Ready-made programs, equipment profiles, a "machine busy" swap, cardio log and HIIT/Tabata timer.
- Muscle heatmap, readiness check, rest-day mode, injury log and deload suggestions.
- Live workout notification with "Set done" and rest controls. A voice coach calls out sets and rest.

**Food**
- Calorie and macro targets from your body and goal, with a safe weekly rate picker.
- Indian food database with aliases (roti = chapati = phulka), a thali builder with everyday portions, and a protein-first mode.
- Scan a nutrition label (English or Hindi) to add a food. Snap your meal to get suggested dishes from the photo.
- About 60 air-fryer recipes, "What can I cook?", pantry with expiry dates, meal prep and cook mode.
- Water tracking with smart reminders that adapt to workout days.

**Habits and progress**
- XP, levels and prestige; streaks with freeze tokens; daily quests and weekly challenges; 20 badges; exercise cards from Bronze to Mythic.
- A 52-week heat-strip and a weekly report card every Sunday, with a grade and tips.
- A weight trend that measures your real maintenance calories from what you log.
- On-phone habit models predict days you're likely to skip and nudge you at midday. Daily quests adapt to you after 3 weeks.
- Share cards (1:1 and 9:16) with privacy toggles.

**Your phone, your way**
- 8 built-in themes, some unlocked by level. A theme studio with live preview and contrast checks, `.gbtheme` import/export, and theme packs from this repo.
- Alarms with a spoken morning briefing, sleep logging, and workout and meal reminders.
- Voice input ("2 roti and dal for lunch") and an on-device AI coach (Gemini Nano, or a downloadable model).
- Home-screen widgets (Today, Water with +1, Streak), plus a Quick Settings water tile.
- Local backup and restore to a single `.gbbackup` file.

<p>
  <img src="docs/screenshots/progress.jpg" width="200" alt="Progress: level, streak, quests">
  <img src="docs/screenshots/food.jpg" width="200" alt="Today's food by meal">
  <img src="docs/screenshots/recipes.jpg" width="200" alt="Air-fryer recipes">
  <img src="docs/screenshots/water.jpg" width="200" alt="Water tracking and reminders">
</p>
<p>
  <img src="docs/screenshots/coach.jpg" width="200" alt="On-device AI coach">
  <img src="docs/screenshots/themes.jpg" width="200" alt="Themes">
  <img src="docs/screenshots/studio.jpg" width="200" alt="Theme studio">
  <img src="docs/screenshots/alarms.jpg" width="200" alt="Alarms and reminders">
</p>

## Install

Download the latest APK from [Releases](https://github.com/blezDev/Calories_tracker/releases) and open it on your phone. You may need to allow installs from your browser or file manager. Each release also has a `.sha256` file to check the download against. The app checks this repo for updates once a day; you can turn that off in Settings.

Requires Android 8.0 (API 26) or newer.

## Build

```
./gradlew :app:assembleDebug
```

API keys and the release keystore are kept out of this repo. Without them the app still builds and runs; online exercise media and recipe search are simply unavailable. To use your own keys, put a `secrets.properties` file in a folder next to the project and point `local.properties` at it with `secretsDir=../your-secrets-folder`. The key names are in `app/build.gradle.kts`.

Stack: Kotlin, Jetpack Compose (Material 3), Hilt, Room, DataStore, Navigation Compose, CameraX, ML Kit, Glance, Media3. The app is split into `core/*` modules and `feature/*` modules (`api` + `impl`).

## Privacy

- No account, analytics or ads.
- Photos, face scans and voice stay on the phone; audio is never stored.
- Network use is limited to update checks, AI model and theme-pack downloads, and exercise and recipe lookups.

Gym Buddy gives general fitness guidance, not medical advice.
