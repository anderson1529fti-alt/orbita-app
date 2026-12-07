"""NOVA Voice Studio fase C · dice cada trozo (trozos.jsonl) con un motor, como lo hace la app (VozPropia.kt): piper:<voz>[:hablante]
o kokoro:<voz>. Uso: python3 -I synth.py <carpeta de descargas> <trozos.jsonl> <motor> <carpeta de salida> [noise] [noiseW] [ids]"""
import json, sys, time, unicodedata, wave, os
import numpy as np, onnxruntime as ort

a = sys.argv[1:]
F = a[0]
tro = [json.loads(l) for l in open(a[1], encoding="utf-8") if l.strip()]
motor = a[2]; out = a[3]; os.makedirs(out, exist_ok=True)
noise = float(a[4]) if len(a) > 4 and a[4] != "-" else None
noisew = float(a[5]) if len(a) > 5 and a[5] != "-" else None
solo = a[6].split(",") if len(a) > 6 else None
so = ort.SessionOptions(); so.intra_op_num_threads = 2; so.inter_op_num_threads = 1

def wav(path, x, sr):
    x = np.clip(np.asarray(x, dtype=np.float32).reshape(-1), -1, 1)
    with wave.open(path, "wb") as w:
        w.setnchannels(1); w.setsampwidth(2); w.setframerate(sr); w.writeframes((x * 32767).astype("<i2").tobytes())

kind, name = motor.split(":", 1)[0], motor.split(":", 1)[1]
if kind == "piper":
    voz, _, spk = name.partition(":")
    d = f"{F}/dl-piper/vits-piper-{voz}"
    cfg = json.load(open(f"{d}/{voz}.onnx.json", encoding="utf-8"))
    mp = cfg["phoneme_id_map"]; sr = cfg["audio"]["sample_rate"]; inf = cfg["inference"]
    ns = noise if noise is not None else inf["noise_scale"]; nw = noisew if noisew is not None else inf["noise_w"]
    sess = ort.InferenceSession(f"{d}/{voz}.onnx", so, providers=["CPUExecutionProvider"])
    has_sid = any(i.name == "sid" for i in sess.get_inputs())
    sid = cfg.get("speaker_id_map", {}).get(spk, 0) if spk else 0
    def say(t):
        ids = []; pad = mp["_"][0]
        for s in t["ph"]:
            ids += mp["^"]; ids.append(pad)
            for p in s:
                for ch in unicodedata.normalize("NFD", p):
                    if ch in mp: ids += mp[ch]; ids.append(pad)
            ids += mp["$"]
        ls = 1 / min(1.6, max(0.6, t["vel"]))
        feeds = {"input": np.array([ids], dtype=np.int64), "input_lengths": np.array([len(ids)], dtype=np.int64),
                 "scales": np.array([ns, inf["length_scale"] * ls, nw], dtype=np.float32)}
        if has_sid: feeds["sid"] = np.array([sid], dtype=np.int64)
        return sess.run(None, feeds)[0].reshape(-1)
else:
    d = f"{F}/dl-kokoro"; sr = 24000
    vocab = json.load(open(f"{F}/dl-pkg/x/kokoro_onnx/config.json", encoding="utf-8"))["vocab"]
    voices = np.load(f"{d}/voices-v1.0.bin")
    mix = [(v.split("*")[0], float(v.split("*")[1]) if "*" in v else 1.0) for v in name.split("+")]
    vs = sum(voices[v] * w for v, w in mix) / sum(w for _, w in mix)
    sess = ort.InferenceSession(f"{d}/kokoro-v1.0.fp16.onnx", so, providers=["CPUExecutionProvider"])
    def say(t):
        # (como hdIds en VozPropia.kt: los fonemas seguidos, la «ch» como un solo sonido)
        ps = " ".join("".join(s) for s in t["ph"]).strip().replace("tʃ", "ʧ").replace("dʒ", "ʤ")
        toks = [vocab[c] for c in ps if c in vocab][:510]
        feeds = {"tokens": np.array([[0, *toks, 0]], dtype=np.int64), "style": vs[len(toks)].astype(np.float32),
                 "speed": np.array([min(2.0, max(0.5, t["vel"]))], dtype=np.float32)}
        return sess.run(None, feeds)[0].reshape(-1)

say(tro[0])  # (calentar)
t_syn = 0; t_aud = 0
for t in tro:
    if solo and t["id"] not in solo: continue
    t0 = time.time(); x = say(t); t_syn += time.time() - t0; t_aud += len(x) / sr
    wav(f"{out}/{t['id']}-{t['estilo']}-{t['i']}.wav", x, sr)
print(json.dumps({"motor": motor, "noise": noise, "noisew": noisew, "sr": sr, "rtf": round(t_syn / max(t_aud, 1e-9), 3), "audio_s": round(t_aud, 1)}))
