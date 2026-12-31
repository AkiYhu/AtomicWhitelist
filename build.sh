#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "$0")" && pwd)"
BUILD="$ROOT/build"
DIST="$ROOT/dist"
ANDROID_JAR="${ANDROID_JAR:-$HOME/android.jar}"
API_JAR="$ROOT/libs/api-102.0.0.jar"
SERVICE_JAR="$ROOT/libs/service-102.0.0.jar"
INTERFACE_JAR="$ROOT/libs/interface-102.0.0.jar"
KEYSTORE="${KEYSTORE:-$ROOT/keystore/release.keystore}"
KS_PASS="${KS_PASS:-changeit}"
KEY_ALIAS="${KEY_ALIAS:-atomicwhitelist}"
VERSION_NAME="1.0"
VERSION_CODE="1"


# libxposed jars are not vendored in git; fetch them from Maven Central on
# first build (AAR -> classes.jar).
fetch_lib() {
    local name="$1" jar="$2"
    if [ ! -f "$jar" ]; then
        echo "fetching libxposed $name 102.0.0 from Maven Central"
        mkdir -p "$ROOT/libs"
        local tmp; tmp="$(mktemp -d)"
        curl -fsSL -o "$tmp/$name.aar" \
            "https://repo.maven.apache.org/maven2/io/github/libxposed/$name/102.0.0/$name-102.0.0.aar"
        (cd "$tmp" && unzip -q -o "$name.aar" classes.jar && mv classes.jar "$jar")
        rm -rf "$tmp"
    fi
}
fetch_lib api "$API_JAR"
fetch_lib service "$SERVICE_JAR"
fetch_lib interface "$INTERFACE_JAR"

for tool in aapt2 curl unzip javac d8 zipalign apksigner zip keytool; do
    if ! command -v "$tool" >/dev/null 2>&1; then
        echo "missing required tool: $tool" >&2
        exit 1
    fi
done
if [ ! -f "$ANDROID_JAR" ]; then
    echo "android.jar not found: $ANDROID_JAR (set ANDROID_JAR)" >&2
    exit 1
fi

rm -rf "$BUILD"
mkdir -p "$BUILD/classes" "$BUILD/gen" "$BUILD/dex" "$DIST"

echo "[1/7] aapt2 compile"
aapt2 compile --dir "$ROOT/res" -o "$BUILD/res.zip"

echo "[2/7] aapt2 link"
aapt2 link \
    -o "$BUILD/base.apk" \
    -I "$ANDROID_JAR" \
    --manifest "$ROOT/AndroidManifest.xml" \
    -R "$BUILD/res.zip" \
    --java "$BUILD/gen" \
    --min-sdk-version 26 \
    --target-sdk-version 35 \
    --version-code "$VERSION_CODE" \
    --version-name "$VERSION_NAME" \
    --auto-add-overlay

echo "[3/7] javac"
find "$ROOT/src" "$BUILD/gen" -name '*.java' > "$BUILD/sources.txt"
javac \
    -encoding UTF-8 \
    -source 11 -target 11 \
    -Xlint:-options \
    -classpath "$ANDROID_JAR:$API_JAR:$SERVICE_JAR:$INTERFACE_JAR" \
    -d "$BUILD/classes" \
    @"$BUILD/sources.txt"

echo "[4/7] d8"
find "$BUILD/classes" -name '*.class' > "$BUILD/classes.txt"
# Service library and its generated AIDL interface are implementation
# dependencies, so their classes are merged into classes.dex; the Xposed API
# stays compile-only (provided by the framework).
d8 \
    --release \
    --min-api 26 \
    --lib "$ANDROID_JAR" \
    --classpath "$API_JAR" \
    --output "$BUILD/dex" \
    @"$BUILD/classes.txt" \
    "$SERVICE_JAR" \
    "$INTERFACE_JAR"

echo "[5/7] package APK"
cp "$BUILD/base.apk" "$BUILD/unsigned.apk"
(cd "$BUILD/dex" && zip -q "$BUILD/unsigned.apk" classes.dex)
(cd "$ROOT/resources" && zip -q -r "$BUILD/unsigned.apk" META-INF)

echo "[6/7] zipalign"
zipalign -f 4 "$BUILD/unsigned.apk" "$BUILD/aligned.apk"

echo "[7/7] sign"
if [ ! -f "$KEYSTORE" ]; then
    mkdir -p "$(dirname "$KEYSTORE")"
    keytool -genkeypair -v \
        -keystore "$KEYSTORE" \
        -storepass "$KS_PASS" -keypass "$KS_PASS" \
        -alias "$KEY_ALIAS" \
        -keyalg RSA -keysize 2048 -validity 10000 \
        -dname "CN=AtomicWhitelist, O=OpenSource, C=CN" >/dev/null 2>&1
fi
OUT="$DIST/AtomicWhitelist-${VERSION_NAME}.apk"
rm -f "$OUT"
apksigner sign \
    --ks "$KEYSTORE" \
    --ks-key-alias "$KEY_ALIAS" \
    --ks-pass "pass:$KS_PASS" \
    --key-pass "pass:$KS_PASS" \
    --out "$OUT" \
    "$BUILD/aligned.apk"
rm -f "$OUT.idsig"
apksigner verify --verbose "$OUT"

echo
echo "Built: $OUT"
ls -lh "$OUT"
