// 6.2 · Prueba en el ordenador del motor de sonido (sin Android): la velocidad sin cambiar el tono y la mezcla larga.
// 9.0 · Con las partituras del motor nuevo escritas a mano (las que piensa la app se prueban en fundido.sh).
// Uso: pruebas/mezcla/correr.sh   (compila NovaAudioEngine.java sin su paquete y esta prueba)
import java.util.*;

public class PruebaMezcla {
    static final int OUT = 48000, IN = 44100;
    static int fails = 0;
    static void check(String name, boolean ok, String info) { System.out.println((ok ? "BIEN  " : "MAL   ") + name + "  " + info); if (!ok) fails++; }

    // ---------------------------------------------------------------- canciones de prueba
    /** Una canción sintética: golpes en cada pulso (una ráfaga a clickHz), un tono fijo y, si se pide, una marca a markAt. */
    static final class Song {
        final double dur, bpm, clickHz, toneHz, markAt; final float clickAmp;
        Song(double dur, double bpm, double clickHz, float clickAmp, double toneHz, double markAt) { this.dur = dur; this.bpm = bpm; this.clickHz = clickHz; this.clickAmp = clickAmp; this.toneHz = toneHz; this.markAt = markAt; }
        float at(double t) {
            double beat = 60 / bpm, ph = t % beat; float v = 0;
            double cl = 0.030;
            if (ph < cl) { double w = 0.5 - 0.5 * Math.cos(2 * Math.PI * ph / cl); v += (float) (clickAmp * w * Math.sin(2 * Math.PI * clickHz * ph)); }
            v += (float) (0.08 * Math.sin(2 * Math.PI * toneHz * t));
            // un bajo para que los filtros de graves tengan algo que hacer
            v += (float) (0.10 * Math.sin(2 * Math.PI * 55 * t));
            if (markAt > 0 && t >= markAt && t < markAt + 0.06) { double u = (t - markAt) / 0.06; v += (float) (0.7 * (0.5 - 0.5 * Math.cos(2 * Math.PI * u)) * Math.sin(2 * Math.PI * 2000 * t)); }
            return v;
        }
    }
    static final Map<String, Song> SONGS = new HashMap<>();

    static final class Dec implements NovaAudioEngine.Decoder {
        final Song s; long frame;
        Dec(Song s) { this.s = s; }
        public int sampleRate() { return IN; }
        public int channels() { return 2; }
        public long durationUs() { return (long) (s.dur * 1e6); }
        public int read(float[] dst, int max) {
            long end = (long) (s.dur * IN); if (frame >= end) return -1;
            int n = (int) Math.min(max, end - frame);
            for (int i = 0; i < n; i++) { float v = s.at((frame + i) / (double) IN); dst[2 * i] = v; dst[2 * i + 1] = v; }
            frame += n; return n;
        }
        public void seekUs(long us) { frame = Math.round(us / 1e6 * IN); }
        public void close() { }
    }

    // ---------------------------------------------------------------- la salida: lo guarda todo, a 10× el tiempo real
    static final class Out implements NovaAudioEngine.Output {
        float[] all = new float[OUT * 2 * 200]; int n; NovaAudioEngine eng;
        final ArrayList<double[]> pos = new ArrayList<>();
        public int sampleRate() { return OUT; }
        public void start() { } public void pause() { } public void flush() { } public void close() { }
        public long latencyFrames() { return 0; }
        public void write(float[] st, int frames) {
            if (eng != null) pos.add(new double[] { n, eng.position(0) });
            System.arraycopy(st, 0, all, n * 2, frames * 2); n += frames;
            try { Thread.sleep(0, (int) Math.min(999999, frames * 1e9 / OUT / 10)); } catch (InterruptedException e) { }
        }
        double posAt(int frame) { double best = 0; for (double[] p : pos) { if (p[0] <= frame) best = p[1]; else break; } return best; }
    }

    // ---------------------------------------------------------------- medidas
    /** Energía de la banda f (Goertzel) en ventanas de win tramas cada hop tramas, en el canal izquierdo. */
    static double[] band(float[] a, int n, double f, int win, int hop) {
        int m = Math.max(0, (n - win) / hop); double[] e = new double[m];
        double k = 2 * Math.cos(2 * Math.PI * f / OUT);
        for (int j = 0; j < m; j++) {
            double s1 = 0, s2 = 0; int o = j * hop;
            for (int i = 0; i < win; i++) { double s0 = a[(o + i) * 2] + k * s1 - s2; s2 = s1; s1 = s0; }
            e[j] = s1 * s1 + s2 * s2 - k * s1 * s2;
        }
        return e;
    }
    /** Los golpes: picos de la banda por encima de thr, separados al menos gap ventanas. Devuelve segundos. */
    static ArrayList<Double> onsets(double[] e, int hop, double thr, int gap, int win) {
        ArrayList<Double> o = new ArrayList<>(); int lastJ = -gap;
        for (int j = 1; j < e.length - 1; j++) if (e[j] > thr && e[j] >= e[j - 1] && e[j] > e[j + 1] && j - lastJ >= gap) { o.add((j * hop + win / 2.0) / OUT); lastJ = j; }
        return o;
    }
    /** El tono que más suena entre lo y hi Hz en [t0, t1) (paso de 1 Hz). */
    static double pitch(float[] a, double t0, double t1, double lo, double hi) {
        int s0 = (int) (t0 * OUT), s1 = (int) (t1 * OUT); double best = 0, bf = lo;
        for (double f = lo; f <= hi; f += 1) {
            double k = 2 * Math.cos(2 * Math.PI * f / OUT), q1 = 0, q2 = 0;
            for (int i = s0; i < s1; i++) { double q0 = a[i * 2] + k * q1 - q2; q2 = q1; q1 = q0; }
            double p = q1 * q1 + q2 * q2 - k * q1 * q2; if (p > best) { best = p; bf = f; }
        }
        return bf;
    }

    // ---------------------------------------------------------------- 1 · el cambio de velocidad solo
    static void pruebaStretch() throws Exception {
        Song s = new Song(20, 120, 1500, 0.5f, 440, 0);
        float[] in = new float[OUT * 20 * 2];
        for (int i = 0; i < OUT * 20; i++) { float v = s.at(i / (double) OUT); in[2 * i] = v; in[2 * i + 1] = v; }
        // a) a velocidad 1 sale igual que entra
        NovaAudioEngine.Stretch st = new NovaAudioEngine.Stretch(OUT);
        float[] out = new float[in.length * 2]; int on = 0;
        for (int i = 0; i < OUT * 20; i += 4096) { int n = Math.min(4096, OUT * 20 - i); float[] ch = Arrays.copyOfRange(in, i * 2, (i + n) * 2); float[] o = st.process(ch, n); System.arraycopy(o, 0, out, on * 2, st.outFrames() * 2); on += st.outFrames(); }
        float[] o = st.flush(); System.arraycopy(o, 0, out, on * 2, st.outFrames() * 2); on += st.outFrames();
        double maxd = 0; for (int i = 0; i < Math.min(on, OUT * 20) * 2; i++) maxd = Math.max(maxd, Math.abs(out[i] - in[i]));
        // lo que cuesta: 60 s de sonido a 1,07 (en el móvil irá más lento que aquí, pero muy por debajo del tiempo real)
        { NovaAudioEngine.Stretch sb = new NovaAudioEngine.Stretch(OUT); sb.setTempo(1.07); long t0 = System.nanoTime();
          for (int rep = 0; rep < 3; rep++) for (int i = 0; i < OUT * 20; i += 4096) { int nn = Math.min(4096, OUT * 20 - i); sb.process(Arrays.copyOfRange(in, i * 2, (i + nn) * 2), nn); }
          double ms = (System.nanoTime() - t0) / 1e6; System.out.println(String.format("      (60 s de sonido a 1,07: %.0f ms aquí, %.0f× más rápido que el tiempo real)", ms, 60000 / ms)); }
        check("velocidad 1: sale igual que entra", on == OUT * 20 && maxd < 1e-6, "tramas " + on + "/" + OUT * 20 + ", diferencia máx " + maxd);
        // b) a 1,08: dura 1/1,08, el tono sigue en 440 y los golpes van a 120·1,08
        for (double tp : new double[] { 1.08, 0.93 }) {
            st = new NovaAudioEngine.Stretch(OUT); st.setTempo(tp); on = 0;
            for (int i = 0; i < OUT * 20; i += 4096) { int n = Math.min(4096, OUT * 20 - i); float[] ch = Arrays.copyOfRange(in, i * 2, (i + n) * 2); o = st.process(ch, n); System.arraycopy(o, 0, out, on * 2, st.outFrames() * 2); on += st.outFrames(); }
            o = st.flush(); System.arraycopy(o, 0, out, on * 2, st.outFrames() * 2); on += st.outFrames();
            double ratio = OUT * 20.0 / on;
            double f = pitch(out, 2, 6, 400, 480);
            ArrayList<Double> b = onsets(band(out, on, 1500, 240, 96), 96, 1e3, 40, 240);
            double sum = 0; int c = 0; for (int i = 1; i < b.size(); i++) { double d = b.get(i) - b.get(i - 1); if (d < 0.8) { sum += d; c++; } }
            double beat = c > 0 ? sum / c : 0, want = 0.5 / tp;
            check("velocidad " + tp + ": tono igual, ritmo cambiado", Math.abs(ratio - tp) < 0.01 && Math.abs(f - 440) <= 2 && Math.abs(beat - want) < 0.002,
                String.format("duración ×%.4f · tono %.0f Hz (era 440) · golpe cada %.4f s (toca %.4f)", ratio, f, beat, want));
        }
    }

    // ---------------------------------------------------------------- 2 · una mezcla entera con el motor
    /** Una partitura: filas de [segundo, cuánto se oye la que se va, cuánto la que entra, paso alto y paso bajo de la que se va, paso alto de la que entra]. */
    static float[] partitura(double... v) { float[] f = new float[v.length]; for (int i = 0; i < v.length; i++) f[i] = (float) v[i]; return f; }
    /** Como un DJ: las dos a la vez y los graves cambian de manos a la mitad. */
    static NovaAudioEngine.Item dj(double xf, double at, double bpmB) {
        double m = xf / 2; NovaAudioEngine.Item it = new NovaAudioEngine.Item("b", xf, at, 0, Float.NaN);
        it.rate = 120 / bpmB; it.gridA = 0; it.beatA = 0.5; it.gridB = 0; it.beatB = 60 / bpmB; it.mark = m; it.fin = at + xf;
        it.pts = partitura(0, 1, 0, 16, 20000, 280,  m - 0.375, 1, 0.9, 40, 20000, 100,  m, 1, 1, 250, 20000, 16,  xf, 0, 1, 250, 6000, 16);
        return it;
    }
    static void pruebaMezcla(String name, boolean larga, double bpmB) throws Exception {
        SONGS.clear();
        Song a = new Song(70, 120, 1500, 0.5f, 440, 0), b = new Song(100, bpmB, 4000, 0.5f, 660, 50.0);
        SONGS.put("a", a); SONGS.put("b", b);
        Out out = new Out();
        final ArrayList<double[]> ev = new ArrayList<>();
        NovaAudioEngine eng = new NovaAudioEngine(src -> new Dec(SONGS.get(src)), out, new NovaAudioEngine.Listener() {
            public void onEvent(String type, int slot, String src, double pos, double dur, String msg) { if (type.equals("gapless")) ev.add(new double[] { out.n / (double) OUT, pos }); if (type.equals("error")) System.out.println("error " + msg); }
            public void onSpectrum(byte[] bins) { }
        });
        out.eng = eng;
        double beatA = 0.5, rateB = 120 / bpmB, at = 20, bars = larga ? 16 : 8, xf = bars * 4 * beatA; boolean stretch = Math.abs(rateB - 1) > 0.012;
        NovaAudioEngine.Item it = dj(xf, at, bpmB);
        eng.start();
        eng.load(0, "a", 0, true);
        eng.setItems(0, Collections.singletonList(it));
        double total = 80;
        while (out.n < total * OUT) Thread.sleep(20);
        eng.release();
        int n = out.n; float[] all = out.all;
        // dónde cambia «la que suena»
        // (lo que tardó en empezar a sonar: el hilo que decodifica arranca en frío)
        int z = 0; while (z < n && Math.abs(all[2 * z]) < 1e-6) z++;
        double gt = ev.isEmpty() ? -1 : ev.get(0)[0];
        double wantG = z / (double) OUT + at + xf / 2;
        check(name + ": la nueva pasa a ser «la que suena» con los graves", Math.abs(gt - wantG) < 0.03, String.format("a los %.3f s (toca %.3f)", gt, wantG));
        // los golpes de las dos, juntos: la rejilla de A sale de antes de la mezcla
        int win = 240, hop = 48;
        ArrayList<Double> oa = onsets(band(all, n, 1500, win, hop), hop, 1e3, 60, win);
        double off = 0; int c = 0; for (double t : oa) if (t > 2 && t < at - 1) { off += t - Math.round(t / beatA) * beatA; c++; } off /= Math.max(1, c);
        ArrayList<Double> ob = onsets(band(all, n, 4000, win, hop), hop, 30, 60, win);
        double maxE = 0, sumE = 0; int cb = 0;
        for (double t : ob) if (t > at + 0.35 * xf && t < at + xf - 0.5) { double e = t - off - Math.round((t - off) / beatA) * beatA; maxE = Math.max(maxE, Math.abs(e)); sumE += Math.abs(e); cb++; }
        check(name + ": los golpes de la nueva caen con los de la otra", cb >= 8 && maxE < 0.012, String.format("%d golpes · desvío medio %.1f ms, máximo %.1f ms", cb, 1000 * sumE / Math.max(1, cb), 1000 * maxE));
        // el tono de la nueva, ya sola y aún acelerada
        double t0 = at + xf + (stretch ? 1 : -1.6), f = pitch(all, t0, t0 + 1.5, 600, 760);
        double wantF = stretch ? 660 : 660 * rateB;
        check(name + ": el tono de la nueva " + (stretch ? "no cambia" : "cambia lo que la velocidad: menos de un 1,2 % no se nota"), Math.abs(f - wantF) <= 3, String.format("%.0f Hz (toca %.0f)", f, wantF));
        // la barra: cuando suena la marca de la nueva (su segundo 50), la posición dice 50
        ArrayList<Double> om = onsets(band(all, n, 2000, 480, 96), 96, 1e4, 500, 480);
        double tm = -1; for (double t : om) if (t > at + 5) { tm = t; break; }
        double pm = tm > 0 ? out.posAt((int) (tm * OUT)) : -1;
        check(name + ": la barra va con lo que suena", tm > 0 && Math.abs(pm - 50.0) < 0.06, String.format("la marca del segundo 50 suena a los %.2f s y la barra dice %.3f", tm, pm));
        // sin huecos: nada de silencio total en medio
        int zero = 0, run = 0; for (int i = OUT; i < n; i++) { if (all[2 * i] == 0f) { run++; if (run == 32) zero++; } else run = 0; }
        check(name + ": sin cortes", zero == 0, zero + " trozos en silencio");
    }

    // ---------------------------------------------------------------- 3 · tocar cosas en mitad de la mezcla larga
    static void pruebaToques() throws Exception {
        SONGS.clear();
        SONGS.put("a", new Song(70, 120, 1500, 0.5f, 440, 0)); SONGS.put("b", new Song(40, 112, 4000, 0.5f, 660, 0)); SONGS.put("c", new Song(30, 100, 3000, 0.5f, 550, 0));
        Out out = new Out();
        final ArrayList<String> ev = new ArrayList<>();
        NovaAudioEngine eng = new NovaAudioEngine(src -> new Dec(SONGS.get(src)), out, new NovaAudioEngine.Listener() {
            public void onEvent(String type, int slot, String src, double pos, double dur, String msg) { if (!type.equals("loaded") && !type.equals("seeked")) ev.add(type + ":" + src + "@" + String.format("%.1f", out.n / (double) OUT)); }
            public void onSpectrum(byte[] bins) { }
        });
        out.eng = eng;
        java.util.function.Supplier<List<NovaAudioEngine.Item>> items = () -> {
            NovaAudioEngine.Item it = dj(32, 20, 112); it.fin = 70;   // (la canción acaba en el 70)
            return Arrays.asList(it, NovaAudioEngine.Item.plain("c"));
        };
        eng.start(); eng.load(0, "a", 0, true); eng.setItems(0, items.get());
        while (out.n < 26 * OUT) Thread.sleep(5);
        eng.setItems(0, items.get());                 // la app vuelve a mandar la cola en mitad de la mezcla
        while (out.n < 30 * OUT) Thread.sleep(5);
        String srcMid = eng.source(0); double posMid = eng.position(0);
        eng.seek(0, 27.0);                            // y salta un poco atrás, pasado ya el punto donde empezaba: la canción sigue hasta el final
        while (out.n < 170 * OUT && ev.stream().noneMatch(e -> e.startsWith("ended"))) Thread.sleep(5);
        eng.release();
        double tb = ev.stream().filter(e -> e.startsWith("gapless:b")).map(e -> Double.parseDouble(e.substring(e.indexOf('@') + 1).replace(',', '.'))).findFirst().orElse(-1.0);
        long gb = ev.stream().filter(e -> e.startsWith("gapless:b")).count(), gc = ev.stream().filter(e -> e.startsWith("gapless:c")).count();
        check("Tocar en mitad de la mezcla larga: sigue sonando la de antes hasta su final, luego entra la nueva una vez y después la siguiente",
            "a".equals(srcMid) && Math.abs(posMid - 30) < 0.2 && tb > 66 && tb < 74 && gb == 1 && gc == 1 && ev.stream().anyMatch(e -> e.startsWith("ended:c")) && ev.stream().noneMatch(e -> e.startsWith("error")),
            "a los 30 s suena " + srcMid + " (" + String.format("%.2f", posMid) + ") · " + ev);
    }

    // ---------------------------------------------------------------- 4 · los pasos de DJ nuevos (a golpes y subida)
    /** Cuánto suena el tono f entre t0 y t1 (Goertzel, por trama). */
    static double pw(float[] a, double t0, double t1, double f) {
        int s0 = (int) (t0 * OUT), s1 = (int) (t1 * OUT); double k = 2 * Math.cos(2 * Math.PI * f / OUT), q1 = 0, q2 = 0;
        for (int i = s0; i < s1; i++) { double q0 = a[i * 2] + k * q1 - q2; q2 = q1; q1 = q0; }
        double n = Math.max(1, s1 - s0); return (q1 * q1 + q2 * q2 - k * q1 * q2) / (n * n);
    }
    static float[] efecto(NovaAudioEngine.Item it, double bpmB, int[] zOut) throws Exception {
        SONGS.clear();
        SONGS.put("a", new Song(60, 120, 1500, 0.5f, 440, 0)); SONGS.put("b", new Song(60, bpmB, 4000, 0.5f, 660, 0));
        Out out = new Out();
        NovaAudioEngine eng = new NovaAudioEngine(src -> new Dec(SONGS.get(src)), out, new NovaAudioEngine.Listener() {
            public void onEvent(String type, int slot, String src, double pos, double dur, String msg) { if (type.equals("error")) System.out.println("error " + msg); }
            public void onSpectrum(byte[] bins) { }
        });
        out.eng = eng;
        eng.start(); eng.load(0, "a", 0, true); eng.setItems(0, Collections.singletonList(it));
        while (out.n < 30 * OUT) Thread.sleep(20);
        eng.release();
        int z = 0; while (z < out.n && Math.abs(out.all[2 * z]) < 1e-6) z++;
        zOut[0] = z; return out.all;
    }
    static void pruebaEfectos() throws Exception {
        int[] z = { 0 };
        // a golpes: 2 compases (4 s); en cada corchea suena una u otra, según el dibujo, y luego se queda la nueva
        NovaAudioEngine.Item it = new NovaAudioEngine.Item("b", 4.05, 20, 0, Float.NaN); ArrayList<Double> v = new ArrayList<>(); boolean era = true;
        v.addAll(Arrays.asList(0.0, 1.0, 0.0, 16.0, 20000.0, 16.0));
        for (int e = 1; e < 16; e++) {
            boolean deA = e < 8 ? (e / 2) % 2 == 0 : e < 12 && e % 2 == 0; if (deA == era) continue; era = deA;
            for (int k = -1; k <= 1; k += 2) { boolean a = (k > 0) == deA; v.addAll(Arrays.asList(e * 0.25 + k * 0.004, a ? 1.0 : 0.0, a ? 0.0 : 1.0, 16.0, 20000.0, 16.0)); }
        }
        it.pts = partitura(v.stream().mapToDouble(Double::doubleValue).toArray()); it.rate = 120 / 117.0; it.gridA = 0; it.beatA = 0.5; it.gridB = 0; it.beatB = 60 / 117.0; it.mark = 2.75; it.fin = 24.05;
        float[] all = efecto(it, 117, z);
        double t0 = z[0] / (double) OUT + 20;
        StringBuilder got = new StringBuilder(), want = new StringBuilder(); int ok = 0;
        for (int e = 0; e < 16; e++) {
            double a0 = t0 + e * 0.25 + 0.06, a1 = a0 + 0.13;
            double pa = pw(all, a0, a1, 440), pb = pw(all, a0, a1, 660);
            boolean isA = pa > pb * 4, isB = pb > pa * 4;
            boolean wA = e < 8 ? (e / 2) % 2 == 0 : e < 12 && e % 2 == 0;
            got.append(isA ? 'A' : isB ? 'B' : '?'); want.append(wA ? 'A' : 'B');
            if ((wA && isA) || (!wA && isB)) ok++;
        }
        double after = pw(all, t0 + 4.3, t0 + 5.3, 660), afterA = pw(all, t0 + 4.3, t0 + 5.3, 440);
        check("A golpes: se turnan en cada pulso (y luego a corcheas) y se queda la nueva", ok == 16 && after > afterA * 20, "oído " + got + " · toca " + want);
        int zero = 0, run = 0; for (int i = OUT; i < 29 * OUT; i++) { if (all[2 * i] == 0f) { run++; if (run == 32) zero++; } else run = 0; }
        check("A golpes: sin cortes", zero == 0, zero + " trozos en silencio");
        // subida: la que se va pierde los graves poco a poco y la nueva entra de golpe al final, en el pulso
        it = new NovaAudioEngine.Item("b", 4.25, 20, 0, Float.NaN); it.wait = 4; it.mark = 4; it.fin = 24.25;
        it.pts = partitura(0, 1, 0, 16, 20000, 16,  2, 1, 0, 60, 20000, 16,  3.996, 1, 0, 200, 20000, 16,  4.004, 0, 1, 200, 20000, 16,  4.25, 0, 1, 200, 20000, 16);
        all = efecto(it, 128, z);
        t0 = z[0] / (double) OUT + 20;
        double bassBefore = pw(all, t0 - 2, t0 - 1, 55), bassEnd = pw(all, t0 + 3.3, t0 + 3.9, 55);
        double toneMid = pw(all, t0 + 1, t0 + 2, 440), toneBefore = pw(all, t0 - 2, t0 - 1, 440);
        double bIn = pw(all, t0 + 0.2, t0 + 3.8, 660), bAfter = pw(all, t0 + 4.2, t0 + 5.2, 660), aAfter = pw(all, t0 + 4.2, t0 + 5.2, 440);
        check("Subida: los graves de la que se va desaparecen poco a poco y lo demás sigue", bassEnd < bassBefore * 0.05 && toneMid > toneBefore * 0.5,
            String.format("graves al final %.1f %% de antes · el tono a mitad %.0f %%", 100 * bassEnd / bassBefore, 100 * toneMid / toneBefore));
        check("Subida: la nueva no suena hasta el final y entonces entra entera (y la otra se va)", bIn < bAfter * 0.01 && aAfter < bAfter * 0.01,
            String.format("la nueva antes %.2g · después %.2g · la de antes después %.2g", bIn, bAfter, aAfter));
        zero = 0; run = 0; for (int i = OUT; i < 29 * OUT; i++) { if (all[2 * i] == 0f) { run++; if (run == 32) zero++; } else run = 0; }
        check("Subida: sin cortes", zero == 0, zero + " trozos en silencio");
    }

    public static void main(String[] a) throws Exception {
        pruebaEfectos();
        pruebaToques();
        pruebaStretch();
        pruebaMezcla("Mezcla larga (+7 %)", true, 112);
        pruebaMezcla("Mezcla larga (−6 %)", true, 128);
        pruebaMezcla("Mezcla normal (+2,6 %)", false, 117);
        pruebaMezcla("Mezcla normal (+0,8 %)", false, 119);
        System.out.println(fails == 0 ? "TODO BIEN" : fails + " MAL");
        System.exit(fails == 0 ? 0 : 1);
    }
}
