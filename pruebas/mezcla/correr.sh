#!/bin/bash
# 6.2 · compila el motor (sin su paquete) y la prueba, y la corre
set -e
D=$(mktemp -d); R=$(cd "$(dirname "$0")/../.." && pwd)
sed '1s/^package .*;$//' "$R/android-audio/NovaAudioEngine.java" > "$D/NovaAudioEngine.java"
cp "$R/pruebas/mezcla/PruebaMezcla.java" "$D/"
javac -nowarn -d "$D" "$D/NovaAudioEngine.java" "$D/PruebaMezcla.java" 2>&1 | grep -v "^Picked up\|^Note:" || true
java -cp "$D" PruebaMezcla 2>&1 | grep -v "^Picked up"
