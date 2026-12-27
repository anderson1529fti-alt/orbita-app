#!/bin/bash
# 9.0 beta 4 · compila Parejas.kt (sin su paquete) con lo que usa (Mezcla, Armonia, Sesion y el motor del mashup) y su prueba, y la corre.
# Necesita kotlinc (KOTLINC=/ruta/a/kotlinc si no está en el PATH)
set -e
K=${KOTLINC:-kotlinc}; D=$(mktemp -d); R=$(cd "$(dirname "$0")/../.." && pwd); mkdir "$D/j" "$D/k"
for f in android-audio/NovaAudioEngine android-player/NovaRemix android-player/NovaDj android-player/NovaFx android-player/NovaTrucos android-player/NovaPartes android-player/NovaOrden android-player/NovaSynth android-player/NovaMaster android-player/NovaVozStudio android-player/NovaFirma android-player/NovaEscucha android-player/NovaBanda android-player/NovaQC android-player/NovaKaraoke android-player/NovaMashup; do
  sed '1s/^package .*;$//' "$R/$f.java" > "$D/j/$(basename $f).java"
done
javac -nowarn -d "$D/c" "$D"/j/*.java 2>&1 | grep -v "^Picked up\|^Note:" || true
for f in Armonia Mezcla Sesion Parejas; do sed '1s/^package .*$//' "$R/android-ui/$f.kt" > "$D/k/$f.kt"; done
cp "$R/pruebas/mezcla/PruebaParejas.kt" "$D/k/"
"$K" -nowarn -cp "$D/c" "$D"/k/*.kt -include-runtime -d "$D/o.jar" 2>&1 | grep -v "^Picked up\|^warning" || true
java -Dstdout.encoding=UTF-8 -cp "$D/o.jar:$D/c" PruebaParejasKt 2>&1 | grep -v "^Picked up"; exit "${PIPESTATUS[0]}"
