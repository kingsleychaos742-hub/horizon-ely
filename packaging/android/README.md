# Always and Forever on Android (arm64)

## Build (GitHub does it)
1. Put this folder in a GitHub repository (GitHub Desktop: File > Add local repository, then Publish).
2. Every push runs `.github/workflows/android.yml`. In the Actions tab, open the run;
   when it is green, download `always-and-forever-apk` under Artifacts.
3. Unzip it on the phone and install `always-and-forever.apk` (allow installing unknown apps).

## Game files
Mojang's files are never in the APK. On the PC, after the game has run once:

    powershell -ExecutionPolicy Bypass -File packaging\android\export-game-files.ps1

Copy `Always and Forever game files.zip` from the Desktop to the phone, then in the app tap
Import game files and pick it.

## How it fits together
- `LauncherActivity.java`: the start screen. Ely.by sign-in (2FA aware), import, Play.
- `GameActivity.java`: a NativeActivity in its own process that loads `libhorizon_android.so`.
- `crates/horizon-android`: `android_main`; reads `launch-args.txt`, runs the game on a
  big-stack thread, writes `last-run.log` and `crash.txt` (shown by the start screen).
- `crates/horizon-client/src/android_host.rs`: the event loop on the activity.
- Signing key: `love-key.p12` (alias love, password alwaysandforever), so updates install over.
