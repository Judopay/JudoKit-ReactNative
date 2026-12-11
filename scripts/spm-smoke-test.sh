#!/usr/bin/env bash
#
# Swift Package Manager smoke test.
#
# Packs this library exactly as npm would publish it, installs the tarball into
# a fresh React Native app, converts that app to SwiftPM with
# `npx react-native spm add --deintegrate`, and builds it for the simulator.
# Fails if the shipped ios/Package.swift doesn't resolve, compile or link.
#
# Usage: scripts/spm-smoke-test.sh [react-native-version] [work-dir]
#   react-native-version  default: the version in package.json devDependencies
#   work-dir              default: a new temp directory

set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
RN_VERSION="${1:-$(node -p "require('$ROOT/package.json').devDependencies['react-native']")}"
WORK_DIR="${2:-$(mktemp -d)}"
CONFIGURATION="${CONFIGURATION:-Debug}"
APP_NAME="JudoSpmSmoke"
APP_DIR="$WORK_DIR/$APP_NAME"

echo "▸ React Native $RN_VERSION, $CONFIGURATION, in $WORK_DIR"
mkdir -p "$WORK_DIR"

echo "▸ Packing judokit-react-native"
TARBALL="$(cd "$ROOT" && npm pack --silent --pack-destination "$WORK_DIR" | tail -1)"

for file in package/ios/Package.swift package/ios/include/README.md package/ios/JudoKitImports.h; do
  if ! tar -tzf "$WORK_DIR/$TARBALL" | grep -qx "$file"; then
    echo "✗ $file is missing from the npm package" >&2
    exit 1
  fi
done

echo "▸ Creating a fresh app"
rm -rf "$APP_DIR"
(cd "$WORK_DIR" && npx --yes @react-native-community/cli@latest init "$APP_NAME" \
  --version "$RN_VERSION" --skip-install --skip-git-init --install-pods false)

echo "▸ Installing the packed library"
(cd "$APP_DIR" && npm install --no-audit --no-fund "$WORK_DIR/$TARBALL")

echo "▸ Converting the app to Swift Package Manager"
(cd "$APP_DIR" && npx react-native spm add --deintegrate --yes)

if ! grep -q 'libs/JudokitReactNative' "$APP_DIR/ios/build/generated/autolinking/Package.swift"; then
  echo "✗ React Native's SPM autolinking didn't pick up JudokitReactNative" >&2
  exit 1
fi

echo "▸ Building"
(cd "$APP_DIR/ios" && xcodebuild \
  -project "$APP_NAME.xcodeproj" \
  -scheme "$APP_NAME" \
  -configuration "$CONFIGURATION" \
  -sdk iphonesimulator \
  -destination 'generic/platform=iOS Simulator' \
  -derivedDataPath "$WORK_DIR/DerivedData" \
  CODE_SIGNING_ALLOWED=NO \
  build)

echo "✓ judokit-react-native builds with Swift Package Manager on React Native $RN_VERSION"
