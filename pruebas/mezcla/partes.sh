#!/bin/bash
# 9.0 beta 4 · compila el motor del remix (sin su paquete) y la prueba de las partes de una canción (NovaPartes), y la corre.
# Uso: pruebas/mezcla/partes.sh [partes|bordes|trozos|orden]
set -e
D=$(mktemp -d); R=$(cd "$(dirname "$0")/../.." && pwd)
for f in "$R"/android-player/Nova{Banda,Dj,Escucha,Firma,Fx,Master,Orden,Partes,QC,Remix,Synth,Trucos,VozStudio}.java "$R/android-audio/NovaAudioEngine.java"; do sed '1s/^package .*;$//' "$f" > "$D/$(basename "$f")"; done
cp "$R/pruebas/mezcla/PruebaPartes.java" "$D/"
javac -nowarn -d "$D" "$D"/*.java 2>&1 | grep -v "^Picked up\|^Note:" || true
java -Xmx1500m -Dstdout.encoding=UTF-8 -cp "$D" PruebaPartes "$D" "$@" 2>&1 | { grep -v "^Picked up" || true; }; exit "${PIPESTATUS[0]}"
