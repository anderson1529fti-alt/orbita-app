#!/bin/bash
# 9.0 beta 2 · el estribillo: compila NovaEscucha y NovaRemix (con lo que necesitan) y la prueba, y la corre
# (con «cancion salida.wav "a8 E8 b8 E8"», solo escribe esa canción inventada)
set -e
D=$(mktemp -d); R=$(cd "$(dirname "$0")/../.." && pwd)
for f in "$R"/android-player/Nova{Banda,Dj,Escucha,Firma,Fx,Master,Orden,Partes,QC,Remix,Synth,Trucos,VozStudio}.java "$R/android-audio/NovaAudioEngine.java"; do sed '1s/^package .*;$//' "$f" > "$D/$(basename "$f")"; done
cp "$R/pruebas/mezcla/PruebaCoro.java" "$D/"
javac -nowarn -d "$D" "$D"/*.java 2>&1 | grep -v "^Picked up\|^Note:" || true
java -Xmx1500m -cp "$D" PruebaCoro "$R/android-ui/res/raw/nova_canta.bin" ${1:+"$2" "$3"} 2>&1 | { grep -v "^Picked up" || true; }; exit "${PIPESTATUS[0]}"
