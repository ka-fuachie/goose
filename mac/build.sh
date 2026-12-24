#!/bin/bash
# Builds Goose.app into mac/build. Needs a Mac with Xcode, and Java for the shared code.
# mac/build.sh [version]
set -euo pipefail
cd "$(dirname "$0")/.."
./gradlew -q :shared:assembleSharedReleaseXCFramework
cd mac
swift build -c release
APP=build/Goose.app
rm -rf build
mkdir -p $APP/Contents/MacOS $APP/Contents/Resources/Fonts
cp .build/release/Goose $APP/Contents/MacOS/Goose
strip -x $APP/Contents/MacOS/Goose
cp Info.plist $APP/Contents/Info.plist
cp ../app/src/main/res/font/{geist_regular,geist_medium,newsreader}.ttf $APP/Contents/Resources/Fonts/
cp ../licenses/* $APP/Contents/Resources/ 2>/dev/null || true
plutil -replace CFBundleShortVersionString -string "${1:-0.0.0}" $APP/Contents/Info.plist
plutil -replace CFBundleVersion -string "$(git rev-list --count HEAD)" $APP/Contents/Info.plist

# The icon. The app draws it itself, because macOS has nothing that turns an SVG into a picture you can see through.
SET=build/Goose.iconset
mkdir -p $SET
$APP/Contents/MacOS/Goose --icon build/icon.png
for size in 16 32 128 256 512; do
  sips -z $size $size build/icon.png --out $SET/icon_${size}x$size.png >/dev/null
  sips -z $((size * 2)) $((size * 2)) build/icon.png --out $SET/icon_${size}x$size@2x.png >/dev/null
done
iconutil -c icns $SET -o $APP/Contents/Resources/Goose.icns
codesign --force --sign - $APP
du -sh $APP
