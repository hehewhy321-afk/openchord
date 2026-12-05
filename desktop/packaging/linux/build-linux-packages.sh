#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "$SCRIPT_DIR/../../.." && pwd)"

TAG="${TAG:-}"
if [ -z "$TAG" ]; then
  if [ -n "${VERSION:-}" ]; then
    TAG="v${VERSION#v}"
  else
    VER="$(grep -E 'bitchordVersionName' "$REPO_ROOT/build.gradle.kts" | sed -E 's/.*"([^"]+)".*/\1/' | head -n1)"
    TAG="v${VER}"
  fi
fi
VERSION="${VERSION:-${TAG#v}}"
ARCH="${ARCH:-x86_64}"

APP_IMAGE_DIR="${APP_IMAGE_DIR:-$REPO_ROOT/desktop/build/compose/binaries/main-release/app/OpenChord}"
OUT_DIR="${OUT_DIR:-$REPO_ROOT/release-assets}"
APPIMAGETOOL_BIN="${APPIMAGETOOL_BIN:-appimagetool}"
NFPM_BIN="${NFPM_BIN:-nfpm}"
MPV_BIN="${MPV_BIN:-}"
MPV_BUNDLE_DIR="${MPV_BUNDLE_DIR:-}"

if [ ! -x "$APP_IMAGE_DIR/bin/OpenChord" ]; then
  if [ -d "$REPO_ROOT/desktop/build/compose/binaries" ]; then
    echo "Available jpackage binaries under desktop/build/compose/binaries:" >&2
    find "$REPO_ROOT/desktop/build/compose/binaries" -maxdepth 4 >&2 || true
  fi
  echo "Expected jpackage binary at $APP_IMAGE_DIR/bin/OpenChord" >&2
  exit 1
fi

mkdir -p "$OUT_DIR"
WORK_DIR="$(mktemp -d)"
trap 'rm -rf "$WORK_DIR"' EXIT

stage_mpv() {
  local usr_dir="$1"
  mkdir -p "$usr_dir/bin"
  if [ -n "$MPV_BUNDLE_DIR" ] && [ -x "$MPV_BUNDLE_DIR/AppRun" ]; then
    mkdir -p "$usr_dir/lib/openchord-mpv"
    cp -a "$MPV_BUNDLE_DIR/." "$usr_dir/lib/openchord-mpv/"
    cat > "$usr_dir/bin/mpv" <<'EOF'
#!/bin/sh
HERE="$(cd "$(dirname "$0")/.." && pwd)"
exec "$HERE/lib/openchord-mpv/AppRun" "$@"
EOF
    chmod 0755 "$usr_dir/bin/mpv"
  elif [ -n "$MPV_BIN" ] && [ -f "$MPV_BIN" ]; then
    cp -L "$MPV_BIN" "$usr_dir/bin/mpv"
    chmod 0755 "$usr_dir/bin/mpv"
  else
    echo "MPV_BUNDLE_DIR (with AppRun) or MPV_BIN must be set to stage mpv" >&2
    exit 1
  fi
}

# 1. Stage AppDir and build AppImage
APP_DIR="$WORK_DIR/OpenChord.AppDir"
mkdir -p "$APP_DIR/opt/openchord" "$APP_DIR/usr/bin" \
  "$APP_DIR/usr/share/applications" "$APP_DIR/usr/share/icons/hicolor/512x512/apps"

cp -a "$APP_IMAGE_DIR/." "$APP_DIR/opt/openchord/"
install -m 0755 "$SCRIPT_DIR/AppRun" "$APP_DIR/AppRun"
install -m 0644 "$SCRIPT_DIR/openchord.desktop" "$APP_DIR/openchord.desktop"
install -m 0644 "$SCRIPT_DIR/openchord.desktop" "$APP_DIR/usr/share/applications/openchord.desktop"
install -m 0644 "$SCRIPT_DIR/openchord.png" "$APP_DIR/openchord.png"
install -m 0644 "$SCRIPT_DIR/openchord.png" "$APP_DIR/.DirIcon"
install -m 0644 "$SCRIPT_DIR/openchord.png" "$APP_DIR/usr/share/icons/hicolor/512x512/apps/openchord.png"
ln -sf ../../opt/openchord/bin/OpenChord "$APP_DIR/usr/bin/openchord"

stage_mpv "$APP_DIR/usr"
chmod -R u+rwX,go+rX "$APP_DIR"

export APPIMAGE_EXTRACT_AND_RUN=1
ARCH="$ARCH" "$APPIMAGETOOL_BIN" "$APP_DIR" "$OUT_DIR/OpenChord-${TAG}-linux-${ARCH}.AppImage"

# 2. Build .deb (and optional .rpm) via nFPM (declares system mpv dependency).
# nFPM rejects symlinks inside `type: tree` directories, so dereference any jpackage symlinks.
NFPM_APP_IMAGE_DIR="$WORK_DIR/nfpm-app-image"
mkdir -p "$NFPM_APP_IMAGE_DIR"
cp -aL "$APP_IMAGE_DIR/." "$NFPM_APP_IMAGE_DIR/"
chmod -R u+rwX,go+rX "$NFPM_APP_IMAGE_DIR"

PACKAGING_DIR="$SCRIPT_DIR"
VERSION="$VERSION" APP_IMAGE_DIR="$NFPM_APP_IMAGE_DIR" PACKAGING_DIR="$PACKAGING_DIR" \
  "$NFPM_BIN" package --config "$SCRIPT_DIR/nfpm.yaml" --packager deb --target "$OUT_DIR/openchord_${VERSION}_amd64.deb"

if [ "${BUILD_RPM:-0}" = "1" ]; then
  VERSION="$VERSION" APP_IMAGE_DIR="$NFPM_APP_IMAGE_DIR" PACKAGING_DIR="$PACKAGING_DIR" \
    "$NFPM_BIN" package --config "$SCRIPT_DIR/nfpm.yaml" --packager rpm --target "$OUT_DIR/openchord-${VERSION}-1.${ARCH}.rpm"
fi

# 3. Optional portable .tar.gz (only built when BUILD_TARBALL=1)
if [ "${BUILD_TARBALL:-0}" = "1" ]; then
  TAR_NAME="OpenChord-${TAG}-linux-${ARCH}"
  TAR_ROOT="$WORK_DIR/$TAR_NAME"
  mkdir -p "$TAR_ROOT/opt/openchord" "$TAR_ROOT/usr/bin"
  cp -a "$APP_IMAGE_DIR/." "$TAR_ROOT/opt/openchord/"
  install -m 0755 "$SCRIPT_DIR/AppRun" "$TAR_ROOT/AppRun"
  install -m 0644 "$SCRIPT_DIR/openchord.desktop" "$TAR_ROOT/openchord.desktop"
  install -m 0644 "$SCRIPT_DIR/openchord.png" "$TAR_ROOT/openchord.png"
  ln -sf ../../opt/openchord/bin/OpenChord "$TAR_ROOT/usr/bin/openchord"
  stage_mpv "$TAR_ROOT/usr"

  tar -C "$WORK_DIR" -czf "$OUT_DIR/${TAR_NAME}.tar.gz" "$TAR_NAME"
fi
