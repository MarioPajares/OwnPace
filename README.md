# OwnPace

An Android running app to train with your own plans and paces. Kotlin, Jetpack Compose and Room. Data stays on your phone.

## Plans

- **From your result:** enter a recent 5K, 10K, half or marathon time and the race you want to run; the app works out paces and weeks.
- **Your own:** set your paces, then add easy runs, long runs, intervals, hills, threshold or race-pace sessions day by day. Copy a week to the next one.
- Generated plans can be edited too, and any plan can be cancelled. What you have already run is kept.

## Race search

For half marathons and marathons you can search your race and see its course profile.
The data comes from [Run My Pace](https://runmypace.com/mcp), a free service that needs no key.
Only the search text and the chosen race are sent to it.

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
