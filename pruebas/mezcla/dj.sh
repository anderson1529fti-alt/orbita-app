#!/bin/bash
# 9.0 beta 2 · compila el motor de las mezclas (sin su paquete) con la prueba de la Mezcla de DJ, y la corre.
set -e
D=$(mktemp -d); R=$(cd "$(dirname "$0")/../.." && pwd)
for f in android-audio/NovaAudioEngine android-player/NovaRemix android-player/NovaDj android-player/NovaFx android-player/NovaTrucos android-player/NovaPartes android-player/NovaOrden android-player/NovaSynth android-player/NovaMaster android-player/NovaVozStudio android-player/NovaFirma android-player/NovaEscucha android-player/NovaBanda android-player/NovaQC; do
  sed '1s/^package .*;$//' "$R/$f.java" > "$D/$(basename $f).java"
done
cp "$R/pruebas/mezcla/PruebaDj.java" "$D/"
javac -nowarn -d "$D" "$D"/*.java 2>&1 | grep -v "^Picked up\|^Note:" || true
java -Dstdout.encoding=UTF-8 -cp "$D" PruebaDj 2>&1 | grep -v "^Picked up"; exit "${PIPESTATUS[0]}"
