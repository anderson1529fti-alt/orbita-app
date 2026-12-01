#!/bin/bash
# 7.0 beta 3 · compila NovaVoces (sin su paquete) con ONNX Runtime para Java y prueba a separar la voz de una canción de
# mentira con el modelo de verdad. Uso: pruebas/mezcla/voces.sh <onnxruntime-1.20.0.jar> <UVR_MDXNET_1_9703.onnx> [carpeta]
set -e
JAR=${1:?jar de onnxruntime}; MODEL=${2:?modelo}; OUT=${3:-}
D=$(mktemp -d); R=$(cd "$(dirname "$0")/../.." && pwd)
sed '1s/^package .*;$//' "$R/android-player/NovaVoces.java" > "$D/NovaVoces.java"
# (NovaVoces solo necesita de NovaRemix su interfaz Separator)
printf 'final class NovaRemix { interface Separator { int ctx(); int block(); float[] vocals(float[] in) throws Exception; } }\n' > "$D/NovaRemix.java"
cp "$R/pruebas/mezcla/PruebaVoces.java" "$D/"
javac -nowarn -cp "$JAR" -d "$D" "$D/NovaRemix.java" "$D/NovaVoces.java" "$D/PruebaVoces.java" 2>&1 | grep -v "^Picked up\|^Note:" || true
java -Xmx1200m -cp "$D:$JAR" PruebaVoces "$MODEL" "$R/pruebas/mezcla/voz-prueba.wav" $OUT 2>&1 | grep -v "^Picked up"
