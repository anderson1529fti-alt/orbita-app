#!/bin/bash
# NOVA Voice Studio · fases A y B · compila la dirección, la pronunciación y la cadena de la voz (sin su paquete) con su
# prueba, y la corre con la voz de prueba (voz-prueba.wav). Uso: pruebas/mezcla/vozestudio.sh [carpeta para las muestras]
set -e
D=$(mktemp -d); R=$(cd "$(dirname "$0")/../.." && pwd); OUT=${1:-$D}
sed '1s/^package .*;$//' "$R/android-audio/NovaAudioEngine.java" > "$D/NovaAudioEngine.java"
for f in NovaRemix NovaDj NovaFx NovaTrucos NovaPartes NovaOrden NovaSynth NovaMaster NovaVozStudio NovaFirma NovaEscucha NovaBanda; do sed '1s/^package .*;$//' "$R/android-player/$f.java" > "$D/$f.java"; done
cp "$R/pruebas/mezcla/PruebaVozEstudio.java" "$D/"
javac -nowarn -encoding UTF-8 -d "$D" "$D"/*.java 2>&1 | grep -v "^Picked up\|^Note:" || true
java -Xmx1500m -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 -cp "$D" PruebaVozEstudio "$R/pruebas/mezcla/voz-prueba.wav" "$OUT" 2>&1 | grep -v "^Picked up"
