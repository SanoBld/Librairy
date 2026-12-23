#!/usr/bin/env bash
# Wraps the Linux build of one app (it already carries its own Java) in an AppDir, ready for appimagetool.
#   tools/appimage.sh <id> <AppDir>
set -euo pipefail
cd "$(dirname "$0")/.."
ID="$1"; APPDIR="$2"
prop() { sed -n "s/^$1=//p" "apps/$ID/app.properties"; }
PKG="librairy-$ID"
mkdir -p "$APPDIR/usr"
cp -r "apps/$ID/desktop/build/compose/binaries/main/app/$(prop name)/." "$APPDIR/usr/"
cp "apps/$ID/desktop/icons/icon.png" "$APPDIR/$PKG.png"
cat > "$APPDIR/$PKG.desktop" <<DESK
[Desktop Entry]
Type=Application
Name=$(prop name)
Comment=$(prop description)
Exec=$PKG
Icon=$PKG
Terminal=false
Categories=$(prop linuxCategory);
DESK
cat > "$APPDIR/AppRun" <<RUN
#!/bin/sh
HERE="\$(dirname "\$(readlink -f "\$0")")"
exec "\$HERE/usr/bin/$(prop name)" "\$@"
RUN
chmod +x "$APPDIR/AppRun"
