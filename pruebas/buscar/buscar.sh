#!/bin/bash
# 9.0 beta 5 · compila Hallar.kt (sin su paquete) con su prueba, y la corre. Necesita kotlinc (KOTLINC=/ruta/a/kotlinc si no
# está en el PATH)
set -e
K=${KOTLINC:-kotlinc}; D=$(mktemp -d); R=$(cd "$(dirname "$0")/../.." && pwd)
sed '1s/^package .*$//' "$R/android-ui/Hallar.kt" > "$D/Hallar.kt"
cp "$R/pruebas/buscar/PruebaBuscar.kt" "$D/"
"$K" -nowarn "$D"/*.kt -include-runtime -d "$D/o.jar" 2>&1 | grep -v "^Picked up\|^warning" || true
java -Dstdout.encoding=UTF-8 -cp "$D/o.jar" PruebaBuscarKt 2>&1 | grep -v "^Picked up"; exit "${PIPESTATUS[0]}"
