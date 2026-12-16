#!/bin/bash
# 8.4 beta 9 · compila la letra del karaoke (NovaLetra, sin su paquete) y corre su prueba.
set -e
D=$(mktemp -d); R=$(cd "$(dirname "$0")/../.." && pwd)
sed '1s/^package .*;$//' "$R/android-player/NovaLetra.java" > "$D/NovaLetra.java"
cp "$R/pruebas/mezcla/PruebaLetra.java" "$D/"
javac -nowarn -d "$D" "$D"/*.java 2>&1 | grep -v "^Picked up\|^Note:" || true
java -Dstdout.encoding=UTF-8 -cp "$D" PruebaLetra 2>&1 | grep -v "^Picked up"
