#!/usr/bin/env bash
set -uo pipefail
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
Z3_BIN="${Z3:-z3}"
FUNNYC="${FUNNYC:-java -jar $ROOT/libs/funnyc.jar}"
if ! "$Z3_BIN" --version >/dev/null 2>&1; then
  echo "z3 не найден; установите (https://github.com/Z3Prover/z3/releases) или задайте Z3=/путь/z3" >&2
  exit 3
fi
status=0
for f in "$@"; do
  dir="$(mktemp -d)"
  if ! $FUNNYC --smt "$dir" "$f" >/dev/null; then
    echo "vc: компиляция $f не удалась"
    status=1
    rm -rf "$dir"
    continue
  fi
  for smt in "$dir"/*.smt2; do
    out=$("$Z3_BIN" "$smt" 2>/dev/null)
    sat_lines=$(printf '%s\n' "$out" | grep -c '^sat')
    total=$(printf '%s\n' "$out" | grep -cE '^(sat|unsat|unknown)')
    if [ "$sat_lines" -eq 0 ] && [ "$total" -gt 0 ]; then
      verdict="unsat   OK"
    else
      verdict="sat     КОНТРПРИМЕР ($sat_lines из $total обязательств)"
      status=2
    fi
    printf "%-42s %s\n" "$(basename "$f")/$(basename "$smt" .smt2)" "$verdict"
  done
  rm -rf "$dir"
done
exit $status
