import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * 8.0 fase 4 · La prueba del sintetizador de Nova (pruebas/mezcla/sinte.sh): cada pieza se toca y se mide lo que sale
 * (el tono, dónde está su energía, cómo se mueve con el tiempo), y luego los sonidos de Nova dentro de un remix: dónde
 * los pone, que caigan en su compás, que no saturen y que con «Sonidos de Nova» apagado no haya ninguno. Deja cada
 * sonido en WAV para escucharlo.
 */
public class PruebaSinte {
    static final int SR = NovaSynth.SR;
    static int fails = 0;
    static void check(String name, boolean ok, String info) { System.out.println((ok ? "BIEN  " : "MAL   ") + name + "  " + info); if (!ok) fails++; }
    static String f(double v) { return String.format(Locale.US, "%.3f", v); }

    // ---------------------------------------------------------------- medir
    /** La potencia de cada frecuencia (ventana de Hann) de n tramas desde from, en mono. Devuelve {potencias, tamaño}. */
    static double[] spec(float[] st, int from, int n) {
        int N = Integer.highestOneBit(Math.max(2, n)); if (N < n) N <<= 1;
        double[] re = new double[N], im = new double[N];
        for (int i = 0; i < n && 2 * (from + i) + 1 < st.length; i++) { double w = 0.5 - 0.5 * Math.cos(2 * Math.PI * i / (n - 1)); re[i] = (st[2 * (from + i)] + st[2 * (from + i) + 1]) * 0.5 * w; }
        fft(re, im);
        double[] p = new double[N / 2 + 1];
        for (int k = 0; k < N / 2; k++) p[k] = re[k] * re[k] + im[k] * im[k];
        p[N / 2] = N;   // (el tamaño, al final)
        return p;
    }
    static void fft(double[] re, double[] im) {
        int n = re.length;
        for (int i = 1, j = 0; i < n; i++) { int bit = n >> 1; for (; (j & bit) != 0; bit >>= 1) j ^= bit; j ^= bit; if (i < j) { double t = re[i]; re[i] = re[j]; re[j] = t; t = im[i]; im[i] = im[j]; im[j] = t; } }
        for (int len = 2; len <= n; len <<= 1) {
            double a = -2 * Math.PI / len, wr = Math.cos(a), wi = Math.sin(a);
            for (int i = 0; i < n; i += len) {
                double cr = 1, ci = 0;
                for (int j = 0; j < len / 2; j++) {
                    int u = i + j, v = i + j + len / 2;
                    double xr = re[v] * cr - im[v] * ci, xi = re[v] * ci + im[v] * cr;
                    re[v] = re[u] - xr; im[v] = im[u] - xi; re[u] += xr; im[u] += xi;
                    double t = cr * wr - ci * wi; ci = cr * wi + ci * wr; cr = t;
                }
            }
        }
    }
    static int N(double[] p) { return (int) p[p.length - 1]; }
    static double band(double[] p, double f0, double f1) { int N = N(p); double s = 0; for (int k = Math.max(1, (int) (f0 * N / SR)); k <= Math.min(p.length - 2, (int) (f1 * N / SR)); k++) s += p[k]; return s; }
    static double total(double[] p) { return band(p, 0, SR / 2.0); }
    static double centroid(double[] p) { int N = N(p); double a = 0, b = 0; for (int k = 1; k < p.length - 1; k++) { a += p[k] * k * SR / (double) N; b += p[k]; } return b > 0 ? a / b : 0; }
    /** La frecuencia más fuerte (con interpolación). */
    static double peak(double[] p, double f0, double f1) {
        int N = N(p), best = -1; double bv = -1;
        for (int k = Math.max(1, (int) (f0 * N / SR)); k <= Math.min(p.length - 3, (int) (f1 * N / SR)); k++) if (p[k] > bv) { bv = p[k]; best = k; }
        if (best <= 0) return 0;
        double a = Math.log(p[best - 1] + 1e-30), b = Math.log(p[best] + 1e-30), c = Math.log(p[best + 1] + 1e-30);
        double d = 0.5 * (a - c) / (a - 2 * b + c);
        return (best + d) * SR / N;
    }
    static double rms(float[] st, int a, int b) { double s = 0; int n = 0; for (int i = Math.max(0, a); i < b && 2 * i + 1 < st.length; i++) { s += st[2 * i] * st[2 * i] + st[2 * i + 1] * st[2 * i + 1]; n += 2; } return n > 0 ? Math.sqrt(s / n) : 0; }
    static double db(double v) { return 20 * Math.log10(Math.max(1e-9, v)); }
    /** La energía (rms) de a a b tramas: solo los graves (por debajo de ~120 Hz) o solo los agudos (por encima de ~5 kHz). */
    static double banda(float[] st, int a, int b, boolean graves) {
        NovaFx.Svf sv = new NovaFx.Svf(); sv.set(graves ? 120 : 5000, 0.7);
        double e = 0; int n = 0;
        for (int i = 0; i < b && 2 * i < st.length; i++) { double y = sv.run(st[2 * i]); if (!graves) y = sv.hp; if (i >= a) { e += y * y; n++; } }
        return n > 0 ? Math.sqrt(e / n) : 0;
    }
    /** Dónde empieza lo agudo (s) entre a y b tramas: el primer milisegundo que pasa de la mitad del más fuerte. */
    static double onsetAgudo(float[] st, int a, int b) {
        int w = fr(0.001); double mx = 0; double[] e = new double[(b - a) / w];
        for (int k = 0; k < e.length; k++) { e[k] = banda(st, a + k * w, a + (k + 1) * w, false); mx = Math.max(mx, e[k]); }
        for (int k = 0; k < e.length; k++) if (e[k] > mx * 0.5) return (a + k * w) / (double) SR;
        return -1;
    }
    static boolean sano(float[] x) { for (float v : x) if (Float.isNaN(v) || Float.isInfinite(v)) return false; return true; }
    static int fr(double s) { return (int) Math.round(s * SR); }

    static void writeWav(File f, float[] st) throws IOException {
        int frames = st.length / 2;
        ByteBuffer b = ByteBuffer.allocate(44 + frames * 4).order(ByteOrder.LITTLE_ENDIAN);
        b.put("RIFF".getBytes()).putInt(36 + frames * 4).put("WAVEfmt ".getBytes()).putInt(16).putShort((short) 1).putShort((short) 2)
            .putInt(SR).putInt(SR * 4).putShort((short) 4).putShort((short) 16).put("data".getBytes()).putInt(frames * 4);
        for (int i = 0; i < frames * 2; i++) b.putShort((short) Math.max(-32768, Math.min(32767, Math.round(st[i] * 32767))));
        try (FileOutputStream o = new FileOutputStream(f)) { o.write(b.array()); }
    }

    // ---------------------------------------------------------------- las canciones del remix (las de la prueba de las partes)
    static final class Dec implements NovaAudioEngine.Decoder {
        final float[] x; final int sr; int frame;
        Dec(float[] x, int sr) { this.x = x; this.sr = sr; }
        public int sampleRate() { return sr; }
        public int channels() { return 1; }
        public long durationUs() { return (long) (x.length * 1e6 / sr); }
        public int read(float[] dst, int max) { if (frame >= x.length) return -1; int n = Math.min(max, x.length - frame); System.arraycopy(x, frame, dst, 0, n); frame += n; return n; }
        public void seekUs(long us) { frame = (int) Math.min(x.length, Math.round(us / 1e6 * sr)); }
        public void close() { }
    }
    static final java.util.Map<String, float[]> AUDIO = new java.util.HashMap<>();
    static float[] render(NovaRemix.Plan p, long[] ms) throws Exception {
        NovaRemix.Renderer r = new NovaRemix.Renderer(p, src -> new Dec(AUDIO.get(src), PruebaFrases.SR), new NovaRemix.Voices());
        float[] all = new float[(int) (r.total + SR) * 2], buf = new float[4096 * 2];
        int n = 0; long t0 = System.nanoTime();
        while (true) { int k = r.read(buf, 4096); if (k < 0) break; System.arraycopy(buf, 0, all, n * 2, k * 2); n += k; }
        if (ms != null) ms[0] = (System.nanoTime() - t0) / 1000000;
        lastR = r;
        return Arrays.copyOf(all, n * 2);
    }
    static NovaRemix.Renderer lastR;

    public static void main(String[] args) throws Exception {
        File dir = new File(args.length > 0 ? args[0] : System.getProperty("java.io.tmpdir"));
        dir.mkdirs();
        System.out.println("== osciladores");
        NovaSynth.Patch p = new NovaSynth.Patch(); p.corte = 18000; p.a = 0.002f; p.s = 1; p.r = 0.02f; p.vol = 0.5f;
        // 1 · la sierra suena a su nota y, aguda, sin pitidos falsos (polyBLEP)
        float[] saw = NovaSynth.nota(p, 440, 440, 0.5, 1);
        double[] ps = spec(saw, fr(0.1), 8192);
        double f0 = peak(ps, 200, 1000);
        p.osc = NovaSynth.SIERRA;
        float[] hi = NovaSynth.nota(p, 3951, 3951, 0.5, 1);   // (Si 7)
        double[] ph = spec(hi, fr(0.1), 16384);
        double harm = 0; for (int h = 1; h * 3951 < SR / 2; h++) harm += band(ph, h * 3951 - 40, h * 3951 + 40);
        double alias = total(ph) - harm;
        check("la sierra suena a su nota (La 440)", Math.abs(f0 - 440) < 2, f(f0) + " Hz");
        check("la sierra aguda no tiene pitidos falsos (lo que no es armónico, muy por debajo)", db(alias / harm) / 2 < -25, "a " + f(db(alias / harm) / 2) + " dB");
        // 2 · la cuadrada: solo armónicos impares
        p.osc = NovaSynth.CUADRADA;
        double[] pq = spec(NovaSynth.nota(p, 220, 220, 0.5, 1), fr(0.1), 8192);
        double h2 = band(pq, 430, 450), h3 = band(pq, 650, 670);
        check("la cuadrada tiene los armónicos impares (el 3.º mucho más que el 2.º)", h3 > 30 * h2, "2.º " + f(db(h2) / 2) + " dB · 3.º " + f(db(h3) / 2) + " dB");
        // 3 · FM: aparecen las bandas de alrededor; sin índice, un seno
        p.osc = NovaSynth.FM; p.fmRatio = 2; p.fmIndice = 2.5f; p.fmCae = 0;
        double[] pf = spec(NovaSynth.nota(p, 220, 220, 0.5, 1), fr(0.1), 8192);
        p.fmIndice = 0;
        double[] pf0 = spec(NovaSynth.nota(p, 220, 220, 0.5, 1), fr(0.1), 8192);
        double side = (total(pf) - band(pf, 210, 230)) / total(pf), side0 = (total(pf0) - band(pf0, 210, 230)) / total(pf0);
        check("FM: con índice salen bandas alrededor de la nota (más de la mitad de la energía); sin índice, un seno", side > 0.5 && side0 < 1e-3, f(side * 100) + " % fuera de la nota frente a " + String.format(Locale.US, "%.1e", side0));
        // 4 · wavetable: de «suave» a «brillante», más agudos
        p.osc = NovaSynth.TABLA; p.tabla = 0;
        double c0 = centroid(spec(NovaSynth.nota(p, 220, 220, 0.5, 1), fr(0.1), 8192));
        p.tabla = 0.667f;
        double c1 = centroid(spec(NovaSynth.nota(p, 220, 220, 0.5, 1), fr(0.1), 8192));
        p.tabla = 0.667f;
        float[] tHi = NovaSynth.nota(p, 2637, 2637, 0.5, 1);
        double[] pth = spec(tHi, fr(0.1), 16384); double hh = 0; for (int h = 1; h * 2637 < SR / 2; h++) hh += band(pth, h * 2637 - 40, h * 2637 + 40);
        check("wavetable: al mover la forma cambia el color (de suave a brillante, el centro sube)", c1 > c0 * 2, f(c0) + " → " + f(c1) + " Hz");
        check("wavetable: las notas agudas, sin pitidos falsos", db((total(pth) - hh) / hh) / 2 < -30, f(db((total(pth) - hh) / hh) / 2) + " dB");
        // 5 · unison: 7 voces abren el estéreo; 1, en el centro
        p.osc = NovaSynth.SIERRA; p.voces = 7; p.desafina = 0.3f; p.abre = 0.9f;
        float[] u7 = NovaSynth.nota(p, 220, 220, 1, 3);
        p.voces = 1;
        float[] u1 = NovaSynth.nota(p, 220, 220, 1, 3);
        check("unison: 7 voces suenan anchas (izquierda y derecha distintas); una sola, en el centro", side(u7) > 0.15 && side(u1) < 1e-6, f(side(u7)) + " · " + String.format(Locale.US, "%.1e", side(u1)));

        System.out.println("== filtro, envolventes, LFO y arpegiador");
        NovaSynth.Patch q = new NovaSynth.Patch(); q.osc = NovaSynth.SIERRA; q.a = 0.002f; q.s = 1; q.r = 0.05f; q.vol = 0.5f;
        q.corte = 18000; double hiOpen = band(spec(NovaSynth.nota(q, 110, 110, 0.5, 1), fr(0.1), 8192), 4000, 10000);
        q.corte = 800; double[] plq = spec(NovaSynth.nota(q, 110, 110, 0.5, 1), fr(0.1), 8192); double hiLp = band(plq, 4000, 10000);
        q.filtro = NovaSynth.PASO_ALTO; q.corte = 2000; double[] phh = spec(NovaSynth.nota(q, 110, 110, 0.5, 1), fr(0.1), 8192);
        check("filtro: el paso bajo a 800 Hz quita los agudos", db(hiLp / hiOpen) / 2 < -30, f(db(hiLp / hiOpen) / 2) + " dB por encima de 4 kHz");
        check("filtro: el paso alto a 2 kHz quita los graves", band(phh, 80, 400) < band(phh, 3000, 8000) * 0.2, f(db(band(phh, 80, 400) / band(phh, 3000, 8000)) / 2) + " dB");
        q.filtro = NovaSynth.PASO_BAJO; q.corte = 1000; q.reso = 0.7f; double flat = band(spec(NovaSynth.nota(q, 55, 55, 0.5, 1), fr(0.1), 8192), 900, 1100);
        q.reso = 6f; double res = band(spec(NovaSynth.nota(q, 55, 55, 0.5, 1), fr(0.1), 8192), 900, 1100);
        check("filtro: con resonancia, la frecuencia de corte resalta", res > flat * 4, "+" + f(db(res / flat) / 2) + " dB");
        // envolventes
        NovaSynth.Patch e = new NovaSynth.Patch(); e.osc = NovaSynth.SENO; e.a = 0.2f; e.d = 0.2f; e.s = 0.5f; e.r = 0.3f; e.vol = 0.5f; e.corte = 18000;
        float[] en = NovaSynth.nota(e, 440, 440, 1, 1);
        double a0 = rms(en, 0, fr(0.02)), aPk = rms(en, fr(0.19), fr(0.21)), aSus = rms(en, fr(0.8), fr(0.95)), aEnd = rms(en, fr(1.27), fr(1.3));
        check("envolvente: sube despacio, cae a su nivel, se queda y se va al soltarla", a0 < aPk * 0.15 && Math.abs(aSus / aPk - 0.5) < 0.08 && aEnd < aPk * 0.01 && Math.abs(en.length / 2 - (fr(1) + fr(0.3))) <= 2,
            f(a0) + " · " + f(aPk) + " · " + f(aSus) + " · " + String.format(Locale.US, "%.4f", aEnd));
        // LFO al volumen (4 Hz): sube y baja 4 veces por segundo
        e.a = 0.002f; e.s = 1; e.lfoHz = 4; e.lfoVol = 1;
        float[] lf = NovaSynth.nota(e, 440, 440, 1, 1);
        double[] env = new double[100]; for (int k = 0; k < 100; k++) env[k] = rms(lf, fr(k * 0.01), fr(k * 0.01 + 0.01));
        int peaks = 0; for (int k = 1; k < 99; k++) if (env[k] > env[k - 1] && env[k] >= env[k + 1] && env[k] > 0.2) peaks++;
        double mn = 1e9, mx = 0; for (double v : env) { mn = Math.min(mn, v); mx = Math.max(mx, v); }
        check("LFO: mueve el volumen al ritmo pedido (4 veces por segundo)", peaks >= 3 && peaks <= 5 && mn < mx * 0.1, peaks + " subidas, de " + f(mn) + " a " + f(mx));
        // LFO al filtro, al azar: siempre igual con la misma semilla
        NovaSynth.Patch z = q.copia(); z.lfo = NovaSynth.L_AZAR; z.lfoHz = 8; z.lfoCorte = 2; z.reso = 0.7f;
        float[] z1 = NovaSynth.nota(z, 110, 110, 1, 9), z2 = NovaSynth.nota(z, 110, 110, 1, 9), z3 = NovaSynth.nota(z, 110, 110, 1, 10);
        check("el azar siempre suena igual con la misma semilla (y distinto con otra)", Arrays.equals(z1, z2) && !Arrays.equals(z1, z3), "");
        // arpegiador: La menor (La, Do, Mi), subiendo dos octavas, en semicorcheas a 120
        NovaSynth.Patch ap = new NovaSynth.Patch(); ap.osc = NovaSynth.SENO; ap.a = 0.003f; ap.d = 0.1f; ap.s = 0.8f; ap.r = 0.02f; ap.corte = 18000; ap.vol = 0.5f;
        float[] ar = NovaSynth.arpegio(ap, new int[] { 64, 57, 60 }, 0.125, 0.8, NovaSynth.ARP_SUBE, 2, 1.0, 5);
        int[] want = { 57, 60, 64, 69, 72, 76, 57, 60 }; StringBuilder got = new StringBuilder(); boolean arOk = true;
        for (int k = 0; k < 8; k++) {
            double fq = peak(spec(ar, fr(k * 0.125 + 0.01), fr(0.08)), 150, 1500);
            int m = (int) Math.round(69 + 12 * Math.log(fq / 440) / Math.log(2));
            got.append(m).append(' '); if (m != want[k]) arOk = false;
        }
        float[] ad = NovaSynth.arpegio(ap, new int[] { 57, 60, 64 }, 0.125, 0.8, NovaSynth.ARP_SUBE_BAJA, 1, 0.5, 5);
        StringBuilder gd = new StringBuilder(); int[] wd = { 57, 60, 64, 60 };
        for (int k = 0; k < 4; k++) { double fq = peak(spec(ad, fr(k * 0.125 + 0.01), fr(0.08)), 150, 1500); int m = (int) Math.round(69 + 12 * Math.log(fq / 440) / Math.log(2)); gd.append(m).append(' '); if (m != wd[k]) arOk = false; }
        check("arpegiador: las notas del acorde en su orden (sube dos octavas; sube y baja)", arOk, got + "· " + gd);

        System.out.println("== la batería");
        float[] kk = NovaSynth.bombo(48, 1), sn = NovaSynth.caja(2), hc = NovaSynth.charles(false, 3), ho = NovaSynth.charles(true, 3), cl = NovaSynth.palmas(4);
        double[] pk = spec(kk, 0, fr(0.3));
        check("bombo: casi todo grave (por debajo de 200 Hz) y se apaga", band(pk, 20, 200) > 0.8 * total(pk) && rms(kk, fr(0.4), fr(0.5)) < rms(kk, 0, fr(0.1)) * 0.2, f(band(pk, 20, 200) / total(pk) * 100) + " % grave");
        double[] psn = spec(sn, 0, fr(0.2));
        check("caja: tono y bordonera (energía en graves y en 1–8 kHz)", band(psn, 1000, 8000) > 0.3 * total(psn) && band(psn, 150, 400) > 0.02 * total(psn), f(band(psn, 1000, 8000) / total(psn) * 100) + " % en 1–8 kHz");
        double[] phc = spec(hc, 0, fr(0.1));
        check("charles: casi todo agudo (por encima de 5 kHz), y el abierto dura más que el cerrado", band(phc, 5000, 20000) > 0.8 * total(phc) && dura(ho) > dura(hc) * 2.5, f(band(phc, 5000, 20000) / total(phc) * 100) + " % agudo · " + f(dura(hc)) + " s / " + f(dura(ho)) + " s");
        double[] pcl = spec(cl, 0, fr(0.2));
        int ons = 0; double prv = 0; for (int k = 0; k < 40; k++) { double v = rms(cl, fr(k * 0.001), fr(k * 0.001 + 0.001)); if (v > prv * 2.5 && v > 0.02) ons++; prv = v; }
        check("palmas: en medios (700–2500 Hz) y con varios golpecitos", band(pcl, 700, 2500) > 0.5 * total(pcl) && ons >= 3, f(band(pcl, 700, 2500) / total(pcl) * 100) + " % · " + ons + " golpecitos");
        boolean drOk = true; for (float[] x : new float[][] { kk, sn, hc, ho, cl }) if (!sano(x) || NovaSynth.pico(x) > 1.0) drOk = false;
        check("la batería no satura ni se rompe", drOk, f(NovaSynth.pico(kk)) + " " + f(NovaSynth.pico(sn)) + " " + f(NovaSynth.pico(hc)) + " " + f(NovaSynth.pico(cl)));

        System.out.println("== los sonidos de DJ");
        float[] sb = NovaSynth.subida(4, NovaSynth.hz(45), false, 1);
        double sq1 = rms(sb, 0, fr(1)), sq4 = rms(sb, fr(3), fr(4)), sc1 = centroid(spec(sb, fr(0.5), 8192)), sc4 = centroid(spec(sb, fr(3.5), 8192));
        check("subida: cada vez más fuerte y más aguda", sq4 > sq1 * 4 && sc4 > sc1 * 2, f(db(sq4 / sq1)) + " dB más · centro " + f(sc1) + " → " + f(sc4) + " Hz");
        float[] go = NovaSynth.golpe(1);
        double[] pg = spec(go, 0, fr(0.2));
        check("golpe: grave fuerte al principio y una cola larga (más de 2 s)", band(pg, 20, 150) > 0.3 * total(pg) && rms(go, fr(2.0), fr(2.2)) > rms(go, 0, fr(0.2)) * 0.003 && rms(go, fr(3.4), fr(3.5)) < rms(go, 0, fr(0.2)) * 0.1,
            f(band(pg, 20, 150) / total(pg) * 100) + " % grave · a los 2 s " + f(db(rms(go, fr(2.0), fr(2.2)) / rms(go, 0, fr(0.2)))) + " dB");
        float[] ca = NovaSynth.caida(NovaSynth.hz(NovaSynth.raiz(21, 33)), 2.5);
        double cf0 = peak(spec(ca, 0, fr(0.15)), 20, 200), cf1 = peak(spec(ca, fr(1.6), fr(0.3)), 15, 200);
        check("caída de graves: empieza en la raíz del tono (La: 55 Hz) y baja", Math.abs(cf0 - 55) < 6 && cf1 < cf0 * 0.6, f(cf0) + " → " + f(cf1) + " Hz");
        float[] bj = NovaSynth.bajada(3, 1);
        check("bajada: cada vez más grave y más floja", centroid(spec(bj, fr(0.2), 8192)) > 2 * centroid(spec(bj, fr(2.2), 8192)) && rms(bj, 0, fr(0.5)) > 2 * rms(bj, fr(2.3), fr(2.8)), "");
        float[] rd = NovaSynth.redoble(8, 0.5, 1);
        double[] gh = NovaSynth.golpesRedoble(8, 0.5); int r1 = 0, r2 = 0, r3 = 0, heard = 0;
        for (double t : gh) { if (t < 2) r1++; else if (t < 3.5) r2++; else r3++; if (rms(rd, fr(t + 0.001), fr(t + 0.006)) > 1.3 * rms(rd, fr(t - 0.004), fr(t))) heard++; }
        check("redoble: la caja cada vez más deprisa (corcheas, semicorcheas y fusas), cada golpe se oye y es cada vez más fuerte", r1 == 8 && r2 == 12 && r3 == 8 && heard >= gh.length - 2 && rms(rd, fr(3.5), fr(4)) > rms(rd, 0, fr(0.5)) * 1.5,
            r1 + " en 2 s · " + r2 + " en 1,5 s · " + r3 + " en el último golpe · se oyen " + heard + " de " + gh.length);
        float[] cc = NovaSynth.colchon(NovaSynth.acorde(21, 52), 4, 1);
        double[] pcc = spec(cc, fr(1.5), 16384);
        boolean chord = band(pcc, NovaSynth.hz(57) * 0.98, NovaSynth.hz(57) * 1.02) > 0 && peakIn(pcc, NovaSynth.hz(57)) && peakIn(pcc, NovaSynth.hz(60)) && peakIn(pcc, NovaSynth.hz(64));
        check("colchón: el acorde del tono (La menor: La, Do, Mi), entrando despacio", chord && rms(cc, 0, fr(0.1)) < rms(cc, fr(1.5), fr(2)) * 0.2, Arrays.toString(NovaSynth.acorde(21, 52)));
        check("acordes y raíces: Do mayor, La menor, Fa# menor", Arrays.equals(NovaSynth.acorde(0, 57), new int[] { 60, 64, 67 }) && Arrays.equals(NovaSynth.acorde(21, 57), new int[] { 57, 60, 64 })
            && Arrays.equals(NovaSynth.acorde(18, 57), new int[] { 66, 69, 73 }) && NovaSynth.raiz(-1, 45) == 45, "");
        // todos los sonidos de la partitura y sus muestras
        // ---------------------------------------------------------------- 8.0 fase 5 · la caja de ritmos
        System.out.println("== la caja de ritmos (8.0 fase 5)");
        double paso = 0.5 / 4;
        float[] tk = NovaSynth.ritmo("techno", 32, 0.5, false, 1), hp = NovaSynth.ritmo("hiphop", 32, 0.5, false, 1);
        // (lo que sube lo grave al llegar cada paso: el bombo sube de golpe; entre bombos, lo grave solo se apaga)
        double[] lt = new double[16], lh = new double[16];
        for (int k = 0; k < 16; k++) {
            double ta = k * paso, th = k * paso + (k % 4 == 2 ? 0.34 * paso : 0);   // (el hip-hop, con su swing)
            lt[k] = banda(tk, fr(ta), fr(ta + 0.03), true) - banda(tk, fr(ta - 0.03), fr(ta), true);
            lh[k] = banda(hp, fr(th), fr(th + 0.03), true) - banda(hp, fr(th - 0.03), fr(th), true);
        }
        double kMin = Math.min(Math.min(lt[0], lt[4]), Math.min(lt[8], lt[12])), offMax = -1;
        for (int k = 0; k < 16; k++) if (k % 4 != 0) offMax = Math.max(offMax, lt[k]);
        check("techno: el bombo en cada golpe (cuatro por compás) y nada grave entre medias", kMin > 0.05 && offMax < kMin * 0.3, "sube " + f(kMin) + " con el bombo · como mucho " + f(offMax) + " entre medias");
        double hMin = Math.min(lh[0], Math.min(lh[7], lh[10])), hOff = -1;
        for (int k : new int[] { 2, 4, 6, 8, 12, 14 }) hOff = Math.max(hOff, lh[k]);
        check("hip-hop: el bombo del boom bap (en el 1, en la «y» del 2 y en el 3 adelantado) y no en cada golpe", hMin > 0.03 && hOff < hMin * 0.5,
            "sube " + f(lh[0]) + " " + f(lh[7]) + " " + f(lh[10]) + " con el bombo · como mucho " + f(hOff) + " en los demás");
        double swH = onsetAgudo(hp, fr(2 * paso - 0.03), fr(2 * paso + 0.08)) - 2 * paso, swT = onsetAgudo(tk, fr(2 * paso - 0.03), fr(2 * paso + 0.08)) - 2 * paso;
        check("hip-hop con swing (el charles de en medio, retrasado) y techno recto", swH > 0.03 && swH < 0.055 && Math.abs(swT) < 0.006, "hip-hop +" + f(swH * 1000) + " ms · techno " + f(swT * 1000) + " ms");
        float[] cr = NovaSynth.ritmo("house", 64, 0.5, true, 2), nc = NovaSynth.ritmo("house", 64, 0.5, false, 2);
        double hi1 = banda(cr, 0, fr(16 * paso), false), hn1 = banda(nc, 0, fr(16 * paso), false), hi4 = banda(cr, fr(48 * paso), fr(64 * paso), false);
        check("al crecer, el primer compás es solo el bombo (sin charles) y al final suena todo", hi1 < hn1 * 0.5 && hi4 > hi1 * 2, "agudos en el 1.º " + f(hi1) + " (sin crecer " + f(hn1) + ") · en el 4.º " + f(hi4));
        boolean rtOk = true; StringBuilder rtx = new StringBuilder();
        for (String pt : NovaSynth.RITMOS) { float[] x = NovaSynth.ritmo(pt, 32, 0.5, false, 3); double pkx = NovaSynth.pico(x); if (!sano(x) || pkx > 0.81 || rms(x, 0, x.length / 2) < 0.02) rtOk = false; rtx.append(pt).append(' ').append(f(pkx)).append(" · "); }
        check("cada ritmo (techno, house, EDM, hip-hop, dembow y fiesta) suena sin saturar", rtOk, rtx.toString());

        boolean allOk = true; StringBuilder pk2 = new StringBuilder();
        for (String t : NovaSynth.TIPOS) {
            float[] x = NovaSynth.toca(new NovaSynth.Sonido(t, 0, 0, 2, 1, 21), 0.5, 7);
            float[] dm = NovaSynth.demo(t, 21, 120);
            if (!sano(x) || !sano(dm) || NovaSynth.pico(x) > 1.0 || NovaSynth.pico(dm) > 1.3 || rms(dm, 0, dm.length / 2) < 0.005) allOk = false;
            pk2.append(t).append(' ').append(f(NovaSynth.pico(dm))).append(" · ");
            writeWav(new File(dir, "sinte-" + t + ".wav"), dm);
        }
        check("cada sonido (y su muestra para el Estudio) suena, sin saturar ni romperse", allOk, pk2.toString());
        float[] det1 = NovaSynth.toca(new NovaSynth.Sonido("subida", 0, 0, 2, 1, 21), 0.5, 7), det2 = NovaSynth.toca(new NovaSynth.Sonido("subida", 0, 0, 2, 1, 21), 0.5, 7);
        check("con la misma semilla, el mismo sonido", Arrays.equals(det1, det2), "");
        long t0 = System.nanoTime(); NovaSynth.toca(new NovaSynth.Sonido("subida", 0, 0, 8, 1, 21), 0.5, 7); long msSub = (System.nanoTime() - t0) / 1000000;
        check("lo que tarda una subida de 8 compases (en el ordenador)", msSub < 3000, msSub + " ms para 16 s");

        // ---------------------------------------------------------------- en el remix
        System.out.println("== los sonidos de Nova en el remix");
        PruebaFrases.Song[] tt = { PruebaFrases.edm(), PruebaFrases.pop(), PruebaFrases.reggaeton() };
        List<NovaRemix.Song> base = new ArrayList<>();
        for (PruebaFrases.Song t : tt) { AUDIO.put("src-" + t.id, t.x); base.add(NovaRemix.analyze(t.id, "src-" + t.id, t.id, t.x, PruebaFrases.SR, 0, Double.NaN, 21, 0.6)); }
        String[] sn2 = NovaRemix.SNAME; StringBuilder sty = new StringBuilder(); boolean placeOk = true, chillOk = true, kindsOk = true;
        NovaRemix.Plan elec = null;
        for (int st = 0; st < 4; st++) {
            NovaRemix.Opts o = new NovaRemix.Opts(); o.style = st; o.perSong = 60;
            NovaRemix.Plan pl = NovaRemix.plan(copies(base), o);
            if (st == NovaRemix.ELECTRO) elec = pl;
            StringBuilder sbs = new StringBuilder();
            for (NovaSynth.Sonido s : pl.sonidos) sbs.append(s.t).append('@').append(s.pista).append(':').append(NovaFx.num(s.compas)).append(' ');
            StringBuilder tb = new StringBuilder(); for (int i = 0; i < pl.trans.length; i++) tb.append(NovaRemix.TNAME[pl.trans[i]]).append(pl.xBars[i]).append(' ');
            sty.append(sn2[st]).append(": ").append(tb).append("→ ").append(sbs).append("\n    ");
            if (st == NovaRemix.CHILL) { for (NovaSynth.Sonido s : pl.sonidos) if (!s.t.equals("colchon")) chillOk = false; }
            else {
                // cada corte o bucle: una subida que acaba justo donde entra la siguiente, y un golpe ahí
                for (int i = 0; i < pl.trans.length; i++) {
                    int tr = pl.trans[i]; if (tr != NovaRemix.CORTE && tr != NovaRemix.ROLL) continue;
                    NovaRemix.Song a = pl.order.get(i); boolean sub = false, gol = false;
                    for (NovaSynth.Sonido s : pl.sonidos) if (s.pista == i) {
                        if (s.t.equals("subida") && Math.abs(s.compas + s.compases - a.len) < 1e-4) sub = true;
                        if (s.t.equals("golpe") && Math.abs(s.compas - a.len) < 1e-4) gol = true;
                    }
                    if (!sub || !gol) placeOk = false;
                }
                NovaRemix.Song s0 = pl.order.get(0); boolean first = s0.pre < 2;
                for (NovaSynth.Sonido s : pl.sonidos) if (s.pista == 0 && s.t.equals("golpe") && s.compas == 0) first = true;
                if (!first) placeOk = false;
                for (NovaSynth.Sonido s : pl.sonidos) if (NovaSynth.tipos().indexOf(s.t) < 0) kindsOk = false;
            }
        }
        System.out.println("    " + sty);
        check("Nova pone una subida antes de cada corte y bucle (acaba justo al entrar la siguiente) y un golpe al entrar, y otro en el primer estribillo", placeOk && kindsOk, "");
        check("en chill, nada de golpes ni subidas (como mucho, un colchón)", chillOk, "");
        // un drop dentro del trozo: subida en su subida, golpe y caída en el drop
        NovaRemix.Song ed = base.get(0).copy();
        int[] esb = ed.secBars(); int dj = -1; for (int j = 1; j < esb.length; j++) if (ed.secK[j] == NovaRemix.Frases.DROP && ed.secK[j - 1] == NovaRemix.Frases.SUBIDA) { dj = j; break; }
        boolean inDrop = false; String inInfo = "sin drop tras subida en la canción";
        if (dj > 0) {
            NovaRemix.Plan one = new NovaRemix.Plan();
            ed.body = Math.max(0, esb[dj - 1] - 4); ed.len = Math.min(ed.bars() - ed.body - 1, esb[dj] - ed.body + 8); ed.pre = 0;
            one.order.add(ed); one.style = NovaRemix.FIESTA; one.trans = new int[0]; one.xBars = new int[0]; one.phrase = new boolean[0];
            NovaRemix.Opts o1 = new NovaRemix.Opts(); NovaRemix.sonidos(one, o1);
            int at = esb[dj] - ed.body; boolean s1 = false, g1 = false, c1x = false;
            for (NovaSynth.Sonido s : one.sonidos) { if (s.t.equals("subida") && Math.abs(s.compas + s.compases - at) < 1e-4) s1 = true; if (s.t.equals("golpe") && s.compas == at) g1 = true; if (s.t.equals("caida") && s.compas == at) c1x = true; }
            inDrop = s1 && g1 && c1x; inInfo = "drop en el compás " + at + " de su trozo: " + NovaSynth.Sonido.json(one.sonidos);
        }
        check("dentro de un trozo, en su drop: la subida acaba al llegar, y ahí un golpe y una caída de graves", inDrop, inInfo.length() > 300 ? inInfo.substring(0, 300) : inInfo);
        // sonando: caen donde dice la partitura (lo distinto entre con y sin sonidos, justo ahí) y no satura
        NovaRemix.Opts on = new NovaRemix.Opts(); on.style = NovaRemix.ELECTRO; on.perSong = 60;
        NovaRemix.Opts off = new NovaRemix.Opts(); off.style = NovaRemix.ELECTRO; off.perSong = 60; off.novaSynth = false;
        NovaRemix.Plan pOn = NovaRemix.plan(copies(base), on), pOff = NovaRemix.plan(copies(base), off);
        long[] m1 = new long[1], m0 = new long[1];
        float[] wOn = render(pOn, m1); NovaRemix.Renderer rOn = lastR; String rev = rOn.revision();
        float[] wOff = render(pOff, m0);
        writeWav(new File(dir, "remix-con-sonidos.wav"), wOn); writeWav(new File(dir, "remix-sin-sonidos.wav"), wOff);
        check("con «Sonidos de Nova» apagado, ninguno (y la partitura lo dice)", pOff.sonidos.isEmpty() && pOff.info().contains("\"novaSynth\":false") && pOff.partitura().contains("\"sonidos\":[]"), pOff.sonidos.size() + "");
        int nIn = 0; double eIn = 0, eOut = 0; boolean[] mark = new boolean[Math.min(wOn.length, wOff.length) / 2];
        for (NovaRemix.Son so : rOn.son) { int a = (int) so.at, b = (int) Math.min(mark.length, so.at + fr(so.s.t.equals("golpe") ? 3.5 : Math.max(2.5, so.s.compases * 4 * so.beat + 0.5))); for (int i = Math.max(0, a); i < b; i++) mark[i] = true; }
        for (int i = 0; i < mark.length; i++) { double d = (wOn[2 * i] - wOff[2 * i]) * (wOn[2 * i] - wOff[2 * i]) + (wOn[2 * i + 1] - wOff[2 * i + 1]) * (wOn[2 * i + 1] - wOff[2 * i + 1]); if (mark[i]) { eIn += d; nIn++; } else eOut += d; }
        double ratio = db(Math.sqrt((eIn / Math.max(1, nIn)) / (eOut / Math.max(1, mark.length - nIn) + 1e-20)));
        check("los sonidos suenan donde dice la partitura (lo que cambia, ahí y no en otro sitio)", ratio > 15 && nIn > 0, rOn.son.size() + " sonidos · " + f(ratio) + " dB más dentro que fuera");
        // golpe a golpe: al llegar su golpe, el sonido sube de golpe
        boolean hitOk = true; StringBuilder hi2 = new StringBuilder();
        for (NovaRemix.Son so : rOn.son) if (so.s.t.equals("golpe")) {
            // (dónde sube más de golpe lo que cambia, ms a ms, de 20 ms antes a 20 ms después de su sitio)
            int a = (int) so.at, best = 0; double bjump = -1;
            for (int k = -20; k < 20; k++) { double j = rmsDiff(wOn, wOff, a + fr((k + 1) * 0.001), a + fr((k + 2) * 0.001)) - rmsDiff(wOn, wOff, a + fr(k * 0.001), a + fr((k + 1) * 0.001)); if (j > bjump) { bjump = j; best = k; } }
            hi2.append(f(so.at / (double) SR)).append(" s (").append(best >= 0 ? "+" : "").append(best).append(" ms) · ");
            // (hasta 6 ms: no se nota; desde la 8.2, el último golpe del remix sale a +5 ms)
            if (Math.abs(best) > 6) hitOk = false;
        }
        check("cada golpe cae en su sitio (justo al entrar la siguiente)", hitOk && hi2.length() > 0, hi2.toString());
        double pkOn = 0; for (float v : wOn) pkOn = Math.max(pkOn, Math.abs(v));
        check("el remix con sus sonidos no satura ni se rompe, y la revisión lo da por bueno", sano(wOn) && pkOn <= 0.9 && !rev.contains("\"nota\":\"saltos\""), "pico " + f(pkOn) + " · " + rev);
        check("lo que tardan (en el ordenador)", m1[0] < m0[0] * 1.6 + 1500, "con " + m1[0] + " ms · sin " + m0[0] + " ms");
        float[] wOn2 = render(NovaRemix.plan(copies(base), on), null);
        check("el mismo remix suena siempre igual", Arrays.equals(wOn, wOn2), "");
        String part = pOn.partitura();
        check("la partitura lleva los sonidos (qué, dónde, cuánto y en qué tono)", part.contains("\"sonidosDeNova\":true") && part.contains("{\"t\":\"golpe\",\"pista\":") && part.contains("\"tono\":\""), part.substring(part.indexOf("\"sonidos\""), Math.min(part.length(), part.indexOf("\"sonidos\"") + 220)));
        // «escuchar el paso» los lleva, movidos a su sitio
        int ci = -1; for (int i = 0; i < pOn.trans.length; i++) if (pOn.trans[i] == NovaRemix.CORTE || pOn.trans[i] == NovaRemix.ROLL) { ci = i; break; }
        boolean pvOk = false; String pvInfo = "sin corte ni bucle";
        if (ci >= 0) {
            NovaRemix.Plan pv = NovaRemix.preview(pOn, ci);
            NovaRemix.Song a = pv.order.get(0); boolean s1 = false, g1 = false;
            for (NovaSynth.Sonido s : pv.sonidos) { if (s.pista == 0 && s.t.equals("subida") && Math.abs(s.compas + s.compases - a.len) < 1e-4) s1 = true; if (s.pista == 0 && s.t.equals("golpe") && Math.abs(s.compas - a.len) < 1e-4) g1 = true; }
            float[] wp = render(pv, null);
            pvOk = s1 && g1 && sano(wp); pvInfo = NovaSynth.Sonido.json(pv.sonidos);
        }
        check("«escuchar el paso» lleva sus sonidos, en su sitio", pvOk, pvInfo.length() > 260 ? pvInfo.substring(0, 260) : pvInfo);

        System.out.println(fails == 0 ? "\nTODO BIEN" : "\nFALLAN " + fails);
        System.exit(fails == 0 ? 0 : 1);
    }

    static List<NovaRemix.Song> copies(List<NovaRemix.Song> l) { List<NovaRemix.Song> o = new ArrayList<>(); for (NovaRemix.Song s : l) o.add(s.copy()); return o; }
    static double side(float[] st) { double s = 0, m = 0; for (int i = 0; i < st.length / 2; i++) { double l = st[2 * i], r = st[2 * i + 1]; s += (l - r) * (l - r); m += (l + r) * (l + r); } return m > 0 ? Math.sqrt(s / m) : 0; }
    static double dura(float[] st) { double pk = rms(st, 0, fr(0.005)); int n = st.length / 2; for (int i = n - 1; i > 0; i -= 64) if (rms(st, i - 64, i) > pk * 0.01) return i / (double) SR; return 0; }
    /** Cuántos golpes hay de a a b s: subidas bruscas de la energía (cada ms), separadas al menos 25 ms. */
    static int onsets(float[] st, double a, double b) {
        int n = (int) Math.round((b - a) * 1000); double[] env = new double[n], fl = new double[n];
        for (int k = 0; k < n; k++) env[k] = rms(st, fr(a + k * 0.001), fr(a + k * 0.001 + 0.001));
        double mx = 0; for (int k = 3; k < n; k++) { fl[k] = Math.max(0, env[k] - env[k - 3]); mx = Math.max(mx, fl[k]); }
        int c = 0, last = -100;
        for (int k = 3; k < n; k++) {
            if (fl[k] < mx * 0.15 || k - last < 25) continue;
            boolean pk = true; for (int j = Math.max(0, k - 8); j <= Math.min(n - 1, k + 8); j++) if (fl[j] > fl[k]) pk = false;
            if (pk) { c++; last = k; }
        }
        return c;
    }
    static boolean peakIn(double[] p, double hz) { double a = band(p, hz * 0.985, hz * 1.015), b = band(p, hz * 1.03, hz * 1.06); return a > b * 5; }
    static double rmsDiff(float[] x, float[] y, int a, int b) { double s = 0; int n = 0; for (int i = Math.max(0, a); i < b && 2 * i + 1 < x.length && 2 * i + 1 < y.length; i++) { double d = x[2 * i] - y[2 * i], e = x[2 * i + 1] - y[2 * i + 1]; s += d * d + e * e; n += 2; } return n > 0 ? Math.sqrt(s / n) : 0; }
}
