#!/bin/bash
# 9.0 beta 6 · «Dibuja tu noche»: compila Senda.kt, Cielo.kt, Armonia.kt y Mezcla.kt (sin su paquete) con su prueba, y la corre. Necesita kotlinc
# (KOTLINC=/ruta/a/kotlinc si no está en el PATH)
set -e
K=${KOTLINC:-kotlinc}; D=$(mktemp -d); R=$(cd "$(dirname "$0")/../.." && pwd)
for f in Senda Cielo Armonia Mezcla; do sed '1s/^package .*$//' "$R/android-ui/$f.kt" > "$D/$f.kt"; done; cp "$R/pruebas/noche/PruebaSenda.kt" "$D/"
"$K" -nowarn "$D"/*.kt -include-runtime -d "$D/o.jar" 2>&1 | grep -v "^Picked up\|^warning" || true
java -Dstdout.encoding=UTF-8 -cp "$D/o.jar" PruebaSendaKt 2>&1 | grep -v "^Picked up"; exit "${PIPESTATUS[0]}"
