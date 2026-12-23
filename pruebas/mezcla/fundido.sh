#!/bin/bash
# 9.0 · el motor de la app y el que piensa cada cambio, los de verdad, tocando canciones enteras: las inventadas de Temas.kt y, si se
# le da una carpeta, todas con todas las de la carpeta («id.f32»: 48 kHz, dos canales, coma flotante; «id.11»: 11 025 Hz, un canal).
# Necesita kotlinc (KOTLINC=/ruta/a/kotlinc si no está en el PATH) y unos 6 GB. Con PARTES=motor,temas,estilos,disco se eligen partes;
# con OPCIONES="-Dver=1 -Destilo=suave -Dseg=4" se ven todos los cambios o se prueba otro estilo u otra duración en la carpeta.
set -e
K=${KOTLINC:-kotlinc}; D=$(mktemp -d); R=$(cd "$(dirname "$0")/../.." && pwd); mkdir "$D/o"
sed '1s/^package .*;$/package orbita;/' "$R/android-audio/NovaAudioEngine.java" > "$D/NovaAudioEngine.java"
for f in Mezcla Analisis; do sed '1s/^package .*$/package orbita/' "$R/android-ui/$f.kt" > "$D/$f.kt"; done
cp "$R"/pruebas/mezcla/{Temas,Banco,PruebaFundido,Motor}.kt "$D/"
javac -nowarn -d "$D/o" "$D/NovaAudioEngine.java" 2>&1 | grep -v "^Picked up\|^Note" || true
"$K" -nowarn -cp "$D/o" "$D"/{Mezcla,Analisis,Temas,Banco,PruebaFundido,Motor}.kt -include-runtime -d "$D/f.jar" 2>&1 | grep -v "^Picked up\|^warning" || true
java -Xmx6g -Dpartes="${PARTES:-motor,temas,estilos,disco}" $OPCIONES -cp "$D/f.jar:$D/o" orbita.PruebaFundidoKt "$@" 2>&1 | grep -v "^Picked up"
