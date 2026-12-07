#!/bin/bash
# 8.0 fase 6 · compila NovaVoces y NovaStems (sin su paquete) con ONNX Runtime para Java y prueba a separar las 4 pistas
# de una canción de mentira con los modelos de verdad.
# Uso: pruebas/mezcla/pistas.sh <onnxruntime-1.20.0.jar> <UVR_MDXNET_1_9703.onnx> <kuielab_a_drums.onnx> <kuielab_a_bass.onnx> [carpeta]
set -e
JAR=${1:?jar de onnxruntime}; VOZ=${2:?modelo de voz}; BAT=${3:?modelo de batería}; BAJ=${4:?modelo de bajo}; OUT=${5:-}
D=$(mktemp -d); R=$(cd "$(dirname "$0")/../.." && pwd)
sed '1s/^package .*;$//' "$R/android-player/NovaVoces.java" > "$D/NovaVoces.java"
sed '1s/^package .*;$//' "$R/android-player/NovaStems.java" > "$D/NovaStems.java"
# (solo necesitan de NovaRemix sus interfaces Separator y Stems)
printf 'final class NovaRemix { interface Separator { int ctx(); int block(); float[] vocals(float[] in) throws Exception; } interface Stems extends Separator { int puede(); float[][] stems(float[] in, int need) throws Exception; } static final int P_VOZ = 1, P_BAT = 2, P_BAJ = 4; }\n' > "$D/NovaRemix.java"
cp "$R/pruebas/mezcla/PruebaVoces.java" "$R/pruebas/mezcla/PruebaPistas.java" "$D/"
javac -nowarn -cp "$JAR" -d "$D" "$D/NovaRemix.java" "$D/NovaVoces.java" "$D/NovaStems.java" "$D/PruebaVoces.java" "$D/PruebaPistas.java" 2>&1 | grep -v "^Picked up\|^Note:" || true
java -Xmx2500m -cp "$D:$JAR" PruebaPistas "$VOZ" "$BAT" "$BAJ" "$R/pruebas/mezcla/voz-prueba.wav" $OUT 2>&1 | grep -v "^Picked up"
