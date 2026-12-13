package __PACKAGE__;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * 8.2 beta 2 · «Nova Remix Studio» · La banda de Nova: lo que Nova toca encima (o en lugar) de la batería y el bajo de
 * tus canciones, siguiendo sus acordes, con la receta de cada género.
 *
 *  - Cinco capas: la batería (bombo, palmas, caja, charles, shaker, percusión, metales…), el bajo, los acordes (colchón,
 *    golpes de acorde, supersierras, órgano, piano eléctrico o un dron), la melodía (arpegios, un riff, una línea ácida)
 *    y la textura (ruidos y metales del industrial, el aire del melódico y el ambient).
 *  - Cada género es una receta con márgenes, no una fórmula: unos dados (Dados, con la semilla del remix y la canción)
 *    eligen el patrón de la batería, el del bajo, cómo van los acordes, la melodía, el swing, el brillo y el bombo.
 *  - Cada trozo de la banda es un Sonido de la partitura (NovaSynth.Sonido) con su capa (t), su género (forma), su papel
 *    en el remix (parte: intro, groove, subida, drop, paron o final), su energía al empezar y al acabar, sus dados (var) y
 *    el acorde de cada golpe (ac, de la canción que suena: 0–11 mayor, 12–23 menor). El bajo, los acordes y la melodía
 *    tocan esos acordes; si no se saben, la tónica de su tono.
 *  - La batería va aparte (sin bombeo) y dice dónde suena su bombo (bombos): el remix baja ahí lo demás (el bombeo de la
 *    música electrónica, «sidechain»), más a la banda y menos a la canción.
 *
 * Todo es estéreo intercalado a 44,1 kHz y suena siempre igual con la misma semilla. No usa nada de Android: se prueba en
 * el ordenador (pruebas/mezcla/banda.sh).
 */
final class NovaBanda {
    static final int SR = NovaSynth.SR;
    private NovaBanda() { }

    // ======================================================================================== 1 · los géneros
    /** Los géneros con banda (la «forma» de sus sonidos): los cuatro nuevos y los de las personalidades de antes. */
    static final String[] GENEROS = { "melodic", "festival", "deep", "industrial", "techno", "house", "edm", "hiphop", "ambient",
        "cumbia", "salsa", "merengue", "vallenato", "bachata", "dembow" };
    static final int MELODIC = 0, FESTIVAL = 1, DEEP = 2, INDUSTRIAL = 3, TECHNO = 4, HOUSE = 5, EDM = 6, HIPHOP = 7, AMBIENT = 8;
    /**
     * 8.2 beta 6 · Los géneros latinos, con su banda de verdad: su percusión (güira o guacharaca, congas, tambora, caja
     * vallenata, bongó, clave, cencerro y campana), su bajo (el tumbao de la salsa se adelanta al acorde que viene), su
     * piano, acordeón, órgano o guitarra, y su melodía (metales, requinto, acordeón o flauta). El dembow, con su golpe.
     */
    static final int CUMBIA = 9, SALSA = 10, MERENGUE = 11, VALLENATO = 12, BACHATA = 13, DEMBOW = 14;
    /** Si g es uno de los latinos de banda acústica (cumbia, salsa, merengue, vallenato y bachata; el dembow va aparte). */
    static boolean latino(int g) { return g >= CUMBIA && g <= BACHATA; }
    static int genero(String g) { for (int i = 0; i < GENEROS.length; i++) if (GENEROS[i].equals(g)) return i; return -1; }
    /** Cuánto baja lo demás con cada bombo (0 a 1): la banda; la canción, la mitad. */
    static final double[] BOMBEO = { 0.4, 0.58, 0.3, 0.45, 0.38, 0.32, 0.55, 0.2, 0, 0.14, 0.06, 0.2, 0.1, 0.12, 0.32 };
    /** Las capas de la banda (los tipos de sus sonidos). */
    static final String[] CAPAS = { "bateria", "bajo", "acordes", "melodia", "textura" };
    static boolean esCapa(String t) { for (String c : CAPAS) if (c.equals(t)) return true; return false; }

    // ======================================================================================== 1b · las entradas (8.2 beta 5)
    /**
     * Cómo empieza el remix (la intro de la banda, antes de que suene la canción): ya no siempre con el bombo solo, sino
     * con una entrada que casa con su género y con la canción. «bombo» es la de antes (la de los remix hechos antes de la
     * 8.2 beta 5: así, al retocarlos, empiezan igual); Nova ya no la elige.
     */
    static final int E_BOMBO = 0, E_AIRE = 1, E_FILTRO = 2, E_PERCU = 3, E_CANCION = 4, E_GOLPE = 5;
    static final String[] ENTRADAS = { "bombo", "aire", "filtro", "percusion", "cancion", "golpe" };
    static final String[] ENTRADA_DICHA = { "con el bombo, que va subiendo", "con un colchón de sus acordes que respira, y luego el ritmo",
        "con su ritmo entero tras un filtro que se va abriendo", "con su percusión, sin bombo, hasta la subida", "con la intro de tu canción tal cual",
        "con un golpe y el ritmo entero desde el principio" };
    /** Las entradas que casan con cada género, de más a menos: Nova elige con los dados, sin repetir las de tus últimos remix. */
    static final int[][] ENTRADAS_DE = {
        { E_AIRE, E_FILTRO, E_CANCION, E_PERCU },     // melodic
        { E_FILTRO, E_GOLPE, E_AIRE },                // festival
        { E_PERCU, E_FILTRO, E_AIRE, E_CANCION },     // deep
        { E_FILTRO, E_PERCU, E_GOLPE },               // industrial
        { E_FILTRO, E_PERCU, E_AIRE },                // techno
        { E_PERCU, E_FILTRO, E_CANCION, E_GOLPE },    // house
        { E_GOLPE, E_FILTRO, E_AIRE },                // edm
        { E_CANCION, E_GOLPE, E_AIRE },               // hip-hop
        { E_AIRE, E_CANCION },                        // ambient
        { E_PERCU, E_CANCION, E_GOLPE, E_FILTRO },    // cumbia: su güira y su llamador, antes que nada
        { E_PERCU, E_CANCION, E_GOLPE },              // salsa: la clave y las congas
        { E_PERCU, E_GOLPE, E_FILTRO },               // merengue: la güira y la tambora
        { E_PERCU, E_CANCION, E_AIRE },               // vallenato: la guacharaca y la caja
        { E_CANCION, E_PERCU, E_AIRE },               // bachata: su requinto, o el bongó
        { E_GOLPE, E_CANCION, E_FILTRO, E_PERCU },    // dembow
    };
    /**
     * La entrada de un remix en el género g: «cancion» solo si la canción tiene su propia intro (introPropia, de 4
     * compases o más); evita las de evita (las de tus últimos remix) mientras quede otra. Siempre la misma con la misma semilla.
     */
    static int eligeEntrada(int g, boolean introPropia, long seed, int[] evita) {
        if (g < 0 || g >= ENTRADAS_DE.length) return E_AIRE;
        List<Integer> ok = new ArrayList<>(), libres = new ArrayList<>();
        for (int e : ENTRADAS_DE[g]) if (e != E_CANCION || introPropia) ok.add(e);
        if (ok.isEmpty()) ok.add(E_AIRE);
        for (int e : ok) { boolean usada = false; if (evita != null) for (int x : evita) if (x == e) usada = true; if (!usada) libres.add(e); }
        List<Integer> l = libres.isEmpty() ? ok : libres;
        // (las primeras de su lista, un poco más a menudo)
        NovaSynth.Azar az = new NovaSynth.Azar(seed * 31 + 7 + g * 101L);
        double tot = 0; double[] w = new double[l.size()];
        for (int i = 0; i < l.size(); i++) { w[i] = 1.0 / (1 + 0.35 * ok.indexOf(l.get(i))); tot += w[i]; }
        double u = az.u() * tot;
        for (int i = 0; i < l.size(); i++) { u -= w[i]; if (u <= 0) return l.get(i); }
        return l.get(l.size() - 1);
    }
    /** Si el sonido s es de la intro y entra con e (de las de la 8.2 beta 5). */
    static boolean entra(NovaSynth.Sonido s, int e) { return s.entrada == e && "intro".equals(s.parte); }
    /** La energía con la que deciden sus capas en la intro: en «filtro» y «golpe» suena todo desde el principio. */
    static double eDe(NovaSynth.Sonido s, double e) { return entra(s, E_FILTRO) || entra(s, E_GOLPE) ? Math.max(e, 0.85) : e; }
    /**
     * 8.2 beta 5 · El filtro de la entrada «filtro»: un paso bajo que va de lp0 a lp1 Hz a lo largo del sonido (y se queda en lp1
     * en su cola); casi abierto (16 kHz o más), sin filtro.
     */
    static void filtra(float[] out, NovaSynth.Sonido s, double beat) {
        if (s.lp0 <= 0 || s.lp1 <= 0 || (s.lp0 >= 16000 && s.lp1 >= 16000)) return;
        int n = out.length / 2, nd = Math.max(1, (int) Math.round(Math.max(1, s.compases) * 4 * beat * SR));
        NovaFx.Svf l = new NovaFx.Svf(), r = new NovaFx.Svf();
        for (int i = 0; i < n; i++) {
            if ((i & 31) == 0) { double u = Math.min(1, i / (double) nd), f = s.lp0 * Math.pow(s.lp1 / (double) s.lp0, u); l.set(f, 0.9); r.set(f, 0.9); }
            l.run(out[2 * i]); r.run(out[2 * i + 1]);
            out[2 * i] = (float) l.lp; out[2 * i + 1] = (float) r.lp;
        }
    }

    /** Lo que eligen los dados para una canción en un género: siempre lo mismo con la misma semilla. */
    static final class Dados {
        final int g, kit, bajo, acorde, melodia;
        final double swing, brillo, tonoBombo;
        final boolean septimas, acid, crash;
        Dados(int g, long seed) {
            this.g = g;
            NovaSynth.Azar az = new NovaSynth.Azar(seed * 2654435761L + 977 + g * 31L);
            kit = (int) (az.u() * 3); bajo = (int) (az.u() * 3); acorde = (int) (az.u() * 3); melodia = (int) (az.u() * 3);
            double sw = az.u();
            swing = g == DEEP ? 0.08 + 0.14 * sw : g == HOUSE ? 0.04 + 0.1 * sw : g == HIPHOP ? 0.22 + 0.14 * sw : g == MELODIC ? 0.03 * sw
                : g == CUMBIA ? 0.04 + 0.06 * sw : g == VALLENATO ? 0.05 * sw : g == BACHATA ? 0.03 * sw : g == DEMBOW ? 0.04 * sw : 0;
            brillo = 0.3 + 0.6 * az.u();
            double tb = az.u();
            tonoBombo = g == INDUSTRIAL ? 44 + 6 * tb : g == DEEP ? 46 + 5 * tb : g == FESTIVAL || g == EDM ? 50 + 6 * tb : latino(g) ? 54 + 8 * tb : 47 + 6 * tb;
            septimas = g == DEEP || g == HIPHOP || (g == MELODIC && az.u() < 0.5) || (g == TECHNO && az.u() < 0.6) || (g == HOUSE && az.u() < 0.5)
                || (g == SALSA && az.u() < 0.5) || (g == BACHATA && az.u() < 0.6);
            acid = g == TECHNO && melodia == 1;
            crash = az.u() < 0.8;
        }
        String json() {
            return String.format(Locale.US, "{\"genero\":\"%s\",\"bateria\":%d,\"bajo\":%d,\"acordes\":%d,\"melodia\":%d,\"swing\":%.2f,\"brillo\":%.2f,\"bombo\":%.0f,\"septimas\":%b,\"acido\":%b}",
                GENEROS[g], kit, bajo, acorde, melodia, swing, brillo, tonoBombo, septimas, acid);
        }
    }

    // ======================================================================================== 2 · la batería
    // (los carriles: bombo, palmas, caja, charles cerrado, charles abierto, shaker, percusión, aro, metal y ride; 16 pasos
    // por compás, «X» fuerte, «x» normal, «o» flojo, «.» nada)
    static final int K_BOMBO = 0, K_PALMAS = 1, K_CAJA = 2, K_CERRADO = 3, K_ABIERTO = 4, K_SHAKER = 5, K_PERC = 6, K_ARO = 7, K_METAL = 8, K_RIDE = 9, NK = 10;
    private static final String N = "................";
    private static String[] k(String... v) { String[] o = new String[NK]; Arrays.fill(o, N); for (int i = 0; i < v.length && i < NK; i++) if (v[i] != null) o[i] = v[i]; return o; }
    /** [género][variante] → los 10 carriles. */
    static final String[][][] KITS = {
        {   // melodic techno: bombo seco, palmas suaves con sala, charles que ruedan, percusión que respira
            k("X...X...X...X...", "....x.......x...", N, ".o.o.o.o.o.o.o.o", "..x...x...x...x.", N, "......o.......o.", N, N, N),
            k("X...X...X...X...", "....x.......x...", N, "oooooooooooooooo", "..x...x...x...x.", N, N, "...o.....o......", N, N),
            k("X...X...X...X...", "....x.......x...", N, ".o.o.o.o.o.o.o.o", "..o...o...o...o.", N, "...o..o.......o.", N, N, "x.o.x.o.x.o.x.o.") },
        {   // festival EDM: bombo con pegada, palmas y caja juntas, charles abiertos a contratiempo
            k("X...X...X...X...", "....X.......X...", "....x.......x...", "x.x.x.x.x.x.x.x.", "..x...x...x...x.", N, N, N, N, N),
            k("X...X...X...X...", "....X.......X...", "....x.......x...", "oxoxoxoxoxoxoxox", "..x...x...x...x.", N, N, N, N, N),
            k("X...X...X...X...", "....X.......X..x", "....x.......x...", "x.x.x.x.x.x.x.x.", "..x...x...x...x.", N, N, N, N, "o.o.o.o.o.o.o.o.") },
        {   // deep house: bombo redondo, palmas con sala, shaker con swing, congas
            k("X...X...X...X...", "....x.......x...", N, N, "..o...o...o...o.", "oxoxoxoxoxoxoxox", "...x..x....x..x.", N, N, N),
            k("X...X...X...X...", "....x.......x...", N, "o.o.o.o.o.o.o.o.", "..x...x...x...x.", "oooxoooxoooxooox", "......x...x.....", N, N, N),
            k("X...X...X...X...", "....x.......x...", N, N, "..o...o...o...o.", "oxoxoxoxoxoxoxox", "..x..x.....x....", "...o.......o..o.", N, N) },
        {   // industrial techno: bombo sucio (a veces con fantasma), charles duros, metales
            k("X...X...X...X...", N, N, "xoxXxoxXxoxXxoxX", "..x...x...x...x.", N, N, N, "..x..x....x..x..", N),
            k("X...X..xX...X...", "....x.......x...", N, "xxxxxxxxxxxxxxxx", "..x...x...x...x.", N, N, N, "...x......x..x..", N),
            k("X..xX...X..xX...", N, "....x.......x...", "xoxXxoxXxoxXxoxX", "..o...o...o...o.", N, N, N, ".x...x..x...x.x.", N) },
        {   // techno
            k("X...X...X...X...", "....x.......x...", N, "oooooooooooooooo", "..x...x...x...x.", N, N, N, N, N),
            k("X...X...X...X...", N, N, ".o.o.o.o.o.o.o.o", "..x...x...x...x.", N, "...o....o.....o.", N, N, N),
            k("X...X...X...X...", "....x.......x...", N, "xoxoxoxoxoxoxoxo", "..x...x...x...x.", N, N, "...x......x.....", N, N) },
        {   // house
            k("X...X...X...X...", "....X.......X...", N, "o.o.o.o.o.o.o.o.", "..x...x...x...x.", N, N, N, N, N),
            k("X...X...X...X...", "....X.......X...", N, N, "..x...x...x...x.", "oxoxoxoxoxoxoxox", N, N, N, N),
            k("X...X...X...X...", "....X.......X...", N, "o.o.o.o.o.o.o.o.", "..x...x...x...x.", N, "......x...x.....", N, N, N) },
        {   // EDM
            k("X...X...X...X...", "....X.......X...", "....x.......x...", "..x...x...x...x.", "..............x.", N, N, N, N, N),
            k("X...X...X...X...", "....X.......X...", "....x.......x...", "x.x.x.x.x.x.x.x.", "..x...x...x...x.", N, N, N, N, N),
            k("X...X...X...X...", "....X.......X...", N, "x.x.x.x.x.x.x.x.", "..x...x...x...x.", N, N, N, N, N) },
        {   // hip-hop (boom bap)
            k("X......x..x.....", N, "....X.......X...", "x.x.x.x.x.x.x.x.", N, N, N, N, N, N),
            k("X.....x...x..x..", N, "....X.......X...", "x.x.x.x.x.x.x.x.", N, N, N, "..o.......o.....", N, N),
            k("X......x.xX.....", "....x.......x...", "....X.......X...", "xxx.xxx.xxx.xxx.", N, N, N, N, N, N) },
        {   // ambient: sin batería
            k(), k(), k() },
        // (8.2 beta 6 · los latinos: el «shaker» es su güira o su guacharaca; la «percusión», sus congas, su llamador, su tambora,
        // su caja vallenata o su bongó; el «aro», la clave o el golpe en el aro; el «metal», el cencerro; el «ride», la campana
        // —solo en el drop, como en el montuno de la salsa—; el «cerrado» de la salsa, la cáscara del timbal)
        {   // cumbia: el bombo en 1 y 3, la guacharaca que raspa, el llamador a contratiempo y el alegre que adorna
            k("X.......X.......", N, N, N, N, "X.xxX.xxX.xxX.xx", "..x...x...x...x.", N, N, N),
            k("X.......X.....x.", "....x.......x...", N, N, N, "x.xxx.xxx.xxx.xx", "..x..xx...x..xx.", "......x.......x.", N, N),
            k("X.......X.......", N, "....x.......x...", "..o...o...o...o.", N, "X.xxX.xxX.xxX.xx", "..x...x...x..xx.", N, "x...x...x...x...", N) },
        {   // salsa (cada paso, una corchea: un compás de 16 son dos de salsa, una clave entera): la clave, el tumbao de las
            // congas, la cáscara, el güiro y, en el drop, la campana
            k("X.......X.......", N, N, "x.x.xx.xx.xx.x.x", N, "xoxoxoxoxoxoxoxo", "o.Xo..xxo.Xo..xx", "..x.x...x..x..x.", N, "X.x.X.x.X.x.X.x."),
            k("X.......X.......", N, N, "x.xx.x.xx.x.xx.x", N, "xoxoxoxoxoxoxoxo", "o.Xo..xxo.Xo..xx", "x..x..x...x.x...", N, "X.x.X.x.X.x.X.x."),
            k("X..........x....", N, N, N, N, "xoxoxoxoxoxoxoxo", "o.Xo.oxxo.Xo.oxx", "..x.x...x..x..x.", "x.x.x.x.x.x.x.x.", "X.xxX.x.X.xxX.x.") },
        {   // merengue: el bombo a negras, la güira que no para y la tambora
            k("X...X...X...X...", N, N, N, N, "X.xxX.xxX.xxX.xx", "x..x..x.x..x.xxx", "....x.......x...", N, N),
            k("X...X...X...X...", N, N, N, N, "X.x.X.xxX.x.X.xx", "..x.x.xx..x.x.xx", "x.......x.......", N, N),
            k("X...X...X...X...", "....x.......x...", N, N, N, "X.xxX.xxX.xxX.xx", "x..x..x.x.xx..x.", "....x.......x...", "x...x...x...x...", N) },
        {   // vallenato: la caja, la guacharaca y el bombo en 1 y 3
            k("X.......X.......", N, N, N, N, "X.xxX.xxX.xxX.xx", "x..x..x.x..x..x.", "......x.......x.", N, N),
            k("X.......X.......", N, N, N, N, "x.xxx.xxx.xxx.xx", "x.xx..x.x.xx..x.", "....x.......x...", N, N),
            k("X.......X...x...", N, N, N, N, "X.xxX.xxX.xxX.xx", "x..xx.x.x..xx.x.", "......x.......x.", N, N) },
        {   // bachata: el bongó (su martillo), la güira y el bombo
            k("X.......X.......", N, N, N, N, "x.x.x.xxx.x.x.xx", "xoxoxoxoxoxoxoxo", N, N, N),
            k("X.......X...X...", N, N, N, N, "x.xxx.xxx.xxx.xx", "xoxoxoxoxoxoxoxo", "......x.......x.", N, N),
            k("X.......X.......", "....x.......x...", N, N, N, "x.x.x.xxx.x.x.xx", "xoxoxoxxxoxoxoxx", N, N, N) },
        {   // dembow: bombo a negras y su golpe (el timbal o el aro en el 4 y el 7 de cada medio compás)
            k("X...X...X...X...", N, "...x..x....x..x.", "x.x.x.x.x.x.x.x.", N, N, "...x..x....x..x.", N, N, N),
            k("X...X...X...X...", "...x..x....x..x.", N, "x.o.x.o.x.o.x.o.", N, N, "..............xx", "...x..x....x..x.", N, N),
            k("X...X...X...X...", N, "...x..x....x..x.", "xxxxxxxxxxxxxxxx", "..............x.", N, "...x..x....x..x.", N, N, N) },
    };
    private static double vel(char c) { return c == 'X' ? 1 : c == 'x' ? 0.72 : c == 'o' ? 0.42 : 0; }
    /** El volumen de cada carril en la mezcla de la batería (el bombo va a 1). */
    private static final double[] MIXK = { 1, 0.5, 0.42, 0.34, 0.34, 0.3, 0.3, 0.3, 0.28, 0.26 };
    /** 8.2 beta 6 · En los latinos, la percusión manda y el bombo acompaña: el volumen de cada carril (el bombo, más flojo). */
    private static final double[] MIXK_LAT = { 0.62, 0.42, 0.4, 0.3, 0.3, 0.36, 0.5, 0.36, 0.3, 0.3 };
    private static double mixk(int g, int v) { return latino(g) ? MIXK_LAT[v] * (g == SALSA && v == K_BOMBO ? 0.7 : 1) : MIXK[v]; }
    /**
     * 8.2 beta 6 · El cierre de los latinos: en el último compás de una subida, en vez del hueco, toda la banda a la vez en tres
     * golpes (el «cierre» o el «corte» de la orquesta) y silencio hasta el drop.
     */
    static final String CIERRE = "X..X..X.........";
    /**
     * 8.2 beta 6 · La salsa lenta: sus patrones van por corcheas de salsa (un compás de 16 pasos son dos de salsa: su clave
     * entera) para canciones de 88 a 100 BPM (176–200 de salsa). Con el remix a más de 108, cada paso de sus patrones dura
     * dos semicorcheas (un patrón, dos compases): salsa a ese ritmo, no al doble.
     */
    static int div(int g, double beat) { return g == SALSA && 60 / beat > 108 ? 2 : 1; }
    /** El paso del patrón que cae en el paso st del compás b del sonido s (-1: ninguno, entre dos pasos de la salsa lenta). */
    static int pi(NovaSynth.Sonido s, int b, int st, int div) {
        if (div == 1) return st;
        int k = Math.floorMod(Math.round(s.compas) + b, 2) * 16 + st;
        return k % 2 != 0 ? -1 : k / 2;
    }
    static char en(String pat, NovaSynth.Sonido s, int b, int st, int div) { int i = pi(s, b, st, div); return i < 0 ? '.' : pat.charAt(i); }
    static boolean cierre(NovaSynth.Sonido s, int g, int b, int bars) { return (latino(g) || g == DEMBOW) && s.parte.equals("subida") && bars - b == 1; }

    /**
     * Los golpes de bombo de la batería s (s desde su principio; con beat, lo que dura un golpe), con su fuerza: para el
     * bombeo. Vacío si no es la batería.
     */
    static double[][] bombos(NovaSynth.Sonido s, double beat) {
        if (!"bateria".equals(s.t)) return new double[0][];
        int g = genero(s.forma); if (g < 0 || g == AMBIENT) return new double[0][];
        Dados dd = new Dados(g, s.var);
        String pat = KITS[g][dd.kit][K_BOMBO];
        int bars = Math.max(1, Math.round(s.compases));
        List<double[]> o = new ArrayList<>();
        double paso = beat / 4;
        for (int b = 0; b < bars; b++) {
            double e = energia(s, b + 0.5);
            for (int st = 0; st < 16; st++) {
                double v = bomboEn(s, g, dd, pat, b, st, bars, e, div(g, beat));
                if (v > 0) o.add(new double[] { (b * 16 + st) * paso + swingDe(dd, st, paso), v });
            }
        }
        return o.toArray(new double[0][]);
    }
    /** La energía en el compás b (con decimales) del sonido s: de energia a energia2. */
    static double energia(NovaSynth.Sonido s, double b) { double u = Math.max(0, Math.min(1, b / Math.max(1, s.compases))); return s.energia + (s.energia2 - s.energia) * u; }
    private static double swingDe(Dados d, int st, double paso) { return st % 2 == 1 ? d.swing * paso : 0; }
    /** 8.2 beta 3 · Los géneros que dejan el hueco antes del drop: el último compás de una subida, sin bombo. */
    static boolean hueco(int g) { return g == MELODIC || g == DEEP || g == TECHNO || g == HOUSE || g == INDUSTRIAL; }
    /** Lo fuerte que suena el bombo en el paso st del compás b (0: no suena), con sus redobles de bombo en las subidas. */
    private static double bomboEn(NovaSynth.Sonido s, int g, Dados dd, String pat, int b, int st, int bars, double e, int div) {
        String parte = s.parte;
        if (parte.equals("paron")) return 0;
        int desdeFin = bars - b;   // (1: el último compás)
        if (parte.equals("subida")) {
            if (cierre(s, g, b, bars)) return CIERRE.charAt(st) == 'X' ? 1 : 0;   // (8.2 beta 6 · el cierre de los latinos)
            if (g == FESTIVAL || g == EDM) {
                // (el redoble de bombo: negras, corcheas y en el último compás semicorcheas, cada vez más fuerte)
                if (desdeFin <= 1) return st == 15 ? 0 : 0.55 + 0.45 * st / 15.0;
                if (desdeFin <= 2) return st % 2 == 0 ? 0.6 + 0.3 * st / 16.0 : 0;
                return st % 4 == 0 ? 0.8 : 0;
            }
            if (hueco(g) && desdeFin <= 1 && bars >= 2) return 0;   // (el hueco antes del drop; 8.2 beta 3: también en las de 2 compases, y en industrial)
            if (g == HIPHOP && desdeFin <= 1) return st == 0 ? 0.9 : 0;
        }
        if (parte.equals("intro")) {
            // (8.2 beta 5 · las entradas: sin bombo hasta la subida, o con él desde el principio)
            if (s.entrada == E_AIRE || s.entrada == E_PERCU || s.entrada == E_CANCION) return 0;
            if (s.entrada == E_BOMBO && e < 0.18) return 0;
        }
        double v = vel(en(pat, s, b, st, div));
        return v;
    }

    /** El bombo: tono (Hz) al que cae, cae (s) lo que tarda en apagarse, clic y sucio (0: limpio). */
    static float[] bombo(double tono, double cae, double clic, double sucio, long seed) {
        int n = (int) (Math.min(0.9, 0.08 + cae * 4.5) * SR);
        float[] out = new float[n * 2];
        NovaSynth.Azar az = new NovaSynth.Azar(seed);
        NovaFx.Svf hpf = new NovaFx.Svf(); hpf.set(3000, 0.7);
        double ph = 0, dr = 1.4 + sucio * 5, dn = Math.tanh(dr);
        for (int i = 0; i < n; i++) {
            double t = i / (double) SR;
            double f = tono + tono * 2.8 * Math.exp(-t / 0.03);
            ph += f / SR;
            double a = Math.min(1, t / 0.0012) * (t < 0.015 ? 1 : Math.exp(-(t - 0.015) / cae));
            hpf.run(az.r());
            double v = Math.sin(2 * Math.PI * ph) * a + hpf.hp * Math.exp(-t / 0.0022) * clic;
            v = Math.tanh(v * dr) / dn * 0.92 * Math.min(1, (n - i) / (SR * 0.01));
            out[2 * i] = out[2 * i + 1] = (float) v;
        }
        return NovaSynth.pico(out, 0.92);
    }
    /** El shaker: un golpe de ruido agudo (de 6 a 9 kHz) que entra suave y se va pronto. */
    static float[] shaker(long seed) {
        int n = (int) (0.09 * SR);
        float[] out = new float[n * 2];
        NovaSynth.Azar az = new NovaSynth.Azar(seed);
        NovaFx.Svf l = new NovaFx.Svf(), r = new NovaFx.Svf(); l.set(7500, 1.3); r.set(8200, 1.3);
        for (int i = 0; i < n; i++) {
            double t = i / (double) SR, e = Math.min(1, t / 0.006) * Math.exp(-t / 0.028);
            l.run(az.r()); r.run(az.r());
            out[2 * i] = (float) (l.bp * e * 2); out[2 * i + 1] = (float) (r.bp * e * 2);
        }
        return NovaSynth.pico(out, 0.6);
    }
    /** La percusión (una conga o un tom): un tono que cae un poco, con algo de piel. */
    static float[] perc(double hz, long seed) {
        int n = (int) (0.3 * SR);
        float[] out = new float[n * 2];
        NovaSynth.Azar az = new NovaSynth.Azar(seed);
        NovaFx.Svf bp = new NovaFx.Svf(); bp.set(hz * 3, 1.2);
        double ph = 0;
        for (int i = 0; i < n; i++) {
            double t = i / (double) SR, f = hz * (1 + 0.25 * Math.exp(-t / 0.02));
            ph += f / SR;
            bp.run(az.r());
            double v = (Math.sin(2 * Math.PI * ph) * Math.exp(-t / 0.11) + bp.bp * Math.exp(-t / 0.01) * 0.5) * Math.min(1, t / 0.001);
            out[2 * i] = (float) (v * 0.9); out[2 * i + 1] = (float) (v * 1.0);
        }
        return NovaSynth.pico(out, 0.7);
    }
    /** El aro (rimshot): un clic de madera, muy corto. */
    static float[] aro(long seed) {
        int n = (int) (0.08 * SR);
        float[] out = new float[n * 2];
        NovaSynth.Azar az = new NovaSynth.Azar(seed);
        NovaFx.Svf bp = new NovaFx.Svf(); bp.set(2100, 3);
        for (int i = 0; i < n; i++) {
            double t = i / (double) SR;
            bp.run(az.r());
            double v = (bp.bp * 2.5 * Math.exp(-t / 0.006) + Math.sin(2 * Math.PI * 1700 * t) * Math.exp(-t / 0.012) * 0.6) * Math.min(1, t / 0.0005);
            out[2 * i] = out[2 * i + 1] = (float) v;
        }
        return NovaSynth.pico(out, 0.6);
    }
    /** El metal del industrial: una campana FM sucia (relación 1,41) con un golpe de ruido. */
    static float[] metal(double hz, long seed) {
        int n = (int) (0.35 * SR);
        float[] out = new float[n * 2];
        NovaSynth.Azar az = new NovaSynth.Azar(seed);
        NovaFx.Svf bl = new NovaFx.Svf(), br = new NovaFx.Svf(); bl.set(4200, 2); br.set(4600, 2);
        double pc = 0, pm = 0;
        for (int i = 0; i < n; i++) {
            double t = i / (double) SR;
            pm += hz * 1.41 / SR; pc += hz / SR;
            double idx = 5 * Math.exp(-t / 0.04);
            double fm = Math.sin(2 * Math.PI * pc + idx * Math.sin(2 * Math.PI * pm)) * Math.exp(-t / 0.09);
            bl.run(az.r()); br.run(az.r());
            double nz = Math.exp(-t / 0.02);
            double l = Math.tanh((fm + bl.bp * nz * 1.5) * 2.2), r = Math.tanh((fm + br.bp * nz * 1.5) * 2.2);
            double a = Math.min(1, t / 0.0006);
            out[2 * i] = (float) (l * a * 0.8); out[2 * i + 1] = (float) (r * a * 0.8);
        }
        return NovaSynth.pico(out, 0.7);
    }
    /** El platillo: ruido agudo largo que brilla y se va. */
    static float[] platillo(long seed) {
        int n = (int) (1.8 * SR);
        float[] out = new float[n * 2];
        NovaSynth.Azar az = new NovaSynth.Azar(seed);
        NovaFx.Svf l = new NovaFx.Svf(), r = new NovaFx.Svf(), l2 = new NovaFx.Svf(), r2 = new NovaFx.Svf();
        l.set(6000, 0.7); r.set(6400, 0.7); l2.set(11000, 0.9); r2.set(11500, 0.9);
        for (int i = 0; i < n; i++) {
            double t = i / (double) SR, e = Math.min(1, t / 0.002) * (0.35 * Math.exp(-t / 0.05) + 0.65 * Math.exp(-t / 0.55));
            l.run(az.r()); r.run(az.r()); l2.run(l.hp); r2.run(r.hp);
            out[2 * i] = (float) ((l.hp * 0.6 + l2.bp * 0.8) * e); out[2 * i + 1] = (float) ((r.hp * 0.6 + r2.bp * 0.8) * e);
        }
        return NovaSynth.pico(out, 0.55);
    }

    // (8.2 beta 6 · la percusión latina, hecha aquí con ruido, senos y filtros: nada grabado)
    /**
     * La güira (metálica, de Santo Domingo) o la guacharaca (de caña, de Colombia): un raspado, un ruido filtrado con las
     * crestas del raspador (unos 90 por segundo, la guacharaca más despacio), corto en los golpes flojos y largo en los fuertes.
     */
    static float[] guira(boolean cana, boolean largo, long seed) {
        int n = (int) ((largo ? 0.16 : 0.07) * SR);
        float[] out = new float[n * 2];
        NovaSynth.Azar az = new NovaSynth.Azar(seed);
        NovaFx.Svf l = new NovaFx.Svf(), r = new NovaFx.Svf();
        double fc = cana ? 3600 : 7200, cr = cana ? 62 : 95;
        l.set(fc, cana ? 1.6 : 1.1); r.set(fc * 1.07, cana ? 1.6 : 1.1);
        for (int i = 0; i < n; i++) {
            double t = i / (double) SR, u = t / (n / (double) SR);
            double env = Math.min(1, t / 0.004) * (largo ? (1 - u) * (1 - u) * 1.1 : Math.exp(-t / 0.022));
            double rasp = 0.55 + 0.45 * Math.max(0, Math.sin(2 * Math.PI * cr * t));
            l.run(az.r()); r.run(az.r());
            out[2 * i] = (float) (l.bp * env * rasp * 2.2); out[2 * i + 1] = (float) (r.bp * env * rasp * 2.2);
        }
        return NovaSynth.pico(out, 0.6);
    }
    /**
     * Un tambor de mano (conga, llamador, tambora, caja vallenata, bongó): su parche (un tono que cae un poco, con su segundo
     * modo) y el golpe de la mano; seco (slap) con más mano y menos tono.
     */
    static float[] mano(double hz, double cae, boolean seco, long seed) {
        int n = (int) ((cae * 4 + 0.03) * SR);
        float[] out = new float[n * 2];
        NovaSynth.Azar az = new NovaSynth.Azar(seed);
        NovaFx.Svf bp = new NovaFx.Svf(); bp.set(seco ? 3200 : hz * 4, seco ? 0.9 : 1.4);
        double p1 = 0, p2 = 0;
        for (int i = 0; i < n; i++) {
            double t = i / (double) SR, f = hz * (1 + 0.12 * Math.exp(-t / 0.015));
            p1 += f / SR; p2 += f * 1.59 / SR;
            bp.run(az.r());
            double tono = (Math.sin(2 * Math.PI * p1) + 0.35 * Math.sin(2 * Math.PI * p2) * Math.exp(-t / (cae * 0.4))) * Math.exp(-t / cae);
            double v = (tono * (seco ? 0.45 : 1) + bp.bp * Math.exp(-t / (seco ? 0.018 : 0.006)) * (seco ? 2.2 : 0.7)) * Math.min(1, t / 0.0008);
            out[2 * i] = (float) v; out[2 * i + 1] = (float) (v * 0.94);
        }
        return NovaSynth.pico(out, 0.7);
    }
    /** La clave (o el golpe de madera): dos palos, un tono agudo muy corto. */
    static float[] clave(double hz, long seed) {
        int n = (int) (0.09 * SR);
        float[] out = new float[n * 2];
        for (int i = 0; i < n; i++) {
            double t = i / (double) SR;
            double v = (Math.sin(2 * Math.PI * hz * t) + 0.2 * Math.sin(2 * Math.PI * hz * 2.7 * t)) * Math.exp(-t / 0.022) * Math.min(1, t / 0.0004);
            out[2 * i] = out[2 * i + 1] = (float) v;
        }
        return NovaSynth.pico(out, 0.6);
    }
    /** El cencerro o la campana del bongosero: dos tonos cuadrados que no casan, con un filtro de banda; la campana, más larga. */
    static float[] cencerro(double hz, boolean campana, long seed) {
        int n = (int) ((campana ? 0.35 : 0.22) * SR);
        float[] out = new float[n * 2];
        NovaFx.Svf bp = new NovaFx.Svf(); bp.set(hz * 1.7, 2.2);
        double p1 = 0, p2 = 0;
        for (int i = 0; i < n; i++) {
            double t = i / (double) SR;
            p1 += hz / SR; p2 += hz * 1.48 / SR;
            double sq = ((p1 % 1) < 0.5 ? 1 : -1) + ((p2 % 1) < 0.5 ? 1 : -1);
            bp.run(sq);
            double e = Math.min(1, t / 0.0005) * (0.6 * Math.exp(-t / 0.012) + 0.4 * Math.exp(-t / (campana ? 0.12 : 0.06)));
            out[2 * i] = (float) (bp.bp * e); out[2 * i + 1] = (float) (bp.bp * e * 0.96);
        }
        return NovaSynth.pico(out, 0.55);
    }
    /** La cáscara (el lado del timbal): un golpe de madera y metal, seco. */
    static float[] cascara(long seed) {
        int n = (int) (0.07 * SR);
        float[] out = new float[n * 2];
        NovaSynth.Azar az = new NovaSynth.Azar(seed);
        NovaFx.Svf bp = new NovaFx.Svf(); bp.set(4200, 2.5);
        for (int i = 0; i < n; i++) {
            double t = i / (double) SR;
            bp.run(az.r());
            double v = (bp.bp * 1.6 * Math.exp(-t / 0.008) + Math.sin(2 * Math.PI * 1250 * t) * Math.exp(-t / 0.015) * 0.5) * Math.min(1, t / 0.0004);
            out[2 * i] = out[2 * i + 1] = (float) v;
        }
        return NovaSynth.pico(out, 0.55);
    }

    /**
     * La batería: su kit del género (lo eligen los dados) compás a compás, según su papel y su energía: en la intro entra
     * poco a poco; en la subida, más charles y (en festival y EDM) el redoble de bombo, o el hueco antes del drop; en el
     * drop, todo, con su platillo al entrar y un remate al acabar cada frase de 8; en el final se va quedando en el bombo.
     * Las palmas y la caja solo si s.palmas (la canción ya no lleva su batería: si no, sobran). Con sala en melodic, deep
     * e industrial.
     */
    static float[] bateria(NovaSynth.Sonido s, double beat, long seed) { return bateria(s, beat, seed, -1); }
    /** (solo: un carril suelto, K_BOMBO…, para las pruebas; -1 todos) */
    static float[] bateria(NovaSynth.Sonido s, double beat, long seed, int solo) {
        int g = genero(s.forma);
        int bars = Math.max(1, Math.round(s.compases));
        double paso = beat / 4, dur = bars * 4 * beat;
        float[] out = new float[(int) Math.ceil((dur + 2.2) * SR) * 2];
        if (g < 0 || g == AMBIENT) return out;
        Dados dd = new Dados(g, s.var);
        // (8.2 beta 3 · otra variante: los demás carriles de otro de sus kits; el bombo, el de siempre)
        String[] pt = KITS[g][dd.kit];
        if (s.alt != 0) { pt = KITS[g][Math.floorMod(dd.kit + s.alt, KITS[g].length)].clone(); pt[K_BOMBO] = KITS[g][dd.kit][K_BOMBO]; }
        boolean sucio = g == INDUSTRIAL;
        float[][] snd = new float[NK][];
        snd[K_BOMBO] = bombo(dd.tonoBombo, g == INDUSTRIAL ? 0.22 : g == DEEP ? 0.22 : g == HIPHOP ? 0.28 : g == FESTIVAL || g == EDM ? 0.19 : 0.16,
            g == FESTIVAL || g == EDM ? 0.55 : g == INDUSTRIAL ? 0.45 : 0.3, sucio ? 0.8 : g == FESTIVAL || g == EDM ? 0.35 : 0.1, seed + 1);
        // (el bombo, aparte: cada golpe corta la cola del de antes, como en una caja de ritmos)
        float[] kb = new float[out.length]; int kLast = -1;
        snd[K_PALMAS] = NovaSynth.palmas(seed + 2);
        snd[K_CAJA] = NovaSynth.caja(seed + 3);
        snd[K_CERRADO] = NovaSynth.charles(false, seed + 4);
        snd[K_ABIERTO] = NovaSynth.charles(true, seed + 5);
        snd[K_SHAKER] = shaker(seed + 6);
        snd[K_PERC] = perc(g == DEEP ? 205 : 170, seed + 7);
        snd[K_ARO] = aro(seed + 8);
        snd[K_METAL] = metal(310 + 40 * dd.brillo, seed + 9);
        snd[K_RIDE] = NovaSynth.charles(true, seed + 10);
        float[] perc2 = g == DEEP ? perc(150, seed + 11) : null;
        // (8.2 beta 6 · la percusión de cada latino; en la salsa, el «X» de las congas es su golpe seco —slap— y el bongó de la
        // bachata alterna sus dos parches, como el martillo)
        float[] percX = null, guiraL = null;
        if (latino(g) || g == DEMBOW) {
            boolean cana = g == CUMBIA || g == VALLENATO;
            snd[K_SHAKER] = guira(cana, false, seed + 6);
            guiraL = guira(cana, true, seed + 14);
            switch (g) {
                case CUMBIA: snd[K_PERC] = mano(235, 0.09, false, seed + 7); perc2 = mano(180, 0.12, false, seed + 11); break;
                case SALSA: snd[K_PERC] = mano(205, 0.11, false, seed + 7); perc2 = mano(165, 0.13, false, seed + 11); percX = mano(330, 0.05, true, seed + 15); break;
                case MERENGUE: snd[K_PERC] = mano(150, 0.1, false, seed + 7); perc2 = mano(240, 0.05, true, seed + 11); break;
                case VALLENATO: snd[K_PERC] = mano(190, 0.08, false, seed + 7); perc2 = mano(270, 0.05, true, seed + 11); break;
                case BACHATA: snd[K_PERC] = mano(390, 0.06, false, seed + 7); perc2 = mano(290, 0.08, false, seed + 11); break;
                default: snd[K_PERC] = mano(310, 0.07, true, seed + 7); perc2 = null;   // (dembow: el timbal)
            }
            snd[K_ARO] = g == SALSA ? clave(2500, seed + 8) : g == DEMBOW ? aro(seed + 8) : clave(1900, seed + 8);
            snd[K_METAL] = cencerro(g == SALSA ? 560 : 620 + 60 * dd.brillo, false, seed + 9);
            snd[K_RIDE] = cencerro(g == SALSA ? 760 : 700, true, seed + 10);
            if (g == SALSA) snd[K_CERRADO] = cascara(seed + 4);
        }
        float[] crash = platillo(seed + 12);
        if (sucio) for (int k : new int[] { K_CERRADO, K_ABIERTO, K_PALMAS, K_CAJA }) { float[] x = snd[k]; for (int i = 0; i < x.length; i++) x[i] = (float) Math.tanh(x[i] * 2.5) * 0.7f; }
        NovaSynth.Azar az = new NovaSynth.Azar(seed + 13);
        // (la sala de las palmas, la percusión y los metales)
        double sala = g == MELODIC ? 0.3 : g == DEEP ? 0.22 : g == INDUSTRIAL ? 0.34 : g == FESTIVAL || g == EDM ? 0.14 : g == HOUSE ? 0.12 : latino(g) ? 0.1 : 0.08;
        float[] wet = new float[out.length];
        String parte = s.parte;
        boolean drop = parte.equals("drop"), intro = parte.equals("intro"), sube = parte.equals("subida"), fin = parte.equals("final");
        // (8.2 beta 5 · las entradas: en «aire», sin batería; en «percusion», todo menos el bombo, y antes de tiempo; en «filtro»
        // y «golpe», todo desde el principio. En «cancion» la banda no toca en la intro: suena la de tu canción)
        if (entra(s, E_AIRE)) return out;
        boolean percu = entra(s, E_PERCU);
        // (en «percusion», sin bombo que la sostenga: si su kit no lleva shaker o percusión, se los pone —siempre en su
        // sitio del compás, con sus dados— y suben un poco los charles)
        if (percu) {
            pt = pt.clone();
            String[] sh = { "x.o.x.o.x.o.x.o.", "o.x.o.x.o.x.o.xo", "xoxoxoxoxoxoxoxo" }, pc = { "..x...x.x..x..x.", "...x..x....x.x..", "..x..x....x..x.." };
            if (pt[K_SHAKER].replace(".", "").replace("-", "").isEmpty()) pt[K_SHAKER] = sh[(int) Math.floorMod(s.var, 3L)];
            if (pt[K_PERC].replace(".", "").replace("-", "").isEmpty()) pt[K_PERC] = pc[(int) Math.floorMod(s.var / 3, 3L)];
        }
        final boolean lat = latino(g) || g == DEMBOW;
        final int dv = div(g, beat);
        for (int b = 0; b < bars; b++) {
            double e = eDe(s, energia(s, b + 0.5));
            boolean ultimoDeFrase = drop && ((s.compas0 + b) % 8 == 7);
            final boolean cierra = cierre(s, g, b, bars);
            for (int st = 0; st < 16; st++) {
                double t = (b * 16 + st) * paso + swingDe(dd, st, paso);
                int at = (int) Math.round(t * SR);
                for (int v = 0; v < NK; v++) {
                    if (solo >= 0 && v != solo) continue;
                    double a;
                    if (v == K_BOMBO) a = bomboEn(s, g, dd, pt[v], b, st, bars, e, dv);
                    else {
                        a = vel(en(pt[v], s, b, st, dv));
                        // (8.2 beta 6 · el cierre de los latinos: la percusión, todos a la vez en sus tres golpes, nada más)
                        if (cierra) a = CIERRE.charAt(st) == 'X' && (v == K_PERC || v == K_ARO || v == K_METAL || v == K_SHAKER) ? 1 : 0;
                        if (a <= 0) continue;
                        if (parte.equals("paron")) { if (!(g == DEEP && v == K_SHAKER) && !(g == MELODIC && v == K_RIDE)) continue; a *= 0.6; }
                        // (lo que entra con la energía: los charles primero; las palmas, la percusión y los metales, después)
                        double need = v == K_CERRADO || v == K_SHAKER ? 0.2 : v == K_ABIERTO ? 0.42 : v == K_RIDE ? 0.8 : 0.55;
                        // (8.2 beta 6 · en los latinos, la güira y la percusión entran primero, y la clave enseguida)
                        if (lat) need = v == K_SHAKER || v == K_PERC ? 0.15 : v == K_ARO ? 0.3 : v == K_CERRADO ? 0.35 : v == K_RIDE ? 0.8 : 0.5;
                        if (percu) need = v == K_ABIERTO ? 0.3 : v == K_PALMAS || v == K_CAJA ? 0.32 : v == K_RIDE ? 1.1 : 0;
                        if (cierra) need = 0;
                        if ((intro || fin || sube) && e < need) continue;
                        if (!drop && (v == K_RIDE)) continue;
                        if ((v == K_PALMAS || v == K_CAJA) && !s.palmas) continue;
                        if (sube && (v == K_PALMAS || v == K_CAJA) && bars - b <= 2 && (g == FESTIVAL || g == EDM)) continue;   // (ahí va el redoble)
                        if (v == K_CERRADO && sube) a = Math.min(1, a * (0.8 + 0.5 * e));
                    }
                    if (a <= 0) continue;
                    a *= mixk(g, v) * (0.9 + 0.1 * az.u());
                    if (percu && (v == K_CERRADO || v == K_ABIERTO || v == K_SHAKER || v == K_PERC)) a *= 1.35;
                    if (v == K_BOMBO) {
                        if (kLast >= 0) {
                            int f = Math.min(220, Math.max(0, kb.length / 2 - at));
                            for (int i = 0; i < f; i++) { float w = 1 - (i + 1) / (float) (f + 1); kb[2 * (at + i)] *= w; kb[2 * (at + i) + 1] *= w; }
                            for (int i = at + f; i < Math.min(kb.length / 2, kLast + snd[K_BOMBO].length / 2); i++) { kb[2 * i] = 0; kb[2 * i + 1] = 0; }
                        }
                        NovaSynth.suma(kb, snd[K_BOMBO], at, a); kLast = at;
                        continue;
                    }
                    float[] x = v == K_PERC && perc2 != null && st % 8 >= 4 ? perc2 : snd[v];
                    if (lat && v == K_PERC) {
                        // (8.2 beta 6 · los latinos: la salsa, su slap en las «X» y el tono grave en las abiertas del final de su compás;
                        // la bachata, su martillo de parche en parche; los demás, el parche grave en los golpes flojos)
                        char pc = en(pt[v], s, b, st, dv); int ps = Math.max(0, pi(s, b, st, dv));
                        x = g == SALSA ? (pc == 'X' ? percX : ps % 8 >= 6 && perc2 != null ? perc2 : snd[v])
                            : g == BACHATA ? (st % 2 == 1 && perc2 != null ? perc2 : snd[v])
                            : pc == 'o' && perc2 != null ? perc2 : snd[v];
                    }
                    // (la güira: larga en el golpe fuerte de cada negra)
                    if (lat && guiraL != null && v == K_SHAKER && st % 4 == 0 && en(pt[v], s, b, st, dv) == 'X') x = guiraL;
                    NovaSynth.suma(out, x, at, a);
                    if (v == K_PALMAS || v == K_PERC || v == K_METAL || v == K_ARO || v == K_CAJA) NovaSynth.suma(wet, x, at, a);
                }
                if (ultimoDeFrase && st >= 12 && lat && solo < 0) {
                    // (8.2 beta 6 · en los latinos, el remate de cada frase, con las manos)
                    NovaSynth.suma(out, st % 2 == 0 ? snd[K_PERC] : perc2 != null ? perc2 : snd[K_PERC], at, (0.3 + 0.1 * (st - 12)) * mixk(g, K_PERC));
                } else if (ultimoDeFrase && st >= 12 && s.palmas && g != HIPHOP && solo < 0) {
                    double a = (0.25 + 0.12 * (st - 12)) * MIXK[K_PALMAS];
                    NovaSynth.suma(out, g == FESTIVAL || g == EDM || g == INDUSTRIAL ? snd[K_CAJA] : snd[K_PALMAS], at, a);
                }
            }
            // (el platillo al entrar en el drop; 8.2 beta 5: y el golpe de la entrada «golpe», con su bombo)
            if (drop && b == 0 && s.compas0 == 0 && dd.crash && solo < 0) NovaSynth.suma(out, crash, 0, 0.42);
            if (entra(s, E_GOLPE) && b == 0 && s.compas0 == 0 && solo < 0) NovaSynth.suma(out, crash, 0, 0.5);
        }
        // (8.2 beta 3 · en festival y EDM, el redoble de bombo va perdiendo sus graves en sus 2 últimos compases —un filtro
        // que sube, como en los temas de festival—: así el drop entra con todo su bombo y su bajo)
        if (sube && (g == FESTIVAL || g == EDM)) {
            int nb = Math.min(2, bars);
            int a0 = (int) Math.round((bars - nb) * 16 * paso * SR), a1 = (int) Math.round(bars * 16 * paso * SR);
            NovaFx.Svf fl = new NovaFx.Svf(), fr = new NovaFx.Svf();
            for (int i = a0; i < kb.length / 2; i++) {
                if ((i - a0) % 32 == 0) { double u = Math.min(1, (i - a0) / (double) Math.max(1, a1 - a0)); double f = 30 * Math.pow(400 / 30.0, u * u); fl.set(f, 0.7); fr.set(f, 0.7); }
                fl.run(kb[2 * i]); fr.run(kb[2 * i + 1]);
                kb[2 * i] = (float) fl.hp; kb[2 * i + 1] = (float) fr.hp;
            }
        }
        for (int i = 0; i < out.length; i++) out[i] += kb[i];
        if (sala > 0) {
            NovaFx.Fdn rv = new NovaFx.Fdn(g == INDUSTRIAL ? 1.4 : 1.0); rv.tiempo(g == INDUSTRIAL ? 2.2 : 1.3, 0.5);
            for (int i = 0; i < out.length / 2; i++) { rv.run(wet[2 * i], wet[2 * i + 1]); out[2 * i] += (float) (rv.oL * sala); out[2 * i + 1] += (float) (rv.oR * sala); }
        }
        return out;
    }

    // ======================================================================================== 3 · los acordes de la canción
    /** El acorde del golpe j (0–23): el de la canción; si no se sabe, el último que se supo; si ninguno, la tónica de su tono. */
    static int acorde(NovaSynth.Sonido s, int j) {
        if (s.ac != null && s.ac.length > 0) {
            for (int q = Math.min(j, s.ac.length - 1); q >= 0; q--) if (s.ac[q] >= 0) return s.ac[q];
            for (byte c : s.ac) if (c >= 0) return c;
        }
        return s.tono >= 0 ? s.tono : 21;
    }
    /** La raíz del acorde c en la octava de base (midi). */
    static int raiz(int c, int base) { int pc = ((c % 12) + 12) % 12; return base + ((pc - base % 12) + 12) % 12; }
    /** Las notas del acorde c (tres, o cuatro con séptima), sin colocar. */
    static int[] notas(int c, boolean sept) {
        int r = ((c % 12) + 12) % 12; boolean menor = c >= 12;
        return sept ? new int[] { r, r + (menor ? 3 : 4), r + 7, r + (menor ? 10 : 11) } : new int[] { r, r + (menor ? 3 : 4), r + 7 };
    }
    /** El acorde c colocado cerca de centro (midi): la inversión que menos se mueve (así los acordes se enlazan). */
    static int[] voz(int c, boolean sept, double centro) {
        int[] pc = notas(c, sept);
        int[] best = null; double bd = 1e9;
        for (int inv = 0; inv < pc.length; inv++) for (int oct = 3; oct <= 6; oct++) {
            int[] v = new int[pc.length];
            for (int i = 0; i < pc.length; i++) { int x = pc[(i + inv) % pc.length] + 12 * oct; if (i > 0) while (x <= v[i - 1]) x += 12; v[i] = x; }
            double m = 0; for (int x : v) m += x; m /= v.length;
            double d = Math.abs(m - centro) + 0.15 * (v[v.length - 1] - v[0]);
            if (d < bd) { bd = d; best = v; }
        }
        return best;
    }
    /** Los tramos de acordes del sonido: {golpe de inicio, golpes que dura, acorde}, cada cambio (como mucho, cada medio compás). */
    static List<int[]> tramos(NovaSynth.Sonido s) {
        int nb = Math.max(1, Math.round(s.compases * 4));
        List<int[]> o = new ArrayList<>();
        int a = 0, c = acorde(s, 0);
        for (int j = 2; j <= nb; j += 2) {
            int cj = j < nb ? acorde(s, j) : -99;
            if (cj != c) { o.add(new int[] { a, j - a, c }); a = j; c = cj; }
        }
        return o;
    }

    // ======================================================================================== 4 · el bajo
    // ('R' la raíz, 'O' una octava arriba, 'F' la quinta, '-' sigue sonando la de antes, '.' nada; 8.2 beta 6: 'A' la raíz del
    // acorde que viene —el tumbao de la salsa se adelanta—, la del siguiente medio compás)
    static final String[][] BAJOS = {
        { ".RRR.RRR.RRR.RRR", "..RR..RR..RR..RO", ".R.R.R.R.R.R.ROR" },     // melodic: rodante
        { "..R-..R-..R-..R-", "R---R---R---R---", "..RO..RO..RO..RO" },     // festival: a contratiempo o largo con bombeo
        { "R-.R..R.....R.F.", "..R-..R-..R-..RF", "R-.R-.R...R-.O.." },     // deep: cálido y sincopado
        { ".RRR.RRR.RRR.RRR", "..R...R...R...R.", ".R.R.R.R.R.R.R.R" },     // industrial: retumbo
        { ".RRR.RRR.RRR.RRR", "..R...R...R...R.", ".R.RR.R.R.RR.R.R" },     // techno
        { "..R-..R-..R-..R-", "R..R..R.R..R..R.", "..R-..R-..RO..R-" },     // house
        { "..R-..R-..R-..R-", "R---R---R---R---", "..RO..RO..RO..RO" },     // edm
        { "R------.r.R-----", "R-----R---R-----", "R------R--R--R--" },     // hip-hop: 808 con el bombo
        { "R---------------", "R---------------", "R---------------" },     // ambient: largo y suave
        { "R-..F-..R-..F-..", "R..RF...R..RF...", "R-.R..F.R-.R..F." },     // cumbia: raíz y quinta, con su saltito
        { "R..R..A-...R..A-", "R..F..A-...R..A-", "R..R..A-R..F..A-" },     // salsa: el tumbao (en el 2 y medio y en el 4, adelantado)
        { "R...F...R...F...", "R..RF..FR..RF..F", "R.R.F.F.R.R.F.FO" },     // merengue
        { "R...F...R...F...", "R..FR...R..FR...", "R-..F-.FR-..F-.F" },     // vallenato
        { "R..R..F.R..R..F.", "R-.R-.F-R-.R-.F-", "R...R.F.R...R.FO" },     // bachata: sincopado
        { "R------.R--R----", "R-----R-R-------", "R------R--R--R--" },     // dembow: 808 con el bombo
    };
    static final int[] BASE_BAJO = { 33, 36, 36, 31, 33, 36, 36, 31, 31, 33, 33, 33, 33, 33, 31 };

    static NovaSynth.Patch patchBajo(int g, Dados d) {
        NovaSynth.Patch p = new NovaSynth.Patch();
        switch (g) {
            case MELODIC: case TECHNO:
                p.osc = NovaSynth.SIERRA; p.osc2 = NovaSynth.CUADRADA; p.semi2 = 0; p.mezcla2 = 0.4f; p.pulso = 0.5f;
                p.corte = (float) (g == TECHNO ? 260 : 320 + 160 * d.brillo); p.reso = 1.1f; p.envF = 1.6f; p.fa = 0.001f; p.fd = 0.09f; p.fs = 0; p.fr = 0.05f;
                p.a = 0.002f; p.d = 0.12f; p.s = 0.35f; p.r = 0.04f; p.satura = 0.25f; p.vol = 0.6f; break;
            case FESTIVAL: case EDM:
                p.osc = NovaSynth.SIERRA; p.voces = 3; p.desafina = 0.14f; p.abre = 0.3f; p.osc2 = NovaSynth.SENO; p.semi2 = -12; p.mezcla2 = 0.9f;
                p.corte = (float) (700 + 900 * d.brillo); p.reso = 0.9f; p.envF = 1.2f; p.fa = 0.002f; p.fd = 0.2f; p.fs = 0.2f; p.fr = 0.1f;
                p.a = 0.003f; p.d = 0.3f; p.s = 0.75f; p.r = 0.06f; p.satura = 0.35f; p.vol = 0.55f; break;
            case DEEP: case HOUSE:
                p.osc = NovaSynth.TRIANGULO; p.osc2 = NovaSynth.SENO; p.semi2 = -12; p.mezcla2 = 0.7f;
                p.corte = (float) (650 + 400 * d.brillo); p.reso = 0.8f; p.envF = 0.9f; p.fa = 0.002f; p.fd = 0.18f; p.fs = 0.25f; p.fr = 0.08f;
                p.a = 0.004f; p.d = 0.25f; p.s = 0.6f; p.r = 0.07f; p.satura = 0.15f; p.vol = 0.62f; break;
            case INDUSTRIAL:
                p.osc = NovaSynth.SIERRA; p.osc2 = NovaSynth.SENO; p.semi2 = -12; p.mezcla2 = 1.0f;
                p.corte = 230; p.reso = 1.3f; p.envF = 1.2f; p.fa = 0.001f; p.fd = 0.1f; p.fs = 0; p.fr = 0.05f;
                p.a = 0.002f; p.d = 0.15f; p.s = 0.4f; p.r = 0.05f; p.satura = 0.9f; p.vol = 0.55f; break;
            case HIPHOP: case DEMBOW:
                p.osc = NovaSynth.SENO; p.osc2 = NovaSynth.TRIANGULO; p.semi2 = 12; p.mezcla2 = 0.12f;
                p.corte = 2000; p.a = 0.003f; p.d = 0.9f; p.s = 0.55f; p.r = 0.12f; p.satura = 0.45f; p.vol = 0.7f; break;
            case SALSA:   // (8.2 beta 6 · el baby bass: redondo, con su golpe de dedo)
                p.osc = NovaSynth.SENO; p.osc2 = NovaSynth.TRIANGULO; p.semi2 = 0; p.mezcla2 = 0.5f;
                p.corte = (float) (700 + 300 * d.brillo); p.reso = 0.7f; p.envF = 0.8f; p.fa = 0.002f; p.fd = 0.12f; p.fs = 0.2f; p.fr = 0.1f;
                p.a = 0.006f; p.d = 0.5f; p.s = 0.5f; p.r = 0.1f; p.satura = 0.12f; p.vol = 0.66f; break;
            case CUMBIA: case MERENGUE: case VALLENATO: case BACHATA:   // (8.2 beta 6 · el bajo eléctrico, con su púa)
                p.osc = NovaSynth.TRIANGULO; p.osc2 = NovaSynth.SIERRA; p.semi2 = 0; p.mezcla2 = 0.25f;
                p.corte = (float) (850 + 400 * d.brillo); p.reso = 0.8f; p.envF = 1.0f; p.fa = 0.001f; p.fd = 0.1f; p.fs = 0.15f; p.fr = 0.06f;
                p.a = 0.003f; p.d = 0.3f; p.s = 0.45f; p.r = 0.06f; p.satura = 0.12f; p.vol = 0.62f; break;
            default:   // ambient
                p.osc = NovaSynth.SENO; p.osc2 = NovaSynth.TRIANGULO; p.semi2 = 12; p.mezcla2 = 0.1f;
                p.corte = 900; p.a = 0.6f; p.d = 1f; p.s = 0.9f; p.r = 1.2f; p.vol = 0.45f;
        }
        return p;
    }

    /**
     * El bajo: el patrón del género (lo eligen los dados) en la raíz del acorde de cada golpe. Fuera en la pausa y en el
     * último compás de una subida (el hueco antes del drop); en la intro entra a mitad; en el final se va antes que el bombo.
     */
    static float[] bajo(NovaSynth.Sonido s, double beat, long seed) {
        int g = genero(s.forma);
        int bars = Math.max(1, Math.round(s.compases));
        double paso = beat / 4, dur = bars * 4 * beat;
        float[] out = new float[(int) Math.ceil((dur + 1.5) * SR) * 2];
        if (g < 0) return out;
        Dados dd = new Dados(g, s.var);
        String pat = BAJOS[g][Math.floorMod(dd.bajo + s.alt, BAJOS[g].length)];   // (8.2 beta 3 · otra variante: otro bajo)
        NovaSynth.Patch base = patchBajo(g, dd);
        String parte = s.parte;
        if (parte.equals("paron") && g != AMBIENT) return out;
        int nst = bars * 16, nb = Math.max(1, Math.round(s.compases * 4));
        for (int k = 0; k < nst; k++) {
            int b = k / 16, st = k % 16;
            final int dv = div(g, beat), ip = pi(s, b, st, dv);
            char c = ip < 0 ? '.' : pat.charAt(ip);
            // (8.2 beta 6 · el cierre de los latinos: el bajo, con la banda, en sus tres golpes)
            final boolean cierra = cierre(s, g, b, bars);
            if (cierra) c = CIERRE.charAt(st) == 'X' ? 'R' : '.';
            if (c == '.' || c == '-') continue;
            double e = energia(s, b + st / 16.0);
            if (parte.equals("intro") && eDe(s, e) < (s.entrada == E_AIRE ? 0.62 : 0.45)) continue;   // (8.2 beta 5: en «aire», más tarde)
            if (parte.equals("final") && e < 0.35) continue;
            if (!cierra && parte.equals("subida") && bars - b <= (bars >= 2 ? 1 : 0)) continue;   // (8.2 beta 3: también en las de 2 compases)
            // (lo que dura: hasta la siguiente nota o el siguiente silencio, como mucho lo que diga el patrón)
            int len = 1; while (!cierra && ip >= 0 && ip + len < 16 && pat.charAt(ip + len) == '-') len++;
            if (!cierra) len *= dv;
            int j = (int) Math.floor((k * paso) / beat);
            if (c == 'A') j = Math.min(nb - 1, (k / (8 * dv) + 1) * 2 * dv);   // (el acorde del siguiente medio compás de salsa)
            int ch = acorde(s, j);
            int r = raiz(ch, BASE_BAJO[g]);
            int m = c == 'O' ? r + 12 : c == 'F' ? r + 7 : r;
            if (c == 'r') m = r;
            double gate = len * paso * (len == 1 ? 0.7 : 0.92);
            double vel = c == 'r' ? 0.75 : 1;
            NovaSynth.Patch p = base;
            if (g == HIPHOP || g == DEMBOW) {
                float[] nt = ochoCeroOcho(NovaSynth.hz(m), gate, seed + k);
                NovaSynth.suma(out, nt, (int) Math.round((k * paso + swingDe(dd, st, paso)) * SR), vel * 0.75);
                continue;
            }
            float[] nt = NovaSynth.nota(p, NovaSynth.hz(m), NovaSynth.hz(m), gate, seed + k * 131L);
            NovaSynth.suma(out, nt, (int) Math.round((k * paso + swingDe(dd, st, paso)) * SR), vel);
        }
        // (mono: el bajo va en el centro)
        for (int i = 0; i < out.length / 2; i++) { float v = (out[2 * i] + out[2 * i + 1]) * 0.5f; out[2 * i] = v; out[2 * i + 1] = v; }
        return out;
    }
    /** El 808 del hip-hop: un seno que entra un poco más agudo y cae a su nota, algo saturado, largo. */
    static float[] ochoCeroOcho(double hz, double gate, long seed) {
        int n = (int) Math.round((gate + 0.12) * SR);
        float[] out = new float[n * 2];
        double ph = 0;
        for (int i = 0; i < n; i++) {
            double t = i / (double) SR;
            double f = hz * (1 + 0.6 * Math.exp(-t / 0.025));
            ph += f / SR;
            double e = Math.min(1, t / 0.003) * Math.exp(-t / Math.max(0.3, gate * 1.2)) * (t > gate ? Math.max(0, 1 - (t - gate) / 0.12) : 1);
            double v = Math.tanh(Math.sin(2 * Math.PI * ph) * 1.8) / Math.tanh(1.8) * e;
            out[2 * i] = out[2 * i + 1] = (float) v;
        }
        return out;
    }

    /**
     * 8.2 beta 6 · Una cuerda pulsada (la guitarra y el requinto de la bachata): Karplus-Strong, un poco de ruido que se repite
     * a su tono y se va apagando; brillo, de 0 (con la yema) a 1 (con púa). Se apaga al acabar dur.
     */
    static float[] cuerda(double hz, double dur, double brillo, long seed) {
        int n = (int) Math.round((dur + 0.06) * SR);
        double per = SR / hz - 0.5;   // (el promedio de dos muestras retrasa media)
        int D = Math.max(2, (int) Math.floor(per));
        double fr = per - D, ap = (1 - fr) / (1 + fr), apX = 0, apY = 0;   // (y el resto, con un paso-todo: así afina)
        float[] buf = new float[D + 1];
        NovaSynth.Azar az = new NovaSynth.Azar(seed);
        double lp = 0, c = 0.15 + 0.7 * brillo;
        for (int i = 0; i < D; i++) { lp += c * (az.r() - lp); buf[i] = (float) lp; }
        double m = 0; for (int i = 0; i < D; i++) m += buf[i]; m /= D; for (int i = 0; i < D; i++) buf[i] -= (float) m;
        double t60 = 1.2 + 1.2 * (1 - brillo), dec = Math.pow(0.001, 1 / (t60 * hz));
        float[] out = new float[n * 2];
        int w = 0; double prev = buf[0];
        NovaFx.Svf cuerpo = new NovaFx.Svf(); cuerpo.set(200, 1.2);
        for (int i = 0; i < n; i++) {
            double y = buf[w];
            double avg = (y + prev) * 0.5 * dec; prev = y;
            double z = ap * avg + apX - ap * apY; apX = avg; apY = z;
            buf[w] = (float) z; w = (w + 1) % D;
            cuerpo.run(y);
            double t = i / (double) SR, g = t > dur ? Math.max(0, 1 - (t - dur) / 0.06) : 1;
            double v = (y + cuerpo.bp * 0.35) * g;
            out[2 * i] = (float) v; out[2 * i + 1] = (float) (v * 0.97);
        }
        return NovaSynth.pico(out, 0.7);
    }

    // ======================================================================================== 5 · los acordes
    // (los golpes de acorde: 'x' toca, '.' nada; 16 pasos por compás)
    static final String[][] GOLPES = {
        { "", "", "" },                                                         // melodic: colchón
        { "..x...x...x...x.", "", "x..x..x.x..x..x." },                         // festival: supersierras a contratiempo, largas o sincopadas
        { "..x..x....x..x..", "...x......x..x..", "x..x......x....." },         // deep: órgano/piano sincopado
        { "", "", "" },                                                         // industrial: dron
        { "......x.......x.", "...x......x.....", "..x.......x....." },         // techno: acorde dub con eco
        { "x..x..x...x..x..", "..x...x...x...x.", "x.....x...x....." },         // house: piano
        { "..x...x...x...x.", "", "x..x..x.x..x..x." },                         // edm
        { "", "", "" },                                                         // hip-hop: piano eléctrico largo
        { "", "", "" },                                                         // ambient: colchón
        { "..x...x...x...x.", "..x.x.x...x.x.x.", "x.x...x.x.x...x." },         // cumbia: el teclado a contratiempo
        { "x.x..x.x.x..x.x.", "x..x.x.x..x.x.x.", ".x.x.x..x.x.x.x." },         // salsa: el piano del montuno
        { "x.x.x.x.x.x.x.x.", "..x...x...x...x.", "x..x..x.x..x..x." },         // merengue: el acordeón
        { "..x...x...x...x.", "x..x..x...x..x..", "..xx..xx..xx..xx" },         // vallenato: el acordeón
        { "x..x..x.x..x..x.", "x.x..x..x.x..x..", "x...x.x.x...x.x." },         // bachata: la guitarra rasgueada
        { "..x...x...x...x.", "x..x..x...x..x..", "" },                         // dembow: pluck, o largo
    };

    /**
     * Los acordes: el colchón (melodic, ambient y, en las pausas, todos), las supersierras (festival y EDM), el órgano o
     * el piano sincopados (deep y house), el acorde dub con eco (techno), el dron (industrial) o el piano eléctrico largo
     * (hip-hop), siempre en los acordes de la canción y enlazados (cada uno, cerca del anterior).
     */
    static float[] acordes(NovaSynth.Sonido s, double beat, long seed) {
        int g = genero(s.forma);
        int bars = Math.max(1, Math.round(s.compases));
        double paso = beat / 4, dur = bars * 4 * beat;
        float[] out = new float[(int) Math.ceil((dur + 3) * SR) * 2];
        if (g < 0) return out;
        Dados dd = new Dados(g, s.var);
        String parte = s.parte;
        boolean pausa = parte.equals("paron");
        List<int[]> tr = tramos(s);
        double centro = g == DEEP || g == HOUSE ? 63 : g == FESTIVAL || g == EDM ? 66 : latino(g) || g == DEMBOW ? 64 : 62;
        double e0 = energia(s, 0);
        // el colchón (o el dron)
        boolean colchon = g == MELODIC || g == AMBIENT || pausa || (g == HIPHOP) || (g == INDUSTRIAL) || entra(s, E_AIRE);   // (8.2 beta 5: y la entrada «aire»)
        if (colchon) {
            NovaSynth.Patch p = new NovaSynth.Patch();
            if (g == INDUSTRIAL && !pausa) {
                p.osc = NovaSynth.SIERRA; p.voces = 3; p.desafina = 0.22f; p.abre = 0.8f; p.corte = (float) (260 + 300 * dd.brillo); p.reso = 1.2f;
                p.lfoHz = 0.18f; p.lfoCorte = 0.8f; p.a = 0.4f; p.d = 0.5f; p.s = 1; p.r = 0.8f; p.satura = 0.7f; p.vol = 0.35f;
            } else if (g == HIPHOP && !pausa) {
                p.osc = NovaSynth.FM; p.fmRatio = 1; p.fmIndice = 1.6f; p.fmCae = 0.9f; p.voces = 2; p.desafina = 0.06f; p.abre = 0.6f;
                p.corte = 3500; p.fa = 0.001f; p.fd = 0.7f; p.fs = 0.1f; p.fr = 0.3f; p.a = 0.003f; p.d = 1.2f; p.s = 0.35f; p.r = 0.4f; p.lfoHz = 4.5f; p.lfoVol = 0.15f; p.vol = 0.34f;
            } else {
                p.osc = NovaSynth.TABLA; p.tabla = 0.1f; p.tablaFin = (float) (0.3 + 0.4 * dd.brillo); p.voces = g == MELODIC || g == AMBIENT ? 4 : 3; p.desafina = 0.16f; p.abre = 0.9f;
                p.corte = (float) (900 + 2200 * dd.brillo * (0.5 + 0.5 * e0)); p.reso = 0.6f; p.lfoHz = 0.21f; p.lfoCorte = 0.4f;
                p.a = g == AMBIENT ? 1.1f : 0.35f; p.d = 0.5f; p.s = 1; p.r = g == AMBIENT ? 1.1f : 0.7f; p.vol = 0.3f;
            }
            int[] prev = null;
            for (int[] t : tr) {
                double t0 = t[0] * beat, gate = t[1] * beat;
                int[] v = g == INDUSTRIAL && !pausa ? new int[] { raiz(t[2], 45), raiz(t[2], 45) + 7 } : voz(t[2], dd.septimas, prev == null ? centro : media(prev));
                prev = v;
                for (int q = 0; q < v.length; q++) {
                    float[] nt = NovaSynth.nota(p, NovaSynth.hz(v[q]), NovaSynth.hz(v[q]), gate, seed + t[0] * 7919L + q * 131L);
                    NovaSynth.suma(out, nt, (int) Math.round(t0 * SR), 1 / Math.sqrt(v.length));
                }
            }
            return out;
        }
        // los golpes de acorde
        String pat = GOLPES[g][Math.floorMod(dd.acorde + s.alt, GOLPES[g].length)];   // (8.2 beta 3 · otra variante: otros golpes)
        NovaSynth.Patch p = new NovaSynth.Patch();
        boolean largo = pat.isEmpty();   // (festival/EDM v1: el acorde entero, que respira con el bombeo)
        switch (g) {
            case FESTIVAL: case EDM:
                p.osc = NovaSynth.SIERRA; p.voces = 7; p.desafina = 0.32f; p.abre = 0.95f; p.corte = (float) (2500 + 4500 * dd.brillo); p.reso = 0.7f;
                p.envF = 1; p.fa = 0.002f; p.fd = 0.25f; p.fs = 0.4f; p.fr = 0.2f; p.a = 0.004f; p.d = 0.3f; p.s = largo ? 0.85f : 0.4f; p.r = 0.18f; p.vol = 0.3f; break;
            case DEEP:
                p.osc = NovaSynth.CUADRADA; p.osc2 = NovaSynth.SIERRA; p.semi2 = 12; p.mezcla2 = 0.25f; p.pulso = 0.35f; p.voces = 2; p.desafina = 0.08f; p.abre = 0.5f;
                p.corte = (float) (1400 + 1600 * dd.brillo); p.reso = 0.8f; p.envF = 0.8f; p.fa = 0.001f; p.fd = 0.2f; p.fs = 0; p.fr = 0.1f;
                p.a = 0.003f; p.d = 0.28f; p.s = 0.1f; p.r = 0.15f; p.vol = 0.3f; break;
            case HOUSE:
                p.osc = NovaSynth.FM; p.fmRatio = 1; p.fmIndice = 2.2f; p.fmCae = 0.95f; p.voces = 2; p.desafina = 0.05f; p.abre = 0.5f;
                p.corte = 6000; p.fa = 0.001f; p.fd = 0.35f; p.fs = 0.05f; p.fr = 0.2f; p.a = 0.002f; p.d = 0.5f; p.s = 0.15f; p.r = 0.2f; p.vol = 0.32f; break;
            case CUMBIA:   // (8.2 beta 6 · el teclado de la cumbia: un órgano con su vibrato)
                p.osc = NovaSynth.CUADRADA; p.pulso = 0.4f; p.osc2 = NovaSynth.SENO; p.semi2 = 12; p.mezcla2 = 0.4f; p.voces = 2; p.desafina = 0.1f; p.abre = 0.5f;
                p.corte = (float) (2200 + 1500 * dd.brillo); p.reso = 0.6f; p.a = 0.004f; p.d = 0.25f; p.s = 0.5f; p.r = 0.08f; p.lfoHz = 6; p.lfoVol = 0.12f; p.vol = 0.28f; break;
            case SALSA:    // (el piano)
                p.osc = NovaSynth.FM; p.fmRatio = 1; p.fmIndice = 2.6f; p.fmCae = 0.9f; p.voces = 2; p.desafina = 0.04f; p.abre = 0.4f;
                p.corte = 7000; p.fa = 0.001f; p.fd = 0.4f; p.fs = 0.05f; p.fr = 0.2f; p.a = 0.001f; p.d = 0.6f; p.s = 0.12f; p.r = 0.22f; p.vol = 0.32f; break;
            case MERENGUE: case VALLENATO:   // (el acordeón: dos lengüetas que no casan del todo, con su fuelle)
                p.osc = NovaSynth.CUADRADA; p.pulso = 0.3f; p.osc2 = NovaSynth.SIERRA; p.semi2 = 0; p.mezcla2 = 0.5f; p.voces = 2; p.desafina = 0.14f; p.abre = 0.6f;
                p.corte = (float) (2600 + 1200 * dd.brillo); p.reso = 0.5f; p.a = 0.008f; p.d = 0.15f; p.s = 0.8f; p.r = 0.07f; p.lfoHz = 5.5f; p.lfoVol = 0.07f; p.vol = 0.27f; break;
            case DEMBOW:   // (un pluck: corto, o largo como colchón)
                p.osc = NovaSynth.FM; p.fmRatio = 1; p.fmIndice = 1.3f; p.fmCae = 0.6f; p.voces = 2; p.desafina = 0.06f; p.abre = 0.6f;
                p.corte = 5000; p.fa = 0.001f; p.fd = 0.25f; p.fs = largo ? 0.3f : 0; p.fr = 0.15f; p.a = largo ? 0.02f : 0.002f; p.d = 0.25f; p.s = largo ? 0.6f : 0; p.r = 0.15f; p.vol = 0.3f; break;
            case BACHATA:  // (la guitarra: cuerdas pulsadas, más abajo)
                break;
            default:   // techno: el acorde dub
                p.osc = NovaSynth.SIERRA; p.voces = 2; p.desafina = 0.1f; p.abre = 0.6f; p.corte = (float) (700 + 900 * dd.brillo); p.reso = 1.0f;
                p.envF = 1.4f; p.fa = 0.001f; p.fd = 0.12f; p.fs = 0; p.fr = 0.08f; p.a = 0.002f; p.d = 0.2f; p.s = 0.1f; p.r = 0.12f; p.vol = 0.3f;
        }
        int[] prev = null;
        int nb = Math.max(1, Math.round(s.compases * 4));
        if (largo) {
            for (int[] t : tr) {
                double t0 = t[0] * beat, gate = t[1] * beat;
                int[] v = voz(t[2], dd.septimas, prev == null ? centro : media(prev)); prev = v;
                for (int q = 0; q < v.length; q++) {
                    float[] nt = NovaSynth.nota(p, NovaSynth.hz(v[q]), NovaSynth.hz(v[q]), gate, seed + t[0] * 7919L + q * 131L);
                    NovaSynth.suma(out, nt, (int) Math.round(t0 * SR), 1 / Math.sqrt(v.length));
                }
            }
        } else {
            for (int k = 0; k < bars * 16; k++) {
                int st = k % 16, dv = div(g, beat), ip = pi(s, k / 16, st, dv); if (ip < 0 || pat.charAt(ip) != 'x') continue;
                double e = energia(s, k / 16.0);
                if ((parte.equals("intro") || parte.equals("final") || parte.equals("groove")) && eDe(s, e) < 0.5 && st % 8 != 2) continue;
                if (cierre(s, g, k / 16, bars) && CIERRE.charAt(st) != 'X') continue;   // (8.2 beta 6 · el cierre)
                int j = Math.min(nb - 1, (int) Math.floor(k / 4.0));
                int[] v = voz(acorde(s, j), dd.septimas, prev == null ? centro : media(prev)); prev = v;
                int len = 1; while (ip + len < 16 && pat.charAt(ip + len) == '.' && len < 3) len++;
                double gate = Math.min(len, 2) * dv * paso * 0.9;
                double t0 = k * paso + swingDe(dd, st, paso);
                if (g == BACHATA) {
                    // (8.2 beta 6 · el rasgueo: las cuerdas una tras otra, hacia abajo en los golpes fuertes y hacia arriba en los demás)
                    boolean abajo = st % 4 == 0;
                    for (int q = 0; q < v.length; q++) {
                        int nq = abajo ? q : v.length - 1 - q;
                        float[] nt = cuerda(NovaSynth.hz(v[nq] - 12), gate + 0.25, 0.45 + 0.4 * dd.brillo, seed + k * 7919L + q * 131L);
                        NovaSynth.suma(out, nt, (int) Math.round((t0 + q * 0.011) * SR), (abajo ? 0.95 : 0.7) / Math.sqrt(v.length));
                    }
                    continue;
                }
                for (int q = 0; q < v.length; q++) {
                    float[] nt = NovaSynth.nota(p, NovaSynth.hz(v[q]), NovaSynth.hz(v[q]), gate, seed + k * 7919L + q * 131L);
                    NovaSynth.suma(out, nt, (int) Math.round(t0 * SR), 0.9 / Math.sqrt(v.length));
                }
            }
        }
        if (g == TECHNO || g == DEEP) eco(out, beat * 0.75, 0.42, g == TECHNO ? 0.45 : 0.25, 1800);
        return out;
    }
    static double media(int[] v) { double m = 0; for (int x : v) m += x; return m / v.length; }

    /** Un eco estéreo (de un lado a otro), con su cola cada vez más oscura: retraso d (s), vuelta fb, cuánto se oye mix. */
    static void eco(float[] x, double d, double fb, double mix, double oscuro) {
        int D = Math.max(1, (int) Math.round(d * SR)), n = x.length / 2;
        float[] bl = new float[D], br = new float[D]; int w = 0;
        double lpL = 0, lpR = 0, c = 1 - Math.exp(-2 * Math.PI * oscuro / SR);
        for (int i = 0; i < n; i++) {
            double l = bl[w], r = br[w];
            lpL += c * (l - lpL); lpR += c * (r - lpR);
            bl[w] = (float) (x[2 * i + 1] + lpR * fb); br[w] = (float) (x[2 * i] + lpL * fb);
            w = (w + 1) % D;
            x[2 * i] += (float) (lpL * mix); x[2 * i + 1] += (float) (lpR * mix);
        }
    }

    // ======================================================================================== 6 · la melodía
    /**
     * La melodía: en melodic, un arpegio de semicorcheas por las notas del acorde (dos octavas) que se va abriendo con la
     * energía, con eco; en festival y EDM, un riff de corcheas brillante; en techno, a veces una línea ácida (la raíz y su
     * octava, con el filtro que chilla); en ambient, campanitas lentas. En los demás, nada.
     */
    static float[] melodia(NovaSynth.Sonido s, double beat, long seed) {
        int g = genero(s.forma);
        int bars = Math.max(1, Math.round(s.compases));
        double paso = beat / 4, dur = bars * 4 * beat;
        float[] out = new float[(int) Math.ceil((dur + 2.5) * SR) * 2];
        if (g < 0) return out;
        Dados dd = new Dados(g, s.var);
        String parte = s.parte;
        int nb = Math.max(1, Math.round(s.compases * 4));
        NovaSynth.Azar az = new NovaSynth.Azar(seed + 3);
        if (g == TECHNO && dd.acid) {
            final String AC = "rOr.rrOr.rrO.rOr";
            NovaSynth.Patch p = new NovaSynth.Patch();
            p.osc = NovaSynth.SIERRA; p.corte = 380; p.reso = 3.2f; p.envF = 2.6f; p.fa = 0.001f; p.fd = 0.14f; p.fs = 0; p.fr = 0.05f;
            p.a = 0.002f; p.d = 0.15f; p.s = 0.6f; p.r = 0.03f; p.satura = 0.5f; p.vol = 0.3f;
            for (int k = 0; k < bars * 16; k++) {
                int st = k % 16; char c = AC.charAt(st); if (c == '.') continue;
                double e = energia(s, k / 16.0);
                NovaSynth.Patch q = p.copia(); q.corte = (float) (p.corte * (0.6 + 1.6 * e)); q.envF = (float) (p.envF * (0.6 + 0.6 * e));
                int r = raiz(acorde(s, Math.min(nb - 1, k / 4)), 45) - 12;
                int m = c == 'O' ? r + 12 : r;
                float[] nt = NovaSynth.nota(q, NovaSynth.hz(m), NovaSynth.hz(m), paso * 0.85, seed + k * 977L);
                NovaSynth.suma(out, nt, (int) Math.round(k * paso * SR), (st % 4 == 0 ? 1 : 0.75));
            }
            eco(out, beat * 0.75, 0.35, 0.3, 2000);
            return out;
        }
        if (latino(g) || g == DEMBOW) { melodiaLatina(out, s, beat, seed, g, dd); return out; }   // (8.2 beta 6)
        if (g != MELODIC && g != FESTIVAL && g != EDM && g != AMBIENT) return out;
        final int mel = Math.floorMod(dd.melodia + s.alt, 3);   // (8.2 beta 3 · otra variante: otra melodía)
        NovaSynth.Patch p = new NovaSynth.Patch();
        double pasoM; int oct; boolean campana = g == AMBIENT;
        if (g == MELODIC) {
            p.osc = NovaSynth.SIERRA; p.osc2 = NovaSynth.CUADRADA; p.semi2 = 12; p.mezcla2 = 0.25f; p.voces = 2; p.desafina = 0.08f; p.abre = 0.8f;
            p.corte = 700; p.reso = 1.2f; p.envF = 1.5f; p.fa = 0.001f; p.fd = 0.11f; p.fs = 0; p.fr = 0.06f;
            p.a = 0.002f; p.d = 0.16f; p.s = 0.25f; p.r = 0.1f; p.vol = 0.28f;
            pasoM = mel == 2 ? paso * 2 : paso; oct = 2;
        } else if (campana) {
            p.osc = NovaSynth.FM; p.fmRatio = 3.5f; p.fmIndice = 2.2f; p.fmCae = 0.9f; p.voces = 2; p.desafina = 0.05f; p.abre = 0.7f;
            p.corte = 5000; p.fa = 0.001f; p.fd = 0.4f; p.fs = 0; p.fr = 0.3f; p.a = 0.004f; p.d = 0.8f; p.s = 0.1f; p.r = 0.8f; p.vol = 0.22f;
            pasoM = paso * 2; oct = 2;
        } else {
            p.osc = NovaSynth.SIERRA; p.voces = 5; p.desafina = 0.22f; p.abre = 0.9f; p.corte = 3200; p.reso = 0.8f; p.envF = 1.4f; p.fa = 0.001f; p.fd = 0.15f; p.fs = 0.1f; p.fr = 0.08f;
            p.a = 0.002f; p.d = 0.18f; p.s = 0.3f; p.r = 0.1f; p.vol = 0.26f;
            pasoM = paso * 2; oct = 2;
        }
        int steps = (int) Math.floor(dur / pasoM + 1e-6);
        int[] forma = mel == 1 ? new int[] { 0, 1, 2, 3, 2, 1 } : mel == 2 ? new int[] { 0, 2, 1, 3 } : new int[] { 0, 1, 2, 3, 4, 5 };
        for (int k = 0; k < steps; k++) {
            double t0 = k * pasoM;
            double e = energia(s, t0 / (4 * beat));
            if (parte.equals("groove") && g != AMBIENT) continue;
            if (parte.equals("intro") && eDe(s, e) < (s.entrada == E_AIRE ? 0.3 : 0.4)) continue;
            if (parte.equals("paron") && g != MELODIC && g != AMBIENT) continue;
            int j = Math.min(nb - 1, (int) Math.floor(t0 / beat));
            int c = acorde(s, j);
            int[] v = voz(c, false, g == FESTIVAL || g == EDM ? 72 : 69);
            int[] esc = new int[v.length * oct];
            for (int o = 0; o < oct; o++) for (int q = 0; q < v.length; q++) esc[o * v.length + q] = v[q] + 12 * o;
            int idx = forma[k % forma.length] % esc.length;
            if (g == AMBIENT && az.u() < 0.35) continue;
            NovaSynth.Patch q = p.copia();
            if (g == MELODIC) { q.corte = (float) (p.corte * Math.pow(6, Math.min(1, e))); q.reso = (float) (1 + 0.6 * e); }
            float[] nt = NovaSynth.nota(q, NovaSynth.hz(esc[idx]), NovaSynth.hz(esc[idx]), pasoM * (g == AMBIENT ? 1.6 : 0.7), seed + k * 977L);
            NovaSynth.suma(out, nt, (int) Math.round(t0 * SR), (k % 4 == 0 ? 1 : 0.8));
        }
        eco(out, beat * 0.75, g == AMBIENT ? 0.55 : 0.4, g == AMBIENT ? 0.5 : 0.35, 2600);
        if (g == AMBIENT || g == MELODIC) sala(out, g == AMBIENT ? 0.45 : 0.2, 2.6);
        return out;
    }
    /**
     * 8.2 beta 6 · Los ritmos de la melodía de los latinos ('x' toca, '.' nada; 16 pasos), y el orden en que recorre las notas
     * de su acorde (en dos octavas): los metales de la salsa (a dos voces), el requinto de la bachata (semicorcheas que
     * corren), el acordeón del merengue y del vallenato, la flauta de la cumbia y el pluck del dembow.
     */
    static final String[][] MELOS = {
        { "x.x.x...x.x.x...", "x...x.x.x...x.x.", "x.x.x.x.x...x..." },     // cumbia: la flauta
        { "x.x..x.x....x.x.", "..x..x..x.x.....", "x..x..x.x.x..x.." },     // salsa: los metales del mambo
        { "xxxxxxxxxxxxxxxx", "x.xxx.xxx.xxx.xx", "xx.xxx.xxx.xxx.x" },     // merengue: el acordeón que no para
        { "x.x.x.x.x.x.x.x.", "x.xxx.x.x.xxx.x.", "xx.x.xx.xx.x.xx." },     // vallenato: el acordeón
        { "xxxxxxxxxxxxxxxx", "x.xxx.xxx.xxx.xx", "xxxx.xxxxxxx.xxx" },     // bachata: el requinto
        { "x..x..x.x..x..x.", "x..x..x...x.x...", "..x..x..x..x..x." },     // dembow: el pluck
    };
    static final int[][] MFORMAS = { { 0, 1, 2, 3, 2, 1 }, { 0, 2, 1, 3, 2, 4, 3, 1 }, { 4, 3, 2, 1, 2, 3 } };
    static void melodiaLatina(float[] out, NovaSynth.Sonido s, double beat, long seed, int g, Dados dd) {
        String parte = s.parte;
        if (parte.equals("groove")) return;
        if (parte.equals("paron") && g != BACHATA) return;   // (en la pausa, solo el requinto)
        int bars = Math.max(1, Math.round(s.compases)), nb = Math.max(1, Math.round(s.compases * 4));
        double paso = beat / 4;
        final int mel = Math.floorMod(dd.melodia + s.alt, 3);
        String pat = MELOS[g - CUMBIA][mel];
        int[] forma = MFORMAS[(mel + g) % MFORMAS.length];
        NovaSynth.Patch p = new NovaSynth.Patch();
        double centro = 72, largoN = 0.85; boolean dos = false;
        switch (g) {
            case CUMBIA:   // (la flauta: seno con su soplo y su vibrato)
                p.osc = NovaSynth.SENO; p.osc2 = NovaSynth.TRIANGULO; p.semi2 = 12; p.mezcla2 = 0.18f; p.ruido = 0.05f; p.corte = 5000;
                p.a = 0.03f; p.d = 0.2f; p.s = 0.75f; p.r = 0.12f; p.lfoHz = 5; p.lfoTono = 0.12f; p.vol = 0.3f; centro = 76; largoN = 1.6; break;
            case SALSA:    // (los metales: trompetas y trombón, a dos voces, con su ataque)
                p.osc = NovaSynth.SIERRA; p.voces = 3; p.desafina = 0.12f; p.abre = 0.6f; p.corte = 1300; p.reso = 0.8f; p.envF = 2.0f;
                p.fa = 0.025f; p.fd = 0.15f; p.fs = 0.45f; p.fr = 0.08f; p.a = 0.012f; p.d = 0.2f; p.s = 0.6f; p.r = 0.08f; p.satura = 0.15f; p.vol = 0.26f;
                centro = 70; largoN = 1.4; dos = true; break;
            case MERENGUE: case VALLENATO:   // (el acordeón)
                p.osc = NovaSynth.CUADRADA; p.pulso = 0.3f; p.osc2 = NovaSynth.SIERRA; p.semi2 = 0; p.mezcla2 = 0.5f; p.voces = 2; p.desafina = 0.14f; p.abre = 0.5f;
                p.corte = 3200; p.reso = 0.5f; p.a = 0.006f; p.d = 0.1f; p.s = 0.85f; p.r = 0.05f; p.lfoHz = 5.5f; p.lfoVol = 0.06f; p.vol = 0.26f;
                centro = 74; largoN = 0.9; break;
            case DEMBOW:   // (el pluck)
                p.osc = NovaSynth.FM; p.fmRatio = 1; p.fmIndice = 2.0f; p.fmCae = 0.8f; p.voces = 2; p.desafina = 0.05f; p.abre = 0.7f; p.corte = 6000;
                p.fa = 0.001f; p.fd = 0.2f; p.fs = 0; p.fr = 0.1f; p.a = 0.002f; p.d = 0.22f; p.s = 0; p.r = 0.12f; p.vol = 0.26f; centro = 74; break;
            default: centro = 71;   // (la bachata: el requinto, con cuerdas pulsadas)
        }
        for (int k = 0; k < bars * 16; k++) {
            int st = k % 16, b = k / 16;
            final int dv = div(g, beat), ip = pi(s, b, st, dv);
            if (ip < 0 || pat.charAt(ip) != 'x') continue;
            double e = energia(s, b + st / 16.0);
            if (parte.equals("intro") && eDe(s, e) < (s.entrada == E_AIRE ? 0.3 : 0.4)) continue;
            if (parte.equals("final") && e < 0.4) continue;
            if (g == SALSA && !parte.equals("drop") && e < 0.8) continue;   // (los metales, en el mambo y al final de la subida)
            boolean cierra = cierre(s, g, b, bars);
            if (cierra && CIERRE.charAt(st) != 'X') continue;
            int j = Math.min(nb - 1, k / 4);
            int[] v = voz(acorde(s, j), false, centro);
            int[] esc = new int[v.length * 2];
            for (int o = 0; o < 2; o++) for (int q = 0; q < v.length; q++) esc[o * v.length + q] = v[q] + 12 * o;
            int idx = cierra ? esc.length - 1 : forma[k % forma.length] % esc.length;
            int len = 1; while (ip + len < 16 && pat.charAt(ip + len) == '.' && len < 4) len++;
            double gate = len * dv * paso * largoN * (g == BACHATA ? 1 : 0.9), t0 = k * paso + swingDe(dd, st, paso);
            double vel = (st % 4 == 0 ? 1 : 0.78) * (cierra ? 1.1 : 1);
            int at = (int) Math.round(t0 * SR);
            if (g == BACHATA) {
                float[] nt = cuerda(NovaSynth.hz(esc[idx]), Math.max(gate, paso * 1.5), 0.75, seed + k * 977L);
                NovaSynth.suma(out, nt, at, vel * 0.5);
                continue;
            }
            float[] nt = NovaSynth.nota(p, NovaSynth.hz(esc[idx]), NovaSynth.hz(esc[idx]), gate, seed + k * 977L);
            NovaSynth.suma(out, nt, at, vel);
            if (dos) {   // (la segunda voz de los metales, una nota del acorde por debajo)
                int m2 = esc[Math.max(0, idx - 1)]; if (m2 == esc[idx]) m2 -= 5;
                float[] n2 = NovaSynth.nota(p, NovaSynth.hz(m2), NovaSynth.hz(m2), gate, seed + k * 977L + 5);
                NovaSynth.suma(out, n2, at, vel * 0.75);
            }
        }
        if (g == BACHATA || g == CUMBIA) sala(out, g == CUMBIA ? 0.18 : 0.12, 1.6);
        else if (g == DEMBOW) eco(out, beat * 0.75, 0.3, 0.25, 2600);
        else sala(out, 0.1, 1.2);
    }
    /** Una sala grande encima (para lo que tiene que sonar lejos). */
    static void sala(float[] x, double mix, double rt) {
        NovaFx.Fdn rv = new NovaFx.Fdn(1.5); rv.tiempo(rt, 0.4);
        for (int i = 0; i < x.length / 2; i++) { rv.run(x[2 * i], x[2 * i + 1]); x[2 * i] += (float) (rv.oL * mix); x[2 * i + 1] += (float) (rv.oR * mix); }
    }

    // ======================================================================================== 7 · la textura
    /**
     * La textura: en el industrial, golpes de ruido que se abren y metales a destiempo (y en la subida, el ruido que sube);
     * en melodic y ambient, un aire suave que respira (en la intro y en las pausas). En los demás, nada.
     */
    static float[] textura(NovaSynth.Sonido s, double beat, long seed) {
        int g = genero(s.forma);
        int bars = Math.max(1, Math.round(s.compases));
        double dur = bars * 4 * beat;
        int n = (int) Math.ceil((dur + 2) * SR);
        float[] out = new float[n * 2];
        if (g != INDUSTRIAL && g != MELODIC && g != AMBIENT && !entra(s, E_AIRE)) return out;   // (8.2 beta 5: y la entrada «aire», en todos)
        NovaSynth.Azar az = new NovaSynth.Azar(seed);
        NovaFx.Svf l = new NovaFx.Svf(), r = new NovaFx.Svf();
        int nd = (int) Math.round(dur * SR);
        if (g == INDUSTRIAL && !entra(s, E_AIRE)) {
            boolean sube = s.parte.equals("subida");
            for (int i = 0; i < nd; i++) {
                double tb = i / (double) SR / (4 * beat), u = tb - Math.floor(tb);
                double f = sube ? 400 * Math.pow(20, i / (double) nd) : 300 + 3000 * u * u;
                if ((i & 15) == 0) { l.set(f, 1.8); r.set(f * 1.05, 1.8); }
                double e = sube ? Math.pow(i / (double) nd, 1.5) : (u < 0.5 ? u * 2 : 0) * 0.5;
                l.run(az.r()); r.run(az.r());
                out[2 * i] = (float) Math.tanh(l.bp * e * 2.4) * 0.5f; out[2 * i + 1] = (float) Math.tanh(r.bp * e * 2.4) * 0.5f;
            }
            Dados dd = new Dados(g, s.var);
            float[] m = metal(220 + 90 * dd.brillo, seed + 5);
            double paso = beat / 4;
            for (int k = 0; k < bars * 16; k++) if (k % 16 == 3 || k % 16 == 11 || (k % 32 == 14 && az.u() < 0.7)) NovaSynth.suma(out, m, (int) Math.round(k * paso * SR), 0.35);
            return out;
        }
        // (el aire)
        for (int i = 0; i < nd; i++) {
            double t = i / (double) SR;
            if ((i & 15) == 0) { double f = 900 + 700 * Math.sin(2 * Math.PI * 0.07 * t); l.set(f, 0.7); r.set(f * 1.1, 0.7); }
            double e = Math.min(1, t / 2) * Math.min(1, (nd - i) / (SR * 1.5)) * (0.6 + 0.4 * Math.sin(2 * Math.PI * 0.11 * t));
            l.run(az.r()); r.run(az.r());
            out[2 * i] = (float) (l.lp * e * 0.25); out[2 * i + 1] = (float) (r.lp * e * 0.25);
        }
        return out;
    }

    // ======================================================================================== 8 · tocar un sonido de la banda
    /** El volumen de cada capa en la banda, por género (bateria, bajo, acordes, melodia, textura). */
    static final double[][] NIVEL = {
        // (medidos: en un drop, la batería sale a unos -16 dB, el bajo a -18, los acordes a -23, la melodía a -25 y la
        // textura a -27/-32; la banda entera, como una canción normalizada, y con la canción sin su batería ni su bajo)
        { 0.41, 0.38, 0.72, 0.68, 1.27 },   // melodic
        { 0.33, 0.29, 0.84, 0.9, 0 },       // festival
        { 0.36, 0.36, 0.62, 0, 0 },         // deep
        { 0.175, 0.31, 0.076, 0, 0.57 },    // industrial
        { 0.4, 0.35, 1.26, 0.15, 0 },       // techno
        { 0.41, 0.36, 0.7, 0, 0 },          // house
        { 0.33, 0.29, 0.78, 0.9, 0 },       // edm
        { 0.48, 0.35, 0.6, 0, 0 },          // hip-hop
        { 0, 0.36, 1.04, 0.6, 1.7 },        // ambient
        // (8.2 beta 6 · los latinos: la textura, solo en la entrada «aire»)
        // (medidos como los de arriba; la percusión latina, un poco más baja que una batería: suena más de lo que mide)
        { 0.75, 0.44, 0.55, 0.28, 0 },      // cumbia
        { 1.08, 0.28, 0.59, 0.31, 0 },      // salsa
        { 0.49, 0.39, 0.37, 0.3, 0 },       // merengue
        { 0.7, 0.43, 0.36, 0.33, 0 },       // vallenato
        { 0.65, 0.38, 0.74, 1.07, 0 },      // bachata
        { 0.46, 0.32, 0.88, 1.3, 0 },       // dembow
    };
    /** El volumen de la capa c del sonido s en el género g (8.2 beta 5: en la entrada «aire», su aire suena en todos los géneros). */
    static double nivel(NovaSynth.Sonido s, int g, int c) { return c == 4 && entra(s, E_AIRE) ? Math.max(NIVEL[g][c], 0.9) : NIVEL[g][c]; }
    static int capa(String t) { for (int i = 0; i < CAPAS.length; i++) if (CAPAS[i].equals(t)) return i; return -1; }

    /** El sonido de la banda s ya tocado (estéreo intercalado), con su volumen. */
    static float[] toca(NovaSynth.Sonido s, double beat, long seed) {
        int g = genero(s.forma), c = capa(s.t);
        float[] out;
        switch (s.t) {
            case "bateria": out = bateria(s, beat, seed); break;
            case "bajo": out = bajo(s, beat, seed); break;
            case "acordes": out = acordes(s, beat, seed); break;
            case "melodia": out = melodia(s, beat, seed); break;
            case "textura": out = textura(s, beat, seed); break;
            default: out = new float[2];
        }
        filtra(out, s, beat);   // (8.2 beta 5 · la entrada «filtro»)
        double v = s.vol * (g >= 0 && c >= 0 ? nivel(s, g, c) : 0);
        for (int i = 0; i < out.length; i++) {
            // (y un techo suave: lo que pase de 0,7 se redondea, nunca de 0,95)
            double y = out[i] * v, ay = Math.abs(y);
            if (ay > 0.7) y = Math.signum(y) * (0.7 + 0.25 * Math.tanh((ay - 0.7) / 0.25));
            out[i] = (float) y;
        }
        return out;
    }

    /** Lo que dura el sonido s, más o menos (s), con su cola. */
    static double largo(NovaSynth.Sonido s, double beat) { return Math.max(1, s.compases) * 4 * beat + ("acordes".equals(s.t) || "melodia".equals(s.t) ? 3 : 2); }

    /**
     * Para escucharla en el Estudio: 4 compases de esa capa (o de toda la banda, con «bateria»: la batería con su bajo)
     * en el género g, en el tono k (con sus acordes de siempre: I, V, vi, IV) y a bpm.
     */
    static float[] demo(String t, String genero, int k, double bpm) {
        if (genero(genero) < 0) genero = "melodic";
        double beat = 60 / bpm;
        int tonica = k < 0 ? 21 : k;
        boolean menor = tonica >= 12; int r = tonica % 12;
        int[] prog = menor ? new int[] { 12 + r, 12 + (r + 7) % 12, (r + 8) % 12, (r + 3) % 12 } : new int[] { r, (r + 7) % 12, 12 + (r + 9) % 12, (r + 5) % 12 };
        byte[] ac = new byte[16]; for (int j = 0; j < 16; j++) ac[j] = (byte) prog[j / 4];
        NovaSynth.Sonido s = new NovaSynth.Sonido(t, 0, 0, 4, 1, tonica).forma(genero);
        s.parte = "drop"; s.energia = 0.9f; s.energia2 = 0.9f; s.var = 7; s.ac = ac; s.palmas = true;
        float[] a = toca(s, beat, 21);
        if (t.equals("bateria")) { NovaSynth.Sonido b = s.copia(); b.t = "bajo"; float[] x = toca(b, beat, 22); NovaSynth.suma(a, x, 0, 1); }
        return a;
    }
}
