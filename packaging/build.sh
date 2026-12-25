#!/usr/bin/env bash
# Builds Preflight for the computer this runs on (macOS, Windows with Git Bash, or Linux). Needs a JDK 17 or newer; nothing is downloaded.
#   packaging/build.sh          the app in build/dist, with its own Java inside
#   packaging/build.sh jar      only build/app/preflight.jar and the libraries beside it (java -jar build/app/preflight.jar)
set -euo pipefail
cd "$(dirname "$0")/.."
VERSION=1.0.0
rm -rf build
mkdir -p build/classes build/app
cp lib/*.jar build/app/
SEP=:; case "$(uname -s)" in MINGW*|MSYS*|CYGWIN*) SEP=';';; esac
CP=$(printf "%s$SEP" lib/*.jar)
javac --release 17 -encoding UTF-8 -cp "$CP" -d build/classes src/main/java/preflight/*.java
cp -R src/main/resources/. build/classes/
printf 'Main-Class: preflight.Main\nClass-Path: %s\n' "$(cd lib && echo *.jar)" > build/manifest.txt
jar --create --file build/app/preflight.jar --manifest build/manifest.txt -C build/classes .
[ "${1:-}" = jar ] && exit 0

ICON=packaging/preflight.png; MORE=()
case "$(uname -s)" in
  Darwin) ICON=packaging/preflight.icns; MORE=(--mac-package-identifier io.github.arial-bold.preflight --mac-package-name Preflight);;
  MINGW*|MSYS*|CYGWIN*) ICON=packaging/preflight.ico;;
esac
jpackage --type app-image --name Preflight --app-version "$VERSION" --vendor "Arial-Bold" --description "Propeller Arena (Dreamcast) as C source" \
  --copyright "2026 Arial-Bold" --input build/app --main-jar preflight.jar --main-class preflight.Main --icon "$ICON" --dest build/dist \
  --add-modules java.base,java.desktop,java.logging,jdk.unsupported,jdk.localedata,jdk.zipfs \
  --jlink-options "--strip-debug --no-header-files --no-man-pages --compress=2" \
  --java-options -XX:MaxRAMPercentage=70 --java-options -Dfile.encoding=UTF-8 "${MORE[@]+"${MORE[@]}"}"
if [ "$(uname -s)" = Darwin ]; then
  codesign --force --deep --sign - build/dist/Preflight.app        # signed for this app only, not notarised by Apple
  codesign --verify --deep --strict build/dist/Preflight.app
fi
ls build/dist
