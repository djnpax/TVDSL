#!/usr/bin/env bash

set -euo pipefail
cd "$(dirname "$0")"
JAVA_HOME="${JAVA_HOME:-}"
JAVAC="${JAVA_HOME:+$JAVA_HOME/bin/}javac"
JAVA="${JAVA_HOME:+$JAVA_HOME/bin/}java"
command -v "$JAVAC" >/dev/null 2>&1 || JAVAC=javac
command -v "$JAVA"  >/dev/null 2>&1 || JAVA=java
"$JAVAC" --release 21 HoareChecker.java
"$JAVA" HoareChecker
