#!/bin/bash
# 9.0 · compila Cuentas.kt (la ruleta, la baraja y lo que se pide; sin su paquete) con su prueba, y la corre. Necesita kotlinc
# (KOTLINC=/ruta/a/kotlinc si no está en el PATH)
set -e
K=${KOTLINC:-kotlinc}; D=$(mktemp -d); R=$(cd "$(dirname "$0")/../.." && pwd)
sed '1s/^package .*$//' "$R/android-ui/Cuentas.kt" > "$D/Cuentas.kt"
cp "$R/pruebas/inicio/PruebaInicio.kt" "$D/"
"$K" -nowarn "$D"/*.kt -include-runtime -d "$D/o.jar" 2>&1 | grep -v "^Picked up\|^warning" || true
java -Dstdout.encoding=UTF-8 -cp "$D/o.jar" PruebaInicioKt 2>&1 | grep -v "^Picked up"; exit "${PIPESTATUS[0]}"
