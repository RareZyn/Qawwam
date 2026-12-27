# Qawwam Widget (Android)

A small companion app with one home screen widget for the to-do list: see open tasks, tick them off, add one.
A web app cannot provide an Android home screen widget, so this is a separate app. It uses the same Firebase project over REST and has no dependencies.

- **Connect:** Settings in the web app opens this app and hands over its sign-in (a Firebase refresh token). It is kept in the app's private storage.
- **Refresh:** when something changes in the widget, when ↻ is tapped, and about every 30 minutes.
- **Build:** `./gradlew assembleRelease` gives an unsigned APK. GitHub Actions (`android.yml`) builds it and runs `test/run.py` on an emulator.
- **Release:** raise `versionCode`, build, sign with `apksigner`, and replace `public/qawwam-widget.apk`. Always use the same signing key, or Android refuses the update. The key is not in this repository.
