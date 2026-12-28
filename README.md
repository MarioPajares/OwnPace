# OwnPace

An Android running app to train with your own plans and paces. Kotlin, Jetpack Compose and Room. Data stays on your phone.

Status: early. Creating and cancelling plans is on the way.

## Build

Requirements: JDK 17 and the Android SDK (API 36). Android 10 or later.

```sh
cd android
./gradlew installDebug
```

## Intervals.icu (optional)

Used to send workouts to your watch and import your runs. Either type your API key in the app, or:

```sh
cd android
cp intervals-key.properties.example intervals-key.properties
# paste your key in intervals-key.properties
```

The real file is git-ignored. The key is embedded in the APK you build, so do not share that APK.

## License

MIT. The Overpass font is under the SIL Open Font License (`android/licenses`).
