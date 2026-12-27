#!/bin/bash
# NOVA Voice Studio · fase C · ¿qué voz se entiende mejor? Dice las mismas frases (frases.txt) con la voz HD (Kokoro) y con
# las voces de Piper, igual que la app (los fonemas de Fonemas.kt, la dirección y la cadena de NovaVozStudio), y Whisper
# (small) las escucha y cuenta las palabras que entiende mal. También mide lo rápida que va cada una y deja las muestras.
# Todo se baja de GitHub (las voces de Piper, en el formato de sherpa-onnx; Kokoro, de kokoro-onnx).
# Uso: pruebas/voz-hd/medir.sh <carpeta de trabajo>
set -e
R=$(cd "$(dirname "$0")/../.." && pwd); W=${1:?carpeta de trabajo}; mkdir -p "$W"; cd "$W"
G=https://github.com; SH=$G/k2-fsa/sherpa-onnx/releases/download; KO=$G/thewh1teagle/kokoro-onnx/releases/download/model-files-v1.0
get() { [ -s "$1" ] || { curl -fsSL --retry 3 -o "$1.tmp" "$2" && mv "$1.tmp" "$1"; }; }
mkdir -p dl-kokoro dl-piper dl-asr dl-pkg h/src h/cls
get dl-kokoro/kokoro-v1.0.fp16.onnx $KO/kokoro-v1.0.fp16.onnx; get dl-kokoro/voices-v1.0.bin $KO/voices-v1.0.bin
VOCES="es_ES-sharvard-medium es_ES-davefx-medium es_MX-ald-medium es_AR-daniela-high es_MX-claude-high es_ES-carlfm-x_low"
for v in $VOCES; do [ -d dl-piper/vits-piper-$v ] || { get dl-piper/$v.tar.bz2 $SH/tts-models/vits-piper-$v.tar.bz2; tar xjf dl-piper/$v.tar.bz2 -C dl-piper; rm dl-piper/$v.tar.bz2; }; done
[ -d dl-asr/sherpa-onnx-whisper-small ] || { get dl-asr/w.tar.bz2 $SH/asr-models/sherpa-onnx-whisper-small.tar.bz2; tar xjf dl-asr/w.tar.bz2 -C dl-asr; rm dl-asr/w.tar.bz2; }
[ -d kotlinc ] || { get kc.zip $G/JetBrains/kotlin/releases/download/v2.0.21/kotlin-compiler-2.0.21.zip; unzip -q kc.zip; }
[ -x venv/bin/python ] || { python3 -m venv venv; venv/bin/pip install -q onnxruntime==1.20.0 "numpy<2.3" sherpa-onnx; }
# (el vocabulario de Kokoro, de su paquete)
[ -s dl-pkg/x/kokoro_onnx/config.json ] || { venv/bin/pip download -q --no-deps kokoro-onnx==0.4.9 -d dl-pkg; unzip -q -o dl-pkg/*.whl -d dl-pkg/x; }
# el motor de la app, sin su paquete
sed '1s/^package .*$//' "$R/android-ui/Fonemas.kt" > h/src/Fonemas.kt
sed '1s/^package .*;$//' "$R/android-audio/NovaAudioEngine.java" > h/src/NovaAudioEngine.java
for f in NovaRemix NovaDj NovaFx NovaTrucos NovaPartes NovaOrden NovaSynth NovaMaster NovaVozStudio NovaFirma NovaEscucha NovaBanda; do sed '1s/^package .*;$//' "$R/android-player/$f.java" > h/src/$f.java; done
cp "$R/pruebas/voz-hd/Harness.kt" h/src/
javac -nowarn -encoding UTF-8 -d h/cls h/src/*.java 2>&1 | grep -v "^Picked up\|^Note:" || true
kotlinc/bin/kotlinc -cp h/cls -d h/cls h/src/Fonemas.kt h/src/Harness.kt 2>&1 | grep -v "^Picked up\|warning" || true
CP=h/cls:kotlinc/lib/kotlin-stdlib.jar; FR="$R/pruebas/voz-hd/frases.txt"
java -Dfile.encoding=UTF-8 -cp $CP HarnessKt prep "$FR" trozos.jsonl 2>&1 | grep -v "^Picked up" || true
PY="venv/bin/python -I"
$PY "$R/pruebas/voz-hd/synth.py" "$W" trozos.jsonl kokoro:ef_dora dichos/kokoro-ef_dora
$PY "$R/pruebas/voz-hd/synth.py" "$W" trozos.jsonl piper:es_ES-sharvard-medium:F dichos/piper-sharvard-F
for v in $VOCES; do [ "$v" = es_ES-sharvard-medium ] || $PY "$R/pruebas/voz-hd/synth.py" "$W" trozos.jsonl piper:$v dichos/piper-$v - - a1,a2,a3,a4,a5,a6,a7,a8,a9,a10; done
for v in em_alex em_santa; do $PY "$R/pruebas/voz-hd/synth.py" "$W" trozos.jsonl kokoro:$v dichos/kokoro-$v - - a1,a2,a3,a4,a5,a6,a7,a8,a9,a10; done
# las muestras (la misma frase con cada estilo), con su cadena, a 44,1 kHz
for d in kokoro-ef_dora piper-sharvard-F; do java -Dfile.encoding=UTF-8 -cp $CP HarnessKt monta "$FR" dichos/$d muestras/$d 2>&1 | grep -v "^Picked up" || true; done
$PY "$R/pruebas/voz-hd/asr.py" "$W" "$FR" dichos/* 2>&1 | grep -v "resampler\|sample_rate\|AcceptWave\|^$"
