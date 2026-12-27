#!/bin/bash
# 8.2 beta 2 · compila la banda de Nova (y lo que usa) y su prueba, y la corre. Uso: pruebas/mezcla/banda.sh [carpeta para los WAV]
set -e
D=$(mktemp -d); R=$(cd "$(dirname "$0")/../.." && pwd); OUT=${1:-}
for f in android-audio/NovaAudioEngine.java android-player/NovaRemix.java android-player/NovaDj.java android-player/NovaFx.java android-player/NovaTrucos.java android-player/NovaPartes.java android-player/NovaOrden.java android-player/NovaSynth.java android-player/NovaBanda.java android-player/NovaMaster.java android-player/NovaVozStudio.java android-player/NovaFirma.java android-player/NovaEscucha.java; do
  sed '1s/^package .*;$//' "$R/$f" > "$D/$(basename $f)"
done
cp "$R/pruebas/mezcla/PruebaBanda.java" "$D/"
javac -nowarn -d "$D" "$D"/*.java 2>&1 | grep -v "^Picked up\|^Note:" || true
java -Xmx1500m -cp "$D" PruebaBanda $OUT 2>&1 | grep -v "^Picked up"
