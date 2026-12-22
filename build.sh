#!/bin/bash
# Baut „Kaminuhr Launcher“ (Startbildschirm fuer Senioreneinrichtungen) ohne Gradle, nur mit den Android-Build-Tools.
#   ./build.sh   -> out/kaminuhr-launcher-<version>.apk   (Paket de.mu1989.kaminuhr.launcher)
# Voraussetzungen: JDK 17, Android SDK mit build-tools 36.0.0, platforms;android-36 und cmdline-tools (d8).
# Umgebung:  ANDROID_SDK  (Standard: $ANDROID_HOME oder ~/Android/Sdk)
#            KEYSTORE, KEYSTORE_PASS_FILE, KEY_ALIAS  (eigener Schluessel zum Signieren; ohne KEYSTORE wird ein Debug-Schluessel erzeugt)
set -euo pipefail
VC=24; VN=1.3.4; PKG=de.mu1989.kaminuhr.launcher; NAME="Kaminuhr Launcher"
SDK=${ANDROID_SDK:-${ANDROID_HOME:-$HOME/Android/Sdk}}; BT=$SDK/build-tools/36.0.0; JAR=$SDK/platforms/android-36/android.jar
D8=$SDK/cmdline-tools/latest/bin/d8; [ -x "$D8" ] || D8=$BT/d8
cd "$(dirname "$0")"; O=out; rm -rf $O; mkdir -p $O/gen $O/classes $O/dex $O/res $O/assets
cp -r res/* $O/res/
printf '<?xml version="1.0" encoding="utf-8"?>\n<resources><string name="app_name">%s</string><string name="hintergrund_text">Bewegte Kamin- und Jahreszeiten-Szene mit echtem Wetter</string></resources>\n' "$NAME" > $O/res/values/strings.xml
cp assets/schoner.html $O/assets/schoner.html
grep -q 'const AUSGABE_STANDARD = "heim";' $O/assets/schoner.html   # ruhige Heim-Ausgabe der Szene
$BT/aapt2 compile --dir $O/res -o $O/res.zip
$BT/aapt2 link -o $O/base.apk -I $JAR --manifest AndroidManifest.xml --java $O/gen -A $O/assets \
  --rename-manifest-package $PKG --min-sdk-version 25 --target-sdk-version 36 --version-code $VC --version-name $VN $O/res.zip
javac --release 17 -encoding UTF-8 -classpath $JAR -d $O/classes $(find src $O/gen -name '*.java')
$D8 --release --min-api 25 --lib $JAR --output $O/dex $(find $O/classes -name '*.class')
(cd $O/dex && jar uf0M ../base.apk classes.dex 2>/dev/null || jar -u -M -f ../base.apk classes.dex)
$BT/zipalign -p -f 4 $O/base.apk $O/aligned.apk
APK=$O/kaminuhr-launcher-$VN.apk
if [ -z "${KEYSTORE:-}" ]; then
  KEYSTORE=$O/debug.p12; KEYSTORE_PASS_FILE=$O/debug.pass; KEY_ALIAS=debug; echo android > $KEYSTORE_PASS_FILE
  keytool -genkeypair -keystore $KEYSTORE -storetype PKCS12 -storepass android -alias debug -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Debug" >/dev/null 2>&1
fi
$BT/apksigner sign --ks "$KEYSTORE" --ks-type PKCS12 --ks-pass file:"$KEYSTORE_PASS_FILE" --ks-key-alias "${KEY_ALIAS:-mu1989-apps}" --out $APK $O/aligned.apk
$BT/apksigner verify --print-certs $APK | grep -E "SHA-256"
ls -la $APK
