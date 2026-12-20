import java.io.File;
import java.util.Locale;

/**
 * 8.3 beta 3 · Prueba del karaoke (NovaKaraoke), en el ordenador.
 * Una canción hecha aquí (música + una «voz» que se sabe) y un separador de mentira que devuelve la voz de verdad de
 * cada tanda y comprueba que le llega lo que toca (el centro y el contexto de cada lado). Así se ve que la música sale
 * sin la voz, en su sitio, que la voz guía se suma, que el tono cambia sin cambiar el ritmo y que se espera a Nova.
 */
public class PruebaKaraoke {
    static final int SR = 44100;
    static int ok = 0, bad = 0;
    static void check(String what, boolean good, String info) {
        if (good) ok++; else bad++;
        System.out.println((good ? "BIEN  " : "MAL   ") + what + "  " + info);
    }
    static String f(double v) { return String.format(Locale.ROOT, "%.4f", v); }

    /** Un decodificador de mentira: lo que hay en un array (intercalado), a su frecuencia y con sus canales. */
    static final class Dec implements NovaAudioEngine.Decoder {
        final float[] a; final int sr, ch; int p;
        Dec(float[] a, int sr, int ch) { this.a = a; this.sr = sr; this.ch = ch; }
        public int sampleRate() { return sr; }
        public int channels() { return ch; }
        public long durationUs() { return (long) (a.length / ch * 1e6 / sr); }
        public int read(float[] dst, int max) {
            int left = a.length / ch - p; if (left <= 0) return -1;
            int k = Math.min(max, left);
            System.arraycopy(a, p * ch, dst, 0, k * ch); p += k; return k;
        }
        public void seekUs(long us) { p = (int) (us * sr / 1e6); }
        public void close() { }
    }

    /** El separador de mentira: devuelve la voz que se sabe y mira que la ventana sea la de su sitio. */
    static final class Sep implements NovaRemix.Separator {
        final float[] mix, voz; final int C = 1000, G = 3000; int k; double worst;
        Sep(float[] mix, float[] voz) { this.mix = mix; this.voz = voz; }
        public int ctx() { return C; }
        public int block() { return G; }
        public float[] vocals(float[] in) {
            long t = (long) k * G; k++;
            int n = mix.length / 2;
            for (int i = 0; i < G + 2 * C; i++) {
                long tt = t - C + i;
                for (int c = 0; c < 2; c++) {
                    float want = tt >= 0 && tt < n ? mix[(int) (2 * tt + c)] : 0f;
                    worst = Math.max(worst, Math.abs(in[2 * i + c] - want));
                }
            }
            float[] o = new float[G * 2];
            for (int i = 0; i < G; i++) { long tt = t + i; if (tt < n) { o[2 * i] = voz[(int) (2 * tt)]; o[2 * i + 1] = voz[(int) (2 * tt + 1)]; } }
            return o;
        }
    }

    static float[] tone(int frames, double hz, double amp, double startS, double endS) {
        float[] o = new float[frames * 2];
        for (int i = 0; i < frames; i++) {
            double t = i / (double) SR; if (t < startS || t >= endS) continue;
            float v = (float) (amp * Math.sin(2 * Math.PI * hz * t));
            o[2 * i] = v; o[2 * i + 1] = v;
        }
        return o;
    }
    /** La frecuencia de un tono por sus pasos por cero (de un tramo estéreo, el canal izquierdo). */
    static double hz(float[] a, int from, int n) {
        int z = 0; for (int i = from + 1; i < from + n; i++) if ((a[2 * (i - 1)] < 0) != (a[2 * i] < 0)) z++;
        return z / 2.0 / (n / (double) SR);
    }

    public static void main(String[] args) throws Exception {
        File dir = java.nio.file.Files.createTempDirectory("karaoke").toFile();
        final int N = SR * 12 + 777;     // (no cae justo en una tanda)
        // la música: un acorde grave; la voz: un tono agudo que entra a los 2 s y sale a los 9 s
        float[] mus = tone(N, 110, 0.3, 0, 99), mus2 = tone(N, 165, 0.2, 0, 99);
        for (int i = 0; i < mus.length; i++) mus[i] += mus2[i];
        float[] voz = tone(N, 880, 0.25, 2, 9);
        float[] mix = new float[N * 2]; for (int i = 0; i < mix.length; i++) mix[i] = mus[i] + voz[i];

        // ---- separar
        File fi = new File(dir, "inst.pcm"), fv = new File(dir, "voz.pcm");
        Sep sp = new Sep(mix, voz);
        final long[] last = { 0 }; final int[] calls = { 0 }; final boolean[] grows = { true };
        NovaKaraoke.Hecho h = NovaKaraoke.separa(new Dec(mix, SR, 2), sp, fi, fv, (hechas, total) -> {
            calls[0]++; if (hechas <= last[0]) grows[0] = false;
            // (lo que dice que está hecho ya está en el archivo)
            if (fi.length() < hechas * 4 || fv.length() < hechas * 2) grows[0] = false;
            last[0] = hechas; return true;
        });
        check("separa la canción entera: tantas tramas como tiene", h.frames == N && fi.length() == (long) N * 4 && fv.length() == (long) N * 2, h.frames + " de " + N + " · " + h.tandas + " tandas");
        check("al separador le llega cada tanda con su contexto a cada lado (y silencio fuera de la canción)", sp.worst < 1e-6, "diferencia " + sp.worst);
        check("va avisando según escribe, y lo avisado ya está en el archivo", calls[0] == h.tandas && grows[0], calls[0] + " avisos");

        // ---- la música sin la voz y la voz, en su sitio
        NovaKaraoke.Fuente fu = new NovaKaraoke.Fuente(fi, fv, () -> h.frames);
        fu.acabada(); fu.setGuia(0f);
        float[] out = new float[N * 2]; int got = 0; float[] buf = new float[4096];
        while (true) { int k = fu.read(buf, 2048); if (k < 0) break; if (k == 0) break; System.arraycopy(buf, 0, out, got * 2, k * 2); got += k; }
        double err = 0; for (int i = 0; i < N * 2; i++) err = Math.max(err, Math.abs(out[i] - mus[i]));
        check("sin voz guía suena la música sin la voz (igual que la de verdad, salvo los 16 bits)", got == N && err < 2e-4, got + " tramas · diferencia " + f(err));
        fu.seek(5.0); fu.setGuia(1f);
        // (la voz guía entra suave: se deja pasar un poco y luego se mira)
        for (int i = 0; i < 4; i++) fu.read(buf, 2048);
        double at = fu.seg(); int i0 = (int) Math.round(at * SR);
        int k = fu.read(buf, 2048);
        double e2 = 0; for (int i = 0; i < k * 2; i++) e2 = Math.max(e2, Math.abs(buf[i] - (mus[2 * i0 + i] + voz[2 * i0 + i])));
        check("con toda la voz guía, suena como la canción (y al saltar, desde donde se pide)", Math.abs(at - (5.0 + 4 * 1024.0 / SR)) < 1e-6 && e2 < 3e-4, "en " + f(at) + " s · diferencia " + f(e2));

        // ---- el tono
        fu.seek(0); fu.setGuia(0f);
        float[] p0 = new float[SR * 3 * 2]; int n0 = 0;
        fu.setTono(0);
        while (n0 < SR * 3) { int q = fu.read(buf, 2048); if (q <= 0) break; System.arraycopy(buf, 0, p0, n0 * 2, Math.min(q, SR * 3 - n0) * 2); n0 += Math.min(q, SR * 3 - n0); }
        fu.seek(0); fu.setTono(2);
        int n2 = 0, guard = 0;
        while (n2 < SR * 3 && guard++ < 10000) { int q = fu.read(buf, 2048); if (q < 0) break; n2 += q; }
        double used = fu.seg();      // (lo leído de los archivos para dar 3 s: el ritmo es el mismo si es ~3 s)
        check("dos semitonos arriba, el ritmo no cambia: 3 s del karaoke son unos 3 s de la canción", Math.abs(used - n2 / (double) SR) < 0.15, f(used) + " s leídos para " + f(n2 / (double) SR) + " s");
        fu.seek(0); fu.setTono(-3);
        int n3 = 0; guard = 0; while (n3 < SR * 3 && guard++ < 10000) { int q = fu.read(buf, 2048); if (q < 0) break; n3 += q; }
        check("tres semitonos abajo también va a su ritmo", Math.abs(fu.seg() - n3 / (double) SR) < 0.15, f(fu.seg()) + " s leídos para " + f(n3 / (double) SR) + " s");
        fu.setTono(9);
        check("el tono no pasa de 3 semitonos", fu.tono() == 3, "" + fu.tono());
        fu.close();

        // ---- esperar a Nova
        final long[] listo = { SR * 2 };
        NovaKaraoke.Fuente fw = new NovaKaraoke.Fuente(fi, fv, () -> listo[0]);
        int a1 = 0; while (true) { int q = fw.read(buf, 2048); if (q <= 0) { a1 = q; break; } }
        double s1 = fw.seg();
        listo[0] = N; int a2 = fw.read(buf, 2048);
        check("si la canción alcanza a Nova, espera (no se inventa nada) y sigue cuando hay más", a1 == 0 && Math.abs(s1 - 2.0) < 1e-6 && a2 > 0, "espera en " + f(s1) + " s · luego " + a2 + " tramas");
        while (fw.read(buf, 2048) > 0) { }
        int a3 = fw.read(buf, 2048); fw.acabada(); int a4 = fw.read(buf, 2048);
        check("al final: espera mientras separa, y acaba (−1) cuando ya está toda", a3 == 0 && a4 == -1, a3 + " · " + a4);
        fw.close();

        // ---- otra canción: en mono y a 48 kHz (se pasa a 44,1 kHz y estéreo)
        int M = 48000 * 5; float[] mono = new float[M];
        for (int i = 0; i < M; i++) mono[i] = (float) (0.3 * Math.sin(2 * Math.PI * 220 * i / 48000.0));
        final int[] tandas = { 0 };
        NovaRemix.Separator cero = new NovaRemix.Separator() {
            public int ctx() { return 800; } public int block() { return 2500; }
            public float[] vocals(float[] in) { tandas[0]++; return new float[2500 * 2]; }
        };
        File gi = new File(dir, "i2.pcm"), gv = new File(dir, "v2.pcm");
        NovaKaraoke.Hecho h2b = NovaKaraoke.separa(new Dec(mono, 48000, 1), cero, gi, gv, null);
        NovaKaraoke.Fuente f2 = new NovaKaraoke.Fuente(gi, gv, () -> h2b.frames); f2.acabada();
        float[] o2 = new float[(int) h2b.frames * 2]; int g2 = 0; while (true) { int q = f2.read(buf, 2048); if (q <= 0) break; System.arraycopy(buf, 0, o2, g2 * 2, q * 2); g2 += q; }
        double hz2 = hz(o2, SR / 2, SR * 3);
        check("una en mono a 48 kHz: sale a 44,1 kHz, en estéreo y en su tono", Math.abs(h2b.frames - SR * 5) < 200 && Math.abs(hz2 - 220) < 3 && o2[2 * SR] == o2[2 * SR + 1], h2b.frames + " tramas · " + f(hz2) + " Hz");
        for (int st : new int[] { 2, -3 }) {
            f2.seek(0); f2.setTono(st);
            float[] pp = new float[SR * 3 * 2]; int np = 0, gg = 0;
            while (np < SR * 3 && gg++ < 10000) { int q = f2.read(buf, 2048); if (q < 0) break; int c = Math.min(q, SR * 3 - np); System.arraycopy(buf, 0, pp, np * 2, c * 2); np += c; }
            double hp = hz(pp, SR / 2, SR * 2), want = 220 * Math.pow(2, st / 12.0);
            check((st > 0 ? "dos semitonos arriba" : "tres semitonos abajo") + ": el tono sube o baja lo justo", Math.abs(hp - want) / want < 0.02, f(hp) + " Hz (" + f(want) + ")");
        }
        // 8.4 beta 14 · el modo práctica: más lenta (90, 80 y 70 %) en el mismo tono, y también con el tono cambiado
        for (double[] vt : new double[][] { { 0.9, 0 }, { 0.8, 0 }, { 0.7, 0 }, { 0.7, 3 }, { 0.8, -3 } }) {
            double vel = vt[0]; int st = (int) vt[1];
            f2.seek(0); f2.setTono(st); f2.setVelocidad(vel);
            float[] pp = new float[SR * 3 * 2]; int np = 0, gg = 0;
            while (np < SR * 3 && gg++ < 10000) { int q = f2.read(buf, 2048); if (q < 0) break; int c = Math.min(q, SR * 3 - np); System.arraycopy(buf, 0, pp, np * 2, c * 2); np += c; }
            double hp = hz(pp, SR / 2, SR * 2), want = 220 * Math.pow(2, st / 12.0), leido = f2.seg();
            check(String.format(java.util.Locale.US, "práctica al %.0f %%%s: 3 s de karaoke son %.1f s de la canción, en su tono", vel * 100, st == 0 ? "" : " y " + (st > 0 ? "+" : "") + st + " semitonos", 3 * vel),
                Math.abs(hp - want) / want < 0.02 && Math.abs(leido - 3 * vel) < 0.15, f(leido) + " s leídos · " + f(hp) + " Hz (" + f(want) + ")");
        }
        f2.setVelocidad(1); f2.setTono(0);
        f2.close();

        // ---- parar a medias
        boolean parado = false;
        try { NovaKaraoke.separa(new Dec(mix, SR, 2), new Sep(mix, voz), new File(dir, "a.pcm"), new File(dir, "b.pcm"), (hh, tt) -> hh < SR * 3); }
        catch (InterruptedException e) { parado = true; }
        check("se puede parar a medias (al cerrar el karaoke)", parado, "");

        // ---- cuándo se puede empezar a cantar
        double e1 = NovaKaraoke.puedeEmpezar(200, 0, 2), e2b = NovaKaraoke.puedeEmpezar(200, 0, 0.5);
        check("cuándo empezar: si Nova separa más rápido de lo que suena, a los 10 s; si va a la mitad, con más de media canción", e1 == 10 && Math.abs(e2b - 110) < 1e-9, f(e1) + " · " + f(e2b));

        for (File x : dir.listFiles()) x.delete(); dir.delete();
        System.out.println();
        System.out.println(bad == 0 ? "TODO BIEN (" + ok + ")" : "FALLAN " + bad + " de " + (ok + bad));
        if (bad > 0) System.exit(1);
    }
}
