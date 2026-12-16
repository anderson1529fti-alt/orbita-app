package __PACKAGE__;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.util.Locale;

/**
 * 8.4 beta 6 · El mashup: la voz de una canción encima de la música de otra.
 *
 * Las dos se separan antes con el separador del karaoke (NovaKaraoke.separa: la música en estéreo y la voz en mono, en
 * 16 bits a 44,1 kHz; las que ya cantaste en karaoke, al momento). La música suena entera y a su ritmo. La voz se pone a
 * su ritmo y, si hace falta, en su tono (como mucho tres semitonos: leída más deprisa sube de tono, y el estirador la
 * devuelve a su sitio, como en el karaoke), y entra en el mismo compás en que empezaba a cantar la de la música (la
 * primera frase de una sobre la primera frase de la otra). Si la voz acaba mucho antes que la música, vuelve la voz de la
 * música en su frase siguiente. La voz, sin graves (lo que se cuela del bajo) y a la fuerza que tenía en su canción frente
 * a su música; la música baja un poco cuando canta, para que se entienda.
 *
 * Sin nada de Android: se prueba en el ordenador (pruebas/mezcla/mashup.sh).
 */
public final class NovaMashup {
    static final int SR = 44100;
    /** El ritmo de la voz, como mucho un 15 % más rápido o más lento (más, y se nota el estirado). */
    static final double RITMO_MAX = 0.15;
    static final int TONO_MAX = 3;

    private NovaMashup() { }

    /** Cómo se hace: lo que Nova decide antes de empezar (y para contarlo). */
    public static final class Plan {
        public NovaRemix.Song voz, mus;
        public double rate = 1;        // la voz, tantas veces más deprisa (para ir al ritmo de la música)
        public int semis;              // la voz, tantos semitonos más aguda (−3…3)
        public double kc = 0.5;        // cómo casan los tonos así (de 0 a 1)
        public int ka, kb;             // el compás en que empieza a cantar: el de la voz (en su canción) y el de la música
        public double a0, b0;          // y dónde están (s)
        public double aFrom, aTo;      // de dónde a dónde se lee la voz (s de su canción)
        public double vozFin;          // dónde acaba la voz en el mashup (s)
        public double vuelve = -1;     // desde dónde vuelve la voz de la música (s del mashup); -1 nunca
        public double dur;             // lo que dura (s): la música entera
        public float gVoz = 1;         // la fuerza de la voz
        public int nivel;              // 2 encaja muy bien · 1 encaja · 0 difícil
        public String porque = "";

        public String json() {
            return String.format(Locale.US, "{\"voz\":\"%s\",\"musica\":\"%s\",\"rate\":%.4f,\"semis\":%d,\"kc\":%.2f,\"ka\":%d,\"kb\":%d,\"a0\":%.2f,\"b0\":%.2f,\"aFrom\":%.2f,\"aTo\":%.2f,\"vozFin\":%.2f,\"vuelve\":%.2f,\"dur\":%.2f,\"gVoz\":%.2f,\"nivel\":%d,\"porque\":\"%s\"}",
                esc(voz.title), esc(mus.title), rate, semis, kc, ka, kb, a0, b0, aFrom, aTo, vozFin, vuelve, dur, gVoz, nivel, esc(porque));
        }
        /** Lo que hace, en palabras: «la voz de A, un 4 % más rápida y un semitono más aguda, sobre la música de B». */
        public String texto() {
            StringBuilder b = new StringBuilder("La voz de «").append(voz.title.trim()).append("»");
            int pc = (int) Math.round((rate - 1) * 100);
            if (pc != 0) b.append(", un ").append(Math.abs(pc)).append(pc > 0 ? " % más rápida" : " % más lenta");
            if (semis != 0) b.append(pc != 0 ? " y " : ", ").append(Math.abs(semis)).append(Math.abs(semis) == 1 ? " semitono" : " semitonos").append(semis > 0 ? " más aguda" : " más grave");
            b.append(", sobre la música de «").append(mus.title.trim()).append("»");
            int s = (int) Math.round(b0);
            b.append(String.format(Locale.US, ". Entra en el %d:%02d", s / 60, s % 60));
            if (vuelve >= 0) { int v = (int) Math.round(vuelve); b.append(String.format(Locale.US, " y, cuando acaba, vuelve su voz (%d:%02d)", v / 60, v % 60)); }
            return b.append('.').toString();
        }
    }

    static String esc(String s) { return s == null ? "" : s.replace("\\", "\\\\").replace("\"", "\\\""); }

    // ---------------------------------------------------------------- encajar
    /** El ritmo de b frente al de a, en su octava (si una va a la mitad o al doble, cuenta así). */
    public static double ratio(double bpmA, double bpmB) {
        if (bpmA <= 0 || bpmB <= 0) return 0;
        double r = bpmB / bpmA;
        while (r > 1.45) r /= 2;
        while (r < 0.69) r *= 2;
        return r;
    }
    /** El mejor tono para la voz (semitonos, −3…3) sobre la música, con su ritmo r: el que más casa, cambiando lo menos. */
    public static int mejorTono(int kVoz, int kMus, double r) {
        if (kVoz < 0 || kMus < 0) return 0;
        int best = 0; double bv = -9;
        for (int s = -TONO_MAX; s <= TONO_MAX; s++) {
            double pf = Math.pow(2, s / 12.0), st = r / pf;
            if (st < 0.8 || st > 1.25) continue;   // (lo que puede el estirador)
            double v = NovaRemix.keyCompat(NovaRemix.shiftKey(kVoz, s), kMus) - 0.06 * Math.abs(s);
            if (v > bv + 1e-9) { bv = v; best = s; }
        }
        return best;
    }
    /** Si casan: 2 muy bien · 1 encaja · 0 difícil (ritmos muy distintos o tonos que no casan ni cambiándolos). */
    public static int nivel(double r, double kc) {
        if (r <= 0) return 0;
        double d = Math.abs(Math.log(r));
        if (d > Math.log(1 + RITMO_MAX)) return 0;
        if (d <= Math.log(1.06) && kc >= 0.85) return 2;
        return kc >= 0.5 ? 1 : 0;
    }

    // ---------------------------------------------------------------- planear
    /** Donde empieza a cantar (s): el primer momento con voz durante 2 s seguidos (más o menos); -1 si no canta. */
    static double primeraVoz(NovaRemix.Song s) {
        if (s.vt == null) return -1;
        float[] v = s.vt; int w = (int) Math.round(2 / NovaEscucha.PASO);
        for (int i = 0; i + w <= v.length; i++) {
            if (v[i] < 0.5f) continue;
            double m = 0; for (int k = i; k < i + w; k++) m += v[k];
            if (m >= 0.6 * w) return i * NovaEscucha.PASO;
        }
        return -1;
    }
    /** Donde deja de cantar del todo (s); -1 si no canta. */
    static double ultimaVoz(NovaRemix.Song s) {
        if (s.vt == null) return -1;
        for (int i = s.vt.length - 1; i >= 0; i--) if (s.vt[i] >= 0.5f) return (i + 1) * NovaEscucha.PASO;
        return -1;
    }
    /** El compás de s en que empieza a cantar quien entra en t: el que empieza antes de t (o un poco después: si entra justo antes del «uno»). */
    static int compasDe(NovaRemix.Song s, double t) {
        int n = s.bars(); if (n <= 0) return 0;
        double bar = n > 1 ? (s.barT[n] - s.barT[0]) / n : 2;
        int k = 0;
        for (int j = 0; j < n; j++) if (s.barT[j] <= t + 0.3 * bar) k = j;
        return k;
    }
    /** Dónde está el compás k de s, con compases de per s: la media de los de alrededor (de k−8 a k+16) llevados a k. */
    static double ancla(NovaRemix.Song s, int k, double per) {
        int n = s.bars(); if (n <= 1) return s.tBar(k);
        double acc = 0; int m = 0;
        for (int j = Math.max(0, k - 8); j <= Math.min(n - 1, k + 16); j++) { acc += s.barT[j] - (j - k) * per; m++; }
        double a = m > 0 ? acc / m : s.tBar(k);
        return Math.abs(a - s.tBar(k)) < 0.25 * per ? a : s.tBar(k);
    }
    /** Lo que dura un compás de s de media entre los compases k0 y k1. */
    static double barLen(NovaRemix.Song s, int k0, int k1) {
        int n = s.bars(); if (n <= 1) return 60 * 4 / Math.max(40, s.bpm);
        k0 = Math.max(0, Math.min(n - 1, k0)); k1 = Math.max(k0 + 1, Math.min(n, k1));
        return (s.tBar(k1) - s.tBar(k0)) / (k1 - k0);
    }

    /**
     * El plan: la voz de [voz] sobre la música de [mus]. vozRmsA y musRmsA, la fuerza de la voz y de la música de la canción
     * de la voz (de su separación); musRmsB, la de la música de la otra (0 si no se sabe: entonces la voz va tal cual).
     */
    public static Plan planea(NovaRemix.Song voz, NovaRemix.Song mus, double vozRmsA, double musRmsA, double musRmsB) {
        return planea(voz, mus, vozRmsA, musRmsA, musRmsB, -1, -1);
    }
    /** Con lo que dura de verdad un compás de cada una (periodo(), de su música separada; ≤ 0 si no se sabe). */
    public static Plan planea(NovaRemix.Song voz, NovaRemix.Song mus, double vozRmsA, double musRmsA, double musRmsB, double perA, double perB) {
        return planea(voz, mus, vozRmsA, musRmsA, musRmsB, perA, perB, null, null);
    }
    /** Y con los golpes de cada música (golpes(); null si no se tienen): el compás de entrada, justo en su golpe (fase()). */
    public static Plan planea(NovaRemix.Song voz, NovaRemix.Song mus, double vozRmsA, double musRmsA, double musRmsB, double perA, double perB, Golpes onA, Golpes onB) {
        Plan p = new Plan(); p.voz = voz; p.mus = mus;
        p.dur = mus.dur;
        // dónde empieza a cantar cada una (la música: si no canta, en su primera parte fuerte, o tras 8 compases)
        double tvA = primeraVoz(voz);
        if (tvA < 0) tvA = voz.barT.length > 1 ? voz.barT[Math.min(voz.bars() - 1, 8)] : 0;
        double tvB = primeraVoz(mus);
        if (tvB < 0) { double g = mus.gancho(); tvB = g >= 0 ? g : mus.barT.length > 1 ? mus.barT[Math.min(mus.bars() - 1, 8)] : 0; }
        p.ka = compasDe(voz, tvA); p.kb = compasDe(mus, tvB);
        p.a0 = voz.tBar(p.ka); p.b0 = mus.tBar(p.kb);
        // el ritmo: lo que dura un compás de cada una donde canta la voz (sus golpes de verdad, no la media de la canción)
        double fin = ultimaVoz(voz); if (fin < 0) fin = voz.dur;
        int kEnd = Math.max(p.ka + 4, compasDe(voz, fin));
        double barA = perA > 0 ? perA : barLen(voz, p.ka, kEnd), barB = perB > 0 ? perB : barLen(mus, p.kb, mus.bars());
        double r = barA / barB;
        // (si una cuenta sus compases a la mitad —su ritmo leído al doble—, el compás de entrada tiene que ser un «uno» de
        // verdad: el que cae con sus frases, no el de en medio)
        if (r < 0.69 && ((p.ka - voz.phase16) % 2 + 2) % 2 == 1) { p.ka = Math.max(0, p.ka - 1); p.a0 = voz.tBar(p.ka); }
        if (r > 1.45 && ((p.kb - mus.phase16) % 2 + 2) % 2 == 1) { p.kb = Math.max(0, p.kb - 1); p.b0 = mus.tBar(p.kb); }
        while (r > 1.45) r /= 2;
        while (r < 0.69) r *= 2;
        p.rate = r;
        // (con el compás afinado, dónde cae de verdad el compás de entrada: la recta de los compases de alrededor, que baila
        // mucho menos que un golpe suelto)
        if (perA > 0) p.a0 = onA != null ? fase(onA, voz.tBar(p.ka), perA) : ancla(voz, p.ka, perA);
        if (perB > 0) p.b0 = onB != null ? fase(onB, mus.tBar(p.kb), perB) : ancla(mus, p.kb, perB);
        p.semis = mejorTono(voz.key, mus.key, r);
        p.kc = voz.key < 0 || mus.key < 0 ? 0.5 : NovaRemix.keyCompat(NovaRemix.shiftKey(voz.key, p.semis), mus.key);
        p.nivel = nivel(r, p.kc);
        // la voz: desde un compás antes (por si entra antes del «uno») hasta medio segundo después de su última palabra
        p.aFrom = Math.max(0, p.a0 - barA);
        p.aTo = Math.min(voz.dur, fin + 0.5);
        p.vozFin = p.b0 + (p.aTo - p.a0) / r;
        // si acaba mucho antes que la música (16 compases o más), vuelve la voz de la música en su frase siguiente
        double bB = barLen(mus, p.kb, mus.bars());
        if (p.vozFin < p.dur - 16 * bB) {
            int k = p.kb; while (mus.tBar(k) < p.vozFin + 0.5 * bB) k += 4;
            if (mus.tBar(k) < p.dur - 8 * bB && (mus.vt == null || mus.canta(mus.tBar(k), p.dur) > 0.15)) p.vuelve = mus.tBar(k);
        }
        // la fuerza de la voz: la que tenía frente a su música, ahora frente a esta
        if (vozRmsA > 1e-5 && musRmsA > 1e-5 && musRmsB > 1e-5) p.gVoz = (float) Math.max(0.5, Math.min(2.0, musRmsB / musRmsA));
        int pc = (int) Math.round((r - 1) * 100);
        String ritmo = Math.abs(pc) <= 2 ? "mismo ritmo" : Math.abs(pc) <= 8 ? "ritmo parecido" : Math.abs(Math.log(r)) <= Math.log(1 + RITMO_MAX) ? "la voz, un " + Math.abs(pc) + " % más " + (pc > 0 ? "rápida" : "lenta") : "ritmos muy distintos";
        String tono = voz.key < 0 || mus.key < 0 ? "" : p.semis == 0 ? (p.kc >= 1 ? "mismo tono" : p.kc >= 0.85 ? "tonos vecinos" : p.kc >= 0.5 ? "" : "tonos que chocan")
            : (p.kc >= 0.85 ? "la voz, " + Math.abs(p.semis) + (Math.abs(p.semis) == 1 ? " semitono" : " semitonos") + (p.semis > 0 ? " más aguda" : " más grave") : "tonos que chocan");
        p.porque = tono.isEmpty() ? ritmo : ritmo + " y " + tono;
        return p;
    }

    /**
     * Lo que dura de verdad un compás (s), afinando bar (lo que dicen sus golpes) con la música entera (inst: estéreo, 16
     * bits): sus golpes se repiten cada tantos compases, así que el parecido de la música consigo misma 16 y 32 compases
     * después dice el compás con mucha más precisión que golpe a golpe (los golpes sueltos bailan unos 30 ms). Si la
     * canción no da para tanto o no se parece, bar tal cual. Con su ritmo fijo (como casi toda la música de hoy), la voz
     * ya no se va desviando de la música.
     */
    public static double periodo(File inst, double bar) { return periodo(golpes(inst), bar); }

    static final int HOP = 220;   // (5 ms)
    /** Los golpes de una música, cada 5 ms: cuánto sube su fuerza (todo) y la de sus graves, por debajo de unos 150 Hz
     *  (el bombo y el bajo: los que marcan el golpe igual en casi todas las canciones). */
    public static final class Golpes { public double[] todo, graves; }
    /** Los golpes de la música (inst: estéreo, 16 bits). null si no se lee o es muy corta. */
    public static Golpes golpes(File inst) {
        Golpes g = new Golpes();
        try (RandomAccessFile f = new RandomAccessFile(inst, "r")) {
            long nf = f.length() / 4; int nh = (int) (nf / HOP);
            if (nh < 1000) return null;
            g.todo = new double[nh]; g.graves = new double[nh];
            byte[] b = new byte[HOP * 4 * 64];
            double prev = 0, prevG = 0, lp1 = 0, lp2 = 0, c = 1 - Math.exp(-2 * Math.PI * 150 / SR);
            int h = 0;
            while (h < nh) {
                int blk = Math.min(64, nh - h);
                f.seek((long) h * HOP * 4); f.readFully(b, 0, blk * HOP * 4);
                for (int q = 0; q < blk; q++) {
                    double e = 0, eg = 0;
                    for (int i = 0; i < HOP; i++) {
                        int o = 4 * (q * HOP + i);
                        double v = ((short) ((b[o] & 0xff) | (b[o + 1] << 8)) + (short) ((b[o + 2] & 0xff) | (b[o + 3] << 8))) / 65536.0;
                        e += v * v; lp1 += c * (v - lp1); lp2 += c * (lp1 - lp2); eg += lp2 * lp2;
                    }
                    double lg = Math.log(e / HOP + 1e-9), lgG = Math.log(eg / HOP + 1e-10);
                    g.todo[h + q] = Math.max(0, lg - prev); prev = lg;
                    g.graves[h + q] = Math.max(0, lgG - prevG); prevG = lgG;
                }
                h += blk;
            }
        } catch (IOException e) { return null; }
        return g;
    }
    /** periodo() con los golpes ya leídos (golpes()). */
    public static double periodo(Golpes g, double bar) {
        if (g == null || bar <= 0.5 || bar > 6) return bar;
        final int hop = HOP;
        double[] on = g.todo.clone();
        int nh = on.length;
        double mean = 0; for (double v : on) mean += v; mean /= nh;
        for (int i = 0; i < nh; i++) on[i] -= mean;
        double fps = SR / (double) hop, best = bar; int usados = 0; double suma = 0;
        // (primero con 16 compases, buscando hasta un 1 % alrededor de lo que dicen sus golpes —que se equivocan como mucho
        // un 0,5 %—: los parecidos de un golpe de más o de menos están a un 1,6 % y no entran. Luego, con 32 compases, muy
        // cerca de lo que salió con 16 —un 0,2 %—: ahí un golpe de más o de menos está a un 0,8 % y tampoco entra)
        double ref = bar;
        for (int N : new int[] { 16, 32 }) {
            double L0 = N * ref * fps;
            if (L0 > nh * 0.6) break;
            double w = N == 16 ? 0.010 : 0.002;
            int lo = (int) Math.floor(L0 * (1 - w)), hi = (int) Math.ceil(L0 * (1 + w));
            double[] c = new double[hi - lo + 1]; double cMax = -1e18; int kMax = -1;
            for (int L = lo; L <= hi; L++) {
                double acc = 0; for (int i = 0; i + L < nh; i++) acc += on[i] * on[i + L];
                acc /= (nh - L); c[L - lo] = acc;
                if (acc > cMax) { cMax = acc; kMax = L - lo; }
            }
            if (kMax <= 0 || kMax >= c.length - 1) break;
            double y0 = c[kMax - 1], y1 = c[kMax], y2 = c[kMax + 1], den = y0 - 2 * y1 + y2;
            double off = den < 0 ? 0.5 * (y0 - y2) / den : 0;
            double per = (lo + kMax + off) / fps / N;
            if (Math.abs(per / ref - 1) > w) break;
            ref = per; suma += per; usados++;
        }
        return usados > 0 ? suma / usados : best;
    }

    /**
     * Dónde cae de verdad el «uno» que sus golpes ponen en t (s), con compases de per s (ya afinado con periodo()): la
     * rejilla de sus golpes (cuatro por compás, de 4 compases antes a 16 después) que mejor cae sobre los golpes de sus
     * graves (el bombo y el bajo; en el reguetón, la caja va a contratiempo y engaña), moviéndola hasta casi medio golpe. Lo que dicen sus golpes puede ir unas decenas de ms adelantado o
     * atrasado (y no igual en las dos canciones): así la voz entra justo en su golpe. t tal cual si no está claro.
     */
    public static double fase(Golpes g, double t, double per) {
        if (g == null || per <= 0.5 || per > 6) return t;
        double[] on = g.graves;
        double fps = SR / (double) HOP, beat = per / 4;
        int dMax = (int) Math.floor(0.45 * beat * fps);
        double[] sc = new double[2 * dMax + 1]; int kMax = -1; double cMax = -1, sum = 0;
        for (int d = -dMax; d <= dMax; d++) {
            double acc = 0; int m = 0;
            for (int j = -16; j <= 64; j++) {
                int h = (int) Math.round((t + j * beat) * fps) + d;
                if (h < 0 || h >= on.length) continue;
                acc += on[h]; m++;
            }
            acc = m > 0 ? acc / m : 0; sc[d + dMax] = acc; sum += acc;
            if (acc > cMax) { cMax = acc; kMax = d + dMax; }
        }
        double media = sum / sc.length;
        if (kMax <= 0 || kMax >= sc.length - 1 || cMax < 1.5 * media) return t;
        double y0 = sc[kMax - 1], y1 = sc[kMax], y2 = sc[kMax + 1], den = y0 - 2 * y1 + y2;
        double off = den < 0 ? 0.5 * (y0 - y2) / den : 0;
        return t + (kMax - dMax + off) / fps;
    }

    // ---------------------------------------------------------------- mezclar
    /**
     * Lo que suena: la música de una (inst, estéreo) con la voz de la otra (vozA, mono), según el plan; y la voz de la
     * música (vozB, mono; puede ser null) donde vuelve. Se lee de principio a fin, a trozos (NovaMaster.Fuente).
     */
    public static final class Mezclador implements NovaMaster.Fuente, java.io.Closeable {
        final Plan p;
        final RandomAccessFile fi, fa, fb;
        final long total, nInst, nA, nB;
        long t;                                        // la trama del mashup por la que va
        // la voz: leída desde aFrom, en su tono (remuestreada) y a su ritmo (estirada)
        final NovaAudioEngine.Resampler rs; final NovaAudioEngine.Stretch st;
        final long vozIni, vozFinT, vuelveT;           // en tramas del mashup: dónde empieza la voz, dónde acaba y dónde vuelve la otra
        long aPos;                                     // la trama de la voz (de su canción) por la que va leyendo
        long vozAt;                                    // la trama del mashup en que suena lo primero de vf
        float[] vf = new float[SR * 2]; int vl;        // la voz ya lista para sonar (estéreo)
        boolean vozEof;
        final NovaAudioEngine.Biquad hp = new NovaAudioEngine.Biquad();
        double env;                                    // lo que canta ahora (para bajar un poco la música)
        final double ref;                              // la fuerza de una voz «normal» (para ese bajar)
        final byte[] bi = new byte[2048 * 4], bvA = new byte[1024 * 2], bvB = new byte[2048 * 2];
        final float[] raw = new float[1024 * 2];

        public Mezclador(Plan p, File inst, File vozA, File vozB, double vozRmsA) throws IOException {
            this.p = p;
            fi = new RandomAccessFile(inst, "r"); fa = new RandomAccessFile(vozA, "r"); fb = vozB != null && vozB.isFile() ? new RandomAccessFile(vozB, "r") : null;
            nInst = fi.length() / 4; nA = fa.length() / 2; nB = fb != null ? fb.length() / 2 : 0;
            total = Math.max(1, Math.min(nInst, Math.round(p.dur * SR)));
            double pf = Math.pow(2, p.semis / 12.0);
            rs = new NovaAudioEngine.Resampler((int) Math.round(SR * pf), SR);
            st = new NovaAudioEngine.Stretch(SR); st.setTempo(p.rate / pf);
            vozIni = Math.round((p.b0 - (p.a0 - p.aFrom) / p.rate) * SR);
            vozFinT = Math.round(p.vozFin * SR);
            vuelveT = p.vuelve >= 0 ? Math.round(p.vuelve * SR) : Long.MAX_VALUE;
            aPos = Math.round(p.aFrom * SR); vozAt = vozIni;
            hp.set(NovaAudioEngine.Biquad.HIGHPASS, 120, 0.7, 0, SR);
            ref = Math.max(0.01, (vozRmsA > 1e-5 ? vozRmsA : 0.08) * p.gVoz);
        }
        public long total() { return total; }
        public double progress() { return t / (double) total; }

        /** Pone la voz (estéreo) en vf hasta tener al menos n tramas, o hasta que se acabe. */
        private void llena(int n) throws IOException {
            long fin = Math.min(nA, Math.round(p.aTo * SR));
            int guard = 0;
            while (vl < n && !vozEof && guard++ < 256) {
                int k = (int) Math.min(1024, fin - aPos);
                if (k <= 0) { vozEof = true; break; }
                fa.seek(aPos * 2); fa.readFully(bvA, 0, k * 2);
                for (int i = 0; i < k; i++) { float v = s16(bvA, 2 * i); raw[2 * i] = v; raw[2 * i + 1] = v; }
                aPos += k;
                float[] r = rs.process(raw, k); int rn = rs.outFrames();
                float[] o = st.process(r, rn); int on = st.outFrames();
                if ((vl + on) * 2 > vf.length) vf = java.util.Arrays.copyOf(vf, Math.max((vl + on) * 2, vf.length * 2));
                System.arraycopy(o, 0, vf, vl * 2, on * 2); vl += on;
            }
        }

        @Override public int read(float[] out, int max) throws Exception {
            int k = (int) Math.min(max, Math.min(2048, total - t));
            if (k <= 0) return -1;
            // la música
            long have = Math.max(0, Math.min(k, nInst - t));
            if (have > 0) { fi.seek(t * 4); fi.readFully(bi, 0, (int) have * 4); }
            for (int i = 0; i < k; i++) { out[2 * i] = i < have ? s16(bi, 4 * i) : 0; out[2 * i + 1] = i < have ? s16(bi, 4 * i + 2) : 0; }
            // la voz de la música, donde vuelve (entra en un compás, poco a poco)
            if (fb != null && t + k > vuelveT) {
                long hb = Math.max(0, Math.min(k, nB - t));
                if (hb > 0) { fb.seek(t * 2); fb.readFully(bvB, 0, (int) hb * 2); }
                double rampa = Math.max(1, barLenS() * SR);
                for (int i = 0; i < hb; i++) {
                    long tt = t + i; if (tt < vuelveT) continue;
                    float g = (float) Math.min(1, (tt - vuelveT) / rampa), v = s16(bvB, 2 * i) * g;
                    out[2 * i] += v; out[2 * i + 1] += v;
                }
            }
            // la voz de la otra
            long a = Math.max(t, vozIni), b = Math.min(t + k, vozFinT + Math.round(0.6 * SR));
            final double atk = 1 - Math.exp(-1 / (0.008 * SR)), rel = 1 - Math.exp(-1 / (0.25 * SR));
            final long fadeIn = Math.round(0.03 * SR), fadeOut = Math.round(0.6 * SR);
            if (b > a) {
                // (lo de la voz que cae antes de aquí —si empieza antes del principio del mashup—, fuera)
                long skip = a - vozAt;
                while (skip > 0) {
                    llena((int) Math.min(skip, 8192));
                    int d = (int) Math.min(skip, vl); if (d <= 0) break;
                    System.arraycopy(vf, d * 2, vf, 0, (vl - d) * 2); vl -= d; vozAt += d; skip -= d;
                }
            }
            if (b > a && vozAt == a) {
                int need = (int) (b - a);
                llena(need);
                int m = Math.min(need, vl);
                for (int j = 0; j < m; j++) {
                    long tt = a + j; int i = (int) (tt - t);
                    float l = vf[2 * j], r = vf[2 * j + 1];
                    l = hp.l(l); r = hp.r(r);
                    double g = p.gVoz;
                    if (tt - vozIni < fadeIn) g *= (tt - vozIni) / (double) fadeIn;
                    if (tt > vozFinT) g *= Math.max(0, 1 - (tt - vozFinT) / (double) fadeOut);
                    // (cuando el mashup se acaba, la voz también: en sus dos últimos segundos se va)
                    long rest = total - tt; if (rest < 2L * SR) g *= rest / (2.0 * SR);
                    l *= g; r *= g;
                    double e = Math.abs(l) + Math.abs(r);
                    env += (e > env ? atk : rel) * (e - env);
                    // (la música baja hasta 2 dB mientras canta)
                    float duck = (float) (1 - 0.2 * Math.min(1, env / (2 * ref)));
                    out[2 * i] = out[2 * i] * duck + l; out[2 * i + 1] = out[2 * i + 1] * duck + r;
                }
                System.arraycopy(vf, m * 2, vf, 0, (vl - m) * 2); vl -= m; vozAt += m;
            }
            t += k;
            return k;
        }
        private double barLenS() { return barLen(p.mus, p.kb, p.mus.bars()); }
        @Override public void close() {
            try { fi.close(); } catch (IOException ignored) { }
            try { fa.close(); } catch (IOException ignored) { }
            try { if (fb != null) fb.close(); } catch (IOException ignored) { }
        }
    }

    static float s16(byte[] b, int o) { return (short) ((b[o] & 0xff) | (b[o + 1] << 8)) / 32768f; }
}
