package __PACKAGE__;

import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OnnxValue;
import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtException;
import ai.onnxruntime.OrtSession;

import java.io.File;
import java.io.IOException;
import java.nio.FloatBuffer;
import java.nio.LongBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 8.4 beta 10 · Sacar la letra escuchando: Whisper (de OpenAI, licencia MIT; el «small», en ONNX) sobre la voz separada
 * del karaoke. Escucha la canción en trozos de 30 s y escribe lo que canta con sus tiempos (cada frase, cuándo empieza y
 * acaba). Solo los trozos en que canta (los demás no se escuchan: más rápido y sin inventarse letra en los silencios), sin
 * apoyarse en lo anterior y quitando las frases que se repiten sin parar (así Whisper no se queda en bucle).
 *
 * Sin nada de Android: se prueba en el ordenador (pruebas/mezcla/whisper.sh, con el modelo bajado).
 */
public final class NovaWhisper implements AutoCloseable {
    public static final int SR = 16000;
    static final int N_FFT = 400, HOP = 160, N_MEL = 80, FRAMES = 3000, VENTANA = SR * 30;
    static final int SOT = 50258, EOT = 50257, TRANSCRIBE = 50359, NO_TS = 50363, TS0 = 50364, LANG0 = 50259, LANG1 = 50357;
    static final int CAPAS = 12, MAX_TOKENS = 200;
    /** Los tokens que Whisper nunca debe decir (de su generation_config). */
    static final int[] SUPRIME = { 1, 2, 7, 8, 9, 10, 14, 25, 26, 27, 28, 29, 31, 58, 59, 60, 61, 62, 63, 90, 91, 92, 93, 359, 503, 522, 542, 873, 893, 902, 918,
        922, 931, 1350, 1853, 1982, 2460, 2627, 3246, 3253, 3268, 3536, 3846, 3961, 4183, 4667, 6585, 6647, 7273, 9061, 9383, 10428, 10929, 11938, 12033, 12331,
        12562, 13793, 14157, 14635, 15265, 15618, 16553, 16604, 18362, 18956, 20075, 21675, 22520, 26130, 26161, 26435, 28279, 29464, 31650, 32302, 32470, 36865,
        42863, 47425, 49870, 50254, 50258, 50358, 50359, 50360, 50361, 50362 };
    /** Los idiomas, en el orden de sus tokens (50259…). */
    static final String[] IDIOMAS = ("en zh de es ru ko fr ja pt tr pl ca nl ar sv it id hi fi vi he uk el ms cs ro da hu ta no th ur hr bg lt la mi ml cy sk te fa lv bn sr az sl kn et mk br eu is hy ne mn bs kk sq sw gl mr pa si km sn yo so af oc ka be tg sd gu am yi lo uz fo ht ps tk nn mt sa lb my bo tl mg as tt haw ln ha ba jw su").split(" ");

    /** Una frase cantada: de t0 a t1 (s, en la canción). */
    public static final class Frase {
        public final double t0, t1; public final String texto;
        Frase(double t0, double t1, String texto) { this.t0 = t0; this.t1 = t1; this.texto = texto; }
        @Override public String toString() { return String.format(java.util.Locale.US, "[%.2f → %.2f] %s", t0, t1, texto); }
    }

    final OrtEnvironment env; final OrtSession enc, dec;
    final String[] vocab;           // token → su texto (en bytes de GPT-2)
    final float[][] filtros = melFiltros();
    final float[] hann = new float[N_FFT];
    final float[][] cos = new float[N_FFT / 2 + 1][N_FFT], sin = new float[N_FFT / 2 + 1][N_FFT];
    /** El idioma que ha oído (o el que se le pidió). */
    public String idioma = "";

    /** dir: con encoder.onnx, decoder.onnx y tokenizer.json. hilos: los del procesador que puede usar. */
    public NovaWhisper(File dir, int hilos) throws OrtException, IOException {
        env = OrtEnvironment.getEnvironment();
        OrtSession.SessionOptions o = new OrtSession.SessionOptions();
        o.setIntraOpNumThreads(Math.max(1, hilos));
        o.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT);
        enc = env.createSession(new File(dir, "encoder.onnx").getPath(), o);
        dec = env.createSession(new File(dir, "decoder.onnx").getPath(), o);
        vocab = leeVocab(new File(dir, "tokenizer.json"));
        for (int i = 0; i < N_FFT; i++) hann[i] = (float) (0.5 - 0.5 * Math.cos(2 * Math.PI * i / N_FFT));
        for (int k = 0; k <= N_FFT / 2; k++) for (int n = 0; n < N_FFT; n++) { double a = 2 * Math.PI * k * n / N_FFT; cos[k][n] = (float) Math.cos(a); sin[k][n] = (float) Math.sin(a); }
    }

    // ---------------------------------------------------------------- el oído de Whisper: el espectro en 80 bandas
    /** El banco de filtros mel de Whisper (como librosa: 80 bandas, de 0 a 8 kHz, normalizadas «slaney»). */
    static float[][] melFiltros() {
        int nb = N_FFT / 2 + 1; float[][] f = new float[N_MEL][nb];
        double fmin = 0, fmax = SR / 2.0;
        double mmin = hz2mel(fmin), mmax = hz2mel(fmax);
        double[] pts = new double[N_MEL + 2];
        for (int i = 0; i < N_MEL + 2; i++) pts[i] = mel2hz(mmin + (mmax - mmin) * i / (N_MEL + 1));
        for (int m = 0; m < N_MEL; m++) {
            double lo = pts[m], c = pts[m + 1], hi = pts[m + 2], norm = 2.0 / (hi - lo);
            for (int k = 0; k < nb; k++) {
                double hz = k * (double) SR / N_FFT;
                double v = Math.max(0, Math.min((hz - lo) / (c - lo), (hi - hz) / (hi - c)));
                f[m][k] = (float) (v * norm);
            }
        }
        return f;
    }
    static double hz2mel(double hz) { double fsp = 200.0 / 3; double minLog = 1000, minLogMel = minLog / fsp, step = Math.log(6.4) / 27; return hz < minLog ? hz / fsp : minLogMel + Math.log(hz / minLog) / step; }
    static double mel2hz(double m) { double fsp = 200.0 / 3; double minLog = 1000, minLogMel = minLog / fsp, step = Math.log(6.4) / 27; return m < minLogMel ? m * fsp : minLog * Math.exp(step * (m - minLogMel)); }

    /** El espectro mel (80 × 3000, por bandas) de x[off…off+30 s) (lo que falte, en silencio). */
    float[] espectro(float[] x, int off) {
        int n = VENTANA, pad = N_FFT / 2;
        float[] s = new float[n + 2 * pad];
        for (int i = 0; i < n; i++) s[pad + i] = off + i < x.length ? x[off + i] : 0;
        // (como center=True con «reflect»)
        for (int i = 0; i < pad; i++) { s[pad - 1 - i] = s[pad + 1 + i]; s[pad + n + i] = s[pad + n - 2 - i]; }
        float[] out = new float[N_MEL * FRAMES];
        float[] w = new float[N_FFT]; float[] pot = new float[N_FFT / 2 + 1];
        double mx = -1e9;
        for (int t = 0; t < FRAMES; t++) {
            int o = t * HOP;
            for (int i = 0; i < N_FFT; i++) w[i] = s[o + i] * hann[i];
            for (int k = 0; k <= N_FFT / 2; k++) {
                float re = 0, im = 0; float[] ck = cos[k], sk = sin[k];
                for (int i = 0; i < N_FFT; i++) { re += w[i] * ck[i]; im += w[i] * sk[i]; }
                pot[k] = re * re + im * im;
            }
            for (int m = 0; m < N_MEL; m++) {
                float[] fm = filtros[m]; double e = 0;
                for (int k = 0; k < pot.length; k++) if (fm[k] != 0) e += fm[k] * pot[k];
                double l = Math.log10(Math.max(e, 1e-10));
                out[m * FRAMES + t] = (float) l; if (l > mx) mx = l;
            }
        }
        for (int i = 0; i < out.length; i++) out[i] = (float) ((Math.max(out[i], mx - 8) + 4) / 4);
        return out;
    }

    // ---------------------------------------------------------------- escuchar
    /** Lo que ya lleva (0…1); devuelve false para pararlo. */
    public interface Avance { boolean va(float f); }

    /**
     * La letra de x (voz, mono, 16 kHz). canta: si canta en cada medida de NovaLetra.PASO (o null: escucha todo).
     * lengua: "es", "en"… o "" para que la adivine. null si se paró.
     */
    public List<Frase> escucha(float[] x, boolean[] canta, String lengua, Avance av) throws OrtException {
        List<Frase> out = new ArrayList<>();
        int seek = 0; idioma = lengua == null ? "" : lengua;
        // el idioma: se escucha en los 30 s en que más canta (si empieza sin voz, en el principio se equivoca)
        if (idioma.isEmpty()) {
            int mejor = 0, mv = -1;
            if (canta != null) for (int o = 0; o < x.length - SR * 5; o += SR * 5) {
                int k0 = (int) (o / (double) SR / NovaLetra.PASO), si = 0;
                for (int k = k0; k < Math.min(k0 + 300, canta.length); k++) if (canta[k]) si++;
                if (si > mv) { mv = si; mejor = o; }
            }
            idioma = detecta(x, mejor);
        }
        while (seek < x.length - SR) {
            if (av != null && !av.va(seek / (float) x.length)) return null;
            // (si en estos 30 s casi no canta, se salta al siguiente rato en que canta)
            if (canta != null) {
                int k0 = (int) (seek / (double) SR / NovaLetra.PASO), k1 = (int) ((seek + VENTANA) / (double) SR / NovaLetra.PASO), si = 0;
                for (int k = k0; k < Math.min(k1, canta.length); k++) if (canta[k]) si++;
                if (si < 15) {
                    int k = k0; while (k < canta.length && !canta[k]) k++;
                    int nuevo = (int) (Math.max(k - 5, k0 + 1) * NovaLetra.PASO * SR);
                    if (k >= canta.length || nuevo >= x.length) break;
                    if (k - k0 >= 1) { seek = Math.max(seek + SR, nuevo); continue; }
                }
            }
            double base = seek / (double) SR;
            int[] avanzar = { VENTANA, -1 };
            List<Frase> fr = ventana(x, seek, base, avanzar);
            // (si acabó antes de tiempo y luego sigue cantando en estos 30 s, la siguiente ventana empieza donde acabó)
            int fin = avanzar[1];
            if (avanzar[0] == VENTANA && fin > 0 && fin < VENTANA - 3 * SR && canta != null) {
                int k0 = (int) ((seek + fin) / (double) SR / NovaLetra.PASO) + 5, k1 = (int) ((seek + VENTANA) / (double) SR / NovaLetra.PASO), si = 0;
                for (int k = k0; k < Math.min(k1, canta.length); k++) if (canta[k]) si++;
                if (si >= 20) avanzar[0] = fin;
            }
            for (Frase f : fr) {
                // (las frases que se repiten sin parar: Whisper en bucle)
                int iguales = 0;
                for (int j = Math.max(0, out.size() - 3); j < out.size(); j++) if (out.get(j).texto.equalsIgnoreCase(f.texto)) iguales++;
                if (iguales >= 2) continue;
                int letras = 0; for (int i = 0; i < f.texto.length(); i++) if (Character.isLetter(f.texto.charAt(i))) letras++;
                if (letras < 2 || f.t1 <= f.t0) continue;
                out.add(f);
            }
            seek += Math.max(SR, avanzar[0]);
        }
        if (av != null) av.va(1f);
        return out;
    }

    /** Los 30 s desde off: sus frases (en segundos de la canción: base + lo de dentro) y cuánto avanzar. */
    List<Frase> ventana(float[] x, int off, double base, int[] avanzar) throws OrtException {
        float[] mel = espectro(x, off);
        List<Frase> out = new ArrayList<>();
        try (OnnxTensor in = OnnxTensor.createTensor(env, FloatBuffer.wrap(mel), new long[] { 1, N_MEL, FRAMES });
             OrtSession.Result er = enc.run(java.util.Collections.singletonMap("input_features", in))) {
            OnnxTensor h = (OnnxTensor) er.get(0);
            if (idioma.isEmpty()) idioma = idiomaDe(h);
            int lang = LANG0; for (int i = 0; i < IDIOMAS.length; i++) if (IDIOMAS[i].equals(idioma)) lang = LANG0 + i;
            List<Integer> toks = new ArrayList<>();
            long[] prompt = { SOT, lang, TRANSCRIBE };
            Map<String, OnnxTensor> pasado = new HashMap<>();
            OrtSession.Result[] guarda = new OrtSession.Result[2];
            try {
                float[] lg = paso(h, prompt, pasado, guarda);
                for (int n = 0; n < MAX_TOKENS; n++) {
                    int t = elige(lg, toks, n == 0);
                    if (t == EOT) break;
                    toks.add(t);
                    lg = paso(h, new long[] { t }, pasado, guarda);
                }
            } finally {
                for (OrtSession.Result r : guarda) if (r != null) r.close();
            }
            // las frases: <|t0|> texto <|t1|> (la marca del final de una suele ir repetida como principio de la siguiente)
            Integer abierta = null; int finUltima = -1;
            List<Integer> texto = new ArrayList<>();
            for (int t : toks) {
                if (t >= TS0) {
                    if (abierta == null || texto.isEmpty()) abierta = t;
                    else {
                        String s = texto(texto).trim();
                        if (!s.isEmpty() && t > abierta) { out.add(new Frase(base + (abierta - TS0) * 0.02, base + (t - TS0) * 0.02, s)); finUltima = t - TS0; }
                        texto.clear(); abierta = t;
                    }
                } else if (abierta != null) texto.add(t);
            }
            // si la última frase quedó a medias, la siguiente ventana empieza donde acabó la última entera
            boolean aMedias = !texto.isEmpty() || toks.size() >= MAX_TOKENS;
            if (finUltima > 0) avanzar[1] = finUltima * 320;
            if (aMedias && finUltima > 0) avanzar[0] = finUltima * 320;
        }
        return out;
    }

    /** El idioma de los 30 s desde off. */
    String detecta(float[] x, int off) throws OrtException {
        float[] mel = espectro(x, off);
        try (OnnxTensor in = OnnxTensor.createTensor(env, FloatBuffer.wrap(mel), new long[] { 1, N_MEL, FRAMES });
             OrtSession.Result er = enc.run(java.util.Collections.singletonMap("input_features", in))) {
            return idiomaDe((OnnxTensor) er.get(0));
        }
    }
    /** El idioma que más le parece, en el primer paso. */
    String idiomaDe(OnnxTensor h) throws OrtException {
        float[] lg = paso(h, new long[] { SOT }, null, null);
        int best = LANG0; for (int t = LANG0; t <= LANG1; t++) if (lg[t] > lg[best]) best = t;
        return best - LANG0 < IDIOMAS.length ? IDIOMAS[best - LANG0] : "en";
    }

    /** El siguiente token, con las reglas de las marcas de tiempo (que vayan por parejas y nunca hacia atrás). */
    int elige(float[] lg, List<Integer> toks, boolean primero) {
        int V = lg.length;
        for (int s : SUPRIME) if (s < V) lg[s] = Float.NEGATIVE_INFINITY;
        lg[NO_TS] = Float.NEGATIVE_INFINITY;
        int n = toks.size();
        boolean ultTs = n >= 1 && toks.get(n - 1) >= TS0, penTs = n < 2 || toks.get(n - 2) >= TS0;
        if (primero) {
            // la primera, una marca de tiempo de como mucho 1 s
            for (int t = 0; t < TS0; t++) lg[t] = Float.NEGATIVE_INFINITY;
            for (int t = TS0 + 51; t < V; t++) lg[t] = Float.NEGATIVE_INFINITY;
        } else if (ultTs) {
            if (penTs) for (int t = TS0; t < V; t++) lg[t] = Float.NEGATIVE_INFINITY;      // dos marcas: ahora texto
            else for (int t = 0; t < EOT; t++) lg[t] = Float.NEGATIVE_INFINITY;           // texto y marca: otra marca (o fin)
        }
        // las marcas no van hacia atrás
        int ult = -1; for (int k = n - 1; k >= 0; k--) if (toks.get(k) >= TS0) { ult = toks.get(k); break; }
        if (ult >= 0) for (int t = TS0; t < Math.min(V, ultTs && !penTs ? ult : ult + 1) ; t++) lg[t] = Float.NEGATIVE_INFINITY;
        // si las marcas juntas pesan más que cualquier texto, va una marca
        double mx = Double.NEGATIVE_INFINITY; for (float v : lg) if (v > mx) mx = v;
        double sumTs = 0, mxTxt = Double.NEGATIVE_INFINITY, z = 0;
        for (int t = 0; t < V; t++) { if (lg[t] == Float.NEGATIVE_INFINITY) continue; double p = Math.exp(lg[t] - mx); z += p; if (t >= TS0) sumTs += p; else mxTxt = Math.max(mxTxt, p); }
        boolean forzarTs = z > 0 && sumTs > (mxTxt == Double.NEGATIVE_INFINITY ? 0 : mxTxt);
        int best = -1; float bv = Float.NEGATIVE_INFINITY;
        for (int t = forzarTs ? TS0 : 0; t < V; t++) if (lg[t] > bv) { bv = lg[t]; best = t; }
        return best < 0 ? EOT : best;
    }

    /** Un paso del decodificador: los logits del último token. pasado: lo que recuerda (se actualiza); null: sin recordar nada. */
    float[] paso(OnnxTensor h, long[] ids, Map<String, OnnxTensor> pasado, OrtSession.Result[] guarda) throws OrtException {
        Map<String, OnnxTensor> in = new HashMap<>();
        List<OnnxTensor> mios = new ArrayList<>();
        try {
            OnnxTensor id = OnnxTensor.createTensor(env, LongBuffer.wrap(ids), new long[] { 1, ids.length }); mios.add(id);
            in.put("input_ids", id); in.put("encoder_hidden_states", h);
            boolean cache = pasado != null && !pasado.isEmpty();
            OnnxTensor uc = OnnxTensor.createTensor(env, new boolean[] { cache }); mios.add(uc);
            in.put("use_cache_branch", uc);
            for (int l = 0; l < CAPAS; l++) for (String q : new String[] { "decoder.key", "decoder.value", "encoder.key", "encoder.value" }) {
                String k = "past_key_values." + l + "." + q;
                OnnxTensor v = cache ? pasado.get(k) : null;
                if (v == null) { v = OnnxTensor.createTensor(env, FloatBuffer.allocate(0), new long[] { 1, 12, 0, 64 }); mios.add(v); }
                in.put(k, v);
            }
            OrtSession.Result r = dec.run(in);
            float[][][] lo = (float[][][]) r.get("logits").get().getValue();
            float[] ult = lo[0][lo[0].length - 1];
            if (pasado == null) { r.close(); return ult; }
            // lo que recuerda: lo del decodificador, de este paso; lo del codificador, del primero (luego sale vacío)
            boolean primero = !cache;
            for (int l = 0; l < CAPAS; l++) {
                pasado.put("past_key_values." + l + ".decoder.key", (OnnxTensor) r.get("present." + l + ".decoder.key").get());
                pasado.put("past_key_values." + l + ".decoder.value", (OnnxTensor) r.get("present." + l + ".decoder.value").get());
                if (primero) {
                    pasado.put("past_key_values." + l + ".encoder.key", (OnnxTensor) r.get("present." + l + ".encoder.key").get());
                    pasado.put("past_key_values." + l + ".encoder.value", (OnnxTensor) r.get("present." + l + ".encoder.value").get());
                }
            }
            if (primero) { if (guarda[0] != null) guarda[0].close(); guarda[0] = r; }
            else { if (guarda[1] != null) guarda[1].close(); guarda[1] = r; }
            return ult;
        } finally {
            for (OnnxTensor t : mios) t.close();
        }
    }

    // ---------------------------------------------------------------- de tokens a texto
    static String[] leeVocab(File f) throws IOException {
        String s = new String(java.nio.file.Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8);
        String[] v = new String[51865];
        // "vocab": { "token": id, … } dentro de "model"; y los añadidos ("added_tokens": [{"id":…, "content":…}])
        int a = s.indexOf("\"vocab\""); a = s.indexOf('{', a);
        int i = a + 1;
        while (i < s.length()) {
            while (i < s.length() && Character.isWhitespace(s.charAt(i))) i++;
            if (s.charAt(i) == '}') break;
            if (s.charAt(i) == ',') { i++; continue; }
            StringBuilder k = new StringBuilder(); i = cadena(s, i, k);
            while (s.charAt(i) != ':') i++;
            i++; while (Character.isWhitespace(s.charAt(i))) i++;
            int j = i; while (Character.isDigit(s.charAt(j))) j++;
            int id = Integer.parseInt(s.substring(i, j)); i = j;
            if (id >= 0 && id < v.length) v[id] = k.toString();
        }
        return v;
    }
    /** Lee una cadena JSON que empieza en s[i] (la comilla); devuelve dónde acaba. */
    static int cadena(String s, int i, StringBuilder out) {
        i++;
        while (s.charAt(i) != '"') {
            char c = s.charAt(i);
            if (c == '\\') {
                char e = s.charAt(i + 1);
                switch (e) {
                    case 'n': out.append('\n'); break; case 't': out.append('\t'); break; case 'r': out.append('\r'); break;
                    case 'b': out.append('\b'); break; case 'f': out.append('\f'); break;
                    case 'u': out.append((char) Integer.parseInt(s.substring(i + 2, i + 6), 16)); i += 4; break;
                    default: out.append(e);
                }
                i += 2;
            } else { out.append(c); i++; }
        }
        return i + 1;
    }
    /** Los bytes de GPT-2: cada byte va como un carácter «visible»; aquí, al revés. */
    static final int[] BYTE_DE = new int[512];
    static {
        java.util.Arrays.fill(BYTE_DE, -1);
        List<Integer> bs = new ArrayList<>();
        for (int b = '!'; b <= '~'; b++) bs.add(b);
        for (int b = 0xA1; b <= 0xAC; b++) bs.add(b);
        for (int b = 0xAE; b <= 0xFF; b++) bs.add(b);
        int n = 0;
        for (int b = 0; b < 256; b++) {
            if (bs.contains(b)) BYTE_DE[b] = b;
            else { BYTE_DE[256 + n] = b; n++; }
        }
    }
    String texto(List<Integer> toks) {
        java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream();
        for (int t : toks) {
            if (t >= EOT || t < 0 || t >= vocab.length || vocab[t] == null) continue;
            String s = vocab[t];
            for (int i = 0; i < s.length(); i++) { int c = s.charAt(i); int b = c < BYTE_DE.length ? BYTE_DE[c] : -1; if (b >= 0) o.write(b); }
        }
        return new String(o.toByteArray(), StandardCharsets.UTF_8);
    }

    // ---------------------------------------------------------------- de frases a versos
    /**
     * Las frases en versos de karaoke (como una letra con tiempos): las largas (más de 7 s o de 9 palabras) se parten
     * por las comas o, si no hay, por la mitad, con el tiempo de cada trozo según cuándo canta.
     */
    public static List<Frase> versos(List<Frase> fr, boolean[] canta) {
        List<Frase> out = new ArrayList<>();
        for (Frase f : fr) parte(f, canta, out, 0);
        return out;
    }
    static void parte(Frase f, boolean[] canta, List<Frase> out, int hondo) {
        String[] w = f.texto.split("\\s+");
        if (hondo > 3 || w.length < 6 || (f.t1 - f.t0 <= 7 && w.length <= 9)) { out.add(f); return; }
        // el corte: la coma más cerca de la mitad (o la mitad)
        int mitad = w.length / 2, corte = mitad, mejor = Integer.MAX_VALUE;
        for (int i = 2; i < w.length - 2; i++) if (w[i - 1].endsWith(",") || w[i - 1].endsWith(".") || w[i - 1].endsWith("?") || w[i - 1].endsWith("!")) {
            if (Math.abs(i - mitad) < mejor) { mejor = Math.abs(i - mitad); corte = i; }
        }
        double[] st = NovaLetra.palabras(w, f.t0, f.t1, canta);
        double tc = st[corte];
        if (tc <= f.t0 || tc >= f.t1) tc = f.t0 + (f.t1 - f.t0) * corte / w.length;
        parte(new Frase(f.t0, tc, String.join(" ", java.util.Arrays.copyOfRange(w, 0, corte))), canta, out, hondo + 1);
        parte(new Frase(tc, f.t1, String.join(" ", java.util.Arrays.copyOfRange(w, corte, w.length))), canta, out, hondo + 1);
    }

    /** La letra en formato LRC ([mm:ss.cc] verso), con un verso vacío en los ratos largos sin cantar. */
    public static String lrc(List<Frase> vs) {
        StringBuilder sb = new StringBuilder(); double fin = -1;
        for (Frase f : vs) {
            if (fin >= 0 && f.t0 - fin > 6) sb.append(marca(fin + 0.5)).append('\n');
            sb.append(marca(f.t0)).append(f.texto).append('\n');
            fin = f.t1;
        }
        if (fin >= 0) sb.append(marca(fin + 0.5)).append('\n');
        return sb.toString();
    }
    static String marca(double t) { int cs = (int) Math.round(Math.max(0, t) * 100); return String.format(java.util.Locale.US, "[%02d:%02d.%02d]", cs / 6000, (cs / 100) % 60, cs % 100); }

    @Override public void close() {
        try { enc.close(); } catch (Exception ignored) { }
        try { dec.close(); } catch (Exception ignored) { }
    }
}
