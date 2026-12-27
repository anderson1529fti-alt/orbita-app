#!/bin/bash
# 8.0 fase 1 · compila el motor de sonido y los efectos de Nova DJ Studio (sin su paquete) y su prueba, y la corre.
# Uso: pruebas/mezcla/efectos.sh
set -e
D=$(mktemp -d); R=$(cd "$(dirname "$0")/../.." && pwd)
sed '1s/^package .*;$//' "$R/android-audio/NovaAudioEngine.java" > "$D/NovaAudioEngine.java"
sed '1s/^package .*;$//' "$R/android-player/NovaFx.java" > "$D/NovaFx.java"
sed '1s/^package .*;$//' "$R/android-player/NovaTrucos.java" > "$D/NovaTrucos.java"
cp "$R/pruebas/mezcla/PruebaEfectos.java" "$D/"
javac -nowarn -d "$D" "$D/NovaAudioEngine.java" "$D/NovaFx.java" "$D/NovaTrucos.java" "$D/PruebaEfectos.java" 2>&1 | grep -v "^Picked up\|^Note:" || true
java -Xmx900m -cp "$D" PruebaEfectos 2>&1 | grep -v "^Picked up"
