#!/bin/bash
# 8.0 fase 7 · compila el mastering de Nova (sin su paquete) con su prueba y la corre (usa ffmpeg para comparar).
# Uso: pruebas/mezcla/master.sh [carpeta donde dejar los WAV y FLAC de la prueba]
set -e
D=$(mktemp -d); R=$(cd "$(dirname "$0")/../.." && pwd); OUT=${1:-$D}
sed '1s/^package .*;$//' "$R/android-player/NovaMaster.java" > "$D/NovaMaster.java"
cp "$R/pruebas/mezcla/PruebaMaster.java" "$D/"
javac -nowarn -d "$D" "$D"/*.java 2>&1 | grep -v "^Picked up\|^Note:" || true
java -Xmx1200m -cp "$D" PruebaMaster "$OUT" 2>&1 | grep -v "^Picked up"
