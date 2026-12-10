#!/usr/bin/env bash
# Prueba de humo de la versión release (con R8) en el emulador de GitHub:
# instala, abre la app y revisa que siga viva y sin "FATAL EXCEPTION".
# Deja una captura en android/smoke/ para revisarla.
set -u
APK="${1:-app/build/outputs/apk/release/app-release.apk}"
PKG=app.monavi
mkdir -p smoke
adb install -r "$APK" || { echo "No se pudo instalar"; exit 1; }
adb logcat -c
adb shell am start -W -n "$PKG/.MainActivity"
sleep 25
adb exec-out screencap -p > smoke/inicio.png
adb logcat -d > smoke/logcat.txt
if grep -q "FATAL EXCEPTION" smoke/logcat.txt && grep -A3 "FATAL EXCEPTION" smoke/logcat.txt | grep -q "$PKG"; then
  echo "La app se cerró:"; grep -A40 "FATAL EXCEPTION" smoke/logcat.txt | head -80; exit 1
fi
if ! adb shell pidof "$PKG" >/dev/null; then
  echo "La app no sigue abierta"; tail -100 smoke/logcat.txt; exit 1
fi
echo "La versión release abre bien."
