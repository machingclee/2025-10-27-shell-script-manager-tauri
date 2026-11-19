#!/bin/bash
# Ensure the Tauri external binary placeholder exists for development mode.
#
# tauri.conf.json declares "binaries/backend-native" as an externalBin, so
# Tauri's build script requires binaries/backend-native-<target-triple> to
# exist even for `tauri dev`. The real binary is produced by `yarn bundle`.

echo "Ensuring Tauri external binary placeholder exists..."

SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"

TARGET_TRIPLE="$(rustc --print host-tuple 2>/dev/null || true)"
if [ -z "$TARGET_TRIPLE" ]; then
    TARGET_TRIPLE="$(rustc -Vv 2>/dev/null | sed -n 's/^host: //p')"
fi
if [ -z "$TARGET_TRIPLE" ]; then
    echo "⚠️  Could not determine the Rust host target triple."
    echo "Install the Rust toolchain (https://rustup.rs) and retry."
    exit 1
fi

BINARIES_DIR="$SCRIPT_DIR/src-tauri/binaries"
PLACEHOLDER="$BINARIES_DIR/backend-native-$TARGET_TRIPLE"

mkdir -p "$BINARIES_DIR"
if [ ! -f "$PLACEHOLDER" ]; then
    : > "$PLACEHOLDER"
    echo "✓ Created placeholder: $PLACEHOLDER"
else
    echo "✓ External binary already present: $PLACEHOLDER"
fi

echo "✓ External binary path ready"
