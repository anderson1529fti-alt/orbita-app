"""Fase C · Whisper (small) escucha las frases a1..a10 de cada motor y cuenta las palabras que entiende mal (WER).
Uso: python3 -I asr.py <carpeta de descargas> <frases.txt> <carpeta con a*-natural-0.wav> [más carpetas…]"""
import sys, os, wave, re, json, unicodedata
import numpy as np, sherpa_onnx

F = sys.argv.pop(1)
W = f"{F}/dl-asr/sherpa-onnx-whisper-small"
rec = sherpa_onnx.OfflineRecognizer.from_whisper(encoder=f"{W}/small-encoder.int8.onnx", decoder=f"{W}/small-decoder.int8.onnx",
                                                 tokens=f"{W}/small-tokens.txt", language="es", task="transcribe", num_threads=4)
ref = {}
for l in open(sys.argv[1], encoding="utf-8"):
    if l.startswith("a") and "|natural|" in l:
        i, _, t = l.strip().split("|", 2); ref[i] = t
NUM = {"20": "veinte", "40": "cuarenta", "8": "ocho", "3": "tres"}
def norm(s):
    s = s.lower().replace("«", " ").replace("»", " ")
    s = "".join(c for c in unicodedata.normalize("NFD", s) if unicodedata.category(c) != "Mn")
    s = re.sub(r"[^a-z0-9ñ ]", " ", s)
    return [NUM.get(w, w) for w in s.split()]
def wer(r, h):
    d = list(range(len(h) + 1))
    for i in range(1, len(r) + 1):
        p, d[0] = d[0], i
        for j in range(1, len(h) + 1):
            p, d[j] = d[j], min(d[j] + 1, d[j - 1] + 1, p + (r[i - 1] != h[j - 1]))
    return d[len(h)]
def lee(p):
    with wave.open(p) as w:
        x = np.frombuffer(w.readframes(w.getnframes()), dtype="<i2").astype(np.float32) / 32768
        if w.getnchannels() == 2: x = x[::2]
        return x, w.getframerate()
for d in sys.argv[2:]:
    errs = 0; tot = 0; malas = []
    for i, t in sorted(ref.items(), key=lambda kv: int(kv[0][1:])):
        p = f"{d}/{i}-natural-0.wav"
        if not os.path.exists(p): continue
        x, sr = lee(p)
        s = rec.create_stream(); s.accept_waveform(sr, x); rec.decode_stream(s)
        h = s.result.text.strip(); r = norm(t); e = wer(r, norm(h)); errs += e; tot += len(r)
        if e: malas.append(f"{i}: «{h}»")
    print(json.dumps({"motor": os.path.basename(d), "wer": round(errs / max(tot, 1), 3), "errores": errs, "palabras": tot}, ensure_ascii=False))
    for m in malas: print("    " + m)
