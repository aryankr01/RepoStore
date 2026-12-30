#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"

# Prefer the configured JDK, then Android Studio's local JDKs.
for jdk in "${JAVA_HOME:-}" "$HOME"/.jdks/*21* "$HOME"/android-studio/jbr /opt/android-studio/jbr; do
    if [[ -n "$jdk" && -x "$jdk/bin/java" && -x "$jdk/bin/javac" ]]; then
        export JAVA_HOME="$jdk"
        export PATH="$JAVA_HOME/bin:$PATH"
        break
    fi
done
if ! command -v java >/dev/null; then
    echo "No Java runtime found. Set JAVA_HOME to your JDK 21 directory." >&2
    exit 1
fi
echo "Using Java from $(command -v java)"

adb_bin="$(command -v adb || true)"
if [[ -z "$adb_bin" ]]; then
    adb_bin="${ANDROID_HOME:-$HOME/Android/Sdk}/platform-tools/adb"
fi
if [[ ! -x "$adb_bin" ]]; then
    echo "Install Android SDK platform tools." >&2
    exit 1
fi
./gradlew :app:testDebugUnitTest :app:assembleDebug
"$adb_bin" -d install -r app/build/outputs/apk/debug/app-debug.apk
"$adb_bin" -d shell am start -W -n com.repostore.app.m1/com.repostore.app.MainActivity
