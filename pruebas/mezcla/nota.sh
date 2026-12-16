#!/bin/bash
# 8.4 beta 7 · compila el juez del karaoke con nota (NovaNota, sin su paquete) y corre su prueba.
set -e
D=$(mktemp -d); R=$(cd "$(dirname "$0")/../.." && pwd)
sed '1s/^package .*;$//' "$R/android-player/NovaNota.java" > "$D/NovaNota.java"
cp "$R/pruebas/mezcla/PruebaNota.java" "$D/"
javac -nowarn -d "$D" "$D"/*.java 2>&1 | grep -v "^Picked up\|^Note:" || true
java -Dstdout.encoding=UTF-8 -cp "$D" PruebaNota 2>&1 | grep -v "^Picked up"
