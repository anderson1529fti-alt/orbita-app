#!/bin/bash
# 9.0 beta 3 · compila las cuentas de la memoria (sin su paquete ni nada de Android) con su prueba, y la corre. Necesita kotlinc
# (KOTLINC=/ruta/a/kotlinc si no está en el PATH)
set -e
K=${KOTLINC:-kotlinc}; D=$(mktemp -d); R=$(cd "$(dirname "$0")/../.." && pwd)
for f in Json Acentos Meses Historial Cuando Pregunta Aparatos Partes Citas Contado Apuntes Retrato Apego Recordar Reconoce; do sed '1s/^package .*$//' "$R/android-ui/$f.kt" > "$D/$f.kt"; done
cp "$R"/pruebas/memoria/*.kt "$D/"
"$K" -nowarn "$D"/*.kt -include-runtime -d "$D/o.jar" 2>&1 | grep -v "^Picked up\|^warning" || true
java -Dstdout.encoding=UTF-8 -cp "$D/o.jar" PruebaMemoriaKt "$@" 2>&1 | grep -v "^Picked up"; exit "${PIPESTATUS[0]}"
