#!/usr/bin/env bash
# build.sh — Build MIDPlay as a Nokia J2ME app (CLDC 1.1 / MIDP 2.0) WITHOUT NetBeans.
#
# Output: dist/MIDPlay.jar + dist/MIDPlay.jad — ready to install on a Nokia
# S40/S60 device or load into KEmulator.
#
# Pipeline (mirrors nbproject/project.properties + build.xml post-build):
#   1. Compile  — JDK 8 javac, -source/-target 1.3, CLDC+MIDP bootclasspath
#   2. Package  — dist/MIDPlay_midlet.jar (compiled classes + res/ + manifest)
#   3. ProGuard — -microedition (preverifies) + shrink/obfuscate → dist/MIDPlay.jar
#   4. JAD      — dist/MIDPlay.jad with the final jar size
#
# WHY JDK 8 IS REQUIRED:
#   CLDC 1.1 ships StringBuffer but NOT StringBuilder. Only -source/-target 1.3
#   (or 1.4) lowers `"a" + b` string concatenation to StringBuffer; JDK 9+ no
#   longer supports source 1.4 and emits StringBuilder at source 7+, which would
#   throw NoClassDefFoundError on a real device. JDK 8 is the last toolchain that
#   produces CLDC-compatible bytecode. ProGuard's -microedition then adds the
#   preverification attributes that CLDC verifiers require.

set -euo pipefail

# ---------------------------------------------------------------------------
SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
cd "$SCRIPT_DIR"

BUILD_DIR="build/standalone"
COMPILED_DIR="$BUILD_DIR/compiled"
MPGRAM_DIR="$BUILD_DIR/mpgram"
MPGRAM_SOURCE_DIR="${MPGRAM_SOURCE_DIR:-third_party/mpgram}"
MPGRAM_RES_DIR="$BUILD_DIR/mpgram-res"
GITHUB_SOURCE_DIR="third_party/github-j2me"
GITHUB_PREP_DIR="$BUILD_DIR/github-j2me"
DISCORD_SOURCE_DIR="third_party/discord-j2me"
DISCORD_PREP_DIR="$BUILD_DIR/discord-j2me"
DISCOFI_SOURCE_DIR="third_party/discofi/src"
DISCOFI_PREP_DIR="$BUILD_DIR/discofi"
OPENTTY_SOURCE_DIR="third_party/opentty/src"
OPENTTY_RES_DIR="$BUILD_DIR/opentty-res"
GAME2048_SOURCE_DIR="third_party/2048-for-J2ME/src"
GAME2048_PREP_DIR="$BUILD_DIR/game2048"
JSR135_STUB_DIR="tools/jsr135-api"
JSR135_STUB_JAR="$BUILD_DIR/jsr135-api.jar"
DIST_DIR="dist"
VERSION="26.11.45"
DEPLOY_DIR="${DEPLOY_DIR:-/var/www/opentty/dist}"

# ProGuard (and only ProGuard) runs on any modern JDK.
RUN_JAVA="${RUN_JAVA:-$(command -v java)}"
PROGUARD_JAR="lib/proguard-ant.jar"
BOOTCP="lib/cldc_1.1.jar:lib/midp_2.0.jar:lib/jsr234_1.0.jar:lib/jsr75_1.0.jar"   # J2ME core APIs + JSR-234 (AMMS) + JSR-75 (FileConnection)

# ---------------------------------------------------------------------------
# Locate JDK 8.
find_jdk8() {
  if [ -n "${JAVA8_HOME:-}" ] && [ -x "$JAVA8_HOME/bin/javac" ]; then
    echo "$JAVA8_HOME"; return 0
  fi
  local p
  p="$(/usr/libexec/java_home -v 1.8 2>/dev/null || true)"   # macOS
  if [ -n "$p" ] && [ -x "$p/bin/javac" ] && "$p/bin/javac" -version 2>&1 | grep -q '1\.8'; then
    echo "$p"; return 0
  fi
  local cand
  for cand in \
      /usr/lib/jvm/temurin-8* \
      /Library/Java/JavaVirtualMachines/*/Contents/Home \
      /opt/homebrew/opt/openjdk@8/libexec/openjdk.jdk/Contents/Home \
      /opt/homebrew/Cellar/temurin@8/*/libexec/openjdk.jdk/Contents/Home \
      "$HOME/.sdkman/candidates/java/"*; do
    if [ -x "$cand/bin/javac" ] && "$cand/bin/javac" -version 2>&1 | grep -q '1\.8'; then
      echo "$cand"; return 0
    fi
  done
  return 1
}

JDK8="$(find_jdk8 || true)"
if [ -z "$JDK8" ]; then
  cat >&2 <<EOF
✗ JDK 8 not found. It is required for a standard J2ME build (see header).

Install it, then re-run. On macOS:

    brew install --cask temurin@8

or with SDKMAN:

    sdk install java 8.0.392-zulu

Then either let this script auto-detect it, or point at it explicitly:

    export JAVA8_HOME=/Library/Java/JavaVirtualMachines/temurin-8.jdk/Contents/Home
EOF
  exit 1
fi
JAVAC="$JDK8/bin/javac"
JAR_TOOL="$JDK8/bin/jar"
echo "• JDK 8 : $JDK8 ($("$JAVAC" -version 2>&1))"

if [ ! -f "$PROGUARD_JAR" ]; then
  echo "✗ ProGuard not found at $PROGUARD_JAR" >&2; exit 1
fi

if [ ! -f "lib/jsr75_1.0.jar" ]; then
  echo "✗ JSR-75 API jar not found at lib/jsr75_1.0.jar" >&2; exit 1
fi

# ---------------------------------------------------------------------------
# Shared MIDlet descriptor attributes (go into both the jar manifest and the
# .jad). Values mirror nbproject/project.properties (manifest.midlets/others).
manifest_body() {
  cat <<EOF
MIDlet-Name: MIDPlay
MIDlet-Vendor: Duy Pham
MIDlet-Version: $VERSION
MIDlet-1: MIDPlay, /Icon.png, midplay.MIDPlay
MicroEdition-Profile: MIDP-2.0
MicroEdition-Configuration: CLDC-1.1
MIDlet-Permissions: javax.microedition.io.Connector.http, javax.microedition.io.Connector.file.read, javax.microedition.io.Connector.file.write, javax.microedition.io.Connector.file.delete
MIDlet-Permissions-Opt: javax.microedition.io.Connector.socket, javax.microedition.io.Connector.serversocket, javax.microedition.io.Connector.https
Nokia-UI-Enhancement: IgnoreProfilesBasedSoundMuting,MusicKeysSupported
progressive_download: enabled
Nokia-MIDlet-S60-Selection-Key-Compatibility: true
Nokia-Scalable-Icon: /Icon.svg
Nokia-Scalable-Icon-MIDlet-1: /Icon.svg
EOF
}

# ---------------------------------------------------------------------------
echo "• Clean"
rm -rf "$BUILD_DIR"; mkdir -p "$COMPILED_DIR" "$DIST_DIR"

echo "• Prepare embedded MPGram (generic edition)"
python3 tools/prepare_mpgram.py "$MPGRAM_SOURCE_DIR" "$MPGRAM_DIR"

echo "• Prepare embedded GitHub-j2me"
python3 tools/prepare_github_j2me.py "$GITHUB_SOURCE_DIR" "$GITHUB_PREP_DIR"
cp -r "$GITHUB_PREP_DIR/gh2me" "$MPGRAM_RES_DIR/"
cp "$GITHUB_PREP_DIR/g.png" "$GITHUB_PREP_DIR/g.svg" \
  "$GITHUB_PREP_DIR/gh2me-file.png" "$GITHUB_PREP_DIR/gh2me-folder.png" "$MPGRAM_RES_DIR/"

echo "• Prepare embedded Discord-j2me"
python3 tools/prepare_discord_j2me.py "$DISCORD_SOURCE_DIR" "$DISCORD_PREP_DIR"

echo "• Prepare embedded Discofi (no Bluetooth)"
python3 tools/prepare_discofi.py "$DISCOFI_SOURCE_DIR" "$DISCOFI_PREP_DIR"

echo "• Prepare embedded OpenTTY"
rm -rf "$OPENTTY_RES_DIR"; mkdir -p "$OPENTTY_RES_DIR"
cp -r "$OPENTTY_SOURCE_DIR/bin" "$OPENTTY_SOURCE_DIR/boot" \
  "$OPENTTY_SOURCE_DIR/etc" "$OPENTTY_SOURCE_DIR/lib" "$OPENTTY_RES_DIR/"
cp "$OPENTTY_SOURCE_DIR/icon.png" "$OPENTTY_RES_DIR/opentty.png"

echo "• Prepare embedded 2048"
python3 tools/prepare_2048.py "$GAME2048_SOURCE_DIR" "$GAME2048_PREP_DIR"

echo "• Prepare JSR-135 recording API"
mkdir -p "$BUILD_DIR/jsr135-api"
"$JAVAC" -source 1.3 -target 1.3 -g:none -bootclasspath "$BOOTCP" \
  -d "$BUILD_DIR/jsr135-api" \
  "$JSR135_STUB_DIR/javax/microedition/media/control/RecordControl.java"
"$JAR_TOOL" cf "$JSR135_STUB_JAR" -C "$BUILD_DIR/jsr135-api" .
BOOTCP="$BOOTCP:$JSR135_STUB_JAR"

echo "• Collect sources"
find src "$MPGRAM_DIR" "$GITHUB_PREP_DIR" "$DISCORD_PREP_DIR/src" "$DISCOFI_PREP_DIR/src" "$GAME2048_PREP_DIR/src" -name '*.java' > "$BUILD_DIR/sources.txt"
find "$OPENTTY_SOURCE_DIR" -maxdepth 1 -name '*.java' > "$BUILD_DIR/opentty-sources.txt"
echo "    $(wc -l < "$BUILD_DIR/sources.txt" | tr -d ' ') MIDPlay files, $(wc -l < "$BUILD_DIR/opentty-sources.txt" | tr -d ' ') OpenTTY files"

echo "• Compile OpenTTY (JDK 8, -source/-target 1.4, CLDC bootclasspath)"
"$JAVAC" -encoding UTF-8 -source 1.4 -target 1.4 -g:none \
  -bootclasspath "$BOOTCP" \
  -d "$COMPILED_DIR" @"$BUILD_DIR/opentty-sources.txt"

echo "• Compile MIDPlay (JDK 8, -source/-target 1.3, CLDC bootclasspath)"
"$JAVAC" -encoding UTF-8 -source 1.3 -target 1.3 -g:none \
  -bootclasspath "$BOOTCP" \
  -classpath "$COMPILED_DIR" \
  -d "$COMPILED_DIR" @"$BUILD_DIR/sources.txt"

echo "• Package dist/MIDPlay_midlet.jar (classes + res/ + embedded apps)"
manifest_body > "$BUILD_DIR/MANIFEST.MF"
"$JAR_TOOL" cfm "$DIST_DIR/MIDPlay_midlet.jar" "$BUILD_DIR/MANIFEST.MF" \
  -C "$COMPILED_DIR" . -C res . -C "$MPGRAM_RES_DIR" . -C "$DISCORD_PREP_DIR/res" . -C "$DISCOFI_PREP_DIR/res" . -C "$OPENTTY_RES_DIR" . -C "$GAME2048_PREP_DIR/res" .

echo "• ProGuard (shrink + obfuscate + -microedition preverify) → dist/MIDPlay.jar"
"$RUN_JAVA" -cp "$PROGUARD_JAR" proguard.ProGuard @midlets.pro

if [ ! -f "$DIST_DIR/MIDPlay.jar" ]; then
  echo "✗ ProGuard did not produce dist/MIDPlay.jar" >&2
  exit 1
fi

echo "• Write dist/MIDPlay.jad"
JAR_SIZE="$(wc -c < "$DIST_DIR/MIDPlay.jar" | tr -d ' ')"
{
  manifest_body
  echo "MIDlet-Jar-URL: MIDPlay.jar"
  echo "MIDlet-Jar-Size: $JAR_SIZE"
} > "$DIST_DIR/MIDPlay.jad"

# ---------------------------------------------------------------------------
# Keep the live OTA directory in sync on this host. Other machines can point
# DEPLOY_DIR elsewhere (or to a non-existent path) to skip the copy.
if [ -d "$DEPLOY_DIR" ] && [ -w "$DEPLOY_DIR" ]; then
  echo "• Deploy → $DEPLOY_DIR"
  cp "$DIST_DIR/MIDPlay.jar" "$DIST_DIR/MIDPlay.jad" "$DEPLOY_DIR/"
else
  echo "• Skip deploy ($DEPLOY_DIR is not a writable directory)"
fi

# ---------------------------------------------------------------------------
echo
echo "✓ Done."
echo "    dist/MIDPlay.jar  ($(du -h "$DIST_DIR/MIDPlay.jar" | cut -f1), $JAR_SIZE bytes)"
echo "    dist/MIDPlay.jad"
echo
echo "  Install MIDPlay.jar + MIDPlay.jad on the device (keep both together)."
