#!/bin/bash
# 9.0 · compila EntradaCuentas.kt, Baraja.kt y Giro.kt con su prueba, y la corre: las ocho animaciones con las que se abre Órbita.
# Necesita kotlinc (KOTLINC=/ruta/a/kotlinc si no está en el PATH)
set -e
K=${KOTLINC:-kotlinc}; D=$(mktemp -d); R=$(cd "$(dirname "$0")/../.." && pwd)
for f in EntradaCuentas Baraja Giro; do sed 's/__PACKAGE__/prueba/g' "$R/android-ui/$f.kt" > "$D/$f.kt"; done
cp "$R/pruebas/entrada/PruebaEntrada.kt" "$D/"
"$K" -nowarn "$D"/*.kt -include-runtime -d "$D/o.jar" 2>&1 | grep -v "^Picked up\|^warning" || true
java -Dstdout.encoding=UTF-8 -Dfile.encoding=UTF-8 -cp "$D/o.jar" prueba.PruebaEntradaKt "$R/android-ui" 2>&1 | grep -v "^Picked up"; exit "${PIPESTATUS[0]}"
