package __PACKAGE__;

import java.util.ArrayList;
import java.util.List;

/**
 * NOVA Voice Studio · fase B: la firma de sonido de Nova. Su sintonía (unos 3 s), la cortinilla del modo radio (más corta)
 * y el cierre de los remix, hechos con su propio sintetizador (NovaSynth), sin sonidos de nadie más. Las tres llevan el
 * mismo motivo de 4 notas (la raíz, la quinta, la octava y la novena: sube y se queda abierto), así que se reconocen, y van
 * en el tono que toque (el de la canción, en los remix). La voz de Nova (estilo Signature) va encima, y la música baja un
 * poco mientras habla. Java puro: se prueba en el ordenador.
 */
final class NovaFirma {
    static final int SR = NovaSynth.SR;
    /** La semilla de Nova: con la misma, la sintonía sale siempre igual (es su firma). */
    static final long SEMILLA = 2026;
    /** El tono de Nova cuando no hay canción que mande (la menor). */
    static final int TONO = 21;
    /** El motivo (semitonos sobre la raíz). */
    static final int[] MOTIVO = { 0, 7, 12, 14 };
    static final String SINTONIA = "sintonia", CORTINILLA = "cortinilla", CIERRE = "cierre";

    /** Un golpe (s) entre 0,36 y 0,62: la sintonía va al ritmo del remix, pero ni muy deprisa ni muy despacio. */
    static double golpe(double beat) { return Math.max(0.36, Math.min(0.62, beat > 0 ? beat : 0.45)); }
    private static int tono(int k) { return k < 0 ? TONO : k; }
    /** La raíz del motivo (midi, de Mi 4 a Re# 5). */
    static int raiz(int k) { return NovaSynth.raiz(tono(k), 64); }

    /** Lo que toca: «sintonia», «cortinilla» o «cierre». */
    static float[] toca(String tipo, int k, double beat, long seed) {
        if (CORTINILLA.equals(tipo)) return cortinilla(k, beat, seed);
        if (CIERRE.equals(tipo)) return cierre(k, beat, seed);
        return sintonia(k, beat, seed);
    }

    /** La sintonía: el motivo en corcheas, la última nota larga, su colchón, un grave al llegar arriba y un brillo. */
    static float[] sintonia(int k, double beat, long seed) {
        double b = golpe(beat);
        int r = raiz(k);
        double cuerpo = 3.5 * b;
        float[] out = lienzo(cuerpo + 1.4);
        motivo(out, new int[] { r, r + 7, r + 12, r + 14 }, new double[] { 0, 0.5 * b, b, 1.5 * b }, 0.45 * b, 1.9 * b, seed);
        colchon(out, k, 0, cuerpo, 0.55, seed + 11);
        NovaSynth.suma(out, NovaSynth.bombo(46, seed + 21), at(1.5 * b), 0.42);
        brillo(out, k, b, 1.5 * b, 1.6 * b, true, seed + 31);
        return acaba(out, 0.3, 0.72);
    }

    /** La cortinilla del modo radio: una subida corta que llega a las dos notas de arriba del motivo. */
    static float[] cortinilla(int k, double beat, long seed) {
        double b = golpe(beat);
        int r = raiz(k);
        float[] out = lienzo(3.0 * b + 1.1);
        float[] sub = NovaSynth.subida(b, NovaSynth.hz(r - 12), false, seed + 5);
        NovaSynth.suma(out, sub, 0, 0.32);
        motivo(out, new int[] { r + 12, r + 14 }, new double[] { b, 1.5 * b }, 0.45 * b, 1.3 * b, seed);
        colchon(out, k, b, 2.0 * b, 0.45, seed + 11);
        NovaSynth.suma(out, NovaSynth.bombo(46, seed + 21), at(1.5 * b), 0.36);
        return acaba(out, 0.26, 0.7);
    }

    /** El cierre de los remix: el motivo al revés, bajando hasta la raíz (se resuelve), con el acorde y un grave al final. */
    static float[] cierre(int k, double beat, long seed) {
        double b = golpe(beat);
        int r = raiz(k);
        double cuerpo = 4.0 * b;
        float[] out = lienzo(cuerpo + 1.8);
        motivo(out, new int[] { r + 14, r + 12, r + 7, r }, new double[] { 0, 0.5 * b, b, 1.5 * b }, 0.45 * b, 2.4 * b, seed);
        colchon(out, k, 0.5 * b, cuerpo - 0.5 * b, 0.6, seed + 11);
        NovaSynth.suma(out, NovaSynth.bombo(42, seed + 21), at(1.5 * b), 0.45);
        brillo(out, k, b, 1.5 * b, 2.0 * b, false, seed + 31);
        return acaba(out, 0.36, 0.78);
    }

    /** Dónde entra la voz de Nova en cada una (s): «NOVA» en la nota larga de arriba; «Remixed by…», casi al empezar. */
    static double vozEn(String tipo, double beat) {
        double b = golpe(beat);
        return CIERRE.equals(tipo) ? 0.18 : 1.5 * b;
    }

    // ---------------------------------------------------------------- por dentro
    private static float[] lienzo(double s) { return new float[(int) Math.ceil(s * SR) * 2]; }
    private static int at(double s) { return (int) Math.round(s * SR); }

    /** La campana de Nova: FM que suena como un cristal, con un poco de cuerpo de sierra debajo. */
    static NovaSynth.Patch campana() {
        NovaSynth.Patch p = new NovaSynth.Patch();
        p.osc = NovaSynth.FM; p.fmRatio = 3.5f; p.fmIndice = 2.2f; p.fmCae = 0.85f; p.voces = 3; p.desafina = 0.1f; p.abre = 0.7f;
        p.corte = 5200; p.reso = 0.6f; p.a = 0.002f; p.d = 0.5f; p.s = 0.3f; p.r = 0.7f;
        p.fa = 0.001f; p.fd = 0.25f; p.fs = 0.1f; p.fr = 0.3f; p.vol = 0.5f;
        return p;
    }
    private static NovaSynth.Patch cuerpoPatch() {
        NovaSynth.Patch p = new NovaSynth.Patch();
        p.osc = NovaSynth.SIERRA; p.voces = 3; p.desafina = 0.12f; p.abre = 0.6f;
        p.corte = 900; p.envF = 1.4f; p.fa = 0.002f; p.fd = 0.2f; p.fs = 0f; p.fr = 0.2f; p.reso = 0.9f;
        p.a = 0.004f; p.d = 0.3f; p.s = 0.4f; p.r = 0.35f; p.vol = 0.35f;
        return p;
    }
    /** Las notas del motivo, cada una en su sitio; la última, larga. */
    private static void motivo(float[] out, int[] notas, double[] cuando, double corta, double larga, long seed) {
        NovaSynth.Patch c = campana(), q = cuerpoPatch();
        for (int i = 0; i < notas.length; i++) {
            double g = i == notas.length - 1 ? larga : corta;
            double hz = NovaSynth.hz(notas[i]);
            NovaSynth.suma(out, NovaSynth.nota(c, hz, hz, g, seed + 101L * i), at(cuando[i]), 0.8);
            NovaSynth.suma(out, NovaSynth.nota(q, hz / 2, hz / 2, g, seed + 101L * i + 7), at(cuando[i]), 0.3);
        }
    }
    /** El colchón: el acorde del tono con la novena, entrando despacio. */
    private static void colchon(float[] out, int k, double desde, double dur, double g, long seed) {
        int[] a = NovaSynth.acorde(tono(k), 52);
        int[] n = { a[0], a[1], a[2], a[0] + 14 };
        NovaSynth.suma(out, NovaSynth.colchon(n, dur, seed), at(desde), g);
    }
    /** El brillo: un arpegio de campanitas muy agudo y flojo, subiendo (o bajando, en el cierre). */
    private static void brillo(float[] out, int k, double b, double desde, double dur, boolean sube, long seed) {
        NovaSynth.Patch p = NovaSynth.patchArpegio(true);
        p.vol = 0.3f;
        int[] a = NovaSynth.acorde(tono(k), 88);
        float[] x = NovaSynth.arpegio(p, a, b / 4, 0.55, sube ? NovaSynth.ARP_SUBE : NovaSynth.ARP_BAJA, 2, dur, seed);
        NovaSynth.suma(out, x, at(desde), 0.16);
    }
    /** La placa (su sala), al nivel de trabajo (−21 dB RMS) y con el limitador (techo −1 dB). */
    private static float[] acaba(float[] out, double sala, double tamano) {
        int n = out.length / 2;
        List<NovaFx.Spec> fx = new ArrayList<>();
        fx.add(new NovaFx.Spec("paso_alto").p("frec", 45).p("reso", 0.1f));
        fx.add(new NovaFx.Spec("placa").p("tamano", (float) tamano).p("oscuro", 0.4f).p("antes", 12).m((float) sala));
        corre(fx, out, n);
        double rms = NovaVozStudio.rmsActivo(out, n);
        if (rms > 0) { float g = (float) (Math.pow(10, -21 / 20.0) / rms); for (int i = 0; i < out.length; i++) out[i] *= g; }
        // (el final, apagándose)
        int f = Math.min(n, SR / 5);
        for (int i = 0; i < f; i++) { float u = i / (float) f; out[2 * (n - 1 - i)] *= u; out[2 * (n - 1 - i) + 1] *= u; }
        return NovaVozStudio.limita(out, n, -1.0);
    }
    private static void corre(List<NovaFx.Spec> specs, float[] b, int n) {
        NovaFx.Cadena c = NovaFx.cadena(specs, 0.5, 0, null);
        for (int off = 0; off < n; off += 4096) c.run(b, off, Math.min(4096, n - off), off);
    }

    // ---------------------------------------------------------------- con la voz encima
    /**
     * La voz (estéreo, 44,1 kHz) encima de la música (estéreo, 44,1 kHz) desde at s; la música baja bajaDb mientras habla.
     * Sale con el limitador (techo −1 dB) y dura lo que la más larga de las dos.
     */
    static float[] conVoz(float[] musica, float[] voz, double at, double bajaDb) {
        int m = musica.length / 2, v = voz == null ? 0 : voz.length / 2, a = Math.max(0, (int) Math.round(at * SR));
        int n = Math.max(m, a + v);
        float[] out = new float[n * 2];
        System.arraycopy(musica, 0, out, 0, m * 2);
        if (v == 0) return NovaVozStudio.limita(out, n, -1.0);
        double vpk = 1e-9; for (float x : voz) vpk = Math.max(vpk, Math.abs(x));
        double sube = 1 - Math.exp(-1 / (0.012 * SR)), suelta = 1 - Math.exp(-1 / (0.28 * SR));
        double baja = 1 - Math.pow(10, -bajaDb / 20), env = 0;
        // (la música empieza a bajar un poco antes de que hable: se mira 30 ms por delante)
        int ade = (int) (0.03 * SR);
        for (int i = 0; i < n; i++) {
            int j = i - a + ade;
            double s = j >= 0 && j < v ? Math.max(Math.abs(voz[2 * j]), Math.abs(voz[2 * j + 1])) / vpk : 0;
            env += (s > env ? sube : suelta) * (s - env);
            double g = 1 - baja * Math.min(1, env * 4);
            out[2 * i] *= (float) g; out[2 * i + 1] *= (float) g;
            int k = i - a;
            if (k >= 0 && k < v) { out[2 * i] += voz[2 * k]; out[2 * i + 1] += voz[2 * k + 1]; }
        }
        return NovaVozStudio.limita(out, n, -1.0);
    }

    /** Hasta dónde suena de verdad (tramas): lo último que pasa de −26 dB del pico. La cola de la sala va después. */
    static int cuerpo(float[] st) {
        int n = st.length / 2; double pk = 0;
        for (float x : st) pk = Math.max(pk, Math.abs(x));
        double th = pk * 0.05;
        for (int i = n - 1; i >= 0; i--) if (Math.abs(st[2 * i]) > th || Math.abs(st[2 * i + 1]) > th) return i + 1;
        return 0;
    }
}
