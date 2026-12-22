#!/bin/bash
# 9.0 · compila AjustesBusca.kt (sin su paquete) con su prueba, y la corre: el buscador de los Ajustes, que todo lo que
# encuentra existe en sus pantallas, y que no se ha perdido ninguno de los ajustes que había. Necesita kotlinc
# (KOTLINC=/ruta/a/kotlinc si no está en el PATH)
set -e
K=${KOTLINC:-kotlinc}; D=$(mktemp -d); R=$(cd "$(dirname "$0")/../.." && pwd)
sed '1s/^package .*$//' "$R/android-ui/AjustesBusca.kt" > "$D/AjustesBusca.kt"
cp "$R/pruebas/ajustes/PruebaAjustes.kt" "$D/"
"$K" -nowarn "$D"/*.kt -include-runtime -d "$D/o.jar" 2>&1 | grep -v "^Picked up\|^warning" || true
java -Dstdout.encoding=UTF-8 -Dfile.encoding=UTF-8 -cp "$D/o.jar" PruebaAjustesKt "$R/android-ui" 2>&1 | grep -v "^Picked up"; exit "${PIPESTATUS[0]}"
