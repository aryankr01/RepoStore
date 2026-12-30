# Development and device testing

Start with the [build instructions](../README.md#build-from-source). Run commands from the project root.

## Debug only · real device

Enable USB debugging, connect one unlocked phone and authorize this computer. From this folder run `./install-phone.sh` on Linux or macOS, or use Android Studio Run. The script runs unit tests, builds, updates the debug package com.repostore.app.m1 and launches it. It never uninstalls the previous package.

Use a repository you trust for the first installation. Check the publisher and release on GitHub, especially on the first install when Android has no previous signing key for comparison. A digest distributed with the same release helps detect corrupted downloads. It does not establish publisher identity.

1. Sign in, copy the displayed code and approve the expected app on GitHub. Return to RepoStore. Check Account and relaunch to verify session restoration. Also test cancellation, expired codes and guest mode.
2. Try a keyword in **All repos**, then paste a public repository URL of your choice to bypass topic search. Toggle Show repos without APK for source-only projects. An installable release is not guaranteed. Test search paging and recent searches.
3. Open a project with a compatible APK, inspect release notes and variants, then tap Install. Open the system permission page when requested, allow this source, return to RepoStore and approve the Android installer. Cancel a download and a system prompt separately to check recovery.
4. Use two tags on a test repository with different version names and the same package and signer. Install the first, publish the second and tap Check for updates. Verify skip, restore, ignore and Update all. Android may request approval for every item. A failed item can be retried or skipped. Verify notifications from Account on Android 13+.
5. Test a deliberately invalid SHA-256 manifest on a test release. Installation should stop before creating a session. Test cached browsing and Library without a network. Logout should clear personal session data while preserving installed-app records.

## Structure

- **auth** implements [device flow](https://docs.github.com/en/apps/oauth-apps/building-oauth-apps/authorizing-oauth-apps#device-flow) without a scope or client secret. Profile verification uses GET /user. The credential is stored with Android Keystore AES-GCM in a file outside backups. A 401 returns the UI to login. Local logout does not revoke a GitHub grant.
- **data** contains GitHubApi, Room entities and DAO, DataStore preferences and StoreRepository. The app caches ETags and response bodies for conditional requests, throttles search, and refreshes visible release classifications with three concurrent requests. Search results last ten minutes and classifications last 24 hours. Explicit detail and update refreshes revalidate releases. Home uses cached content before network results. Guest mode has a lower request allowance.
- **domain** contains the editable topic mappings in Search.kt, ABI selection, version ordering and update rules. The JVM tests cover these plus the polling clock and checksum parsing.
- **install** streams public APKs to cache, checks SHA-256 and learns the package name. It uses PackageInstaller sessions and a private receiver. A Room record links a pending session to its repository. The library is updated only after Android reports success. No FileProvider is needed.
- **ui** separates stateless Material 3 screens, navigation and view models. Theme.kt owns visual defaults and strings.xml holds user-facing copy. AppContainer wires dependencies manually.
- **work** schedules a connected six-hour periodic check. WorkManager chooses the actual execution time. The worker checks for updates and posts a notification. Downloads and installs require user action.

## Operational limits

Search sends text to GitHub after 500 ms. Direct owner/repo paths bypass the topic filter. Discovery and starred shelves use the first 20 results. Release checks examine the five most recent releases and select the latest eligible APK-bearing one. Split bundles and authenticated private assets are outside scope. Non-numeric tags cannot be reliably ordered. Unknown first installs may be unsigned or untrusted and remain subject to Android verification.

The live download and remaining update queue are process-local. Keep the app open for system confirmations. Killing it can require restarting the queue. Background checks require connectivity. If GitHub expires a credential, sign in again. Device authorization, live quota behavior and package installation require an Android runtime and a reachable GitHub account for end-to-end testing.

## Continuous integration

The [Android workflow](android-ci.yml) runs JVM tests and assembles a guest debug build on pushes to main and pull requests. To enable it, move the file to `.github/workflows/android.yml` with an account authorized to manage GitHub Actions workflows. No OAuth client ID is required.
