#!/usr/bin/env bash
set -euo pipefail

# Fetches official prebuilt Android binaries for sing-box, Xray-core, and tun2socks
# from their official GitHub repositories and places them into app/src/main/jniLibs/<abi>/
# with lib*.so naming so Android API 29+ SELinux W^X permits execution from nativeLibraryDir.

JNI_ARM64="app/src/main/jniLibs/arm64-v8a"
mkdir -p "$JNI_ARM64"
TMP_DIR="$(mktemp -d)"
trap 'rm -rf "$TMP_DIR"' EXIT

AUTH_HEADER=()
if [[ -n "${GITHUB_TOKEN:-}" ]]; then
  AUTH_HEADER=(-H "Authorization: Bearer ${GITHUB_TOKEN}")
fi

echo "==> Fetching official Xray-core (XTLS/Xray-core) android-arm64-v8a..."
XRAY_URL=$(curl -fsSL "${AUTH_HEADER[@]}" https://api.github.com/repos/XTLS/Xray-core/releases/latest \
  | jq -r '.assets[] | select(.name == "Xray-android-arm64-v8a.zip") | .browser_download_url' | head -n 1)
if [[ -n "$XRAY_URL" && "$XRAY_URL" != "null" ]]; then
  curl -fsSL "$XRAY_URL" -o "$TMP_DIR/xray.zip"
  unzip -qo "$TMP_DIR/xray.zip" xray -d "$TMP_DIR/xray_out"
  cp "$TMP_DIR/xray_out/xray" "$JNI_ARM64/libxray.so"
  chmod 755 "$JNI_ARM64/libxray.so"
  echo "    Bundled libxray.so ($(stat -c%s "$JNI_ARM64/libxray.so" 2>/dev/null || wc -c < "$JNI_ARM64/libxray.so") bytes)"
else
  echo "    Warning: Could not resolve Xray-android-arm64-v8a.zip URL."
fi

echo "==> Fetching official sing-box (SagerNet/sing-box) android-arm64..."
SING_URL=$(curl -fsSL "${AUTH_HEADER[@]}" https://api.github.com/repos/SagerNet/sing-box/releases/latest \
  | jq -r '.assets[] | select(.name | test("android-arm64\\.tar\\.gz$")) | .browser_download_url' | head -n 1)
if [[ -z "$SING_URL" || "$SING_URL" == "null" ]]; then
  SING_URL=$(curl -fsSL "${AUTH_HEADER[@]}" https://api.github.com/repos/SagerNet/sing-box/releases/latest \
    | jq -r '.assets[] | select(.name | test("linux-arm64\\.tar\\.gz$")) | .browser_download_url' | head -n 1)
fi
if [[ -n "$SING_URL" && "$SING_URL" != "null" ]]; then
  curl -fsSL "$SING_URL" -o "$TMP_DIR/singbox.tar.gz"
  mkdir -p "$TMP_DIR/sing_out"
  tar -xzf "$TMP_DIR/singbox.tar.gz" -C "$TMP_DIR/sing_out"
  SING_BIN=$(find "$TMP_DIR/sing_out" -type f -name "sing-box" | head -n 1)
  if [[ -n "$SING_BIN" ]]; then
    cp "$SING_BIN" "$JNI_ARM64/libsingbox.so"
    chmod 755 "$JNI_ARM64/libsingbox.so"
    echo "    Bundled libsingbox.so ($(stat -c%s "$JNI_ARM64/libsingbox.so" 2>/dev/null || wc -c < "$JNI_ARM64/libsingbox.so") bytes)"
  fi
else
  echo "    Warning: Could not resolve sing-box arm64 archive URL."
fi

echo "==> Fetching official tun2socks (xjasonlyu/tun2socks) android-arm64..."
TUN_URL=$(curl -fsSL "${AUTH_HEADER[@]}" https://api.github.com/repos/xjasonlyu/tun2socks/releases/latest \
  | jq -r '.assets[] | select(.name | test("tun2socks-android-arm64\\.zip$|tun2socks-linux-arm64\\.zip$")) | .browser_download_url' | head -n 1)
if [[ -n "$TUN_URL" && "$TUN_URL" != "null" ]]; then
  curl -fsSL "$TUN_URL" -o "$TMP_DIR/tun2socks.zip"
  mkdir -p "$TMP_DIR/tun_out"
  unzip -qo "$TMP_DIR/tun2socks.zip" -d "$TMP_DIR/tun_out"
  TUN_BIN=$(find "$TMP_DIR/tun_out" -type f -name "tun2socks*" | head -n 1)
  if [[ -n "$TUN_BIN" ]]; then
    cp "$TUN_BIN" "$JNI_ARM64/libtun2socks.so"
    chmod 755 "$JNI_ARM64/libtun2socks.so"
    echo "    Bundled libtun2socks.so ($(stat -c%s "$JNI_ARM64/libtun2socks.so" 2>/dev/null || wc -c < "$JNI_ARM64/libtun2socks.so") bytes)"
  fi
else
  echo "    Warning: Could not resolve tun2socks arm64 archive URL."
fi

echo "==> Done. Contents of $JNI_ARM64:"
ls -lh "$JNI_ARM64" || true
