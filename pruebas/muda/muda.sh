#!/bin/bash
# 9.0 · compila Ola.kt, Pila.kt, Cuentas.kt, Metronomo.kt y Malla.kt con sus pruebas, y las corre: cómo pasa Órbita de unos colores a
# otros, cómo se van las ventanas y las pantallas, cómo cuentan los números, a qué compás va lo que no para y las líneas de triángulos.
# Necesita kotlinc (KOTLINC=/ruta/a/kotlinc si no está en el PATH)
set -e
K=${KOTLINC:-kotlinc}; D=$(mktemp -d); R=$(cd "$(dirname "$0")/../.." && pwd)
for f in Ola Pila Cuentas Metronomo Malla; do sed 's/__PACKAGE__/prueba/g' "$R/android-ui/$f.kt" > "$D/$f.kt"; done; cp "$R"/pruebas/muda/*.kt "$D/"
"$K" -nowarn "$D"/*.kt -include-runtime -d "$D/o.jar" 2>&1 | grep -v "^Picked up\|^warning" || true
m=0; for p in PruebaMudaKt PruebaPilaKt PruebaCuentasKt PruebaMallaKt; do java -Dstdout.encoding=UTF-8 -Dfile.encoding=UTF-8 -cp "$D/o.jar" prueba.$p 2>&1 | grep -v "^Picked up"; [ "${PIPESTATUS[0]}" = 0 ] || m=1; done; exit $m
