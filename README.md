# RepoStore

**Find Android apps on GitHub, choose a compatible APK, and keep track of new releases.**

[Watch the 42-second walkthrough](media/RepoStore-walkthrough.mp4) · [Watch the original teaser](media/RepoStore-v1.mp4) · [Build from source](#build-from-source) · [Device testing](docs/development.md)

RepoStore is a Kotlin and Jetpack Compose app for Android 8.0 and newer. It reads public releases directly from GitHub. You can browse as a guest or sign in with GitHub for higher request limits and access to your starred projects.

## See how it works

These screenshots come from RepoStore’s Android UI running on a phone in guest mode. A separate demo build supplied fictional projects, release notes, file sizes, and star counts. The status bar and system navigation area are cropped out.

| Pick an app | Inspect a release | Compare APKs |
| :---: | :---: | :---: |
| [![Apps tab with featured tickets and recent releases](media/screenshots/home.png)](media/screenshots/home.png) | [![Release details with version, size, architecture and notes](media/screenshots/detail.png)](media/screenshots/detail.png) | [![APK picker with recommended arm64 and universal builds](media/screenshots/variants.png)](media/screenshots/variants.png) |
| **Hold a release** | **Browse an owner** | **Reduce motion** |
| [![Long-press menu for browsing, copying or sharing](media/screenshots/menu.png)](media/screenshots/menu.png) | [![Owner search showing three sample projects](media/screenshots/owner.png)](media/screenshots/owner.png) | [![Account settings with Calm motion enabled](media/screenshots/calm.png)](media/screenshots/calm.png) |

The [guided walkthrough](media/RepoStore-walkthrough.mp4) uses still screenshots with added tap markers. It shows the steps, not real-time performance. It stops before downloading or installing an APK.

| Time | What to try |
| --- | --- |
| 0:00 | Tap a ticket behind the featured pick, then open the new front ticket. |
| 0:07 | Tap **Choose APK** to compare the recommended build with the universal one. |
| 0:14 | Expand **Show more** to read the release notes. |
| 0:21 | Hold a recent release and choose **Browse** to see the owner’s projects. |
| 0:28 | Open **Account**, scroll to **Appearance**, and turn on **Calm motion**. |

## Find a project

In **Apps**, type a name, paste a GitHub URL, or jump straight to a developer’s public projects.

| Try this | What happens |
| --- | --- |
| `music player` | Search by name. Switch to **All repos** to include projects without Android topics. |
| `@owner` | Browse public repositories by owner, including projects without an APK. |
| `owner/project` | Open a specific repository without relying on topic search. |
| `https://github.com/owner/project` | Look up a project from a shared link. |

Hold a release or repository card to browse the owner, copy the link, or share it. Open a project to review its version, file size, release notes, and available APKs.

## Explore and update

- **Apps** features interactive picks, recent releases, and shortcuts to Library and Updates.
- **Games**, **Web Apps**, and **Reads** have their own feeds and filters.
- **Library** tracks installations made through RepoStore. Background checks can notify you when a new version is available.
- **Account** includes preview releases, Wi-Fi-only downloads, notifications, and Calm motion.

## Build from source

For a signed APK and its SHA-256 checksum, see [RepoStore v1.0.1](https://github.com/aryankr01/RepoStore/releases/tag/v1.0.1). If you have v1.0.0, download the new APK and install it over your existing copy.

Starting with v1.0.1, RepoStore checks for a newer stable APK when you open or return to the app, up to once every six hours per session. Dismissing the prompt hides it for that version. Use **Account → RepoStore → Check for updates** anytime to check again or open the release on GitHub. You choose when to download and install it.

Local release builds are unsigned by default.

1. Clone the repository and open it in Android Studio.
2. Install Android SDK Platform 37 and Platform Tools. Use JDK 21 and the included Gradle wrapper. The first build needs an internet connection.
3. Run the tests and build a debug APK from the project root.

```sh
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/app-debug.apk`. On Windows, use `gradlew.bat`. On Linux or macOS, connect one authorized USB device and run `./install-phone.sh` to test, install, and launch the debug build.

| Build | Application ID | Gradle task |
| --- | --- | --- |
| Debug | `com.repostore.app.m1` | `:app:assembleDebug` |
| Release | `com.repostore.app` | `:app:assembleRelease` |

### Optional GitHub sign-in

Guest mode works without credentials. For sign-in, register an OAuth app in [GitHub developer settings](https://github.com/settings/developers), enable **Device Flow**, and add the public client ID to the root `local.properties` file alongside your Android SDK path.

```properties
GITHUB_CLIENT_ID=your_public_client_id
```

Rebuild after changing this file. The client ID is compiled into the app. Keep client secrets, access tokens, and signing keys out of the project.

## Before installing an APK

Check the publisher and release on GitHub. RepoStore checks the five most recent releases and looks for an eligible APK. **Source only** means no APK was found in that window. Split bundles and private release assets are unsupported. A matching checksum can help detect corruption, but it cannot establish publisher identity.

## Contributing

For a bug report, include the Android version, RepoStore version, public repository link if relevant, and steps to reproduce. Remove account details and device codes from screenshots. For code changes, run the unit tests and the relevant [device checks](docs/development.md).

## Credits

RepoStore uses Jetpack Compose, Material 3, Room, WorkManager, Coil, OkHttp, and Haze. The interface uses [Pixelify Sans](app/src/main/assets/fonts/PixelifySans-OFL.txt), Space Grotesk, and Manrope. The build packages the fonts with their SIL Open Font License notices. Featured projects and their logos belong to their respective owners.

## License

RepoStore’s original source code is available under the [MIT License](LICENSE). Third-party components and fonts retain their respective licenses.
