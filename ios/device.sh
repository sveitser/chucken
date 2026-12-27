#!/usr/bin/env bash
# Builds the app, signs it and starts it on the iPhone or iPad plugged in.
# Needs a Mac with Apple silicon, Xcode 26 or later signed in to an Apple account, and Nix.
set -euo pipefail
cd "$(dirname "$0")"

# Apple's own tools, and not those of a Nix shell.
unset DEVELOPER_DIR SDKROOT
PATH=/usr/bin:$PATH
# The Mac may be set to use the small Command Line Tools, which have no devicectl, although Xcode is there.
if ! xcrun --find devicectl > /dev/null 2>&1; then
  for xcode in /Applications/Xcode*.app; do export DEVELOPER_DIR=$xcode/Contents/Developer; done
  xcrun --find devicectl > /dev/null 2>&1 ||
    { echo "Xcode is not in /Applications, or was never opened. Get it from the App Store and open it once." >&2; exit 1; }
fi

# shellcheck source=/dev/null
if [[ -f .env ]]; then source .env; fi
if [[ -z ${DEVELOPMENT_TEAM:-} ]]; then
  echo "Put DEVELOPMENT_TEAM=<id> and a PRODUCT_BUNDLE_IDENTIFIER of your own in ios/.env. Teams:" >&2
  teams=$(defaults export com.apple.dt.Xcode - |
    plutil -extract IDEProvisioningTeamByIdentifier json -o - - 2> /dev/null |
    jq -r '.[][] | "\(.teamID)  \(.teamName)"') || true
  echo "${teams:-None yet. Sign in under Xcode > Settings > Accounts.}" >&2
  exit 1
fi
bundle=${PRODUCT_BUNDLE_IDENTIFIER:-dev.canto}

# Xcode 27.3 deprecates the *Properties fields for properties, which older ones may lack.
devices=$(xcrun devicectl list devices --quiet --json-output /dev/stdout | jq -r '.result.devices[]
  | select((.properties.connection // .connectionProperties).transportType == "wired")
  | (.properties.hardware // .hardwareProperties).udid')
if [[ -z $devices || $devices == *$'\n'* ]]; then
  echo "Plug in one iPhone or iPad, not $(grep -c . <<< "$devices")." >&2
  exit 1
fi
device=$devices

if command -v xcodegen > /dev/null; then xcodegen; else nix develop --command xcodegen; fi

echo "Building, which takes some minutes the first time"
# The device as destination, so that a free team's provisioning profile includes it.
xcodebuild build -quiet -project Canto.xcodeproj -scheme Canto -destination "id=$device" -derivedDataPath build/device \
  DEVELOPMENT_TEAM="$DEVELOPMENT_TEAM" PRODUCT_BUNDLE_IDENTIFIER="$bundle" CODE_SIGN_STYLE=Automatic \
  -allowProvisioningUpdates -allowProvisioningDeviceRegistration

xcrun devicectl device install app --device "$device" build/device/Build/Products/Debug-iphoneos/Canto.app
xcrun devicectl device process launch --terminate-existing --device "$device" "$bundle"
