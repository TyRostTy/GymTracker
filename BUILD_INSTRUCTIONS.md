# GymTracker - Build Instructions

## Requirements

1. **Android Studio** (free) — download from https://developer.android.com/studio
2. **Android SDK** — already installed on this machine at `%LOCALAPPDATA%\Android\Sdk`

## How to Build

1. Open Android Studio
2. Click **File → Open** and select `C:\Claude_projects\GymTracker`
3. Wait for Gradle sync to complete (first time downloads ~500MB of dependencies)
4. To run on a connected phone: plug in your Android device with USB debugging enabled, then click the **Run ▶** button
5. To build an APK: **Build → Build Bundle(s) / APK(s) → Build APK(s)**
   - APK will be at: `app/build/outputs/apk/debug/app-debug.apk`
6. Transfer the APK to your phone and install it (you may need to allow "Install from Unknown Sources" in phone settings)

## App Features

### Home
- Dashboard showing current weight, weight goal, recent workouts
- Quick start workout (from a plan or free-form quick session)

### Plans
- Create and manage workout plans with custom exercises
- Add exercises from the built-in library (100+ exercises: calisthenics, barbell, dumbbell, kettlebell, cable, machine, resistance band)
- Set target sets, reps, weight, and rest time per exercise
- Add custom exercises if yours aren't in the library

### Workout Log (History tab)
- Track active workout sessions with weight/rep logging per set
- View completed workout history
- Access progress charts via the chart icon

### Weight Tracker
- Log body weight with optional notes
- Set weight goal and preferred unit (lbs/kg)
- Visual trend chart for last 60 days

### Progress
- Per-exercise progress tracking
- Personal bests (weight × reps)
- Max weight over time chart
- Total sets logged

### Settings
- Your name (displayed on home screen)
- Weight unit preference (lbs/kg)
- **My Equipment** — add all your home gym equipment (categories: barbell, dumbbell, kettlebell, machine, cable, resistance band, bench, rack, pull-up bar, dip bar, etc.)
- **Workout Preferences** — set default rest timer, notes about your preferences, limitations, focus areas

## Pre-Loaded Exercises (~100 exercises)
- Calisthenics/Bodyweight: Push-ups (multiple variations), Pull-ups (multiple), Dips, Squats, Lunges, Bulgarian Split Squat, Pistol Squat, Plank, Hollow Body, L-Sit, Handstand Push-ups, Muscle-ups, and more
- Barbell: Squat, Deadlift, Bench Press, Overhead Press, Row, Hip Thrust, Curl, Skull Crusher, and more
- Dumbbell: Bench Press, Shoulder Press, Row, Lunges, Curls, Flies, and more
- Cable & Machine: Lat Pulldown, Cable Row, Leg Press, Leg Extension/Curl, Cable Crossover, and more
- Kettlebell: Swing, Goblet Squat, Turkish Get-Up, Clean and Press, Snatch
- Resistance Band: Pull-Apart, Banded Squat, Hip Thrust, Lateral Walk, Curl, Pushdown, Face Pull

## Data Storage
All data is stored locally on your device (Room/SQLite database). No internet connection required, no data sent anywhere.
