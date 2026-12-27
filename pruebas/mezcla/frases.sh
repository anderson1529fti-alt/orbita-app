#!/bin/bash
# 8.0 fase 3 · compila el motor del remix (sin su paquete) y la prueba de las partes y las frases, y la corre.
# Uso: pruebas/mezcla/frases.sh
set -e
D=$(mktemp -d); R=$(cd "$(dirname "$0")/../.." && pwd)
sed '1s/^package .*;$//' "$R/android-audio/NovaAudioEngine.java" > "$D/NovaAudioEngine.java"
sed '1s/^package .*;$//' "$R/android-player/NovaRemix.java" > "$D/NovaRemix.java"
sed '1s/^package .*;$//' "$R/android-player/NovaDj.java" > "$D/NovaDj.java"
sed '1s/^package .*;$//' "$R/android-player/NovaFx.java" > "$D/NovaFx.java"
sed '1s/^package .*;$//' "$R/android-player/NovaTrucos.java" > "$D/NovaTrucos.java"
sed '1s/^package .*;$//' "$R/android-player/NovaPartes.java" > "$D/NovaPartes.java"
sed '1s/^package .*;$//' "$R/android-player/NovaOrden.java" > "$D/NovaOrden.java"
sed '1s/^package .*;$//' "$R/android-player/NovaSynth.java" > "$D/NovaSynth.java"
sed '1s/^package .*;$//' "$R/android-player/NovaMaster.java" > "$D/NovaMaster.java"
sed '1s/^package .*;$//' "$R/android-player/NovaVozStudio.java" > "$D/NovaVozStudio.java"
sed '1s/^package .*;$//' "$R/android-player/NovaFirma.java" > "$D/NovaFirma.java"
sed '1s/^package .*;$//' "$R/android-player/NovaEscucha.java" > "$D/NovaEscucha.java"
sed '1s/^package .*;$//' "$R/android-player/NovaBanda.java" > "$D/NovaBanda.java"
cp "$R/pruebas/mezcla/PruebaFrases.java" "$D/"
javac -nowarn -d "$D" "$D/NovaAudioEngine.java" "$D/NovaRemix.java" "$D/NovaDj.java" "$D/NovaFx.java" "$D/NovaTrucos.java" "$D/NovaPartes.java" "$D/NovaOrden.java" "$D/NovaSynth.java" "$D/NovaMaster.java" "$D/NovaVozStudio.java" "$D/NovaFirma.java" "$D/NovaEscucha.java" "$D/NovaBanda.java" "$D/PruebaFrases.java" 2>&1 | grep -v "^Picked up\|^Note:" || true
java -Xmx900m -cp "$D" PruebaFrases "$D" 2>&1 | grep -v "^Picked up"
