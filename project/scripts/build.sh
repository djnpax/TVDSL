#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
BUILD="$ROOT/build"
LIBS="$ROOT/libs"
JAVAC_BIN="${JAVAC:-javac}"
JAR_BIN="${JAR:-jar}"

echo "== Проект Funny→JVM: сборка (javac) =="
echo "ROOT   : $ROOT"
echo "JAVAC  : $("$JAVAC_BIN" -version 2>&1)"

if ! "$JAVAC_BIN" -version 2>&1 | grep -qE 'javac 2[1-9]'; then
  echo "WARNING: ожидался JDK 21+, проверьте версию javac" >&2
fi

rm -rf "$BUILD"
mkdir -p "$BUILD/hw1" "$BUILD/hw2" "$BUILD/hw3" "$BUILD/hw4" "$BUILD/funnyc" "$BUILD/tests" "$BUILD/runtime" "$LIBS"

TMPLIST="$(mktemp)"
trap 'rm -f "$TMPLIST"' EXIT

compile() {
  local module="$1"; shift
  local cp="$1"; shift
  : > "$TMPLIST"
  local src
  for src in "$@"; do
    find "$src" -name '*.java' >> "$TMPLIST"
  done
  if [ -s "$TMPLIST" ]; then
    "$JAVAC_BIN" -encoding UTF-8 ${cp:+-cp "$cp"} -d "$BUILD/$module" @"$TMPLIST"
  fi
  echo "  [ok] $module"
}

compile hw1     ""                                                    "$ROOT/hw1/src/main/java"
compile hw2     "$BUILD/hw1"                                          "$ROOT/hw2/src/main/java"
compile hw3     "$BUILD/hw2:$BUILD/hw1"                               "$ROOT/hw3/src/main/java"
compile hw4     "$BUILD/hw3:$BUILD/hw2:$BUILD/hw1"                    "$ROOT/hw4/src/main/java"
compile funnyc  "$BUILD/hw4:$BUILD/hw3:$BUILD/hw2:$BUILD/hw1"         "$ROOT/funnyc/src/main/java"
compile tests   "$BUILD/funnyc:$BUILD/hw4:$BUILD/hw3:$BUILD/hw2:$BUILD/hw1" \
                                                        "$ROOT/funnyc/src/test/java/selftest"

"$JAVAC_BIN" --release 8 -encoding UTF-8 -d "$BUILD/runtime" "$ROOT/runtime/ImmutableIntArray.java"
"$JAR_BIN" cf "$LIBS/funny-runtime.jar" -C "$BUILD/runtime" ImmutableIntArray.class
echo "  [ok] funny-runtime.jar (class file version 52, Java 8+)"

FAT="$BUILD/fat"
rm -rf "$FAT"
mkdir -p "$FAT"
cp -r "$BUILD/hw1/." "$FAT/"
cp -r "$BUILD/hw2/." "$FAT/"
cp -r "$BUILD/hw3/." "$FAT/"
cp -r "$BUILD/hw4/." "$FAT/"
cp -r "$BUILD/tests/." "$FAT/"
cp -r "$BUILD/funnyc/." "$FAT/"
"$JAR_BIN" cfe "$LIBS/funnyc.jar" Main -C "$FAT" .
echo "  [ok] funnyc.jar (java -jar libs/funnyc.jar --help)"

echo "== Готово. =="
