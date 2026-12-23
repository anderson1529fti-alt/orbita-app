package __PACKAGE__;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * 6.2 beta 4 · «DJ Nova Remix»: un remix de fiesta hecho con 3 a 8 canciones, como lo haría un DJ.
 *
 *  1) De cada canción se sacan sus golpes (uno a uno, siguiendo los cambios), dónde empieza cada compás y la fuerza de
 *     cada compás. Con eso se elige su mejor trozo: el estribillo o el subidón (fuerte, que entra de golpe y empieza
 *     donde empiezan las frases de la música).
 *  2) Se ordenan para que la energía suba, las tonalidades no choquen y los ritmos encajen, y se elige un ritmo común:
 *     las que están cerca de él se ponen a ese ritmo SIN cambiar el tono, golpe a golpe (así no se descuadran nunca).
 *  3) Los pasos de una a otra, como un DJ: fundido largo cambiando los graves a mitad (si la tonalidad encaja), bucle
 *     que se acelera con un filtro que sube y una subida de ruido antes de que entre la siguiente con un golpe, o eco y
 *     corte limpio si los ritmos no se parecen.
 *  4) Nova habla con efecto de DJ (más grave, comprimida, con eco al compás y algo de sala, y la música baja mientras):
 *     «DJ Nova presenta…», «DJ… DJ… DJ Nova Remix» justo antes de que entre el primer estribillo, alguna frase corta
 *     antes de un subidón y una despedida.
 *  5) Todo se iguala de volumen y pasa por un compresor suave y el limitador de siempre. Se hace a trozos (poca memoria).
 *
 * 7.0 beta 1 · «Remix 2.0»: hasta 15 canciones y dura según cuántas (Opts.perSong: unos 35, 60 o 90 s de cada una, con
 * su trozo terminando donde acaba una parte de la canción); el orden sigue un viaje de energía según el estilo (fiesta,
 * chill, reguetón o electrónica) y, con más de 8, se busca con cambios locales en vez de probarlos todos; si dos tonos
 * chocan, una canción sube o baja medio tono (sin cambiar su ritmo, como mucho una vez); y dos pasos nuevos: «filtro»
 * (la que se va se apaga por arriba mientras la nueva entra desde los agudos) y «corte» (frenazo de disco en el último
 * golpe y la nueva entra de golpe). Con una semilla (Opts.seed) sale «otra versión»: otro orden y otros pasos.
 *
 * No usa nada de Android: se prueba en el ordenador (pruebas/mezcla/remix.sh).
 */
public final class NovaRemix {
    static final int SR = 44100;
    static final int BLEND = 0, ROLL = 1, ECO = 2, FILTRO = 3, CORTE = 4, PERSONAL = 5, MASHUP = 6;
    // 8.4 · los pasos de la mezcla de DJ: cortes alternos (cada medio compás, una y otra) y el cambio en el drop
    static final int CORTES = 7, DROP = 8;
    static final String[] TNAME = { "fundido", "bucle", "eco", "filtro", "corte", "personal", "mashup", "cortes", "drop" };
    /**
     * 7.0 beta 2 · las curvas de un paso (las de la Cabina): 6 curvas de NPT puntos, de 0 a 1, repartidos a lo largo del
     * paso: [0] volumen, [1] graves y [2] filtro de la que se va; [3] volumen, [4] graves y [5] filtro de la que entra.
     * 7.0 beta 3 · y dos más, la voz: [6] de la que se va y [7] de la que entra. Con voces separadas, «volumen» es el de
     * la música y «voz» el de quien canta; sin ellas (o en las curvas de la beta 2, de 6), la voz va con el volumen.
     */
    static final int NPT = 5, NCURVE = 8, NCURVE0 = 6;
    static final int FIESTA = 0, CHILL = 1, REGUETON = 2, ELECTRO = 3;
    static final String[] SNAME = { "fiesta", "chill", "regueton", "electro" };
    /**
     * 8.0 fase 5 · Las personalidades de Nova: cómo pincha, encima de un estilo (PBASE), con sus pasos, sus efectos, sus
     * sonidos, su caja de ritmos y el ritmo común que le gusta (PRITMO: lo acerca ahí si las canciones lo permiten).
     */
    static final int TECHNO = 0, HOUSE = 1, EDM = 2, HIPHOP = 3, AMBIENT = 4;
    /**
     * 8.2 beta 2 · Y los cuatro géneros nuevos del productor (con su banda: NovaBanda). Cada uno pincha como su familia
     * (fam: melodic e industrial como el techno, festival como el EDM, deep como el house), con su ritmo y su banda.
     */
    static final int MELODIC = 5, FESTIVAL = 6, DEEP = 7, INDUSTRIAL = 8;
    /**
     * 8.2 beta 6 · Los latinos, con su banda (NovaBanda): cumbia, salsa, merengue, vallenato y bachata pinchan como el house
     * (fundidos que respiran: es música para bailar en pareja, sin golpes de club), y el dembow como el hip-hop.
     */
    static final int CUMBIA = 9, SALSA = 10, MERENGUE = 11, VALLENATO = 12, BACHATA = 13, DEMBOW = 14;
    /** 8.2 beta 7 · El repertorio de efectos de Nova de ahora (ver Opts.fxv). */
    static final int FXV = 1;
    /**
     * 8.3 · Cómo mezcla Nova (ver Opts.mv): 0, como hasta la 8.2; 1, «menos es más»: tu canción manda. Su banda ya no le quita
     * la batería ni el bajo para poner los suyos (salvo al convertir una canción, con sus 4 pistas): toca sola en la entrada, y
     * encima de la canción solo su batería en las subidas y en el final, y solo si la canción va a su ritmo (estirada a la
     * rejilla). Y todo lo de Nova suena más bajo: la banda (BANDA_MV), sus sonidos (SONIDOS_MV) y sus efectos (FX_MV).
     */
    static final int MV = 1;
    static final double BANDA_MV = 0.56, SONIDOS_MV = 0.6, FX_MV = 0.6;
    static final String[] PNAME = { "techno", "house", "edm", "hiphop", "ambient", "melodic", "festival", "deep", "industrial",
        "cumbia", "salsa", "merengue", "vallenato", "bachata", "dembow" };
    static final String[] PTITULO = { "Techno", "House", "EDM", "Hip-Hop", "Ambient", "Melodic Techno", "Festival EDM", "Deep House", "Industrial Techno",
        "Cumbia", "Salsa", "Merengue", "Vallenato", "Bachata", "Dembow" };
    static final int[] PBASE = { ELECTRO, FIESTA, ELECTRO, REGUETON, CHILL, ELECTRO, ELECTRO, FIESTA, ELECTRO, FIESTA, FIESTA, FIESTA, FIESTA, FIESTA, REGUETON };
    // (la salsa, contada a medio tiempo: 88–100 son 176–200 de salsa; el vallenato, el paseo)
    static final double[][] PRITMO = { { 124, 132 }, { 120, 126 }, { 126, 130 }, { 84, 100 }, null, { 120, 126 }, { 126, 130 }, { 118, 124 }, { 130, 140 },
        { 90, 104 }, { 88, 100 }, { 124, 136 }, { 96, 110 }, { 120, 132 }, { 90, 100 } };
    static int persoDe(String s) { for (int i = 0; i < PNAME.length; i++) if (PNAME[i].equals(s)) return i; return -1; }
    /** 8.2 beta 2 · La familia de una personalidad (cómo pincha: sus pasos, sus efectos y sus sonidos); -1 si no tiene. */
    static int fam(int p) {
        switch (p) {
            case MELODIC: case INDUSTRIAL: return TECHNO; case FESTIVAL: return EDM; case DEEP: return HOUSE;
            case CUMBIA: case SALSA: case MERENGUE: case VALLENATO: case BACHATA: return HOUSE; case DEMBOW: return HIPHOP;
            default: return p;
        }
    }
    /**
     * 8.2 beta 6 · El ritmo que le gusta a la personalidad p cerca de T: el suyo (PRITMO), salvo la salsa, que tiene dos: la
     * de siempre (88–100, contada a medias: 176–200) y, con canciones más rápidas, la salsa lenta (116–136; ver NovaBanda.div).
     */
    static double[] rango(int p, double T) {
        if (p < 0 || p >= PRITMO.length) return null;
        if (p == SALSA && T > 108) return new double[] { 116, 136 };
        return PRITMO[p];
    }
    /** 8.2 beta 6 · Si p es uno de los latinos de banda (no el dembow). */
    static boolean latino(int p) { return p >= CUMBIA && p <= BACHATA; }

    /**
     * 7.0 beta 3 · Lo que separa la voz de un trozo (NovaVoces, con su modelo): de block() + 2·ctx() tramas estéreo
     * intercaladas (a 44,1 kHz) da la voz de las block() del centro.
     */
    interface Separator { int ctx(); int block(); float[] vocals(float[] in) throws Exception; }
    /**
     * 8.0 fase 6 · Las 4 pistas (NovaStems): además de la voz, la batería y el bajo; el resto es lo que queda (la canción
     * menos las otras tres). need: las que hacen falta (P_VOZ | P_BAT | P_BAJ) → {voz, batería, bajo}, null las que no.
     */
    interface Stems extends Separator { int puede(); float[][] stems(float[] in, int need) throws Exception; }
    static final int P_VOZ = 1, P_BAT = 2, P_BAJ = 4;

    /** Cómo se quiere el remix. */
    public static final class Opts {
        double perSong = 60;      // segundos de cada canción, más o menos (35 corta · 60 normal · 90 larga)
        int style = FIESTA;
        long seed = 0;            // 0: el mejor plan; otro número: «otra versión» (otro orden y otros pasos)
        boolean keyShift = true;  // medio tono arriba o abajo si dos tonos chocan
        // 7.0 beta 2 · la Cabina de DJ: lo que eliges tú (null, o -1 en un paso: lo que elija Nova)
        int[] order;              // el orden: índices en la lista de canciones
        double[][] segT;          // el trozo de cada una (por su índice en la lista): {desde, hasta}, en segundos de la canción
        int[] tType, tBars;       // el paso de cada cambio (en el orden del remix) y cuántos compases dura
        float[][] curves;         // las curvas de cada paso «personal» (NCURVE × NPT)
        // 7.0 beta 3 · voces separadas (solo si se puede: el modelo está en el móvil)
        boolean stems;            // Nova puede separar voces: quitar la de la que se va, mashups…
        int[] tVoz;               // en cada paso (fundido o filtro): -1 lo que elija Nova, 0 las dos voces, 1 sin la de la que se va
        boolean[] noVoz;          // cada canción (por su índice en la lista): sin su voz, solo la música
        // 8.0 fase 1 · Nova DJ Studio: los efectos
        boolean novaFx = true;    // Nova pone los suyos: en los pasos y en el total, según el estilo
        boolean novaSynth = true; // (8.0 fase 4) Nova toca su sintetizador: subidas, golpes, caídas de graves, redobles…
        String[] fx;              // los tuyos de cada canción (por su índice en la lista): su lista en JSON (NovaFx.Spec)
        String fxTotal;           // los tuyos del total (null: los de Nova)
        // 8.0 fase 5 · su personalidad (-1: ninguna, solo el estilo), «melódico» y la voz (lo que pides con tus palabras)
        int perso = -1;
        boolean melodico;         // más melodía: arpegios en las subidas y colchones en los fundidos que casan
        int voz = -1;             // -1 lo que elija Nova · 0 sin voz (todas, si se pueden separar) · 1 mantener la voz (no se quita en los pasos)
        boolean arreglos = true;  // intros y finales con su caja de ritmos, parones, roturas y variaciones
        // 8.0 fase 6 · las 4 pistas (solo si se puede: los modelos de batería y bajo están en el móvil)
        boolean pistas;           // Nova separa voz, batería, bajo y resto: pasos por pistas y roturas sin batería ni bajo
        int[] tPistas;            // en cada paso (fundido): -1 lo que elija Nova, 0 no, 1 por pistas
        float[][] niveles;        // cada canción (por su índice en la lista): {voz, batería, bajo, resto} de 0 a 1 (null: entera)
        // 8.0 fase 7 · el mastering de Nova: lo escucha entero, corrige y lo deja a masterLufs con picos bajo -1 dBTP
        boolean master = true;
        double masterLufs = -14;  // -14 como las plataformas (Spotify, YouTube…) · -9 fuerte, de club
        // 8.2 beta 1 · el remix por secciones: lo que dura entero (5, 8, 12 o 20 minutos; 0: como antes, por perSong).
        // Cada canción sale las veces que haga falta, y cada vez con otra parte
        double minutos;
        // 8.2 beta 2 · el productor: con un género (perso), la banda de Nova (NovaBanda: su batería, su bajo, sus acordes,
        // su melodía y su textura, que siguen los acordes de tus canciones) en lugar de la batería y el bajo de tus canciones;
        // y «Convierte esta canción en…» (con una sola canción, entera, y más cerca del ritmo de su género)
        boolean banda = true;
        boolean convierte;
        // 8.2 beta 5 · cómo entra el remix (NovaBanda.E_…; -1: la elige Nova, sin repetir las de evitaEntradas, las de tus últimos)
        int entrada = -1;
        int[] evitaEntradas;
        // 8.2 beta 7 · el repertorio de efectos de Nova: 0, el de la 8.2 beta 5 y 6; 1, con los de mesa de DJ (los remix guardados
        // antes de la beta 7 se rehacen con el suyo, para que al retocarlos suenen igual)
        int fxv = FXV;
        // 8.3 · cómo mezcla (MV); los remix guardados antes leen 0 y suenan como entonces
        int mv = MV;

        /** 8.2 beta 3 · Una copia (el plan cambia algunas: así cada una de las tres versiones de Nova QC parte de lo mismo). */
        Opts copia() {
            Opts o = new Opts();
            o.perSong = perSong; o.style = style; o.seed = seed; o.keyShift = keyShift;
            o.order = order == null ? null : order.clone(); o.segT = segT == null ? null : segT.clone();
            o.tType = tType == null ? null : tType.clone(); o.tBars = tBars == null ? null : tBars.clone(); o.curves = curves == null ? null : curves.clone();
            o.stems = stems; o.tVoz = tVoz == null ? null : tVoz.clone(); o.noVoz = noVoz == null ? null : noVoz.clone();
            o.novaFx = novaFx; o.novaSynth = novaSynth; o.fx = fx == null ? null : fx.clone(); o.fxTotal = fxTotal;
            o.perso = perso; o.melodico = melodico; o.voz = voz; o.arreglos = arreglos;
            o.pistas = pistas; o.tPistas = tPistas == null ? null : tPistas.clone(); o.niveles = niveles == null ? null : niveles.clone();
            o.master = master; o.masterLufs = masterLufs; o.minutos = minutos; o.banda = banda; o.convierte = convierte;
            o.entrada = entrada; o.evitaEntradas = evitaEntradas == null ? null : evitaEntradas.clone();
            o.fxv = fxv; o.mv = mv;
            return o;
        }
    }

    // ======================================================================================== 1 · cada canción
    public static final class Song {
        final String id, src, title;
        double dur, bpm, energy = 0.5;
        int key = -1;
        double[] beats = new double[0];   // cada golpe (s)
        int down;                          // el primer «uno» de compás (índice en beats)
        double[] barT = new double[0];     // dónde empieza cada compás (y, al final, dónde acaba el último)
        float[] barE = new float[0];       // la fuerza de cada compás (dB)
        double loud = -20;                 // lo fuerte que suena en sus partes fuertes (dB)
        boolean grid;                      // sus golpes son de fiar
        int phase8;                        // en qué compás empiezan sus frases de 8
        double conf;
        // (para rehacer los compases si se cambia su rejilla)
        float[] ms; double fps;
        // el plan
        double m = 1;                      // la rejilla a la mitad (0,5) o al doble (2) para encajar con el ritmo común
        boolean fit;                       // va al ritmo común
        double ratio = 1;                  // ritmo común / su ritmo
        int body, len, pre;                // su trozo: desde el compás body, len compases; pre compases antes, para entrar
        double gain = 1;
        int shift, keyOut = -1;            // medio tono arriba (1) o abajo (-1) para que case con las de al lado, y su tono así
        boolean inst;                      // (7.0 beta 3) sin su voz: solo la música
        float[] lv;                        // (8.0 fase 6) el volumen de sus pistas {voz, batería, bajo, resto} (null: entera)
        // 8.0 fase 3 · sus partes (intro, estrofa, estribillo…), en segundos para que valgan aunque se rehaga su rejilla,
        // y dónde empiezan sus frases de 16 compases (phT, en segundos; -1 si no se sabe)
        double[] secT = new double[0];     // dónde empieza cada parte (s)
        byte[] secK = new byte[0];         // qué es cada parte (Frases.INTRO…)
        int phase16;                       // en qué compás empiezan sus frases de 16
        double phT = -1;
        // 8.2 beta 1 · lo que Nova entiende además: dónde canta (NovaEscucha.voz: una medida cada NovaEscucha.PASO s, 1
        // canta y 0 no; null si no se sabe) y sus acordes (desde acT[j] s suena acK[j]: 0–11 mayor, 12–23 menor, -1 nada)
        float[] vt;
        double[] acT = new double[0];
        byte[] acK = new byte[0];
        // (8.2 beta 1 · el remix por secciones: de qué canción de tu lista es (su índice) y qué vez suena en el remix)
        int idx = -1, vez;
        // (8.4 · en una mezcla de DJ, el ritmo de su grupo: las que van seguidas con ritmos cercanos; 0: el común, Plan.T)
        double tc;
        Song(String id, String src, String title) { this.id = id; this.src = src; this.title = title; }
        /** Una copia tal como salió del análisis (el plan la cambia: así se puede volver a planear sin escucharla otra vez). */
        Song copy() {
            Song c = new Song(id, src, title);
            c.dur = dur; c.bpm = bpm; c.energy = energy; c.key = key; c.beats = beats.clone(); c.down = down;
            c.barT = barT.clone(); c.barE = barE.clone(); c.loud = loud; c.grid = grid; c.phase8 = phase8; c.conf = conf;
            c.ms = ms; c.fps = fps; c.keyOut = key;
            c.secT = secT.clone(); c.secK = secK.clone(); c.phase16 = phase16; c.phT = phT;
            c.vt = vt; c.acT = acT; c.acK = acK; c.idx = idx;
            return c;
        }
        /** 7.0 beta 2 · Una copia tal como está en el plan (para escuchar un paso suelto con otro trozo). */
        Song planned() {
            Song c = new Song(id, src, title);
            c.dur = dur; c.bpm = bpm; c.energy = energy; c.key = key; c.beats = beats; c.down = down; c.barT = barT; c.barE = barE;
            c.loud = loud; c.grid = grid; c.phase8 = phase8; c.conf = conf; c.ms = ms; c.fps = fps; c.m = m; c.fit = fit; c.ratio = ratio;
            c.body = body; c.len = len; c.pre = pre; c.gain = gain; c.shift = shift; c.keyOut = keyOut; c.inst = inst; c.lv = lv;
            c.secT = secT; c.secK = secK; c.phase16 = phase16; c.phT = phT;
            c.vt = vt; c.acT = acT; c.acK = acK; c.idx = idx; c.vez = vez; c.tc = tc;
            return c;
        }
        int bars() { return Math.max(0, barT.length - 1); }
        /** El compás que empieza más cerca de t (s). */
        int barAt(double t) { int b = 0; double bd = 1e18; for (int k = 0; k < barT.length; k++) { double d = Math.abs(barT[k] - t); if (d < bd) { bd = d; b = k; } } return b; }
        double bodyE() { double s = 0; int n = 0; for (int k = body; k < Math.min(barE.length, body + len); k++) { s += barE[k]; n++; } return n > 0 ? s / n : -60; }
        /** 8.0 fase 3 · Dónde empieza cada parte, en compases de su rejilla de ahora (la primera, en el 0). */
        int[] secBars() {
            int n = secT.length; int[] r = new int[n];
            for (int j = 0; j < n; j++) r[j] = j == 0 ? 0 : Math.max(r[j - 1], barAt(secT[j]));
            return r;
        }
        /** La parte que suena en el compás k (su índice en secT), o -1 si no se sabe. */
        int secAt(int k) { int[] sb = secBars(); int r = -1; for (int j = 0; j < sb.length; j++) if (sb[j] <= k) r = j; return r; }
        /** 8.2 beta 1 · Si se sabe dónde canta. */
        boolean oye() { return vt != null; }
        /** Cuánto canta de t0 a t1 (s de la canción): de 0 a 1; -1 si no se sabe. */
        double canta(double t0, double t1) { return NovaEscucha.canta(vt, t0, t1); }
        /** Cuánto canta en los compases [k0, k1) de su rejilla de ahora (-1 si no se sabe). */
        double cantaBars(double k0, double k1) {
            if (vt == null || barT.length < 2) return -1;
            return canta(tBar(k0), tBar(k1));
        }
        /** Dónde está (s) el compás k de su rejilla de ahora, con decimales (más allá del final, al mismo paso). */
        double tBar(double k) {
            int n = barT.length; if (n == 0) return 0;
            if (n == 1) return barT[0];
            int k0 = (int) Math.floor(k); double f = k - k0;
            if (k0 < 0) return barT[0] + k * (barT[1] - barT[0]);
            if (k0 >= n - 1) return barT[n - 1] + (k - (n - 1)) * (barT[n - 1] - barT[n - 2]);
            return barT[k0] + f * (barT[k0 + 1] - barT[k0]);
        }
        /** Si canta en esos compases (más de un 20 % del rato); si no se sabe, lo que diga siNoSe. */
        boolean cantaEn(double k0, double k1, boolean siNoSe) { double c = cantaBars(k0, k1); return c < 0 ? siNoSe : c > 0.2; }
        /** El acorde que suena en t (s de la canción): 0–11 mayor, 12–23 menor; -1 si no se sabe. */
        int acordeEn(double t) { int r = -1; for (int j = 0; j < acT.length && acT[j] <= t + 1e-6; j++) r = acK[j]; return r; }
        /** Lo que canta en total (de 0 a 1), o -1 si no se sabe. */
        double cuantoCanta() { if (vt == null || vt.length == 0) return -1; double m = 0; for (float v : vt) m += v; return m / vt.length; }
        /** 8.2 beta 1 · Su gancho: dónde empieza su primera parte fuerte (estribillo o drop), en s (-1 si no tiene). */
        double gancho() { for (int j = 0; j < secK.length; j++) if (Frases.fuerte(secK[j])) return secT[j]; return -1; }
        /** Lo que Nova ha entendido de ella, para leer: «122 BPM · La menor · canta el 60 % · el estribillo en 0:48». */
        String entiende() {
            StringBuilder b = new StringBuilder();
            b.append(Math.round(bpm)).append(" BPM");
            if (key >= 0) b.append(" · ").append(NovaEscucha.NOTA[key % 12]).append(key >= 12 ? " menor" : " mayor");
            double c = cuantoCanta();
            if (c >= 0) b.append(c < 0.05 ? " · sin voz" : " · canta el " + Math.round(c * 100) + " %");
            double g = gancho();
            if (g >= 0) { int ss = (int) Math.round(g); b.append(" · ").append(Frases.KIND[secK[secAtT(g)]]).append(" en ").append(ss / 60).append(':').append(String.format(Locale.US, "%02d", ss % 60)); }
            return b.toString();
        }
        private int secAtT(double t) { int r = 0; for (int j = 0; j < secT.length; j++) if (secT[j] <= t + 1e-6) r = j; return r; }

        /** 8.0 fase 3 · El análisis, guardado (para no escucharla otra vez otro día). Lo que el plan cambia no se guarda. */
        void write(java.io.File f) throws java.io.IOException {
            java.io.File tmp = new java.io.File(f.getPath() + ".tmp");
            try (java.io.DataOutputStream o = new java.io.DataOutputStream(new java.io.BufferedOutputStream(new java.io.FileOutputStream(tmp)))) {
                o.writeInt(ANA_VER); o.writeUTF(id); o.writeUTF(src);
                o.writeDouble(dur); o.writeDouble(bpm); o.writeDouble(conf); o.writeBoolean(grid); o.writeDouble(loud); o.writeDouble(fps);
                o.writeInt(down); o.writeDouble(phT);
                o.writeInt(beats.length); for (double v : beats) o.writeDouble(v);
                float[] e = ms == null ? new float[0] : ms;
                o.writeInt(e.length); for (float v : e) o.writeFloat(v);
                o.writeInt(secT.length); for (int j = 0; j < secT.length; j++) { o.writeDouble(secT[j]); o.writeByte(secK[j]); }
                // (8.2 beta 1 · dónde canta y sus acordes)
                o.writeInt(vt == null ? -1 : vt.length); if (vt != null) for (float v : vt) o.writeByte(v > 0.5f ? 1 : 0);
                o.writeInt(acT.length); for (int j = 0; j < acT.length; j++) { o.writeFloat((float) acT[j]); o.writeByte(acK[j]); }
            }
            if (!tmp.renameTo(f)) { f.delete(); if (!tmp.renameTo(f)) throw new java.io.IOException("no se puede guardar"); }
        }
        /** El análisis guardado de esta canción (null si no es de ella, es de otra versión o está roto). key y energy, los de ahora. */
        static Song read(java.io.File f, String id, String src, String title, int key, double energy) {
            if (f == null || !f.isFile()) return null;
            try (java.io.DataInputStream in = new java.io.DataInputStream(new java.io.BufferedInputStream(new java.io.FileInputStream(f)))) {
                if (in.readInt() != ANA_VER || !in.readUTF().equals(id) || !in.readUTF().equals(src)) return null;
                Song s = new Song(id, src, title);
                s.key = key; s.keyOut = key; s.energy = energy;
                s.dur = in.readDouble(); s.bpm = in.readDouble(); s.conf = in.readDouble(); s.grid = in.readBoolean(); s.loud = in.readDouble(); s.fps = in.readDouble();
                s.down = in.readInt(); s.phT = in.readDouble();
                int n = in.readInt(); if (n < 0 || n > 200000) return null;
                s.beats = new double[n]; for (int j = 0; j < n; j++) s.beats[j] = in.readDouble();
                n = in.readInt(); if (n < 0 || n > 5000000) return null;
                s.ms = new float[n]; for (int j = 0; j < n; j++) s.ms[j] = in.readFloat();
                n = in.readInt(); if (n < 0 || n > 10000) return null;
                s.secT = new double[n]; s.secK = new byte[n];
                for (int j = 0; j < n; j++) { s.secT[j] = in.readDouble(); s.secK[j] = in.readByte(); }
                n = in.readInt(); if (n < -1 || n > 200000) return null;
                if (n >= 0) { s.vt = new float[n]; for (int j = 0; j < n; j++) s.vt[j] = in.readByte(); }
                n = in.readInt(); if (n < 0 || n > 200000) return null;
                s.acT = new double[n]; s.acK = new byte[n];
                for (int j = 0; j < n; j++) { s.acT[j] = in.readFloat(); s.acK[j] = in.readByte(); }
                if (s.beats.length < 8 || s.bpm <= 0 || s.fps <= 0 || s.down < 0 || s.down > 3) return null;
                makeBars(s);
                return s;
            } catch (Exception e) { return null; }
        }
    }
    /** (la versión del análisis guardado: si cambia cómo se analiza, se vuelve a escuchar; 2: con dónde canta y sus acordes) */
    static final int ANA_VER = 4;   // (8.4 beta 3 · 3: el ritmo del reguetón y los parones; 9.0 beta 2 · 4: dónde canta, también en mono)

    /**
     * Analiza una canción: x = sus muestras (un canal) a sr (11 025, como el análisis de siempre). bpmHint, downHint y
     * key salen del análisis guardado (o 0, NaN y -1 si no lo hay); energy, de 0 a 1.
     */
    static Song analyze(String id, String src, String title, float[] x, int sr, double bpmHint, double downHint, int key, double energy) {
        Song s = new Song(id, src, title);
        s.key = key; s.energy = energy;
        final int hop = 128;
        int nf = Math.max(4, x.length / hop);
        double fps = sr / (double) hop;
        s.dur = x.length / (double) sr; s.fps = fps;
        float[] ms = new float[nf], lo = new float[nf];
        double lp = 0; int i = 0;
        for (int f = 0; f < nf; f++) {
            double a = 0, b = 0;
            for (int k = 0; k < hop; k++, i++) { double v = i < x.length ? x[i] : 0; a += v * v; lp += 0.082 * (v - lp); b += lp * lp; }
            ms[f] = (float) (a / hop); lo[f] = (float) (b / hop);
        }
        s.ms = ms;
        // la fuerza de los golpes: subidas de la energía (en logaritmo), menos la media de alrededor
        float[] on = new float[nf];
        double prev = Math.log(ms[0] + 1e-9);
        for (int f = 1; f < nf; f++) { double l = Math.log(ms[f] + 1e-9); on[f] = (float) Math.max(0, l - prev); prev = l; }
        {
            int M = Math.max(2, (int) Math.round(fps * 0.35)); float[] t = on.clone(); double acc = 0;
            for (int f = 0; f < nf; f++) { acc += t[f]; if (f >= M) acc -= t[f - M]; on[f] = (float) Math.max(0, t[f] - acc / Math.min(f + 1, M)); }
        }
        float[] lon = new float[nf];
        for (int f = 1; f < nf; f++) lon[f] = (float) Math.max(0, Math.sqrt(lo[f]) - Math.sqrt(lo[f - 1]));

        double bpm = bpmHint >= 60 && bpmHint <= 200 ? bpmHint : tempo(on, fps);
        bpm = dembow(on, lon, fps, bpm);
        if (bpm > 0) {
            double P = 60 * fps / bpm;
            int[] bf = track(on, P);
            if (bf.length >= 8) {
                double[] bt = new double[bf.length];
                for (int j = 0; j < bf.length; j++) bt[j] = bf[j] / fps;
                bt = smooth(bt, 60 / bpm);
                // ¿de fiar? la fuerza de los golpes donde caen frente a la de todo
                double onB = 0, onAll = 0;
                for (int j = 0; j < bf.length; j++) onB += Math.max(at(on, bf[j]), Math.max(at(on, bf[j] - 1), at(on, bf[j] + 1)));
                onB /= bf.length;
                for (int f = 0; f < nf; f++) onAll += on[f];
                onAll /= nf;
                s.conf = onB / (onAll + 1e-9);
                s.grid = s.conf >= 1.6;
                s.beats = bt;
                // el ritmo exacto: la mediana de lo que dura cada golpe
                double[] iv = new double[bt.length - 1];
                for (int j = 1; j < bt.length; j++) iv[j - 1] = bt[j] - bt[j - 1];
                Arrays.sort(iv);
                double med = iv[iv.length / 2];
                if (med > 0.2 && med < 1.2) bpm = 60 / med;
            }
        }
        if (s.beats.length < 8) {
            // sin ritmo claro: una rejilla de 120 por golpe, solo para contar compases
            bpm = 120; s.grid = false;
            int n = (int) (s.dur / 0.5) + 1; s.beats = new double[n];
            for (int j = 0; j < n; j++) s.beats[j] = j * 0.5;
        }
        s.bpm = bpm;
        // las notas que suenan en cada golpe (para el «uno» y para las partes de la canción)
        double[][] chroma = chromas(x, sr, s.beats);
        s.down = downbeat(s, lon, fps, downHint, chroma);
        makeBars(s);
        // 8.0 fase 3 · sus partes y sus frases
        Frases.analiza(s, chroma, on, lo);
        // 8.2 beta 1 · sus acordes (golpe a golpe, guardados donde cambian)
        acordes(s, chromasAcorde(x, sr, s.beats));
        // lo fuerte que suena (la mitad más fuerte de sus compases)
        float[] e = s.barE.clone(); Arrays.sort(e);
        double p = 0; int n = 0;
        for (int k = e.length / 2; k < e.length; k++) { p += Math.pow(10, e[k] / 10.0); n++; }
        s.loud = n > 0 ? 10 * Math.log10(p / n + 1e-12) : -30;
        return s;
    }

    private static double at(float[] a, int k) { return k >= 0 && k < a.length ? a[k] : 0; }

    /** 8.2 beta 1 · Los acordes de s (por las notas de cada golpe), guardados donde cambian (en s de la canción). */
    static void acordes(Song s, double[][] chroma) {
        int n = Math.min(chroma.length, s.beats.length);
        if (n < 2) { s.acT = new double[0]; s.acK = new byte[0]; return; }
        byte[] k = NovaEscucha.acordes(Arrays.copyOf(chroma, n));
        ArrayList<double[]> seg = new ArrayList<>();
        int last = -2;
        for (int j = 0; j < n; j++) if (k[j] != last) { seg.add(new double[] { s.beats[j], k[j] }); last = k[j]; }
        s.acT = new double[seg.size()]; s.acK = new byte[seg.size()];
        for (int j = 0; j < seg.size(); j++) { s.acT[j] = seg.get(j)[0]; s.acK[j] = (byte) seg.get(j)[1]; }
    }

    /** El ritmo: autocorrelación de los golpes entre 68 y 175 por minuto, tirando hacia ~115 (como el análisis de siempre). */
    /**
     * 8.4 beta 3 · El reguetón (el dembow): sus golpes van de 3 en 3 semicorcheas y engañan, y salía a 4/3 de su ritmo
     * (Maluma a 117 en vez de 88). El bombo, en cambio, cae en cada golpe: si los golpes de graves (lon) —y los demás (on)
     * no peor— se repiten mucho mejor a 3/4 del ritmo encontrado, ese es su ritmo. Si no, bpm tal cual.
     */
    static double dembow(float[] on, float[] lon, double fps, double bpm) {
        if (bpm <= 0) return bpm;
        int nf = on.length;
        int s0 = Math.min(nf - 1, (int) (4 * fps)), s1 = Math.min(nf, s0 + (int) (150 * fps));
        if (s1 - s0 < fps * 20) return bpm;
        double P = 60 * fps / bpm;
        double l1 = peine(lon, s0, s1, P), l3 = peine(lon, s0, s1, P * 4 / 3);
        double a1 = peine(on, s0, s1, P), a3 = peine(on, s0, s1, P * 4 / 3);
        return bpm * 0.75 >= 60 && l3 > 0.15 && l3 > 1.5 * Math.max(0.01, l1) && a3 > 0.95 * a1 ? bpm * 0.75 : bpm;
    }
    /** Cuánto se repite o (sin su media) a L, 2L y 4L tramas (de -1 a 1, la media de las tres). */
    static double peine(float[] o, int s0, int s1, double L) {
        int N = s1 - s0; double m = 0; for (int i = s0; i < s1; i++) m += o[i]; m /= N;
        double e = 0; for (int i = s0; i < s1; i++) e += (o[i] - m) * (o[i] - m);
        if (e <= 0) return 0;
        double t = 0;
        for (int k : new int[] { 1, 2, 4 }) {
            double b = -1e9;
            for (int d = -1; d <= 1; d++) {
                int lag = (int) Math.round(k * L) + d; if (lag <= 0 || lag >= N) continue;
                double c = 0; for (int i = s0; i < s1 - lag; i++) c += (o[i] - m) * (o[i + lag] - m);
                b = Math.max(b, c / e);
            }
            t += b;
        }
        return t / 3;
    }

    static double tempo(float[] on, double fps) {
        int nf = on.length;
        int s0 = Math.min(nf - 1, (int) (4 * fps)), s1 = Math.min(nf, s0 + (int) (150 * fps)), N = s1 - s0;
        if (N < fps * 8) return 0;
        int lmin = (int) Math.floor(fps * 60 / 175), lmax = (int) Math.ceil(fps * 60 / 68);
        double[] sc = new double[2 * lmax + 3];
        for (int L = lmin - 1; L <= 2 * lmax + 2; L++) { double a = 0; for (int i = s0; i < s1 - L; i++) a += on[i] * on[i + L]; sc[L] = a / Math.max(1, N - L); }
        double best = -1; int bL = lmin;
        for (int L = lmin; L <= lmax; L++) {
            double b = 60 * fps / L, q = Math.log(b / 115) / Math.log(2) / 0.6, w = Math.exp(-0.5 * q * q);
            double v = (sc[L] + 0.5 * sc[2 * L]) * (0.6 + 0.4 * w);
            if (v > best) { best = v; bL = L; }
        }
        double y0 = sc[bL - 1], y1 = sc[bL], y2 = sc[bL + 1], den = y0 - 2 * y1 + y2;
        double P = bL + (den != 0 ? Math.max(-0.5, Math.min(0.5, 0.5 * (y0 - y2) / den)) : 0);
        return 60 * fps / P;
    }

    /**
     * Los golpes, uno a uno (programación dinámica, como hacen los programas de DJ): cada golpe vale lo fuerte que suena
     * más lo mejor que se puede llegar a él desde el anterior, castigando que la distancia se aparte del ritmo.
     */
    static int[] track(float[] on, double P) {
        int nf = on.length;
        double mean = 0, sd = 0;
        for (float v : on) mean += v;
        mean /= nf;
        for (float v : on) sd += (v - mean) * (v - mean);
        sd = Math.sqrt(sd / nf) + 1e-9;
        double[] ls = new double[nf];
        for (int f = 0; f < nf; f++) ls[f] = (at(on, f - 2) + 4 * at(on, f - 1) + 6 * at(on, f) + 4 * at(on, f + 1) + at(on, f + 2)) / 16 / sd;
        int dmin = Math.max(1, (int) Math.round(P / 2)), dmax = Math.max(dmin + 1, (int) Math.round(2 * P));
        double[] pen = new double[dmax + 1];
        for (int d = dmin; d <= dmax; d++) { double q = Math.log(d / P); pen[d] = -100 * q * q; }
        double[] cs = new double[nf]; int[] bk = new int[nf];
        for (int t = 0; t < nf; t++) {
            double best = Double.NEGATIVE_INFINITY; int bi = -1;
            for (int d = dmin; d <= dmax && t - d >= 0; d++) { double v = cs[t - d] + pen[d]; if (v > best) { best = v; bi = t - d; } }
            cs[t] = ls[t] + (bi >= 0 ? best : 0);
            bk[t] = bi;
        }
        int end = -1; double be = Double.NEGATIVE_INFINITY;
        for (int t = Math.max(0, nf - (int) Math.round(P * 1.5)); t < nf; t++) if (cs[t] > be) { be = cs[t]; end = t; }
        ArrayList<Integer> out = new ArrayList<>();
        for (int t = end; t >= 0; t = bk[t]) out.add(t);
        int[] r = new int[out.size()];
        for (int j = 0; j < r.length; j++) r[j] = out.get(r.length - 1 - j);
        return r;
    }

    /** Afina los golpes: en cada trozo seguido (sin saltos raros), una recta por los 8 golpes de cada lado. */
    static double[] smooth(double[] bt, double beat) {
        int n = bt.length;
        double[] out = bt.clone();
        int a = 0;
        while (a < n) {
            int b = a + 1;
            while (b < n && Math.abs((bt[b] - bt[b - 1]) / beat - 1) < 0.2) b++;
            // [a, b) va seguido
            for (int j = a; j < b; j++) {
                int lo = Math.max(a, j - 8), hi = Math.min(b - 1, j + 8);
                if (hi - lo < 3) continue;
                double sx = 0, sy = 0, sxx = 0, sxy = 0; int m = 0;
                for (int k = lo; k <= hi; k++) { sx += k; sy += bt[k]; sxx += (double) k * k; sxy += k * bt[k]; m++; }
                double den = m * sxx - sx * sx;
                if (den == 0) continue;
                double sl = (m * sxy - sx * sy) / den, ic = (sy - sl * sx) / m;
                out[j] = ic + sl * j;
            }
            a = b;
        }
        return out;
    }

    /**
     * El «uno» de cada compás: de cada 4 golpes, el que más a menudo trae acorde nuevo (las notas que suenan cambian), el
     * de más ataque de graves y donde cambia de golpe la fuerza de compás a compás (las partes de la canción empiezan ahí).
     */
    static int downbeat(Song s, float[] lon, double fps, double hint, double[][] chroma) {
        double[] low = new double[4], nov = new double[4], chg = new double[4];
        double[] bt = s.beats;
        // (chroma: las notas de cada golpe, lo que suena entre un golpe y el siguiente)
        int[] cn = new int[4];
        for (int j = 1; j < bt.length; j++) {
            double[] a = chroma[j - 1], b = chroma[j];
            if (a == null || b == null) continue;
            double d = 0; for (int k = 0; k < 12; k++) d += a[k] * b[k];
            chg[j % 4] += 1 - d; cn[j % 4]++;
        }
        for (int k = 0; k < 4; k++) if (cn[k] > 0) chg[k] /= cn[k];
        for (int ph = 0; ph < 4; ph++) {
            int n = 0;
            for (int j = ph; j < bt.length; j += 4) { int f = (int) Math.round(bt[j] * fps); low[ph] += Math.max(at(lon, f), Math.max(at(lon, f - 1), at(lon, f + 1))); n++; }
            if (n > 0) low[ph] /= n;
            // (al cuadrado: un cambio entero en un compás pesa más que el mismo partido entre dos)
            double pe = Double.NaN; int m = 0;
            for (int j = ph; j + 4 < bt.length; j += 4) {
                double e = energyDb(s.ms, fps, bt[j], bt[j + 4]);
                if (!Double.isNaN(pe)) { nov[ph] += (e - pe) * (e - pe); m++; }
                pe = e;
            }
            if (m > 0) nov[ph] /= m;
        }
        double ml = 1e-12, mn = 1e-12, mc = 1e-12;
        for (int k = 0; k < 4; k++) { ml = Math.max(ml, low[k]); mn = Math.max(mn, nov[k]); mc = Math.max(mc, chg[k]); }
        int hp = -1;
        if (!Double.isNaN(hint)) { double bd = 1e9; for (int j = 0; j < bt.length; j++) { double d = Math.abs(bt[j] - hint); if (d < bd) { bd = d; hp = j % 4; } } if (bd > 0.12) hp = -1; }
        int best = 0; double bs = -1;
        for (int k = 0; k < 4; k++) { double v = 0.7 * low[k] / ml + 0.6 * nov[k] / mn + 1.0 * chg[k] / mc + (k == hp ? 0.25 : 0); if (v > bs) { bs = v; best = k; } }
        return best;
    }

    /** Las notas que suenan en cada golpe (12, de Do a Si, normalizadas), con una ventana de 2048 muestras en su mitad. */
    static double[][] chromas(float[] x, int sr, double[] bt) {
        final int N = 2048;
        double[] win = new double[N], re = new double[N], im = new double[N];
        for (int i = 0; i < N; i++) win[i] = 0.5 - 0.5 * Math.cos(2 * Math.PI * i / (N - 1));
        int[] pc = new int[N / 2];
        for (int b = 0; b < N / 2; b++) {
            double f = b * (double) sr / N;
            pc[b] = f < 60 || f > 2100 ? -1 : (int) (((Math.round(12 * Math.log(f / 440) / Math.log(2)) + 69) % 12 + 12) % 12);
        }
        double[][] out = new double[bt.length][];
        for (int j = 0; j + 1 < bt.length; j++) {
            int c = (int) Math.round((bt[j] + bt[j + 1]) / 2 * sr), a = c - N / 2;
            if (a < 0 || a + N > x.length) continue;
            for (int i = 0; i < N; i++) { re[i] = x[a + i] * win[i]; im[i] = 0; }
            fft(re, im);
            double[] ch = new double[12];
            for (int b = 1; b < N / 2; b++) if (pc[b] >= 0) ch[pc[b]] += Math.sqrt(re[b] * re[b] + im[b] * im[b]);
            double nn = 0; for (double v : ch) nn += v * v;
            nn = Math.sqrt(nn);
            if (nn < 1e-9) continue;
            for (int k = 0; k < 12; k++) ch[k] /= nn;
            out[j] = ch;
        }
        return out;
    }

    /**
     * 8.2 beta 1 · Las notas de cada golpe para los acordes: como las del tono, pero de 62 a 1500 Hz y pesando más lo grave
     * (el bajo dice la raíz; así los armónicos de la voz, que caen arriba, no se confunden con las notas del acorde; y lo
     * que queda del bombo, más abajo, tampoco).
     */
    static double[][] chromasAcorde(float[] x, int sr, double[] bt) {
        final int N = 2048;
        double[] win = new double[N], re = new double[N], im = new double[N], wt = new double[N / 2];
        for (int i = 0; i < N; i++) win[i] = 0.5 - 0.5 * Math.cos(2 * Math.PI * i / (N - 1));
        int[] pc = new int[N / 2];
        for (int b = 0; b < N / 2; b++) {
            double f = b * (double) sr / N;
            pc[b] = f < 62 || f > 1500 ? -1 : (int) (((Math.round(12 * Math.log(f / 440) / Math.log(2)) + 69) % 12 + 12) % 12);
            wt[b] = f <= 0 ? 0 : Math.min(1, 110 / f);
        }
        double[][] out = new double[bt.length][];
        for (int j = 0; j + 1 < bt.length; j++) {
            int c = (int) Math.round((bt[j] + bt[j + 1]) / 2 * sr), a = c - N / 2;
            if (a < 0 || a + N > x.length) continue;
            for (int i = 0; i < N; i++) { re[i] = x[a + i] * win[i]; im[i] = 0; }
            fft(re, im);
            double[] ch = new double[12];
            for (int b = 1; b < N / 2; b++) if (pc[b] >= 0) ch[pc[b]] += wt[b] * Math.sqrt(re[b] * re[b] + im[b] * im[b]);
            double nn = 0; for (double v : ch) nn += v * v;
            nn = Math.sqrt(nn);
            if (nn < 1e-9) continue;
            for (int k = 0; k < 12; k++) ch[k] /= nn;
            out[j] = ch;
        }
        return out;
    }

    static void fft(double[] re, double[] im) {
        int n = re.length;
        for (int i = 1, j = 0; i < n; i++) {
            int bit = n >> 1;
            for (; (j & bit) != 0; bit >>= 1) j ^= bit;
            j ^= bit;
            if (i < j) { double t = re[i]; re[i] = re[j]; re[j] = t; t = im[i]; im[i] = im[j]; im[j] = t; }
        }
        for (int len = 2; len <= n; len <<= 1) {
            double ang = -2 * Math.PI / len, wr = Math.cos(ang), wi = Math.sin(ang);
            for (int i = 0; i < n; i += len) {
                double cr = 1, ci = 0;
                for (int k = 0; k < len / 2; k++) {
                    int u = i + k, v = i + k + len / 2;
                    double xr = re[v] * cr - im[v] * ci, xi = re[v] * ci + im[v] * cr;
                    re[v] = re[u] - xr; im[v] = im[u] - xi; re[u] += xr; im[u] += xi;
                    double t = cr * wr - ci * wi; ci = cr * wi + ci * wr; cr = t;
                }
            }
        }
    }

    static double energyDb(float[] ms, double fps, double a, double b) {
        int fa = Math.max(0, (int) Math.floor(a * fps)), fb = Math.min(ms.length, (int) Math.ceil(b * fps));
        if (fb <= fa) return -90;
        double e = 0; for (int f = fa; f < fb; f++) e += ms[f];
        return 10 * Math.log10(e / (fb - fa) + 1e-10);
    }

    /** Los compases (desde el primer «uno») y la fuerza de cada uno; y dónde empiezan sus frases de 8 compases. */
    static void makeBars(Song s) {
        int nb = (s.beats.length - s.down) / 4;
        double beat = 60 / s.bpm;
        double[] bt = new double[nb + 1];
        for (int k = 0; k < nb; k++) bt[k] = s.beats[s.down + 4 * k];
        int last = s.down + 4 * nb;
        bt[nb] = last < s.beats.length ? s.beats[last] : (nb > 0 ? bt[nb - 1] + 4 * beat : 0);
        s.barT = bt;
        s.barE = new float[nb];
        for (int k = 0; k < nb; k++) s.barE[k] = (float) energyDb(s.ms, s.fps, bt[k], bt[k + 1]);
        double[] ph = new double[8];
        for (int k = 1; k < nb; k++) ph[k % 8] += Math.max(0, s.barE[k] - s.barE[k - 1]);
        int bp = 0; for (int r = 1; r < 8; r++) if (ph[r] > ph[bp]) bp = r;
        s.phase8 = bp; s.phase16 = bp;
        // 8.0 fase 3 · si ya se sabe dónde empiezan sus frases de 16 (de sus partes), de ahí
        if (s.phT >= 0 && nb > 0) { int b = s.barAt(s.phT); s.phase8 = b % 8; s.phase16 = b % 16; }
    }

    /** La rejilla al doble (m = 2: un golpe más entre cada dos) o a la mitad (m = 0,5: uno de cada dos, desde el «uno»). */
    static void retime(Song s, double m) {
        if (m == s.m) return;
        if (m == 2) {
            double[] b = new double[s.beats.length * 2 - 1];
            for (int j = 0; j < s.beats.length; j++) { b[2 * j] = s.beats[j]; if (j + 1 < s.beats.length) b[2 * j + 1] = (s.beats[j] + s.beats[j + 1]) / 2; }
            s.beats = b; s.down = (2 * s.down) % 4;
        } else if (m == 0.5) {
            int par = s.down % 2;
            int n = (s.beats.length - par + 1) / 2;
            double[] b = new double[n];
            for (int j = 0; j < n; j++) b[j] = s.beats[par + 2 * j];
            s.down = ((s.down - par) / 2) % 4;
            s.beats = b;
        }
        s.bpm *= m; s.m = m;
        makeBars(s);
    }

    // ======================================================================================== 1b · sus partes y sus frases
    /**
     * 8.0 fase 3 · Las partes de una canción (intro, estrofa, estribillo, subida, drop, puente y final) y dónde empiezan
     * sus frases de 8 y de 16 compases. Cada compás se describe por sus notas (las de sus 4 golpes), su fuerza, cuántos
     * graves lleva y cuántos golpes suenan, y se mira cuánto se parece a cada uno de los demás. Empieza una parte donde lo
     * de antes se parece entre sí y lo de después también, pero no lo uno a lo otro (como los análisis de estructura de
     * los programas de DJ), mejor si cae donde empiezan sus frases. Luego cada parte se nombra: las fuertes que se repiten
     * son el estribillo (o el drop, si llegan de golpe tras una subida o un parón y con más graves); la que crece justo
     * antes, la subida; la primera floja, la intro; la última floja, el final; una floja nueva tras el primer estribillo,
     * el puente; el resto, estrofas.
     */
    static final class Frases {
        static final int INTRO = 0, ESTROFA = 1, ESTRIBILLO = 2, SUBIDA = 3, DROP = 4, PUENTE = 5, FINAL = 6;
        static final String[] KIND = { "intro", "estrofa", "estribillo", "subida", "drop", "puente", "final" };
        static final String[] NOMBRE = { "Intro", "Estrofa", "Estribillo", "Subida", "Drop", "Puente", "Final" };
        static boolean fuerte(int k) { return k == ESTRIBILLO || k == DROP; }
        // (para las pruebas: lo que salió en la última)
        static double[] lastN = new double[0];

        static void analiza(Song s, double[][] chroma, float[] on, float[] lo) {
            int nb = s.bars();
            if (nb < 8) {
                s.secT = new double[] { nb > 0 ? s.barT[0] : 0 }; s.secK = new byte[] { (byte) ESTRIBILLO };
                s.phT = nb > 0 ? s.barT[0] : -1; s.phase8 = 0; s.phase16 = 0; lastN = new double[0];
                return;
            }
            // --- cada compás: su fuerza (E), sus graves frente a todo (B), cuántos golpes (O) y sus notas (C)
            double fps = s.fps;
            double[] E = new double[nb], B = new double[nb], O = new double[nb];
            double[][] C = new double[nb][];
            for (int k = 0; k < nb; k++) {
                E[k] = Math.max(-70, s.barE[k]);
                int fa = Math.max(0, (int) Math.floor(s.barT[k] * fps)), fb = Math.min(on.length, (int) Math.ceil(s.barT[k + 1] * fps));
                double ls = 0, os = 0; int n = 0;
                for (int f = fa; f < fb; f++) { ls += lo[f]; os += on[f]; n++; }
                B[k] = n > 0 ? Math.max(-40, 10 * Math.log10(ls / n + 1e-10) - s.barE[k]) : -40;
                O[k] = n > 0 ? os / n : 0;
                double[] c = new double[12]; boolean any = false;
                for (int q = 0; q < 4; q++) { int j = s.down + 4 * k + q; if (j < chroma.length && chroma[j] != null) { for (int t = 0; t < 12; t++) c[t] += chroma[j][t]; any = true; } }
                if (any) { double nn = 0; for (double v : c) nn += v * v; nn = Math.sqrt(nn); if (nn > 1e-9) { for (int t = 0; t < 12; t++) c[t] /= nn; C[k] = c; } }
            }
            double om = median(O) + 1e-9;
            // --- cuánto se parecen dos compases (de 0 a 1): la mitad por sus notas y la mitad por cómo suenan
            double[][] S = new double[nb][nb];
            for (int i = 0; i < nb; i++) for (int j = i; j < nb; j++) {
                double cc;
                if (C[i] != null && C[j] != null) { cc = 0; for (int t = 0; t < 12; t++) cc += C[i][t] * C[j][t]; }
                else cc = C[i] == null && C[j] == null ? 1 : 0.4;
                double de = (E[i] - E[j]) / 6, db = (B[i] - B[j]) / 8, dO = 0.5 * Math.log((O[i] + 0.05 * om) / (O[j] + 0.05 * om)) / Math.log(2);
                double v = 0.5 * cc + 0.5 * Math.exp(-Math.sqrt(de * de + db * db + dO * dO));
                S[i][j] = v; S[j][i] = v;
            }
            // --- dónde cambia: lo de antes frente a lo de después (4 y 8 compases a cada lado)
            double[] N = new double[nb + 1];
            for (int k = 2; k <= nb - 2; k++) {
                double v4 = foote(S, k, 4, nb), v8 = foote(S, k, 8, nb);
                N[k] = Double.isNaN(v8) ? v4 : 0.5 * v4 + 0.5 * v8;
            }
            // (8.4 beta 3 · un parón —un compás que se queda casi sin nada entre dos llenos— avisa de que empieza otra parte:
            // en el reguetón y el pop, donde todo suena igual de fuerte, es casi lo único que lo dice)
            for (int k = 3; k <= nb - 2; k++) {
                double d = Math.min((E[k - 3] + E[k - 2]) / 2, (E[k] + E[k + 1]) / 2) - E[k - 1];
                if (d >= 3) N[k] += 0.05 * Math.min(1.6, 0.6 + (d - 3) / 5);
            }
            lastN = N;
            // --- sus frases: donde más cambia, cada 8 compases (y cada 4, a medias), con algo de las subidas de fuerza
            double[] sc = new double[8], up = new double[8];
            for (int k = 2; k <= nb - 2; k++) { sc[k % 8] += N[k]; sc[(k + 4) % 8] += 0.5 * N[k]; }
            for (int k = 1; k < nb; k++) up[k % 8] += Math.max(0, E[k] - E[k - 1]);
            double ms = 1e-12, mu = 1e-12; for (int r = 0; r < 8; r++) { ms = Math.max(ms, sc[r]); mu = Math.max(mu, up[r]); }
            int r8 = 0; double best = -1;
            for (int r = 0; r < 8; r++) { double v = sc[r] / ms + 0.35 * up[r] / mu; if (v > best) { best = v; r8 = r; } }
            double h0 = 0, h1 = 0;
            for (int k = 1; k < nb; k++) {
                double v = N[k] + 0.05 * Math.max(0, E[k] - E[k - 1]);
                if (((k - r8) % 16 + 16) % 16 == 0) h0 += v; else if (((k - r8 - 8) % 16 + 16) % 16 == 0) h1 += v;
            }
            int r16 = h1 > h0 * 1.1 ? (r8 + 8) % 16 : r8;
            // --- dónde empieza cada parte: los cambios más claros (mejor donde empiezan las frases), a 4 compases o más
            double[] W = new double[nb + 1]; double mw = 0;
            for (int k = 2; k <= nb - 2; k++) {
                int ph = ((k - r8) % 8 + 8) % 8;
                W[k] = N[k] * (ph == 0 ? 1 : ph == 4 ? 0.85 : ph % 2 == 0 ? 0.6 : 0.45);
                mw = Math.max(mw, W[k]);
            }
            double thr = Math.max(0.045, 0.3 * mw);
            Integer[] ord = new Integer[Math.max(0, nb - 3)];
            for (int k = 2; k <= nb - 2; k++) ord[k - 2] = k;
            Arrays.sort(ord, (u, v) -> Double.compare(W[v], W[u]));
            ArrayList<Integer> cuts = new ArrayList<>();
            for (int k : ord) {
                if (W[k] < thr || cuts.size() >= nb / 4) break;
                boolean peak = true;
                for (int d = -2; d <= 2; d++) if (d != 0 && k + d >= 2 && k + d <= nb - 2 && W[k + d] > W[k]) peak = false;
                if (!peak) continue;
                boolean far = true; for (int c : cuts) if (Math.abs(c - k) < 4) far = false;
                if (far) cuts.add(k);
            }
            cuts.sort(null);
            ArrayList<int[]> secs = new ArrayList<>();   // {desde, hasta (sin incluir)}
            int st = 0; for (int c : cuts) { secs.add(new int[] { st, c }); st = c; }
            secs.add(new int[] { st, nb });
            // --- cómo es cada parte
            int ns = secs.size();
            double[] Es = new double[ns], Bs = new double[ns], Os = new double[ns];
            for (int j = 0; j < ns; j++) { int a = secs.get(j)[0], b = secs.get(j)[1]; Es[j] = powMean(E, a, b); Bs[j] = mean(B, a, b); Os[j] = mean(O, a, b); }
            // (las que se repiten: compás a compás, desde su principio, se parecen mucho)
            int[] cl = new int[ns]; for (int j = 0; j < ns; j++) cl[j] = j;
            for (int i = 0; i < ns; i++) for (int j = i + 1; j < ns; j++) if (same(S, secs.get(i), secs.get(j))) { int ci = root(cl, i), cj = root(cl, j); if (ci != cj) cl[Math.max(ci, cj)] = Math.min(ci, cj); }
            for (int j = 0; j < ns; j++) cl[j] = root(cl, j);
            double emax = -1e9, emin = 1e9;
            for (int j = 0; j < ns; j++) if (len(secs, j) >= 4 || ns == 1) { emax = Math.max(emax, Es[j]); emin = Math.min(emin, Es[j]); }
            if (emax < -1e8) for (int j = 0; j < ns; j++) { emax = Math.max(emax, Es[j]); emin = Math.min(emin, Es[j]); }
            // (las fuertes: el grupo que más suena y más se repite, y cualquier otra casi igual de fuerte)
            int main = -1; double mbest = -1e9;
            boolean flat = emax - emin < 2.5;
            for (int j = 0; j < ns; j++) {
                if (cl[j] != j) continue;
                int cnt = 0; double se = 0, mx = -1e9;
                for (int q = 0; q < ns; q++) if (cl[q] == j) { cnt++; se += Es[q]; mx = Math.max(mx, Es[q]); }
                double me = se / cnt;
                if (!flat && mx < emax - 3) continue;
                double v = flat ? cnt * 10 + me * 0.1 : me + 1.2 * (cnt - 1);
                if (v > mbest) { mbest = v; main = j; }
            }
            int[] K = new int[ns]; Arrays.fill(K, -1);
            for (int j = 0; j < ns; j++) {
                boolean inMain = cl[j] == main && (flat || Es[j] >= emax - 4);
                boolean loud = !flat && Es[j] >= emax - 1.5 && len(secs, j) >= 4;
                if (inMain || loud) K[j] = ESTRIBILLO;
            }
            // (la primera floja: la intro; la última floja, o que se apaga: el final)
            if (K[0] < 0) K[0] = INTRO;
            int last = ns - 1;
            if (last > 0) {
                double sl = slope(E, secs.get(last)[0], secs.get(last)[1]);
                if (K[last] < 0 || (len(secs, last) <= 16 && (sl <= -1.0 || Es[last] < emax - 3))) K[last] = FINAL;
            }
            // (justo antes de una fuerte, la que crece: la subida; si es larga y solo crece al final, su final)
            for (int j = ns - 1; j >= 1; j--) {
                if (!fuerte(K[j]) || K[j - 1] >= 0) continue;
                int a = secs.get(j - 1)[0], b = secs.get(j - 1)[1], L = b - a;
                boolean grows = slope(E, a, b) >= 0.35 || E[b - 1] - E[a] >= 3 || ratioLate(O, a, b) >= 1.3;
                boolean endGrows = L >= 12 && (slope(E, b - 4, b) >= 0.6 || mean(O, b - 4, b) >= 1.3 * mean(O, a, b - 4) || E[b - 1] - E[b - 4] >= 3);
                if (endGrows) {
                    secs.add(j, new int[] { b - 4, b }); secs.get(j - 1)[1] = b - 4;
                    K = insert(K, j, SUBIDA); Es = insertD(Es, j, powMean(E, b - 4, b)); Bs = insertD(Bs, j, mean(B, b - 4, b)); Os = insertD(Os, j, mean(O, b - 4, b));
                    cl = insert(cl, j, -1 - j); ns++;
                } else if (grows && L <= 16) K[j - 1] = SUBIDA;
            }
            // (¿drop o estribillo? drop si las fuertes llegan de golpe tras una subida o un parón, y con más graves)
            int drops = 0, tot = 0;
            for (int j = 1; j < ns; j++) {
                if (!fuerte(K[j])) continue;
                tot++;
                int p = j - 1;
                boolean before = K[p] == SUBIDA || Es[p] <= Es[j] - 6;
                double pE = Es[p], pB = Bs[p];
                if (K[p] == SUBIDA && p >= 1 && !fuerte(K[p - 1])) { pE = Math.min(pE, Es[p - 1]); pB = Math.min(pB, Bs[p - 1]); }
                if (before && Es[j] - pE >= 4.5 && Bs[j] >= pB + 1.5) drops++;
            }
            if (tot > 0 && drops * 2 >= tot && drops >= 1) for (int j = 0; j < ns; j++) if (K[j] == ESTRIBILLO) K[j] = DROP;
            // (las flojas de después del primer estribillo: un parón entre dos fuertes, o algo nuevo, es el puente)
            int firstLoud = -1; for (int j = 0; j < ns; j++) if (fuerte(K[j])) { firstLoud = j; break; }
            for (int j = 0; j < ns; j++) {
                if (K[j] >= 0) continue;
                boolean puente = false;
                if (firstLoud >= 0 && j > firstLoud) {
                    boolean loudAfter = false; for (int q = j + 1; q < ns; q++) if (fuerte(K[q])) loudAfter = true;
                    boolean seenBefore = false; for (int q = 0; q < firstLoud; q++) if (cl[q] == cl[j]) seenBefore = true;
                    int cnt = 0; for (int q = 0; q < ns; q++) if (cl[q] == cl[j]) cnt++;
                    puente = loudAfter && (Es[j] <= emax - 6 || (!seenBefore && cnt == 1));
                }
                K[j] = puente ? PUENTE : ESTROFA;
            }
            // (lo que queda tras la última fuerte, si es corto —16 compases o menos—, es todo el final)
            int lastLoud = -1; for (int j = 0; j < ns; j++) if (fuerte(K[j])) lastLoud = j;
            if (lastLoud >= 0 && lastLoud < ns - 1 && nb - secs.get(lastLoud + 1)[0] <= 16) for (int j = lastLoud + 1; j < ns; j++) K[j] = FINAL;
            // (dos seguidas con el mismo nombre son la misma parte)
            ArrayList<int[]> fin = new ArrayList<>();
            for (int j = 0; j < ns; j++) {
                if (!fin.isEmpty() && fin.get(fin.size() - 1)[2] == K[j]) fin.get(fin.size() - 1)[1] = secs.get(j)[1];
                else fin.add(new int[] { secs.get(j)[0], secs.get(j)[1], K[j] });
            }
            s.secT = new double[fin.size()]; s.secK = new byte[fin.size()];
            for (int j = 0; j < fin.size(); j++) { s.secT[j] = s.barT[fin.get(j)[0]]; s.secK[j] = (byte) fin.get(j)[2]; }
            int k16 = r16 < nb ? r16 : r8;
            s.phT = s.barT[k16]; s.phase8 = k16 % 8; s.phase16 = k16 % 16;
        }

        /** Lo de antes de k frente a lo de después (w compases a cada lado): se parece entre sí y no a lo del otro lado. */
        static double foote(double[][] S, int k, int w, int nb) {
            int l = Math.min(w, k), r = Math.min(w, nb - k);
            if (l < Math.max(2, w - 2) || r < Math.max(2, w - 2)) return Double.NaN;
            double ll = 0, rr = 0, lr = 0;
            for (int a = k - l; a < k; a++) { for (int b = k - l; b < k; b++) ll += S[a][b]; for (int b = k; b < k + r; b++) lr += S[a][b]; }
            for (int a = k; a < k + r; a++) for (int b = k; b < k + r; b++) rr += S[a][b];
            return Math.max(0, 0.5 * (ll / (l * l) + rr / (r * r)) - lr / (l * r));
        }
        /** Dos partes son la misma (repetida): compás a compás desde su principio se parecen mucho. */
        static boolean same(double[][] S, int[] u, int[] v) {
            int n = Math.min(u[1] - u[0], v[1] - v[0]);
            if (n < 2) return false;
            double m = 0; for (int t = 0; t < n; t++) m += S[u[0] + t][v[0] + t];
            return m / n >= 0.8;
        }
        static int root(int[] cl, int j) { while (cl[j] != j) j = cl[j]; return j; }
        static int len(List<int[]> secs, int j) { return secs.get(j)[1] - secs.get(j)[0]; }
        static double mean(double[] x, int a, int b) { double m = 0; int n = 0; for (int k = Math.max(0, a); k < Math.min(x.length, b); k++) { m += x[k]; n++; } return n > 0 ? m / n : 0; }
        static double powMean(double[] x, int a, int b) { double m = 0; int n = 0; for (int k = Math.max(0, a); k < Math.min(x.length, b); k++) { m += Math.pow(10, x[k] / 10); n++; } return n > 0 ? 10 * Math.log10(m / n + 1e-12) : -70; }
        static double median(double[] x) { double[] y = x.clone(); Arrays.sort(y); return y.length > 0 ? y[y.length / 2] : 0; }
        /** Lo que sube su fuerza por compás (dB), una recta por sus compases. */
        static double slope(double[] x, int a, int b) {
            a = Math.max(0, a); b = Math.min(x.length, b);
            int n = b - a; if (n < 3) return 0;
            double sx = 0, sy = 0, sxx = 0, sxy = 0;
            for (int k = a; k < b; k++) { double t = k - a; sx += t; sy += x[k]; sxx += t * t; sxy += t * x[k]; }
            double den = n * sxx - sx * sx; return den == 0 ? 0 : (n * sxy - sx * sy) / den;
        }
        /** Cuántos más golpes suenan en su segunda mitad que en la primera. */
        static double ratioLate(double[] O, int a, int b) { int h = (a + b) / 2; return (mean(O, h, b) + 1e-9) / (mean(O, a, h) + 1e-9); }
        static int[] insert(int[] x, int at, int v) { int[] y = new int[x.length + 1]; System.arraycopy(x, 0, y, 0, at); y[at] = v; System.arraycopy(x, at, y, at + 1, x.length - at); return y; }
        static double[] insertD(double[] x, int at, double v) { double[] y = new double[x.length + 1]; System.arraycopy(x, 0, y, 0, at); y[at] = v; System.arraycopy(x, at, y, at + 1, x.length - at); return y; }

        /** Las partes de s, para leer: «intro 0 · estrofa 8 · estribillo 24…» (en compases de su rejilla de ahora). */
        static String text(Song s) {
            int[] sb = s.secBars(); StringBuilder b = new StringBuilder();
            for (int j = 0; j < sb.length; j++) { if (j > 0) b.append(" · "); b.append(KIND[s.secK[j]]).append(' ').append(sb[j]); }
            return b.toString();
        }
    }

    // ======================================================================================== 2 · el plan
    public static final class Plan {
        final List<Song> order = new ArrayList<>();
        double T;
        int[] trans = new int[0], xBars = new int[0];
        boolean[] phrase = new boolean[0];
        float[][] curves = new float[0][];   // (7.0 beta 2) las curvas de los pasos «personal»
        int[] vz = new int[0];               // (7.0 beta 3) 1: en ese paso se quita la voz de la que se va
        boolean stems;                       // (7.0 beta 3) se pueden separar voces
        // (8.0 · los efectos: la cadena de cada canción, en el orden del remix, y la del total)
        final List<List<NovaFx.Spec>> fx = new ArrayList<>();
        List<NovaFx.Spec> fxTotal = new ArrayList<>();
        boolean novaFx;
        // (8.0 fase 4 · los sonidos de Nova, de su sintetizador)
        final List<NovaSynth.Sonido> sonidos = new ArrayList<>();
        boolean novaSynth;
        // (8.0 fase 5 · su personalidad, si es melódico, los parones antes de cada corte y los arreglos)
        int perso = -1;
        boolean melodico;
        boolean[] paron = new boolean[0];
        final List<Arreglo> arreglos = new ArrayList<>();
        // (8.0 fase 6 · las 4 pistas: si se pueden separar y en qué pasos se mezcla por pistas)
        boolean pistas;
        int[] pt = new int[0];
        int nPistas() { int k = 0; for (int v : pt) if (v == 1) k++; return k; }
        // (8.0 fase 7 · el mastering)
        boolean master = true;
        double masterLufs = -14;
        final List<String> warn = new ArrayList<>();
        // (8.2 beta 1 · por secciones: lo pedido, en minutos, y si va por secciones; y lo que Nova cambió por la voz de las canciones)
        double minutos;
        /** (8.2 beta 4) donde Nova no habla (retocando una sección: «sin mi voz aquí»): {desde, hasta}, en s del remix */
        final List<double[]> calla = new ArrayList<>();
        boolean secciones;
        int porVoz;
        int outro, style = FIESTA;
        double perSong = 60;
        long seed;
        // (8.2 beta 2 · la banda de Nova: si toca, su género (de NovaBanda), si es una canción entera convertida y los compases
        // de su intro de DJ, ella sola antes de que entre la primera)
        boolean banda, convierte;
        // (8.4 · una mezcla de DJ: las canciones casi enteras, sin banda, ni voz, ni efectos de Nova)
        boolean mezcla;
        int genero = -1, introBanda;
        // (8.2 beta 5 · cómo entra: NovaBanda.E_…)
        int entrada;
        // (8.2 beta 5 · los efectos que eligió Nova en cada paso y en la despedida, por su nombre: «fundido:dub»…)
        final List<String> recetas = new ArrayList<>();
        // (8.2 beta 7 · con qué repertorio: Opts.fxv)
        int fxv = FXV;
        // (8.3 · cómo mezcla: Opts.mv)
        int mv = MV;

        String info() {
            StringBuilder b = new StringBuilder();
            b.append("{\"T\":").append(r2(T)).append(",\"style\":\"").append(SNAME[style]).append("\",\"perSong\":").append(r2(perSong))
                .append(",\"seed\":").append(seed).append(",\"songs\":[");
            for (int i = 0; i < order.size(); i++) {
                Song s = order.get(i);
                if (i > 0) b.append(',');
                b.append("{\"id\":\"").append(esc(s.id)).append("\",\"bpm\":").append(r2(s.bpm)).append(",\"fit\":").append(s.fit)
                    .append(",\"ratio\":").append(r2(s.ratio)).append(",\"body\":").append(s.body).append(",\"len\":").append(s.len)
                    .append(",\"pre\":").append(s.pre).append(",\"bodyAt\":").append(r2(s.body < s.barT.length ? s.barT[s.body] : 0))
                    .append(",\"down\":").append(s.down).append(",\"grid\":").append(s.grid).append(",\"conf\":").append(r2(s.conf))
                    .append(",\"gain\":").append(r2(20 * Math.log10(s.gain))).append(",\"key\":\"").append(keyCode(s.key)).append("\",\"shift\":").append(s.shift)
                    .append(",\"keyOut\":\"").append(keyCode(s.keyOut)).append("\",\"secs\":").append(r2(s.len * 4 * 60 / (s.fit ? T : s.bpm))).append(",\"inst\":").append(s.inst)
                    .append(",\"pistas\":").append(lvJson(s.lv)).append(",\"ph\":").append(s.phase8).append(",\"partes\":\"").append(Frases.text(s)).append("\"}");
            }
            b.append("],\"trans\":[");
            for (int i = 0; i < trans.length; i++) { if (i > 0) b.append(','); b.append("{\"t\":\"").append(TNAME[trans[i]]).append("\",\"bars\":").append(xBars[i]).append(",\"voz\":").append(phrase[i]).append(",\"curvas\":").append(i < curves.length && curves[i] != null).append(",\"quita\":").append(i < vz.length && vz[i] == 1).append(",\"sep\":").append(sepStep(this, i)).append(",\"pistas\":").append(i < pt.length && pt[i] == 1).append('}'); }
            int nf = fxTotal.size(); for (List<NovaFx.Spec> l : fx) nf += l.size();
            b.append("],\"stems\":").append(stems).append(",\"warn\":").append(warn.size()).append(",\"efectos\":").append(nf).append(",\"novaFx\":").append(novaFx)
                .append(",\"sonidos\":").append(sonidos.size()).append(",\"novaSynth\":").append(novaSynth)
                .append(",\"perso\":\"").append(perso >= 0 ? PNAME[perso] : "").append("\",\"melodico\":").append(melodico)
                .append(",\"arreglos\":").append(arreglos.size()).append(",\"parones\":").append(nParon())
                .append(",\"pistas\":").append(pistas).append(",\"pasosPistas\":").append(nPistas()).append(",\"necesita\":").append(sepNeed(this))
                .append(",\"master\":").append(master).append(",\"masterLufs\":").append(r2(masterLufs))
                .append(",\"banda\":").append(banda).append(",\"genero\":\"").append(genero >= 0 ? NovaBanda.GENEROS[genero] : "").append("\",\"convierte\":").append(convierte)
                .append(",\"entrada\":\"").append(NovaBanda.ENTRADAS[Math.max(0, Math.min(entrada, NovaBanda.ENTRADAS.length - 1))]).append('"')
                .append(",\"nBanda\":").append(nBanda(this)).append(",\"recetas\":\"").append(String.join(" ", recetas)).append("\"").append('}');
            return b.toString();
        }

        /** 8.0 fase 3 · Las partes de s que suenan (con «parte»: entrada, trozo o final), en compases, para la partitura. */
        static String secciones(Song s, int outro) {
            int a0 = s.body - s.pre, a1 = s.body, a2 = s.body + s.len, a3 = a2 + outro;
            int[] sb = s.secBars(); int ns = sb.length;
            ArrayList<Integer> cut = new ArrayList<>();
            for (int k : new int[] { a0, a1, a2, a3 }) if (!cut.contains(k)) cut.add(k);
            for (int k : sb) if (k > a0 && k < a3 && !cut.contains(k)) cut.add(k);
            cut.sort(null);
            StringBuilder b = new StringBuilder(); String pn = null, pk = null; int pc = 0;
            for (int q = 0; q + 1 < cut.size(); q++) {
                int from = cut.get(q), to = cut.get(q + 1);
                if (to <= from) continue;
                String parte = from < a1 ? "entrada" : from < a2 ? "trozo" : "final";
                int j = -1; for (int t = 0; t < ns; t++) if (sb[t] <= from) j = t;
                String kind = j >= 0 ? Frases.KIND[s.secK[j]] : parte;
                if (kind.equals(pk) && parte.equals(pn)) { pc += to - from; continue; }
                if (pk != null) b.append(b.length() > 0 ? "," : "").append("{\"n\":\"").append(pk).append("\",\"compases\":").append(pc).append(",\"parte\":\"").append(pn).append("\"}");
                pk = kind; pn = parte; pc = to - from;
            }
            if (pk != null) b.append(b.length() > 0 ? "," : "").append("{\"n\":\"").append(pk).append("\",\"compases\":").append(pc).append(",\"parte\":\"").append(pn).append("\"}");
            return b.toString();
        }

        /** (8.0 fase 5) Cuántos parones hay. */
        int nParon() { int k = 0; for (boolean b : paron) if (b) k++; return k; }

        /** La cadena de la canción i del orden (vacía si no tiene). */
        List<NovaFx.Spec> fxDe(int i) { return i >= 0 && i < fx.size() ? fx.get(i) : new ArrayList<>(); }

        /**
         * 8.0 · La partitura del remix: todo lo que va a sonar, por escrito (versión 1). Pistas (cada canción, su trozo en
         * compases, sus secciones y su cadena de efectos, con sus curvas en compases desde su trozo), pasos (cómo entra cada
         * una) y el maestro (la cadena del total). El motor la toca tal cual; se guarda con el remix y con el proyecto.
         */
        String partitura() {
            StringBuilder b = new StringBuilder();
            b.append("{\"partitura\":1,\"ritmo\":").append(r2(T)).append(",\"estilo\":\"").append(SNAME[style]).append("\",\"version\":").append(seed)
                .append(",\"personalidad\":").append(perso >= 0 ? "\"" + PNAME[perso] + "\"" : "null").append(",\"melodico\":").append(melodico)
                .append(",\"voces\":").append(stems).append(",\"cuatroPistas\":").append(pistas).append(",\"novaFx\":").append(novaFx)
                // (8.2 beta 2 · la banda de Nova: su género, si quita la batería y el bajo de verdad —con las 4 pistas— y si es una canción entera)
                .append(",\"banda\":").append(banda ? "{\"genero\":\"" + NovaBanda.GENEROS[genero] + "\",\"bombeo\":" + NovaFx.num((float) NovaBanda.BOMBEO[genero]) + ",\"quita\":\"" + (pistas ? "pistas" : "graves") + "\",\"entera\":" + convierte + "}" : "null")
                .append(",\"pistas\":[");
            for (int i = 0; i < order.size(); i++) {
                Song s = order.get(i);
                if (i > 0) b.append(',');
                double bar = 4 * 60 / (s.fit ? T : s.bpm);
                b.append("{\"id\":\"").append(esc(s.id)).append("\",\"titulo\":\"").append(esc(s.title)).append("\",\"desde\":").append(r2(s.body < s.barT.length ? s.barT[s.body] : 0))
                    .append(",\"compas\":").append(r2(bar)).append(",\"alRitmo\":").append(s.fit).append(",\"tono\":\"").append(keyCode(s.keyOut)).append("\",\"semitono\":").append(s.shift)
                    .append(",\"sinVoz\":").append(s.inst).append(",\"niveles\":").append(lvJson(s.lv)).append(",\"volumen\":").append(r2(20 * Math.log10(s.gain))).append(",\"secciones\":[");
                // (8.0 fase 3: sus partes de verdad —intro, estrofa, estribillo…— en lo que suena de ella: por dónde
                // entra, su trozo y, en la última, su final)
                b.append(secciones(s, i == order.size() - 1 ? outro : 0));
                b.append("],\"efectos\":").append(NovaFx.Spec.json(fxDe(i))).append('}');
            }
            b.append("],\"pasos\":[");
            for (int i = 0; i < trans.length; i++) {
                if (i > 0) b.append(',');
                b.append("{\"tipo\":\"").append(TNAME[trans[i]]).append("\",\"compases\":").append(xBars[i]).append(",\"fraseDeNova\":").append(phrase[i])
                    .append(",\"quitaVoz\":").append(i < vz.length && vz[i] == 1).append(",\"paron\":").append(i < paron.length && paron[i]).append(",\"porPistas\":").append(i < pt.length && pt[i] == 1);
                if (i < curves.length && curves[i] != null) {
                    b.append(",\"curvas\":[");
                    for (int k = 0; k < curves[i].length; k++) { if (k > 0) b.append(','); b.append(NovaFx.num(curves[i][k])); }
                    b.append(']');
                }
                b.append('}');
            }
            // (8.0 fase 4 · los sonidos de Nova: cada uno en su canción, en compases desde su trozo, y en su tono)
            // (8.0 fase 5 · los arreglos: intros y finales de DJ, parones, roturas y variaciones)
            b.append("],\"arreglos\":").append(Arreglo.json(arreglos));
            b.append(",\"sonidosDeNova\":").append(novaSynth).append(",\"sonidos\":").append(NovaSynth.Sonido.json(sonidos));
            b.append(",\"maestro\":{\"efectos\":").append(NovaFx.Spec.json(fxTotal)).append(",\"techo\":-1")
                .append(",\"mastering\":{\"on\":").append(master).append(",\"lufs\":").append(r2(masterLufs)).append(",\"techo\":-1}}}");
            return b.toString();
        }
    }
    /**
     * 8.0 fase 5 · Un arreglo de Nova: «intro» y «final» (su caja de ritmos al empezar y al acabar), «paron» (un golpe de
     * silencio antes de un corte), «rotura» (dentro de un trozo largo, se queda sin graves, sube y vuelve con un golpe) y
     * «variacion» (un redoble de la propia canción al acabar una frase). En compases desde el trozo de su canción.
     */
    static final class Arreglo {
        final String t; final int pista; final float compas, compases;
        Arreglo(String t, int pista, float compas, float compases) { this.t = t; this.pista = pista; this.compas = compas; this.compases = compases; }
        String json() { return "{\"t\":\"" + t + "\",\"pista\":" + pista + ",\"compas\":" + NovaFx.num(compas) + ",\"compases\":" + NovaFx.num(compases) + "}"; }
        static String json(List<Arreglo> l) { StringBuilder b = new StringBuilder("["); for (int i = 0; i < l.size(); i++) { if (i > 0) b.append(','); b.append(l.get(i).json()); } return b.append(']').toString(); }
    }
    /**
     * 8.0 fase 5 · Lo que le pides a Nova con tus palabras («convierte esta pop en techno melódico y mantén la voz»), en
     * opciones del remix: la personalidad o el estilo, «melódico», la voz (mantenerla o quitarla), lo largo, y sin sus
     * efectos o sin sus sonidos. texto(): lo que ha entendido, para decírtelo. Sin red ni cerebro: con reglas, al momento.
     */
    static final class Pide {
        int perso = -1, style = -1, voz = -1;
        double perSong = -1;
        /** 8.2 beta 1 · los minutos que pides (5, 8, 12 o 20: los que más se acercan a lo que dices; -1 si no lo dices) y si lo dijiste con números */
        double minutos = -1; boolean minNum;
        boolean melodico, sinEfectos, sinSonidos;
        int master = -1;          // (8.0 fase 7) 0 sin mastering · 2 fuerte, de club
        boolean convierte, sinBanda;   // (8.2 beta 2) «convierte esta canción en…» · «sin tu banda»
        static String norm(String s) {
            String t = java.text.Normalizer.normalize(s == null ? "" : s.toLowerCase(Locale.ROOT), java.text.Normalizer.Form.NFD).replaceAll("\\p{M}", "");
            return " " + t.replaceAll("[^a-z0-9]+", " ").trim() + " ";
        }
        private static boolean has(String t, String re) { return java.util.regex.Pattern.compile(re).matcher(t).find(); }
        static Pide de(String frase) {
            Pide q = new Pide();
            String t = norm(frase);
            if (t.trim().isEmpty()) return q;
            final String V = "(la |su |las |sus |el )?(voz|voces|cantante|vocal|vocales)";
            // (8.2 beta 2 · los géneros nuevos primero: «deep house» antes que «house», «techno industrial» antes que «techno»…)
            // (8.2 beta 6 · los latinos, antes que nada: «salsa» no es otra cosa)
            if (has(t, " (salsa|salsera|salsero|salseras|salseros|salsa brava|mambo|son cubano|timba) ")) q.perso = SALSA;
            else if (has(t, " (cumbia|cumbias|cumbiera|cumbiero|cumbion|sonidera|sonidero) ")) q.perso = CUMBIA;
            else if (has(t, " (merengue|merengues|merenguera|merenguero|perico ripiao|tipico dominicano) ")) q.perso = MERENGUE;
            else if (has(t, " (vallenato|vallenatos|vallenata|vallenatas|paseo vallenato) ")) q.perso = VALLENATO;
            else if (has(t, " (bachata|bachatas|bachatera|bachatero|bachateras|bachateros) ")) q.perso = BACHATA;
            else if (has(t, " (dembow|dembo) ")) q.perso = DEMBOW;
            else if (has(t, " (big room|festival|festivales|festivalero|festivalera|festivaleros|festivaleras) ")) q.perso = FESTIVAL;
            else if (has(t, " (industrial|hard techno|hardtechno|techno duro|tecno duro|techno oscuro|tecno oscuro) ")) q.perso = INDUSTRIAL;
            else if (has(t, " (deep house|deep|house profundo) ")) q.perso = DEEP;
            else if (has(t, " (melodic techno|melodic|techno melodic[oa]|tecno melodic[oa]|tekno melodic[oa]) ")) q.perso = MELODIC;
            else if (has(t, " (edm) ")) q.perso = EDM;
            else if (has(t, " (techno|tecno|tekno) ")) q.perso = TECHNO;
            else if (has(t, " (house|jaus) ")) q.perso = HOUSE;
            else if (has(t, " (hip hop|hiphop|rap|trap|boom bap) ")) q.perso = HIPHOP;
            else if (has(t, " (ambient|ambiental|atmosferic[oa]s?) ")) q.perso = AMBIENT;
            if (q.perso < 0) {
                if (has(t, " (reggaeton|regueton|reguet[oó]n|perreo|urbano|urbana) ")) q.style = REGUETON;
                else if (has(t, " (chill|relajad[oa]s?|relajante|tranquil[oa]s?|suave|lofi|lo fi|para dormir) ")) q.style = CHILL;
                else if (has(t, " (electronic[oa]s?|electro) ")) q.style = ELECTRO;
                else if (has(t, " (fiesta|party|bailar|bailable|marcha|energia|energetic[oa]s?|potente|a tope|canero|canera|fuerte) ")) q.style = FIESTA;
                // (8.2 beta 4 · y para qué lo quieres: «algo para correr», «para estudiar», «para conducir de noche»)
                else if (has(t, " (correr|running|entrenar|entreno|gym|gimnasio|deporte|ejercicio|cardio|pesas|motivar\\w*|animar\\w*) ")) q.style = FIESTA;
                else if (has(t, " (estudiar|concentrar\\w*|leer|trabajar|relajar\\w*|descansar|meditar|dormir|calma) ")) q.style = CHILL;
                else if (has(t, " (conducir|coche|carretera|viaje|viajar|noche|nocturn[oa]s?|oscur[oa]s?) ")) q.style = ELECTRO;
            }
            q.melodico = has(t, " (melodic[oa]s?|con melodia|mas melodia|melodioso|melodiosa|emotiv[oa]s?|armonios[oa]s?) ");
            if (q.perso == TECHNO && q.melodico) q.perso = MELODIC;   // (8.2 beta 2 · «techno con melodía»: el Melodic Techno)
            if (q.perso == MELODIC) q.melodico = true;
            // (8.2 beta 2 · «convierte esta canción en…», «transfórmala en…», «hazla techno»; y «sin tu banda»)
            q.convierte = has(t, " (conviert\\w*|convertir\\w*|convertid[oa]s?|transform\\w*|hazl[ao]s?|pasal[ao]s? (a|al)) ");
            q.sinBanda = has(t, " sin (tu |la |su )?(banda|bateria de nova|tu bateria) ");
            // (8.2 beta 6 · «conviértela en reguetón»: con banda, es el dembow)
            if (q.convierte && q.perso < 0 && q.style == REGUETON) { q.perso = DEMBOW; q.style = -1; }
            if (has(t, " (manten\\w*|mantener|conserv\\w*|deja\\w*|respet\\w*|guarda\\w*) " + V + " |( con | que se oiga\\w* | que suene\\w* )" + V + " | no (le |les )?quit\\w* " + V + " | que cante")) q.voz = 1;
            else if (has(t, " sin " + V + " | sin (la )?letra | quit\\w* " + V + " | instrumental\\w* | solo (la )?musica ")) q.voz = 0;
            if (has(t, " (largo|larga|largos|largas|extendid[oa]s?|que dure mucho|mas tiempo) ")) { q.perSong = 90; q.minutos = 12; }
            else if (has(t, " (corto|corta|cortos|cortas|cortito|cortita|breve|rapido|rapida) ")) { q.perSong = 35; q.minutos = 5; }
            // (8.2 beta 1 · o los minutos: «de 10 minutos», «media hora»… → la opción más cercana)
            java.util.regex.Matcher mm = java.util.regex.Pattern.compile(" (\\d{1,3}) ?(min|mins|minuto|minutos) ").matcher(t);
            double pedidos = mm.find() ? Double.parseDouble(mm.group(1)) : has(t, " (media hora|30 minutos|una hora|1 hora) ") ? 30 : has(t, " (un cuarto de hora) ") ? 15 : -1;
            if (pedidos > 0) { q.minutos = minutosCerca(pedidos); q.minNum = true; q.perSong = q.minutos >= 12 ? 90 : q.minutos <= 5 ? 35 : 60; }
            q.sinEfectos = has(t, " sin (tus |los |tus )?efectos ");
            q.sinSonidos = has(t, " sin (tus |los )?(sonidos|sintetizador|sinte|golpes|subidas|caja de ritmos) ");
            if (has(t, " sin (el |tu )?(master\\w*|mastering|masterizar) ")) q.master = 0;
            else if (has(t, " (volumen de club|para (el |un )?club|de club|para (la )?discoteca|mas alto|mas volumen|volumen alto|que suene (mas )?alto|muy alto|a todo volumen) ")) q.master = 2;
            return q;
        }
        /** Si ha entendido algo. */
        boolean algo() { return perso >= 0 || style >= 0 || voz >= 0 || perSong > 0 || minutos > 0 || melodico || sinEfectos || sinSonidos || master >= 0 || convierte || sinBanda; }
        /** 8.2 beta 1 · Las duraciones del remix (min) y la que más se acerca a m. */
        static final double[] MINUTOS = { 5, 8, 12, 20 };
        static double minutosCerca(double m) { double b = MINUTOS[0]; for (double x : MINUTOS) if (Math.abs(Math.log(x / m)) < Math.abs(Math.log(b / m))) b = x; return b; }
        /** Lo pone en op (lo que no dice, lo deja como estaba). */
        void aplica(Opts op) {
            if (perso >= 0) op.perso = perso;
            if (style >= 0) { op.style = style; op.perso = -1; }
            if (melodico) op.melodico = true;
            if (voz >= 0) op.voz = voz;
            if (perSong > 0) op.perSong = perSong;
            if (minutos > 0) op.minutos = minutos;
            if (sinEfectos) op.novaFx = false;
            if (sinSonidos) op.novaSynth = false;
            if (master == 0) op.master = false;
            else if (master == 2) { op.master = true; op.masterLufs = -9; }
            if (convierte) op.convierte = true;
            if (sinBanda) op.banda = false;
        }
        /** Lo que ha entendido: «Techno melódico, con la voz de cada canción y largo» («» si nada). */
        String texto() {
            List<String> l = new ArrayList<>();
            String que = perso >= 0 ? PTITULO[perso] : style >= 0 ? new String[] { "Fiesta", "Chill", "Reguetón", "Electrónica" }[style] : "";
            if (melodico && perso != MELODIC) que = que.isEmpty() ? "Melódico" : que + " melódico";
            if (convierte && perso >= 0) que = "Convertir en " + que;
            if (!que.isEmpty()) l.add(que);
            if (voz == 1) l.add("con la voz de cada canción");
            else if (voz == 0) l.add("sin voz, solo la música");
            if (minNum) l.add(String.format(Locale.US, "de %.0f minutos", minutos));
            else if (perSong >= 85) l.add("largo");
            else if (perSong > 0) l.add("corto");
            if (sinEfectos) l.add("sin mis efectos");
            if (sinSonidos) l.add("sin mis sonidos");
            if (sinBanda) l.add("sin mi banda");
            if (master == 0) l.add("sin mastering");
            else if (master == 2) l.add("con volumen de club");
            if (l.isEmpty()) return "";
            StringBuilder b = new StringBuilder();
            for (int i = 0; i < l.size(); i++) b.append(i == 0 ? "" : i == l.size() - 1 ? " y " : ", ").append(l.get(i));
            String o = b.toString();
            return Character.toUpperCase(o.charAt(0)) + o.substring(1);
        }
    }
    /**
     * 8.0 fase 7 · Lo que se revisa del ritmo y del tono en la partitura antes de tocarla (y lo que ya se corrigió al
     * planearlo): las que no pueden ir al ritmo común (entran y salen con un corte), cuánto se estira la que más, las que
     * suben o bajan medio tono para casar, y los fundidos o mashups entre tonos que chocan (que quedan cortos). En JSON.
     */
    static String revisaPartitura(Plan p) {
        int n = p.order.size(), fuera = 0, semi = 0, chocan = 0;
        double est = 0;
        for (Song s : p.order) {
            if (!s.fit) fuera++; else est = Math.max(est, Math.abs(s.ratio - 1));
            if (s.shift != 0) semi++;
        }
        for (int i = 1; i < n; i++) {
            Song a = p.order.get(i - 1), b = p.order.get(i);
            int t = i - 1 < p.trans.length ? p.trans[i - 1] : CORTE;
            if ((t == BLEND || t == MASHUP) && !a.inst && !b.inst && keyCompat(a.keyOut, b.keyOut) == 0) chocan++;
        }
        return "{\"T\":" + r2(p.T) + ",\"fuera\":" + fuera + ",\"estira\":" + r2(est * 100) + ",\"semitonos\":" + semi + ",\"chocan\":" + chocan + "}";
    }
    /** El ritmo de la caja de ritmos de Nova en un plan: el de su personalidad o el de su estilo. */
    static String patron(Plan p) {
        int f = fam(p.perso);   // (8.2 beta 2 · los géneros nuevos, con el de su familia)
        if (f >= 0 && f != AMBIENT) return PNAME[f];
        return p.style == REGUETON ? "dembow" : p.style == ELECTRO ? "techno" : "fiesta";
    }
    static String r2(double v) { return String.format(Locale.US, "%.2f", v); }
    static String esc(String s) { return s.replace("\\", "\\\\").replace("\"", "\\\""); }

    private static final int[] CAM_MAJ = { 8, 3, 10, 5, 12, 7, 2, 9, 4, 11, 6, 1 }, CAM_MIN = { 5, 12, 7, 2, 9, 4, 11, 6, 1, 8, 3, 10 };
    /** 1 la misma · 0,85 vecina o relativa · 0,5 no se sabe · 0,35 a dos pasos · 0 chocan (como en las mezclas). */
    static double keyCompat(int ka, int kb) {
        if (ka < 0 || kb < 0) return 0.5;
        int an = ka < 12 ? CAM_MAJ[ka] : CAM_MIN[ka - 12], bn = kb < 12 ? CAM_MAJ[kb] : CAM_MIN[kb - 12];
        boolean same = (ka < 12) == (kb < 12);
        int d0 = Math.abs(an - bn) % 12, d = Math.min(d0, 12 - d0);
        if (same) return d == 0 ? 1 : d == 1 ? 0.85 : d == 2 ? 0.35 : 0;
        return d == 0 ? 0.85 : d == 1 ? 0.5 : 0;
    }

    /** El tono como en la rueda de los DJ: 8A (La menor), 8B (Do mayor)…; «?» si no se sabe. */
    static String keyCode(int k) { return k < 0 ? "?" : k < 12 ? CAM_MAJ[k] + "B" : CAM_MIN[k - 12] + "A"; }
    /** El tono de k subido (sh = 1) o bajado (sh = -1) medio tono. */
    static int shiftKey(int k, int sh) { if (k < 0 || sh == 0) return k; int pc = ((k % 12) + sh + 12) % 12; return k < 12 ? pc : 12 + pc; }

    /** Hasta cuánto se cambia el ritmo de una canción sin que se note (±10 %). */
    static final double MAX_STRETCH = 1.10;

    static double octave(double bpm, double T) {
        double best = 1, bd = 1e9;
        for (double m : new double[] { 0.5, 1, 2 }) { double d = Math.abs(Math.log(T / (bpm * m))); if (d < bd) { bd = d; best = m; } }
        return best;
    }

    /** El plan del remix: el orden, el ritmo común, el trozo de cada una y cómo se pasa de una a otra. */
    static Plan plan(List<Song> songs) { return plan(songs, new Opts()); }

    // ======================================================================================== 8.4 · la mezcla de DJ
    /**
     * 8.4 · «Mezcla de DJ»: de 2 a 5 canciones casi enteras, unidas como lo haría un DJ (no un remix: ni banda, ni voz, ni
     * efectos de Nova). Cada una suena desde su principio (la primera) o desde su intro, y se va al acabar una frase de su
     * última parte fuerte, antes de que se apague. Las que van seguidas con ritmos cercanos (hasta un 8 % entre la más lenta y
     * la más rápida) van juntas al ritmo de su grupo; entre grupos (8.4 beta 2), un fundido con rampa de ritmo si no están
     * a más de un 20 %, y si no, la que se va se pierde en un eco y la nueva entra con su intro. Cada paso, con su truco:
     * cambio de graves (fundido con los graves de una a otra; por pistas si los tonos no casan), cortes alternos o cambio en el
     * drop. Si los tonos chocan, la nueva sube o baja medio tono.
     */
    static final double MEZ_ESTIRA = 1.08;
    static final int MEZ_MAX = 5;
    /** 8.4 beta 2 · Hasta cuánto de distinto puede ser el ritmo de dos seguidas para unirlas con un fundido con rampa de ritmo. */
    static final double MEZ_RAMPA = 1.20;
    /** 8.4 beta 2 · Lo bien que casa b después de a, si hace falta subiendo o bajando b medio tono (que casi no se nota). */
    static double kcMez(int ka, int kb) {
        double k0 = keyCompat(ka, kb);
        if (k0 >= 0.85 || ka < 0 || kb < 0) return k0;
        return Math.max(k0, 0.95 * Math.max(keyCompat(ka, shiftKey(kb, 1)), keyCompat(ka, shiftKey(kb, -1))));
    }

    /**
     * 9.0 beta 2 · Por dónde se parte la rueda de los ritmos en una mezcla: todos se cuentan de c a 2c, al doble o a la mitad si hace falta.
     * Lo normal, 70; pero la rueda no tiene borde: si van seguidas una a 140 y otra a 142 (o a 139 y a 71), por donde queden juntas.
     * b: los ritmos, en el orden de la mezcla (0, si no está claro).
     */
    static double corteMez(double[] b) {
        double c0 = 70, v0 = costeCorte(b, c0);
        for (double x : b) {
            if (!(x > 0)) continue;
            double c = enCorte(x * 0.985, 44); if (c < 60) continue;
            double v = costeCorte(b, c); if (v < v0 - 1e-6) { v0 = v; c0 = c; }
        }
        return c0;
    }
    /** El ritmo x, contado de c a 2c. */
    static double enCorte(double x, double c) { if (!(x > 0)) return 0; while (x >= 2 * c) x /= 2; while (x < c) x *= 2; return x; }
    private static double costeCorte(double[] b, double c) {
        double v = 0;
        for (int i = 0; i + 1 < b.length; i++) if (b[i] > 0 && b[i + 1] > 0) { double d = Math.abs(Math.log(enCorte(b[i + 1], c) / enCorte(b[i], c))); v += d <= Math.log(MEZ_ESTIRA) ? d : d <= Math.log(MEZ_RAMPA) ? 0.3 + d : 1 + d; }
        return v;
    }

    static Plan mezcla(List<Song> songs0, Opts op) {
        Plan p = new Plan();
        p.mezcla = true;
        // (8.4 beta 2 · con las 4 pistas, si los tonos no casan del todo, el fundido va por pistas: primero solo la batería de
        // la nueva, a mitad cambian los bajos y al final lo demás; así las melodías apenas se pisan)
        p.style = op.style; p.seed = op.seed; p.stems = op.stems; p.pistas = op.pistas; p.mv = op.mv; p.perSong = 0;
        p.master = op.master; p.masterLufs = op.masterLufs < -24 || op.masterLufs > -6 ? -14 : op.masterLufs;
        p.banda = false; p.genero = -1;
        List<Song> songs = new ArrayList<>(songs0.subList(0, Math.min(MEZ_MAX, songs0.size())));
        int n = songs.size();
        for (int i = 0; i < n; i++) {
            Song s = songs.get(i);
            s.idx = i; s.shift = 0; s.keyOut = s.key; s.inst = false; s.lv = null; s.tc = 0; s.fit = false; s.ratio = 1;
        }
        // --- el orden: ritmos cercanos seguidos, tonos que casan y la energía que sube poco a poco
        int[] best;
        if (perm(op.order, n)) best = op.order.clone();
        else {
            int[] idx = new int[n]; for (int i = 0; i < n; i++) idx[i] = i;
            best = idx.clone(); double[] bc = { Double.POSITIVE_INFINITY };
            permMez(idx, 0, songs, op.seed, best, bc);
        }
        for (int i : best) p.order.add(songs.get(i));
        // --- al doble o a la mitad, para que las que van seguidas queden cerca (el reguetón a 171 es a 85,5; una a 140, con otra a 142 o a 71)
        double[] ritmos = new double[n]; for (int i = 0; i < n; i++) { Song s = p.order.get(i); ritmos[i] = s.grid ? s.bpm : 0; }
        double corte = corteMez(ritmos);
        for (Song s : p.order) if (s.grid) { if (s.bpm >= 2 * corte) retime(s, s.m * 0.5 == 0.5 ? 0.5 : s.m); else if (s.bpm < corte) retime(s, 2); }
        // --- los grupos de ritmo (seguidas y cercanas), cada uno a la media de los suyos
        int g0 = 0;
        for (int i = 1; i <= n; i++) {
            boolean cierra = i == n;
            if (!cierra) {
                double lo = 1e9, hi = 0;
                for (int j = g0; j <= i; j++) { Song s = p.order.get(j); if (!s.grid) { lo = -1; break; } lo = Math.min(lo, s.bpm); hi = Math.max(hi, s.bpm); }
                cierra = lo <= 0 || hi / lo > MEZ_ESTIRA;
            }
            if (cierra) {
                // (8.4 beta 2 · y una sola, también a su ritmo cuadrado: así se puede unir con rampa de ritmo a las de al lado)
                if (i - g0 >= 2 || (i - g0 == 1 && p.order.get(g0).grid)) {
                    double sl = 0; for (int j = g0; j < i; j++) sl += Math.log(p.order.get(j).bpm);
                    double tc = Math.round(Math.exp(sl / (i - g0)) * 10) / 10.0;
                    for (int j = g0; j < i; j++) { Song s = p.order.get(j); s.fit = true; s.tc = tc; s.ratio = tc / s.bpm; }
                }
                g0 = i;
            }
        }
        Song s0 = p.order.get(0);
        p.T = s0.tc > 0 ? s0.tc : s0.bpm > 0 ? s0.bpm : 120;
        // --- por dónde entra (su gancho, tras la intro) y por dónde se va cada una
        int[] inK = new int[n], outK = new int[n];
        for (int i = 0; i < n; i++) { Song s = p.order.get(i); inK[i] = entraMez(s); outK[i] = s.bars(); }
        // (sin intro que se note —empieza ya fuerte—: sus primeros compases hacen de entrada, para poder fundir o cortar: 8 si
        // es larga, 4 si no)
        for (int i = 1; i < n; i++) { int nb = p.order.get(i).bars(); if (inK[i] < 4 && nb >= 16) inK[i] = nb >= 48 ? 8 : 4; }
        // --- 8.4 beta 2 · el tono: si la que entra choca con la de antes, medio tono arriba o abajo (la canción entera)
        for (int i = 1; i < n; i++) {
            Song a = p.order.get(i - 1), b = p.order.get(i);
            if (!b.fit || b.key < 0 || a.keyOut < 0) continue;
            double k0 = keyCompat(a.keyOut, b.key);
            if (k0 >= 0.85) continue;
            int best0 = 0; double bk = k0;
            for (int sh : new int[] { 1, -1 }) { double k = keyCompat(a.keyOut, shiftKey(b.key, sh)); if (k > bk + 0.1) { bk = k; best0 = sh; } }
            // (y que con la siguiente no choque más de lo que chocaba)
            if (best0 != 0 && i + 1 < n) { Song c = p.order.get(i + 1); if (keyCompat(shiftKey(b.key, best0), c.key) + 0.35 < keyCompat(b.key, c.key)) best0 = 0; }
            if (best0 != 0) { b.shift = best0; b.keyOut = shiftKey(b.key, best0); }
        }
        for (int i = 0; i + 1 < n; i++) { Song s = p.order.get(i); outK[i] = saleMez(s, i == 0 ? 0 : inK[i]); }
        // --- cada paso, con su truco
        p.trans = new int[Math.max(0, n - 1)]; p.xBars = new int[Math.max(0, n - 1)]; p.phrase = new boolean[Math.max(0, n - 1)];
        p.curves = new float[Math.max(0, n - 1)][]; p.vz = new int[Math.max(0, n - 1)]; p.pt = new int[Math.max(0, n - 1)];
        java.util.Random rnd = new java.util.Random(op.seed * 7919 + 31);
        int antes = -1;
        for (int i = 0; i + 1 < n; i++) {
            Song a = p.order.get(i), b = p.order.get(i + 1);
            boolean junto = a.fit && b.fit && a.tc == b.tc;
            // (8.4 beta 2 · con otro ritmo, pero no muy lejos: un fundido con rampa de ritmo, mejor de 8 compases)
            double rr = a.fit && b.fit && a.tc > 0 && b.tc > 0 ? Math.abs(Math.log(b.tc / a.tc)) : 9;
            boolean rampa = !junto && rr <= Math.log(MEZ_RAMPA);
            int t, x;
            int libre = outK[i] - (i == 0 ? 0 : inK[i]);   // (lo que suena de la que se va)
            int xg = Math.min(8, Math.min(inK[i + 1], libre / 2)); xg -= xg % 4;
            double kc = keyCompat(a.keyOut, b.keyOut);
            // (dos voces a la vez: si no se sabe dónde canta —en el reguetón, casi en mono o con autotune, pasa mucho, y canta
            // casi todo el rato—, se da por hecho que sí, y con el separador se quita la de la que se va)
            boolean dos = a.cantaEn(outK[i] - Math.max(4, xg), outK[i], true) && b.cantaEn(inK[i + 1] - Math.max(4, xg), inK[i + 1], true);
            boolean seguro = a.oye() && b.oye();
            if (rampa) {
                // (cuanto más lejos el ritmo, más largo tiene que ser: más del 12 %, solo con 8 compases)
                boolean cabe = xg >= 8 || (xg >= 4 && rr <= Math.log(1.12));
                if (cabe && (kc >= 0.5 || p.pistas)) { t = BLEND; x = xg; if (dos && p.stems) p.vz[i] = 1; }
                else { t = DROP; x = Math.min(4, inK[i + 1]); }
            }
            // (ritmos muy distintos: la que se va se pierde en un eco y la nueva entra con su intro, abriéndose el filtro)
            else if (!junto) { t = DROP; x = Math.min(4, inK[i + 1]); }
            else {
                // (8.4 beta 2 · menos golpes: el fundido manda; los cortes alternos, solo si los tonos casan bien; el cambio en
                // el drop, casi solo si no queda otra)
                double sG = xg >= 4 && (kc >= 0.5 || p.pistas) ? 3 + (kc - 0.5) + (xg >= 8 ? 0.4 : 0) - (dos && !p.stems ? (seguro ? 2 : 1) : 0) : -9;
                double sC = inK[i + 1] >= 2 && libre >= 8 && kc >= 0.85 ? 2.4 : -9;
                double sD = 1.2;
                if (antes == BLEND) sG -= 1.5; else if (antes == CORTES) sC -= 1.5; else if (antes == DROP) sD -= 1.5;
                if (op.seed != 0) { sG += rnd.nextDouble() * 1.2; sC += rnd.nextDouble() * 1.2; sD += rnd.nextDouble() * 1.2; }
                if (sG >= sC && sG >= sD) { t = BLEND; x = xg; if (dos && p.stems) p.vz[i] = 1; }
                else if (sC >= sD) { t = CORTES; x = Math.min(4, inK[i + 1]); if (x == 3) x = 2; }
                else { t = DROP; x = 1; }
            }
            // (lo que hayas elegido tú en ese paso, si se puede: sin ritmos que cuadren, solo el cambio en el drop)
            int tu = op.tType != null && i < op.tType.length ? op.tType[i] : -1;
            if (tu == BLEND && (junto || rampa) && xg >= 4) { t = BLEND; x = xg; }
            else if (tu == CORTES && junto && inK[i + 1] >= 2 && libre >= 8) { t = CORTES; x = Math.min(4, inK[i + 1]); if (x == 3) x = 2; }
            else if (tu == DROP) { t = DROP; x = junto ? 1 : Math.min(4, inK[i + 1]); }
            if (t == BLEND && p.pistas && kc < 0.85 && x >= 4) p.pt[i] = 1;
            p.trans[i] = t; p.xBars[i] = x; antes = t;
        }
        // --- sus trozos: la primera desde el principio, las demás desde su gancho (con su intro antes, si el paso la usa), y la
        // última hasta el final
        for (int i = 0; i < n; i++) {
            Song s = p.order.get(i);
            int body = i == 0 ? 0 : inK[i];
            int end = i == n - 1 ? s.bars() : outK[i];
            s.body = body; s.len = Math.max(2, end - body); s.pre = 0;
            s.gain = Math.pow(10, Math.max(-9, Math.min(6, -13 - s.loud)) / 20);
        }
        p.outro = 0;
        p.entrada = NovaBanda.E_CANCION;
        op.arreglos = false; op.novaFx = false; op.novaSynth = false;
        arreglos(p, op);
        efectos(p, op, songs);
        sonidos(p, op);
        return p;
    }

    /** 8.4 · Los órdenes posibles (de 2 a 5 canciones: todos) y el que mejor encaja. */
    static void permMez(int[] a, int k, List<Song> songs, long seed, int[] best, double[] bc) {
        if (k == a.length) {
            double c = costeMez(a, songs, seed);
            if (c < bc[0]) { bc[0] = c; System.arraycopy(a, 0, best, 0, a.length); }
            return;
        }
        for (int i = k; i < a.length; i++) { int t = a[k]; a[k] = a[i]; a[i] = t; permMez(a, k + 1, songs, seed, best, bc); t = a[k]; a[k] = a[i]; a[i] = t; }
    }
    static double costeMez(int[] o, List<Song> songs, long seed) {
        double c = 0; int n = o.length;
        java.util.Random r = seed != 0 ? new java.util.Random(seed * 31 + Arrays.hashCode(o)) : null;
        for (int i = 0; i + 1 < n; i++) {
            Song a = songs.get(o[i]), b = songs.get(o[i + 1]);
            double d = 0.3; if (a.bpm > 0 && b.bpm > 0) { d = Math.abs(Math.log(b.bpm / a.bpm)) % Math.log(2); d = Math.min(d, Math.log(2) - d); }
            c += d * 6 + (d > Math.log(MEZ_ESTIRA) ? 0.6 : 0) + (d > Math.log(MEZ_RAMPA) ? 1.5 : 0);
            c += (1 - kcMez(a.key, b.key)) * 1.4;
            c += Math.max(0, a.energy - b.energy - 0.1) * 1.5;   // (que no baje de golpe)
            if (r != null) c += r.nextDouble() * 0.8;
        }
        return c;
    }
    /** 8.4 · Por dónde entra s en la mezcla: donde empieza su parte fuerte tras la intro (un salto de energía en una frase). */
    static int entraMez(Song s) {
        int nb = s.bars(); if (nb < 12) return 0;
        float[] E = s.barE; int hi = Math.min(32, nb / 3);
        int bk = 0; double bv = 0;
        for (int k = 2; k <= hi; k++) {
            double antes = 0; int na = 0; for (int j = Math.max(0, k - 4); j < k; j++) { antes += E[j]; na++; } antes /= Math.max(1, na);
            double luego = 0; int nl = 0; for (int j = k; j < Math.min(nb, k + 3); j++) { luego += E[j]; nl++; } luego /= Math.max(1, nl);
            double salto = Math.max(0, Math.min(10, luego - antes));
            if (salto < 2.5) continue;
            int ph = ((k - s.phase8) % 8 + 8) % 8;
            double v = salto + (ph == 0 ? 1.5 : ph == 4 ? 0.8 : k % 4 == 0 ? 0.5 : 0) - 0.04 * k + (luego >= s.loud - 3 ? 1 : 0);
            if (v > bv) { bv = v; bk = k; }
        }
        return bk;
    }
    /** 8.4 · Por dónde se va s: al acabar una frase de su última parte fuerte, antes de que se apague (desde from). */
    static int saleMez(Song s, int from) {
        int nb = s.bars(); float[] E = s.barE;
        if (nb < 16) return nb;
        // (lo último fuerte: el último compás a menos de 4 dB de lo fuerte de la canción, mirando de 2 en 2)
        int last = nb - 1;
        while (last > from + 8 && (E[last] + E[last - 1]) / 2 < s.loud - 4) last--;
        int lo = Math.max(from + 16, (int) Math.round(nb * 0.55)), hi = Math.min(nb - 1, last + 1);
        int bk = Math.min(nb, Math.max(lo, hi)); double bv = -1e9;
        for (int k = lo; k <= hi; k++) {
            int ph = ((k - s.phase8) % 8 + 8) % 8;
            if (ph % 4 != 0) continue;
            double v = (ph == 0 ? 1.2 : 0.4) - 0.12 * (hi - k) / 4.0;
            // (mejor donde acaba una parte: la energía baja justo después, o un parón)
            double a4 = 0, d4 = 0; for (int j = Math.max(0, k - 4); j < k; j++) a4 += E[j]; a4 /= Math.min(4, k);
            for (int j = k; j < Math.min(nb, k + 4); j++) d4 += E[j]; d4 /= Math.max(1, Math.min(4, nb - k));
            v += 0.25 * Math.max(-4, Math.min(6, a4 - d4));
            if (k < nb && k - 1 >= 0 && E[k - 1] < a4 - 4) v += 0.8;   // (un parón justo antes)
            int[] sb = s.secBars(); for (int b : sb) if (b == k) v += 0.8;
            if (v > bv) { bv = v; bk = k; }
        }
        return bk;
    }

    static Plan plan(List<Song> songs, Opts op) {
        Plan p = new Plan();
        // (8.0 fase 5 · con personalidad, su estilo de base: el resto de lo que hace lo decide ella)
        int perso = op.perso >= 0 && op.perso < PNAME.length ? op.perso : -1;
        if (perso >= 0) op.style = PBASE[perso];
        op.perso = perso;
        p.perso = perso; p.melodico = op.melodico || perso == MELODIC;
        p.style = op.style; p.perSong = op.perSong; p.seed = op.seed; p.stems = op.stems; p.pistas = op.pistas; p.mv = op.mv;
        p.master = op.master; p.masterLufs = op.masterLufs < -24 || op.masterLufs > -6 ? -14 : op.masterLufs;
        int n = songs.size();
        for (int i = 0; i < n; i++) songs.get(i).idx = i;
        // (8.2 beta 2 · con un género, la banda de Nova —si no la quitas—; y con una sola canción, se convierte entera. Al
        // convertir una o dos, el ritmo puede ir más lejos para llegar al de su género: hasta un 25 %)
        p.genero = perso >= 0 ? NovaBanda.genero(PNAME[perso]) : -1;
        p.banda = op.banda && p.genero >= 0;
        boolean conv = p.banda && (op.convierte || n == 1) && n <= 2;
        p.convierte = conv && n == 1;
        final double maxSt = conv ? 1.25 : MAX_STRETCH;
        for (Song s : songs) { s.shift = 0; s.keyOut = s.key; s.inst = false; }
        // --- el ritmo común: el que deja más canciones a su ritmo cambiándolas menos
        double bestT = 120; int bestN = -1; double bestDev = 1e9; boolean bestIn = false;
        ArrayList<Double> cands = new ArrayList<>();
        for (Song s : songs) if (s.grid) for (double m : new double[] { 0.5, 1, 2 }) { double c = s.bpm * m; if (c >= 75 && c <= 175) cands.add(c); }
        if (cands.isEmpty()) cands.add(120.0);
        for (double c : cands) {
            int cnt = 0; double dev = 0;
            for (Song s : songs) { if (!s.grid) continue; double d = Math.abs(Math.log(c / (s.bpm * octave(s.bpm, c)))); if (d <= Math.log(MAX_STRETCH)) { cnt++; dev += d; } }
            // (a igualdad, el que cae en el ritmo que le gusta a su personalidad)
            final double[] rc = rango(perso, c);   // (8.2 beta 6: la salsa, con sus dos)
            boolean in = rc != null && c >= rc[0] / MAX_STRETCH && c <= rc[1] * MAX_STRETCH;
            if (cnt > bestN || (cnt == bestN && ((in && !bestIn) || (in == bestIn && dev < bestDev - 1e-9)))) { bestN = cnt; bestDev = dev; bestT = c; bestIn = in; }
        }
        // (afinado: la media de los que encajan, para cambiar lo menos posible a cada una)
        for (int it = 0; it < 2; it++) {
            double sl = 0; int cnt = 0;
            for (Song s : songs) { if (!s.grid) continue; double e = s.bpm * octave(s.bpm, bestT); if (Math.abs(Math.log(bestT / e)) <= Math.log(MAX_STRETCH)) { sl += Math.log(e); cnt++; } }
            if (cnt > 0) bestT = Math.exp(sl / cnt);
        }
        // (8.0 fase 5 · y lo acerca al ritmo de su personalidad si se llega sin que ninguna deje de encajar; si no se llega,
        // como siempre: estirar más las canciones para quedarse a medio camino sonaría peor y no llegaría)
        final double[] rg2 = rango(perso, bestT);
        if (rg2 != null) {
            final double[] rg = rg2;
            double lo = 0, hi = 1e9;
            for (Song s : songs) { if (!s.grid) continue; double e = s.bpm * octave(s.bpm, bestT); if (Math.abs(Math.log(bestT / e)) <= Math.log(MAX_STRETCH)) { lo = Math.max(lo, e / maxSt); hi = Math.min(hi, e * maxSt); } }
            lo *= 1.002; hi *= 0.998;
            if (lo <= hi && hi >= rg[0] && lo <= rg[1]) { if (bestT < rg[0]) bestT = Math.max(bestT, Math.min(rg[0], hi)); else if (bestT > rg[1]) bestT = Math.min(bestT, Math.max(rg[1], lo)); }
        }
        p.T = Math.round(bestT * 10) / 10.0;
        for (Song s : songs) {
            double m = octave(s.bpm, p.T);
            double r = p.T / (s.bpm * m);
            s.fit = s.grid && Math.abs(Math.log(r)) <= Math.log(maxSt) + 1e-9;
            if (s.fit && m != 1) retime(s, m);
            s.ratio = s.fit ? p.T / s.bpm : 1;
        }
        // --- el orden: el viaje de energía del estilo, que los ritmos encajen y que los tonos no choquen
        Cost cost = new Cost(songs, op);
        int[] best;
        if (perm(op.order, n)) best = op.order.clone();   // (la Cabina: el orden que has puesto tú)
        else if (n <= 8) {
            int[] idx = new int[n]; for (int i = 0; i < n; i++) idx[i] = i;
            best = idx.clone(); double[] bc = { Double.POSITIVE_INFINITY };
            permute(idx, 0, cost, best, bc);
        } else best = search(cost, op.seed);
        for (int i : best) p.order.add(songs.get(i));
        // --- 8.2 beta 1 · por secciones: cada canción, las veces que haga falta para durar lo pedido (cada vez, otra parte)
        // (8.2 beta 2 · una canción convertida dura lo que ella: no se pide nada, y Nova QC no lo compara con lo elegido)
        p.minutos = p.convierte ? 0 : op.minutos;
        p.secciones = p.minutos > 0 && !perm(op.order, n) && op.segT == null;
        int[] tgt = p.secciones ? visitas(p, op) : null;
        int nv = p.order.size();
        final int nBase = n;
        // --- medio tono arriba o abajo donde dos tonos chocan
        if (op.keyShift) shifts(p.order);
        // --- el trozo de cada una: lo que dura según lo pedido, empezando fuerte y acabando donde acaba una parte
        int maxPre = op.style == ELECTRO || op.style == CHILL || op.perSong >= 85 || p.secciones ? 16 : 8;
        // (por secciones: si lo que sale se pasa o se queda corto más de un 8 %, otra vez con lo que dura cada trozo corregido;
        // y si ya no crece —sus partes no dan para trozos más largos—, con más visitas)
        double antes = -1;
        for (int vuelta = 0; vuelta < 5; vuelta++) {
            for (int i = 0; i < nv; i++) {
                Song s = p.order.get(i);
                double barSec = 4 * 60 / (s.fit ? p.T : s.bpm);
                int target = tgt != null ? tgt[i] : Math.max(8, (int) Math.round(op.perSong / barSec));
                // (8.2 beta 1 · lo que ya ha sonado de ella en otras veces: mejor otra parte)
                List<int[]> usados = new ArrayList<>();
                for (int j = 0; j < i; j++) { Song o = p.order.get(j); if (o.idx >= 0 && o.idx == s.idx) usados.add(new int[] { o.body, o.len }); }
                if (p.convierte) entera(s);   // (8.2 beta 2 · «convierte esta canción en…»: entera)
                else pick(s, target, i == nv - 1, i == 0 ? 8 : maxPre, usados);
                // (la Cabina: el trozo que has elegido tú)
                int si = s.idx;
                double[] sg = op.segT != null && si >= 0 && si < op.segT.length ? op.segT[si] : null;
                if (sg != null && sg.length >= 2) seg(s, sg[0], sg[1], i == nv - 1, i == 0 ? 8 : maxPre);
                // (7.0 beta 3 · y si la quieres sin su voz)
                s.inst = op.stems && (op.voz == 0 || (op.noVoz != null && si >= 0 && si < op.noVoz.length && op.noVoz[si]));
                // (8.0 fase 6 · y el volumen de sus pistas, si lo has cambiado)
                s.lv = op.pistas && op.niveles != null && si >= 0 && si < op.niveles.length ? lvDe(op.niveles[si]) : null;
                if (s.lv != null && s.inst) s.lv[0] = 0;
            }
            // --- los pasos
            transitions(p, op);
            if (tgt == null) break;
            double dura = duraPlan(p), quiere = op.minutos * 60;
            if (Math.abs(dura - quiere) <= quiere * 0.08 || vuelta == 4) break;
            if (dura < quiere && antes > 0 && dura < antes + 0.03 * quiere && nBase >= 2) {
                // más visitas, siguiendo las vueltas (la siguiente de la vuelta que toca), con lo que dura de media cada una
                double porVisita = Math.max(1, dura / nv);
                int mas = Math.max(1, (int) Math.ceil((quiere - dura) / porVisita));
                int media = 0; for (Song x : p.order) media += x.len; media = Math.max(8, Math.round(media / (float) nv));
                int[] t2 = Arrays.copyOf(tgt, nv + mas);
                for (int q = 0; q < mas; q++) {
                    int k = nv + q, r = k / nBase, pos = k % nBase;
                    Song x = p.order.get((pos + r) % nBase).planned(); x.vez = r;
                    p.order.add(x); t2[k] = media;
                }
                tgt = t2; nv = p.order.size();
                if (op.keyShift) shifts(p.order);
            } else {
                double k = quiere / Math.max(1, dura);
                for (int i = 0; i < nv; i++) tgt[i] = Math.max(8, (int) Math.round(tgt[i] * k));
            }
            antes = dura;
        }
        // (frases de Nova: antes del primer subidón con bucle y, si hay muchos pasos, del último; no en cada cambio)
        int first = -1, lastR = -1;
        for (int i = 0; i < p.trans.length; i++) if (p.trans[i] == ROLL || (p.style == REGUETON && p.trans[i] == CORTE)) { if (first < 0) first = i; lastR = i; }
        if (first >= 0 && p.style != CHILL) p.phrase[first] = true;
        if (lastR > first && p.trans.length >= 3 && p.style != CHILL) p.phrase[lastR] = true;
        // (y con muchos pasos, alguna más por el medio: una cada cuatro)
        if (p.style != CHILL) for (int i = 0; i < p.trans.length; i++) if ((p.trans[i] == ROLL || p.trans[i] == CORTE) && i % 4 == 2) p.phrase[i] = true;
        // --- lo que no encaja (una vez por canción, aunque salga más veces)
        // (8.2 beta 2 · al convertir una sola, no hay paso de entrada ni de salida: si no tiene un ritmo de fiar, lo avisa la banda)
        List<Integer> avisadas = new ArrayList<>();
        for (Song s : p.order) if (!s.fit && !p.convierte && !avisadas.contains(s.idx)) { avisadas.add(s.idx); p.warn.add("«" + s.title + "» va a un ritmo muy distinto: entra y sale con " + "un corte limpio, sin cambiarle el ritmo"); }
        // --- el volumen igualado
        for (Song s : p.order) s.gain = Math.pow(10, Math.max(-9, Math.min(6, -13 - s.loud)) / 20);
        Song last = p.order.get(nv - 1);
        p.outro = Math.max(0, Math.min(4, last.bars() - last.body - last.len));
        // --- 8.2 beta 5 · cómo entra el remix
        entrada(p, op);
        // --- 8.0 fase 5 · los arreglos de Nova: intro y final de DJ, parones, roturas y variaciones
        arreglos(p, op);
        // --- 8.0 · los efectos: los de Nova (según el estilo y los pasos) y los tuyos
        efectos(p, op, songs);
        // --- 8.0 fase 4 · los sonidos de Nova
        sonidos(p, op);
        // --- 8.2 beta 2 · la banda de Nova
        banda(p, op);
        return p;
    }

    /**
     * 8.2 beta 2 · «Convierte esta canción en…»: la canción entera. Entra por su intro (si la tiene, de 4 a 16 compases;
     * si no, por sus primeros compases) y acaba en su final (si es largo, en sus primeros compases: el resto lo acaba Nova).
     */
    static void entera(Song s) {
        int nb = s.bars(), tail = 2;
        if (nb < 16) { pick(s, Math.max(4, nb - 4), true, 8); return; }
        int[] sb = s.secBars();
        int body = sb.length >= 2 && s.secK.length >= 2 && s.secK[0] == Frases.INTRO && sb[1] >= 4 && sb[1] <= 16 ? sb[1] : Math.min(4, nb / 8);
        int end = nb - tail, last = Math.min(sb.length, s.secK.length) - 1;
        if (last >= 1 && s.secK[last] == Frases.FINAL && nb - sb[last] >= 8 && sb[last] - body >= 16) end = Math.min(end, sb[last] + 4);
        s.body = body; s.len = Math.max(4, end - body); s.pre = body;
    }

    /**
     * 8.2 beta 1 · El remix por secciones: para que dure op.minutos, cada canción sale una o más veces, en vueltas (el
     * orden de siempre y, en cada vuelta, empezando por la siguiente: así no se repiten los mismos pasos), cada vez con
     * otra parte suya si la tiene (pick no repite lo ya usado). Cada vez dura entre 8 y unos 40 compases (con muchas
     * canciones, menos de cada una; con pocas, más vueltas). p.order pasa a ser el de las visitas (copias de cada canción
     * con su número de vez); devuelve lo que debería durar cada una (compases).
     */
    static int[] visitas(Plan p, Opts op) {
        List<Song> base = new ArrayList<>(p.order);
        int n = base.size();
        double bar = 0; for (Song s : base) bar += 4 * 60 / (s.fit ? p.T : s.bpm);
        bar /= Math.max(1, n);
        double B = Math.max(8.0 * n, op.minutos * 60 / bar);   // los compases que hacen falta
        int vmax = op.style == REGUETON || fam(op.perso) == HIPHOP ? 32 : 40;
        int rondas = Math.max(1, (int) Math.ceil(B / (n * (double) vmax)));
        while (rondas > 1 && B / (rondas * (double) n) < 16) rondas--;
        p.order.clear();
        List<Integer> tg = new ArrayList<>();
        int each = Math.max(8, (int) Math.round(B / (rondas * (double) n)));
        for (int r = 0; r < rondas; r++)
            for (int j = 0; j < n; j++) {
                Song s = base.get((j + r) % n).planned();
                s.vez = r;
                p.order.add(s); tg.add(each);
            }
        int[] o = new int[tg.size()]; for (int k = 0; k < o.length; k++) o[k] = tg.get(k);
        return o;
    }
    /** 8.2 beta 1 · Lo que durará el remix (s), más o menos: la entrada de la primera, cada trozo, el final y su cola. */
    static double duraPlan(Plan p) {
        int n = p.order.size(); if (n == 0) return 0;
        double t = 0;
        for (Song s : p.order) t += s.len * 4 * 60 / (s.fit ? p.T : s.bpm);
        Song s0 = p.order.get(0), ls = p.order.get(n - 1);
        t += s0.pre * 4 * 60 / (s0.fit ? p.T : s0.bpm);
        t += Math.max(0, Math.min(4, ls.bars() - ls.body - ls.len)) * 4 * 60 / (ls.fit ? p.T : ls.bpm);
        return t + 3;
    }

    /**
     * 8.0 fase 5 · Los arreglos de Nova. La intro de DJ (su caja de ritmos mientras la primera entra sorda; en chill y
     * ambient, un colchón) y el final de DJ (su caja de ritmos mientras la última se va, y un golpe al acabar). Y, salvo
     * en chill y ambient: parones (un golpe de silencio antes de un corte: en EDM, todos; en hip-hop, uno de cada dos; en
     * lo demás, si la siguiente entra en un drop), una rotura en cada trozo largo sin drop (se queda sin graves, sube y
     * vuelve con un golpe; en techno, house, EDM, fiesta y electrónica; nunca en dos seguidas) y, con personalidad,
     * variaciones (un redoble de la propia canción en el último golpe de cada frase de 16 compases).
     */
    static void arreglos(Plan p, Opts op) {
        int n = p.order.size();
        p.arreglos.clear(); p.paron = new boolean[Math.max(0, n - 1)];
        if (!op.arreglos || n == 0) return;
        final int pf = fam(p.perso);   // (8.2 beta 2 · los géneros nuevos, como su familia)
        boolean calma = p.style == CHILL || pf == AMBIENT;
        // la intro y el final de DJ
        Song s0 = p.order.get(0), ls = p.order.get(n - 1);
        if (s0.pre >= 4) p.arreglos.add(new Arreglo("intro", 0, -s0.pre, s0.pre));
        if (p.outro >= 2) p.arreglos.add(new Arreglo("final", n - 1, ls.len, p.outro));
        else if (ls.len >= 8) p.arreglos.add(new Arreglo("final", n - 1, ls.len - 2, 2));
        if (calma) return;
        // los parones
        int k = 0;
        for (int i = 0; i + 1 < n; i++) {
            if (p.trans[i] != CORTE) continue;
            Song b = p.order.get(i + 1);
            boolean on = pf == EDM || (pf == HIPHOP && k % 2 == 0) || (pf != EDM && pf != HIPHOP && p.style != REGUETON && entraEnDrop(b));
            k++;
            if (on && p.order.get(i).len >= 4) { p.paron[i] = true; p.arreglos.add(new Arreglo("paron", i, p.order.get(i).len - 0.25f, 0.25f)); }
        }
        // las roturas
        // (8.4 beta 5 · y también el hip hop y el reguetón —su «parón» antes del estribillo, más corto: 2 compases—: sin
        // respiros, el remix sonaba plano, todo a la misma fuerza)
        boolean rompe = pf == TECHNO || pf == HOUSE || pf == EDM || pf == HIPHOP || (pf < 0 && (p.style == FIESTA || p.style == ELECTRO || p.style == REGUETON));
        final int rl = pf == HIPHOP || (pf < 0 && p.style == REGUETON) ? 2 : 4;
        int[] rot = new int[n]; Arrays.fill(rot, -100);
        // (8.2 beta 1 · solo en los 4 compases de antes de que empiece una parte fuerte dentro del trozo —la subida: se queda
        // sin graves, sube y la parte fuerte entra de golpe—, nunca en mitad de un estribillo; si no hay, ninguna)
        if (rompe) for (int i = 0; i < n; i++) {
            Song s = p.order.get(i);
            int fin = s.len - Math.max(4, i + 1 < n ? p.xBars[i] : 0);
            if (s.len < 16 || fin < 8 || (i > 0 && rot[i - 1] > 0)) continue;   // (y nunca en dos seguidas: cansaría)
            if (!dropsDentro(s).isEmpty()) continue;   // (ya tiene su drop: ahí suenan la subida y el golpe)
            int best = -1;
            for (int c : fuertesDentro(s)) {
                if (c < 8 || c > fin) continue;
                int j = s.secAt(s.body + c - 4);
                if (j >= 0 && j < s.secK.length && Frases.fuerte(s.secK[j])) continue;
                best = c; break;
            }
            // (8.4 beta 5 · si no hay parte fuerte dentro, antes de un corte: se queda sin graves y la nueva entra de golpe)
            if (best < 8 && i + 1 < n && p.trans[i] == CORTE && s.len >= 8 + rl) best = s.len;
            if (best >= 8) { p.arreglos.add(new Arreglo("rotura", i, best - rl, rl)); rot[i] = best; }
        }
        // (8.4 beta 5 · en el hip hop y el reguetón, el trozo que se queda sin rotura lleva un respiro corto a mitad —el
        // último compás de su primera frase, sin graves—, para que no suene todo igual de lleno)
        if (rompe && rl == 2) for (int i = 0; i < n; i++) {
            Song s = p.order.get(i);
            int fin = s.len - Math.max(4, i + 1 < n ? p.xBars[i] : 0);
            if (rot[i] > 0 || s.len < 16 || fin < 8) continue;
            p.arreglos.add(new Arreglo("rotura", i, 7, 1)); rot[i] = 8;
        }
        // las variaciones
        // (8.2 beta 1 · solo en el último golpe antes de que cambie de parte dentro del trozo —mejor si entra una parte fuerte—,
        // nunca dentro de una rotura y solo si en ese golpe no canta —si no se sabe dónde canta, ninguna—; como mucho una por trozo)
        if (pf == TECHNO || pf == HOUSE || pf == EDM || pf == HIPHOP) {
            for (int i = 0; i < n; i++) {
                Song s = p.order.get(i);
                int lim = s.len - (i + 1 < n ? Math.max(4, p.xBars[i]) + 1 : 3);
                List<Integer> cand = new ArrayList<>(fuertesDentro(s));
                for (int c : partesDentro(s)) if (!cand.contains(c)) cand.add(c);
                for (int c : cand) {
                    if (c < 4 || c > lim || (c > rot[i] - 4 && c <= rot[i])) continue;
                    if (s.cantaEn(s.body + c - 0.25, s.body + c, true)) continue;
                    p.arreglos.add(new Arreglo("variacion", i, c - 0.25f, 0.25f));
                    break;
                }
            }
        }
    }
    /** Dónde empiezan los drops dentro del trozo de s (compases desde su trozo; ni al principio ni al final). */
    static List<Integer> dropsDentro(Song s) {
        List<Integer> o = new ArrayList<>();
        int[] sb = s.secBars();
        for (int j = 1; j < sb.length && j < s.secK.length; j++) { int at = sb[j] - s.body; if (s.secK[j] == Frases.DROP && at >= 2 && at <= s.len - 2) o.add(at); }
        return o;
    }
    /** 8.2 beta 1 · Dónde empiezan las partes fuertes (estribillo o drop) dentro del trozo de s (compases desde su trozo; ni al principio ni al final). */
    static List<Integer> fuertesDentro(Song s) {
        List<Integer> o = new ArrayList<>();
        int[] sb = s.secBars();
        for (int j = 1; j < sb.length && j < s.secK.length; j++) { int at = sb[j] - s.body; if (Frases.fuerte(s.secK[j]) && !Frases.fuerte(s.secK[j - 1]) && at >= 2 && at <= s.len - 2) o.add(at); }
        return o;
    }
    /** 8.2 beta 1 · Dónde empieza cada parte dentro del trozo de s (compases desde su trozo; ni al principio ni al final). */
    static List<Integer> partesDentro(Song s) {
        List<Integer> o = new ArrayList<>();
        int[] sb = s.secBars();
        for (int j = 1; j < sb.length && j < s.secK.length; j++) { int at = sb[j] - s.body; if (s.secK[j] != s.secK[j - 1] && at >= 2 && at <= s.len - 2) o.add(at); }
        return o;
    }
    /** 8.2 beta 1 · En un paso de x compases de a a b, en cuántos compases cantarían las dos (0 si no se sabe de alguna). */
    static int dosVoces(Song a, Song b, int x) {
        if (!a.oye() || !b.oye()) return 0;
        int k = 0;
        for (int j = 0; j < x; j++) {
            double ka = a.body + a.len - x + j, kb = b.body - x + j;
            if (a.cantaEn(ka, ka + 1, false) && b.cantaEn(kb, kb + 1, false)) k++;
        }
        return k;
    }
    static Arreglo arreglo(Plan p, String t, int pista) { for (Arreglo a : p.arreglos) if (a.t.equals(t) && a.pista == pista) return a; return null; }
    /** 8.2 beta 1 · Un acorde (0–11 mayor, 12–23 menor, por su nota) subido o bajado sh semitonos. */
    static int shiftChord(int c, int sh) { if (c < 0 || sh == 0) return c; int r = ((c % 12) + sh + 120) % 12; return c < 12 ? r : 12 + r; }
    /** 8.2 beta 1 · Si el acorde c es de la tonalidad k (los suyos y, en menor, también el quinto mayor). */
    static boolean diatonico(int k, int c) {
        if (k < 0 || c < 0) return true;
        int t = k % 12, r = ((c % 12) - t + 12) % 12; boolean may = c < 12;
        if (k < 12) return may ? (r == 0 || r == 5 || r == 7) : (r == 2 || r == 4 || r == 9);
        return may ? (r == 3 || r == 7 || r == 8 || r == 10) : (r == 0 || r == 5 || r == 7);
    }

    /**
     * 8.0 fase 4 · Los sonidos de Nova (su sintetizador), en los momentos fuertes y en el tono de lo que suena: una subida
     * y un redoble antes de que entre el primer estribillo y antes de los cortes; una subida antes de los bucles; un golpe
     * cuando la siguiente entra de golpe; una caída de graves si entra en un drop (o, en electrónica, siempre); una bajada
     * en los ecos; dentro de cada trozo, subida, golpe y caída en sus drops; en las subidas largas, un arpegio (de sierras
     * en electrónica, de campanitas FM en lo demás). En chill, nada de golpes: un colchón en los fundidos entre tonos que
     * casan. Cada uno en compases desde el trozo de su canción (como las curvas de los efectos).
     *
     * 8.0 fase 5 · Y según su personalidad (techno: caídas solo en sus drops; hip-hop: golpes y redobles cortos, sin
     * subidas ni caídas; house: colchones en los fundidos largos; ambient: como chill), «melódico» (arpegios en todas las
     * subidas y colchones en los fundidos que casan), los parones (la subida y el redoble acaban un golpe antes) y los
     * arreglos (su caja de ritmos en la intro y el final, y la subida y el golpe de cada rotura).
     */
    static void sonidos(Plan p, Opts op) {
        p.sonidos.clear(); p.novaSynth = op.novaSynth;
        if (!op.novaSynth || p.order.isEmpty()) return;
        int n = p.order.size();
        boolean chill = p.style == CHILL;   // (ambient va con chill de base)
        int pz = fam(p.perso);   // (8.2 beta 2 · los géneros nuevos, como su familia)
        boolean hh = pz == HIPHOP, mel = p.melodico;
        boolean caidaSiempre = p.style == ELECTRO && pz != TECHNO;
        int minArp = mel ? 2 : 4;
        String arp = p.style == ELECTRO ? "sierra" : "fm", pat = patron(p);
        // (8.2 beta 2 · con la banda de Nova, su caja de ritmos, sus colchones y sus arpegios sobran: los toca la banda)
        List<NovaSynth.Sonido> l = p.banda ? new ArrayList<>() : p.sonidos;
        // la entrada de la primera (y, antes, la intro de DJ con su caja de ritmos o, en chill y ambient, un colchón)
        Song s0 = p.order.get(0);
        int R0 = hh ? 1 : Math.min(2, Math.min(4, s0.pre));
        Arreglo in = arreglo(p, "intro", 0);
        // (8.2 beta 5 · según la entrada: «aire», un colchón; «cancion», su intro tal cual; «golpe», un golpe y el ritmo; las demás,
        // la caja de ritmos)
        if (in != null && p.entrada != NovaBanda.E_CANCION) {
            if (chill || p.entrada == NovaBanda.E_AIRE) { if (s0.keyOut >= 0) l.add(new NovaSynth.Sonido("colchon", 0, in.compas, in.compases, 0.4f, s0.keyOut)); }
            else if (in.compases - R0 >= 2) {
                l.add(new NovaSynth.Sonido("ritmo", 0, in.compas, in.compases - R0, 0.48f, s0.keyOut).forma(pat));
                if (p.entrada == NovaBanda.E_GOLPE) l.add(new NovaSynth.Sonido("golpe", 0, in.compas, 2, 0.5f, s0.keyOut));
            }
        }
        if (!chill && s0.pre >= 2) {
            int L = Math.min(4, s0.pre), k = s0.keyOut;
            if (!hh) l.add(new NovaSynth.Sonido("subida", 0, -L, L, 0.4f, k));
            if (!hh && L >= minArp && k >= 0) l.add(new NovaSynth.Sonido("arpegio", 0, -L, L, 0.26f, k).forma(arp));
            l.add(new NovaSynth.Sonido("redoble", 0, -R0, R0, 0.34f, k));
            l.add(new NovaSynth.Sonido("golpe", 0, 0, 2, 0.59f, k));
            if (!hh && (entraEnDrop(s0) || caidaSiempre)) l.add(new NovaSynth.Sonido("caida", 0, 0, 1, 0.49f, k));
        }
        // los pasos
        for (int i = 0; i + 1 < n; i++) {
            Song a = p.order.get(i), b = p.order.get(i + 1);
            int x = i < p.xBars.length ? Math.max(1, p.xBars[i]) : 1, kb = b.keyOut;
            float end = a.len, q = i < p.paron.length && p.paron[i] ? 0.25f : 0;   // (con parón, acaban un golpe antes)
            boolean casan = a.keyOut >= 0 && kb >= 0 && keyCompat(a.keyOut, kb) >= 0.85;
            switch (p.trans[i]) {
                case CORTE:
                    if (chill) break;
                    {
                        float L = Math.max(2, Math.min(4, a.len / 2f)), R = hh ? 1 : Math.min(2, L);
                        if (!hh) l.add(new NovaSynth.Sonido("subida", i, end - L, L - q, 0.36f, kb));
                        if (!hh && mel && kb >= 0) l.add(new NovaSynth.Sonido("arpegio", i, end - L, L - q, 0.22f, kb).forma(arp));
                        l.add(new NovaSynth.Sonido("redoble", i, end - R, R - q, 0.34f, kb));
                        l.add(new NovaSynth.Sonido("golpe", i, end, 2, 0.59f, kb));
                        if (!hh && (entraEnDrop(b) || caidaSiempre)) l.add(new NovaSynth.Sonido("caida", i, end, 1, 0.49f, kb));
                    }
                    break;
                case ROLL:
                    if (chill) break;
                    {
                        float L = Math.max(1, Math.min(a.len / 2, 4));
                        l.add(new NovaSynth.Sonido("subida", i, end - L, L, 0.34f, kb).forma(p.style == ELECTRO ? "dos" : ""));
                        if (mel && kb >= 0 && L >= 2) l.add(new NovaSynth.Sonido("arpegio", i, end - L, L, 0.22f, kb).forma(arp));
                        l.add(new NovaSynth.Sonido("golpe", i, end, 2, 0.59f, kb));
                        if (!hh && (entraEnDrop(b) || caidaSiempre)) l.add(new NovaSynth.Sonido("caida", i, end, 1, 0.45f, kb));
                    }
                    break;
                case MASHUP:
                    if (!chill) l.add(new NovaSynth.Sonido("golpe", i, end, 2, 0.52f, kb));
                    break;
                case ECO:
                    if (chill) break;
                    {
                        float L = Math.max(1, Math.min(4, x));
                        l.add(new NovaSynth.Sonido("bajada", i, end - L, L, 0.44f, kb));
                        l.add(new NovaSynth.Sonido("golpe", i, end, 2, 0.49f, kb));
                    }
                    break;
                case BLEND: case FILTRO:
                    if (chill) { if ((p.trans[i] == BLEND || pz == AMBIENT) && casan && x >= 2) l.add(new NovaSynth.Sonido("colchon", i, end - x, x, 0.45f, kb)); }
                    else if (casan && ((mel && x >= 4) || (pz == HOUSE && x >= 8))) l.add(new NovaSynth.Sonido("colchon", i, end - x, x, 0.3f, kb));
                    break;
                default:   // (personal: el paso ya lo dice todo)
            }
        }
        // los drops dentro de cada trozo (8.0 fase 3: sus partes)
        if (!chill) for (int i = 0; i < n; i++) {
            Song s = p.order.get(i);
            int[] sb = s.secBars();
            for (int j = 1; j < sb.length && j < s.secK.length; j++) {
                if (s.secK[j] != Frases.DROP) continue;
                int at = sb[j] - s.body;
                if (at < 2 || at > s.len - 2) continue;
                if (hh) { l.add(new NovaSynth.Sonido("golpe", i, at, 2, 0.5f, s.keyOut)); continue; }
                int L = s.secK[j - 1] == Frases.SUBIDA ? Math.max(2, Math.min(8, sb[j] - sb[j - 1])) : 2;
                L = Math.min(L, at);
                l.add(new NovaSynth.Sonido("subida", i, at - L, L, 0.32f, s.keyOut));
                if (L >= minArp && s.keyOut >= 0) l.add(new NovaSynth.Sonido("arpegio", i, at - L, L, 0.24f, s.keyOut).forma(arp));
                l.add(new NovaSynth.Sonido("golpe", i, at, 2, 0.52f, s.keyOut));
                l.add(new NovaSynth.Sonido("caida", i, at, 1, 0.45f, s.keyOut));
            }
        }
        // (8.0 fase 5 · los arreglos: el final de DJ y las roturas)
        for (Arreglo ar : p.arreglos) {
            int k = p.order.get(ar.pista).keyOut;
            if (ar.t.equals("final")) {
                if (chill) { if (k >= 0) l.add(new NovaSynth.Sonido("colchon", ar.pista, ar.compas, ar.compases, 0.38f, k)); }
                else {
                    l.add(new NovaSynth.Sonido("ritmo", ar.pista, ar.compas, ar.compases, 0.42f, k).forma(pat));
                    l.add(new NovaSynth.Sonido("golpe", ar.pista, ar.compas + ar.compases, 2, 0.5f, k));
                }
            } else if (ar.t.equals("rotura") && p.novaFx) {   // (sin los efectos de Nova no hay rotura que acompañar)
                float at = ar.compas + ar.compases;
                // (8.4 beta 5 · el parón del hip hop y el reguetón no lleva subida ni caída: se calla y vuelve con un golpe)
                if (ar.compases <= 2 || pz == HIPHOP) {
                    if (ar.compases >= 2) l.add(new NovaSynth.Sonido("redoble", ar.pista, at - 1, 1, 0.26f, k));
                    l.add(new NovaSynth.Sonido("golpe", ar.pista, at, 2, 0.45f, k));
                    continue;
                }
                l.add(new NovaSynth.Sonido("subida", ar.pista, ar.compas, ar.compases, 0.3f, k));
                if (ar.compases >= minArp && k >= 0) l.add(new NovaSynth.Sonido("arpegio", ar.pista, ar.compas, ar.compases, 0.22f, k).forma(arp));
                l.add(new NovaSynth.Sonido("redoble", ar.pista, at - 1, 1, 0.3f, k));
                l.add(new NovaSynth.Sonido("golpe", ar.pista, at, 2, 0.5f, k));
                if (pz != HOUSE) l.add(new NovaSynth.Sonido("caida", ar.pista, at, 1, 0.42f, k));
            }
        }
        if (p.banda) for (NovaSynth.Sonido x : l) if (!x.t.equals("ritmo") && !x.t.equals("colchon") && !x.t.equals("arpegio")) p.sonidos.add(x);
    }

    /**
     * 8.2 beta 2 · La banda de Nova (NovaBanda) en el remix. Con un género, Nova toca su batería, su bajo, sus acordes, su
     * melodía y su textura en cada trozo (y en la entrada de la primera y el final de la última), en lugar de la batería y
     * el bajo de las canciones (el motor los quita: con las 4 pistas, de verdad; sin ellas, sus graves). Cada trozo, en sus
     * partes: «intro» (la entrada de la primera y una intro dentro de un trozo), «groove» (estrofas, puentes, finales),
     * «subida» (las subidas de la canción —sus 8 últimos compases—, los 2 compases antes de una parte fuerte, los 2 últimos
     * de la entrada, las roturas y lo de antes de un corte o un bucle), «drop» (estribillos y drops) y «final» (el final de
     * la última y antes de un eco). Cada parte, en sonidos de hasta 8 compases, con su energía, el compás de su parte en que
     * empiezan y el acorde de cada golpe (el de la canción, ya en su tono). Sin las 4 pistas, ni palmas ni caja (la canción
     * lleva las suyas) y, en grooves y drops, ni acordes ni melodía (la canción lleva su armonía). Una canción sin un ritmo
     * de fiar va sin banda.
     */
    static void banda(Plan p, Opts op) {
        p.introBanda = 0;
        if (!p.banda) return;
        final int g = p.genero, n = p.order.size();
        final boolean sep = p.pistas;
        final String gn = NovaBanda.GENEROS[g];
        int puestos = 0;
        // (8.3 · «menos es más»: la banda acompaña —apoyo— salvo al convertir una canción con sus 4 pistas)
        final boolean apoya = p.mv >= 1 && !(p.convierte && sep);
        for (int i = 0; i < n; i++) {
            Song s = p.order.get(i);
            if (!s.grid) continue;
            // (8.3 · encima de una canción que no va estirada a la rejilla del remix, su banda se descuadraría: solo la intro sola)
            final boolean aTiempo = p.mv < 1 || s.fit;
            // (en la primera, antes de su entrada, la intro de DJ de la banda sola: 8 compases, o 4 si su entrada ya es larga)
            if (i == 0) {
                // (8.2 beta 5 · según su entrada —ver entrada()—: «bombo», la de antes, 8 compases, o 4 si su entrada ya es larga;
                // «golpe», 4; «cancion», ninguno: empieza la canción)
                p.introBanda = p.entrada == NovaBanda.E_CANCION ? 0 : p.entrada == NovaBanda.E_GOLPE ? 4 : s.pre >= 8 ? 4 : 8;
            }
            final int k0 = i == 0 ? -s.pre - p.introBanda : 0, k1 = s.len + (i == n - 1 ? p.outro : 0), nk = k1 - k0;
            if (nk < 1) continue;
            String[] pt = new String[nk]; float[] en = new float[nk]; int[] sec = new int[nk];
            // la parte de cada compás, por las partes de la canción
            for (int q = 0; q < nk; q++) {
                int k = k0 + q, kb = s.body + k;
                int j = k >= 0 && k < s.len ? s.secAt(kb) : -1;
                int kind = j >= 0 && j < s.secK.length ? s.secK[j] : -1;
                sec[q] = k < 0 ? -2 : k >= s.len ? -3 : j;
                if (k < 0) { pt[q] = "intro"; en[q] = (float) (0.25 + 0.5 * q / Math.max(1.0, -k0 - 1)); }
                else if (k >= s.len) { pt[q] = "final"; en[q] = (float) (0.7 - 0.55 * (k - s.len) / Math.max(1.0, k1 - s.len - 1)); }
                else if (Frases.fuerte(kind) || (kind < 0 && kb < s.barE.length && s.barE[kb] >= s.loud - 2.5)) { pt[q] = "drop"; en[q] = 0.95f; }
                else if (kind == Frases.INTRO) { pt[q] = "intro"; en[q] = 0.55f; }
                else { pt[q] = "groove"; en[q] = 0.7f; }
            }
            // las subidas
            List<int[]> sube = new ArrayList<>();
            int[] sb = s.secBars();
            for (int j = 0; j < sb.length && j < s.secK.length; j++) {
                int a = Math.max(0, sb[j] - s.body), b = Math.min(s.len, (j + 1 < sb.length ? sb[j + 1] : s.bars()) - s.body);
                if (b - a < 1) continue;
                if (s.secK[j] == Frases.SUBIDA) sube.add(new int[] { Math.max(a, b - 8), b });
                else if (j + 1 < s.secK.length && Frases.fuerte(s.secK[j + 1]) && !Frases.fuerte(s.secK[j]) && b - a >= 4 && b < s.len) sube.add(new int[] { b - 2, b });
            }
            List<int[]> respira = new ArrayList<>();
            for (Arreglo ar : p.arreglos) if (ar.pista == i && ar.t.equals("rotura")) {
                // (8.4 beta 5 · la rotura, de verdad: la banda se calla primero —sin bombo ni bajo— y luego sube)
                int r0 = Math.round(ar.compas), r1 = Math.round(ar.compas + ar.compases), rm = r0 + (r1 - r0) / 2;
                if (rm > r0) respira.add(new int[] { r0, rm });
                sube.add(new int[] { rm, r1 });
            }
            if (i + 1 < n && (p.trans[i] == CORTE || p.trans[i] == ROLL)) { int L = p.trans[i] == ROLL ? Math.max(2, Math.min(4, p.xBars[i])) : 2; sube.add(new int[] { s.len - L, s.len }); }
            for (int[] r : sube) {
                int a = Math.max(r[0], 0), b = Math.min(r[1], s.len);
                for (int k = a; k < b; k++) { int q = k - k0; pt[q] = "subida"; en[q] = (float) (0.6 + 0.4 * (k - a + 1) / (double) (b - a)); }
            }
            for (int[] r : respira) {
                int a = Math.max(r[0], 0), b = Math.min(r[1], s.len);
                for (int k = a; k < b; k++) { int q = k - k0; pt[q] = "paron"; en[q] = 0.5f; }
            }
            // (la entrada: sus últimos compases suben —4 si la intro es larga, con su hueco antes del drop; si no, 2—)
            if (i == 0 && -k0 >= 4) { int ls = -k0 >= 8 ? 4 : 2; for (int q = -k0 - ls; q < -k0; q++) { pt[q] = "subida"; en[q] = (float) (0.7 + 0.3 * (q - (-k0 - ls) + 1) / ls); } }
            // (el productor: un drop de 40 compases o más —la canción no se parte en partes, o su estribillo es muy largo—
            // lleva su respiro: tras 16 compases, 8 de «paron» —sin bombo ni bajo, con su colchón— y 8 de subida; y otra vez
            // si sigue)
            for (int q = Math.max(0, -k0); q < nk; ) {
                int r = q;
                while (r < nk && k0 + r < s.len && pt[r].equals("drop")) r++;
                if (r == q) { q++; continue; }
                for (int c = q; r - c >= 40; c += 32) {
                    for (int z = c + 16; z < c + 24; z++) { pt[z] = "paron"; en[z] = 0.5f; }
                    for (int z = c + 24; z < c + 32; z++) { pt[z] = "subida"; en[z] = (float) (0.6 + 0.4 * (z - c - 23) / 8.0); }
                }
                q = r;
            }
            // (y la última se va apagando en su final, y en sus 2 últimos compases si su final es corto)
            if (i == n - 1) {
                int a = p.outro < 4 ? Math.max(0, s.len - 2) : s.len;
                for (int k = a; k < k1; k++) { int q = k - k0; pt[q] = "final"; en[q] = (float) (0.75 - 0.6 * (k - a) / Math.max(1.0, k1 - a - 1)); }
            }
            // (antes de un eco, se va apagando)
            if (i + 1 < n && p.trans[i] == ECO) {
                int L = Math.max(1, Math.min(4, p.xBars[i]));
                for (int k = Math.max(0, s.len - L); k < s.len; k++) { int q = k - k0; pt[q] = "final"; en[q] = (float) (0.6 - 0.3 * (k - (s.len - L)) / Math.max(1.0, L - 1)); }
            }
            // cada parte, en sonidos de hasta 8 compases (cada capa del género)
            final int sh = s.fit ? s.shift : 0;
            final long dd = p.seed * 1000003L + Math.max(0, s.idx) * 7919L + 11;
            for (int q = 0; q < nk; ) {
                int r = q + 1;
                // (8.2 beta 5 · en las entradas nuevas, la banda sola es un sonido aparte de cuando ya suena la canción)
                while (r < nk && pt[r].equals(pt[q]) && (sec[r] == sec[q] || pt[q].equals("subida") || pt[q].equals("final"))
                    && !(i == 0 && p.entrada != NovaBanda.E_BOMBO && r == p.introBanda)) r++;
                for (int a = q; a < r; a += 8) {
                    int L = Math.min(8, r - a), k = k0 + a;
                    byte[] ac = new byte[L * 4];
                    // (en la intro de la banda sola, antes de que suene la canción, los acordes de sus 4 primeros compases)
                    for (int jb = 0; jb < L * 4; jb++) {
                        double kb = k + jb / 4.0 < -s.pre ? s.body + ((k + jb / 4.0 - k0) % 4) : s.body + k + jb / 4.0;
                        ac[jb] = (byte) shiftChord(s.acordeEn(s.tBar(kb) + 0.05), sh);
                    }
                    String parte = pt[a];
                    boolean grueso = parte.equals("groove") || parte.equals("drop");
                    // (8.2 beta 5 · la entrada: en «cancion», la banda no toca en la intro —suena la de tu canción—; en las demás, sus
                    // sonidos de la intro la llevan, con palmas si aún no suena la canción y, en «filtro», su paso bajo que se abre)
                    final boolean enIntro = i == 0 && k < 0, nueva = enIntro && p.entrada != NovaBanda.E_BOMBO;
                    if (enIntro && p.entrada == NovaBanda.E_CANCION && parte.equals("intro")) continue;
                    // (8.3 · lo que suena a la vez que la canción —desde su propia intro—: con «menos es más», en grooves y drops la
                    // banda calla; en lo demás, solo su batería y su textura, sin quitarle nada a la canción; y nada si no va a tiempo)
                    final boolean conCancion = k + L > (i == 0 ? -s.pre : 0);
                    if (conCancion && !aTiempo) continue;
                    if (apoya && conCancion && grueso) continue;
                    float lp0 = 0, lp1 = 0;
                    if (enIntro && p.entrada == NovaBanda.E_FILTRO) { int tot = 0; while (tot < nk && pt[tot].equals("intro")) tot++; tot = Math.max(1, tot); lp0 = (float) corte(a / (double) tot); lp1 = (float) corte(Math.min(1, (a + L) / (double) tot)); }
                    for (int c = 0; c < NovaBanda.CAPAS.length; c++) {
                        boolean aire = c == 4 && nueva && p.entrada == NovaBanda.E_AIRE && parte.equals("intro");
                        if (NovaBanda.NIVEL[g][c] <= 0 && !aire) continue;
                        if (!sep && grueso && (c == 2 || c == 3)) continue;                        // (sin pistas, la armonía es la de la canción)
                        if (c == 3 && parte.equals("groove") && g != NovaBanda.AMBIENT) continue;   // (la melodía no suena en los grooves)
                        if (apoya && conCancion && c != 0 && c != 4) continue;                    // (8.3 · con la canción, solo batería y textura)
                        NovaSynth.Sonido x = new NovaSynth.Sonido(NovaBanda.CAPAS[c], i, k, L, 1, s.keyOut).forma(gn);
                        x.parte = parte; x.energia = en[a]; x.energia2 = en[a + L - 1]; x.var = dd; x.ac = ac; x.palmas = sep; x.compas0 = a - q;
                        if (enIntro) { x.entrada = p.entrada; x.lp0 = lp0; x.lp1 = lp1; if (nueva && k + L <= -s.pre) x.palmas = true; }
                        if (apoya && conCancion) { x.apoyo = true; x.palmas = false; }
                        p.sonidos.add(x); puestos++;
                    }
                }
                q = r;
            }
        }
        if (puestos == 0) p.banda = false;
        // (las que no tienen un ritmo de fiar van sin la banda encima: se avisa, una vez por canción)
        List<Integer> sinRitmo = new ArrayList<>();
        for (Song s : p.order) if (!s.grid && !sinRitmo.contains(s.idx) && sinRitmo.add(s.idx))
            p.warn.add("No he encontrado bien el ritmo de «" + s.title + "»: " + (p.convierte ? "mi banda no puede tocar encima, así que suena casi como era" : "mi banda no toca encima de ella"));
    }
    /**
     * 8.2 beta 5 · Cómo entra el remix: la que pediste o la que elige Nova, que case con el género (o, sin género, con el estilo) y
     * con la primera canción —«cancion» solo si tiene su propia intro, de 4 compases o más—, sin repetir las de tus últimos
     * remix. Con la misma semilla y las mismas canciones, siempre la misma.
     */
    static void entrada(Plan p, Opts op) {
        if (p.order.isEmpty()) { p.entrada = NovaBanda.E_BOMBO; return; }
        Song s0 = p.order.get(0);
        int g = p.genero >= 0 ? p.genero : p.style == CHILL ? NovaBanda.AMBIENT : p.style == REGUETON ? NovaBanda.HIPHOP : p.style == ELECTRO ? NovaBanda.EDM : NovaBanda.MELODIC;
        p.entrada = op.entrada >= 0 && op.entrada < NovaBanda.ENTRADAS.length ? op.entrada : NovaBanda.eligeEntrada(g, s0.pre >= 4, p.seed * 7919 + s0.id.hashCode(), op.evitaEntradas);
        if (p.entrada == NovaBanda.E_CANCION && s0.pre < 4) p.entrada = NovaBanda.E_AIRE;
    }
    /** 8.2 beta 5 · El paso bajo de la entrada «filtro» en u (0: al empezar la intro, 1: al entrar la canción): de 180 Hz a abierto. */
    static double corte(double u) { return 180 * Math.pow(18000 / 180.0, Math.pow(Math.max(0, Math.min(1, u)), 1.5)); }
    /** 8.2 beta 2 · Cuántos sonidos de la banda hay en el plan. */
    static int nBanda(Plan p) { int k = 0; for (NovaSynth.Sonido s : p.sonidos) if (s.banda()) k++; return k; }
    /** Si el trozo de s empieza en un drop (8.0 fase 3). */
    static boolean entraEnDrop(Song s) { int j = s.secAt(s.body); return j >= 0 && j < s.secK.length && s.secK[j] == Frases.DROP; }

    /**
     * 8.0 fase 1 · Los efectos de cada canción y del total. Nova: en cada paso, un toque en la que se va (una sala que
     * crece en los fundidos, un ping-pong en los filtros, bombeo o bits que bajan en los bucles, un shimmer en los ecos
     * de chill) y una despedida con sala al final; en el total, un ecualizador y un compresor o algo de saturación según
     * el estilo. Los tuyos (de la Cabina/Estudio) van detrás de los suyos; los tuyos del total sustituyen a los suyos.
     */
    /**
     * 8.2 beta 5 · Elige con los dados entre opciones con su peso (lo que casa con el remix pesa más); las ya usadas en este remix
     * (por su nombre en nombres) pesan mucho menos: así no se repite el mismo efecto en cada paso.
     */
    static int elige(NovaSynth.Azar az, double[] w, String[] nombres, Set<String> usadas) { return elige(az, w, nombres, usadas, false); }
    /**
     * 8.2 beta 7 · «estricto»: si queda alguna sin usar (con peso), las usadas no salen (antes podían salir con 0,12 de su
     * peso, y en un remix de hip hop el scratch salía dos veces). Si ya se usaron todas, como antes.
     */
    static int elige(NovaSynth.Azar az, double[] w, String[] nombres, Set<String> usadas, boolean estricto) {
        double[] ww = w.clone(); double tot = 0;
        boolean libre = false;
        if (estricto && nombres != null && usadas != null) for (int k = 0; k < ww.length; k++) if (ww[k] > 0 && !usadas.contains(nombres[k])) libre = true;
        for (int k = 0; k < ww.length; k++) { if (nombres != null && usadas != null && usadas.contains(nombres[k])) ww[k] *= libre ? 0 : 0.12; tot += Math.max(0, ww[k]); }
        if (tot <= 0) return 0;
        double u = az.u() * tot;
        for (int k = 0; k < ww.length; k++) { u -= Math.max(0, ww[k]); if (u <= 0) return k; }
        return ww.length - 1;
    }

    /**
     * 8.2 beta 5 · Los efectos de Nova en el paso i: un repertorio por cada clase de paso (fundido, filtro, bucle, eco y corte),
     * cada uno con lo que casa con su género y su estilo; Nova elige con sus dados sin repetir los que ya usó en este remix.
     * Devuelve el nombre de la receta («fundido:dub»…), o null si el paso no lleva efecto.
     */
    static String receta(Plan p, int i, Song a, int x, float end, float half, int pz, NovaSynth.Azar az, Set<String> usadas) {
        List<NovaFx.Spec> L = p.fx.get(i);
        boolean chill = p.style == CHILL, electro = p.style == ELECTRO, club = pz == TECHNO || pz == EDM || electro;
        // (8.2 beta 7 · los de mesa de DJ, solo en el repertorio nuevo: con peso 0 los dados eligen igual que antes)
        final double nu = p.fxv >= 1 ? 1 : 0;
        final boolean urbano = pz == HIPHOP || p.style == REGUETON;
        switch (p.trans[i]) {
            case BLEND: {
                String[] nm = { "fundido:dub", "fundido:placa", "fundido:shimmer", "fundido:sala", "fundido:se_apaga", "fundido:peine", "fundido:cinta",
                    "fundido:filtro_mesa", "fundido:flanger", "fundido:phaser", "fundido:espiral" };
                double[] w = { pz == TECHNO ? 3 : p.perso == DEEP ? 1.5 : 0.8, pz == HOUSE ? 3 : 1, pz == AMBIENT || chill ? 3 : p.melodico ? 1.6 : 0.4, 1.4,
                    chill ? 2 : 1.2, club ? 1.2 : 0.3, pz == HIPHOP ? 2.2 : 0.6,
                    nu * (chill ? 0.8 : 2), nu * (pz == TECHNO || pz == HOUSE ? 1.4 : 0.6), nu * (p.perso == DEEP || chill || pz == HOUSE ? 1.4 : 0.6), nu * (pz == TECHNO || pz == EDM ? 1.2 : 0.4) };
                int k = elige(az, w, nm, usadas, p.fxv >= 1);
                switch (k) {
                    case 0: L.add(new NovaFx.Spec("dub").p("tiempo", 0.75f).p("realim", 0.6f).p("tono", 1600).m(0).c("m", end - half, 0, end, 0.4f).nova()); break;
                    case 1: L.add(new NovaFx.Spec("placa").p("tamano", 0.55f).p("oscuro", 0.35f).m(0).c("m", end - half, 0, end, 0.36f).nova()); break;
                    case 2: L.add(new NovaFx.Spec("shimmer").p("tamano", 0.8f).p("brillo", 0.4f).m(0).c("m", end - x, 0, end, 0.45f).nova()); break;
                    case 3: L.add(new NovaFx.Spec("reverb_sala").p("tamano", 0.72f).p("oscuro", 0.5f).p("antes", 24).m(0).c("m", end - half, 0, end, 0.38f).nova()); break;
                    // (la que se va se apaga hacia sus graves mientras entra la otra, como al bajar el filtro de la mesa)
                    case 4: L.add(new NovaFx.Spec("paso_bajo").p("frec", 20000).p("reso", 0.3f).c("frec", end - x, 20000, end, 650).nova()); break;
                    // (un barrido metálico, de avión, en la que se va)
                    case 5: L.add(new NovaFx.Spec("peine").p("frec", 80).p("realim", 0.6f).p("suave", 0.35f).m(0).c("frec", end - half, 80, end, 1400).c("m", end - half, 0, end - half / 2, 0.45f, end, 0.45f).nova()); break;
                    case 6: L.add(new NovaFx.Spec("cinta").p("tiempo", 0.5f).p("realim", 0.5f).p("vaiven", 0.4f).m(0).c("m", end - half, 0, end, 0.45f).nova()); break;
                    // (8.2 beta 7 · como en la mesa: a la que se va le quita los graves con el filtro de un solo mando mientras entra la otra)
                    case 7: L.add(new NovaFx.Spec("filtro_dj").p("color", 0).p("reso", 0.35f).c("color", end - x, 0, end, 0.72f).nova()); break;
                    // (un flanger que va entrando en la que se va, con un ciclo de 2 o 4 compases)
                    case 8: L.add(new NovaFx.Spec("flanger").p("cada", x >= 4 ? 16 : 8).p("fondo", 0.85f).p("realim", 0.65f).m(0).c("m", end - x, 0, end - half, 0.75f, end, 0.85f).nova()); break;
                    case 9: L.add(new NovaFx.Spec("phaser").p("cada", 8).p("fondo", 0.8f).p("realim", 0.55f).m(0).c("m", end - x, 0, end - half, 0.7f, end, 0.8f).nova()); break;
                    // (un eco que sube de tono en cada vuelta, sobre el último medio paso)
                    default: L.add(new NovaFx.Spec("espiral").p("tiempo", 0.75f).p("realim", 0.55f).p("subida", 5).m(0).c("m", end - half, 0, end, 0.42f).nova());
                }
                // (en chill, la que se va respira: un filtro que se cierra y se abre despacio, cada dos compases)
                if (chill && k != 4 && k != 7) L.add(new NovaFx.Spec("paso_bajo").p("frec", 3500).p("reso", 0.25f).v("frec", 0, 8, 0.3f).m(0).c("m", end - x, 0, end - half, 1).nova());
                return nm[k];
            }
            case FILTRO: {
                String[] nm = { "filtro:ping_pong", "filtro:dub", "filtro:eco_reverso", "filtro:resonante", "filtro:phaser", "filtro:espiral" };
                int k = elige(az, new double[] { 2, pz == TECHNO ? 2 : 1, 1, club ? 1.5 : 0.7, nu * (p.perso == DEEP || pz == HOUSE ? 1.4 : 0.8), nu * (pz == TECHNO || pz == EDM ? 1.4 : 0.6) }, nm, usadas, p.fxv >= 1);
                switch (k) {
                    case 0: L.add(new NovaFx.Spec("ping_pong").p("tiempo", 0.75f).p("realim", 0.5f).p("tono", 5000).m(0).c("m", end - half, 0, end, 0.42f).nova()); break;
                    case 1: L.add(new NovaFx.Spec("dub").p("tiempo", 0.75f).p("realim", 0.65f).p("tono", 2000).m(0).c("m", end - half, 0, end, 0.4f).nova()); break;
                    case 2: L.add(new NovaFx.Spec("eco_reverso").p("tiempo", 1).p("realim", 0.35f).m(0).c("m", end - half, 0, end, 0.4f).nova()); break;
                    case 3: L.add(new NovaFx.Spec("resonante").p("frec", 9000).p("reso", 0.7f).p("empuje", 0.3f).m(0).c("frec", end - x, 9000, end, 420).c("m", end - x, 0, end - half, 0.75f).nova()); break;
                    case 4: L.add(new NovaFx.Spec("phaser").p("cada", 4).p("fondo", 0.85f).p("realim", 0.6f).m(0).c("m", end - x, 0, end - half, 0.7f).nova()); break;
                    default: L.add(new NovaFx.Spec("espiral").p("tiempo", 0.5f).p("realim", 0.6f).p("subida", 5).m(0).c("m", end - half, 0, end, 0.42f).nova());
                }
                return nm[k];
            }
            case ROLL: {
                String[] nm = { "bucle:bitcrusher", "bucle:puerta", "bucle:beat_repeat", "bucle:sube_filtro", "bucle:slicer", "bucle:resonante", "bucle:ruido", "bucle:flanger", "bucle:tono" };
                double[] w = { electro && pz != EDM ? 2 : 0.4, 2, pz == EDM || p.perso == FESTIVAL ? 2 : 1.2, 1.2, pz == HOUSE ? 1.6 : 0.9, club ? 1.3 : 0.6,
                    nu * (pz == EDM || pz == TECHNO || p.perso == FESTIVAL ? 2.2 : chill ? 0.3 : 1), nu * (pz == TECHNO || pz == HOUSE ? 1.2 : 0.6), nu * (pz == EDM ? 1 : 0.5) };
                int k = elige(az, w, nm, usadas, p.fxv >= 1);
                switch (k) {
                    case 0: L.add(new NovaFx.Spec("bitcrusher").p("bits", 16).p("muestreo", 44100).c("bits", end - x, 16, end, 5).c("muestreo", end - x, 44100, end, 7000).nova()); break;
                    case 1: {
                        // (la puerta bombea cada vez más deprisa, de medio golpe a un cuarto)
                        NovaFx.Spec g = new NovaFx.Spec("puerta").p("cada", 0.5f).p("forma", 0.2f).p("fondo", 0).c("fondo", end - x, 0, end, 0.75f).nova();
                        float q = end - Math.max(1, Math.round(x / 2f));
                        if (x >= 2) g.c("cada", end - x, 0.5f, q - 0.001f, 0.5f, q, 0.25f);
                        L.add(g); break;
                    }
                    // (el trozo que se repite se va acortando: de medio golpe a un dieciseisavo, cada vez más)
                    case 2: L.add(new NovaFx.Spec("beat_repeat").p("largo", 0.5f).p("cada", 1).p("cuanto", 0).c("cuanto", end - x, 0, end - half, 0.6f, end, 1).c("largo", end - x, 0.5f, end - half, 0.25f, end - 0.25f, 0.0625f).nova()); break;
                    // (pierde los graves y se llena de sala: sube hacia el drop)
                    case 3:
                        L.add(new NovaFx.Spec("paso_alto").p("frec", 20).p("reso", 0.35f).c("frec", end - x, 20, end - 0.02f, pz == EDM ? 1400 : 900).nova());
                        L.add(new NovaFx.Spec("reverb_sala").p("tamano", 0.6f).p("oscuro", 0.35f).m(0).c("m", end - x, 0, end, 0.3f).nova()); break;
                    case 4: L.add(new NovaFx.Spec("slicer").p("trozo", 0.25f).p("patron", (float) Math.floor(az.u() * 8)).p("fondo", 0).c("fondo", end - x, 0, end, 0.9f).nova()); break;
                    case 5: L.add(new NovaFx.Spec("resonante").p("frec", 300).p("reso", 0.8f).p("empuje", 0.35f).m(0).c("frec", end - x, 300, end, 8000).c("m", end - x, 0, end - half, 0.8f).nova()); break;
                    // (8.2 beta 7 · el soplido de ruido que sube hasta el drop, y la que se va pierde los graves con el filtro de la mesa; en el drop, ni uno ni otro)
                    case 6:
                        L.add(new NovaFx.Spec("ruido").p("frec", 400).p("reso", 0.5f).p("nivel", -17).m(0).c("frec", end - x, 400, end - 0.02f, 12000).c("m", end - x, 0, end - 0.02f, 1, end, 0).nova());
                        L.add(new NovaFx.Spec("filtro_dj").p("color", 0).p("reso", 0.3f).c("color", end - x, 0, end - 0.02f, 0.55f, end, 0).nova()); break;
                    // (un flanger que barre cada compás, cada vez más hondo)
                    case 7: L.add(new NovaFx.Spec("flanger").p("cada", 4).p("fondo", 0.4f).p("realim", 0.7f).m(0).c("fondo", end - x, 0.4f, end, 1).c("m", end - x, 0, end - half, 0.8f, end - 0.02f, 0.9f, end, 0).nova()); break;
                    // (el tono sube una quinta en el último compás, como el «pitch» de la mesa, y vuelve en el drop)
                    default: L.add(new NovaFx.Spec("tono").p("st", 0).c("st", end - 1, 0, end - 0.02f, 7, end, 0).nova());
                }
                return nm[k];
            }
            case ECO: {
                String[] nm = { "eco:shimmer", "eco:cinta", "eco:ping_pong", "eco:dub", "eco:eco_reverso", "eco:muelle", "eco:espiral", "eco:helice" };
                double[] w = { chill ? 3 : 0.3, pz == HIPHOP ? 3 : p.perso == DEEP ? 1.2 : 0.6, chill ? 0.5 : 2, pz == TECHNO ? 2 : 1, 1, pz == HIPHOP ? 1 : 0.4,
                    nu * (pz == TECHNO || pz == EDM ? 1.6 : chill ? 0.4 : 0.8), nu * (pz == TECHNO || pz == HOUSE ? 1.3 : 0.6) };
                int k = elige(az, w, nm, usadas, p.fxv >= 1);
                float e0 = end - Math.max(1, Math.min(2, x));
                switch (k) {
                    case 0: L.add(new NovaFx.Spec("shimmer").p("tamano", 0.7f).p("brillo", 0.45f).m(0).c("m", end - x, 0, end, 0.45f).nova()); break;
                    case 1: L.add(new NovaFx.Spec("cinta").p("tiempo", 0.5f).p("realim", 0.5f).p("vaiven", 0.4f).m(0).c("m", e0, 0, end, 0.55f).c("realim", e0, 0.45f, end, 0.7f).nova()); break;
                    case 2: L.add(new NovaFx.Spec("ping_pong").p("tiempo", 0.75f).p("realim", 0.4f).p("tono", 8000).m(0).c("m", e0, 0, end, 0.5f).c("realim", e0, 0.4f, end, 0.72f).c("tono", e0, 8000, end + 2, 2200).nova()); break;
                    case 3: L.add(new NovaFx.Spec("dub").p("tiempo", 0.75f).p("realim", 0.6f).p("tono", 2600).m(0).c("m", e0, 0, end, 0.5f).c("realim", e0, 0.55f, end, 0.8f).c("tono", e0, 2600, end + 2, 900).nova()); break;
                    case 4: L.add(new NovaFx.Spec("eco_reverso").p("tiempo", 1).p("realim", 0.4f).m(0).c("m", e0, 0, end, 0.5f).nova()); break;
                    case 5: L.add(new NovaFx.Spec("muelle").p("tension", 0.55f).p("dura", 0.6f).p("tono", 3000).m(0).c("m", e0, 0, end, 0.45f).nova()); break;
                    case 6: L.add(new NovaFx.Spec("espiral").p("tiempo", 0.75f).p("realim", 0.65f).p("subida", chill ? -5 : 5).m(0).c("m", e0, 0, end, 0.5f).nova()); break;
                    // (8.2 beta 7 · la hélice: se congela en su último golpe y lo repite un compás sobre la nueva; luego se apaga)
                    default: L.add(new NovaFx.Spec("helice").p("tiempo", 1).p("realim", 0.45f).p("congela", 0).m(0).c("m", e0, 0, end - 0.25f, 0.55f)
                        .c("congela", end - 0.25f - 0.001f, 0, end - 0.25f, 1, end + 0.75f - 0.001f, 1, end + 0.75f, 0).nova());
                }
                return nm[k];
            }
            case CORTE: {
                if (chill) return null;
                float Lc = Math.max(2, Math.min(4, a.len / 2f));
                float q = i < p.paron.length && p.paron[i] ? 0.25f : 0;   // (con parón, sube hasta el silencio)
                float fin = end - q;
                String[] nm = { "corte:sube_filtro", "corte:vinilo", "corte:cinta", "corte:beat_repeat", "corte:dub", "corte:rebobinado", "corte:scratch" };
                double[] w = { 2, pz == HIPHOP || p.style == REGUETON ? 2 : 0.9, pz == HOUSE || p.perso == DEEP ? 1.2 : 0.7, pz == EDM ? 1.6 : 1, pz == TECHNO ? 1.5 : 0.8,
                    nu * (urbano || pz == HOUSE ? 2 : 0.9), nu * (urbano ? 2.2 : 0.5) };
                int k = elige(az, w, nm, usadas, p.fxv >= 1);
                switch (k) {
                    case 0:
                        L.add(new NovaFx.Spec("paso_alto").p("frec", 20).p("reso", 0.3f).c("frec", end - Lc, 20, fin, pz == EDM ? 1200 : electro ? 900 : 600).nova());
                        L.add(new NovaFx.Spec("reverb_sala").p("tamano", 0.6f).p("oscuro", 0.4f).m(0).c("m", end - Lc, 0, end, 0.28f).nova()); break;
                    // (el disco se para, como al pulsar stop, en su último golpe; con algo de sala)
                    case 1:
                        L.add(new NovaFx.Spec("frenazo_vinilo").p("dura", 1).c("activo", fin - 0.25f - 0.001f, 0, fin - 0.25f, 1).nova());
                        L.add(new NovaFx.Spec("reverb_sala").p("tamano", 0.5f).p("oscuro", 0.45f).m(0).c("m", fin - 1, 0, fin, 0.25f).nova()); break;
                    // (la cinta se para poco a poco en sus dos últimos golpes)
                    case 2: L.add(new NovaFx.Spec("frenazo_cinta").p("dura", 2).c("activo", fin - 0.5f - 0.001f, 0, fin - 0.5f, 1).nova()); break;
                    // (en su último compás, el trozo se repite cada vez más corto)
                    case 3:
                        L.add(new NovaFx.Spec("beat_repeat").p("largo", 0.5f).p("cada", 1).p("cuanto", 0).c("cuanto", fin - 1, 0, fin - 0.5f, 1).c("largo", fin - 1, 0.5f, fin - 0.5f, 0.25f, fin - 0.25f, 0.125f).nova());
                        L.add(new NovaFx.Spec("paso_alto").p("frec", 20).p("reso", 0.3f).c("frec", end - Lc, 20, fin, 500).nova()); break;
                    // (un golpe de eco dub en su último compás, que sigue sonando sobre la nueva)
                    case 4: L.add(new NovaFx.Spec("dub").p("tiempo", 0.75f).p("realim", 0.7f).p("tono", 2200).m(0).c("m", fin - 1.001f, 0, fin - 1, 0.55f, fin, 0.55f, fin + 0.01f, 0).nova()); break;
                    // (8.2 beta 7 · en sus dos últimos golpes, el disco gira hacia atrás y se para; la nueva entra de golpe)
                    case 5:
                        L.add(new NovaFx.Spec("rebobinado").p("dura", 2).c("activo", fin - 0.5f - 0.001f, 0, fin - 0.5f, 1).nova());
                        L.add(new NovaFx.Spec("reverb_sala").p("tamano", 0.45f).p("oscuro", 0.5f).m(0).c("m", fin - 1, 0, fin, 0.2f).nova()); break;
                    // (en sus dos últimos golpes, un scratch sobre lo que acaba de sonar)
                    default: L.add(new NovaFx.Spec("scratch").p("dura", 2).p("cada", 0.25f).c("activo", fin - 0.5f - 0.001f, 0, fin - 0.5f, 1).nova());
                }
                return nm[k];
            }
            default: return null;   // (mashup y personal: el paso ya lo dice todo)
        }
    }

    static void efectos(Plan p, Opts op, List<Song> songs) {
        int n = p.order.size();
        p.novaFx = op.novaFx;
        p.fx.clear();
        for (int i = 0; i < n; i++) p.fx.add(new ArrayList<>());
        final int pz = fam(p.perso);   // (8.2 beta 2 · los géneros nuevos, como su familia)
        p.recetas.clear();
        // (8.2 beta 5 · los de antes de la 8.2 beta 5 —entrada «bombo»—, con sus efectos de siempre: así, al retocarlos, suenan igual)
        final boolean legado = p.entrada == NovaBanda.E_BOMBO;
        final NovaSynth.Azar azFx = new NovaSynth.Azar(p.seed * 7717 + 99 + n * 31L + (n > 0 ? p.order.get(0).id.hashCode() : 0));
        final Set<String> usadas = new HashSet<>();
        p.fxv = op.fxv;
        if (op.novaFx) {
            for (int i = 0; i + 1 < n; i++) {
                Song a = p.order.get(i);
                int x = i < p.xBars.length ? Math.max(1, p.xBars[i]) : 1;
                float end = a.len, half = Math.max(0.5f, x / 2f);
                if (!legado) {
                    String r = receta(p, i, a, x, end, half, pz, azFx, usadas);
                    if (r != null) { usadas.add(r); p.recetas.add(r); }
                    continue;
                }
                switch (p.trans[i]) {
                    case BLEND:
                        // (8.0 fase 5 · techno: un dub que se repite y se oscurece; house: placa; ambient: shimmer; lo demás, sala)
                        if (pz == TECHNO) p.fx.get(i).add(new NovaFx.Spec("dub").p("tiempo", 0.75f).p("realim", 0.6f).p("tono", 1600).m(0).c("m", end - half, 0, end, 0.4f).nova());
                        else if (pz == HOUSE) p.fx.get(i).add(new NovaFx.Spec("placa").p("tamano", 0.55f).p("oscuro", 0.35f).m(0).c("m", end - half, 0, end, 0.36f).nova());
                        else if (pz == AMBIENT) p.fx.get(i).add(new NovaFx.Spec("shimmer").p("tamano", 0.8f).p("brillo", 0.4f).m(0).c("m", end - x, 0, end, 0.45f).nova());
                        else p.fx.get(i).add(new NovaFx.Spec("reverb_sala").p("tamano", 0.72f).p("oscuro", 0.5f).p("antes", 24).m(0).c("m", end - half, 0, end, 0.38f).nova());
                        // (8.0 fase 2 · en chill, la que se va respira: un filtro que se cierra y se abre despacio, cada dos compases)
                        if (p.style == CHILL) p.fx.get(i).add(new NovaFx.Spec("paso_bajo").p("frec", 3500).p("reso", 0.25f).v("frec", 0, 8, 0.3f).m(0).c("m", end - x, 0, end - half, 1).nova());
                        break;
                    case FILTRO:
                        p.fx.get(i).add(new NovaFx.Spec("ping_pong").p("tiempo", 0.75f).p("realim", 0.5f).p("tono", 5000).m(0).c("m", end - half, 0, end, 0.42f).nova());
                        break;
                    case ROLL:
                        if (p.style == ELECTRO && pz != EDM) p.fx.get(i).add(new NovaFx.Spec("bitcrusher").p("bits", 16).p("muestreo", 44100)
                            .c("bits", end - x, 16, end, 5).c("muestreo", end - x, 44100, end, 7000).nova());
                        else {
                            // (8.0 fase 2 · la subida: la puerta bombea cada vez más deprisa, de medio golpe a un cuarto, en compás entero)
                            NovaFx.Spec g = new NovaFx.Spec("puerta").p("cada", 0.5f).p("forma", 0.2f).p("fondo", 0).c("fondo", end - x, 0, end, 0.75f).nova();
                            float q = end - Math.max(1, Math.round(x / 2f));
                            if (x >= 2) g.c("cada", end - x, 0.5f, q - 0.001f, 0.5f, q, 0.25f);
                            p.fx.get(i).add(g);
                        }
                        break;
                    case ECO:
                        if (p.style == CHILL) p.fx.get(i).add(new NovaFx.Spec("shimmer").p("tamano", 0.7f).p("brillo", 0.45f).m(0).c("m", end - x, 0, end, 0.45f).nova());
                        else if (pz == HIPHOP) {
                            // (8.0 fase 5 · hip-hop: un eco de cinta que ondula y se repite)
                            float e0 = end - Math.max(1, Math.min(2, x));
                            p.fx.get(i).add(new NovaFx.Spec("cinta").p("tiempo", 0.5f).p("realim", 0.5f).p("vaiven", 0.4f).m(0).c("m", e0, 0, end, 0.55f).c("realim", e0, 0.45f, end, 0.7f).nova());
                        } else {
                            // (8.0 fase 2 · el eco que se va: rebota de un lado a otro, se repite cada vez más y se oscurece al irse)
                            float e0 = end - Math.max(1, Math.min(2, x));
                            p.fx.get(i).add(new NovaFx.Spec("ping_pong").p("tiempo", 0.75f).p("realim", 0.4f).p("tono", 8000).m(0)
                                .c("m", e0, 0, end, 0.5f).c("realim", e0, 0.4f, end, 0.72f).c("tono", e0, 8000, end + 2, 2200).nova());
                        }
                        break;
                    case CORTE:
                        // (8.0 fase 2 · la subida antes del corte: la que se va pierde los graves poco a poco y se llena de sala,
                        // y la nueva entra de golpe, entera; en chill, no)
                        if (p.style != CHILL) {
                            float L = Math.max(2, Math.min(4, a.len / 2f));
                            float q = i < p.paron.length && p.paron[i] ? 0.25f : 0;   // (8.0 fase 5 · con parón, sube hasta el silencio)
                            p.fx.get(i).add(new NovaFx.Spec("paso_alto").p("frec", 20).p("reso", 0.3f).c("frec", end - L, 20, end - q, pz == EDM ? 1200 : p.style == ELECTRO ? 900 : 600).nova());
                            p.fx.get(i).add(new NovaFx.Spec("reverb_sala").p("tamano", 0.6f).p("oscuro", 0.4f).m(0).c("m", end - L, 0, end, 0.28f).nova());
                        }
                        break;
                    default:   // (mashup y personal: el paso ya lo dice todo)
                }
            }
            // (8.0 fase 5 · los arreglos: cada rotura se queda sin graves y con sala y vuelve de golpe; las variaciones, un
            // redoble de la propia canción en el último golpe de la frase, todas en un solo efecto por canción)
            List<List<Float>> vari = new ArrayList<>();
            for (int i = 0; i < n; i++) vari.add(new ArrayList<>());
            for (Arreglo ar : p.arreglos) {
                if (ar.t.equals("rotura")) {
                    float c0 = ar.compas, at = ar.compas + ar.compases;
                    // ((8.0 fase 6) por pistas no hace falta el filtro: se van la batería y el bajo de verdad)
                    float hp = pz == EDM ? 1200 : pz == TECHNO ? 800 : 500;
                    // (8.4 beta 5 · las cortas —el parón del reguetón y el hip hop—: los graves se van en medio golpe y no vuelven
                    // hasta el final; si se fueran poco a poco, en uno o dos compases casi no se notaría)
                    if (!p.pistas) p.fx.get(ar.pista).add(ar.compases <= 2
                        ? new NovaFx.Spec("paso_alto").p("frec", 20).p("reso", 0.35f).c("frec", c0, 20, c0 + 0.125f, 400, at - 0.05f, hp, at, 20).nova()
                        : new NovaFx.Spec("paso_alto").p("frec", 20).p("reso", 0.35f).c("frec", c0, 20, at - 0.05f, hp, at, 20).nova());
                    p.fx.get(ar.pista).add(new NovaFx.Spec("reverb_sala").p("tamano", 0.65f).p("oscuro", 0.4f).m(0).c("m", c0, 0, at - 0.02f, 0.3f, at, 0).nova());
                    // (8.2 beta 7 · y, a veces, un toque de mesa encima: un flanger o un phaser que entra, o el soplido de ruido
                    // en su último compás; al volver, nada)
                    if (p.fxv >= 1 && !legado && p.style != CHILL && azFx.u() < (p.mv >= 1 ? 0.25 : 0.55)) {
                        String[] rn = { "rotura:flanger", "rotura:phaser", "rotura:ruido" };
                        int k = elige(azFx, new double[] { pz == TECHNO || pz == HOUSE ? 1.4 : 0.8, p.perso == DEEP || pz == HOUSE ? 1.3 : 0.7, pz == EDM || pz == TECHNO ? 1.6 : 0.9 }, rn, p.recetas.isEmpty() ? null : new HashSet<>(p.recetas), true);
                        if (k == 0) p.fx.get(ar.pista).add(new NovaFx.Spec("flanger").p("cada", 8).p("fondo", 0.8f).p("realim", 0.6f).m(0).c("m", c0, 0, at - 0.02f, 0.7f, at, 0).nova());
                        else if (k == 1) p.fx.get(ar.pista).add(new NovaFx.Spec("phaser").p("cada", 4).p("fondo", 0.8f).p("realim", 0.5f).m(0).c("m", c0, 0, at - 0.02f, 0.7f, at, 0).nova());
                        else {
                            float r0 = Math.max(c0, at - 1);
                            p.fx.get(ar.pista).add(new NovaFx.Spec("ruido").p("frec", 500).p("reso", 0.5f).p("nivel", -18).m(0).c("frec", r0, 500, at - 0.02f, 10000).c("m", r0, 0, at - 0.02f, 1, at, 0).nova());
                        }
                        p.recetas.add(rn[k]);
                    }
                } else if (ar.t.equals("variacion")) {
                    List<Float> v = vari.get(ar.pista);
                    float a0 = ar.compas, a1 = ar.compas + ar.compases;
                    for (float f : new float[] { a0 - 0.02f, 0, a0, 1, a1 - 0.01f, 1, a1, 0 }) v.add(f);
                }
            }
            for (int i = 0; i < n; i++) {
                List<Float> v = vari.get(i);
                if (v.isEmpty()) continue;
                float[] pts = new float[v.size()]; for (int k = 0; k < pts.length; k++) pts[k] = v.get(k);
                p.fx.get(i).add(new NovaFx.Spec("stutter").p("largo", 0.125f).p("cuanto", 0.25f).p("acelera", 0.5f).m(0).c("m", pts).nova());
            }
            // (8.0 fase 2 · el filtro que se abre: la primera entra sorda en su entrada y se abre justo cuando empieza su trozo)
            Song s0 = p.order.get(0);
            // (8.2 beta 5 · menos en la entrada «cancion»: su intro, tal cual)
            if (s0.pre > 0 && p.entrada != NovaBanda.E_CANCION) p.fx.get(0).add(0, new NovaFx.Spec("paso_bajo").p("frec", 20000).p("reso", 0.35f).c("frec", -s0.pre, 260, -0.05f, 20000).c("m", 0, 1, 0.25f, 0).nova());
            // la despedida: la última se va con una sala que crece
            Song ls = p.order.get(n - 1);
            float e0 = ls.len, e1 = ls.len + Math.max(1, p.outro);
            if (legado || p.style == CHILL) p.fx.get(n - 1).add(new NovaFx.Spec(p.style == CHILL ? "shimmer" : "reverb_sala").p("tamano", 0.75f).p("oscuro", 0.45f).m(0).c("m", e0 - 1, 0, e1, 0.45f).nova());
            else {
                // (8.2 beta 5 · y no siempre igual: una sala, una placa, un eco dub que se oscurece o un eco de cinta)
                int d = elige(azFx, new double[] { 1.2, pz == HOUSE ? 1.5 : 0.6, pz == TECHNO ? 1.6 : 0.6, pz == HIPHOP ? 1.8 : 0.5, p.fxv >= 1 ? (pz == TECHNO || pz == EDM ? 1.2 : 0.5) : 0 }, null, null);
                String[] dn = { "sala", "placa", "dub", "cinta", "espiral" };
                if (d == 0) p.fx.get(n - 1).add(new NovaFx.Spec("reverb_sala").p("tamano", 0.75f).p("oscuro", 0.45f).m(0).c("m", e0 - 1, 0, e1, 0.45f).nova());
                else if (d == 1) p.fx.get(n - 1).add(new NovaFx.Spec("placa").p("tamano", 0.7f).p("oscuro", 0.3f).m(0).c("m", e0 - 1, 0, e1, 0.42f).nova());
                else if (d == 2) p.fx.get(n - 1).add(new NovaFx.Spec("dub").p("tiempo", 0.75f).p("realim", 0.65f).p("tono", 2400).m(0).c("m", e0 - 1, 0, e1, 0.45f).c("tono", e0, 2400, e1, 700).nova());
                else if (d == 3) p.fx.get(n - 1).add(new NovaFx.Spec("cinta").p("tiempo", 0.5f).p("realim", 0.55f).p("vaiven", 0.45f).m(0).c("m", e0 - 1, 0, e1, 0.5f).nova());
                // (8.2 beta 7 · un eco que sube de tono en cada vuelta y se va)
                else p.fx.get(n - 1).add(new NovaFx.Spec("espiral").p("tiempo", 0.75f).p("realim", 0.6f).p("subida", 5).m(0).c("m", e0 - 1, 0, e1, 0.42f).nova());
                p.recetas.add("despedida:" + dn[d]);
            }
            // el total, según el estilo
            List<NovaFx.Spec> t = new ArrayList<>();
            // (8.0 fase 5 · con personalidad, el suyo)
            if (pz == TECHNO) {
                t.add(new NovaFx.Spec("eq").p("graves", 2).p("medios", -0.5f).p("agudos", 1).nova());
                t.add(new NovaFx.Spec("compresor").p("umbral", -16).p("ratio", 3).p("ataque", 10).p("relaj", 120).p("ganancia", 1.5f).nova());
            } else if (pz == HOUSE) {
                t.add(new NovaFx.Spec("eq").p("graves", 1.5f).p("medios", 0.5f).p("fmedios", 900).p("agudos", 1).nova());
                t.add(new NovaFx.Spec("compresor").p("umbral", -15).p("ratio", 2.2f).p("ataque", 15).p("relaj", 200).p("ganancia", 1).nova());
                t.add(new NovaFx.Spec("placa").p("tamano", 0.3f).p("oscuro", 0.4f).m(0.05f).nova());
            } else if (pz == EDM) {
                t.add(new NovaFx.Spec("eq").p("graves", 2.5f).p("agudos", 2.5f).nova());
                t.add(new NovaFx.Spec("compresor").p("umbral", -18).p("ratio", 3.5f).p("ataque", 8).p("relaj", 100).p("ganancia", 2).nova());
            } else if (pz == HIPHOP) {
                t.add(new NovaFx.Spec("eq").p("graves", 3).p("medios", -1).p("fmedios", 350).p("agudos", 0.5f).nova());
                t.add(new NovaFx.Spec("valvula").p("empuje", 6).p("calidez", 0.6f).m(0.35f).nova());
                t.add(new NovaFx.Spec("lofi").p("edad", 0.2f).p("ruido", 0.08f).p("vaiven", 0.1f).m(0.25f).nova());
            } else if (pz == AMBIENT) {
                t.add(new NovaFx.Spec("eq").p("graves", 0.5f).p("agudos", -2).nova());
                t.add(new NovaFx.Spec("placa").p("tamano", 0.6f).p("oscuro", 0.55f).m(0.12f).nova());
            } else switch (p.style) {
                case CHILL:
                    t.add(new NovaFx.Spec("eq").p("graves", 1).p("medios", 0).p("agudos", -1.5f).nova());
                    t.add(new NovaFx.Spec("placa").p("tamano", 0.35f).p("oscuro", 0.5f).m(0.07f).nova());
                    break;
                case REGUETON:
                    t.add(new NovaFx.Spec("eq").p("graves", 2.5f).p("medios", -1).p("fmedios", 400).p("agudos", 1).nova());
                    t.add(new NovaFx.Spec("saturacion").p("empuje", 5).p("tono", 14000).m(0.3f).nova());
                    break;
                case ELECTRO:
                    t.add(new NovaFx.Spec("eq").p("graves", 2).p("agudos", 2).nova());
                    t.add(new NovaFx.Spec("compresor").p("umbral", -16).p("ratio", 2.5f).p("ataque", 12).p("relaj", 140).p("ganancia", 1).nova());
                    break;
                default:
                    t.add(new NovaFx.Spec("eq").p("graves", 1.5f).p("agudos", 1.5f).nova());
                    t.add(new NovaFx.Spec("compresor").p("umbral", -15).p("ratio", 2).p("ataque", 15).p("relaj", 180).p("ganancia", 1).nova());
            }
            p.fxTotal = t;
        } else p.fxTotal = new ArrayList<>();
        // los tuyos
        for (int i = 0; i < n; i++) {
            int si = p.order.get(i).idx;
            if (op.fx != null && si >= 0 && si < op.fx.length) p.fx.get(i).addAll(NovaFx.Spec.lista(op.fx[si]));
        }
        if (op.fxTotal != null) p.fxTotal = NovaFx.Spec.lista(op.fxTotal);
    }

    /** Si o es un orden de las n (cada una, una vez). */
    static boolean perm(int[] o, int n) {
        if (o == null || o.length != n) return false;
        boolean[] seen = new boolean[n];
        for (int v : o) { if (v < 0 || v >= n || seen[v]) return false; seen[v] = true; }
        return true;
    }

    /** 7.0 beta 2 · El trozo elegido en la Cabina (de t0 a t1 s de la canción), en compases y dentro de lo que cabe. */
    static void seg(Song s, double t0, double t1, boolean last, int maxPre) {
        int nb = s.bars(), tail = last ? 2 : 1;
        if (nb < 4 + tail) return;
        int b = Math.max(0, Math.min(nb - tail - 4, s.barAt(t0)));
        int e = Math.max(b + 4, Math.min(nb - tail, s.barAt(t1)));
        s.body = b; s.len = e - b; s.pre = Math.min(maxPre, b);
    }

    /** 7.0 beta 2 · Lo que puede durar un paso (compases) entre a y b: lo que pides, hasta donde se pueda. */
    static int fitX(int t, int x, Song a, Song b) {
        switch (t) {
            case BLEND: case FILTRO: case PERSONAL: case MASHUP: return Math.max(0, Math.min(Math.min(32, x), Math.min(b.body, a.len)));
            case ROLL: return Math.max(1, Math.min(Math.min(4, x), Math.max(1, a.len / 2)));
            case ECO: return Math.max(1, Math.min(Math.min(4, x), Math.max(1, a.len / 2)));
            default: return 1;
        }
    }

    /** Cómo se pasa de una a otra, según el estilo (y, en «otra versión», con algo de azar). */
    static void transitions(Plan p, Opts op) {
        int n = p.order.size();
        p.trans = new int[n - 1]; p.xBars = new int[n - 1]; p.phrase = new boolean[n - 1]; p.curves = new float[n - 1][]; p.vz = new int[n - 1];
        java.util.Random rnd = new java.util.Random(op.seed * 7919 + 17);
        boolean alt = op.seed != 0;
        int maxX = op.style == REGUETON ? 4 : op.style == ELECTRO || op.style == CHILL || op.perSong >= 85 ? 16 : 8;
        final int pf = fam(op.perso);   // (8.2 beta 2 · los géneros nuevos, como su familia)
        if (pf == EDM) maxX = Math.min(maxX, 8);
        int blends = 0, rolls = 0, cuts = 0;
        for (int i = 0; i + 1 < n; i++) {
            Song a = p.order.get(i), b = p.order.get(i + 1);
            if (!a.fit || !b.fit) {
                // (ritmos que no encajan: eco y corte limpio; en reguetón, o a veces en otra versión, frenazo)
                boolean brake = op.style == REGUETON || (alt && op.style != CHILL && rnd.nextDouble() < 0.4);
                p.trans[i] = brake ? CORTE : ECO; p.xBars[i] = brake ? 1 : Math.min(2, Math.max(1, a.len / 4));
                continue;
            }
            boolean keyOk = keyCompat(a.keyOut, b.keyOut) >= 0.5;
            int x = Math.min(maxX, Math.min(b.pre, a.len / 2)); x -= x >= 4 ? x % 4 : x % 2;
            boolean rises = b.bodyE() > a.bodyE() + 1.5;
            int t;
            if (pf >= 0) {
                // 8.0 fase 5 · cada personalidad pincha a su manera (8.2 beta 2 · los géneros nuevos, como su familia)
                int r2 = alt ? rnd.nextInt(2) : 0;
                switch (pf) {
                    case TECHNO:   // fundidos largos cambiando los graves y algún filtro; un bucle donde sube mucho; si chocan, eco
                        t = keyOk && x >= 8 ? (rises && rolls == 0 ? ROLL : (blends + r2) % 3 == 2 ? FILTRO : BLEND) : keyOk && x >= 4 ? FILTRO : rises ? ROLL : ECO;
                        break;
                    case HOUSE:    // fundidos y filtros; algún bucle cuando sube; ecos si chocan
                        t = keyOk && x >= 4 ? (rises && (rolls + r2) % 2 == 0 ? ROLL : (blends + r2) % 2 == 1 ? FILTRO : BLEND) : rises ? ROLL : ECO;
                        break;
                    case EDM:      // subidas y drops: bucles y cortes (con parón); un filtro largo de vez en cuando
                        t = keyOk && x >= 8 && !rises && (i + r2) % 3 == 1 ? FILTRO : (rolls + cuts + r2) % 2 == 0 ? ROLL : CORTE;
                        break;
                    case HIPHOP:   // cortes secos y ecos; algún fundido corto entre dos que casan
                        t = keyOk && x >= 4 && !rises && (i + r2) % 3 == 1 ? BLEND : (i + r2) % 3 == 2 ? ECO : CORTE;
                        break;
                    default:       // ambient: fundidos largos (y algún filtro); si chocan los tonos, un eco que se pierde
                        t = keyOk && x >= 4 ? ((blends + r2) % 4 == 3 ? FILTRO : BLEND) : ECO;
                }
            } else switch (op.style) {
                case CHILL:
                    t = keyOk && x >= 4 ? ((blends + (alt ? rnd.nextInt(2) : 0)) % 2 == 0 ? BLEND : FILTRO) : ECO;
                    break;
                case REGUETON:
                    t = !rises && keyOk && x >= 4 && (alt ? rnd.nextDouble() < 0.4 : i % 3 == 1) ? BLEND : (i % 4 == 3 ? ROLL : CORTE);
                    break;
                case ELECTRO:
                    t = keyOk && x >= 8 ? (rises ? ROLL : (blends + (alt ? rnd.nextInt(2) : 0)) % 3 == 2 ? FILTRO : BLEND) : ROLL;
                    break;
                default:
                    t = keyOk && x >= 4 && !rises ? ((blends + (alt ? rnd.nextInt(2) : 0)) % 3 == 1 ? FILTRO : BLEND) : ((rolls + (alt ? rnd.nextInt(2) : 0)) % 3 == 2 ? CORTE : ROLL);
            }
            if (t == BLEND || t == FILTRO) blends++;
            if (t == ROLL) rolls++;
            if (t == CORTE) cuts++;
            p.trans[i] = t;
            p.xBars[i] = t == BLEND || t == FILTRO ? x : t == ROLL ? (a.len >= 8 ? 2 : 1) : t == CORTE ? 1 : Math.min(2, Math.max(1, a.len / 4));
        }
        // (con 3 o más, en fiesta y electrónica, al menos un bucle con subidón: el paso donde más sube la energía)
        boolean anyRoll = false; for (int t : p.trans) if (t == ROLL) anyRoll = true;
        if (!anyRoll && n >= 3 && (op.style == FIESTA || op.style == ELECTRO)) {
            int bi = -1; double bd = -1e9;
            for (int i = 0; i + 1 < n; i++) if (p.trans[i] == BLEND || p.trans[i] == FILTRO || p.trans[i] == CORTE) { double d = p.order.get(i + 1).bodyE() - p.order.get(i).bodyE(); if (d > bd) { bd = d; bi = i; } }
            if (bi >= 0) { p.trans[bi] = ROLL; p.xBars[bi] = p.order.get(bi).len >= 8 ? 2 : 1; }
        }
        // 7.0 beta 3 · con voces separadas (y como mucho en 4 pasos: separar cuesta unos segundos en el móvil)
        if (op.stems) {
            int budget = 4;
            // mashups (no en chill): la voz de la nueva sobre la música de la que se va, y su música entra de golpe.
            // Entre dos que casan de tono y de ritmo (las mejores primero; en «otra versión», al azar); uno por cada 4
            // pasos (al menos uno), separados, y sin quitar el único bucle con subidón
            if (op.style != CHILL) {
                int rolls2 = 0; for (int t : p.trans) if (t == ROLL) rolls2++;
                ArrayList<int[]> cand = new ArrayList<>();
                for (int i = 0; i + 1 < n; i++) {
                    Song a = p.order.get(i), b = p.order.get(i + 1);
                    if (!a.fit || !b.fit || keyCompat(a.keyOut, b.keyOut) < 0.85) continue;
                    int x = Math.min(8, fitX(MASHUP, 8, a, b)); x -= x % 4;
                    if (x < 4 || b.bodyE() < a.bodyE() - 3) continue;
                    int sc = (int) Math.round(keyCompat(a.keyOut, b.keyOut) * 100 + Math.max(-20, Math.min(20, (b.bodyE() - a.bodyE()) * 4)) + (alt ? rnd.nextInt(60) : 0));
                    cand.add(new int[] { i, x, sc });
                }
                cand.sort((u, v) -> v[2] - u[2]);
                int want = Math.max(1, (n - 1) / 4);
                ArrayList<Integer> used = new ArrayList<>();
                for (int[] c : cand) {
                    if (used.size() >= want || budget <= 0) break;
                    int i = c[0];
                    boolean near = false; for (int u : used) if (Math.abs(u - i) < 3) near = true;
                    if (near || (p.trans[i] == ROLL && rolls2 <= 1)) continue;
                    if (p.trans[i] == ROLL) rolls2--;
                    p.trans[i] = MASHUP; p.xBars[i] = c[1]; used.add(i); budget--;
                }
            }
            // en los fundidos y los filtros, sin la voz de la que se va (así no se pisan dos voces)
            // ((8.0 fase 5) salvo si has pedido mantener la voz)
            // ((8.2 beta 1) primero donde cantarían las dos a la vez, si se sabe)
            if (op.voz != 1) {
                ArrayList<int[]> cv = new ArrayList<>();
                for (int i = 0; i + 1 < n; i++) if ((p.trans[i] == BLEND || p.trans[i] == FILTRO) && p.xBars[i] >= 4) cv.add(new int[] { i, dosVoces(p.order.get(i), p.order.get(i + 1), p.xBars[i]) });
                cv.sort((u, v) -> v[1] != u[1] ? v[1] - u[1] : u[0] - v[0]);
                for (int[] c : cv) { if (budget <= 0) break; p.vz[c[0]] = 1; budget--; }
            }
        }
        // (la Cabina: los pasos que has elegido tú, hasta donde se pueda)
        for (int i = 0; i + 1 < n; i++) {
            int t = op.tType != null && i < op.tType.length ? op.tType[i] : -1;
            Song a = p.order.get(i), b = p.order.get(i + 1);
            if (t >= 0 && t <= MASHUP) {
                int x = op.tBars != null && i < op.tBars.length && op.tBars[i] > 0 ? op.tBars[i] : p.xBars[i];
                if (t == MASHUP && !op.stems) t = BLEND;   // (sin voces separadas, un fundido)
                boolean over = t == BLEND || t == FILTRO || t == PERSONAL || t == MASHUP;
                // (a ritmos que no encajan no se les puede fundir: eco; y sin compases antes de su trozo, tampoco)
                if (over && (!a.fit || !b.fit || fitX(t, x, a, b) < 1)) { t = ECO; x = 1; }
                p.trans[i] = t; p.xBars[i] = fitX(t, x, a, b);
                if (t == PERSONAL) {
                    float[] c = op.curves != null && i < op.curves.length ? full(op.curves[i]) : null;
                    p.curves[i] = c != null ? c : shape(BLEND);
                }
            }
            // la voz de la que se va: lo que hayas elegido (solo en fundidos y filtros, y con voces separadas)
            int v = op.tVoz != null && i < op.tVoz.length ? op.tVoz[i] : -1;
            if (v >= 0) p.vz[i] = v == 1 ? 1 : 0;
            if (!op.stems || !(p.trans[i] == BLEND || p.trans[i] == FILTRO)) p.vz[i] = 0;
        }
        // 8.2 beta 1 · donde canta (si se sabe): el bucle no repite un trozo de voz y en los fundidos no cantan dos a la vez.
        // El bucle repite el primer golpe de sus últimos compases: si ahí canta, uno más tarde; si sigue cantando, con voces
        // separadas el bucle va sin su voz y, si no, un eco que se lleva la voz (como haría un DJ). En un fundido o un filtro
        // donde cantarían las dos más de un compás: sin la voz de la que se va (con voces separadas) o más corto, hasta que
        // no canten las dos; si no hay forma, un eco (o un corte, en reguetón, EDM y hip-hop). Lo que eliges tú, se queda.
        p.porVoz = 0;
        for (int i = 0; i + 1 < n; i++) {
            if (op.tType != null && i < op.tType.length && op.tType[i] >= 0) continue;
            Song a = p.order.get(i), b = p.order.get(i + 1);
            double fin = a.body + a.len;
            if (p.trans[i] == ROLL) {
                int x = p.xBars[i];
                if (x >= 2 && a.cantaEn(fin - x, fin - x + 0.25, false) && !a.cantaEn(fin - 1, fin - 0.75, false)) x = 1;
                p.xBars[i] = x;
                if (a.cantaEn(fin - x, fin - x + 0.25, false)) {
                    if (op.stems && op.voz != 1) p.vz[i] = 1;
                    else { p.trans[i] = ECO; p.xBars[i] = Math.min(2, Math.max(1, a.len / 4)); }
                    p.porVoz++;
                }
            } else if ((p.trans[i] == BLEND || p.trans[i] == FILTRO) && p.xBars[i] >= 2 && !(op.stems && p.vz[i] == 1)) {
                int x = p.xBars[i];
                if (dosVoces(a, b, x) <= 1) continue;
                int bx = -1;
                for (int y = x - (x > 4 ? 4 : 2); y >= 2; y -= y > 4 ? 4 : 2) if (dosVoces(a, b, y) <= 1) { bx = y; break; }
                if (bx >= 2) p.xBars[i] = bx;
                else { boolean seco = op.style == REGUETON || pf == EDM || pf == HIPHOP; p.trans[i] = seco ? CORTE : ECO; p.xBars[i] = seco ? 1 : Math.min(2, Math.max(1, a.len / 4)); }
                p.porVoz++;
            }
        }
        // 8.0 fase 6 · los pasos por pistas: la nueva entra por su batería, a mitad se cambian los bajos de verdad y la que
        // se va acaba en su batería. En fundidos largos (8 compases o más), no en chill, ambient ni hip-hop, y como mucho
        // en 3 (los más largos primero: separar la batería y el bajo cuesta en el móvil)
        p.pt = new int[n - 1];
        if (op.pistas) {
            ArrayList<Integer> cand = new ArrayList<>();
            if (op.style != CHILL && pf != AMBIENT && pf != HIPHOP)
                for (int i = 0; i + 1 < n; i++) if (p.trans[i] == BLEND && p.xBars[i] >= 8) cand.add(i);
            cand.sort((u, v) -> p.xBars[v] != p.xBars[u] ? p.xBars[v] - p.xBars[u] : u - v);
            for (int k = 0; k < Math.min(3, cand.size()); k++) p.pt[cand.get(k)] = 1;
            // (la Cabina: lo que hayas elegido tú, en los fundidos)
            for (int i = 0; i + 1 < n; i++) {
                int v = op.tPistas != null && i < op.tPistas.length ? op.tPistas[i] : -1;
                if (v >= 0) p.pt[i] = v == 1 ? 1 : 0;
                if (p.trans[i] != BLEND || p.xBars[i] < 4) p.pt[i] = 0;
            }
            // (8.2 beta 2 · con la banda de Nova, la batería y el bajo son los suyos: no hay que cambiarlos en los pasos)
            if (p.banda) Arrays.fill(p.pt, 0);
        }
    }

    /** 7.0 beta 3 · Unas curvas de la Cabina con las de la voz (las de la beta 2, de 6, se completan: la voz va con el volumen). */
    static float[] full(float[] c) {
        if (c == null) return null;
        if (c.length == NCURVE * NPT) return c.clone();
        if (c.length != NCURVE0 * NPT) return null;
        float[] o = java.util.Arrays.copyOf(c, NCURVE * NPT);
        System.arraycopy(c, 0, o, 6 * NPT, NPT);
        System.arraycopy(c, 3 * NPT, o, 7 * NPT, NPT);
        return o;
    }
    /** Si en unas curvas la voz de una (0 la que se va, 1 la que entra) no va con su volumen (y hay que separarla). */
    static boolean ownVoice(float[] c, int who) {
        if (c == null || c.length < NCURVE * NPT) return false;
        int v = (6 + who) * NPT, g = (who * 3) * NPT;
        for (int k = 0; k < NPT; k++) if (Math.abs(c[v + k] - c[g + k]) > 0.01f) return true;
        return false;
    }
    /** 7.0 beta 3 · Si el paso i separa voces (mashup, sin la voz de la que se va, o curvas de voz propias). */
    static boolean sepStep(Plan p, int i) {
        if (!p.stems || i < 0 || i >= p.trans.length) return false;
        if (p.trans[i] == MASHUP || (i < p.vz.length && p.vz[i] == 1)) return true;
        float[] c = p.trans[i] == PERSONAL && i < p.curves.length ? p.curves[i] : null;
        return ownVoice(c, 0) || ownVoice(c, 1);
    }

    /** 8.0 fase 6 · El volumen de las pistas de una canción en JSON ({voz, batería, bajo, resto}; null si va entera). */
    static String lvJson(float[] lv) { return lv == null ? "null" : "[" + NovaFx.num(lv[0]) + "," + NovaFx.num(lv[1]) + "," + NovaFx.num(lv[2]) + "," + NovaFx.num(lv[3]) + "]"; }
    /** 8.0 fase 6 · Qué pistas hay que separar de una canción con esos volúmenes (las que no van como el resto). */
    static int lvNeed(float[] lv) {
        if (lv == null) return 0;
        int m = 0;
        if (Math.abs(lv[0] - lv[3]) > 1e-3) m |= P_VOZ;
        if (Math.abs(lv[1] - lv[3]) > 1e-3) m |= P_BAT;
        if (Math.abs(lv[2] - lv[3]) > 1e-3) m |= P_BAJ;
        return m;
    }
    /** 8.0 fase 6 · Unos volúmenes de pistas que valen (4 de 0 a 1), o null si van todos enteros. */
    static float[] lvDe(float[] v) {
        if (v == null || v.length < 4) return null;
        float[] o = new float[4]; boolean all = true;
        for (int k = 0; k < 4; k++) { o[k] = Float.isNaN(v[k]) ? 1 : Math.max(0, Math.min(1, v[k])); if (o[k] < 0.999f) all = false; }
        return all ? null : o;
    }
    /**
     * 8.0 fase 6 · Qué separadores necesita el plan (P_VOZ, P_BAT, P_BAJ): la voz para los pasos que la quitan, los mashups
     * y las canciones sin voz; la batería y el bajo para los pasos por pistas, las roturas y los volúmenes de pistas.
     */
    static int sepNeed(Plan p) {
        int m = 0;
        for (int i = 0; i < p.trans.length; i++) if (sepStep(p, i)) m |= P_VOZ;
        if (p.stems) for (Song s : p.order) if (s.inst) m |= P_VOZ;
        if (p.pistas) {
            if (p.nPistas() > 0) m |= P_BAT | P_BAJ;
            for (Arreglo a : p.arreglos) if (a.t.equals("rotura")) m |= P_BAT | P_BAJ;
            for (Song s : p.order) m |= lvNeed(s.lv);
        }
        return m;
    }
    /**
     * 7.0 beta 2 · Las curvas de cada paso (más o menos lo que hace el mezclador, para verlo en la Cabina y para empezar un
     * paso «personal»): volumen, graves y filtro de la que se va y de la que entra, en NPT puntos a lo largo del paso.
     */
    static float[] shape(int t) { return shape(t, 0); }
    /** (7.0 beta 3) vz = 1: sin la voz de la que se va (la de la nueva entra cuando cambian los graves). */
    static float[] shape(int t, int vz) {
        float[][] c;
        switch (t) {
            case BLEND: c = new float[][] { { 1, 1, 1, .71f, 0 }, { 1, 1, 1, .05f, 0 }, { 1, 1, 1, 1, 1 }, { 0, .71f, 1, 1, 1 }, { .07f, .07f, .07f, 1, 1 }, { 1, 1, 1, 1, 1 }, null, null }; break;
            case FILTRO: c = new float[][] { { 1, 1, 1, 1, 0 }, { 1, 1, 1, 1, .3f }, { 1, .69f, .38f, .06f, .06f }, { 0, .77f, 1, 1, 1 }, { 0, 0, .03f, .23f, 1 }, { 1, 1, 1, 1, 1 }, null, null }; break;
            case ROLL: c = new float[][] { { 1, 1, 1, 1, 1 }, { 1, .62f, .24f, 0, 0 }, { 1, 1, 1, 1, 1 }, { 0, 0, 0, 0, 1 }, { 1, 1, 1, 1, 1 }, { 1, 1, 1, 1, 1 }, null, null }; break;
            case ECO: c = new float[][] { { 1, 1, 1, 1, 1 }, { 1, .73f, .46f, .19f, 0 }, { 1, 1, 1, 1, 1 }, { 0, 0, 0, 0, 1 }, { 1, 1, 1, 1, 1 }, { 1, 1, 1, 1, .45f }, null, null }; break;
            case CORTE: c = new float[][] { { 1, 1, 1, 1, 1 }, { 1, 1, 1, 1, 1 }, { 1, 1, 1, 1, 1 }, { 0, 0, 0, 0, 1 }, { 1, 1, 1, 1, 1 }, { 1, 1, 1, 1, 1 }, null, null }; break;
            // (mashup: la música de la que se va sigue; su voz se va y entra la de la nueva; al final, su música de golpe)
            case MASHUP: c = new float[][] { { 1, 1, 1, 1, 0 }, { 1, 1, 1, .7f, 0 }, { 1, 1, 1, 1, 1 }, { 0, 0, 0, 0, 1 }, { 1, 1, 1, 1, 1 }, { 1, 1, 1, 1, 1 }, { 1, 0, 0, 0, 0 }, { 1, 1, 1, 1, 1 } }; break;
            default: return shape(BLEND, vz);
        }
        if (c[6] == null) c[6] = c[0].clone();
        if (c[7] == null) c[7] = c[3].clone();
        if (vz == 1 && t == BLEND) { c[6] = new float[] { 1, 0, 0, 0, 0 }; c[7] = new float[] { 0, 0, 1, 1, 1 }; }
        if (vz == 1 && t == FILTRO) { c[6] = new float[] { 1, 0, 0, 0, 0 }; c[7] = new float[] { 0, 0, 0, 1, 1 }; }
        float[] o = new float[NCURVE * NPT];
        for (int k = 0; k < NCURVE; k++) System.arraycopy(c[k], 0, o, k * NPT, NPT);
        return o;
    }
    /** Los graves (1 enteros, 0 sin graves) como el filtro que los quita (Hz). */
    static double bassHz(double g) { return 14 * Math.pow(300 / 14.0, 1 - Math.max(0, Math.min(1, g))); }
    /** El filtro (1 abierto, 0 muy sordo) en Hz. */
    static double lpHz(double f) { return 250 * Math.pow(80, Math.max(0, Math.min(1, f))); }

    /** 7.0 beta 2 · Si a y b casan, como en la Cabina: 0 verde (casan), 1 amarillo (con un ajuste), 2 rojo (sería forzado). */
    static int match(Song a, Song b) {
        if (!a.fit || !b.fit) return 2;
        double kc = keyCompat(a.keyOut, b.keyOut);
        if (kc >= 0.85 && a.shift == 0 && b.shift == 0) return 0;
        return kc >= 0.35 ? 1 : 2;
    }

    /**
     * 7.0 beta 2 · Para escuchar solo el paso i del plan: lo último de la que se va (el paso y unos compases antes) y lo
     * primero de la que entra, sin voces. Las canciones van como en el plan (mismo ritmo, tono y volumen).
     */
    static Plan preview(Plan full, int i) {
        Plan p = new Plan();
        p.T = full.T; p.style = full.style; p.perSong = full.perSong; p.seed = full.seed; p.perso = full.perso; p.melodico = full.melodico;
        Song a = full.order.get(i).planned(), b = full.order.get(i + 1).planned();
        int t = full.trans[i], x = full.xBars[i];
        boolean over = t == BLEND || t == FILTRO || t == PERSONAL || t == MASHUP;
        int lead = Math.min(a.len, (over ? x : Math.max(1, x)) + (x >= 8 ? 2 : 4));
        a.body = a.body + a.len - lead; a.len = lead; a.pre = 0;
        b.len = Math.min(b.len, 6);
        p.order.add(a); p.order.add(b);
        p.trans = new int[] { t }; p.xBars = new int[] { x }; p.phrase = new boolean[1];
        p.curves = new float[][] { i < full.curves.length ? full.curves[i] : null };
        p.vz = new int[] { i < full.vz.length ? full.vz[i] : 0 }; p.stems = full.stems;
        p.pistas = full.pistas; p.pt = new int[] { i < full.pt.length ? full.pt[i] : 0 };
        p.paron = new boolean[] { i < full.paron.length && full.paron[i] };
        p.outro = 0;
        // (8.0 · con sus efectos: los de la que se va, con sus curvas movidas a su nuevo trozo)
        int dx = full.order.get(i).len - lead;
        List<NovaFx.Spec> fa = new ArrayList<>(), fb = new ArrayList<>();
        for (NovaFx.Spec s : full.fxDe(i)) fa.add(s.mueve(-dx));
        for (NovaFx.Spec s : full.fxDe(i + 1)) fb.add(s.copia());
        p.fx.add(fa); p.fx.add(fb); p.fxTotal = full.fxTotal; p.novaFx = full.novaFx;
        // (8.0 fase 4 · y los sonidos de Nova de ese paso)
        p.novaSynth = full.novaSynth;
        // (8.2 beta 2 · y su banda: lo que ya sonaba al empezar el trozo que se oye, desde ahí)
        p.banda = full.banda; p.genero = full.genero; p.entrada = full.entrada; p.mv = full.mv;
        for (NovaSynth.Sonido s : full.sonidos) {
            if (s.pista == i && s.compas - dx >= 0) { NovaSynth.Sonido c = s.copia(); c.pista = 0; c.compas -= dx; p.sonidos.add(c); }
            else if (s.pista == i && s.banda() && s.compas < dx && s.compas + s.compases > dx) { NovaSynth.Sonido c = desde(s, dx); c.pista = 0; c.compas -= dx; p.sonidos.add(c); }
            else if (s.pista == i + 1 && s.compas < b.len) { NovaSynth.Sonido c = s.copia(); c.pista = 1; p.sonidos.add(c); }
        }
        return p;
    }
    /** 8.2 beta 2 · Un sonido de la banda sin lo que suena antes del compás k (de su canción): lo que queda, igual que sonaría. */
    static NovaSynth.Sonido desde(NovaSynth.Sonido s, int k) {
        NovaSynth.Sonido c = s.copia();
        int cut = Math.round(k - s.compas);
        if (cut <= 0 || cut >= s.compases) return c;
        c.compas = k; c.compases = s.compases - cut; c.compas0 = s.compas0 + cut;
        c.energia = (float) (s.energia + (s.energia2 - s.energia) * cut / Math.max(1f, s.compases));
        if (s.ac != null) c.ac = Arrays.copyOfRange(s.ac, Math.min(s.ac.length, cut * 4), s.ac.length);
        // (8.2 beta 5 · su filtro, desde ahí: el mismo punto de su barrido)
        if (s.lp0 > 0 && s.lp1 > 0) c.lp0 = (float) (s.lp0 * Math.pow(s.lp1 / (double) s.lp0, cut / Math.max(1.0, s.compases)));
        return c;
    }

    /**
     * 8.0 fase 6 · Para escuchar una pista de la canción i del plan: 8 compases de su trozo (como en el plan: mismo ritmo,
     * tono y volumen) solo con esa pista (0 voz, 1 batería, 2 bajo, 3 lo demás). Sin pasos, efectos ni sonidos de Nova.
     */
    static Plan solo(Plan full, int i, int pista) {
        Plan p = new Plan();
        p.T = full.T; p.style = full.style; p.perSong = full.perSong; p.seed = full.seed; p.mv = full.mv;
        Song s = full.order.get(i).planned();
        s.pre = 0; s.len = Math.max(1, Math.min(s.len, 8)); s.inst = false;
        float[] lv = new float[4]; lv[Math.max(0, Math.min(3, pista))] = 1; s.lv = lv;
        p.order.add(s); p.fx.add(new ArrayList<>());
        p.stems = true; p.pistas = true; p.outro = 0;
        return p;
    }

    /** Lo que cuesta un orden: el viaje de energía del estilo y lo bien que casa cada canción con la siguiente. */
    static final class Cost {
        final List<Song> songs; final Opts op; final double[] rank; final double[][] noise; final int n;
        Cost(List<Song> songs, Opts op) {
            this.songs = songs; this.op = op; n = songs.size();
            // (la energía de cada una, de 0 a 1 por su puesto entre las elegidas)
            rank = new double[n];
            Integer[] ix = new Integer[n]; for (int i = 0; i < n; i++) ix[i] = i;
            Arrays.sort(ix, (x, y) -> Double.compare(songs.get(x).energy, songs.get(y).energy));
            for (int r = 0; r < n; r++) rank[ix[r]] = n > 1 ? r / (double) (n - 1) : 0.5;
            noise = new double[n][n];
            if (op.seed != 0) { java.util.Random r = new java.util.Random(op.seed); for (int i = 0; i < n; i++) for (int j = 0; j < n; j++) noise[i][j] = (r.nextDouble() - 0.5) * 1.4; }
        }
        double pair(int i, int j) {
            Song a = songs.get(i), b = songs.get(j);
            double kc = keyCompat(a.key, b.key);
            if (op.keyShift && a.fit && b.fit) for (int sh = -1; sh <= 1; sh += 2) kc = Math.max(kc, Math.max(keyCompat(a.key, shiftKey(b.key, sh)), keyCompat(shiftKey(a.key, sh), b.key)) - 0.2);
            return (a.fit && b.fit ? 0 : 1.2) + (1 - kc) * 1.6 + Math.abs(Math.log(a.bpm / b.bpm)) * 4 + noise[i][j];
        }
        double of(int[] o) {
            double c = 0;
            for (int i = 0; i + 1 < n; i++) c += pair(o[i], o[i + 1]);
            for (int i = 0; i < n; i++) { double d = rank[o[i]] - arc(op.style, n > 1 ? i / (double) (n - 1) : 1); c += d * d * 2.4; }
            // (lo que no encaja, mejor al principio o al final que en medio: un corte en vez de dos)
            for (int i = 1; i + 1 < n; i++) if (!songs.get(o[i]).fit) c += 0.8;
            return c;
        }
    }

    /** La energía que toca en cada momento del remix (u de 0 a 1), según el estilo. */
    static double arc(int style, double u) {
        switch (style) {
            case CHILL: return 0.3 + 0.35 * Math.sin(Math.PI * u);
            case ELECTRO: return 0.1 + 0.9 * u;
            case REGUETON: return u < 0.7 ? 0.25 + 0.75 * u / 0.7 : 1 - 0.25 * (u - 0.7) / 0.3;
            default: return u < 0.8 ? 0.15 + 0.85 * u / 0.8 : 1 - 0.75 * (u - 0.8);   // fiesta: sube hasta el 80 % y baja un poco al final
        }
    }

    private static void permute(int[] a, int k, Cost f, int[] best, double[] bc) {
        if (k == a.length) { double c = f.of(a); if (c < bc[0] - 1e-9) { bc[0] = c; System.arraycopy(a, 0, best, 0, a.length); } return; }
        for (int i = k; i < a.length; i++) { int t = a[k]; a[k] = a[i]; a[i] = t; permute(a, k + 1, f, best, bc); t = a[k]; a[k] = a[i]; a[i] = t; }
    }

    /** Con muchas (más de 8 son demasiadas para probarlas todas): desde varios órdenes, mover canciones mientras mejore. */
    static int[] search(Cost f, long seed) {
        int n = f.n;
        java.util.Random r = new java.util.Random(seed * 31 + 5);
        int[] best = null; double bc = Double.POSITIVE_INFINITY;
        int[] tmp = new int[n];
        for (int rep = 0; rep < 30; rep++) {
            int[] o = new int[n]; for (int i = 0; i < n; i++) o[i] = i;
            if (rep == 0) { Integer[] ix = new Integer[n]; for (int i = 0; i < n; i++) ix[i] = i; Arrays.sort(ix, (x, y) -> Double.compare(f.rank[x], f.rank[y])); for (int i = 0; i < n; i++) o[i] = ix[i]; }
            else for (int i = n - 1; i > 0; i--) { int j = r.nextInt(i + 1); int t = o[i]; o[i] = o[j]; o[j] = t; }
            double c = f.of(o);
            for (boolean imp = true; imp; ) {
                imp = false;
                // (sacar una y ponerla en otro sitio)
                for (int i = 0; i < n && !imp; i++) for (int j = 0; j < n && !imp; j++) {
                    if (i == j) continue;
                    int v = o[i], w = 0;
                    for (int k = 0; k < n; k++) { if (k == i) continue; if (w == j) tmp[w++] = v; tmp[w++] = o[k]; }
                    if (w < n) tmp[w] = v;
                    double cc = f.of(tmp);
                    if (cc < c - 1e-9) { c = cc; System.arraycopy(tmp, 0, o, 0, n); imp = true; }
                }
                // (cambiar dos de sitio)
                for (int i = 0; i < n && !imp; i++) for (int j = i + 1; j < n && !imp; j++) {
                    int t = o[i]; o[i] = o[j]; o[j] = t;
                    double cc = f.of(o);
                    if (cc < c - 1e-9) { c = cc; imp = true; } else { t = o[i]; o[i] = o[j]; o[j] = t; }
                }
            }
            if (c < bc - 1e-9) { bc = c; best = o.clone(); }
        }
        return best;
    }

    /** Medio tono arriba o abajo (como mucho, y solo a las que van al ritmo común) donde dos tonos seguidos chocan. */
    static void shifts(List<Song> order) {
        int n = order.size();
        double[][] D = new double[n][3]; int[][] from = new int[n][3];
        for (int i = 0; i < n; i++) {
            Song s = order.get(i);
            for (int st = 0; st < 3; st++) {
                int sh = st - 1;
                if (sh != 0 && !(s.fit && s.key >= 0)) { D[i][st] = Double.POSITIVE_INFINITY; continue; }
                double own = Math.abs(sh) * 0.3;
                if (i == 0) { D[i][st] = own; continue; }
                Song a = order.get(i - 1);
                double bc = Double.POSITIVE_INFINITY; int bf = 1;
                for (int ps = 0; ps < 3; ps++) {
                    if (D[i - 1][ps] == Double.POSITIVE_INFINITY) continue;
                    double pc = (1 - keyCompat(shiftKey(a.key, ps - 1), shiftKey(s.key, sh))) * (a.fit && s.fit ? 1 : 0.3);
                    double c = D[i - 1][ps] + pc;
                    if (c < bc - 1e-9) { bc = c; bf = ps; }
                }
                D[i][st] = bc + own; from[i][st] = bf;
            }
        }
        int st = 1; for (int k = 0; k < 3; k++) if (D[n - 1][k] < D[n - 1][st] - 1e-9) st = k;
        for (int i = n - 1; i >= 0; i--) {
            Song s = order.get(i);
            s.shift = st - 1; s.keyOut = shiftKey(s.key, s.shift);
            st = from[i][st];
        }
    }

    /**
     * Su trozo: que dure más o menos target compases (de 0,7 a 1,35 veces), fuerte y de golpe al entrar, empezando donde
     * empiezan sus frases, con sitio delante para entrar (hasta maxPre compases) y acabando donde acaba una parte.
     */
    static void pick(Song s, int target, boolean last, int maxPre) { pick(s, target, last, maxPre, null); }
    /** 8.2 beta 1 · usados: los trozos {desde, compases} que ya han sonado de ella (por secciones): mejor otra parte. */
    static void pick(Song s, int target, boolean last, int maxPre, List<int[]> usados) {
        int nb = s.bars(); float[] E = s.barE;
        int tail = last ? 2 : 1;
        // 8.0 fase 3 · sus partes: mejor empezar donde empieza una (sobre todo el estribillo o el drop) y acabar donde acaba
        int[] sb = s.secBars(); int ns = sb.length;
        int[] startK = new int[nb + 1]; Arrays.fill(startK, -1);
        boolean[] secEnd = new boolean[nb + 1]; secEnd[nb] = true;
        for (int j = 0; j < ns; j++) if (sb[j] <= nb) { startK[sb[j]] = s.secK[j]; secEnd[sb[j]] = j > 0; }
        int[] kindAt = new int[Math.max(1, nb)]; Arrays.fill(kindAt, -1);
        for (int j = 0; j < ns; j++) for (int k = Math.max(0, sb[j]); k < Math.min(nb, j + 1 < ns ? sb[j + 1] : nb); k++) kindAt[k] = s.secK[j];
        boolean parts = ns >= 2;
        int lo = Math.max(4, (int) Math.floor(target * 0.7 / 4) * 4), hi = Math.max(lo, (int) Math.ceil(target * 1.35 / 4) * 4);
        double best = -1e9; int bb = -1, bL = 0;
        // (8.0 fase 3 · más corto, hasta la mitad de lo pedido, solo si así acaba justo donde acaba una de sus partes)
        int lo2 = parts ? Math.max(4, (int) Math.floor(target * 0.5 / 4) * 4) : lo;
        for (int L = Math.min(lo, lo2); L <= hi; L += 4) {
            for (int b = 0; b + L + tail <= nb; b++) {
                if (L < lo && !secEnd[b + L]) continue;
                double m = 0; for (int k = b; k < b + L; k++) m += E[k];
                m /= L;
                double before;
                if (b >= 4) { before = 0; for (int k = b - 4; k < b; k++) before += E[k]; before /= 4; }
                else if (b > 0) { before = 0; for (int k = 0; k < b; k++) before += E[k]; before /= b; }
                else before = m - 3;
                double after = (E[b] + E[Math.min(nb - 1, b + 1)]) / 2;
                double jump = Math.max(0, Math.min(10, after - before));
                int ph = ((b - s.phase8) % 8 + 8) % 8;
                double phr = ph == 0 ? 2 : ph == 4 ? 0.8 : 0;
                // (lo que más pesa: que lo primero, el subidón, sea fuerte; luego, que todo el trozo lo sea)
                int h = Math.min(8, L); double first = 0; for (int k = b; k < b + h; k++) first += E[k];
                first /= h;
                // (y que acabe donde acaba una parte: la energía baja justo después, y en el final de una frase)
                int e = b + L;
                double endIn = (E[e - 1] + E[Math.max(b, e - 2)]) / 2, endOut = e < nb ? (E[e] + E[Math.min(nb - 1, e + 1)]) / 2 : endIn - 4;
                double end = 0.25 * Math.max(-6, Math.min(8, endIn - endOut)) + (((e - s.phase8) % 8 + 8) % 8 == 0 ? 0.6 : 0);
                double part = 0;
                if (parts) {
                    int k0 = startK[b];
                    part += k0 == Frases.DROP ? 1.8 : k0 == Frases.ESTRIBILLO ? 1.6 : k0 >= 0 && k0 != Frases.FINAL ? 0.5 : -0.3;
                    if (secEnd[e]) { part += 0.9; if (Frases.fuerte(kindAt[e - 1])) part += 0.3; }
                }
                double sc = 0.6 * first + 0.4 * m + 0.3 * jump + phr + end + part - 0.35 * Math.abs(L - target) / 4.0
                    - (b < 8 ? (8 - b) * 0.35 : 0) - (b > nb * 0.75 ? 2 : 0);
                if (usados != null) for (int[] u : usados) { int ov = Math.min(b + L, u[0] + u[1]) - Math.max(b, u[0]); if (ov > 0) sc -= 5.0 * ov / L; if (b == u[0]) sc -= 3; }
                if (sc > best) { best = sc; bb = b; bL = L; }
            }
        }
        if (bb >= 0) { s.body = bb; s.len = bL; s.pre = Math.min(maxPre, bb); return; }
        // (una canción corta: lo más largo que quepa, desde lo más fuerte)
        for (int L = Math.min(lo, nb - tail) / 4 * 4; L >= 4; L -= 4) {
            double b2 = -1e9; int bb2 = -1;
            for (int b = 0; b + L + tail <= nb; b++) { double m = 0; for (int k = b; k < b + L; k++) m += E[k]; m /= L; int ph = ((b - s.phase8) % 8 + 8) % 8; double sc = m + (ph == 0 ? 2 : 0) - (b < 2 ? 1 : 0); if (sc > b2) { b2 = sc; bb2 = b; } }
            if (bb2 >= 0) { s.body = bb2; s.len = L; s.pre = Math.min(maxPre, bb2); return; }
        }
        s.body = 0; s.len = Math.max(1, nb - tail); s.pre = 0;
    }

    // ======================================================================================== 3 · la voz de DJ
    /** Un trozo de voz ya con su efecto (estéreo a 44,1 kHz) y dónde va la voz sin eco (para bajar la música). */
    public static final class Clip {
        final float[] st; final int frames, dryEnd;
        Clip(float[] st, int frames, int dryEnd) { this.st = st; this.frames = frames; this.dryEnd = dryEnd; }
    }

    /** Recorta el silencio de los lados (deja 10 ms). */
    static float[] trim(float[] x, int rate) {
        float pk = 0; for (float v : x) pk = Math.max(pk, Math.abs(v));
        if (pk <= 0) return x;
        float th = pk * 0.03f;
        int a = 0, b = x.length - 1;
        while (a < b && Math.abs(x[a]) < th) a++;
        while (b > a && Math.abs(x[b]) < th) b--;
        int pad = rate / 100;
        a = Math.max(0, a - pad); b = Math.min(x.length - 1, b + pad);
        return Arrays.copyOfRange(x, a, b + 1);
    }

    /** El principio de una palabra (para el «DJ… DJ…»): la parte que se pide, con un final suave. */
    static float[] head(float[] x, double frac, int rate) {
        int n = Math.max(rate / 20, (int) (x.length * frac));
        float[] o = Arrays.copyOf(x, Math.min(n, x.length));
        int f = Math.min(o.length, rate / 60);
        for (int i = 0; i < f; i++) o[o.length - 1 - i] *= i / (float) f;
        return o;
    }

    /**
     * 8.2 beta 1 · La voz de Nova en el remix, limpia: la cadena de NOVA Voice Studio con el estilo que toca (DJ para lo
     * que grita, Radio para los nombres y la despedida, o el que hayas elegido), sin bajarle el tono ni doblarla ni
     * saturarla de más (lo que la hacía sonar rara), con su eco al compás. Sin eco (echoOn false): seca, sin eco ni sala
     * (el «Diyéi… Diyéi…»). Estéreo a 44,1 kHz, todas las frases al mismo nivel; dryEnd: donde acaba la voz sin su cola.
     */
    static Clip voiceFx(float[] mono, int rate, double beatSec, NovaVozStudio.Estilo e, boolean echoOn) {
        float[] v = trim(mono, rate);
        NovaVozStudio.Estilo x = (e == null ? NovaVozStudio.DJ : e).copia();
        if (!echoOn) { x.eco = 0; x.salaMix = 0; }
        x.nivel = VOZ_NIVEL;
        double b = beatSec > 0 ? beatSec : 0.5;
        double cola = x.natural() ? 0.05 : x.eco > 0 ? Math.min(2.6, 6 * x.ecoGolpes * b) + 0.3
            : x.salaMix > 0 ? (x.sala.equals("reverb_sala") ? 1.4 : 0.6) : 0.08;
        float[] st = NovaVozStudio.cadena(v, rate, x, b, cola);
        int frames = st.length / 2;
        if (x.natural()) {   // (sin cadena: solo a su nivel, como las demás)
            double r = NovaVozStudio.rmsActivo(st, frames);
            if (r > 0) { float g = (float) (Math.pow(10, VOZ_NIVEL / 20) / r); for (int i = 0; i < st.length; i++) st[i] *= g; }
            NovaVozStudio.limita(st, frames, -1.0);
        }
        int dry = (int) Math.min(frames, Math.round(v.length * (double) SR / rate));
        return new Clip(st, frames, dry);
    }
    /** La voz de Nova en el remix con el estilo DJ (8.2 beta 1: ya sin el efecto de antes, que la bajaba de tono y la doblaba). */
    static Clip voiceFx(float[] mono, int rate, double beatSec, boolean echoOn) { return voiceFx(mono, rate, beatSec, NovaVozStudio.DJ, echoOn); }
    /** 8.2 beta 1 · Lo fuerte que va la voz de Nova en el remix (dB RMS, sin sus pausas), antes de bajar la música. */
    static final double VOZ_NIVEL = -15.5;

    static float[] resample(float[] st, int frames, int from, int to) {
        NovaAudioEngine.Resampler rs = new NovaAudioEngine.Resampler(from, to);
        float[] out = new float[(int) ((long) frames * to / from + 64) * 2];
        int on = 0;
        for (int off = 0; off < frames; off += 4096) {
            int c = Math.min(4096, frames - off);
            float[] o = rs.process(Arrays.copyOfRange(st, off * 2, (off + c) * 2), c); int k = rs.outFrames();
            if ((on + k) * 2 > out.length) out = Arrays.copyOf(out, (on + k) * 2 + 1024);
            System.arraycopy(o, 0, out, on * 2, k * 2); on += k;
        }
        // (lo que queda dentro del filtro)
        float[] o = rs.process(new float[64 * 2], 64); int k = Math.min(rs.outFrames(), 16);
        if ((on + k) * 2 > out.length) out = Arrays.copyOf(out, (on + k) * 2);
        System.arraycopy(o, 0, out, on * 2, k * 2); on += k;
        return Arrays.copyOf(out, on * 2);
    }

    // ======================================================================================== 4 · la mezcla
    /** Una curva en el tiempo (segundos): de un punto a otro en línea recta (las frecuencias, en escala de notas). */
    static final class Lane {
        double[] t = new double[8], v = new double[8]; int n; final boolean log;
        Lane(double v0, boolean log) { this.log = log; n = 1; t[0] = -1e9; v[0] = log ? Math.log(v0) : v0; }
        Lane add(double time, double val) {
            if (n == t.length) { t = Arrays.copyOf(t, n * 2); v = Arrays.copyOf(v, n * 2); }
            int i = n; while (i > 0 && t[i - 1] > time) { t[i] = t[i - 1]; v[i] = v[i - 1]; i--; }
            t[i] = time; v[i] = log ? Math.log(val) : val; n++;
            return this;
        }
        /** De a hasta b, de va a vb (antes de a, lo que hubiera). */
        Lane ramp(double a, double b, double va, double vb) { add(a, va); add(Math.max(a + 1e-4, b), vb); return this; }
        double at(double time) {
            int lo = 0, hi = n - 1;
            if (time >= t[hi]) return out(v[hi]);
            while (hi - lo > 1) { int m = (lo + hi) >>> 1; if (t[m] <= time) lo = m; else hi = m; }
            double u = (time - t[lo]) / Math.max(1e-9, t[hi] - t[lo]);
            return out(v[lo] + (v[hi] - v[lo]) * u);
        }
        private double out(double x) { return log ? Math.exp(x) : x; }
    }

    /** Una canción sonando en el remix: la lee, la pone al ritmo común golpe a golpe y le aplica sus filtros, eco y bucle. */
    static final class Deck {
        final Song s; final double T;
        double outStart, outEnd, aliveEnd, beatSec;
        int kStart;
        double[] ib;              // los golpes de la canción desde donde entra
        final Lane gain = new Lane(1, false), hp = new Lane(14, true), lp = new Lane(20000, true), echo = new Lane(0, false);
        // 7.0 beta 3 · voces separadas: el volumen de su música (ins) y el de su voz (vox), de 0 a 1. Donde son distintos
        // (los tramos «sep») se separa la voz; donde son iguales, la canción tal cual, a ese volumen.
        final Lane ins = new Lane(1, false), vox = new Lane(1, false);
        // 8.0 fase 6 · las 4 pistas: la batería, el bajo y el resto, cada una por su volumen (de 0 a 1) sobre el de su
        // música (ins); y el volumen de cada pista que hayas puesto a la canción ({voz, batería, bajo, resto}; null: entera)
        final Lane bat = new Lane(1, false), baj = new Lane(1, false), rst = new Lane(1, false);
        // 8.2 beta 2 · la banda de Nova: donde toca, la batería y el bajo de la canción se van: con las 4 pistas, de verdad
        // (bBat y bBaj, sobre los de arriba); sin ellas —o si no se pueden separar—, sus graves (bhp: un filtro de graves
        // que se suma al de los pasos)
        final Lane bBat = new Lane(1, false), bBaj = new Lane(1, false), bhp = new Lane(14, true);
        boolean graves = true;
        float[] lv;
        boolean noVox;                         // la canción sin voz (de la Cabina)
        Separator sp;                          // (lo pone el Renderer; null: sin separar)
        long[] sepA = new long[0], sepB = new long[0]; int[] sepM = new int[0];   // (y qué pistas hacen falta en cada tramo)
        float[] voc, drm, bas, sepIn, hist; long vocA = -1, vocB = -1;
        int sepRuns; long sepMs; boolean sepFail, blkOk;
        double rollA = -1; int rollBars; boolean brake;   // (brake: en vez del bucle, un frenazo de disco en un golpe)
        float[] cap; int capLen;
        final double pf;          // el tono: 2^(medio tono/12) (1 si no se cambia)
        // la lectura
        NovaAudioEngine.Decoder dec; NovaAudioEngine.Resampler rs; NovaAudioEngine.Stretch st;
        int ch = 2; float[] dbuf = new float[0], sbuf = new float[0];
        float[] fifo = new float[SR * 2]; int fh, fl;
        long produced; double used, inStart; boolean eof, opened, closed;
        // filtros (dos de cada, más pendiente: como el filtro de una mesa de DJ)
        final NovaAudioEngine.Biquad h1 = new NovaAudioEngine.Biquad(), h2 = new NovaAudioEngine.Biquad(), l1 = new NovaAudioEngine.Biquad(), l2 = new NovaAudioEngine.Biquad();
        // eco de un lado a otro
        float[] el, er; int ep; double eLp, eRp;
        // 8.0 · su cadena de efectos (null: sin efectos) y lo que suena su cola después de acabar
        NovaFx.Cadena fx; double cola; float[] own = new float[0];

        Deck(Song s, double T) { this.s = s; this.T = T; beatSec = s.fit ? 60 / (s.tc > 0 ? s.tc : T) : 60 / s.bpm; pf = s.fit && s.shift != 0 ? Math.pow(2, s.shift / 12.0) : 1; }

        void setStart(int kStart, double outStart) {
            this.kStart = kStart; this.outStart = outStart;
            int b0 = s.down + 4 * kStart;
            int n = Math.max(2, s.beats.length - b0);
            ib = new double[n];
            for (int j = 0; j < n; j++) ib[j] = b0 + j < s.beats.length ? s.beats[b0 + j] : s.beats[s.beats.length - 1] + (b0 + j - s.beats.length + 1) * (60 / s.bpm);
            inStart = Math.max(0, inAt(outStart));
            int d = Math.max(SR / 20, (int) Math.round(0.75 * beatSec * SR));
            el = new float[d]; er = new float[d];
        }

        // 8.4 beta 2 · rampas de ritmo (en una mezcla de DJ, de una canción a otra con otro ritmo): en cada una, del golpe
        // rj0 al rj1 (contados desde donde entra) cada golpe pasa de durar rb0 a rb1 s, poco a poco; entre ellas, lo que dejó
        // la anterior. Sin ninguna, todos duran beatSec. (Van en orden: la de su entrada y la de su salida)
        double[] rj0 = new double[0], rj1 = new double[0], rb0 = new double[0], rb1 = new double[0];
        void rampa(double jA, double jB, double bs0, double bs1) {
            int n = rj0.length;
            jA = Math.max(n > 0 ? rj1[n - 1] : 0, jA); jB = Math.max(jA + 1, jB);
            rj0 = Arrays.copyOf(rj0, n + 1); rj1 = Arrays.copyOf(rj1, n + 1); rb0 = Arrays.copyOf(rb0, n + 1); rb1 = Arrays.copyOf(rb1, n + 1);
            rj0[n] = jA; rj1[n] = jB; rb0[n] = bs0; rb1[n] = bs1;
        }
        /** Lo que dura un golpe antes de todo (el primero). */
        double bs0() { return rj0.length > 0 ? rb0[0] : beatSec; }
        /** Cuándo cae (s desde outStart) el golpe j (con decimales) contado desde donde entra. */
        double tBeat(double j) {
            double t = 0, pos = 0, cur = bs0();
            for (int k = 0; k < rj0.length; k++) {
                if (j <= rj0[k]) return t + (j - pos) * cur;
                t += (rj0[k] - pos) * cur;
                double L = rj1[k] - rj0[k], u = Math.min(j, rj1[k]) - rj0[k];
                t += u * rb0[k] + (rb1[k] - rb0[k]) * u * u / (2 * L);
                if (j <= rj1[k]) return t;
                pos = rj1[k]; cur = rb1[k];
            }
            return t + (j - pos) * cur;
        }
        /** El golpe (con decimales) que suena dt s después de outStart. */
        double jAt(double dt) {
            double t = 0, pos = 0, cur = bs0();
            for (int k = 0; k < rj0.length; k++) {
                double tA = t + (rj0[k] - pos) * cur;
                if (dt <= tA) return pos + (dt - t) / cur;
                double L = rj1[k] - rj0[k], tB = tA + L * (rb0[k] + rb1[k]) / 2;
                if (dt <= tB) {
                    // (rb0·u + (rb1-rb0)·u²/(2L) = dt - tA)
                    double qa = (rb1[k] - rb0[k]) / (2 * L), qb = rb0[k], qc = -(dt - tA);
                    double u = Math.abs(qa) < 1e-12 ? -qc / qb : (-qb + Math.sqrt(Math.max(0, qb * qb - 4 * qa * qc))) / (2 * qa);
                    return rj0[k] + u;
                }
                t = tB; pos = rj1[k]; cur = rb1[k];
            }
            return pos + (dt - t) / cur;
        }
        /** Dónde está la canción (s) cuando el remix va por tOut (s). */
        double inAt(double tOut) {
            if (!s.fit) return ib[0] + (tOut - outStart);
            double j = jAt(tOut - outStart);
            int n = ib.length;
            if (j < 0) return ib[0] + j * (ib[1] - ib[0]);
            int k = (int) Math.floor(j);
            if (k + 1 < n) return ib[k] + (j - k) * (ib[k + 1] - ib[k]);
            return ib[n - 1] + (j - (n - 1)) * (ib[n - 1] - ib[n - 2]);
        }
        /** 8.0 · Igual, con decimales (para las curvas de los efectos, en compases). */
        double outBarF(double k) {
            int k0 = (int) Math.floor(k); double f = k - k0;
            if (k0 < 0) return outBar(0) + k * 4 * beatSec;
            double a = outBar(k0);
            return f == 0 ? a : a + (outBar(k0 + 1) - a) * f;
        }
        /** Dónde cae en el remix (s) el compás k de la canción. */
        double outBar(int k) {
            if (s.fit) return outStart + (k >= kStart ? tBeat(4.0 * (k - kStart)) : 4.0 * (k - kStart) * bs0());
            double t = k < s.barT.length ? s.barT[k] : s.barT[s.barT.length - 1] + (k - s.barT.length + 1) * 4 * 60 / s.bpm;
            return outStart + (t - ib[0]);
        }

        void open(NovaAudioEngine.DecoderFactory fac) throws Exception {
            opened = true;
            dec = fac.open(s.src);
            ch = Math.max(1, dec.channels());
            // (con medio tono arriba, se lee como si fuera más rápida —y aguda— y el ritmo lo devuelve a su sitio)
            rs = new NovaAudioEngine.Resampler((int) Math.round(dec.sampleRate() * pf), SR);
            st = new NovaAudioEngine.Stretch(SR);
            dec.seekUs((long) (inStart * 1e6));
            dbuf = new float[2048 * ch]; sbuf = new float[2048 * 2];
        }

        void close() { closed = true; if (dec != null) try { dec.close(); } catch (Throwable ignored) { } dec = null; fifo = new float[0]; voc = drm = bas = null; sepIn = null; hist = null; }

        /** 7.0 beta 3 · Que de a a b (s del remix) su voz vaya aparte (se juntan los tramos que se tocan). */
        void sep(double a, double b) { sep(a, b, P_VOZ); }
        /** 8.0 fase 6 · Que de a a b se separen esas pistas (P_VOZ, P_BAT, P_BAJ; se juntan los tramos de las mismas que se tocan). */
        void sep(double a, double b, int m) {
            long A = Math.round(a * SR), B = Math.round(b * SR);
            if (B <= A || m == 0) return;
            int n = sepA.length;
            for (int k = 0; k < n; k++) if (sepM[k] == m && A <= sepB[k] && sepA[k] <= B) { sepA[k] = Math.min(sepA[k], A); sepB[k] = Math.max(sepB[k], B); return; }
            sepA = Arrays.copyOf(sepA, n + 1); sepB = Arrays.copyOf(sepB, n + 1); sepM = Arrays.copyOf(sepM, n + 1); sepA[n] = A; sepB[n] = B; sepM[n] = m;
        }
        boolean inSep(long t) { for (int k = 0; k < sepA.length; k++) if (t >= sepA[k] && t < sepB[k]) return true; return false; }
        /** Las pistas que hacen falta de a a b (tramas). */
        int sepNeed(long a, long b) { int m = 0; for (int k = 0; k < sepA.length; k++) if (a < sepB[k] && sepA[k] < b) m |= sepM[k]; return m; }
        /** Lo que necesita separar (P_VOZ, P_BAT, P_BAJ). */
        int sepMask() { int m = 0; for (int v : sepM) m |= v; return m; }
        /** Los segundos de su sonido que hay que separar (sin contar dos veces lo que pide dos cosas). */
        double sepSecs() {
            long[][] r = new long[sepA.length][]; for (int k = 0; k < r.length; k++) r[k] = new long[] { sepA[k], sepB[k] };
            Arrays.sort(r, (x, y) -> Long.compare(x[0], y[0]));
            double s = 0; long end = Long.MIN_VALUE;
            for (long[] x : r) { long a = Math.max(x[0], end); if (x[1] > a) { s += (x[1] - a) / (double) SR; end = x[1]; } }
            return s;
        }
        /** 8.0 fase 6 · Lo mismo, pista a pista: los segundos de voz, de batería y de bajo que hay que separar. */
        double sepSecs(int m) {
            long[][] r = new long[sepA.length][]; int n = 0;
            for (int k = 0; k < sepA.length; k++) if ((sepM[k] & m) != 0) r[n++] = new long[] { sepA[k], sepB[k] };
            r = Arrays.copyOf(r, n); Arrays.sort(r, (x, y) -> Long.compare(x[0], y[0]));
            double s = 0; long end = Long.MIN_VALUE;
            for (long[] x : r) { long a = Math.max(x[0], end); if (x[1] > a) { s += (x[1] - a) / (double) SR; end = x[1]; } }
            return s;
        }

        /** Separa la voz de [t, t + block) (tramas del remix): con lo ya leído (a la izquierda) y lo que viene (a la derecha). */
        private void sepBlock(long t) throws Exception {
            final int C = sp.ctx(), G = sp.block();
            if (sepIn == null) sepIn = new float[(G + 2 * C) * 2];
            Arrays.fill(sepIn, 0f);
            final long tA = Math.round(outStart * SR);
            if (hist != null) for (int k = 0; k < C; k++) {
                long tt = t - C + k;
                if (tt < tA || tt < 0) continue;
                int h = (int) (tt % C);
                sepIn[2 * k] = hist[2 * h]; sepIn[2 * k + 1] = hist[2 * h + 1];
            }
            fill(G + C);
            int m = Math.min(G + C, fl);
            System.arraycopy(fifo, fh * 2, sepIn, C * 2, m * 2);
            long t0 = System.nanoTime();
            if (sp instanceof Stems) {
                // (8.0 fase 6 · solo las pistas que hacen falta en esta tanda)
                Stems st4 = (Stems) sp;
                int need = sepNeed(t, t + G) & st4.puede();
                float[][] o = st4.stems(sepIn, need);
                voc = o[0]; drm = o[1]; bas = o[2];
            } else { voc = sp.vocals(sepIn); drm = bas = null; }
            // (si falta alguna de las que hacen falta, esta tanda va sin separar)
            int need = sepNeed(t, t + G), got = (voc != null ? P_VOZ : 0) | (drm != null ? P_BAT : 0) | (bas != null ? P_BAJ : 0);
            blkOk = (need & ~got) == 0;
            sepMs += (System.nanoTime() - t0) / 1_000_000; sepRuns++;
            vocA = t; vocB = t + G;
        }

        private void push(float[] o, int k) {
            if (k <= 0) return;
            if (fh > 0 && (fh + fl + k) * 2 > fifo.length) { System.arraycopy(fifo, fh * 2, fifo, 0, fl * 2); fh = 0; }
            if ((fh + fl + k) * 2 > fifo.length) fifo = Arrays.copyOf(fifo, Math.max((fh + fl + k) * 2, fifo.length * 2));
            System.arraycopy(o, 0, fifo, (fh + fl) * 2, k * 2); fl += k;
        }

        /** Que haya al menos need tramas leídas (al ritmo común). */
        void fill(int need) throws Exception {
            int zero = 0;
            while (fl < need && !eof && dec != null) {
                if (s.fit) {
                    final double look = 2048;
                    double want = (inAt(outStart + (produced + look) / SR) - inStart) * SR / pf;
                    st.setTempo((want - used) / look);
                }
                int got = dec.read(dbuf, 2048);
                if (got < 0) { float[] o = st.flush(); push(o, st.outFrames()); eof = true; break; }
                if (got == 0) { if (++zero > 400) { eof = true; break; } continue; }
                zero = 0;
                if (ch == 2) System.arraycopy(dbuf, 0, sbuf, 0, got * 2);
                else for (int i = 0; i < got; i++) { float l = dbuf[i * ch], r = ch >= 2 ? dbuf[i * ch + 1] : l; sbuf[2 * i] = l; sbuf[2 * i + 1] = r; }
                float[] r = rs.process(sbuf, got); int rn = rs.outFrames();
                float[] o = st.process(r, rn); int on = st.outFrames();
                used += on * st.tempo(); produced += on;
                push(o, on);
            }
        }

        private int setF = -1;
        /** Suma lo suyo de [t0, t0+n) (tramas del remix) a mix. */
        void render(float[] mix0, long t0, int n) throws Exception {
            final long tA = Math.round(outStart * SR), tB = Math.round(outEnd * SR), tZ = Math.round(aliveEnd * SR), tC = tZ + Math.round(cola * SR);
            if (t0 + n <= tA || t0 >= tC || closed) return;
            // (8.0 · con efectos, lo suyo va a su propio trozo, pasa por su cadena y luego se suma)
            float[] mix = mix0;
            if (fx != null) { if (own.length < 2 * n) own = new float[2 * n]; Arrays.fill(own, 0, 2 * n, 0f); mix = own; }
            final double B = beatSec * SR;
            final int capN = (int) Math.round(B);
            final long rA = rollA >= 0 ? Math.round(rollA * SR) : Long.MAX_VALUE / 4;   // (sin bucle: nunca; /4 para que rA + capN no dé la vuelta)
            // cuántas tramas de la canción hacen falta en este trozo
            int need = 0;
            for (long t = Math.max(t0, tA); t < Math.min(t0 + n, tB); t++) if (t < rA + capN) need++;
            if (need > 0) fill(need);
            for (int i = 0; i < n; i += 32) {
                int m = Math.min(32, n - i);
                long tf = t0 + i;
                if (tf + m <= tA || tf >= tZ) continue;
                double ts = tf / (double) SR;
                double g0 = gain.at(ts) * s.gain, g1 = gain.at((tf + m) / (double) SR) * s.gain;
                final double te = (tf + m) / (double) SR;
                double i0 = ins.at(ts), i1 = ins.at(te);
                // (8.0 fase 6 · cada pista con lo suyo: la voz, la batería, el bajo y el resto, y el volumen que les hayas puesto)
                final double L0 = lv != null ? lv[0] : 1, L1 = lv != null ? lv[1] : 1, L2 = lv != null ? lv[2] : 1, L3 = lv != null ? lv[3] : 1;
                double v0 = noVox ? 0 : vox.at(ts) * L0, v1 = noVox ? 0 : vox.at(te) * L0;
                double r0 = i0 * rst.at(ts) * L3, r1 = i1 * rst.at(te) * L3;
                double d0 = i0 * bat.at(ts) * bBat.at(ts) * L1, d1 = i1 * bat.at(te) * bBat.at(te) * L1;
                double b0 = i0 * baj.at(ts) * bBaj.at(ts) * L2, b1 = i1 * baj.at(te) * bBaj.at(te) * L2;
                double fh1 = hp.at(ts), fl1 = lp.at(ts);
                if (graves || sepFail || sp == null) fh1 = Math.max(fh1, bhp.at(ts));
                h1.set(NovaAudioEngine.Biquad.HIGHPASS, fh1, 0.8, 0, SR); h2.set(NovaAudioEngine.Biquad.HIGHPASS, fh1, 0.8, 0, SR);
                l1.set(NovaAudioEngine.Biquad.LOWPASS, fl1, 0.8, 0, SR); l2.set(NovaAudioEngine.Biquad.LOWPASS, fl1, 0.8, 0, SR);
                double send = echo.at(ts);
                final double fb = 0.5, cE = 1 - Math.exp(-2 * Math.PI * 3800 / SR);
                for (int k = 0; k < m; k++) {
                    long t = tf + k;
                    if (t < tA || t >= tZ) continue;
                    float l = 0, r = 0;
                    if (t < tB) {
                        if (t < rA + capN) {
                            // (7.0 beta 3 · donde la voz va aparte, se separa antes de leer: hace falta lo que viene)
                            boolean inS = sepA.length > 0 && inSep(t), sepHere = sp != null && !sepFail && inS;
                            if (sepHere && (t < vocA || t >= vocB)) {
                                try { sepBlock(t); } catch (Throwable e) { sepFail = true; voc = null; vocA = vocB = -1; }
                            }
                            if (fl > 0) { l = fifo[fh * 2]; r = fifo[fh * 2 + 1]; fh++; fl--; }
                            if (sp != null && sepA.length > 0) {
                                final int C = sp.ctx();
                                if (hist == null) hist = new float[C * 2];
                                int h = (int) (t % C); hist[2 * h] = l; hist[2 * h + 1] = r;
                            }
                            double u = k / (double) m, iv = i0 + (i1 - i0) * u, vv = v0 + (v1 - v0) * u, rr = r0 + (r1 - r0) * u;
                            if (sepHere && blkOk && t >= vocA && t < vocB) {
                                // (lo que no se ha separado va como el resto: la canción menos las pistas que van aparte)
                                int j = (int) (t - vocA);
                                double xl = rr * l, xr = rr * r;
                                if (voc != null) { xl += (vv - rr) * voc[2 * j]; xr += (vv - rr) * voc[2 * j + 1]; }
                                if (drm != null) { double dd = d0 + (d1 - d0) * u - rr; xl += dd * drm[2 * j]; xr += dd * drm[2 * j + 1]; }
                                if (bas != null) { double bb = b0 + (b1 - b0) * u - rr; xl += bb * bas[2 * j]; xr += bb * bas[2 * j + 1]; }
                                l = (float) xl; r = (float) xr;
                            } else {
                                // (donde había que separar y no se ha podido —sin separador o si falló—: la canción entera al
                                // volumen de su música; donde no hace falta, al de todas sus pistas, que van igual)
                                double f = inS ? iv : rr;
                                if (f != 1) { l = (float) (l * f); r = (float) (r * f); }
                            }
                            if (t >= rA) { int c = (int) (t - rA); if (cap == null) cap = new float[capN * 2 + 2]; if (c < capN) { cap[2 * c] = l; cap[2 * c + 1] = r; capLen = c + 1; } }
                        }
                        if (t >= rA) { float[] lr = brake ? brake(t - rA, B) : roll(t - rA, B); if (lr != null) { l = lr[0]; r = lr[1]; } }
                        double g = g0 + (g1 - g0) * k / m;
                        l = (float) (l * g); r = (float) (r * g);
                    }
                    // filtros (siempre puestos: así no chasca nada al moverlos)
                    l = l1.l(l2.l(h1.l(h2.l(l)))); r = l1.r(l2.r(h1.r(h2.r(r))));
                    // eco de un lado a otro
                    float eL = el[ep], eR = er[ep];
                    eLp += cE * (eR - eLp); eRp += cE * (eL - eRp);
                    el[ep] = (float) (l * send + eLp * fb);
                    er[ep] = (float) (r * send + eRp * fb);
                    ep = (ep + 1) % el.length;
                    mix[2 * (int) (t - t0)] += l + eL * 0.85f;
                    mix[2 * (int) (t - t0) + 1] += r + eR * 0.85f;
                }
            }
            if (fx != null) { fx.run(own, 0, n, t0); for (int i = 0; i < 2 * n; i++) mix0[i] += own[i]; }
            if (t0 + n >= tC) close();
        }

        private final float[] rl = new float[2];
        /** El bucle que se acelera: 1 golpe, medio, un cuarto, un octavo y un respiro antes de que entre la siguiente. */
        private float[] roll(long rel, double B) {
            double rb = rel / B, R = rollBars * 4.0;
            double u = rb / R;   // de 0 a 1 en todo el bucle
            double L;
            if (u < 0.5) L = 1; else if (u < 0.75) L = 0.5; else if (u < 0.875) L = 0.25; else if (u < 0.96875) L = 0.125; else return zero();
            double segA = u < 0.5 ? 0 : u < 0.75 ? 0.5 : u < 0.875 ? 0.75 : 0.875;
            long Lf = Math.max(32, Math.round(L * B));
            long pos = (rel - Math.round(segA * R * B)) % Lf;
            if (cap == null || pos >= capLen) return null;
            float w = (float) Math.min(1, Math.min(pos / 48.0, (Lf - pos) / 48.0));
            rl[0] = cap[2 * (int) pos] * w; rl[1] = cap[2 * (int) pos + 1] * w;
            return rl;
        }
        private float[] zero() { rl[0] = 0; rl[1] = 0; return rl; }
        /** El frenazo: el último golpe, cada vez más despacio (y más grave), hasta pararse. */
        private float[] brake(long rel, double B) {
            double u = rel / B;
            if (u >= 1) return zero();
            double pos = B * (u - u * u / 2);
            int i0 = (int) pos; double fr = pos - i0;
            if (cap == null || i0 + 1 >= capLen) return null;
            float w = (float) (Math.sqrt(1 - u) * Math.min(1, (B - rel) / 64.0));
            rl[0] = (float) (cap[2 * i0] * (1 - fr) + cap[2 * i0 + 2] * fr) * w;
            rl[1] = (float) (cap[2 * i0 + 1] * (1 - fr) + cap[2 * i0 + 3] * fr) * w;
            return rl;
        }
    }

    static final class Voice {
        final long at; final Clip c; final float g;
        /** 8.2 beta 1 · su grupo (las que se mueven juntas; -1: no se mueve) y cuántos golpes puede irse antes o después. */
        int u = -1, atras, alante;
        Voice(long at, Clip c, float g) { this.at = at; this.c = c; this.g = g; }
        Voice(long at, Clip c, float g, int u, int atras, int alante) { this(at, c, g); this.u = u; this.atras = atras; this.alante = alante; }
    }
    /** 8.0 fase 4 · Un sonido de Nova en el remix: cuándo empieza (trama) y su sonido (se hace al llegar y se suelta al acabar). */
    static final class Son {
        final NovaSynth.Sonido s; final long at; final double beat; final long seed; final boolean seco; float[] buf; boolean hecho;
        Son(NovaSynth.Sonido s, long at, double beat, long seed) { this.s = s; this.at = at; this.beat = beat; this.seed = seed; seco = s.t.equals("golpe") || s.t.equals("caida"); }
    }

    /** Las voces que necesita el remix (las pone quien llama, ya con su efecto, con voiceFx). */
    static final class Voices {
        Clip presenta, tag, dj, di, end; final List<Clip> drops = new ArrayList<>();
        Clip[] names;   // (opcional) el nombre de cada canción, en el orden del plan: se dice justo antes de que entre
        // (NOVA Voice Studio · fase B, opcionales: «NOVA» y «Remixed by NOVA» dichos con el estilo Signature, ya con su
        // cadena, estéreo a 44,1 kHz; el remix los pone sobre su sintonía, en el tono de la canción. El cierre va en lugar de end)
        Clip firma, cierre;
    }

    /** NOVA Voice Studio · fase B: la sintonía (o el cierre) de Nova con su voz encima, en el tono k y al ritmo de un golpe beat. */
    static Clip firma(String tipo, int k, double beat, Clip voz) {
        float[] st = NovaFirma.conVoz(NovaFirma.toca(tipo, k, beat, NovaFirma.SEMILLA), Arrays.copyOf(voz.st, Math.min(voz.st.length, voz.frames * 2)), NovaFirma.vozEn(tipo, beat), 5);
        return new Clip(st, st.length / 2, NovaFirma.cuerpo(st));
    }

    /** Hace el remix a trozos: read() da el sonido (estéreo a 44,1 kHz) hasta que devuelve -1. */
    public static final class Renderer {
        final Plan p; final NovaAudioEngine.DecoderFactory fac;
        final List<Deck> decks = new ArrayList<>();
        final List<Voice> voices = new ArrayList<>();
        final List<Son> son = new ArrayList<>();
        final long total;
        long pos;
        final NovaAudioEngine.Limiter lim = new NovaAudioEngine.Limiter(SR, -1f);
        int limOut;
        double duck = 1, glue = 0;
        final double dAtk = 1 - Math.exp(-1 / (0.03 * SR)), dRel = 1 - Math.exp(-1 / (0.35 * SR));
        final double gAtk = 1 - Math.exp(-1 / (0.012 * SR)), gRel = 1 - Math.exp(-1 / (0.2 * SR));
        float[] mix = new float[0], music = new float[0], vmix = new float[0];
        // (8.2 beta 1 · para Nova QC: la voz y la música mientras habla, y los silencios)
        double qV, qM, qE, qSil; int qN, qRun;
        final StringBuilder log = new StringBuilder();
        final double tailSec = 3.2;
        // 8.0 · la cadena del total, la revisión y cuándo manda cada canción (para medir cada tramo)
        NovaFx.Cadena fxT;
        final NovaFx.Medidor med = new NovaFx.Medidor();
        double[] manda = new double[0], acaba = new double[0];
        // 8.2 beta 2 · la banda de Nova: lo que bombea (bajo, acordes, melodía y textura) y su batería (aparte, sin bombeo),
        // dónde suena cada bombo y con qué fuerza, cuánto bombea su género y su volumen (0 en el golpe antes de un corte)
        float[] bmix = new float[0], dmix = new float[0];
        long[] kAt = new long[0]; float[] kV = new float[0]; int kp = -1;
        double bombeo;
        final Lane bGain = new Lane(1, false);
        /**
         * 8.2 beta 3 · Para las pruebas cortas de Nova QC: quien oye aparte las canciones (con los sonidos de Nova que van
         * con la música), lo que bombea de la banda y su batería, antes de juntarlos (null: nadie; sin banda, null las dos).
         */
        interface Oreja { void oye(long pos, float[] canciones, float[] banda, float[] bateria, int n); }
        Oreja oreja;

        Renderer(Plan p, NovaAudioEngine.DecoderFactory fac, Voices vz) {
            this.p = p; this.fac = fac;
            int n = p.order.size();
            double T = p.T;
            Deck prev = null;
            double drop0 = 0;
            final double[] anchor = new double[n];             // (cuándo manda ya cada canción: ahí acaba su nombre)
            for (int i = 0; i < n; i++) {
                Song s = p.order.get(i);
                Deck d = new Deck(s, T);
                if (i == 0) {
                    // (8.2 beta 2 · con la banda, antes entra ella sola: su intro de DJ, de p.introBanda compases)
                    final double off = p.banda ? p.introBanda * 4 * d.beatSec : 0;
                    d.setStart(s.body - s.pre, off);
                    drop0 = d.outBar(s.body);
                    if (s.pre > 0) {
                        // la entrada: el filtro se va abriendo hasta el estribillo (la subida y el golpe son sonidos de Nova)
                        d.lp.ramp(off, drop0, 420, 20000);
                        d.gain.ramp(off, off + Math.min(0.08, drop0 - off), 0, 0.9).add(drop0 - 0.01, 0.9).add(drop0, 1);
                    } else d.gain.ramp(off, off + 0.06, 0, 1);
                } else {
                    int tr = p.trans[i - 1], x = p.xBars[i - 1];
                    Song a = prev.s;
                    // 8.4 beta 2 · en una mezcla de DJ, un fundido entre dos ritmos distintos: durante el paso las dos van
                    // cambiando de ritmo juntas, de el de la que se va al de la nueva (antes de saber cuándo acaba la otra)
                    if (p.mezcla && tr == BLEND && prev.s.fit && s.fit && Math.abs(Math.log(prev.beatSec / d.beatSec)) > 0.004) {
                        double j1 = 4.0 * (a.body + a.len - prev.kStart);
                        prev.rampa(j1 - 4.0 * x, j1, prev.beatSec, d.beatSec);
                        d.rampa(0, 4.0 * x, prev.beatSec, d.beatSec);
                    }
                    double aEnd = prev.outBar(a.body + a.len);
                    if (tr == BLEND) {
                        d.setStart(s.body - x, prev.outBar(a.body + a.len - x));
                        double st = d.outStart, sw = prev.outBar(a.body + a.len - x / 2);
                        boolean pz = p.pistas && i - 1 < p.pt.length && p.pt[i - 1] == 1;
                        boolean quita = p.stems && i - 1 < p.vz.length && p.vz[i - 1] == 1;
                        // la que entra: sin graves y subiendo; a mitad, los graves cambian de una a otra
                        d.gain.add(st, 0); for (int k = 1; k <= 8; k++) { double u = k / 8.0; d.gain.add(st + (sw - st) * u, Math.sin(u * Math.PI / 2)); }
                        if (pz) {
                            // 8.0 fase 6 · por pistas: la que entra suena solo con su batería hasta la mitad; ahí entra su
                            // bajo y se va el de la otra (de verdad, no con un filtro), y luego lo demás y su voz. La que se
                            // va pierde su bajo a mitad y lo demás antes que su batería, que es lo último que se oye de ella
                            double r1 = sw + (aEnd - sw) * 0.5;
                            d.rst.add(st, 0).add(sw, 0).add(r1, 1);
                            d.vox.add(st, 0).add(sw, 0).add(r1, 1);
                            d.baj.add(st, 0).add(sw - 0.02, 0).add(sw + 0.03, 1);
                            prev.baj.add(sw - 0.02, 1).add(sw + 0.03, 0);
                            prev.rst.add(sw, 1).add(r1, 0);
                            if (!quita) prev.vox.add(sw, 1).add(r1, 0);
                            d.sep(st, r1 + 0.05, P_BAT | P_BAJ);
                            prev.sep(sw - 0.05, aEnd, P_BAT | P_BAJ);
                        } else {
                            d.hp.add(st, 240).add(sw - 0.02, 240).add(sw + 0.03, 14);
                            prev.hp.add(sw - 0.02, 14).add(sw + 0.03, 190).add(aEnd, 650);
                        }
                        for (int k = 0; k <= 8; k++) { double u = k / 8.0; prev.gain.add(sw + (aEnd - sw) * u, Math.cos(u * Math.PI / 2)); }
                        prev.echo.ramp(prev.outBar(a.body + a.len - 1), aEnd, 0, 0.35).add(aEnd + 0.01, 0);
                        prev.outEnd = aEnd;
                        anchor[i] = sw;
                        // (7.0 beta 3 · sin la voz de la que se va: se apaga en su primer compás; la de la nueva entra con sus graves)
                        // ((8.0 fase 6) por pistas, la de la nueva ya entra con lo demás)
                        if (quita) {
                            double off = Math.min(prev.outBar(a.body + a.len - x + 1), sw);
                            prev.vox.add(st, 1).add(off, 0);
                            prev.sep(st, aEnd);
                            if (!pz) { d.vox.add(st, 0).add(Math.max(st, sw - d.beatSec), 0).add(sw, 1); d.sep(st, sw); }
                        }
                    } else if (tr == MASHUP) {
                        // 7.0 beta 3 · mashup: la música de la que se va sigue y su voz se va; encima, la voz de la nueva
                        // (los compases de antes de su trozo); al acabar, la música de la nueva entra de golpe
                        d.setStart(s.body - x, prev.outBar(a.body + a.len - x));
                        double st = d.outStart, bt = prev.beatSec;
                        prev.vox.add(st, 1).add(st + bt, 0);
                        prev.hp.add(aEnd - 4 * bt, 14).add(aEnd, 170);
                        prev.gain.add(aEnd - 0.01, 1).add(aEnd, 0);
                        prev.outEnd = aEnd;
                        d.gain.add(st, 0).add(st + bt, 1);
                        d.ins.add(st, 0).add(aEnd - 0.01, 0).add(aEnd, 1);
                        d.vox.add(st, 1);
                        prev.sep(st, aEnd); d.sep(st, aEnd);
                        anchor[i] = st;
                    } else if (tr == FILTRO) {
                        // la que se va se apaga por arriba (cada vez más sorda); la nueva entra por los agudos y sus
                        // graves llegan al final, cuando la otra ya se está yendo
                        d.setStart(s.body - x, prev.outBar(a.body + a.len - x));
                        double st = d.outStart, q3 = prev.outBar(a.body + a.len - Math.max(1, x / 4));
                        for (int k = 0; k <= 8; k++) { double u = k / 8.0; d.gain.add(st + (q3 - st) * 0.6 * u, Math.sin(u * Math.PI / 2)); }
                        d.hp.add(st, 900).add(q3, 150).add(aEnd, 14);
                        prev.lp.add(st, 20000).add(q3, 330);
                        prev.hp.add(q3, 14).add(aEnd, 120);
                        for (int k = 0; k <= 8; k++) { double u = k / 8.0; prev.gain.add(q3 + (aEnd - q3) * u, Math.cos(u * Math.PI / 2)); }
                        prev.outEnd = aEnd;
                        anchor[i] = q3;
                        if (p.stems && i - 1 < p.vz.length && p.vz[i - 1] == 1) {
                            double off = Math.min(prev.outBar(a.body + a.len - x + 1), q3);
                            prev.vox.add(st, 1).add(off, 0);
                            d.vox.add(st, 0).add(Math.max(st, q3 - d.beatSec), 0).add(q3, 1);
                            prev.sep(st, aEnd); d.sep(st, q3);
                        }
                    } else if (tr == PERSONAL) {
                        // 7.0 beta 2 · el paso con tus curvas (de la Cabina): volumen, graves y filtro de cada una
                        d.setStart(s.body - x, prev.outBar(a.body + a.len - x));
                        double st = d.outStart;
                        float[] c = full(p.curves != null && i - 1 < p.curves.length ? p.curves[i - 1] : null);
                        if (c == null) c = shape(BLEND);
                        // (7.0 beta 3 · con voces separadas, «volumen» es el de la música y «voz», el de quien canta)
                        boolean va = p.stems && ownVoice(c, 0), vb = p.stems && ownVoice(c, 1);
                        prev.gain.add(st - 0.02, 1); prev.ins.add(st - 0.02, 1); prev.vox.add(st - 0.02, 1); prev.hp.add(st - 0.02, 14); prev.lp.add(st - 0.02, 20000);
                        double an = aEnd;
                        for (int k = 0; k < NPT; k++) {
                            double tk = st + (aEnd - st) * k / (NPT - 1.0);
                            prev.ins.add(tk, c[k]); prev.vox.add(tk, va ? c[6 * NPT + k] : c[k]); prev.hp.add(tk, bassHz(c[NPT + k])); prev.lp.add(tk, lpHz(c[2 * NPT + k]));
                            d.ins.add(tk, c[3 * NPT + k]); d.vox.add(tk, vb ? c[7 * NPT + k] : c[3 * NPT + k]); d.hp.add(tk, bassHz(c[4 * NPT + k])); d.lp.add(tk, lpHz(c[5 * NPT + k]));
                            double ga = Math.max(c[k], va ? c[6 * NPT + k] : 0), gb = Math.max(c[3 * NPT + k], vb ? c[7 * NPT + k] : 0);
                            if (an == aEnd && k > 0 && gb >= ga) an = tk;   // (desde aquí manda la que entra)
                        }
                        prev.gain.add(aEnd + 0.012, 0);
                        prev.outEnd = aEnd + 0.015;
                        // (y la que entra vuelve a sonar entera en un golpe, si se quedó a medias)
                        double bk = aEnd + d.beatSec;
                        d.ins.add(bk, 1); d.vox.add(bk, 1); d.hp.add(bk, 14); d.lp.add(bk, 20000);
                        if (va) prev.sep(st, aEnd + 0.015);
                        if (vb) d.sep(st, bk);
                        anchor[i] = an;
                    } else if (tr == CORTES) {
                        // 8.4 · cortes alternos: cada medio compás suena una y luego la otra, al mismo ritmo; el último compás
                        // ya es solo la nueva, y la que se va no vuelve
                        d.setStart(s.body - x, prev.outBar(a.body + a.len - x));
                        double st = d.outStart, r = 0.008;
                        int segs = 2 * Math.max(1, x - 1);
                        prev.gain.add(st - 0.01, 1); d.gain.add(st - 0.01, 0);
                        double tl = prev.outBar(a.body + a.len - 1);
                        for (int j = 1; j <= segs; j++) {
                            double tj = j == segs ? tl : prev.outBarF(a.body + a.len - x + j * 0.5);
                            boolean antes = (j - 1) % 2 == 1, ahora = j == segs || j % 2 == 1;   // (true: suena la nueva)
                            prev.gain.add(tj, antes ? 0 : 1).add(tj + r, ahora ? 0 : 1);
                            d.gain.add(tj, antes ? 1 : 0).add(tj + r, ahora ? 1 : 0);
                        }
                        prev.outEnd = Math.min(aEnd, tl + 0.05);
                        anchor[i] = tl;
                    } else if (tr == DROP) {
                        // 8.4 · cambio en el drop: la que se va acaba su frase con un eco al compás que se pierde por arriba, y
                        // la nueva entra de golpe en su gancho, en el «uno»
                        // (8.4 beta 2 · más suave: el filtro sube durante 2 compases y el eco en el último, y su cola sigue
                        // sonando sobre la nueva, que entra en unos milisegundos más)
                        // (con x ≥ 2 —ritmos muy distintos—: la nueva entra x compases antes de su gancho, con su intro, y el
                        // filtro se le va abriendo mientras se apaga el eco de la otra)
                        int xi = x >= 2 ? x : 0;
                        d.setStart(s.body - xi, aEnd);
                        double ea = prev.outBarF(a.body + a.len - 1), ha = prev.outBarF(a.body + a.len - 2);
                        prev.echo.ramp(ea, aEnd, 0, xi > 0 ? 0.6 : 0.5).add(aEnd + 0.01, 0);
                        prev.hp.add(ha, 14).add(ea, 140).add(aEnd, 420);
                        prev.gain.add(ea, 1).add(aEnd - 0.03, 0.85).add(aEnd + 0.012, 0);
                        prev.outEnd = aEnd + 0.015;
                        if (xi > 0) {
                            double hk = d.outBar(s.body), mid = d.outBarF(s.body - xi / 2.0);
                            d.gain.ramp(aEnd, aEnd + d.beatSec, 0.15, 1);
                            d.lp.add(aEnd, 500).add(mid, 2500).add(hk - 0.02, 20000);
                            d.hp.add(aEnd, 14);
                        } else d.gain.ramp(aEnd, aEnd + 0.03, 0, 1);
                        anchor[i] = aEnd;
                    } else if (tr == CORTE) {
                        // frenazo de disco en el último golpe y la nueva entra de golpe en su estribillo
                        d.setStart(s.body, aEnd);
                        double bs = aEnd - prev.beatSec;
                        if (i - 1 < p.paron.length && p.paron[i - 1]) {
                            // (8.0 fase 5 · o un parón: un golpe de silencio, donde solo queda la cola de sus efectos)
                            prev.gain.add(bs - 0.006, 1).add(bs, 0);
                        } else {
                            prev.rollA = bs; prev.rollBars = 1; prev.brake = true;
                            prev.gain.add(bs, 1).add(aEnd, 1);
                            prev.echo.ramp(bs, aEnd, 0, 0.25).add(aEnd + 0.01, 0);
                        }
                        prev.outEnd = aEnd;
                        d.gain.ramp(aEnd, aEnd + 0.004, 0, 1);
                        anchor[i] = bs;
                    } else if (tr == ROLL) {
                        d.setStart(s.body, aEnd);
                        double ra = prev.outBar(a.body + a.len - x);
                        prev.rollA = ra; prev.rollBars = x;
                        // (8.2 beta 1 · si ahí canta y hay voces separadas: el bucle sin su voz, que se va medio golpe antes)
                        if (p.stems && i - 1 < p.vz.length && p.vz[i - 1] == 1) { prev.vox.add(ra - 0.5 * prev.beatSec, 1).add(ra - 0.01, 0); prev.sep(ra - prev.beatSec, aEnd); }
                        prev.hp.add(ra, 14).add(aEnd, 1500);
                        prev.gain.add(ra, 1).add(aEnd - 0.005, 1.12).add(aEnd, 0);
                        prev.echo.ramp(ra, aEnd, 0, 0.22).add(aEnd + 0.01, 0);
                        prev.outEnd = aEnd;
                        d.gain.ramp(aEnd, aEnd + 0.004, 0, 1);
                        anchor[i] = aEnd;
                    } else {
                        d.setStart(s.body, aEnd);
                        double ea = prev.outBar(a.body + a.len - Math.max(1, x));
                        prev.echo.ramp(ea, aEnd, 0, 0.9).add(aEnd + 0.01, 0);
                        prev.hp.add(ea, 14).add(aEnd, 380);
                        prev.gain.add(aEnd - 0.01, 1).add(aEnd, 0);
                        prev.outEnd = aEnd;
                        // la siguiente entra con el filtro abriéndose en su primer compás
                        d.gain.ramp(aEnd, aEnd + 0.004, 0, 1);
                        d.lp.ramp(aEnd, d.outBar(s.body + 1), 1800, 20000);
                        anchor[i] = aEnd;
                    }
                    prev.aliveEnd = prev.outEnd + 3.0;
                    // la frase de Nova antes de este subidón (con el bucle)
                    if (p.phrase[i - 1] && !vz.drops.isEmpty()) {
                        Clip c = vz.drops.get((i - 1) % vz.drops.size());
                        voices.add(new Voice(sec(aEnd - 0.25 * prev.beatSec) - c.dryEnd, c, 0.95f, G_GRITO + i, 8, 0));
                    }
                }
                decks.add(d);
                prev = d;
            }
            // el final: el filtro se cierra, el eco sube y Nova se despide
            Song ls = prev.s;
            double bEnd = prev.outBar(ls.body + ls.len), fin = prev.outBar(ls.body + ls.len + p.outro);
            if (p.mezcla) {
                // (8.4 · en una mezcla de DJ, la última acaba como acaba ella)
                prev.gain.add(bEnd - 0.02, 1).add(bEnd, 0);
                fin = bEnd;
            } else if (p.outro > 0) {
                prev.lp.ramp(bEnd, fin, 20000, 380);
                prev.echo.ramp(bEnd, fin, 0.05, 0.7);
                prev.gain.add(fin - 0.3 * prev.beatSec, 1).add(fin, 0);
            } else {
                double a0 = prev.outBar(ls.body + ls.len - 1);
                prev.echo.ramp(a0, bEnd, 0, 0.8);
                prev.gain.add(bEnd - 0.01, 1).add(bEnd, 0);
                fin = bEnd;
            }
            prev.outEnd = fin; prev.aliveEnd = fin + tailSec;
            if (vz.end != null && vz.cierre == null) voices.add(new Voice(sec(p.outro > 0 ? bEnd + 0.25 * prev.beatSec * 4 : bEnd - vz.end.dryEnd / (double) SR * 0.6), vz.end, 0.95f, G_FIN, 4, 8));
            // (8.0 fase 4 · los sonidos de Nova, en su sitio: su compás en la canción, ya en el tiempo del remix; 8.0 fase 5:
            // y el remix dura lo que haga falta para que acabe el golpe del final de DJ, hasta 6 s más)
            long fin2 = sec(fin + tailSec);
            for (int k = 0; k < p.sonidos.size(); k++) {
                NovaSynth.Sonido so = p.sonidos.get(k);
                if (so.pista < 0 || so.pista >= n) continue;
                Deck d = decks.get(so.pista);
                double t = Math.max(0, d.outBarF(d.s.body + so.compas));
                son.add(new Son(so, sec(t), d.beatSec, p.seed * 7919 + k * 104729L + 17));
                fin2 = Math.max(fin2, Math.min(sec(fin + 6), sec(t + NovaSynth.largo(so, d.beatSec) + 0.1)));
            }
            // (8.2 beta 2 · la banda de Nova: sus bombos, dónde quita la batería y el bajo de las canciones y sus silencios)
            if (p.banda) montaBanda();
            // (NOVA Voice Studio · fase B: el cierre de Nova, «Remixed by NOVA» sobre su sintonía, cuando la música ya se va;
            // el remix dura hasta que acaba, más los 2 s del final que se apagan, ya sobre su cola)
            if (vz.cierre != null) {
                Clip cz = firma(NovaFirma.CIERRE, prev.s.keyOut, prev.beatSec, vz.cierre);
                long cAt = sec(Math.max(0, fin - 0.5 * prev.beatSec));
                voices.add(new Voice(cAt, cz, 1f));
                fin2 = Math.max(fin2, cAt + cz.dryEnd + sec(2.2));
            }
            total = fin2;
            // la voz de la entrada: «DJ Nova presenta…» y «DJ… DJ… DJ Nova Remix» que acaba justo cuando entra el estribillo
            Deck d0 = decks.get(0);
            double beat0 = d0.beatSec;
            if (vz.tag != null) {
                long tagAt = sec(drop0 - 0.25 * beat0) - vz.tag.dryEnd;
                if (tagAt < sec(0.4)) tagAt = sec(drop0 + 0.5 * beat0);   // (no cabe antes: justo después)
                long st0 = tagAt;
                if (vz.dj != null && vz.di != null && tagAt - sec(2 * beat0) > sec(0.2)) {
                    voices.add(new Voice(tagAt - sec(2 * beat0), vz.di, 0.85f, G_TAG, 8, 0));
                    voices.add(new Voice(tagAt - sec(1.5 * beat0), vz.di, 0.85f, G_TAG, 8, 0));
                    voices.add(new Voice(tagAt - sec(1 * beat0), vz.dj, 0.9f, G_TAG, 8, 0));
                    st0 = tagAt - sec(2 * beat0);
                }
                voices.add(new Voice(tagAt, vz.tag, 1f, G_TAG, 8, 0));
                long pAt = Math.max(sec(2 * beat0), sec(0.3));
                // (NOVA Voice Studio · fase B: si cabe antes del «DJ… DJ…», su sintonía con «NOVA», en el tono y al ritmo de la
                // primera; si no, «DJ Nova presenta»)
                Clip fz = vz.firma != null ? firma(NovaFirma.SINTONIA, d0.s.keyOut, beat0, vz.firma) : null;
                long fAt = p.banda && p.introBanda > 0 ? 0 : sec(0.25);   // (8.2 beta 2 · con la intro de la banda, a su compás)
                if (fz != null && fAt + fz.dryEnd < st0 - sec(beat0)) voices.add(new Voice(fAt, fz, 1f));
                else if (vz.presenta != null && pAt + vz.presenta.dryEnd < st0 - sec(beat0)) voices.add(new Voice(pAt, vz.presenta, 0.95f, G_PRESENTA, 0, 4));
            }
            // el nombre de cada canción, justo antes de que mande (si no pisa otra voz)
            if (vz.names != null) for (int i = 1; i < n && i < vz.names.length; i++) {
                Clip c = vz.names[i];
                if (c == null || anchor[i] <= 0) continue;
                long at = sec(anchor[i] - 0.25 * decks.get(i - 1).beatSec) - c.dryEnd;
                if (at < 0) continue;
                boolean clash = false;
                for (Voice v : voices) if (at < v.at + v.c.dryEnd + SR / 4 && v.at < at + c.dryEnd + SR / 4) { clash = true; break; }
                // (8.2 beta 1 · si se sabe dónde cantan, los huecos lo colocan después; si no, como siempre)
                if (!clash || sabeVoz()) voices.add(new Voice(at, c, 0.95f, G_NOMBRE + i, 8, 4));
            }
            for (Deck d : decks) if (d.aliveEnd <= 0) d.aliveEnd = d.outEnd + 3.0;
            // (7.0 beta 3 · las que van sin su voz: toda la canción)
            if (p.stems) for (Deck d : decks) if (d.s.inst) { d.noVox = true; d.sep(d.outStart, d.outEnd); }
            // 8.0 fase 6 · las 4 pistas: el volumen de las pistas de cada canción (toda ella) y las roturas por pistas (la
            // batería y el bajo se van en medio golpe, queda la voz con lo demás, y vuelven de golpe al acabar)
            if (p.pistas) {
                for (Deck d : decks) if (d.s.lv != null) { d.lv = d.s.lv; d.sep(d.outStart, d.outEnd, lvNeed(d.lv)); }
                for (Arreglo ar : p.arreglos) {
                    if (!ar.t.equals("rotura") || ar.pista < 0 || ar.pista >= n) continue;
                    Deck d = decks.get(ar.pista);
                    double ra = d.outBarF(d.s.body + ar.compas), rb = d.outBarF(d.s.body + ar.compas + ar.compases), rf = Math.min(rb, ra + 0.5 * d.beatSec);
                    d.bat.add(ra, 1).add(rf, 0).add(rb - 0.01, 0).add(rb, 1);
                    d.baj.add(ra, 1).add(rf, 0).add(rb - 0.01, 0).add(rb, 1);
                    d.sep(ra - 0.05, rb + 0.05, P_BAT | P_BAJ);
                }
            }
            // 8.2 beta 1 · lo que dice Nova, solo donde no canta nadie
            huecos(60 / T);
            // (8.2 beta 4 · y nada donde le has pedido que se calle al retocar una sección: lo que caiga ahí, fuera)
            if (!p.calla.isEmpty()) voices.removeIf(v -> { double va = v.at / (double) SR, vb = (v.at + v.c.dryEnd) / (double) SR; for (double[] x : p.calla) if (va < x[1] && vb > x[0]) return true; return false; });
            // (y para la revisión: desde cuándo manda cada una y hasta cuándo, sin su entrada ni su final)
            manda = anchor.clone(); manda[0] = drop0;
            acaba = new double[n];
            for (int i = 0; i < n; i++) acaba[i] = i + 1 < n ? manda[i + 1] : bEnd;
            log.append(p.info());
        }

        // ---------------------------------------------------------------- 8.2 beta 2 · la banda de Nova
        /**
         * Dónde suena cada bombo de su batería (para el bombeo), los tramos donde toca (ahí, en cada canción que suena, se
         * quitan su batería y su bajo: con las 4 pistas se separan; si no, se quitan sus graves) y, en el último golpe antes
         * de cada corte, la banda calla (con el parón o el frenazo de la que se va, y vuelve con la nueva).
         */
        private void montaBanda() {
            bombeo = p.genero >= 0 && p.genero < NovaBanda.BOMBEO.length ? NovaBanda.BOMBEO[p.genero] : 0;
            List<double[]> ks = new ArrayList<>(), tr = new ArrayList<>();
            for (Son e : son) {
                if (!e.s.banda()) continue;
                double a = e.at / (double) SR;
                // (8.3 · lo que solo acompaña no le quita a la canción su batería ni su bajo)
                if (!e.s.apoyo) tr.add(new double[] { a, a + Math.max(1, e.s.compases) * 4 * e.beat });
                if (e.s.t.equals("bateria")) for (double[] k : NovaBanda.bombos(e.s, e.beat)) ks.add(new double[] { e.at + k[0] * SR, k[1] });
            }
            ks.sort((x, y) -> Double.compare(x[0], y[0]));
            kAt = new long[ks.size()]; kV = new float[ks.size()];
            for (int k = 0; k < ks.size(); k++) { kAt[k] = Math.round(ks.get(k)[0]); kV[k] = (float) Math.min(1, ks.get(k)[1]); }
            // (los tramos con banda, juntos: se tocan o casi)
            tr.sort((x, y) -> Double.compare(x[0], y[0]));
            List<double[]> jt = new ArrayList<>();
            for (double[] x : tr) { double[] l = jt.isEmpty() ? null : jt.get(jt.size() - 1); if (l != null && x[0] <= l[1] + 0.05) l[1] = Math.max(l[1], x[1]); else jt.add(x.clone()); }
            for (double[] x : jt) for (Deck d : decks) {
                double a = Math.max(x[0], d.outStart), b = Math.min(x[1], d.outEnd);
                if (b - a < 0.05) continue;
                d.bhp.add(a - 0.06, 14).add(a, 140).add(b, 140).add(b + 0.06, 14);
                d.bBat.add(a - 0.012, 1).add(a, 0).add(b, 0).add(b + 0.012, 1);
                d.bBaj.add(a - 0.012, 1).add(a, 0).add(b, 0).add(b + 0.012, 1);
                if (p.pistas) d.sep(Math.max(d.outStart, a - 0.05), b + 0.05, P_BAT | P_BAJ);
            }
            for (Deck d : decks) d.graves = !p.pistas;
            // (el último golpe antes de cada corte, en silencio)
            for (int i = 1; i < decks.size(); i++) {
                if (i - 1 >= p.trans.length || p.trans[i - 1] != CORTE) continue;
                Deck a = decks.get(i - 1);
                double aEnd = a.outEnd, bs = aEnd - a.beatSec;
                bGain.add(bs - 0.006, 1).add(bs, 0).add(aEnd - 0.004, 0).add(aEnd, 1);
            }
        }
        /** Cuántos sonidos de la banda hay en el remix. */
        int nBanda() { int k = 0; for (Son e : son) if (e.s.banda()) k++; return k; }
        /**
         * El bombeo («sidechain»): con cada bombo de la banda, lo demás de la banda baja lo que pida su género (BOMBEO) y
         * vuelve en medio golpe; las canciones, la mitad. Luego se suman la banda y su batería a la música.
         */
        private void bombea(long t0, int n) {
            final double rel = 0.55 * 60 / Math.max(40, p.T) * SR, atk = 0.004 * SR, dep = bombeo;
            // (8.3 · «menos es más»: la banda, más baja que la canción)
            final double bv = p.mv >= 1 ? BANDA_MV : 1;
            for (int i = 0; i < n; i += 32) {
                int m = Math.min(32, n - i);
                double g0 = bGain.at((t0 + i) / (double) SR), g1 = bGain.at((t0 + i + m) / (double) SR);
                for (int k = 0; k < m; k++) {
                    int j = i + k; long t = t0 + j;
                    while (kp + 1 < kAt.length && kAt[kp + 1] <= t) kp++;
                    double env = 0;
                    if (kp >= 0) { double dt = t - kAt[kp]; if (dt < rel) { double u = dt / rel; env = kV[kp] * Math.min(1, dt / atk) * (1 - u) * (1 - u); } }
                    double gb = (g0 + (g1 - g0) * k / m) * bv, gs = 1 - 0.5 * dep * env, gbm = (1 - dep * env) * gb;
                    music[2 * j] = (float) (music[2 * j] * gs + bmix[2 * j] * gbm + dmix[2 * j] * gb);
                    music[2 * j + 1] = (float) (music[2 * j + 1] * gs + bmix[2 * j + 1] * gbm + dmix[2 * j + 1] * gb);
                }
            }
        }

        // ---------------------------------------------------------------- 8.2 beta 1 · los huecos para la voz de Nova
        /** Los grupos de lo que dice Nova (en este orden se colocan: lo primero, la entrada; lo último, «presenta»). */
        static final int G_TAG = 1, G_GRITO = 10, G_NOMBRE = 1000, G_FIN = 5000, G_PRESENTA = 6000;
        /** Lo que dice Nova que se ha movido a un hueco, lo que no ha dicho (no había) y lo que pisa aún (s). */
        int vMovidas, vQuitadas; double vPisa;
        final List<String> vLog = new ArrayList<>();
        boolean sabeVoz() { for (Deck d : decks) if (d.s.oye()) return true; return false; }
        /**
         * Lo que se oye cantar en el remix en t (s), de 0 a 1: la voz de cada canción que suena (de las que se sabe dónde
         * canta), por su volumen, el de su voz (sin ella, si se ha quitado) y su filtro (con el filtro cerrado no se oye).
         */
        double cantaEn(double t) { double m = 0; for (Deck d : decks) m = Math.max(m, cantaDeck(d, t)); return m; }
        /** Lo mismo, de una sola de las que suenan. */
        double cantaDeck(Deck d, double t) {
            if (d.noVox || !d.s.oye() || d.ib == null || t < d.outStart || t > d.outEnd) return 0;
            double g = d.gain.at(t) * d.vox.at(t) * Math.min(1, d.lp.at(t) / 1500.0);
            if (g < 0.2) return 0;
            double ts = d.inAt(t), c = d.s.canta(ts - 0.125, ts + 0.125);
            return c > 0 ? g * c : 0;
        }
        /** Cuánto de lo que dice (su voz sin eco: dry tramas desde at) cae donde se oye cantar: de 0 a 1. */
        double pisa(long at, int dry) {
            int k = 0, on = 0;
            for (long t = at; t < at + dry; t += SR / 20) { k++; if (cantaEn(t / (double) SR) >= 0.5) on++; }
            return k == 0 ? 0 : on / (double) k;
        }
        /**
         * Pone lo que dice Nova en los huecos: cada grupo (lo que va junto, como «DJ… DJ… DJ Nova Remix»), en su sitio si
         * ahí no canta nadie; si canta, golpe a golpe hasta los que pueda irse antes (o después), sin pisar a otra (un
         * cuarto de segundo de margen); si no hay hueco, no lo dice. La firma y el cierre (sobre su sintonía) no se mueven.
         * Si no se sabe dónde canta ninguna, todo se queda como siempre.
         */
        private void huecos(double beat) {
            if (!sabeVoz() || voices.isEmpty()) { vPisa = 0; return; }
            List<Voice> puestas = new ArrayList<>();
            TreeMap<Integer, List<Voice>> gr = new TreeMap<>();
            for (Voice v : voices) if (v.u < 0) puestas.add(v); else gr.computeIfAbsent(v.u, k -> new ArrayList<>()).add(v);
            long bs = sec(beat);
            for (Map.Entry<Integer, List<Voice>> en : gr.entrySet()) {
                List<Voice> g = en.getValue(); Voice h = g.get(0);
                long a0 = Long.MAX_VALUE, a1 = Long.MIN_VALUE, dry = 0;
                for (Voice v : g) { a0 = Math.min(a0, v.at); a1 = Math.max(a1, v.at + v.c.dryEnd); dry += v.c.dryEnd; }
                List<Integer> cand = new ArrayList<>(); cand.add(0);
                for (int k = 1; k <= Math.max(h.atras, h.alante); k++) { if (k <= h.atras) cand.add(-k); if (k <= h.alante) cand.add(k); }
                int got = Integer.MIN_VALUE; double f0 = -1;
                for (int c : cand) {
                    long sh = c * bs;
                    if (a0 + sh < sec(0.2) || a1 + sh > total - sec(1)) continue;
                    boolean choca = false;
                    for (Voice q : puestas) if (a0 + sh < q.at + q.c.dryEnd + SR / 4 && q.at < a1 + sh + SR / 4) { choca = true; break; }
                    if (choca) continue;
                    double f = 0; for (Voice v : g) f += pisa(v.at + sh, v.c.dryEnd) * v.c.dryEnd;
                    f /= Math.max(1, dry);
                    if (c == 0) f0 = f;
                    if (f <= 0.12) { got = c; break; }
                }
                String que = en.getKey() == G_TAG ? "entrada" : en.getKey() == G_FIN ? "final" : en.getKey() == G_PRESENTA ? "presenta"
                    : en.getKey() >= G_NOMBRE ? "nombre " + (en.getKey() - G_NOMBRE) : "grito " + (en.getKey() - G_GRITO);
                if (got == Integer.MIN_VALUE) { vQuitadas++; vLog.add(que + ": sin hueco" + (f0 >= 0 ? String.format(Locale.US, " (pisaba el %.0f %%)", f0 * 100) : "")); continue; }
                if (got != 0) { vMovidas++; vLog.add(que + ": " + (got > 0 ? "+" : "") + got + " golpes"); }
                for (Voice v : g) puestas.add(new Voice(v.at + got * bs, v.c, v.g, v.u, v.atras, v.alante));
            }
            puestas.sort((x, y) -> Long.compare(x.at, y.at));
            voices.clear(); voices.addAll(puestas);
            double ps = 0; for (Voice v : voices) ps += pisa(v.at, v.c.dryEnd) * v.c.dryEnd;
            vPisa = ps / SR;
        }

        /**
         * 8.2 beta 1 · Nova QC: lo técnico del remix, medido (después de leerlo entero), en JSON: lo que dura y lo que se
         * pidió (min); lo que su voz pisa a quien canta (s) y lo que movió o no dijo por eso; lo que se oye su voz sobre la
         * música mientras habla (dB); el rato con dos voces a la vez (s); los redobles y bucles sobre una voz; lo que se
         * estira como mucho una canción (%); las que cantan con el tono cambiado; los sonidos de Nova fuera de los acordes;
         * los silencios de más de un segundo (s); de cuántas se sabía dónde cantan; y una nota («bien» o «revisar»).
         */
        String qc() {
            int n = decks.size(), oyen = 0;
            for (Deck d : decks) if (d.s.oye()) oyen++;
            double dura = total / (double) SR / 60, pide = p.minutos;
            // dos voces a la vez
            double dos = 0;
            if (oyen >= 2) for (double t = 0; t < total / (double) SR; t += 0.25) { int k = 0; for (Deck d : decks) if (cantaDeck(d, t) >= 0.5) k++; if (k >= 2) dos += 0.25; }
            // redobles y bucles sobre una voz
            int fx = 0;
            for (Arreglo ar : p.arreglos) {
                if (!ar.t.equals("variacion") || ar.pista < 0 || ar.pista >= n) continue;
                Deck d = decks.get(ar.pista);
                double t0 = d.outBarF(d.s.body + ar.compas);
                if (cantaDeck(d, t0 + 0.5 * d.beatSec) >= 0.5) fx++;
            }
            for (Deck d : decks) if (d.rollA >= 0) {
                int k = 0, on = 0;
                for (double t = d.rollA; t < d.outEnd; t += 0.05) { k++; if (cantaDeck(d, t) >= 0.5) on++; }
                if (k > 0 && on > 0.3 * k) fx++;
            }
            // lo que se estira y las que cantan con otro tono
            double est = 0; int tono = 0;
            for (Song s : p.order) { if (s.fit) est = Math.max(est, Math.abs(s.ratio - 1)); if (s.shift != 0 && s.cuantoCanta() > 0.15) tono++; }
            // los sonidos de Nova con notas (colchones y arpegios) fuera de los acordes de lo que suena
            int fuera = 0, mel = 0;
            for (Son e : son) {
                if (!e.s.t.equals("colchon") && !e.s.t.equals("arpegio") || e.s.tono < 0 || e.s.pista < 0 || e.s.pista >= n) continue;
                Deck d = decks.get(e.s.pista);
                if (d.s.acK.length == 0) continue;
                double t = e.at / (double) SR + 0.1;
                int c = d.s.acordeEn(d.inAt(t));
                if (c < 0) continue;
                mel++;
                if (!diatonico(e.s.tono, shiftChord(c, d.s.shift))) fuera++;
            }
            double sil = qSil + (qRun >= 10 ? qRun * 0.1 : 0);
            double margen = qV > 0 && qM > 0 ? 10 * Math.log10(qV / qM) : Double.NaN;
            boolean bien = vPisa < 0.5 && fx == 0 && dos < 4 && sil == 0 && (pide <= 0 || Math.abs(dura - pide) <= pide * 0.1) && (Double.isNaN(margen) || margen >= 3);
            StringBuilder b = new StringBuilder("{");
            b.append("\"dura\":").append(r2(dura)).append(",\"pide\":").append(r2(pide))
                .append(",\"sobreVoz\":").append(r2(vPisa)).append(",\"movidas\":").append(vMovidas).append(",\"quitadas\":").append(vQuitadas)
                .append(",\"margen\":").append(Double.isNaN(margen) ? "null" : r2(margen)).append(",\"dosVoces\":").append(r2(dos))
                .append(",\"efectosSobreVoz\":").append(fx).append(",\"estira\":").append(r2(est * 100)).append(",\"tonoVoz\":").append(tono)
                .append(",\"fueraTono\":").append(fuera).append(",\"notas\":").append(mel).append(",\"silencios\":").append(r2(sil))
                .append(",\"sabe\":").append(oyen).append(",\"de\":").append(n).append(",\"voz\":[");
            for (int i = 0; i < vLog.size(); i++) { if (i > 0) b.append(','); b.append('"').append(vLog.get(i).replace("\"", "'")).append('"'); }
            b.append("],\"nota\":\"").append(bien ? "bien" : "revisar").append("\"}");
            return b.toString();
        }

        /**
         * 8.0 · Las cadenas de efectos: la de cada canción (sus curvas, en compases desde su trozo) y la del total. Se
         * montan al empezar a leer (así, medir lo que dura un plan no reserva sus ecos). Un frenazo sin curva frena al
         * final del trozo de su canción (o, en el total, al final de la última).
         */
        private boolean fxListo;
        private void montaFx() {
            fxListo = true;
            int n = decks.size();
            for (int i = 0; i < n; i++) {
                final Deck d = decks.get(i);
                List<NovaFx.Spec> l = suaves(frenos(p.fxDe(i), d.s.len, d.beatSec), p.mv);
                if (l.isEmpty()) continue;
                final int body = d.s.body;
                d.fx = NovaFx.cadena(l, d.beatSec, d.outBar(body), c -> d.outBarF(body + c));
                if (d.fx.vacia()) d.fx = null; else d.cola = Math.min(14, d.fx.cola());
            }
            if (p.fxTotal != null && !p.fxTotal.isEmpty()) {
                final double bt = 60 / p.T;
                Deck d0 = decks.get(0);
                fxT = NovaFx.cadena(suaves(frenos(p.fxTotal, acaba[n - 1] / (4 * bt), bt), p.mv), bt, d0.outBar(d0.s.body), c -> c * 4 * bt);
                if (fxT.vacia()) fxT = null;
            }
        }
        /**
         * 8.3 · «menos es más»: los efectos que puso Nova, con menos mezcla (FX_MV): ecos, reverbs, distorsiones y los de mesa
         * que se suman (flanger, phaser, espiral, hélice y el ruido). Los filtros, los rítmicos (beat repeat, stutter, slicer,
         * puerta), el tono y los que suenan una vez (frenazos, rebobinado, scratch), igual: a medias sonarían raros. Los tuyos, igual.
         */
        static List<NovaFx.Spec> suaves(List<NovaFx.Spec> l, int mv) {
            if (mv < 1) return l;
            List<NovaFx.Spec> out = new ArrayList<>();
            for (NovaFx.Spec s : l) {
                NovaFx.Tipo t = NovaFx.tipo(s.t);
                boolean baja = "nova".equals(s.quien) && t != null && !NovaFx.unaVez(s.t) && !s.t.equals("beat_repeat") && !s.t.equals("filtro_dj") && !s.t.equals("tono")
                    && (t.familia.equals("ecos") || t.familia.equals("reverbs") || t.familia.equals("distorsion") || t.familia.equals("dj"));
                if (!baja) { out.add(s); continue; }
                NovaFx.Spec c = s.copia(); c.m = (float) (c.m * FX_MV);
                float[] cm = c.c.get("m"); if (cm != null) for (int k = 1; k < cm.length; k += 2) cm[k] = (float) (cm[k] * FX_MV);
                out.add(c);
            }
            return out;
        }
        /** Los frenazos sin curva: frenan justo antes de end (compases), lo que dure su frenazo. */
        static List<NovaFx.Spec> frenos(List<NovaFx.Spec> l, double end, double beat) {
            List<NovaFx.Spec> out = new ArrayList<>();
            for (NovaFx.Spec s : l) {
                if (NovaFx.unaVez(s.t) && !s.c.containsKey("activo")) {
                    NovaFx.Tipo t = NovaFx.tipo(s.t);
                    Float du = s.p.get("dura");
                    double bars = (du != null ? du : t.p[1].def) / 4.0, a = Math.max(0, end - bars);
                    s = s.copia().c("activo", (float) (a - 0.001), 0, (float) a, 1);
                }
                out.add(s);
            }
            return out;
        }

        /**
         * 8.0 · La revisión básica de lo que ha salido (después de leerlo todo): el volumen integrado (LUFS), el pico, las
         * muestras que pasaban de 0 dB antes del limitador, los segundos en que tuvo que aplastar más de 6 dB, el volumen
         * de cada canción mientras manda, los saltos de una a otra de más de 3,5 dB y las que van tan fuertes que el
         * limitador las aplasta más del 15 % del rato (el salto no se oye, pero suenan apretadas). En JSON.
         */
        String revision() {
            int n = decks.size();
            double[] lv = new double[n], apl = new double[n];
            StringBuilder b = new StringBuilder();
            double tot = med.lufs();
            b.append("{\"lufs\":").append(r2(tot)).append(",\"pico\":").append(r2(med.picoDb())).append(",\"satura\":").append(med.satura)
                .append(",\"aplasta\":").append(r2(med.aplasta / 10.0)).append(",\"pistas\":[");
            for (int i = 0; i < n; i++) {
                double a = manda[i] + 1, z = acaba[i] - 1;
                lv[i] = z - a >= 4 ? med.lufs(med.at(a), med.at(z)) : Double.NaN;
                apl[i] = z - a >= 4 ? med.aplastado(med.at(a), med.at(z)) : 0;
                if (i > 0) b.append(',');
                b.append(Double.isNaN(lv[i]) ? "null" : r2(lv[i]));
            }
            b.append("],\"saltos\":[");
            int ns = 0;
            for (int i = 1; i < n; i++) {
                if (Double.isNaN(lv[i]) || Double.isNaN(lv[i - 1]) || lv[i] < -60 || lv[i - 1] < -60) continue;
                double d = lv[i] - lv[i - 1];
                if (Math.abs(d) <= 3.5) continue;
                if (ns++ > 0) b.append(',');
                b.append("{\"a\":").append(i).append(",\"db\":").append(r2(d)).append('}');
            }
            b.append("],\"apl\":[");
            for (int i = 0; i < n; i++) { if (i > 0) b.append(','); b.append(r2(apl[i])); }
            b.append("],\"aplastadas\":[");
            int na = 0;
            for (int i = 0; i < n; i++) if (apl[i] > 0.15) { if (na++ > 0) b.append(','); b.append(i); }
            double secs = total / (double) SR;
            boolean fuerte = tot > -6.5 || med.aplasta / 10.0 > secs * 0.25 || na > 0, flojo = tot < -16;
            String nota = ns > 0 ? "saltos" : fuerte ? "fuerte" : flojo ? "flojo" : "bien";
            b.append("],\"nota\":\"").append(nota).append("\"}");
            return b.toString();
        }

        /** 7.0 beta 3 · Con qué se separan las voces (null: sin separar; la voz va con la música). Antes de read(). */
        Renderer sep(Separator s) {
            sepr = s;
            // (8.2 beta 2 · con la banda y las 4 pistas, si se pueden separar la batería y el bajo; si no, se quitan sus graves)
            boolean puede = s instanceof Stems && (((Stems) s).puede() & (P_BAT | P_BAJ)) == (P_BAT | P_BAJ);
            for (Deck d : decks) { d.sp = d.sepA.length > 0 ? s : null; if (p.banda) d.graves = !(p.pistas && puede); }
            return this;
        }
        Separator sepr;
        /** Los segundos de sonido que hay que separar (para saber lo que tardará). */
        double sepSecs() { double t = 0; for (Deck d : decks) t += d.sepSecs(); return t; }
        /** 8.0 fase 6 · Los segundos de esa pista (P_VOZ, P_BAT o P_BAJ) que hay que separar. */
        double sepSecs(int m) { double t = 0; for (Deck d : decks) t += d.sepSecs(m); return t; }
        /** Las pistas que hay que separar en este remix. */
        int sepMask() { int m = 0; for (Deck d : decks) m |= d.sepMask(); return m; }
        int sepRuns() { int k = 0; for (Deck d : decks) k += d.sepRuns; return k; }
        long sepMs() { long k = 0; for (Deck d : decks) k += d.sepMs; return k; }
        boolean sepFailed() { for (Deck d : decks) if (d.sepFail) return true; return false; }

        static long sec(double s) { return Math.round(s * SR); }

        double progress() { return total > 0 ? Math.min(1, pos / (double) total) : 1; }

        /**
         * 8.0 fase 7 · «En crudo»: sin el realce ni el limitador del final (lo que sale puede pasar de 0 dB): para el
         * mastering de Nova, que lo escucha entero antes de ponerle el volumen y el techo (NovaMaster).
         */
        boolean crudo;
        /** Dónde manda cada canción y dónde está cada paso (para el mastering). */
        NovaMaster.Tramos tramos() {
            int n = decks.size();
            double[] pa = new double[n], pz = new double[n];
            for (int i = 0; i < n; i++) { pa[i] = decks.get(i).outStart; pz[i] = i > 0 ? decks.get(i - 1).outEnd : decks.get(0).outStart; }
            return new NovaMaster.Tramos(manda.clone(), acaba.clone(), pa, pz, total / (double) SR);
        }

        /** Rellena out con hasta max tramas (estéreo); -1 al acabar. */
        int read(float[] out, int max) throws Exception {
            if (!fxListo) montaFx();
            final int dly = crudo ? 0 : lim.delay();
            if (pos >= total + dly) return -1;
            int n = (int) Math.min(max, total + dly - pos);
            if (mix.length < n * 2) { mix = new float[n * 2]; music = new float[n * 2]; }
            Arrays.fill(music, 0, n * 2, 0f); Arrays.fill(mix, 0, n * 2, 0f);
            if (p.banda) {
                if (bmix.length < n * 2) { bmix = new float[n * 2]; dmix = new float[n * 2]; }
                Arrays.fill(bmix, 0, n * 2, 0f); Arrays.fill(dmix, 0, n * 2, 0f);
            }
            for (Deck d : decks) {
                if (d.closed) continue;
                if (!d.opened && pos + n + SR * 2 >= Math.round(d.outStart * SR)) d.open(fac);
                if (d.opened) d.render(music, pos, n);
            }
            renderSon(music, mix, pos, n);
            if (oreja != null) oreja.oye(pos, music, p.banda ? bmix : null, p.banda ? dmix : null, n);   // (8.2 beta 3 · Nova QC)
            if (p.banda) bombea(pos, n);   // (8.2 beta 2 · la banda, con su bombeo)
            if (fxT != null) fxT.run(music, 0, n, pos);
            if (vmix.length < n * 2) vmix = new float[n * 2];
            Arrays.fill(vmix, 0, n * 2, 0f);
            for (Voice v : voices) addVoice(v, vmix, pos, n);
            for (int i = 0; i < n * 2; i++) mix[i] += vmix[i];
            final double thr = Math.pow(10, -10 / 20.0), mk = Math.pow(10, 1.5 / 20.0), fadeA = total - SR * 2.0;
            for (int i = 0; i < n; i++) {
                long t = pos + i;
                boolean talk = false;
                for (Voice v : voices) if (t >= v.at - SR * 0.06 && t < v.at + v.c.dryEnd + SR * 0.08) { talk = true; break; }
                double tg = talk ? 0.33 : 1;
                duck += (tg < duck ? dAtk : dRel) * (tg - duck);
                if (talk) { double vl = vmix[2 * i], vr = vmix[2 * i + 1], ml = music[2 * i] * duck, mr = music[2 * i + 1] * duck; qV += vl * vl + vr * vr; qM += ml * ml + mr * mr; }
                double l = music[2 * i] * duck + mix[2 * i], r = music[2 * i + 1] * duck + mix[2 * i + 1];
                // un compresor suave para que todo suene junto
                double pk = Math.max(Math.abs(l), Math.abs(r));
                glue += (pk > glue ? gAtk : gRel) * (pk - glue);
                double g = glue > thr ? Math.pow(glue / thr, 1 / 2.5 - 1) : 1;
                if (!crudo) g *= mk;
                if (t >= fadeA) g *= Math.max(0, (total - t) / (double) (SR * 2.0));
                if (t >= total) g = 0;
                // (8.2 beta 1 · los silencios: trozos de 0,1 s por debajo de −50 dB, sin contar el principio ni el final)
                if (t < total) {
                    qE += (l * g) * (l * g) + (r * g) * (r * g);
                    if (++qN >= SR / 10) { boolean calla = qE / qN < 2e-5 && t > SR / 2 && t < total - SR * 5 / 2; if (calla) qRun++; else { if (qRun >= 10) qSil += qRun * 0.1; qRun = 0; } qE = 0; qN = 0; }
                }
                if (crudo) { out[2 * i] = (float) (l * g); out[2 * i + 1] = (float) (r * g); continue; }
                med.antes(l * g, r * g);
                lim.push((float) (l * g), (float) (r * g), true);
                out[2 * i] = lim.outL; out[2 * i + 1] = lim.outR;
                med.sale(lim.outL, lim.outR);
            }
            // (el limitador va 5 ms por detrás: lo primero que sale es su retraso; se quita aquí)
            int skip = (int) Math.max(0, Math.min(n, dly - pos));
            if (skip > 0) System.arraycopy(out, skip * 2, out, 0, (n - skip) * 2);
            pos += n;
            return n - skip;
        }

        private void addVoice(Voice v, float[] mix, long t0, int n) {
            long a = Math.max(t0, v.at), b = Math.min(t0 + n, v.at + v.c.frames);
            for (long t = a; t < b; t++) {
                int k = (int) (t - v.at), i = (int) (t - t0);
                mix[2 * i] += v.c.st[2 * k] * v.g; mix[2 * i + 1] += v.c.st[2 * k + 1] * v.g;
            }
        }

        /** 8.0 fase 4 · Los sonidos de Nova: los golpes y las caídas, aparte (como su voz, sin que nada los baje); el resto, con la música. */
        private void renderSon(float[] music, float[] mix, long t0, int n) {
            for (Son e : son) {
                if (e.hecho || e.at >= t0 + n) continue;
                if (e.buf == null) e.buf = NovaSynth.toca(e.s, e.beat, e.seed);
                long end = e.at + e.buf.length / 2;
                long a = Math.max(t0, e.at), b = Math.min(t0 + n, end);
                // (8.2 beta 2 · la banda: su batería aparte y lo demás a su bus, que bombea)
                float[] dst = p.banda && e.s.banda() ? ("bateria".equals(e.s.t) ? dmix : bmix) : e.seco ? mix : music;
                // (8.3 · «menos es más»: sus sonidos —subidas, golpes, colchones…—, más bajos; la banda baja en su bus)
                final float gv = p.mv >= 1 && !(p.banda && e.s.banda()) ? (float) SONIDOS_MV : 1f;
                for (long t = a; t < b; t++) {
                    int k = (int) (t - e.at), i = (int) (t - t0);
                    dst[2 * i] += e.buf[2 * k] * gv; dst[2 * i + 1] += e.buf[2 * k + 1] * gv;
                }
                if (end <= t0 + n) { e.buf = null; e.hecho = true; }
            }
        }

        void close() { for (Deck d : decks) d.close(); }
    }
}
