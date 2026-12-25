#!/usr/bin/env bash
# Builds the app and starts it in the iPhone simulator.
# Needs a Mac with Apple silicon, Xcode 26 or later with an iOS simulator, and Nix.
set -euo pipefail
cd "$(dirname "$0")"

# Apple's own tools, and not those of a Nix shell.
unset DEVELOPER_DIR SDKROOT
PATH=/usr/bin:$PATH
# The Mac may be set to use the small Command Line Tools, which have no simulator, although Xcode is there.
if ! xcrun --find simctl > /dev/null 2>&1; then
  for xcode in /Applications/Xcode*.app; do export DEVELOPER_DIR=$xcode/Contents/Developer; done
  xcrun --find simctl > /dev/null 2>&1 ||
    { echo "Xcode is not in /Applications, or was never opened. Get it from the App Store and open it once." >&2; exit 1; }
fi
developer=${DEVELOPER_DIR:-$(xcode-select -p)}

# An iPhone that is running already, else the first one of the newest iOS.
devices=$(xcrun simctl list devices available)
device=$(awk '
  /^-- / { ios = $2 == "iOS" && $3 + 0 >= 26; first = 1 }
  ios && /iPhone/ && first { newest = $0; first = 0 }
  ios && /iPhone/ && /Booted/ { booted = $0 }
  END { print booted ? booted : newest }' <<< "$devices" | grep -oE '[0-9A-F]{8}(-[0-9A-F]{4}){3}-[0-9A-F]{12}') ||
  {
    echo "There is no iPhone simulator with iOS 26 or later yet. Get it, which is several GB, with:" >&2
    echo "DEVELOPER_DIR='$developer' /usr/bin/xcodebuild -downloadPlatform iOS" >&2
    exit 1
  }

if command -v xcodegen > /dev/null; then xcodegen; else nix develop --command xcodegen; fi

echo "Building, which takes some minutes the first time"
xcodebuild build -quiet -project Canto.xcodeproj -scheme Canto -destination "id=$device" -derivedDataPath build/derived

xcrun simctl bootstatus "$device" -b
# By its path: Launch Services may not know it before it was started once. Xcode 27 replaced Simulator with Device Hub.
if [[ -d $developer/../Applications/DeviceHub.app ]]; then
  open "$developer/../Applications/DeviceHub.app"
else
  open "$developer/Applications/Simulator.app" --args -CurrentDeviceUDID "$device"
fi
xcrun simctl install "$device" build/derived/Build/Products/Debug-iphonesimulator/Canto.app
xcrun simctl launch --terminate-running-process "$device" dev.canto
