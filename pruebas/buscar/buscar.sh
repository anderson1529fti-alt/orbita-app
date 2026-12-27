#!/bin/bash
# 9.0 beta 5 · compila Hallar.kt, Discoteca.kt y Rebusca.kt (sin su paquete) con sus pruebas, y las corre. Necesita kotlinc (KOTLINC=/ruta/a/kotlinc si no
# está en el PATH)
set -e
K=${KOTLINC:-kotlinc}; D=$(mktemp -d); R=$(cd "$(dirname "$0")/../.." && pwd)
for f in Hallar Discoteca Rebusca; do sed "1s/^package .*$//" "$R/android-ui/$f.kt" > "$D/$f.kt"; done
cp "$R"/pruebas/buscar/Prueba*.kt "$D/"
"$K" -nowarn "$D"/*.kt -include-runtime -d "$D/o.jar" 2>&1 | grep -v "^Picked up\|^warning" || true
java -Dstdout.encoding=UTF-8 -cp "$D/o.jar" PruebaBuscarKt 2>&1 | grep -v "^Picked up"; exit "${PIPESTATUS[0]}"
