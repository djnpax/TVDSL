#!/usr/bin/env bash

set -uo pipefail

HW5="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
SPIN=${SPIN:-spin}
NUSMV=${NUSMV:-NuSMV}

cd "$HW5"
mkdir -p logs

echo ">> NuSMV: peterson.smv"
$NUSMV models/peterson.smv > logs/nusmv_peterson.log 2>&1
echo ">> NuSMV: peterson_broken.smv"
$NUSMV models/peterson_broken.smv > logs/nusmv_peterson_broken.log 2>&1

echo ">> Spin: peterson.pml"
cd "$HW5/models"
$SPIN -a peterson.pml > "$HW5/logs/spin_peterson_compile.log" 2>&1
gcc -O2 -o pan pan.c 2>>"$HW5/logs/spin_peterson_compile.log"
for name in p1 p2a p2b p3 p4 p5; do
    echo ">> Spin peterson.pml LTL $name (без fairness)"
    ./pan -a -N "$name" > "$HW5/logs/spin_peterson_${name}.log" 2>&1
    if [ -f peterson.pml.trail ]; then
        $SPIN -t -p peterson.pml > "$HW5/logs/spin_peterson_${name}.trail.txt" 2>&1
        rm -f peterson.pml.trail
    fi
done

echo ">> Spin peterson.pml с -f (fairness)"
$SPIN -a -f peterson.pml > "$HW5/logs/spin_peterson_fair_compile.log" 2>&1
gcc -O2 -o pan pan.c 2>>"$HW5/logs/spin_peterson_fair_compile.log"
for name in p1 p4 p5; do
    ./pan -a -f -N "$name" > "$HW5/logs/spin_peterson_fair_${name}.log" 2>&1
done

echo ">> Spin: peterson_broken.pml"
$SPIN -a peterson_broken.pml > "$HW5/logs/spin_peterson_broken_compile.log" 2>&1
gcc -O2 -o pan pan.c 2>>"$HW5/logs/spin_peterson_broken_compile.log"
./pan -a -N p1 > "$HW5/logs/spin_peterson_broken_p1.log" 2>&1
if [ -f peterson_broken.pml.trail ]; then
    $SPIN -t -p peterson_broken.pml > "$HW5/logs/spin_peterson_broken_p1.trail.txt" 2>&1
    rm -f peterson_broken.pml.trail
fi

cd "$HW5"
echo ">> done. Логи в $HW5/logs/"
ls -la logs/
echo ">> Версии: $($SPIN -V 2>&1 | head -1); $($NUSMV -v 2>&1 | grep -i 'This is NuSMV' | head -1)"
