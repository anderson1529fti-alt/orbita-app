package __PACKAGE__;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

/**
 * 9.0 beta 2 · La Mezcla de DJ, unión a unión: por dónde se va cada canción, por dónde entra la siguiente y con cuál de sus ocho
 * trucos. Hasta ahora se elegía una cosa detrás de otra y nadie miraba si alguien estaba cantando: se cortaba a media frase. Aquí
 * se prueban a la vez todas las salidas de una (desde la mitad hasta su final), todas las entradas de la otra (desde su principio
 * hasta que arranca) y todos los trucos, se le pone precio a lo que suena mal y se queda con lo más barato. Suena mal, de más a
 * menos: que canten dos a la vez, dejar a alguien a media palabra (o empezar por la mitad de una), un hueco sin fuerza, no
 * cuadrar con las frases de 8 compases, dos tonos que chocan mucho rato y perderse un trozo de canción. Solo cuentas: el sonido lo
 * pone NovaRemix.Renderer, con lo que se decide aquí ([monta]). Se prueba en pruebas/mezcla/dj.sh.
 */
final class NovaDj {
    private NovaDj() { }

    /**
     * Los trucos. FUNDIDO: la nueva entra debajo y a mitad se cambian los bajos · FILTRO: una se va apagando por arriba mientras la otra
     * asoma por los agudos · ECO: la última palabra se queda en un eco · GOLPE: corte limpio en el «uno» · FRENO: el disco se para ·
     * REBOBINA: el disco sale hacia atrás · RODILLO: un trocito se repite cada vez más deprisa · CORTES: medio compás una, medio la otra.
     */
    static final int FUNDIDO = 0, FILTRO = 1, ECO = 2, GOLPE = 3, FRENO = 4, REBOBINA = 5, RODILLO = 6, CORTES = 7, TRUCOS = 8;
    static final String[] NOMBRE = { "fundido", "filtro", "eco", "golpe", "freno", "rebobina", "rodillo", "cortes" };
    /** Las clases de música, en el orden de Mezcla.Aire. */
    static final int NADA = 0, URBANO = 1, ELECTRO = 2, LATINO = 3, POP = 4, CALMA = 5;
    /** Todo va en cuartos de golpe: 16 por compás. */
    static final int G = 16;

    private static final double NUNCA = -99;
    /** Lo que le gusta cada truco a cada música (se resta de lo que cuesta). */
    private static final double[][] GUSTO = {
        //  fundido filtro   eco  golpe  freno rebobina rodillo cortes
        { 0.45, 0.00, 0.15, 0.00, 0.00, -0.30, -0.10, -0.10 },
        { 0.40, -0.30, 0.15, 0.15, 0.20, 0.20, -0.15, 0.05 },
        { 0.55, 0.35, 0.00, 0.05, -0.35, -1.00, 0.35, 0.05 },
        { 0.55, -0.20, 0.25, 0.05, -0.30, NUNCA, -0.40, -0.30 },
        { 0.50, 0.05, 0.20, 0.05, 0.00, -0.60, 0.00, -0.10 },
        { 0.60, -0.20, 0.10, NUNCA, NUNCA, NUNCA, NUNCA, NUNCA },
    };
    /** Lo que duran los fundidos (compases) y lo que le gusta cada largo a cada música. */
    private static final int[] LARGOS = { 2, 4, 8, 16 };
    private static final double[][] LARGO = { { 0, 0.20, 0.30, 0.10 }, { 0.05, 0.28, 0.30, 0 }, { -0.10, 0.10, 0.32, 0.40 }, { 0, 0.25, 0.30, 0.05 }, { 0, 0.22, 0.32, 0.10 }, { 0.05, 0.25, 0.30, 0.15 } };
    /** Lo que dura cada truco de los de un golpe (cuartos de golpe; de los que hay, el que quepa sin pisar una voz) y lo más que puede esperar callada la que se va. */
    private static final int[][] DURA = { null, null, { 0 }, { 0 }, { 4 }, { 8, 4 }, { 32, 16 }, null };
    private static final int[] CALLA = { 0, 0, G, 4, 4, 4, 0, 0 };

    /** Lo que cuesta un segundo con dos voces a la vez, dejar a alguien a media palabra y empezar a mitad de una. */
    private static final double DOS = 1.4, CORTA = 2.4, MEDIAS = 1.9;
    /** Y hacerlo donde solo se coge aire (con seis décimas callada, ya es que acabó la frase). */
    private static final double JUSTO = 0.4, FRASE = 0.6;
    /** Y un segundo de estribillo que ya no se oye porque se ha ido antes. */
    private static final double CORO = 0.04;
    /** Y un segundo de voz que no se oye, con la voz aparte: de la nueva y de la que se va. */
    private static final double MUDA = 0.28, CALLADA = 0.05;
    /** Si la que se va suena hasta el final del todo, lo que puede esperar la nueva después de su último compás (cuartos de golpe). */
    private static final int[] TARDA = { 0, 4, 8, 12, 16 };

    /** Una unión: la que se va y la nueva coinciden en «sale» (compás de la primera) y «entra» (compás de la segunda, donde ya manda). */
    static final class Union {
        int truco = ECO, sale, entra;
        /** Los compases que suenan las dos (0: ninguno) y por cuál empieza entonces la nueva. */
        int x, ini;
        /** Cuánto antes de «sale» se calla la que se va y cuánto antes de «entra» se oye ya la nueva (la palabra de antes del «uno»); y lo que dura el truco. */
        int calla, toma, dura;
        /** En el eco: cuánto antes de callarse acabó su última palabra (cuartos de golpe): es la que se repite. */
        int palabra;
        /** Mientras suenan las dos, desde que empieza: cuándo cambian los bajos y hasta dónde aguanta la que se va (-1: se va yendo poco a poco). */
        int giro, aguanta = -1;
        /** Y si aguanta, en cuánto se va después (menos, si vuelve a cantar enseguida). */
        int cola = 4;
        /** Si es su final y no se la corta: suena hasta que acaba, con lo que tenga después de su último compás, y la nueva entra encima (o la espera: cuánto, después de ese compás). */
        boolean acaba; int tarda;
        /** Con la voz aparte: cuándo deja de cantar la que se va y cuándo empieza la nueva (-1: como venga). */
        int vozA = -1, vozB = -1;
        /** Por pistas: primero la batería de la nueva, a mitad el bajo y al final lo demás. */
        boolean pistas;
        double coste = 1e9;
    }

    /** Cómo se llama lo que hace en la unión i. */
    static String nombre(NovaRemix.Plan p, int i) { return p.union != null && i < p.union.length && p.union[i] != null ? NOMBRE[p.union[i].truco] : NovaRemix.TNAME[p.trans[i]]; }

    // ================================================================================================ 1 · cada canción
    /** Lo que hace falta de una canción, cuarto de golpe a cuarto de golpe: dónde canta, dónde respira y lo fuerte que está. */
    static final class Mapa {
        final NovaRemix.Song s;
        final int nb;
        /** Los cuartos de golpe que hay antes de su primer compás (hasta un compás). */
        final int ant;
        final boolean sabe;
        /** Lo que suena (s) después de su último compás; de eso, lo que se oye bien y lo que está fuerte. */
        final double tras, trasOye, trasFuerte;
        /** El compás en que se acaba lo fuerte y ya no vuelve (si acaba fuerte, el último): desde ahí, irse en cualquier «uno» suena natural. */
        final int seco;
        private final double[] t, pasa, cum, calma, hondo; private final float[] e; private final boolean[] corte;
        /** Lo fuerte que suena donde va la voz cuando suena fuerte (en medios dB, como s.boca). */
        private final double alto;

        Mapa(NovaRemix.Song s) {
            this.s = s; nb = s.bars(); sabe = s.oye(); alto = alto(s.boca);
            double q = nb > 0 ? (s.barT[1] - s.barT[0]) / G : 1; ant = nb > 0 ? Math.max(0, Math.min(G, (int) Math.floor((s.barT[0] - 0.02) / q))) : 0;
            int n = ant + G * nb + 1; t = new double[n]; pasa = new double[n]; cum = new double[n]; calma = new double[n];
            for (int i = 0; i < n; i++) t[i] = s.tBar((i - ant) / (double) G);
            // (si no se sabe dónde canta, se cuenta con que puede ser en cualquier sitio)
            for (int i = 0; i < n; i++) {
                if (!sabe) { pasa[i] = i == 0 || i == n - 1 ? 0 : 0.25; if (i > 0) cum[i] = cum[i - 1] + 0.5 * (t[i] - t[i - 1]); continue; }
                double m = 1; for (int k = -2; k <= 2; k++) m = Math.min(m, t[i] + 0.05 * k < 0 || t[i] + 0.05 * k > s.dur - 0.1 ? 0 : s.seguro(t[i] + 0.05 * k)); pasa[i] = m * m * (3 - 2 * m);
                if (i > 0) cum[i] = cum[i - 1] + (t[i] - t[i - 1]) * (s.seguro(t[i - 1] * 0.75 + t[i] * 0.25) + s.seguro(t[i - 1] * 0.25 + t[i] * 0.75)) / 2;
            }
            for (int i = 0, j; i < n; i = j + 1) { j = i; if (pasa[i] >= 0.5) continue; while (j + 1 < n && pasa[j + 1] < 0.5) j++; for (int k = i; k <= j; k++) calma[k] = i == 0 || j == n - 1 ? 9 : t[j] - t[i] + q; }
            e = new float[nb]; for (int k = 0; k < nb; k++) e[k] = (float) Math.max(-30, Math.min(3, s.barE[k] - s.loud));
            tras = nb > 0 ? Math.max(0, s.dur - s.barT[nb]) : 0; double o = 0, f = 0;
            if (s.ms != null && s.fps > 0 && nb > 0) for (int i = (int) (s.barT[nb] * s.fps); i < s.ms.length; i++) { double d = 10 * Math.log10(s.ms[i] + 1e-12) - s.loud; if (d > -16) o += 1 / s.fps; if (d > -8) f += 1 / s.fps; }
            trasOye = o; trasFuerte = f;
            // (lo flojo, por dentro de cada compás; entre un golpe y el siguiente siempre baja: eso no cuenta)
            double[] v = new double[n]; hondo = new double[n];
            for (int i = 0; i + 1 < n; i++) {
                int i0 = (int) (t[i] * s.fps), i1 = Math.max(i0 + 1, (int) (t[i + 1] * s.fps)); double p = 0;
                if (s.ms != null && i1 <= s.ms.length) { for (int k = i0; k < i1; k++) p += s.ms[k]; v[i] = 10 * Math.log10(p / (i1 - i0) + 1e-12) - s.loud; } else v[i] = fuerza(Math.max(0, i - ant) / G);
            }
            for (int i = 0; i + 1 < n; i++) { double m = -99; for (int k = Math.max(0, i - 4); k <= Math.min(n - 2, i + 4); k++) m = Math.max(m, v[k]); hondo[i + 1] = hondo[i] + (t[i + 1] - t[i]) * 0.45 * Math.min(3.3, flojo(m)); }
            int z = nb; while (z > 0 && fuerza(z - 1) < -6) z--; seco = z;
            corte = new boolean[nb + 1]; int[] sb = s.secBars(); for (int j = 1; j < sb.length; j++) if (sb[j] >= 0 && sb[j] <= nb) corte[sb[j]] = true;
        }
        private int en(int g) { return Math.max(0, Math.min(t.length - 1, g + ant)); }
        /** Lo fuerte que suena donde va la voz cuando suena fuerte: lo que solo pasa una de cada diez veces (en medios dB, como s.boca). */
        private static int alto(byte[] b) { if (b == null) return 0; int[] c = new int[256]; for (byte x : b) c[x & 255]++; int v = 255, n = 0; while (v > 0 && (n += c[v]) < b.length / 10) v--; return v; }
        /** El momento (s) que cae a x cuartos de golpe, también entre uno y otro. */
        private double momento(double x) { int g = (int) Math.floor(x); return t(g) + (x - g) * (t(g + 1) - t(g)); }
        /**
         * 9.0 beta 4 · Lo que suena su voz justo a los x cuartos: de 0, callada (o entre una palabra y otra), a 1, a plena voz. Con lo que se mide donde va la
         * voz se ve lo corto; si no se ha medido, lo que diga la red.
         */
        double suena(double x) {
            if (s.boca == null || !sabe) return pasa((int) Math.rint(x)); final double q = momento(x); double m = 0; for (int k = -2; k <= 2; k++) m = Math.max(m, s.seguro(q + 0.05 * k)); if (m < 0.2) return 0;
            int v = 255; for (int i = (int) Math.ceil((q - 0.035) / NovaEscucha.BOCA - 0.5); (i + 0.5) * NovaEscucha.BOCA <= q + 0.035; i++) v = Math.min(v, i < 0 || i >= s.boca.length ? 0 : s.boca[i] & 255);
            double r = Math.max(0, Math.min(1, ((v - alto) / 2.0 + 14) / 9)); return r * r * Math.min(1, m / 0.5);
        }
        /** Los segundos que canta de x0 a x1, también entre un cuarto y otro. */
        double canta(double x0, double x1) { return x1 <= x0 ? 0 : hasta(x1) - hasta(x0); }
        private double hasta(double x) { int g = (int) Math.floor(x); return cum[en(g)] + (x - g) * (cum[en(g + 1)] - cum[en(g)]); }
        /** Lo seguro que está de que una voz pasa por ahí sin parar (de 0 a 1; en la duda, poco): cortar ahí es dejarla a media palabra. */
        double pasa(int g) { return pasa[en(g)]; }
        /** Lo que cuesta que se calle en g: poco si ahí acaba una frase, algo más si solo coge aire, y mucho a media palabra. */
        double corta(int g) { return CORTA * pasa(g) + justo(g); }
        /** Y lo que cuesta que empiece a oírse en g. */
        double empieza(int g) { return MEDIAS * pasa(g) + justo(g); }
        private double justo(int g) { return JUSTO * Math.max(0, 1 - calma[en(g)] / FRASE); }
        /** Los segundos que canta de g0 a g1. */
        double canta(int g0, int g1) { return g1 <= g0 ? 0 : cum[en(g1)] - cum[en(g0)]; }
        /** La parte de ese rato que canta (de 0 a 1). */
        double parte(int g0, int g1) { double d = t(g1) - t(g0); return d <= 1e-6 ? 0 : canta(g0, g1) / d; }
        double t(int g) { return t[en(g)]; }
        /** Cuánto antes de g acabó la última palabra (0, si no hay ninguna en los dos golpes de antes). */
        int palabra(int g) { if (sabe) for (int k = 1; k <= 8; k++) if (pasa(g - k) >= 0.5) return k - 1; return 0; }
        /** Lo fuerte del compás k, frente a lo fuerte de la canción (dB). */
        double fuerza(int k) { return k < 0 || k >= nb ? -30 : e[k]; }
        double media(int k0, int k1) { double m = 0; for (int k = k0; k < k1; k++) m += fuerza(k); return m / Math.max(1, k1 - k0); }
        /** Lo que cuesta cambiar de canción en el compás k por no caer donde empiezan sus frases de 8 compases. */
        double frase(int k) { int f = ((k - s.phase8) % 8 + 8) % 8; return f == 0 ? 0 : f == 4 ? 0.25 : f % 2 == 0 ? 0.8 : 1.6; }
        /** Lo que se nota que desde el compás k haya n sin fuerza (los primeros, más). */
        double floja(int k, int n) { double c = 0; for (int j = 0; j < n; j++) c += (j < 4 ? 1 : 0.5) * flojo(fuerza(k + j)); return c; }

        /** Lo mismo entre dos momentos, mirando dentro de cada compás: un final que se va apagando se nota aunque su compás empiece fuerte. */
        double apagada(int g0, int g1) { return g1 <= g0 ? 0 : hondo[en(g1)] - hondo[en(g0)]; }

        /** Lo que cuesta irse en el compás k: su frase, lo que se pierde de ella y si ahí acaba (o no) lo fuerte. */
        double sale(int k) {
            double c = k >= seco ? Math.min(0.3, frase(k)) : frase(k);
            if (k < nb && corte[k]) c -= 0.35;
            c -= 0.08 * Math.max(-4, Math.min(6, media(k - 4, k) - media(k, k + 4)));
            return c + 0.014 * Math.max(0, s.dur - t(G * k)) + 4 * Math.max(0, 0.62 - k / (double) nb) + sinCoro(t(G * k));
        }
        /** Lo que cuesta que se vaya en el segundo x por los estribillos que ya no se oyen; si es a mitad de uno, más. */
        private double sinCoro(double x) {
            double c = 0; if (s.coro != null) for (int i = 0; i + 1 < s.coro.length; i += 2) { double a = s.coro[i] / 10.0, z = s.coro[i + 1] / 10.0; c += CORO * Math.max(0, z - Math.max(a, x)); if (x > a + 2 && x < z - 4) c += 0.5; }
            return c;
        }
        /** Lo que cuesta que mande desde el compás k: su frase y si ahí arranca (lo que se pierde de antes, aparte: [pierde]). */
        double manda(int k) { return k == 0 ? 0 : 0.8 * frase(k) - 0.04 * Math.max(0, Math.min(8, media(k, k + 4) - media(Math.max(0, k - 4), k))); }
        /** Lo que cuesta que no se oiga nada de ella hasta g. */
        double pierde(int g) { return 0.06 * canta(-ant, g) + 0.012 * (t(g) - t(-ant)); }
    }

    // ================================================================================================ 2 · la unión
    /** La clase de música de la unión: si una es tranquila, tranquila; si solo se sabe la de una, la suya; si no, la de la que se va, que es a la que se le hace el truco. */
    static int aire(int a, int b) { return a == CALMA || b == CALMA ? CALMA : a == NADA ? b : a; }

    /** Lo que se sabe de la unión antes de buscarla. */
    static final class Caso {
        /** El primer compás que ya suena de la que se va (no puede irse antes de haber sonado un buen rato). */
        int desde;
        /** Al mismo ritmo; si no, lo lejos que están (el logaritmo de su cociente). */
        boolean junto; double lejos;
        double tono = 1; boolean voces, pistas;
        /** El truco de la unión de antes (no se repite) y las veces que ha salido cada uno. */
        int antes = -1; final int[] veces = new int[TRUCOS];
        /** 0: lo mejor; otro: con sus dados. */
        long semilla;
    }

    /** La mejor unión de a con b: de la mejor con cada truco, la que mejor queda, según lo que le va a esa música (y, si hay dados, lo que salga); los que se notan, nunca dos veces seguidas. */
    static Union piensa(Mapa a, Mapa b, Caso c) {
        final int aire = aire(a.s.aire, b.s.aire); final Random r = c.semilla != 0 ? new Random(c.semilla) : null;
        final Union[] m = todas(a, b, c, aire, r); Union u = null; double v = 1e9;
        for (int t = 0; t < TRUCOS; t++) {
            double dado = r != null ? 0.9 * (r.nextDouble() - 0.5) : 0;
            if (m[t].coste >= 1e8 || (t == c.antes && t != FUNDIDO && t != ECO && t != GOLPE)) continue;
            double w = m[t].coste - GUSTO[aire][t] - dado + (t == c.antes ? 0.25 : 0) + (t == FUNDIDO ? 0 : 0.15 * c.veces[t]);
            if (w < v) { v = w; u = m[t]; }
        }
        if (u == null) { u = new Union(); u.sale = a.nb; }
        if (u.truco == ECO && !u.acaba) u.palabra = a.palabra(G * u.sale - u.calla);
        return u;
    }

    /** La mejor unión con cada truco (sin sitio: su coste, enorme). r: los dados (null: sin ellos). */
    static Union[] todas(Mapa a, Mapa b, Caso c, int aire, Random r) {
        final int lo = Math.min(a.nb, Math.max(c.desde + Math.min(16, Math.max(2, (a.nb - c.desde) / 2)), (a.nb + 1) / 2)), hi = Math.min(32, b.nb / 3);
        final double[] S = new double[a.nb + 1], E = new double[Math.min(b.nb, hi + 16) + 1];
        for (int k = lo; k <= a.nb; k++) S[k] = a.sale(k) + (r != null ? 0.24 * (r.nextDouble() - 0.5) : 0);
        for (int k = 0; k < E.length; k++) E[k] = b.manda(k) + (r != null ? 0.24 * (r.nextDouble() - 0.5) : 0);
        final Union[] m = new Union[TRUCOS]; for (int t = 0; t < TRUCOS; t++) { m[t] = new Union(); m[t].truco = t; }
        final boolean ritmo = a.s.fit && b.s.fit, suelto = !ritmo || (!c.junto && c.lejos > Math.log(NovaRemix.MEZ_RAMPA) && aire == CALMA);
        for (int t = 0; t < TRUCOS; t++) {
            if (GUSTO[aire][t] <= NUNCA) continue;
            if (DURA[t] != null) for (int d : DURA[t]) corte(a, b, c, t, d, lo, hi, S, E, m[t]);
        }
        if (c.junto && c.tono >= 0.85 && GUSTO[aire][CORTES] > NUNCA) cortes(a, b, c, lo, hi, S, E, m[CORTES]);
        for (int j = 0; j < LARGOS.length; j++) {
            int x = LARGOS[j];
            if (suelto ? x > 4 : !c.junto && (c.lejos > Math.log(NovaRemix.MEZ_RAMPA) || x < (c.lejos > Math.log(1.12) ? 8 : 4))) continue;
            juntas(a, b, c, x, suelto, (c.junto ? 0 : 0.1) - LARGO[aire][j], lo, hi, S, E, m[FUNDIDO], x >= 4 && !suelto ? m[FILTRO] : null);
            if (x <= 8 && !suelto) encima(a, b, c, x, (c.junto ? 0.05 : 0.15) - (x == 4 ? 0.15 : 0), lo, hi, S, E, m[FUNDIDO]);
        }
        // (lo que no canta nadie no hace falta separarlo)
        for (Union z : m) if (z.x > 0 && !z.pistas) {
            if (z.vozB >= 0 && b.canta(G * z.ini, G * z.ini + z.vozB) < 0.2) z.vozB = -1;
            if (z.vozA >= 0 && a.canta(G * (z.sale - z.x) + z.vozA, G * z.sale) < 0.2) z.vozA = -1;
        }
        return m;
    }

    /** Las uniones en que no suenan las dos a la vez: la que se va acaba con su truco (de d cuartos de golpe) y la nueva entra en el «uno». */
    private static void corte(Mapa a, Mapa b, Caso c, int truco, int d, int lo, int hi, double[] S, double[] E, Union m) {
        // la salida, para cada palabra de antes del compás que pueda traer la nueva (de 0 a 16 cuartos de golpe)
        final double[][] T = new double[a.nb + 1][G + 1]; final int[][] cual = new int[a.nb + 1][G + 1];
        final double brusco = truco == GOLPE && !c.junto ? 0.5 : 0;
        for (int k = lo; k <= a.nb; k++) {
            Arrays.fill(T[k], 1e9);
            double s = S[k] + brusco + (truco == GOLPE || truco == RODILLO ? 0.05 * Math.max(0, -3 - a.media(k - 2, k)) : 0);
            for (int an = 0; an <= CALLA[truco]; an++) {
                int h = G * k - an - d; if (h < G * c.desde + G) break;
                double v = s + a.apagada(G * (k - 2), h + d) + a.corta(h) + 3 * a.canta(h, h + d) + (truco == ECO ? resuena(a.t(G * k) - a.t(h)) + 0.01 * an : 0.02 * an + 0.4 * Math.max(0, a.t(G * k) - a.t(h + d) - 0.25)) + 0.2 * a.canta(h + d, G * k);
                for (int to = 0; to <= G; to++) {
                    double w = v + DOS * a.canta(G * k - to, h) + (d > 0 && to > an ? 0.4 : 0);
                    if (w < T[k][to]) { T[k][to] = w; cual[k][to] = an; }
                }
            }
        }
        for (int q = 0; q <= hi; q++) {
            for (int to = 0; to <= Math.min(G, G * q + b.ant); to++) {
                // (con otro ritmo, lo que menos se nota es que empiece por su principio)
                double v = E[q] - (q == 0 && !c.junto ? 0.3 : 0) + b.floja(q, 8) + b.empieza(G * q - to) + 0.02 * to + b.pierde(G * q - to) + (truco != ECO ? 0.07 * Math.max(0, -3 - b.media(q, q + 2)) : 0);
                if (v >= m.coste + 3) continue;
                // (y si es su final, mejor no cortar nada: que acabe como acaba ella y la nueva entre encima, o cuando acabe)
                int mk = a.nb, tarda = 0; double mc = m.coste; boolean acaba = false;
                if (truco == ECO) for (int w : TARDA) { double z = v + S[a.nb] + a.apagada(G * (a.nb - 2), G * a.nb) + acaba(a, b, c, G * q, to, w); if (z < mc) { mc = z; acaba = true; tarda = w; } if (a.tras < 0.1) break; }
                for (int k = lo; k <= a.nb; k++) if (T[k][to] + v < mc) { mc = T[k][to] + v; mk = k; acaba = false; }
                if (mc < m.coste) { m.coste = mc; m.sale = mk; m.acaba = acaba; m.tarda = acaba ? tarda : 0; m.entra = m.ini = q; m.x = 0; m.calla = acaba ? 0 : cual[mk][to]; m.toma = to; m.dura = d; }
            }
        }
    }

    /** Lo que cuesta dejar que acabe del todo si la nueva entra, en su golpe gb y con to cuartos de golpe de antes, w después del último compás: que canten las dos, esperar en silencio y, con otro ritmo, que siga sonando fuerte debajo. */
    private static double acaba(Mapa a, Mapa b, Caso c, int gb, int to, int w) {
        final double qa = a.t(G * a.nb) - a.t(G * a.nb - 1), fin = a.t(G * a.nb), espera = w * qa, desde = b.t(gb - to) - b.t(gb); double dos = to > w ? a.canta(G * a.nb - (to - w), G * a.nb) : 0;
        for (double z = 0.05; z < a.tras; z += 0.1) if (z - espera >= desde) dos += 0.1 * a.s.seguro(fin + z) * b.s.seguro(b.t(gb) + z - espera);
        return DOS * dos + 0.4 * Math.max(0, espera + desde - a.trasOye) + (c.junto ? 0 : 0.6 * Math.max(0, a.trasFuerte - espera));
    }

    /** Medio compás una, medio la otra (x compases; el último, ya solo la nueva): solo donde no canta ninguna. */
    private static void cortes(Mapa a, Mapa b, Caso c, int lo, int hi, double[] S, double[] E, Union m) {
        for (int x = 2; x <= 4; x += 2) for (int k = lo; k <= a.nb; k++) {
            if (k - x < c.desde + 4) continue;
            double s = S[k] + a.corta(G * (k - x)) + 1.5 * a.canta(G * (k - x), G * (k - 1)) + a.floja(k - x, x);
            if (s >= m.coste + 1) continue;
            for (int q = 0; q <= hi && q + x < E.length; q++) {
                double v = s + E[q + x] + 1.5 * b.canta(G * q, G * (q + x - 1)) + b.empieza(G * (q + x - 1)) + b.pierde(G * q) + b.floja(q, 8);
                if (v < m.coste) { m.coste = v; m.sale = k; m.entra = q + x; m.ini = q; m.x = x; m.calla = m.toma = m.dura = m.tarda = 0; m.acaba = false; }
            }
        }
    }

    /** Lo que cuesta un compás a v dB de lo fuerte: hasta -7 no se nota, y luego cada vez más. */
    private static double flojo(double v) { double d = Math.max(0, -7 - v); return 0.04 * d + 0.012 * d * d; }

    /** Lo que cuesta que la nueva tarde s segundos en entrar y mientras solo se oiga el eco de la otra: empieza unos 10 dB por debajo y se va apagando (6,5 dB por segundo). */
    private static double resuena(double s) { double u = 3 + 6.5 * Math.max(0, s); return 0.45 * (0.02 * (u * u - 9) + 0.004 * (u * u * u - 27)) / 6.5; }

    // (el volumen de cada una mientras suenan las dos: X, lo que dura; sw, cuándo cambian los bajos; fin, hasta dónde aguanta la que se va; todo en cuartos de golpe)
    static final double AGUANTA = 0.82;
    static double volA(double h, int X, int sw, int fin) {
        if (h <= sw) return 1;
        if (fin < 0) return Math.cos((h - sw) / (double) (X - sw) * Math.PI / 2);
        return h <= fin ? 1 - (1 - AGUANTA) * (h - sw) / (double) Math.max(1, fin - sw) : Math.max(0, AGUANTA * (1 - (h - fin) / 4));
    }
    static double volB(double h, int sw) { return h >= sw ? 1 : Math.sin(h / sw * Math.PI / 2); }
    private static double pot(double db) { return Math.pow(10, db / 10); }

    /**
     * 9.0 beta 4 · El salto de un remix, del compás ka de una canción al kb de otra (o de la misma): un corte limpio. Devuelve cuánto se corre desde el
     * compás para no dejar a nadie a media palabra (cuartos de golpe; menos: antes, y así entra con la palabra de antes del «uno») y lo que cuesta.
     */
    static double[] salto(Mapa a, int ka, Mapa b, int kb, boolean misma) {
        final int ga = G * ka, gb = G * kb; double mejor = 1e9, en = 0;
        for (int h = -2 * Math.min(G, Math.min(gb + b.ant, ga)); h <= 8; h++) {
            final double g = h / 2.0;
            // (a media palabra, mucho; donde una respira de verdad, mejor que en un hueco de nada; y lo que se pierde de la que se va o de la que entra)
            double v = CORTA * a.suena(ga + g) + MEDIAS * b.suena(gb + g) + 0.15 * (a.pasa((int) Math.rint(ga + g)) + b.pasa((int) Math.rint(gb + g)))
                + (g > 0 ? (misma ? 0.06 : 0.15) * g + 2 * b.canta(gb, gb + g) : 0.012 * -g + 0.6 * a.canta(ga + g, (double) ga) + 0.3 * b.canta(gb + g, (double) gb)) + (h % 2 != 0 ? 0.06 : h % 8 != 0 ? 0.03 : 0);
            if (v < mejor - 1e-9 || v < mejor + 1e-9 && Math.abs(g) < Math.abs(en)) { mejor = v; en = g; }
        }
        return new double[] { en, mejor };
    }
    /**
     * 9.0 beta 4 · La que entra en su compás kb: si en el «uno» está a media palabra, cuánto antes empieza esa palabra (cuartos de golpe, menos: antes;
     * 0: en el «uno» no hay nadie a medias, o empieza demasiado antes).
     */
    static double antes(Mapa b, int kb) {
        final int g0 = G * kb; if (b.s.boca == null || b.suena(g0) < 0.4) return 0;
        for (int h = 1; h <= 16 && g0 - h / 2.0 >= -b.ant; h++) if (b.suena(g0 - h / 2.0) < 0.12) return h == 1 ? 0 : -h / 2.0;
        return 0;
    }
    /** El hueco que queda (o no) alrededor de la unión: compás a compás, lo que suman las dos con sus volúmenes y sus filtros (más o menos, como lo cuenta NovaQC.nivel). */
    private static double hueco(Mapa a, Mapa b, int k, int x, int q, int sw, int fin, boolean filtro) {
        double c = 0; final int X = G * x;
        for (int j = -1; j < x + 8; j++) {
            double h = G * j + G / 2, p = 1e-9, u = Math.min(1, Math.max(0, h) / Math.max(1, sw));
            if (j < x) {
                double g = volA(h, X, sw, fin), v = a.fuerza(k - x + j) + 20 * Math.log10(Math.max(1e-3, g));
                if (filtro) v -= Math.max(0, 3 * (Math.log(8000 / 20000.0) / Math.log(2) + u * Math.log(20000 / 330.0) / Math.log(2)));
                else if (h > sw) v -= 1.7 + 4.4 * (h - sw) / Math.max(1, X - sw);
                p += pot(v);
            }
            if (j >= 0) {
                double g = filtro ? Math.sin(Math.min(1, u / 0.6) * Math.PI / 2) : volB(h, sw), v = b.fuerza(q + j) + 20 * Math.log10(Math.max(1e-3, g));
                if (filtro) v -= 7.3 - 6.5 * u; else if (h < sw) v -= 2.5;
                p += pot(v);
            }
            c += (j < x + 4 ? 1 : 0.5) * flojo(10 * Math.log10(p));
        }
        return c;
    }

    /** Las uniones en que suenan las dos x compases: fundidos (con todas sus formas) y el filtro. suelto: sin ir al mismo ritmo (canciones tranquilas o sin ritmo claro). */
    private static void juntas(Mapa a, Mapa b, Caso c, int x, boolean suelto, double extra, int lo, int hi, double[] S, double[] E, Union m, Union f) {
        final int X = G * x; final double[] dos = new double[X + 1], libre = new double[X + 2]; final int[] cual = new int[X + 2];
        final int[] giros = { X / 2, X / 4, 3 * X / 4, X }; final double[] gg = { 0, 0.08, 0.08, 0.05 };
        // (dos tonos que chocan: poco rato se perdona; por pistas, casi no se pisan)
        final double choca = choca(c, x); final boolean pistas = c.pistas && !suelto && x >= 4 && c.tono < 0.85;
        // (lo que cuesta, por pistas, un segundo de la voz de la que se va sobre la música de la nueva, que va en otro tono)
        final double ajena = c.tono >= 0.5 ? 0.06 : 0.15;
        final double base = extra + (pistas ? Math.min(choca, 0.15) : choca);
        // (sueltas, cada una a lo suyo: lo que avanza la nueva por cada cuarto de golpe de la otra)
        final double va = suelto ? (a.t(G * a.nb) - a.t(0)) / Math.max(1, a.nb) / Math.max(1e-6, (b.t(G * b.nb) - b.t(0)) / Math.max(1, b.nb)) : 1;
        for (int k = lo; k <= a.nb; k++) {
            if (k - x < c.desde + Math.min(4, x)) continue;
            final int ga = G * (k - x);
            for (int q = 0; q <= hi && q + x < E.length; q++) {
                final double v0 = base + S[k] + E[q + x] + 0.4 * b.frase(q) * (q == 0 ? 0 : 1);
                final int gb = G * q; final double pb = b.pierde(gb);
                if (v0 + pb >= m.coste && (f == null || v0 + pb >= f.coste)) continue;
                for (int h = 0; h < X; h++) dos[h + 1] = dos[h] + a.canta(ga + h, ga + h + 1) * b.canta(gb + (int) (h * va), gb + (int) (h * va) + 1) / Math.max(1e-6, a.t(ga + h + 1) - a.t(ga + h));
                for (int j = 0; j < giros.length; j++) {
                    final int sw = giros[j]; if (suelto && j != 0) continue;
                    final int oye = sw * 23 / 100, media = sw / 3;   // (desde cuándo se oye la nueva, y cuándo ya se oye bien)
                    final int b0 = gb + (int) (sw * 0.16 * va), b1 = gb + (int) (sw * 0.54 * va);
                    final double v = v0 + gg[j] + 0.6 * MEDIAS * b.parte(b0, b1) + pb + 0.06 * b.canta(gb, gb + oye);
                    if (v >= m.coste) continue;
                    // la que se va yendo poco a poco
                    if (sw < X && !pistas) {
                        int fuera = sw + (X - sw) * 46 / 100, nada = sw + (X - sw) * 77 / 100;
                        double w = v + 0.5 * CORTA * a.parte(ga + fuera, ga + nada) + 0.03 * a.canta(ga + nada, ga + X) + DOS * Math.max(0, dos[nada] - dos[oye]);
                        if (w < m.coste && (w += hueco(a, b, k, x, q, sw, -1, false)) < m.coste) pon(m, w, k, q, x, sw, -1, 0, -1, -1, false);
                    }
                    // la que aguanta hasta que acaba de cantar
                    if (!pistas) for (int fin = Math.max(sw, X / 4); fin <= X; fin++) {
                        // (en un golpe se ha ido; si no llega a un golpe lo que respira, en medio)
                        // (y si es su final, hasta que acabe ella)
                        boolean acaba = fin == X && k == a.nb;
                        double w = v + 0.03 + (acaba ? acaba(a, b, c, G * (q + x), 0, 0) : Math.max(a.corta(ga + fin), 0.6 * a.corta(ga + fin + 1))) + DOS * Math.max(0, dos[fin] - dos[oye]) + 0.005 * (X - fin);
                        if (w < m.coste && (w += hueco(a, b, k, x, q, sw, fin, false)) < m.coste) { pon(m, w, k, q, x, sw, fin, 0, -1, -1, false); m.cola = a.canta(ga + fin, ga + fin + 4) > 0.1 ? 2 : 4; m.acaba = acaba; }
                    }
                    // con las voces aparte: una deja de cantar donde acaba su frase, la otra empieza en una suya, y la música sigue
                    if (c.voces && !suelto && (sw < X || pistas)) {
                        // (lo más barato para que empiece a cantar la nueva desde h: donde empieza una frase, perdiendo lo de antes)
                        final int nace = pistas ? sw : media; libre[X + 1] = 1e9;
                        for (int h = X; h >= nace; h--) { double w = b.empieza(gb + h) + MUDA * b.canta(gb, gb + h); if (w <= libre[h + 1]) { libre[h] = w; cual[h] = h; } else { libre[h] = libre[h + 1]; cual[h] = cual[h + 1]; } }
                        for (int fin = 0; fin <= X; fin++) {
                            double w = v0 + gg[j] + pb + 0.4 + a.corta(ga + fin) + CALLADA * a.canta(ga + fin, ga + X) + (pistas ? 0.01 * Math.max(0, fin - (sw + X) / 2) + ajena * a.canta(ga + sw, ga + fin) : 0);
                            if (w >= m.coste) continue;
                            int h = Math.max(nace, fin); w += libre[h];
                            if (w < m.coste && (w += hueco(a, b, k, x, q, sw, -1, false)) < m.coste) pon(m, w, k, q, x, sw, -1, 0, fin, cual[h], pistas);
                        }
                    }
                }
                // el filtro: a la que se va se la deja de oír cantar pasada la mitad, y a la nueva se la oye casi desde el principio
                if (f != null) {
                    int calla = X * 45 / 100, sorda = X * 63 / 100, asoma = X * 13 / 100, clara = X * 32 / 100;
                    double w = v0 + pb + 0.5 * CORTA * a.parte(ga + calla, ga + sorda) + 0.03 * a.canta(ga + sorda, ga + X) + 0.6 * MEDIAS * b.parte(gb + asoma, gb + clara) + 0.06 * b.canta(gb, gb + asoma) + DOS * Math.max(0, dos[sorda] - dos[asoma]);
                    if (w < f.coste && (w += hueco(a, b, k, x, q, 3 * X / 4, -1, true)) < f.coste) pon(f, w, k, q, x, 3 * X / 4, -1, 0, -1, -1, false);
                }
            }
        }
    }
    /** Lo que cuesta que suenen a la vez x compases dos tonos que no casan: poco rato se perdona. */
    private static double choca(Caso c, int x) { return (c.tono >= 0.85 ? 0 : c.tono >= 0.5 ? 0.25 : 1.2) * Math.min(1, x / 4.0); }

    /**
     * La otra forma de fundir: la nueva entra entera en el «uno», ya con sus bajos, y la que se va se queda debajo sin los suyos (y sin su voz, si se
     * puede quitar: deja de cantar donde acaba su frase), apagándose x compases. Aquí la que se va ya no manda desde k, que es donde empieza a apagarse.
     */
    private static void encima(Mapa a, Mapa b, Caso c, int x, double extra, int lo, int hi, double[] S, double[] E, Union m) {
        final int X = G * x; final double[] dos = new double[X + 1], libre = new double[X + 2]; final int[] cual = new int[X + 2]; final double base = extra + choca(c, x);
        for (int k = lo; k + x <= a.nb; k++) {
            final int ga = G * k, fuera = X * 46 / 100, nada = X * 77 / 100;
            for (int q = 0; q <= hi; q++) {
                final int gb = G * q; final double v0 = base + S[k] + E[q]; if (v0 >= m.coste) continue;
                double en = 1e9; int to = 0; for (int o = 0; o <= Math.min(G, gb + b.ant); o++) { double w = b.empieza(gb - o) + 0.02 * o + b.pierde(gb - o) + DOS * a.canta(ga - o, ga); if (w < en) { en = w; to = o; } }
                final double hu = hueco(a, b, k + x, x, q, 0, -1, false), v = v0 + hu;
                if (v + en < m.coste) {
                    for (int h = 0; h < X; h++) dos[h + 1] = dos[h] + a.canta(ga + h, ga + h + 1) * b.canta(gb + h, gb + h + 1) / Math.max(1e-6, a.t(ga + h + 1) - a.t(ga + h));
                    double w = v + en + 0.5 * CORTA * a.parte(ga + fuera, ga + nada) + 0.03 * a.canta(ga + nada, ga + X) + DOS * dos[nada];
                    if (w < m.coste) pon(m, w, k + x, q, x, 0, -1, to, -1, -1, false);
                    // (sin la voz de la que se va: la nueva canta desde que entra)
                    if (c.voces && (w = v + en + 0.4 + a.corta(ga) + CALLADA * a.canta(ga, ga + X)) < m.coste) pon(m, w, k + x, q, x, 0, -1, to, 0, -1, false);
                }
                // (o la que se va acaba su frase sobre la música de la nueva, que no canta hasta entonces)
                if (c.voces && v + 0.4 < m.coste) {
                    libre[X + 1] = 1e9;
                    for (int h = X; h >= 0; h--) { double w = b.empieza(gb + h) + MUDA * b.canta(gb, gb + h); if (w <= libre[h + 1]) { libre[h] = w; cual[h] = h; } else { libre[h] = libre[h + 1]; cual[h] = cual[h + 1]; } }
                    for (int fin = 1; fin <= X; fin++) { double w = v + 0.4 + b.pierde(gb) + a.corta(ga + fin) + CALLADA * a.canta(ga + fin, ga + X) + libre[fin]; if (w < m.coste) pon(m, w, k + x, q, x, 0, -1, 0, fin, cual[fin], false); }
                }
            }
        }
    }
    private static void pon(Union u, double coste, int k, int q, int x, int sw, int fin, int to, int va, int vb, boolean pistas) {
        u.coste = coste; u.sale = k; u.ini = q; u.entra = q + x; u.x = x; u.giro = sw; u.aguanta = fin; u.toma = to; u.vozA = va; u.vozB = vb; u.pistas = pistas; u.calla = u.dura = u.tarda = 0; u.acaba = false; u.cola = 4;
    }

    // ================================================================================================ 3 · la sesión entera
    /** Todas las uniones de la mezcla p (sus canciones, ya en orden y con su ritmo y su tono): por dónde se va y entra cada una y con qué truco. */
    static void une(NovaRemix.Plan p, long semilla) {
        final int n = p.order.size(), u = Math.max(0, n - 1);
        p.trans = new int[u]; p.xBars = new int[u]; p.phrase = new boolean[u]; p.curves = new float[u][]; p.vz = new int[u]; p.pt = new int[u]; p.union = new Union[u];
        List<Mapa> l = new ArrayList<>(); for (NovaRemix.Song s : p.order) l.add(new Mapa(s));
        Caso c = new Caso(); c.voces = p.stems; c.pistas = p.pistas;
        for (int i = 0; i < u; i++) {
            NovaRemix.Song a = p.order.get(i), b = p.order.get(i + 1);
            c.junto = a.fit && b.fit && a.tc == b.tc; c.lejos = a.fit && b.fit && a.tc > 0 && b.tc > 0 ? Math.abs(Math.log(b.tc / a.tc)) : 9; c.tono = NovaRemix.keyCompat(a.keyOut, b.keyOut);
            c.semilla = semilla == 0 ? 0 : semilla * 7919 + 31 + i * 104729L;
            Union x = p.union[i] = piensa(l.get(i), l.get(i + 1), c);
            p.trans[i] = x.truco == FUNDIDO ? NovaRemix.BLEND : x.truco == FILTRO ? NovaRemix.FILTRO : x.truco == FRENO ? NovaRemix.CORTE : x.truco == RODILLO ? NovaRemix.ROLL : x.truco == CORTES ? NovaRemix.CORTES : NovaRemix.DROP;
            p.xBars[i] = x.x > 0 ? x.x : Math.max(1, x.dura / G); p.vz[i] = x.vozA >= 0 || x.vozB >= 0 ? 1 : 0; p.pt[i] = x.pistas ? 1 : 0;
            c.desde = x.entra; c.antes = x.truco; c.veces[x.truco]++;
        }
        for (int i = 0; i < n; i++) {
            NovaRemix.Song s = p.order.get(i);
            s.body = i == 0 ? 0 : p.union[i - 1].entra; s.len = Math.max(1, (i < u ? p.union[i].sale : s.bars()) - s.body); s.pre = 0;
            s.gain = Math.pow(10, Math.max(-9, Math.min(6, -13 - s.loud)) / 20);
        }
    }
    /** Lo que se hace con un efecto: el disco que sale hacia atrás. (Después de NovaRemix.efectos, que empieza de cero.) */
    static void efectos(NovaRemix.Plan p) {
        for (int i = 0; i < p.union.length; i++) {
            Union u = p.union[i]; if (u.truco != REBOBINA) continue;
            float en = p.order.get(i).len - (u.calla + u.dura) / (float) G;
            p.fx.get(i).add(new NovaFx.Spec("rebobinado").p("dura", u.dura / 4f).c("activo", en - 0.001f, 0, en, 1).nova());
        }
    }

    // ================================================================================================ 4 · cómo suena
    /** Pone los volúmenes, los filtros y el eco de las dos en su unión. Devuelve cuándo manda ya la nueva (s de la mezcla). */
    static double monta(NovaRemix.Deck a, NovaRemix.Deck d, Union u) {
        // (con ritmos distintos, mientras suenan las dos van cambiando juntas: del de la que se va al de la nueva)
        if (u.x > 0 && u.truco != CORTES && a.s.fit && d.s.fit && Math.abs(Math.log(a.beatSec / d.beatSec)) > 0.004) {
            double j1 = 4.0 * (u.sale - a.kStart); a.rampa(j1 - 4.0 * u.x, j1, a.beatSec, d.beatSec); d.rampa(0, 4.0 * u.x, a.beatSec, d.beatSec);
        }
        final double be = a.beatSec, fin = a.outBar(u.sale) + u.tarda / 4.0 * be;
        if (u.x == 0) {
            final double ta = fin - u.calla / 4.0 * be, tr = ta - u.dura / 4.0 * be;   // (cuándo se calla la que se va, y cuándo empieza su truco)
            d.setStart(u.entra, fin); if (u.toma > 0) d.desde(fin - u.toma / 4.0 * d.beatSec);
            final double t0 = d.tIni;
            a.outEnd = ta + 0.015;
            switch (u.truco) {
                case GOLPE:
                    a.echo.ramp(ta - be, ta, 0, 0.22).add(ta + 0.02, 0); a.gain.add(ta - 0.004, 1).add(ta + 0.01, 0); d.gain.ramp(t0, t0 + 0.006, 0, 1); break;
                case FRENO:
                    a.rollA = tr; a.rollBars = 1; a.brake = true; a.gain.add(tr, 1).add(ta, 1); a.echo.ramp(tr, ta, 0, 0.25).add(ta + 0.01, 0); a.outEnd = ta; d.gain.ramp(t0, t0 + 0.006, 0, 1); break;
                case REBOBINA:
                    a.gain.add(ta, 1); a.echo.ramp(tr - be, tr, 0, 0.2).add(ta, 0.2).add(ta + 0.01, 0); a.outEnd = ta; d.gain.ramp(t0, t0 + 0.006, 0, 1); break;
                case RODILLO:
                    a.rollA = tr; a.rollBars = u.dura / G; a.hp.add(tr, 14).add(ta, 1500); a.gain.add(tr, 1).add(ta - 0.005, 1.12).add(ta, 0); a.echo.ramp(tr, ta, 0, 0.22).add(ta + 0.01, 0); a.outEnd = ta; d.gain.ramp(t0, t0 + 0.006, 0, 1); break;
                default:
                    if (u.acaba) { double z = tras(a, a.outBar(u.sale)); a.echo.ramp(ta - be, ta, 0, 0.25).add(Math.max(z, ta + 0.01), 0.1).add(Math.max(z, ta + 0.01) + 0.01, 0); a.gain.add(z - 0.05, 1).add(z, 0); a.outEnd = z; d.gain.ramp(t0, t0 + 0.01, 0, 1); break; }
                    // el eco: la última palabra se repite, sin sus graves, hasta que entra la nueva (y si tarda en entrar, con más fuerza: que no quede un hueco)
                    double larga = Math.min(1, u.calla / 6.0); a.ecoFb = 0.5 + 0.2 * larga; a.ecoGrave = 300;
                    double te = ta - u.palabra / 4.0 * be, m = 0.6 + 0.4 * larga;
                    a.echo.ramp(te - 2 * be, te - 0.3 * be, 0, m).add(ta + 0.02, m).add(ta + 0.03, 0); a.hp.add(ta - 4 * be, 14).add(ta, 160 - 110 * larga);
                    a.gain.add(ta - 0.03, 1).add(ta + 0.02, 0); a.outEnd = ta + 0.025; d.gain.ramp(t0, t0 + 0.02, 0, 1);
            }
            return fin;
        }
        d.setStart(u.ini, a.outBar(u.sale - u.x));
        final double st = d.outStart, sw = en(a, u, u.giro);
        if (u.truco == CORTES) {
            // cada medio compás suena una y luego la otra; el último ya es solo la nueva
            final double r = 0.008, tl = a.outBar(u.sale - 1); final int segs = 2 * Math.max(1, u.x - 1);
            a.gain.add(st - 0.01, 1); d.gain.add(st - 0.01, 0);
            for (int j = 1; j <= segs; j++) {
                double tj = j == segs ? tl : a.outBarF(u.sale - u.x + j * 0.5); boolean antes = (j - 1) % 2 == 1, ahora = j == segs || j % 2 == 1;   // (true: suena la nueva)
                a.gain.add(tj, antes ? 0 : 1).add(tj + r, ahora ? 0 : 1); d.gain.add(tj, antes ? 1 : 0).add(tj + r, ahora ? 1 : 0);
            }
            a.outEnd = Math.min(fin, tl + 0.05); return tl;
        }
        if (u.truco == FILTRO) {
            // la que se va, cada vez más sorda; la nueva asoma por los agudos y sus graves llegan al final, cuando la otra ya se está yendo
            for (int k = 0; k <= 8; k++) { double v = k / 8.0; d.gain.add(st + (sw - st) * 0.6 * v, Math.sin(v * Math.PI / 2)); a.gain.add(sw + (fin - sw) * v, Math.cos(v * Math.PI / 2)); }
            d.hp.add(st, 900).add(sw, 150).add(fin, 14); a.lp.add(st, 20000).add(sw, 330); a.hp.add(sw, 14).add(fin, 120);
            a.outEnd = fin; return sw;
        }
        // --- el fundido. La nueva: sin graves y subiendo hasta que se cambian los bajos (o, si se cambian nada más empezar, entera desde el principio)
        double t0 = st;
        if (u.giro > 0) {
            for (int k = 0; k <= 8; k++) { double v = k / 8.0; d.gain.add(st + (sw - st) * v, Math.sin(v * Math.PI / 2)); }
            if (!u.pistas) d.hp.add(st, 240).add(sw - 0.02, 240).add(sw + 0.03, 14);
        } else { if (u.toma > 0) d.desde(st - u.toma / 4.0 * d.beatSec); t0 = d.tIni; d.gain.ramp(t0, t0 + 0.012, 0, 1); }
        // la que se va: pierde los graves en el cambio y se va yendo; o aguanta, algo más baja, hasta su última palabra, y ahí se va en un golpe con un poco de eco
        double manda = sw, acaba = fin;
        if (!u.pistas) a.hp.add(sw - 0.02, 14).add(sw + 0.03, 190);
        if (u.aguanta < 0) {
            for (int k = 0; k <= 8; k++) { double v = k / 8.0; a.gain.add(sw + (fin - sw) * v, Math.cos(v * Math.PI / 2)); }
            if (!u.pistas) a.hp.add(fin, 650);
            a.echo.ramp(a.outBar(u.sale - 1), fin, 0, 0.35).add(fin + 0.01, 0);
        } else {
            double ta = en(a, u, u.aguanta), te = u.acaba ? tras(a, fin) : Math.min(ta + u.cola / 4.0 * be, fin + 0.5 * be);
            if (u.acaba) ta = Math.max(ta, te - 0.05);
            a.gain.add(sw, 1).add(Math.max(ta, sw + 0.001), u.aguanta > u.giro ? AGUANTA : 1).add(te, 0); a.hp.add(Math.max(ta, sw + 0.04), 260).add(te + 0.05, 650);
            a.echo.ramp(Math.max(st, ta - 2 * be), ta, 0, 0.4).add(te, 0.1).add(te + 0.01, 0); acaba = te; manda = Math.max(sw, ta);
        }
        a.outEnd = acaba;
        if (u.pistas) {
            // por pistas: la que entra suena solo con su batería hasta que se cambian los bajos (de verdad, no con un filtro) y luego lo demás; la que se va pierde el
            // bajo en ese momento, y lo demás antes que su batería, que es lo último que se oye de ella
            double r1 = sw + (fin - sw) * 0.5, va = en(a, u, u.vozA), vb = Math.max(sw, en(a, u, u.vozB));
            d.rst.add(st, 0).add(sw, 0).add(r1, 1); d.vox.add(st, 0).add(vb - 0.04, 0).add(vb, 1); d.baj.add(st, 0).add(sw - 0.02, 0).add(sw + 0.03, 1);
            a.baj.add(sw - 0.02, 1).add(sw + 0.03, 0); a.rst.add(sw, 1).add(r1, 0); a.vox.add(va - 0.02, 1).add(va + 0.06, 0);
            d.sep(st, Math.max(r1, vb) + 0.05, NovaRemix.P_VOZ | NovaRemix.P_BAT | NovaRemix.P_BAJ); a.sep(Math.min(sw, va) - 0.05, fin, NovaRemix.P_VOZ | NovaRemix.P_BAT | NovaRemix.P_BAJ);
            return Math.max(sw, va);
        }
        // con las voces aparte: la que se va deja de cantar al acabar su frase, y la nueva empieza en una suya
        if (u.vozA >= 0) { double va = en(a, u, u.vozA); a.vox.add(va - 0.02, 1).add(va + 0.06, 0); a.sep(Math.max(0, va - 0.05), fin); manda = Math.max(sw, va); }
        if (u.vozB > 0) { double vb = en(a, u, u.vozB); d.vox.add(st, 0).add(vb - 0.04, 0).add(vb, 1); d.sep(st, vb + 0.02); }
        return Math.min(manda, fin);
    }
    /** Cuándo acaba del todo la que se va, si se la deja acabar (fin: su último compás). */
    private static double tras(NovaRemix.Deck a, double fin) { NovaRemix.Song s = a.s; int n = s.bars(); return fin + Math.max(0.03, (s.dur - s.barT[n]) * (s.fit ? (a.outBar(n) - a.outBar(n - 1)) / Math.max(1e-6, s.barT[n] - s.barT[n - 1]) : 1)); }
    /** El momento (s de la mezcla) que cae h cuartos de golpe después de empezar a sonar las dos. */
    private static double en(NovaRemix.Deck a, Union u, int h) { return a.outBarF(u.sale - u.x + h / (double) G); }
}
