#!/bin/bash
# 8.0 fase 4 · compila el sintetizador y el motor del remix (sin su paquete), con la prueba del sintetizador, y la corre.
# Uso: pruebas/mezcla/sinte.sh [carpeta donde dejar cada sonido en WAV]
set -e
D=$(mktemp -d); R=$(cd "$(dirname "$0")/../.." && pwd); OUT=${1:-$D}
sed '1s/^package .*;$//' "$R/android-audio/NovaAudioEngine.java" > "$D/NovaAudioEngine.java"
for f in NovaRemix NovaDj NovaFx NovaTrucos NovaPartes NovaOrden NovaSynth NovaMaster NovaVozStudio NovaFirma NovaEscucha NovaBanda; do sed '1s/^package .*;$//' "$R/android-player/$f.java" > "$D/$f.java"; done
cp "$R/pruebas/mezcla/PruebaSinte.java" "$R/pruebas/mezcla/PruebaFrases.java" "$D/"
javac -nowarn -d "$D" "$D"/*.java 2>&1 | grep -v "^Picked up\|^Note:" || true
java -Xmx1200m -cp "$D" PruebaSinte "$OUT" 2>&1 | grep -v "^Picked up"
