#!/usr/bin/env bash
# Wraps the release app image (createReleaseDistributable) in an AppImage.
#   build-appimage.sh <app dir> <icon png> <out file>
# APPIMAGETOOL and APPIMAGE_RUNTIME name the pinned tool and runtime (the tool would otherwise fetch the
# runtime's moving "continuous" build).
set -euo pipefail

app="$1"
icon="$2"
out="$3"
: "${APPIMAGETOOL:?}" "${APPIMAGE_RUNTIME:?}"

appdir="$(mktemp -d)/Sonora.AppDir"
mkdir -p "$appdir/usr/lib"
cp -a "$app" "$appdir/usr/lib/sonora"
cp "$icon" "$appdir/sonora.png"

cat > "$appdir/AppRun" <<'RUN'
#!/bin/sh
here="$(dirname "$(readlink -f "$0")")"
# glibc's malloc arenas otherwise grow to 8 per core, each holding freed native memory.
export MALLOC_ARENA_MAX="${MALLOC_ARENA_MAX:-2}"
exec "$here/usr/lib/sonora/bin/Sonora" "$@"
RUN
chmod +x "$appdir/AppRun"

# StartupWMClass is the main class AWT names the windows after: GNOME matches them to this entry by it.
cat > "$appdir/sonora.desktop" <<'ENTRY'
[Desktop Entry]
Type=Application
Name=Sonora
Comment=Music player
Exec=Sonora %F
Icon=sonora
Categories=AudioVideo;Audio;Player;
StartupWMClass=io-ymusic-desktop-MainKt
MimeType=audio/mpeg;audio/mp4;audio/x-m4a;audio/aac;audio/flac;audio/x-flac;audio/wav;audio/x-wav;audio/ogg;audio/opus;audio/webm;audio/x-matroska;video/mp4;video/webm;video/x-matroska;
ENTRY

# The tool is itself an AppImage, and runners have no FUSE.
APPIMAGE_EXTRACT_AND_RUN=1 ARCH="$(uname -m)" "$APPIMAGETOOL" --no-appstream --runtime-file "$APPIMAGE_RUNTIME" "$appdir" "$out"
rm -rf "$(dirname "$appdir")"
