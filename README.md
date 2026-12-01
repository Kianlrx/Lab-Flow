# Lab-Flow

LabFlow is an offline-first Android app in development for students completing Irish Leaving Certificate science practicals in Biology, Chemistry, and Physics. It is designed to guide students through preparation, execution, and results analysis during a lab session.

## Current prototype

- Light and dark launch screens and a Compose home screen.
- Sample experiment cards and local state for resuming or cancelling the Simple Pendulum demo.
- Navigation placeholders for the practical catalogue, search, Revision Hub, settings, experiment stages, and lab tools.

## Planned data model

The experiment catalogue will ship as bundled JSON so practicals can be opened offline on first launch. The proposed catalogue contains 77 entries, including 76 mandatory student practicals. Structured workflow fields will specify when to display tools such as the stopwatch, light sensor, or acoustic peak meter. Room is planned for storing student sessions, measurements, and notes locally.

## Build and run

Open this repository in Android Studio and sync Gradle. Install Android SDK Platform 37 and use an emulator or device running API 37 or newer. The Gradle daemon toolchain is configured for Java 25.

Run the `app` configuration from Android Studio, or build the debug APK on Windows with the Gradle wrapper.

```powershell
.\gradlew.bat :app:assembleDebug
```

On macOS or Linux, run `./gradlew :app:assembleDebug`.
