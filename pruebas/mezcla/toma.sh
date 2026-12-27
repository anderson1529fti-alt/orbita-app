#!/bin/bash
# 8.4 beta 10 · compila la grabación del karaoke (NovaToma) con el karaoke y el motor de sonido (sin su paquete) y corre su prueba.
set -e
D=$(mktemp -d); R=$(cd "$(dirname "$0")/../.." && pwd)
for f in android-audio/NovaAudioEngine android-player/NovaRemix android-player/NovaDj android-player/NovaFx android-player/NovaTrucos android-player/NovaPartes android-player/NovaOrden android-player/NovaSynth android-player/NovaMaster android-player/NovaVozStudio android-player/NovaFirma android-player/NovaEscucha android-player/NovaBanda android-player/NovaQC android-player/NovaKaraoke android-player/NovaToma; do
  sed '1s/^package .*;$//' "$R/$f.java" > "$D/$(basename $f).java"
done
cp "$R/pruebas/mezcla/PruebaToma.java" "$D/"
javac -nowarn -d "$D" "$D"/*.java 2>&1 | grep -v "^Picked up\|^Note:" || true
java -Xmx800m -Dstdout.encoding=UTF-8 -cp "$D" PruebaToma 2>&1 | grep -v "^Picked up"
