#!/bin/bash
# 6.2 · compila Armonia.kt y Mezcla.kt (sin su paquete) con la prueba del orden, y la corre. Necesita kotlinc
# (KOTLINC=/ruta/a/kotlinc si no está en el PATH)
set -e
K=${KOTLINC:-kotlinc}; D=$(mktemp -d); R=$(cd "$(dirname "$0")/../.." && pwd)
for f in Armonia Mezcla; do sed '1s/^package .*$//' "$R/android-ui/$f.kt" > "$D/$f.kt"; done
cp "$R/pruebas/mezcla/PruebaOrden.kt" "$D/"
"$K" -nowarn "$D/Armonia.kt" "$D/Mezcla.kt" "$D/PruebaOrden.kt" -include-runtime -d "$D/o.jar" 2>&1 | grep -v "^Picked up\|^warning" || true
java -cp "$D/o.jar" PruebaOrdenKt 2>&1 | grep -v "^Picked up"
