#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT"
JAVAC_BIN="${JAVAC:-javac}"
JAR_BIN="${JAR:-jar}"
JAVA_BIN="${JAVA:-java}"
if [ -x /tmp/jdk-21/bin/java ]; then JAVAC_BIN=/tmp/jdk-21/bin/javac; JAR_BIN=/tmp/jdk-21/bin/jar; JAVA_BIN=/tmp/jdk-21/bin/java; fi

echo "== 1/4 Сборка (javac, без внешних зависимостей) =="
JAVAC="$JAVAC_BIN" JAR="$JAR_BIN" bash scripts/build.sh | tail -3

if [ "${1:-}" != "--no-test" ]; then
  echo
  echo "== 2/4 SelfTest: компиляция, золотые значения, исключения JVM, контракты, POJO, VC =="
  timeout 300 "$JAVA_BIN" -cp "build/fat:libs/funny-runtime.jar" selftest.SelfTest | tail -3
fi

echo
echo "== 3/4 Демо: ТЗ-пример growarray ([42, 0, 0, 17]) и многозначный возврат =="
rm -rf demo && mkdir -p demo
"$JAVA_BIN" -jar libs/funnyc.jar --runtime-jar libs/funny-runtime.jar \
  examples/growarray.funny --run grow </dev/null
"$JAVA_BIN" -jar libs/funnyc.jar --runtime-jar libs/funny-runtime.jar \
  examples/divide.funny --run divide 17 5 </dev/null
echo "-- то же с --runtime-asserts (контракты проверяются в рантайме) --"
"$JAVA_BIN" -jar libs/funnyc.jar --runtime-jar libs/funny-runtime.jar \
  --runtime-asserts examples/divide.funny --run divide 17 5 </dev/null
echo "-- нарушение requires при --runtime-asserts: контрпример вместо UB --"
"$JAVA_BIN" -jar libs/funnyc.jar --runtime-jar libs/funny-runtime.jar \
  --runtime-asserts examples/divide.funny --run divide 17 0 </dev/null || echo "(exit=$? — контракт поймал UB)"
echo "-- деление на ноль без контракта: чистое исключение JVM --"
"$JAVA_BIN" -jar libs/funnyc.jar --runtime-jar libs/funny-runtime.jar \
  examples/exceptions.funny --run divzero 5 0 </dev/null || echo "(exit=$?)"

echo
echo "== 4/4 Демо: вызов из обычной Java (harness/Main.java, сценарий из ТЗ) =="
for x in arith divide aliasing sumArr minmax3 fact exceptions; do
  "$JAVA_BIN" -jar libs/funnyc.jar -o demo "examples/$x.funny" >/dev/null </dev/null
done
"$JAVAC_BIN" -cp "demo:libs/funny-runtime.jar" -d demo harness/Main.java
"$JAVA_BIN" -cp "demo:libs/funny-runtime.jar" Main
echo
echo "== Демо завершено. Полный список: java -jar libs/funnyc.jar --help =="
