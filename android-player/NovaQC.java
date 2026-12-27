package __PACKAGE__;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 8.2 beta 3 · Nova QC completo: lo creativo, como lo oiría un productor. Lo técnico (lo que su voz pisa a quien canta,
 * los efectos sobre una voz, dos voces a la vez…) lo mide el Renderer al hacer el remix (qc()); esto mira el plan antes
 * de tocarlo, sin abrir ninguna canción (con su «línea»: compás a compás, lo que suena y lo fuerte que suena, más o menos):
 *  · progresión: cada drop llega con su subida y se nota (sube al menos CONTRASTE dB), y cada respiro baja de verdad;
 *  · variedad: ningún bloque de 8 compases suena igual más de VECES veces;
 *  · momentos: el primero llega pronto (antes de PRIMERO s) y nunca pasan más de HUECO s sin uno;
 *  · identidad: no se parece demasiado a tus últimos remixes (por su «huella»).
 * Y lo corrige sola: una subida donde falta, vaciar antes de un drop flojo, un respiro que no se nota, otra variante de su
 * banda (o un filtro, un arpegio o un eco) en un bloque repetido, un respiro donde pasa mucho rato sin nada, colchones
 * fuera de tono y golpes fuera de su compás.
 *
 * produce(): hace tres versiones (cada una con su semilla: otro orden, otros pasos, otra banda), las mira y las corrige;
 * de las dos mejores prueba en corto sus momentos clave (unos compases de verdad, sin separar pistas: la entrada, la vuelta
 * de un respiro o un drop y un paso), corrige lo que ha oído y elige la mejor. La segunda se guarda para «Otra versión».
 * Todo en Java puro: va igual en el móvil y en el ordenador.
 */
final class NovaQC {
    private NovaQC() { }
    static final int SR = NovaRemix.SR;
    /** Lo que tiene que subir un drop (dB), lo que tiene que bajar un respiro (dB), lo más que puede pasar sin un momento fuerte (s) y hasta el primero (s). */
    static final double CONTRASTE = 1.5, RESPIRO = 5, HUECO = 180, PRIMERO = 90;
    /** Lo que tienen que bajar los graves en un respiro (dB): si se van el bombo y el bajo, se nota aunque lo demás siga. */
    static final double RESPIRO_GRAVES = 10;
    /** Desde aquí, la huella es la de uno de tus últimos remixes: «se parece mucho». */
    static final double PARECIDO = 0.85;
    /** Las veces que puede sonar igual un bloque de 8 compases (la tercera ya cansa). */
    static final int VECES = 2;
    /** Lo que tienen que subir los graves (el bombo y el bajo) al entrar un drop, frente al compás de antes (dB): su golpe. */
    static final double GOLPE = 6;
    /**
     * En las pruebas cortas: lo que tiene que subir un drop de verdad (LUFS sin puerta: las subidas suenan fuertes, así que
     * basta con que no baje mucho), su golpe (graves) y el reparto de graves y agudos de un drop (dB del total).
     */
    static final double CONTRASTE_OIDO = 1.0, GOLPE_OIDO = 4, GOLPE_OIDO_LAT = 1.5, GRAVES_MIN = -12, GRAVES_MAX = -0.5, AGUDOS_MIN = -30, AGUDOS_MAX = -6;

    // ======================================================================================== 1 · la línea del remix
    /** El remix compás a compás (en la rejilla del ritmo común, desde el principio): quién suena, qué parte, si sube y lo fuerte que suena (dB, más o menos). */
    static final class Linea {
        double bar; int n;
        int[] deck, bq; double[] kb, e, gl; int[] parte; boolean[] canta, sube; String[] banda;
        NovaRemix.Renderer r; NovaRemix.Plan p;
        // (los tramos de su bajo —sus partes—, lo que sube y las partes de cada canción)
        final List<double[]> bt = new ArrayList<>(), up = new ArrayList<>(); final List<NovaSynth.Sonido> bs = new ArrayList<>(); int[][] sb;
        int j(double t) { return Math.max(0, Math.min(n - 1, (int) Math.floor(t / bar + 1e-6))); }
        /** Lo fuerte (dB) y sus graves (dB) en el instante t: lo de cada canción y lo de su banda. */
        double[] en(double t) {
            double pw = 0, pg = 0; double[] gr = new double[1];
            for (int i = 0; i < r.decks.size(); i++) { double v = nivel(p, r.decks.get(i), i, t, gr); if (v > -90) pw += Math.pow(10, v / 10); if (gr[0] > -90) pg += Math.pow(10, gr[0] / 10); }
            int q = bandaEn(t);
            if (q >= 0) {
                double[] x = bt.get(q); NovaSynth.Sonido so = bs.get(q); double b = (t - x[0]) / Math.max(1e-6, x[1] - x[0]) * so.compases;
                pw += Math.pow(10, nivelBanda(p.genero, so, b) / 10); pg += Math.pow(10, gravesBanda(p.genero, so, b) / 10);
            }
            return new double[] { pw > 0 ? 10 * Math.log10(pw) : -90, pg > 0 ? 10 * Math.log10(pg) : -90 };
        }
        /** El tramo de la banda que suena en t (su bajo), o -1. */
        int bandaEn(double t) { for (int q = 0; q < bt.size(); q++) { double[] x = bt.get(q); if (t >= x[0] && t < x[1]) return q; } return -1; }
        /** Si en t algo sube: una subida de Nova o de su banda, una rotura, un bucle, lo de antes de un corte, la entrada que se abre o una subida de la canción. */
        boolean subeEn(double t) {
            for (double[] x : up) if (t >= x[0] && t < x[1]) return true;
            int dk = dueno(r, t); if (dk < 0) return false;
            NovaRemix.Deck d = r.decks.get(dk); int sec = secEn(sb[dk], (int) Math.floor(kDe(d, t)));
            return sec >= 0 && sec < d.s.secK.length && d.s.secK[sec] == NovaRemix.Frases.SUBIDA;
        }
        /** La media de potencia de lo fuerte (k 0) o de los graves (k 1) de [t0, t0 + len), con 8 puntos por compás de dur bd. */
        double media(double t0, double len, double bd, int k) {
            int m = Math.max(1, (int) Math.round(8 * len / bd)); double s = 0;
            for (int q = 0; q < m; q++) s += Math.pow(10, en(t0 + (q + 0.5) * len / m)[k] / 10);
            return 10 * Math.log10(s / m + 1e-12);
        }
    }

    /** Un Renderer solo para medir: sin abrir ninguna canción ni hacer ninguna voz. */
    static NovaRemix.Renderer mide(NovaRemix.Plan p) {
        return new NovaRemix.Renderer(p, src -> { throw new IllegalStateException("solo para medir"); }, new NovaRemix.Voices());
    }

    /** La canción que manda en t (s del remix): la entrada de la primera es suya y el final, de la última (-1: ninguna). */
    static int dueno(NovaRemix.Renderer r, double t) {
        int n = r.decks.size();
        if (n == 0 || r.manda.length < n) return -1;
        if (t < r.manda[0]) return t >= r.decks.get(0).tIni ? 0 : -1;
        for (int i = 0; i < n; i++) if (t >= r.manda[i] && t < r.acaba[i]) return i;
        return t < r.decks.get(n - 1).outEnd ? n - 1 : -1;
    }

    /** El compás (con decimales, de su rejilla) por el que va la canción del plato d cuando el remix va por t (s). */
    static double kDe(NovaRemix.Deck d, double t) {
        if (d.s.fit) return d.kStart + d.jAt(t - d.outStart) / 4;   // (con sus rampas de ritmo, si las tiene)
        double ts = d.inAt(t); double[] b = d.s.barT;
        if (b.length < 2) return 0;
        if (ts <= b[0]) return (ts - b[0]) / (b[1] - b[0]);
        int lo = 0, hi = b.length - 1;
        if (ts >= b[hi]) return hi + (ts - b[hi]) / (b[hi] - b[hi - 1]);
        while (hi - lo > 1) { int m = (lo + hi) >>> 1; if (b[m] <= ts) lo = m; else hi = m; }
        return lo + (ts - b[lo]) / Math.max(1e-9, b[lo + 1] - b[lo]);
    }

    /** La parte (su índice) que suena en el compás k, con las partes ya en compases (sb: Song.secBars()). */
    static int secEn(int[] sb, int k) { int r = -1; for (int j = 0; j < sb.length; j++) if (sb[j] <= k) r = j; return r; }

    /** Un mando de un efecto en el compás x (desde su trozo): su curva si la tiene (las frecuencias, en su escala), si no su valor. */
    static double valor(NovaFx.Spec f, String k, double x, double def) {
        float[] c = f.c.get(k);
        if (c != null && c.length >= 2) return curva(c, x, k.equals("frec") || k.equals("tono"));
        if (k.equals("m")) return f.m;
        Float v = f.p.get(k);
        return v != null ? v : def;
    }
    /** Una curva {compás, valor…} en x: en línea recta (o en su escala, si es de frecuencias) y quieta antes y después de sus puntos. */
    static double curva(float[] c, double x, boolean log) {
        int n = c.length / 2;
        Integer[] o = new Integer[n]; for (int k = 0; k < n; k++) o[k] = k;
        Arrays.sort(o, (a, b) -> Float.compare(c[2 * a], c[2 * b]));
        if (x <= c[2 * o[0]]) return c[2 * o[0] + 1];
        for (int q = 1; q < n; q++) {
            double x1 = c[2 * o[q]];
            if (x < x1) {
                double x0 = c[2 * o[q - 1]], v0 = c[2 * o[q - 1] + 1], v1 = c[2 * o[q] + 1], u = x1 > x0 ? (x - x0) / (x1 - x0) : 1;
                if (log && v0 > 0 && v1 > 0) return Math.exp(Math.log(v0) + (Math.log(v1) - Math.log(v0)) * u);
                return v0 + (v1 - v0) * u;
            }
        }
        return c[2 * o[n - 1] + 1];
    }

    /**
     * Lo fuerte que suena (dB, más o menos) la canción del plato d en t: lo fuerte de ese compás suyo frente a sus partes
     * fuertes (el volumen igualado las deja en unos -13), su volumen en el paso, sus filtros (los del paso, el de la banda
     * y los de sus efectos: paso alto, paso bajo y ecualizador) y, con las 4 pistas, las roturas sin batería ni bajo.
     */
    static double nivel(NovaRemix.Plan p, NovaRemix.Deck d, int i, double t, double[] graves) {
        graves[0] = -99;
        if (t < d.tIni || t >= d.outEnd) return -99;
        double g = d.gain.at(t);
        if (g < 1e-3) return -99;
        NovaRemix.Song s = d.s;
        double k = kDe(d, t);
        int kk = (int) Math.floor(k);
        double be = kk >= 0 && kk < s.barE.length ? s.barE[kk] : s.loud - 12;
        double db = Math.max(-30, Math.min(3, be - s.loud)) - 13 + 20 * Math.log10(g);
        double lp = d.lp.at(t), hp = d.hp.at(t);
        if (p.banda && d.graves) hp = Math.max(hp, d.bhp.at(t));
        double x = k - s.body;
        for (NovaFx.Spec f : p.fxDe(i)) {
            if (!f.on || p.stems && f.en.equals("voz")) continue;   // (9.0 beta 4 · uno solo en su voz no le quita graves a la canción)
            boolean pa = f.t.equals("paso_alto"), pb = f.t.equals("paso_bajo"), eq = f.t.equals("eq");
            if (!pa && !pb && !eq) continue;
            if (valor(f, "m", x, f.m) < 0.5) continue;
            if (pa) hp = Math.max(hp, valor(f, "frec", x, 300));
            else if (pb) lp = Math.min(lp, valor(f, "frec", x, 1200));
            else db += 0.3 * valor(f, "graves", x, 0) + 0.5 * valor(f, "medios", x, 0) + 0.2 * valor(f, "agudos", x, 0);
        }
        // (sus graves: los quita un paso alto, 12 dB por octava desde 40 Hz; con las 4 pistas, donde no suenan su batería o
        // su bajo: una rotura o, con la banda, donde toca ella —se multiplican, como al tocarlo—)
        double gdb = db - (hp > 40 ? Math.min(40, 12 * Math.log(hp / 40) / Math.log(2)) : 0);
        if (lp < 8000) db -= Math.min(15, 3 * Math.log(8000 / Math.max(40, lp)) / Math.log(2));
        if (hp > 120) db -= Math.min(9, 2.5 * Math.log(hp / 120) / Math.log(2));
        if (p.pistas) {
            if (d.bat.at(t) * d.bBat.at(t) < 0.5) { db -= 4; gdb -= 12; }
            if (d.baj.at(t) * d.bBaj.at(t) < 0.5) { db -= 2; gdb -= 8; }
        }
        graves[0] = gdb;
        return db;
    }

    /** Los graves de la banda (su bombo y su bajo, dB más o menos) en el compás b de su sonido so (el del bajo). */
    static double gravesBanda(int g, NovaSynth.Sonido so, double b) {
        String pt = so.parte; double e = Math.max(0, Math.min(1, NovaBanda.energia(so, b)));
        if (pt.equals("paron")) return g == NovaBanda.AMBIENT ? -22 : -45;
        // (el último compás de una subida: en festival y EDM, su redoble de bombo con el filtro que le quita los graves; en
        // hip-hop, un solo bombo; en los demás, el hueco —sin bombo ni bajo— si la subida es de 2 compases o más)
        if (pt.equals("subida") && b >= so.compases - 1) {
            if (g == NovaBanda.FESTIVAL || g == NovaBanda.EDM) return -30;
            if (so.compases >= 2) return g == NovaBanda.HIPHOP ? -24 : -45;
        }
        if (pt.equals("intro") && e < 0.18) return -45;
        return (pt.equals("drop") ? -14 : pt.equals("groove") ? -15 : pt.equals("subida") ? -16 : pt.equals("intro") ? -20 : -19) + 6 * (e - 1);
    }
    /** Lo fuerte que suena la banda (dB, más o menos) en el compás b (con decimales) de su sonido so (el del bajo): por su parte y su energía. */
    static double nivelBanda(int g, NovaSynth.Sonido so, double b) {
        String pt = so.parte; double e = Math.max(0, Math.min(1, NovaBanda.energia(so, b)));
        double v = (pt.equals("drop") ? -13 : pt.equals("groove") ? -14.5 : pt.equals("subida") ? -15 : pt.equals("paron") ? -21 : -17) + 8 * (e - 1);
        // (el hueco antes del drop: en el último compás de una subida de 2 o más, sin bombo ni bajo; en festival y EDM, su
        // redoble sin graves)
        if (pt.equals("subida") && so.compases >= 2 && b >= so.compases - 1 && NovaBanda.hueco(g)) v -= 5;
        if (pt.equals("subida") && b >= so.compases - 1 && (g == NovaBanda.FESTIVAL || g == NovaBanda.EDM)) v -= 2;
        return v;
    }

    /** La línea del plan p. */
    static Linea linea(NovaRemix.Plan p) {
        Linea L = new Linea();
        NovaRemix.Renderer r = mide(p);
        L.r = r; L.p = p;
        int nd = r.decks.size();
        L.bar = 4 * 60 / p.T;
        double fin = nd > 0 ? r.decks.get(nd - 1).outEnd : 0;
        int n = Math.max(1, (int) Math.ceil(fin / L.bar - 1e-6));
        L.n = n;
        L.deck = new int[n]; L.bq = new int[n]; L.kb = new double[n]; L.e = new double[n]; L.gl = new double[n]; L.parte = new int[n];
        L.canta = new boolean[n]; L.sube = new boolean[n]; L.banda = new String[n];
        // las partes de la banda, por su bajo (está en todos los géneros); y lo que sube: los sonidos de Nova que suben, las
        // subidas de la banda, las roturas, los bucles, la subida antes de un corte y la entrada que se va abriendo
        List<double[]> bt = L.bt, up = L.up; List<NovaSynth.Sonido> bs = L.bs;
        for (NovaSynth.Sonido so : p.sonidos) {
            if (so.pista < 0 || so.pista >= nd) continue;
            NovaRemix.Deck d = r.decks.get(so.pista);
            double a = d.outBarF(d.s.body + so.compas), b = d.outBarF(d.s.body + so.compas + so.compases);
            if (so.banda()) {
                if (so.t.equals("bajo")) { bt.add(new double[] { a, b }); bs.add(so); }
                if (so.parte.equals("subida")) up.add(new double[] { a, b });
            } else if (so.t.equals("subida") || so.t.equals("redoble") || so.t.equals("arpegio")) up.add(new double[] { a, b });
        }
        for (NovaRemix.Arreglo ar : p.arreglos) if (ar.t.equals("rotura") && ar.pista >= 0 && ar.pista < nd) {
            NovaRemix.Deck d = r.decks.get(ar.pista);
            up.add(new double[] { d.outBarF(d.s.body + ar.compas), d.outBarF(d.s.body + ar.compas + ar.compases) });
        }
        for (NovaRemix.Deck d : r.decks) if (d.rollA >= 0 && !d.brake) up.add(new double[] { d.rollA, d.outEnd });
        if (p.novaFx && p.style != NovaRemix.CHILL) for (int i = 0; i < p.trans.length && i < nd; i++) if (p.trans[i] == NovaRemix.CORTE) {
            NovaRemix.Deck d = r.decks.get(i); float lb = Math.max(2, Math.min(4, d.s.len / 2f));
            up.add(new double[] { d.outBarF(d.s.body + d.s.len - lb), d.outEnd });
        }
        // (un eco: la que se va se despide con su eco y deja sitio; lo que entra después ya viene avisado)
        for (int i = 0; i < p.trans.length && i < nd; i++) if (p.trans[i] == NovaRemix.ECO) {
            NovaRemix.Deck d = r.decks.get(i); int L2 = Math.max(1, Math.min(4, p.xBars[i]));
            up.add(new double[] { d.outBarF(d.s.body + d.s.len - L2), d.outEnd });
        }
        if (nd > 0 && p.order.get(0).pre > 0) up.add(new double[] { r.manda[0] - 2 * L.bar, r.manda[0] });
        int[][] sb = new int[nd][];
        for (int i = 0; i < nd; i++) sb[i] = r.decks.get(i).s.secBars();
        L.sb = sb;
        for (int j = 0; j < n; j++) {
            double tm = (j + 0.5) * L.bar;
            int dk = dueno(r, tm);
            L.deck[j] = dk; L.parte[j] = -1; L.kb[j] = Double.NaN; L.bq[j] = -1;
            if (dk >= 0) {
                NovaRemix.Deck d = r.decks.get(dk);
                double k = kDe(d, tm);
                L.kb[j] = k;
                int sec = secEn(sb[dk], (int) Math.floor(k));
                if (sec >= 0 && sec < d.s.secK.length) L.parte[j] = d.s.secK[sec];
                L.canta[j] = !d.s.inst && d.s.cantaEn(Math.floor(k), Math.floor(k) + 1, false);
            }
            int q = L.bandaEn(tm);
            if (q >= 0) { L.banda[j] = bs.get(q).parte; L.bq[j] = q; }
            L.sube[j] = L.subeEn(tm);
            double[] x = L.en(tm);
            L.e[j] = x[0]; L.gl[j] = x[1];
        }
        return L;
    }

    /** La media de potencia (dB) de los compases [a, b) de la línea (-90 si no hay). */
    static double pmean(double[] e, int a, int b) {
        a = Math.max(0, a); b = Math.min(e.length, b);
        if (b <= a) return -90;
        double s = 0; for (int j = a; j < b; j++) s += Math.pow(10, e[j] / 10);
        return 10 * Math.log10(s / (b - a) + 1e-12);
    }

    // ======================================================================================== 2 · los momentos
    /**
     * Un momento fuerte: «entrada» (cuando entra la primera de verdad), «paso» (cuando entra la siguiente con un bucle, un
     * corte, un mashup o en una parte fuerte), «drop» (una parte fuerte que empieza: la de la banda o la de la canción) o
     * «vuelta» (el drop que vuelve después de un respiro o una rotura). Dónde cae (s), en qué canción y en qué compás de su
     * trozo; si llega con algo que sube, cuánto sube (dB: sus 4 compases frente a los 2 de antes) y si es un pico.
     */
    static final class Momento {
        final String tipo; final double t; final int pista, compas, paso;
        int j; boolean sube, drop, pico, banda; double contraste, golpe;
        Momento(String tipo, double t, int pista, int compas, int paso) { this.tipo = tipo; this.t = t; this.pista = pista; this.compas = compas; this.paso = paso; }
        /**
         * Si se nota: sus graves pegan o (sin la banda) sube lo bastante. Con la banda, solo sus graves: medido en canciones
         * de verdad, lo fuerte (LUFS) de un remix con su banda casi no cambia entre la subida y el drop (la canción sigue
         * igual de fuerte y el total lleva su compresor); lo que se nota es que vuelven su bombo y su bajo.
         */
        boolean fuerte() { return golpe >= GOLPE || (!banda && contraste >= CONTRASTE); }
        int prio() { return tipo.equals("entrada") ? 0 : tipo.equals("vuelta") ? 1 : tipo.equals("drop") ? 2 : 3; }
        String json() {
            return String.format(Locale.US, "{\"t\":\"%s\",\"s\":%.1f,\"sube\":%b,\"dB\":%.1f,\"golpe\":%.1f,\"pico\":%b}", tipo, t, sube, contraste, golpe, pico);
        }
    }

    static boolean entraFuerte(NovaRemix.Song s) { int j = s.secAt(s.body); return j >= 0 && j < s.secK.length && NovaRemix.Frases.fuerte(s.secK[j]); }

    static List<Momento> momentos(NovaRemix.Plan p, Linea L) {
        NovaRemix.Renderer r = L.r;
        int nd = r.decks.size();
        List<Momento> c = new ArrayList<>();
        if (nd == 0) return c;
        c.add(new Momento("entrada", r.manda[0], 0, 0, -1));
        // los pasos fuertes
        for (int i = 1; i < nd && i - 1 < p.trans.length; i++) {
            int tr = p.trans[i - 1];
            NovaRemix.Deck d = r.decks.get(i);
            boolean fuerte = entraFuerte(d.s);
            if (tr == NovaRemix.ROLL || tr == NovaRemix.CORTE || tr == NovaRemix.MASHUP || fuerte) {
                Momento m = new Momento("paso", d.outBar(d.s.body), i, 0, i - 1);
                // (un bucle o un corte son un drop; un fundido o un filtro, aunque entre en su estribillo, son suaves a propósito)
                m.drop = tr == NovaRemix.ROLL || tr == NovaRemix.CORTE;
                c.add(m);
            }
        }
        // (8.3 · con «menos es más» la banda no toca los drops de las canciones: entonces mandan los de cada canción)
        List<NovaSynth.Sonido> bs = new ArrayList<>();
        boolean porBanda = false;
        if (p.banda) for (NovaSynth.Sonido so : p.sonidos) if (so.banda() && so.t.equals("bajo") && so.pista >= 0 && so.pista < nd) { bs.add(so); if (so.parte.equals("drop")) porBanda = true; }
        if (p.banda && (p.mv < 1 || porBanda)) {
            // los drops de la banda: donde su bajo pasa a «drop» (si venía de un respiro, «vuelta»)
            final NovaRemix.Renderer rr = r;
            bs.sort((a, b) -> Double.compare(ini(rr, a), ini(rr, b)));
            String prev = null;
            for (NovaSynth.Sonido so : bs) {
                if (so.parte.equals("drop") && prev != null && !prev.equals("drop"))
                    c.add(new Momento(prev.equals("paron") ? "vuelta" : "drop", ini(r, so), so.pista, Math.round(so.compas), -1));
                prev = so.parte;
            }
        } else {
            // sin banda: las partes fuertes de cada canción dentro de su trozo
            for (int i = 0; i < nd; i++) {
                NovaRemix.Deck d = r.decks.get(i);
                for (int k : NovaRemix.fuertesDentro(d.s)) c.add(new Momento("drop", d.outBar(d.s.body + k), i, k, -1));
            }
        }
        // la vuelta de cada rotura
        for (NovaRemix.Arreglo ar : p.arreglos) if (ar.t.equals("rotura") && ar.pista >= 0 && ar.pista < nd) {
            NovaRemix.Deck d = r.decks.get(ar.pista);
            c.add(new Momento("vuelta", d.outBarF(d.s.body + ar.compas + ar.compases), ar.pista, Math.round(ar.compas + ar.compases), -1));
        }
        // por orden; dos a menos de 6 compases son el mismo momento (se queda el más importante)
        c.sort((a, b) -> a.t != b.t ? Double.compare(a.t, b.t) : a.prio() - b.prio());
        List<Momento> out = new ArrayList<>();
        for (Momento m : c) {
            int j = L.j(m.t + 0.25 * L.bar);
            if (j < 2 || j > L.n - 5) continue;
            Momento last = out.isEmpty() ? null : out.get(out.size() - 1);
            if (last != null && m.t - last.t < 6 * L.bar) { if (m.prio() < last.prio()) out.set(out.size() - 1, m); continue; }
            out.add(m);
        }
        for (Momento m : out) {
            // (lo de antes y lo de después, en compases de su canción y desde donde cae de verdad: la rejilla de la línea va
            // al ritmo común y desde el principio, y una canción puede ir a su ritmo o caer unos milisegundos antes)
            double bd = 4 * r.decks.get(Math.max(0, Math.min(nd - 1, m.pista))).beatSec;
            m.j = L.j(m.t + 0.25 * Math.min(bd, L.bar));
            boolean s = false; for (int q = 0; q < 16 && !s; q++) s = L.subeEn(m.t - (q + 0.5) * bd / 4);
            m.sube = s;
            m.contraste = L.media(m.t, 4 * bd, bd, 0) - L.media(m.t - 2 * bd, 2 * bd, bd, 0);
            m.golpe = L.media(m.t, 2 * bd, bd, 1) - L.media(m.t - bd, bd, bd, 1);
            m.banda = L.bandaEn(m.t + 0.5 * bd) >= 0;
            if (!m.tipo.equals("paso")) m.drop = true;
            m.pico = m.drop || m.fuerte();
        }
        return out;
    }
    private static double ini(NovaRemix.Renderer r, NovaSynth.Sonido so) { NovaRemix.Deck d = r.decks.get(so.pista); return d.outBarF(d.s.body + so.compas); }

    /** Los respiros de la banda (sus «paron»): {primer compás, compás en que acaba, lo que baja (dB), lo que bajan sus graves (dB)} en la línea. */
    static List<double[]> respiros(Linea L) {
        List<double[]> o = new ArrayList<>();
        for (int j = 0; j < L.n; ) {
            if (!"paron".equals(L.banda[j])) { j++; continue; }
            int a = j; while (j < L.n && "paron".equals(L.banda[j]) && L.deck[j] == L.deck[a]) j++;
            o.add(new double[] { a, j, pmean(L.e, a - 4, a) - pmean(L.e, a, j), pmean(L.gl, a - 4, a) - pmean(L.gl, a, j) });
        }
        return o;
    }

    // ======================================================================================== 3 · la variedad y la huella
    /** Lo que suena en el compás k (desde su trozo) de la canción i del plan, en una firma: si dos compases la tienen igual, suenan igual. */
    static String compas(NovaRemix.Plan p, int i, int k) {
        NovaRemix.Song s = p.order.get(i);
        StringBuilder b = new StringBuilder();
        int kb = s.body + k, sec = s.secAt(kb);
        b.append(s.id).append(':').append(sec >= 0 && sec < s.secK.length ? s.secK[sec] : -1).append(':');
        if (s.acK.length > 0) for (int q = 0; q < 4; q++) b.append(s.acordeEn(s.tBar(kb + q / 4.0) + 0.05)).append(',');
        else b.append('b').append(kb);
        b.append(s.inst ? "i" : s.cantaEn(kb, kb + 1, false) ? "v" : "-");
        for (NovaSynth.Sonido so : p.sonidos) {
            if (so.pista != i || so.compas >= k + 1 || so.compas + so.compases <= k) continue;
            if (so.banda()) {
                double u = k - so.compas;
                b.append('|').append(so.t).append(so.parte).append(so.var).append('a').append(so.alt).append('e').append(Math.round(NovaBanda.energia(so, u + 0.5) * 4))
                    .append('c').append(Math.floorMod(so.compas0 + (int) Math.round(u), 8)).append('v').append(Math.round(so.vol * 20));
            } else if (so.compas >= k) b.append('|').append(so.t).append('@').append(Math.round((so.compas - k) * 4));
        }
        for (NovaFx.Spec f : p.fxDe(i)) for (float[] c : f.c.values()) {
            float lo = Float.MAX_VALUE, hi = -Float.MAX_VALUE;
            for (int q = 0; q + 1 < c.length; q += 2) { lo = Math.min(lo, c[q]); hi = Math.max(hi, c[q]); }
            if (lo < k + 1 && hi > k) { b.append("|fx").append(f.t); break; }
        }
        for (NovaRemix.Arreglo ar : p.arreglos) if (ar.pista == i && ar.compas < k + 1 && ar.compas + ar.compases > k) b.append("|ar").append(ar.t);
        return b.toString();
    }

    /** Cuenta los bloques de 8 compases (desde el principio de cada trozo) y los que suenan igual que otros dos de antes: {canción, desde, hasta, vez}. */
    static void bloques(NovaRemix.Plan p, Ficha f) {
        Map<String, Integer> visto = new HashMap<>();
        for (int i = 0; i < p.order.size(); i++) {
            NovaRemix.Song s = p.order.get(i);
            for (int k0 = 0; k0 + 4 <= s.len; k0 += 8) {
                int k1 = Math.min(s.len, k0 + 8);
                StringBuilder h = new StringBuilder().append(k1 - k0);
                for (int k = k0; k < k1; k++) h.append('#').append(compas(p, i, k));
                int v = visto.merge(h.toString(), 1, Integer::sum);
                f.bloques++;
                if (v > VECES) { f.repetidos++; f.rep.add(new int[] { i, k0, k1, v }); }
            }
        }
    }

    /**
     * La huella del remix, para compararlo con los últimos: «1|personalidad|estilo|canciones|forma|pasos|dados|cuáles». La
     * forma, una letra cada 8 compases (I intro, G groove o estrofa, S subida, D drop o estribillo, P respiro, F final);
     * los pasos, una letra cada uno; los dados de su banda (kit, bajo, acordes, melodía) y la suma de las canciones.
     */
    static String huella(NovaRemix.Plan p, Linea L) {
        StringBuilder forma = new StringBuilder();
        for (int j = 0; j < L.n; j += 8) {
            int[] c = new int[6];
            for (int q = j; q < Math.min(L.n, j + 8); q++) c[letra(L, q)]++;
            int b = 0; for (int q = 1; q < 6; q++) if (c[q] > c[b]) b = q;
            forma.append("IGSDPF".charAt(b));
        }
        StringBuilder pasos = new StringBuilder();
        for (int t : p.trans) pasos.append("fbelcpmxds".charAt(Math.max(0, Math.min(9, t))));
        String dados = "-";
        for (NovaSynth.Sonido so : p.sonidos) if (so.banda() && p.genero >= 0) { NovaBanda.Dados d = new NovaBanda.Dados(p.genero, so.var); dados = "" + d.kit + d.bajo + d.acorde + d.melodia; break; }
        long hs = 0; final List<NovaRemix.Song> unas = NovaRemix.unas(p.order);
        for (NovaRemix.Song s : unas) hs += s.id.hashCode() & 0xffffffffL;
        return "1|" + p.perso + "|" + p.style + "|" + unas.size() + "|" + forma + "|" + pasos + "|" + dados + "|" + Long.toHexString(hs);
    }
    private static int letra(Linea L, int j) {
        String b = L.banda[j];
        if (b != null) switch (b) { case "intro": return 0; case "groove": return 1; case "subida": return 2; case "drop": return 3; case "paron": return 4; default: return 5; }
        if (L.deck[j] < 0) return 0;
        switch (L.parte[j]) {
            case NovaRemix.Frases.INTRO: return 0;
            case NovaRemix.Frases.SUBIDA: return 2;
            case NovaRemix.Frases.ESTRIBILLO: case NovaRemix.Frases.DROP: return 3;
            case NovaRemix.Frases.FINAL: return 5;
            default: return 1;
        }
    }
    /** Lo que se parecen dos huellas (0 a 1). */
    static double parecido(String a, String b) {
        String[] x = a.split("\\|", -1), y = b.split("\\|", -1);
        if (x.length < 8 || y.length < 8 || !x[0].equals(y[0])) return 0;
        double s = 0;
        if (x[1].equals(y[1]) && x[2].equals(y[2])) s += 0.2;
        s += 0.35 * sim(x[4], y[4]);
        s += 0.15 * (x[5].isEmpty() && y[5].isEmpty() ? 1 : sim(x[5], y[5]));
        if (x[6].equals("-") || y[6].equals("-")) s += x[6].equals(y[6]) ? 0.15 : 0;
        else { int k = 0, n = Math.min(x[6].length(), y[6].length()); for (int q = 0; q < n; q++) if (x[6].charAt(q) == y[6].charAt(q)) k++; s += 0.15 * k / Math.max(1, Math.max(x[6].length(), y[6].length())); }
        if (x[7].equals(y[7])) s += 0.15;
        return s;
    }
    /** 1 - la distancia de edición entre a y b, sobre la larga. */
    static double sim(String a, String b) {
        int n = a.length(), m = b.length();
        if (n == 0 && m == 0) return 1;
        int[] prev = new int[m + 1], cur = new int[m + 1];
        for (int j = 0; j <= m; j++) prev[j] = j;
        for (int i = 1; i <= n; i++) {
            cur[0] = i;
            for (int j = 1; j <= m; j++) cur[j] = Math.min(Math.min(cur[j - 1] + 1, prev[j] + 1), prev[j - 1] + (a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1));
            int[] t = prev; prev = cur; cur = t;
        }
        return 1 - prev[m] / (double) Math.max(n, m);
    }

    // ======================================================================================== 4 · la ficha
    /** Lo que Nova ve de una versión: lo creativo (con su nota de 0 a 1 en cada cosa), lo técnico del plan y sus puntos (0 a 100). */
    static final class Ficha {
        long semilla; double dura; boolean calma;
        int drops, conSubida, fuertes, respiros, respirosOk, bloques, repetidos, picos;
        double contraste, primero, hueco, parecido;
        int fueraCompas, fueraTono, sobreVoz, dosVoces;
        double progresion, variedad, momentos, identidad, creativa, tecnica, puntos;
        String huella = "";
        Linea linea; List<Momento> mom = new ArrayList<>(); final List<int[]> rep = new ArrayList<>(); List<double[]> resp = new ArrayList<>();
        double[] hueco2;
        /** (8.2 beta 4) la línea del remix por secciones: para dibujarla, para su ficha y para retocarla */
        List<Seccion> secs = new ArrayList<>();
        String json() {
            StringBuilder b = new StringBuilder();
            b.append(String.format(Locale.US, "{\"semilla\":%d,\"puntos\":%.1f,\"creativa\":%.2f,\"tecnica\":%.2f,\"progresion\":%.2f,\"variedad\":%.2f,\"momentos\":%.2f,\"identidad\":%.2f",
                semilla, puntos, creativa, tecnica, progresion, variedad, momentos, identidad));
            b.append(String.format(Locale.US, ",\"drops\":%d,\"conSubida\":%d,\"fuertes\":%d,\"contraste\":%.1f,\"respiros\":%d,\"respirosOk\":%d,\"bloques\":%d,\"repetidos\":%d,\"picos\":%d,\"primero\":%.1f,\"hueco\":%.1f,\"parecido\":%.2f",
                drops, conSubida, fuertes, contraste, respiros, respirosOk, bloques, repetidos, picos, primero, hueco, parecido));
            b.append(String.format(Locale.US, ",\"fueraCompas\":%d,\"fueraTono\":%d,\"sobreVozPlan\":%d,\"dosVocesPlan\":%d,\"calma\":%b,\"huella\":\"%s\",\"lista\":[",
                fueraCompas, fueraTono, sobreVoz, dosVoces, calma, huella.replace("\"", "'")));
            for (int k = 0; k < mom.size(); k++) { if (k > 0) b.append(','); b.append(mom.get(k).json()); }
            return b.append("]}").toString();
        }
    }

    /** Mira el plan p (sin tocarlo): su ficha, comparándolo con las huellas de tus últimos remixes (hist; puede ser null). */
    static Ficha mira(NovaRemix.Plan p, List<String> hist) {
        Ficha f = new Ficha();
        f.semilla = p.seed;
        f.calma = p.style == NovaRemix.CHILL || NovaRemix.fam(p.perso) == NovaRemix.AMBIENT;
        Linea L = linea(p);
        f.linea = L;
        f.secs = secciones(L);
        f.dura = L.r.total / (double) SR;
        f.mom = momentos(p, L);
        double sc = 0; List<Double> pk = new ArrayList<>();
        for (Momento m : f.mom) {
            if (m.drop) { f.drops++; if (m.sube) f.conSubida++; if (m.fuerte()) f.fuertes++; sc += m.contraste; }
            if (m.pico) pk.add(m.t);
        }
        f.contraste = f.drops > 0 ? sc / f.drops : 0;
        f.picos = pk.size();
        int nd = L.r.decks.size();
        double end = nd > 0 ? L.r.acaba[nd - 1] : f.dura;
        if (pk.isEmpty()) { f.primero = f.dura; f.hueco = end; f.hueco2 = new double[] { 0, end }; }
        else {
            f.primero = pk.get(0);
            for (int k = 1; k <= pk.size(); k++) {
                double a = pk.get(k - 1), b = k < pk.size() ? pk.get(k) : end;
                if (b - a > f.hueco) { f.hueco = b - a; f.hueco2 = new double[] { a, b }; }
            }
        }
        f.resp = respiros(L);
        for (double[] x : f.resp) { f.respiros++; if (x[2] >= RESPIRO || x[3] >= RESPIRO_GRAVES) f.respirosOk++; }
        bloques(p, f);
        f.huella = huella(p, L);
        if (hist != null) for (String h : hist) if (h != null && !h.isEmpty()) f.parecido = Math.max(f.parecido, parecido(f.huella, h));
        tecnica(p, f);
        puntua(f, 0, Double.NaN);
        return f;
    }

    /** Lo técnico que se ve en el plan: golpes fuera de su compás, colchones y arpegios fuera de tono, redobles y bucles sobre una voz y compases con dos voces en los fundidos. */
    static void tecnica(NovaRemix.Plan p, Ficha f) {
        int n = p.order.size();
        for (NovaSynth.Sonido so : p.sonidos) {
            if (so.banda() || so.pista < 0 || so.pista >= n) continue;
            if ((so.t.equals("golpe") || so.t.equals("caida")) && Math.abs(so.compas - Math.round(so.compas)) > 0.01) f.fueraCompas++;
            if ((so.t.equals("colchon") || so.t.equals("arpegio")) && fueraDeTono(p, so)) f.fueraTono++;
        }
        for (NovaRemix.Arreglo ar : p.arreglos) {
            if (!ar.t.equals("variacion") || ar.pista < 0 || ar.pista >= n) continue;
            NovaRemix.Song s = p.order.get(ar.pista);
            if (s.cantaEn(s.body + ar.compas, s.body + ar.compas + ar.compases, false)) f.sobreVoz++;
        }
        for (int i = 0; i < p.trans.length && i + 1 < n; i++) {
            boolean quita = p.stems && i < p.vz.length && p.vz[i] == 1;
            if (p.trans[i] == NovaRemix.ROLL && !quita) {
                NovaRemix.Song a = p.order.get(i); int x = Math.max(1, p.xBars[i]); double fin = a.body + a.len;
                if (a.cantaEn(fin - x, fin, false)) f.sobreVoz++;
            }
            if ((p.trans[i] == NovaRemix.BLEND || p.trans[i] == NovaRemix.FILTRO) && !quita) f.dosVoces += NovaRemix.dosVoces(p.order.get(i), p.order.get(i + 1), p.xBars[i]);
        }
    }
    /** Si un colchón o un arpegio de Nova no casa con el acorde que suena donde empieza. */
    static boolean fueraDeTono(NovaRemix.Plan p, NovaSynth.Sonido so) {
        if (so.tono < 0 || so.pista < 0 || so.pista >= p.order.size()) return false;
        NovaRemix.Song s = p.order.get(so.pista);
        if (s.acK.length == 0) return false;
        int c = s.acordeEn(s.tBar(s.body + so.compas) + 0.1);
        return c >= 0 && !NovaRemix.diatonico(so.tono, NovaRemix.shiftChord(c, s.fit ? s.shift : 0));
    }

    static double clamp(double x) { return Math.max(0, Math.min(1, x)); }

    /**
     * Los puntos: progresión (35 %: drops con su subida y que se notan, y respiros que bajan), variedad (25 %), momentos
     * (25 %) e identidad (15 %) hacen la nota creativa; con lo técnico, 65 y 35 (con pruebas cortas: 45, 25 y 30 lo que
     * sonó en ellas). Cada corrección quita medio punto (hasta 4): lo que salió bien sin corregir, mejor.
     */
    static void puntua(Ficha f, int correcciones, double pruebas) {
        if (f.calma) f.progresion = f.drops == 0 ? 1 : f.fuertes / (double) f.drops;
        else {
            double pr = f.drops == 0 ? 0.5 : (0.6 * f.conSubida + 0.4 * f.fuertes) / f.drops;
            double rs = f.respiros == 0 ? 1 : f.respirosOk / (double) f.respiros;
            f.progresion = 0.85 * pr + 0.15 * rs;
        }
        f.variedad = f.bloques == 0 ? 1 : clamp(1 - 3.0 * f.repetidos / f.bloques);
        f.momentos = f.calma ? 1 : clamp(1 - 0.5 * clamp((f.hueco - HUECO) / 120) - 0.5 * clamp((f.primero - PRIMERO) / 60));
        f.identidad = clamp(1 - Math.max(0, f.parecido - 0.6) / 0.4);
        f.creativa = 0.35 * f.progresion + 0.25 * f.variedad + 0.25 * f.momentos + 0.15 * f.identidad;
        f.tecnica = clamp(1 - 0.15 * f.fueraCompas - 0.1 * f.fueraTono - 0.25 * f.sobreVoz - 0.05 * f.dosVoces);
        double pen = Math.min(4, 0.5 * correcciones);
        f.puntos = Double.isNaN(pruebas) ? 100 * (0.35 * f.tecnica + 0.65 * f.creativa) - pen : 100 * (0.25 * f.tecnica + 0.45 * f.creativa + 0.30 * pruebas) - pen;
    }

    // ======================================================================================== 5 · las correcciones
    /** Una versión: su semilla, su plan (que se corrige), su ficha, lo que ha corregido (para decírtelo) y lo que ha probado en corto. */
    static final class Version {
        final long semilla; final NovaRemix.Plan plan; Ficha f; int num; double puntosPlan;
        final List<String> corr = new ArrayList<>(); final Set<String> hechas = new HashSet<>();
        final List<Prueba> pruebas = new ArrayList<>();
        double nota = Double.NaN;
        Version(long semilla, NovaRemix.Plan plan) { this.semilla = semilla; this.plan = plan; }
        void puntua() { NovaQC.puntua(f, corr.size(), nota); }
    }

    /** Corrige lo que se ve en su ficha (lo que se pueda; cada cosa una sola vez): cuántas ha cambiado. */
    static int corrige(Version v) {
        NovaRemix.Plan p = v.plan; Ficha f = v.f;
        int k = 0;
        if (!f.calma) for (Momento m : f.mom) {
            if (!m.drop) continue;
            if (!m.sube) { if (subida(p, v, m)) k++; }
            else if (!m.fuerte()) { if (vacia(p, v, m, false)) k++; }
        }
        for (double[] x : f.resp) if (x[2] < RESPIRO && x[3] < RESPIRO_GRAVES && respiro(p, v, f.linea, x)) k++;
        if (!f.rep.isEmpty() && varia(p, v, f)) k++;
        if (!f.calma && f.hueco > HUECO && f.hueco2 != null && rellena(p, v, f)) k++;
        if (afina(p, v)) k++;
        return k;
    }

    static String mmss(double s) { int x = (int) Math.round(Math.max(0, s)); return x / 60 + ":" + String.format(Locale.US, "%02d", x % 60); }

    /** Pone un efecto de Nova en la canción i, después de los suyos y antes de los tuyos. */
    static void pon(NovaRemix.Plan p, int i, NovaFx.Spec s) {
        while (p.fx.size() <= i) p.fx.add(new ArrayList<>());
        List<NovaFx.Spec> l = p.fx.get(i);
        int at = 0; for (int q = 0; q < l.size(); q++) if ("nova".equals(l.get(q).quien)) at = q + 1;
        l.add(at, s);
    }
    /** Si hay un sonido de Nova (no de la banda) de tipo t en la canción i, en el compás c. */
    static boolean hay(NovaRemix.Plan p, String t, int i, double c) { for (NovaSynth.Sonido so : p.sonidos) if (!so.banda() && so.pista == i && so.t.equals(t) && Math.abs(so.compas - c) < 0.01) return true; return false; }
    /** Si la banda toca algo en la canción i entre los compases k0 y k1 (desde su trozo). */
    static boolean hayBanda(NovaRemix.Plan p, int i, double k0, double k1) { for (NovaSynth.Sonido so : p.sonidos) if (so.banda() && so.pista == i && so.compas < k1 && so.compas + so.compases > k0) return true; return false; }
    /** Si en [k0, k1) de la canción i la banda toca entera (su bajo lo cubre todo) y solo en esas partes. */
    static boolean soloBanda(NovaRemix.Plan p, int i, int k0, int k1, String... partes) {
        boolean[] cub = new boolean[Math.max(0, k1 - k0)];
        for (NovaSynth.Sonido so : p.sonidos) {
            if (!so.banda() || so.pista != i || so.compas >= k1 || so.compas + so.compases <= k0) continue;
            if (!Arrays.asList(partes).contains(so.parte)) return false;
            if (so.t.equals("bajo")) for (int k = Math.max(k0, Math.round(so.compas)); k < Math.min(k1, Math.round(so.compas + so.compases)); k++) cub[k - k0] = true;
        }
        for (boolean b : cub) if (!b) return false;
        return cub.length > 0;
    }

    /** Un sonido de la banda solo hasta el compás k (de su canción): lo de antes, igual que sonaría. */
    static NovaSynth.Sonido hasta(NovaSynth.Sonido s, int k) {
        NovaSynth.Sonido c = s.copia();
        int keep = Math.round(k - s.compas);
        if (keep <= 0 || keep >= s.compases) return c;
        c.compases = keep;
        c.energia2 = (float) (s.energia + (s.energia2 - s.energia) * keep / Math.max(1f, s.compases));
        if (s.ac != null) c.ac = Arrays.copyOf(s.ac, Math.min(s.ac.length, keep * 4));
        return c;
    }
    /** Parte los sonidos de la banda de la canción i en k0 y k1 (compases desde su trozo): devuelve los que quedan dentro. */
    static List<NovaSynth.Sonido> trocea(NovaRemix.Plan p, int i, int k0, int k1) {
        List<NovaSynth.Sonido> dentro = new ArrayList<>(), nueva = new ArrayList<>();
        for (NovaSynth.Sonido so : p.sonidos) {
            if (!so.banda() || so.pista != i || so.compas >= k1 || so.compas + so.compases <= k0) { nueva.add(so); continue; }
            NovaSynth.Sonido x = so;
            if (x.compas < k0) { nueva.add(hasta(x, k0)); x = NovaRemix.desde(x, k0); }
            if (x.compas + x.compases > k1) { nueva.add(NovaRemix.desde(x, k1)); x = hasta(x, k1); }
            nueva.add(x); dentro.add(x);
        }
        p.sonidos.clear(); p.sonidos.addAll(nueva);
        return dentro;
    }
    /**
     * La banda de la canción i en [k0, k1): cada capa que lo cubre entero, en una sola pieza (así, una subida de 4 compases
     * deja su hueco antes del drop), con esa parte, de la energía e0 a e1 y empezando su papel en compas0.
     */
    static boolean reparte(NovaRemix.Plan p, int i, int k0, int k1, String parte, float e0, float e1, int compas0) {
        List<NovaSynth.Sonido> in = trocea(p, i, k0, k1);
        if (in.isEmpty()) return false;
        Map<String, List<NovaSynth.Sonido>> por = new LinkedHashMap<>();
        for (NovaSynth.Sonido so : in) por.computeIfAbsent(so.t, x -> new ArrayList<>()).add(so);
        for (List<NovaSynth.Sonido> l : por.values()) {
            l.sort((a, b) -> Float.compare(a.compas, b.compas));
            boolean entera = Math.round(l.get(0).compas) == k0;
            for (int q = 1; q < l.size() && entera; q++) if (Math.round(l.get(q).compas) != Math.round(l.get(q - 1).compas + l.get(q - 1).compases)) entera = false;
            NovaSynth.Sonido u0 = l.get(l.size() - 1);
            entera = entera && Math.round(u0.compas + u0.compases) == k1;
            if (entera && l.size() > 1) {
                NovaSynth.Sonido u = l.get(0).copia();
                u.compas = k0; u.compases = k1 - k0;
                byte[] ac = new byte[(k1 - k0) * 4]; int at = 0;
                for (NovaSynth.Sonido x : l) {
                    int len = Math.round(x.compases) * 4;
                    if (x.ac != null) System.arraycopy(x.ac, 0, ac, at, Math.min(x.ac.length, Math.min(len, ac.length - at)));
                    else Arrays.fill(ac, at, Math.min(ac.length, at + len), (byte) -1);
                    at += len;
                }
                u.ac = ac;
                for (Iterator<NovaSynth.Sonido> it = p.sonidos.iterator(); it.hasNext(); ) { NovaSynth.Sonido y = it.next(); for (NovaSynth.Sonido x : l) if (y == x) { it.remove(); break; } }
                p.sonidos.add(u);
                l.clear(); l.add(u);
            }
            for (NovaSynth.Sonido x : l) {
                double a = (x.compas - k0) / (double) (k1 - k0), b = (x.compas + x.compases - k0) / (double) (k1 - k0);
                x.parte = parte; x.energia = (float) (e0 + (e1 - e0) * a); x.energia2 = (float) (e0 + (e1 - e0) * b);
                x.compas0 = compas0 + Math.round(x.compas - k0);
            }
        }
        return true;
    }

    /** Lo de antes de un momento: la canción y el compás desde los que hay sitio (lo de antes de un trozo es de la anterior). */
    private static int[] antes(NovaRemix.Plan p, Momento m, int bars) {
        int i = m.pista, c = m.compas;
        if (c - bars < 0 && i > 0) { i--; c = p.order.get(i).len + c; }
        NovaRemix.Song s = p.order.get(i);
        int lo = i == 0 ? -s.pre - p.introBanda : 0;
        return new int[] { i, c, lo };
    }

    /** Un drop que entra sin avisar: su subida (la de la banda; si no, la de Nova con su redoble; si no, un filtro que sube). */
    static boolean subida(NovaRemix.Plan p, Version v, Momento m) {
        if (!v.hechas.add("subida@" + m.pista + "@" + m.compas)) return false;
        int[] a = antes(p, m, 2); int i = a[0], c = a[1];
        if (c - 2 < a[2]) return false;
        String cuando = mmss(m.t);
        if (p.banda && hayBanda(p, i, c - 2, c)) {
            reparte(p, i, c - 2, c, "subida", 0.75f, 1f, 0);
            v.corr.add("El drop de " + cuando + " entraba sin avisar: he puesto a mi banda a subir antes");
            return true;
        }
        if (p.novaSynth) {
            NovaRemix.Song s = p.order.get(i);
            int k = s.keyOut;
            p.sonidos.add(new NovaSynth.Sonido("subida", i, c - 2, 2, 0.34f, k));
            // (el redoble, solo si en ese compás no canta: no se pone encima de una voz)
            boolean red = !s.cantaEn(s.body + c - 1, s.body + c, true);
            if (red) p.sonidos.add(new NovaSynth.Sonido("redoble", i, c - 1, 1, 0.3f, k));
            if (!hay(p, "golpe", m.pista, m.compas)) p.sonidos.add(new NovaSynth.Sonido("golpe", m.pista, m.compas, 2, 0.5f, p.order.get(m.pista).keyOut));
            v.corr.add("El drop de " + cuando + " entraba sin avisar: le he puesto una subida" + (red ? " y un redoble" : ""));
            return true;
        }
        if (p.novaFx) {
            pon(p, i, new NovaFx.Spec("paso_alto").p("frec", 20).p("reso", 0.3f).c("frec", c - 2, 20, c - 0.05f, 600, c, 20).nova());
            v.corr.add("El drop de " + cuando + " entraba sin avisar: le he puesto un filtro que sube");
            return true;
        }
        return false;
    }

    /** Un drop que no se nota: se vacía lo de antes (con la banda, una subida de 4 compases que acaba sin bombo ni bajo; a la canción, un filtro que le quita los graves). */
    static boolean vacia(NovaRemix.Plan p, Version v, Momento m, boolean oido) {
        if (!v.hechas.add("vacia@" + m.pista + "@" + m.compas)) return false;
        int[] a = antes(p, m, 4); int i = a[0], c = a[1];
        boolean algo = false;
        int k0 = Math.max(a[2], c - 4);
        if (p.banda && c - k0 >= 2 && hayBanda(p, i, k0, c)) algo = reparte(p, i, k0, c, "subida", 0.6f, 1f, 0);
        if (p.novaFx && c - 2 >= a[2]) { pon(p, i, new NovaFx.Spec("paso_alto").p("frec", 20).p("reso", 0.3f).c("frec", c - 2, 20, c - 0.05f, 700, c, 20).nova()); algo = true; }
        if (algo) v.corr.add((oido ? "Al probarlo, el drop de " : "El drop de ") + mmss(m.t) + " no se notaba: he vaciado los compases de antes para que entre con más fuerza");
        return algo;
    }

    /** Un respiro que casi no se nota: la canción se aparta (si canta, bajando sus graves y agudos; si no, con un filtro que se abre en la subida). */
    static boolean respiro(NovaRemix.Plan p, Version v, Linea L, double[] x) {
        if (!p.novaFx) return false;
        int j0 = (int) x[0], j1 = (int) x[1], dk = L.deck[j0];
        if (dk < 0 || Double.isNaN(L.kb[j0])) return false;
        NovaRemix.Song s = p.order.get(dk);
        int ca = (int) Math.round(L.kb[j0] - s.body), cb = ca + (j1 - j0);
        int js = j1; while (js < L.n && "subida".equals(L.banda[js]) && L.deck[js] == dk) js++;
        int cs = ca + (js - j0);
        if (!v.hechas.add("respiro@" + dk + "@" + ca)) return false;
        boolean canta = false; for (int j = j0; j < j1; j++) if (L.canta[j]) canta = true;
        if (canta) pon(p, dk, new NovaFx.Spec("eq").p("graves", 0).p("medios", 0).p("fmedios", 1000).p("agudos", 0)
            .c("graves", ca, 0, ca + 0.5f, -6, cb, -6, cs, 0).c("medios", ca, 0, ca + 0.5f, -3, cb, -3, cs, 0).c("agudos", ca, 0, ca + 0.5f, -5, cb, -5, cs, 0).nova());
        else pon(p, dk, new NovaFx.Spec("paso_bajo").p("frec", 20000).p("reso", 0.25f).c("frec", ca, 20000, ca + 1, 1500, cb, 1500, cs - 0.05f, 20000).nova());
        v.corr.add("El respiro de " + mmss(j0 * L.bar) + " casi no se notaba: " + (canta ? "ahora la canción se aparta un poco y la voz sigue delante" : "ahora la canción se apaga con un filtro y se abre en la subida"));
        return true;
    }

    /** Los bloques que ya han sonado igual dos veces: otra variante de la banda (o, sin banda, por turnos: un filtro que se abre, un arpegio o un eco). */
    static boolean varia(NovaRemix.Plan p, Version v, Ficha f) {
        int k = 0, kb = 0, q = 0;
        for (int[] b : f.rep) {
            int i = b[0], k0 = b[1], k1 = b[2];
            if (!v.hechas.add("varia@" + i + "@" + k0)) continue;
            NovaRemix.Song s = p.order.get(i);
            if (p.banda && hayBanda(p, i, k0, k1)) {
                int alt = 1 + ((b[3] - VECES - 1) / 2) % 2;
                for (NovaSynth.Sonido so : trocea(p, i, k0, k1)) so.alt = alt;
                kb++; continue;
            }
            boolean hecho = false;
            for (int t = 0; t < 3 && !hecho; t++) {
                int w = (q + t) % 3;
                if (w == 0 && p.novaFx) { pon(p, i, new NovaFx.Spec("paso_alto").p("frec", 20).p("reso", 0.3f).c("frec", k0 - 0.02f, 20, k0, 900, k0 + 2, 20).nova()); hecho = true; }
                else if (w == 1 && p.novaSynth && !f.calma && s.keyOut >= 0 && !p.banda) { p.sonidos.add(new NovaSynth.Sonido("arpegio", i, k0, k1 - k0, 0.2f, s.keyOut).forma(p.style == NovaRemix.ELECTRO ? "sierra" : "fm")); hecho = true; }
                else if (w == 2 && p.novaFx && !s.cantaEn(s.body + k1 - 1, s.body + k1, true)) {
                    pon(p, i, new NovaFx.Spec("ping_pong").p("tiempo", 0.75f).p("realim", 0.45f).p("tono", 6000).m(0).c("m", k1 - 1, 0, k1 - 0.5f, 0.35f, k1 - 0.02f, 0.35f, k1, 0).nova());
                    hecho = true;
                }
            }
            q++;
            if (hecho) k++;
        }
        if (kb > 0) v.corr.add("He cambiado mi banda en " + kb + (kb == 1 ? " bloque" : " bloques") + " de 8 compases que ya habían sonado igual dos veces (otro charles, otro bajo, otros golpes)");
        if (k > 0) v.corr.add("He variado " + k + (k == 1 ? " bloque" : " bloques") + " de 8 compases que ya habían sonado igual dos veces (un filtro que se abre, un arpegio o un eco)");
        return k + kb > 0;
    }

    /** Mucho rato sin un momento fuerte: a mitad, un respiro y una subida (con la banda) o una rotura (sin ella). */
    static boolean rellena(NovaRemix.Plan p, Version v, Ficha f) {
        Linea L = f.linea;
        double tc = (f.hueco2[0] + f.hueco2[1]) / 2;
        int j = L.j(tc), dk = L.deck[j];
        if (dk < 0 || Double.isNaN(L.kb[j])) return false;
        NovaRemix.Song s = p.order.get(dk);
        int c = (int) Math.round(L.kb[j] - s.body); c -= Math.floorMod(c, 4);
        if (!v.hechas.add("hueco@" + dk + "@" + c)) return false;
        String txt = "Pasaban " + mmss(f.hueco) + " sin un momento fuerte: he puesto ";
        // (8.3 · con «menos es más», donde la banda no toca la canción, como sin ella: una rotura)
        if (p.banda && (p.mv < 1 || (c - 8 >= 0 && c + 8 <= s.len && soloBanda(p, dk, c - 8, c + 8, "drop", "groove")))) {
            if (c - 8 < 0 || c + 8 > s.len || !soloBanda(p, dk, c - 8, c + 8, "drop", "groove")) return false;
            reparte(p, dk, c - 8, c - 4, "paron", 0.5f, 0.5f, 0);
            reparte(p, dk, c - 4, c, "subida", 0.6f, 1f, 0);
            reparte(p, dk, c, c + 8, "drop", 0.95f, 0.95f, 0);
            if (p.novaSynth && !hay(p, "golpe", dk, c)) p.sonidos.add(new NovaSynth.Sonido("golpe", dk, c, 2, 0.5f, s.keyOut));
            v.corr.add(txt + "un respiro y una subida antes de " + mmss(tc));
            return true;
        }
        if (!p.novaFx || c - 4 < 2 || c > s.len - 2) return false;
        int pz = NovaRemix.fam(p.perso);
        float c0 = c - 4, at = c;
        p.arreglos.add(new NovaRemix.Arreglo("rotura", dk, c0, 4));
        if (!p.pistas) pon(p, dk, new NovaFx.Spec("paso_alto").p("frec", 20).p("reso", 0.35f).c("frec", c0, 20, at - 0.05f, pz == NovaRemix.EDM ? 1200 : pz == NovaRemix.TECHNO ? 800 : 500, at, 20).nova());
        pon(p, dk, new NovaFx.Spec("reverb_sala").p("tamano", 0.65f).p("oscuro", 0.4f).m(0).c("m", c0, 0, at - 0.02f, 0.3f, at, 0).nova());
        if (p.novaSynth) {
            int k = s.keyOut;
            p.sonidos.add(new NovaSynth.Sonido("subida", dk, c0, 4, 0.3f, k));
            p.sonidos.add(new NovaSynth.Sonido("redoble", dk, at - 1, 1, 0.3f, k));
            if (!hay(p, "golpe", dk, at)) p.sonidos.add(new NovaSynth.Sonido("golpe", dk, at, 2, 0.5f, k));
            if (pz != NovaRemix.HOUSE) p.sonidos.add(new NovaSynth.Sonido("caida", dk, at, 1, 0.42f, k));
        }
        v.corr.add(txt + "una rotura (se queda sin graves, sube y vuelve de golpe) antes de " + mmss(tc));
        return true;
    }

    /** Los colchones y arpegios que no casan con los acordes, fuera; los golpes y caídas, en su compás. */
    static boolean afina(NovaRemix.Plan p, Version v) {
        int quita = 0, pone = 0;
        for (Iterator<NovaSynth.Sonido> it = p.sonidos.iterator(); it.hasNext(); ) {
            NovaSynth.Sonido so = it.next();
            if (so.banda()) continue;
            if ((so.t.equals("colchon") || so.t.equals("arpegio")) && fueraDeTono(p, so)) { it.remove(); quita++; }
            else if ((so.t.equals("golpe") || so.t.equals("caida")) && Math.abs(so.compas - Math.round(so.compas)) > 0.01) { so.compas = Math.round(so.compas); pone++; }
        }
        if (quita > 0) v.corr.add("He quitado " + quita + (quita == 1 ? " colchón o arpegio que no casaba" : " colchones o arpegios que no casaban") + " con los acordes de la canción");
        if (pone > 0) v.corr.add("He puesto " + pone + (pone == 1 ? " golpe" : " golpes") + " justo en su compás");
        return quita + pone > 0;
    }

    // ======================================================================================== 6 · las pruebas cortas
    /** Lo que se oyó en una prueba corta: lo fuerte antes y después (LUFS sin puerta), lo que sube, el pico, el reparto de graves y agudos en el drop y lo que la banda tapa a quien canta (dB). */
    static final class Prueba {
        final Momento m; boolean paso;
        double antes = -70, despues = -70, contraste, golpe, pico = -90, graves = Double.NaN, agudos = Double.NaN, tapa = Double.NaN, nota, ms;
        Prueba(Momento m) { this.m = m; }
        String json() {
            return String.format(Locale.US, "{\"que\":\"%s\",\"s\":%.1f,\"antes\":%.1f,\"despues\":%.1f,\"dB\":%.1f,\"golpe\":%.1f,\"pico\":%.1f,\"graves\":%s,\"agudos\":%s,\"tapa\":%s,\"nota\":%.2f,\"ms\":%.0f}",
                m.tipo, m.t, antes, despues, contraste, golpe, pico, n1(graves), n1(agudos), n1(tapa), nota, ms);
        }
    }
    static String n1(double x) { return Double.isNaN(x) ? "null" : String.format(Locale.US, "%.1f", x); }

    /** Los momentos clave que se prueban (hasta 3): la entrada, la primera vuelta (o un drop lejos de la entrada) y el primer paso que no es un mashup. */
    static List<Momento> claves(NovaRemix.Plan p, Ficha f) {
        Momento en = null, vu = null, dr = null, pa = null;
        for (Momento m : f.mom) {
            if (m.tipo.equals("entrada")) { if (en == null) en = m; }
            else if (m.tipo.equals("vuelta")) { if (vu == null) vu = m; }
            else if (m.tipo.equals("drop")) { if (dr == null && (en == null || m.t - en.t > 30)) dr = m; }
            else if (pa == null && m.paso >= 0 && m.paso < p.trans.length && p.trans[m.paso] != NovaRemix.MASHUP) pa = m;
        }
        List<Momento> o = new ArrayList<>();
        if (en != null) o.add(en);
        if (vu != null) o.add(vu); else if (dr != null) o.add(dr);
        if (pa != null) o.add(pa);
        return o;
    }

    /** Un trozo del plan para oír un momento de una sola canción: de unos 4 compases antes (los que hagan falta para su subida, hasta 8) a 5 después. */
    static final class Ventana { NovaRemix.Plan p; int c; }
    static Ventana ventana(NovaRemix.Plan full, Momento m) {
        int i = m.pista, c = m.compas;
        if (i < 0 || i >= full.order.size()) return null;
        NovaRemix.Song s0 = full.order.get(i);
        int lo = i == 0 ? -s0.pre - full.introBanda : 0;
        int B = 4;
        for (NovaSynth.Sonido so : full.sonidos) if (!so.banda() && so.pista == i && (so.t.equals("subida") || so.t.equals("arpegio") || so.t.equals("redoble"))
            && so.compas < c - B + 0.01 && so.compas >= c - 8 && so.compas + so.compases >= c - 0.01) B = Math.max(B, (int) Math.ceil(c - so.compas - 1e-6));
        B = Math.min(B, c - lo);
        int A = Math.min(5, s0.len - c);
        if (B < 2 || A < 2) return null;
        int w0 = c - B, w1 = c + A, shift;
        NovaRemix.Plan w = new NovaRemix.Plan();
        NovaRemix.Song s = s0.planned();
        if (w0 >= 0) { shift = w0; s.body = s0.body + w0; s.pre = 0; s.len = B + A; w.introBanda = 0; }
        else { shift = 0; s.pre = Math.min(s0.pre, -w0); w.introBanda = -w0 - s.pre; s.len = w1; }
        if (s.body - s.pre < 0 || s.body + s.len > s.bars()) return null;
        w.T = full.T; w.style = full.style; w.perSong = full.perSong; w.seed = full.seed; w.perso = full.perso; w.melodico = full.melodico;
        w.novaFx = full.novaFx; w.novaSynth = full.novaSynth; w.banda = full.banda; w.genero = full.genero; w.convierte = full.convierte; w.entrada = full.entrada;
        w.stems = false; w.pistas = false; w.master = false; w.outro = 0;
        w.order.add(s);
        w.trans = new int[0]; w.xBars = new int[0]; w.phrase = new boolean[0]; w.curves = new float[0][]; w.vz = new int[0]; w.paron = new boolean[0]; w.pt = new int[0];
        List<NovaFx.Spec> fx = new ArrayList<>(); for (NovaFx.Spec f : full.fxDe(i)) fx.add(f.mueve(-shift));
        w.fx.add(fx);
        w.fxTotal = new ArrayList<>(); for (NovaFx.Spec f : full.fxTotal) w.fxTotal.add(f.copia());
        for (NovaSynth.Sonido so : full.sonidos) {
            if (so.pista != i) continue;
            NovaSynth.Sonido x;
            if (so.banda()) {
                if (so.compas >= w1 || so.compas + so.compases <= w0) continue;
                x = so;
                if (x.compas < w0) x = NovaRemix.desde(x, w0);
                if (x.compas + x.compases > w1) x = hasta(x, w1);
                if (x == so) x = so.copia();
            } else {
                if (so.compas < w0 - 0.01 || so.compas >= w1) continue;
                x = so.copia();
            }
            x.pista = 0; x.compas -= shift;
            w.sonidos.add(x);
        }
        if (w.banda && NovaRemix.nBanda(w) == 0) w.banda = false;
        Ventana v = new Ventana(); v.p = w; v.c = c - shift;
        return v;
    }

    /** La potencia media (LUFS sin puerta: aquí cuenta también lo que se vacía) de los trozos de 100 ms [a, b) de un medidor. */
    static double sinPuerta(NovaFx.Medidor m, int a, int b) {
        a = Math.max(0, a); b = Math.min(m.ne, b);
        if (b <= a) return -70;
        double s = 0; for (int k = a; k < b; k++) s += m.e[k];
        return Math.max(-70, -0.691 + 10 * Math.log10(s / (b - a) + 1e-20));
    }

    /**
     * Prueba en corto el momento m del plan: lo toca de verdad (unos compases, en crudo, sin separar pistas ni voz de Nova)
     * y lo mide: lo fuerte de los 2 compases de antes y de los 4 de después, el pico, el reparto de graves y agudos del drop
     * y, con la banda, lo que sus medios tapan a quien canta. Los pasos, con «escuchar el paso» (preview). null si no se puede.
     */
    static Prueba prueba(NovaRemix.Plan full, Momento m, NovaAudioEngine.DecoderFactory fac) throws Exception {
        long t0 = System.currentTimeMillis();
        boolean comoPaso = m.paso >= 0 || (m.pista > 0 && m.compas < 2);
        int pi = m.paso >= 0 ? m.paso : m.pista - 1;
        NovaRemix.Plan w; int c;
        if (comoPaso) {
            if (pi < 0 || pi + 1 >= full.order.size()) return null;
            w = NovaRemix.preview(full, pi);
            w.stems = false; w.pistas = false; w.vz = new int[1]; w.pt = new int[1];
            c = Math.max(0, m.compas);
        } else {
            Ventana v = ventana(full, m);
            if (v == null) return null;
            w = v.p; c = v.c;
        }
        w.master = false;
        final NovaRemix.Renderer r = new NovaRemix.Renderer(w, fac, new NovaRemix.Voices());
        r.crudo = true;
        NovaRemix.Deck d = r.decks.get(comoPaso ? 1 : 0);
        final double tm = d.outBarF(d.s.body + c), bar = 4 * d.beatSec, a0 = Math.max(0, tm - 2 * bar), a1 = tm + 4 * bar;
        final NovaFx.Medidor med = new NovaFx.Medidor();
        final NovaMaster.Split sp = new NovaMaster.Split(), sb = new NovaMaster.Split(), sc = new NovaMaster.Split();
        final double[] acc = new double[7];
        if (w.banda) r.oreja = (pos, can, ban, bat, n) -> {
            if (ban == null) return;
            double t = (pos + n / 2) / (double) SR;
            boolean cuenta = t >= tm && t < a1 && r.cantaEn(t) >= 0.5;
            for (int i = 0; i < n; i++) {
                sb.run(0.5 * (ban[2 * i] + ban[2 * i + 1])); sc.run(0.5 * (can[2 * i] + can[2 * i + 1]));
                if (cuenta) { acc[3] += sb.mi * sb.mi; acc[4] += sc.mi * sc.mi; }
            }
        };
        float[] buf = new float[4096 * 2]; long pos = 0; double pk = 0;
        final long hastaT = (long) ((a1 + 0.5) * SR);
        try {
            while (pos < hastaT) {
                int k = r.read(buf, 4096); if (k < 0) break;
                for (int i = 0; i < k; i++) {
                    double l = buf[2 * i], rr = buf[2 * i + 1], t = (pos + i) / (double) SR;
                    med.sale(l, rr);
                    sp.run(0.5 * (l + rr));
                    if (t >= a0 && t < a1) pk = Math.max(pk, Math.max(Math.abs(l), Math.abs(rr)));
                    if (t >= tm && t < a1) { acc[0] += sp.lo * sp.lo; acc[1] += sp.mi * sp.mi; acc[2] += sp.hi * sp.hi; }
                    // (el golpe: los graves del compás de antes y de los 2 de después)
                    if (t >= tm - bar && t < tm) acc[5] += sp.lo * sp.lo;
                    else if (t >= tm && t < tm + 2 * bar) acc[6] += sp.lo * sp.lo;
                }
                pos += k;
            }
        } finally { r.close(); }
        Prueba x = new Prueba(m);
        x.paso = comoPaso;
        x.antes = sinPuerta(med, med.at(a0), med.at(tm));
        x.despues = sinPuerta(med, med.at(tm), med.at(a1));
        x.contraste = x.despues - x.antes;
        x.golpe = 10 * Math.log10((acc[6] / 2 + 1e-9) / (acc[5] + 1e-9));
        x.pico = 20 * Math.log10(pk + 1e-9);
        double tot = acc[0] + acc[1] + acc[2];
        if (tot > 1e-12) { x.graves = 10 * Math.log10(acc[0] / tot + 1e-12); x.agudos = 10 * Math.log10(acc[2] / tot + 1e-12); }
        if (acc[4] > 1e-12 && acc[3] > 0) x.tapa = 10 * Math.log10(acc[3] / acc[4]);
        // (un drop: que peguen sus graves y que no baje; un paso suave, o cualquier momento en chill o ambient: que no se hunda)
        boolean calma = full.style == NovaRemix.CHILL || NovaRemix.fam(full.perso) == NovaRemix.AMBIENT;
        // (medido en canciones de verdad: con su compresor, lo fuerte casi no cambia en un drop; lo que pega es su golpe)
        // (8.2 beta 6 · en los latinos el drop no pega con el bombo y el bajo, sino con la banda entera —campana, metales, todo—
        // tras el cierre: cuenta más que no baje y menos el golpe de graves)
        boolean lat = NovaRemix.latino(full.perso);
        double s = m.drop && !calma ? (lat ? 0.35 * clamp(x.golpe / 6) + 0.65 * clamp((x.contraste + 3) / 4) : 0.7 * clamp((x.golpe - 2) / 10) + 0.3 * clamp((x.contraste + 3) / 4))
            : clamp((x.contraste + 3) / 4);
        if (x.pico > picoMax(full)) s *= 0.7;
        if (!Double.isNaN(x.tapa) && x.tapa > 0) s *= 0.7;
        if (!Double.isNaN(x.graves) && (x.graves > GRAVES_MAX || x.graves < GRAVES_MIN || x.agudos < AGUDOS_MIN || x.agudos > AGUDOS_MAX)) s *= 0.8;
        x.nota = s;
        x.ms = System.currentTimeMillis() - t0;
        return x;
    }

    /** El pico (dB, en crudo) desde el que algo suena demasiado fuerte (9.0 beta 4 · sin el compresor del total, las canciones solas ya llegan a 6). */
    static double picoMax(NovaRemix.Plan p) { return p.mv >= 2 ? 10 : 6; }
    /** Lo que se corrige después de oírlo (solo en la banda: lo demás lo iguala el mastering): si tapa la voz, si sobran o faltan graves y si pasa de fuerte. */
    static boolean corrigeOido(NovaRemix.Plan p, Version v) {
        if (!p.banda || v.pruebas.isEmpty()) return false;
        double tapa = Double.NEGATIVE_INFINITY, gr = 0, pk = -90; int ng = 0;
        for (Prueba x : v.pruebas) {
            if (!Double.isNaN(x.tapa)) tapa = Math.max(tapa, x.tapa);
            if (!Double.isNaN(x.graves) && x.m.drop) { gr += x.graves; ng++; }
            pk = Math.max(pk, x.pico);
        }
        boolean algo = false;
        if (tapa > 0 && v.hechas.add("tapa")) {
            for (NovaSynth.Sonido so : p.sonidos) if (so.banda() && (so.t.equals("acordes") || so.t.equals("melodia") || so.t.equals("textura"))) so.vol *= 0.7f;
            v.corr.add("Al probarlo, mi banda tapaba un poco a quien canta: he bajado sus acordes, su melodía y su textura");
            algo = true;
        }
        if (ng > 0) {
            gr /= ng;
            if (gr > GRAVES_MAX && v.hechas.add("graves")) {
                for (NovaSynth.Sonido so : p.sonidos) if (so.banda()) { if (so.t.equals("bajo")) so.vol *= 0.82f; else if (so.t.equals("bateria")) so.vol *= 0.92f; }
                v.corr.add("Al probarlo, sobraban graves: he bajado un poco el bajo y el bombo de mi banda");
                algo = true;
            } else if (gr < GRAVES_MIN && v.hechas.add("graves")) {
                for (NovaSynth.Sonido so : p.sonidos) if (so.banda() && so.t.equals("bajo")) so.vol *= 1.2f;
                v.corr.add("Al probarlo, faltaban graves: he subido el bajo de mi banda");
                algo = true;
            }
        }
        if (pk > picoMax(p) && v.hechas.add("pico")) {
            for (NovaSynth.Sonido so : p.sonidos) if (so.banda()) so.vol *= 0.8f;
            v.corr.add("Al probarlo, mi banda sonaba demasiado fuerte: la he bajado un poco");
            algo = true;
        }
        return algo;
    }

    // ======================================================================================== 7 · la producción: tres versiones
    /** Una versión con su semilla: el plan, mirado y corregido (hasta dos vueltas). */
    static Version version(List<NovaRemix.Song> base, NovaRemix.Opts op, long seed, List<String> hist) {
        List<NovaRemix.Song> songs = new ArrayList<>(); for (NovaRemix.Song s : base) songs.add(s.copy());
        NovaRemix.Opts o = op.copia(); o.seed = seed;
        Version v = new Version(seed, NovaRemix.plan(songs, o));
        v.f = mira(v.plan, hist);
        for (int r = 0; r < 2; r++) { if (corrige(v) == 0) break; v.f = mira(v.plan, hist); }
        v.puntua();
        v.puntosPlan = v.f.puntos;
        return v;
    }

    /** Lo que ha hecho: las versiones (por orden de semilla), la elegida y la segunda (para «Otra versión»), por qué y lo que tardó. */
    static final class Produccion {
        final List<Version> versiones = new ArrayList<>();
        Version elegida, segunda; String por = ""; long ms, msPruebas;
        /** Si es la segunda, dada en «Otra versión». */
        boolean otra;
        NovaRemix.Plan plan() { return elegida.plan; }
        /** La de «Otra versión»: la segunda como elegida (ya no queda otra segunda). */
        Produccion otra() {
            Produccion o = new Produccion();
            o.versiones.addAll(versiones);
            o.elegida = segunda != null ? segunda : elegida; o.segunda = null;
            o.ms = ms; o.msPruebas = msPruebas; o.otra = true;
            return o;
        }
        /** Si hay que rehacer la elegida (por ejemplo, sin un separador que no se pudo abrir): esa versión, ya sin sus pruebas. */
        void cambia(Version v) { v.num = elegida.num; versiones.set(versiones.indexOf(elegida), v); elegida = v; }
        /** Lo que va al QC (sin las llaves: se juntan con lo técnico). */
        String json() {
            StringBuilder b = new StringBuilder();
            b.append("\"versiones\":").append(versiones.size()).append(",\"elegida\":").append(elegida.num).append(",\"otra\":").append(otra).append(",\"semilla\":").append(elegida.semilla)
                .append(",\"segunda\":").append(segunda != null ? segunda.semilla : 0).append(",\"puntos\":[");
            for (int k = 0; k < versiones.size(); k++) { if (k > 0) b.append(','); b.append(String.format(Locale.US, "%.1f", versiones.get(k).puntosPlan)); }
            b.append("],\"final\":[");
            for (int k = 0; k < versiones.size(); k++) { if (k > 0) b.append(','); Version v = versiones.get(k); b.append(v.pruebas.isEmpty() ? "null" : String.format(Locale.US, "%.1f", v.f.puntos)); }
            b.append("],\"por\":\"").append(por.replace("\"", "'")).append("\",\"creativa\":").append(elegida.f.json()).append(",\"correcciones\":[");
            for (int k = 0; k < elegida.corr.size(); k++) { if (k > 0) b.append(','); b.append('"').append(elegida.corr.get(k).replace("\"", "'")).append('"'); }
            b.append("],\"pruebas\":[");
            for (int k = 0; k < elegida.pruebas.size(); k++) { if (k > 0) b.append(','); b.append(elegida.pruebas.get(k).json()); }
            b.append(String.format(Locale.US, "],\"notaPruebas\":%s,\"msQC\":%d,\"msPruebas\":%d,\"notaCreativa\":\"%s\"", n1(Double.isNaN(elegida.nota) ? Double.NaN : elegida.nota * 100), ms, msPruebas,
                elegida.f.creativa >= 0.7 ? "bien" : "mejorable"));
            b.append(',').append(lineaJson(elegida.f, elegida.plan));
            return b.toString();
        }
    }

    /**
     * Produce el remix: una versión por semilla (tres: la primera, la de siempre o la que pidas), las mira y las corrige; de
     * las dos mejores prueba en corto sus momentos clave (si hay fac para leer las canciones), corrige lo que ha oído y
     * vuelve a probar los drops flojos; y elige la de más puntos. para: si hay que parar; av: lo que lleva de las pruebas (0 a 1).
     */
    static Produccion produce(List<NovaRemix.Song> base, NovaRemix.Opts op, long[] semillas, List<String> hist,
                              NovaAudioEngine.DecoderFactory fac, NovaMaster.Para para, NovaMaster.Avance av) throws Exception {
        long t0 = System.currentTimeMillis();
        Produccion pr = new Produccion();
        for (int k = 0; k < semillas.length; k++) {
            if (para != null && para.para()) throw new InterruptedException();
            Version v = version(base, op, semillas[k], hist);
            v.num = k + 1;
            pr.versiones.add(v);
        }
        List<Version> orden = new ArrayList<>(pr.versiones);
        orden.sort((a, b) -> Double.compare(b.puntosPlan, a.puntosPlan));
        long tp = System.currentTimeMillis();
        if (fac != null) {
            List<Version> top = orden.subList(0, Math.min(2, orden.size()));
            List<List<Momento>> cl = new ArrayList<>(); int tot = 0;
            for (Version v : top) { List<Momento> l = claves(v.plan, v.f); cl.add(l); tot += l.size(); }
            int hecho = 0;
            for (int q = 0; q < top.size(); q++) {
                Version v = top.get(q);
                for (Momento m : cl.get(q)) {
                    if (para != null && para.para()) throw new InterruptedException();
                    if (av != null) av.va(hecho / (double) Math.max(1, tot));
                    Prueba x = null;
                    try { x = prueba(v.plan, m, fac); } catch (InterruptedException e) { throw e; } catch (Exception e) { x = null; }
                    hecho++;
                    if (x == null) continue;
                    // (un drop que no se nota al oírlo: se vacía lo de antes y se vuelve a probar, una vez)
                    if (m.drop && !v.f.calma && x.contraste < CONTRASTE_OIDO && x.golpe < (NovaRemix.latino(v.plan.perso) ? GOLPE_OIDO_LAT : GOLPE_OIDO) && vacia(v.plan, v, m, true)) {
                        try { Prueba y = prueba(v.plan, m, fac); if (y != null) x = y; } catch (InterruptedException e) { throw e; } catch (Exception ignored) { }
                    }
                    v.pruebas.add(x);
                }
                corrigeOido(v.plan, v);
                if (!v.pruebas.isEmpty()) { double s = 0; for (Prueba x : v.pruebas) s += x.nota; v.nota = s / v.pruebas.size(); }
                v.f = mira(v.plan, hist);
                v.puntua();
            }
            if (av != null) av.va(1);
            // (de las probadas, la de más puntos con lo que sonó; las demás, detrás)
            orden.sort((a, b) -> {
                boolean pa = !a.pruebas.isEmpty(), pb = !b.pruebas.isEmpty();
                if (pa != pb) return pa ? -1 : 1;
                return Double.compare(b.f.puntos, a.f.puntos);
            });
        }
        pr.msPruebas = System.currentTimeMillis() - tp;
        pr.elegida = orden.get(0);
        pr.segunda = orden.size() > 1 ? orden.get(1) : null;
        pr.por = razones(pr.elegida, pr.segunda);
        pr.ms = System.currentTimeMillis() - t0;
        return pr;
    }

    /** Por qué gana a la segunda: lo que más la separa (una o dos cosas), en palabras. */
    static String razones(Version a, Version b) {
        if (b == null) return "";
        double dn = !Double.isNaN(a.nota) && !Double.isNaN(b.nota) ? a.nota - b.nota : 0;
        double[] d = { a.f.progresion - b.f.progresion, a.f.variedad - b.f.variedad, a.f.momentos - b.f.momentos, a.f.identidad - b.f.identidad, a.f.tecnica - b.f.tecnica, dn };
        String[] t = { "sus drops llegan con más fuerza", "se repite menos", "sus momentos fuertes están mejor repartidos", "se parece menos a tus últimos remixes", "está más limpia", "sonó mejor al probarla en corto" };
        Integer[] o = { 0, 1, 2, 3, 4, 5 };
        Arrays.sort(o, (x, y) -> Double.compare(d[y], d[x]));
        List<String> r = new ArrayList<>();
        for (int k : o) if (d[k] > 0.02 && r.size() < 2) r.add(t[k]);
        if (r.isEmpty()) return "las tres salían muy parecidas y esta es la que más puntos tiene";
        return String.join(" y ", r);
    }

    /** Junta lo creativo con lo técnico del QC (el JSON de Renderer.qc()): con la producción (tres versiones) o con una sola ficha (la Cabina). */
    static String junta(String qc, Produccion pr, Ficha sola) {
        if (qc == null || !qc.trim().endsWith("}")) return qc;
        String extra = pr != null ? pr.json() : sola != null ? "\"versiones\":1,\"creativa\":" + sola.json() + ",\"notaCreativa\":\"" + (sola.creativa >= 0.7 ? "bien" : "mejorable") + "\"," + lineaJson(sola, sola.linea != null ? sola.linea.p : null) : null;
        if (extra == null) return qc;
        String q = qc.trim();
        return q.substring(0, q.length() - 1) + "," + extra + "}";
    }

    // ======================================================================================== 8 · la línea por secciones, el productor y los retoques (8.2 beta 4)
    /**
     * 8.2 beta 4 · Una sección de la línea del remix (para dibujarla y para retocarla): lo que es (k: con la banda, intro,
     * ritmo, subida, drop, respiro o final; sin ella, la parte de la canción: intro, estrofa, estribillo, subida, drop,
     * puente o final), dónde está (s del remix y compases de su línea, [j0, j1)) y de qué canción (pista: su sitio en el
     * plan; -1 si no manda ninguna, como en la intro de la banda).
     */
    static final class Seccion {
        String k = ""; double t0, t1; int j0, j1, pista = -1; boolean banda;
        String nombre() { return NovaQC.nombre(k); }
    }
    static String nombre(String k) {
        switch (k) {
            case "intro": return "Intro"; case "ritmo": return "Ritmo"; case "subida": return "Subida"; case "drop": return "Drop";
            case "respiro": return "Respiro"; case "final": return "Final"; case "estrofa": return "Estrofa"; case "estribillo": return "Estribillo";
            case "puente": return "Puente"; default: return "Música";
        }
    }

    /** Las secciones de la línea L: compases seguidos con la misma parte y de la misma canción (una de un compás va con la de antes, menos las subidas). */
    static List<Seccion> secciones(Linea L) {
        List<Seccion> out = new ArrayList<>();
        if (L == null || L.n <= 0) return out;
        for (int j = 0; j < L.n; j++) {
            String k; boolean b = L.banda[j] != null;
            if (b) k = "paron".equals(L.banda[j]) ? "respiro" : "groove".equals(L.banda[j]) ? "ritmo" : L.banda[j];
            else if (L.parte[j] >= 0 && L.parte[j] < NovaRemix.Frases.KIND.length) k = NovaRemix.Frases.KIND[L.parte[j]];
            else k = "musica";
            Seccion u = out.isEmpty() ? null : out.get(out.size() - 1);
            if (u != null && u.k.equals(k) && u.pista == L.deck[j]) { u.j1 = j + 1; continue; }
            Seccion s = new Seccion(); s.k = k; s.j0 = j; s.j1 = j + 1; s.pista = L.deck[j]; s.banda = b;
            out.add(s);
        }
        for (int q = 0; q < out.size() && out.size() > 1; q++) {
            Seccion s = out.get(q);
            if (s.j1 - s.j0 >= 2 || s.k.equals("subida")) continue;
            if (q > 0) out.get(q - 1).j1 = s.j1; else out.get(1).j0 = s.j0;
            out.remove(q); q--;
        }
        for (int q = 1; q < out.size(); q++) { Seccion a = out.get(q - 1), s = out.get(q); if (a.k.equals(s.k) && a.pista == s.pista) { a.j1 = s.j1; out.remove(q); q--; } }
        double fin = L.r.total / (double) SR;
        for (Seccion s : out) { s.t0 = Math.min(fin, s.j0 * L.bar); s.t1 = Math.min(fin, s.j1 * L.bar); }
        if (!out.isEmpty()) out.get(out.size() - 1).t1 = fin;
        return out;
    }

    /** La forma del remix en pocas palabras: «Intro → Subida → Drop → Respiro → Drop → Final» (seguidas iguales, una vez; hasta 10). */
    static String forma(List<Seccion> l) {
        List<String> f = new ArrayList<>();
        for (Seccion s : l) { String n = s.nombre(); if (f.isEmpty() || !f.get(f.size() - 1).equals(n)) f.add(n); }
        if (f.size() > 10) { List<String> g = new ArrayList<>(f.subList(0, 8)); g.add("…"); g.add(f.get(f.size() - 1)); f = g; }
        return String.join(" → ", f);
    }

    static String esc(String s) { return s == null ? "" : s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", " ").replace("\r", " ").replace("\t", " "); }

    /** La línea para el QC y la ficha (sin llaves): su forma, el género, el estilo y sus secciones. */
    static String lineaJson(Ficha f, NovaRemix.Plan p) {
        StringBuilder b = new StringBuilder();
        String gen = p != null && p.perso >= 0 && p.perso < NovaRemix.PTITULO.length ? NovaRemix.PTITULO[p.perso] : "";
        b.append("\"forma\":\"").append(esc(forma(f.secs))).append("\",\"genero\":\"").append(esc(gen)).append("\",\"estilo\":").append(p != null ? p.style : 0)
            .append(",\"banda\":").append(p != null && p.banda);
        // (8.2 beta 5 · cómo empieza, dicho para la ficha; la de antes, «con el bombo», no se dice)
        if (p != null && p.entrada > 0 && p.entrada < NovaBanda.ENTRADA_DICHA.length) b.append(",\"entrada\":\"").append(esc(NovaBanda.ENTRADA_DICHA[p.entrada])).append('"');
        b.append(",\"secciones\":[");
        int de = -1;   // (la última canción que ha sonado)
        for (int q = 0; q < f.secs.size(); q++) {
            Seccion s = f.secs.get(q);
            NovaRemix.Song c = p != null && s.pista >= 0 && s.pista < p.order.size() ? p.order.get(s.pista) : null;
            if (q > 0) b.append(',');
            b.append(String.format(Locale.US, "{\"k\":\"%s\",\"n\":\"%s\",\"t0\":%.2f,\"t1\":%.2f,\"j0\":%d,\"j1\":%d,\"p\":%d,\"b\":%b,\"c\":\"%s\"",
                s.k, s.nombre(), s.t0, s.t1, s.j0, s.j1, s.pista, s.banda, c != null ? esc(c.title) : ""));
            // (9.0 beta 4 · «i»: qué canción es, por su clave; «u»: al cambiar de trozo, cómo se une con el de antes)
            if (c != null) b.append(",\"i\":\"").append(esc(c.id)).append('"');
            if (c != null && de >= 0 && s.pista != de && s.pista >= 1 && s.pista - 1 < p.trans.length) b.append(",\"u\":\"").append(NovaDj.nombre(p, s.pista - 1)).append('"');
            if (c != null) de = s.pista;
            b.append('}');
        }
        return b.append(']').toString();
    }

    /**
     * 8.2 beta 4 · El productor: el género que elige Nova si no se lo dices (siempre con su banda). El que mejor casa con
     * el ritmo de tus canciones (el de su género, sin pasar del 25 % más rápido o más lento), con su energía y con su tono
     * (lo menor, a lo melódico y lo profundo); estilo: lo que pediste sin género (fiesta, chill, reguetón, electrónica;
     * -1 nada), que deja elegir entre los suyos; evita: los géneros de tus últimos remix hechos así (para no repetir).
     */
    static int eligeGenero(List<NovaRemix.Song> songs, int estilo, List<Integer> evita) { return eligeGenero(songs, estilo, evita, -1); }
    /** 8.2 beta 6 · Lo que dicen las etiquetas de género de tus canciones, si son latinas: «latina» (sin saber cuál). */
    static final int LATINA = -2;
    /**
     * 8.2 beta 6 · El género que sugieren las etiquetas de tus canciones (su «género» en el móvil: «Salsa», «Bachata»,
     * «Reggaeton», «Latin»…): el que dicen, LATINA si son latinas sin decir cuál, o -1.
     */
    static int pistaGenero(String etiquetas) {
        if (etiquetas == null || etiquetas.trim().isEmpty()) return -1;
        NovaRemix.Pide q = NovaRemix.Pide.de(etiquetas);
        if (NovaRemix.latino(q.perso) || q.perso == NovaRemix.DEMBOW) return q.perso;
        if (q.style == NovaRemix.REGUETON) return NovaRemix.DEMBOW;
        String t = NovaRemix.Pide.norm(etiquetas);
        if (java.util.regex.Pattern.compile(" (latin|latino|latina|latinos|latinas|tropical|tropicales|son|bolero|boleros|ranchera|son cubano) ").matcher(t).find()) return LATINA;
        return -1;
    }
    /**
     * pista: el género que sugieren las etiquetas de tus canciones (pistaGenero): los latinos solo se eligen así, cuando
     * tus canciones lo son; el dembow, también con el reguetón o sin decir nada.
     */
    static int eligeGenero(List<NovaRemix.Song> songs, int estilo, List<Integer> evita, int pista) {
        if (songs == null || songs.isEmpty()) return pista >= 0 ? pista : NovaRemix.HOUSE;
        double bpm = 0, e = 0, menor = 0; int nb = 0;
        for (NovaRemix.Song s : songs) { if (s.bpm > 40) { bpm += s.bpm; nb++; } e += s.energy; if (s.key >= 12) menor++; }
        bpm = nb > 0 ? bpm / nb : 120; e /= songs.size(); menor /= songs.size();
        int[] cand;
        switch (estilo) {
            case NovaRemix.FIESTA: cand = new int[] { NovaRemix.FESTIVAL, NovaRemix.EDM, NovaRemix.HOUSE }; break;
            case NovaRemix.CHILL: cand = new int[] { NovaRemix.DEEP, NovaRemix.AMBIENT, NovaRemix.MELODIC }; break;
            case NovaRemix.REGUETON: cand = new int[] { NovaRemix.HIPHOP, NovaRemix.DEMBOW }; break;
            case NovaRemix.ELECTRO: cand = new int[] { NovaRemix.TECHNO, NovaRemix.MELODIC, NovaRemix.INDUSTRIAL }; break;
            default: cand = new int[] { NovaRemix.MELODIC, NovaRemix.HOUSE, NovaRemix.FESTIVAL, NovaRemix.DEEP, NovaRemix.TECHNO, NovaRemix.HIPHOP, NovaRemix.INDUSTRIAL, NovaRemix.AMBIENT, NovaRemix.DEMBOW };
        }
        // (8.2 beta 6 · con canciones latinas, los latinos también —sin pedir chill ni electrónica—, y el que dicen, mucho más)
        final boolean lat = pista == LATINA || NovaRemix.latino(pista) || pista == NovaRemix.DEMBOW;
        if (lat && estilo != NovaRemix.CHILL && estilo != NovaRemix.ELECTRO) {
            Set<Integer> c = new java.util.LinkedHashSet<>();
            if (pista >= 0) c.add(pista);
            for (int g = NovaRemix.CUMBIA; g <= NovaRemix.DEMBOW; g++) c.add(g);
            for (int g : cand) c.add(g);
            cand = new int[c.size()]; int q = 0; for (int g : c) cand[q++] = g;
        } else if (pista >= 0) { boolean ya = false; for (int g : cand) if (g == pista) ya = true; if (!ya) { cand = Arrays.copyOf(cand, cand.length + 1); cand[cand.length - 1] = pista; } }
        // (la energía de cada género, más o menos)
        double[] eg = new double[NovaRemix.PNAME.length];
        eg[NovaRemix.TECHNO] = 0.66; eg[NovaRemix.HOUSE] = 0.6; eg[NovaRemix.EDM] = 0.76; eg[NovaRemix.HIPHOP] = 0.55; eg[NovaRemix.AMBIENT] = 0.2;
        eg[NovaRemix.MELODIC] = 0.55; eg[NovaRemix.FESTIVAL] = 0.8; eg[NovaRemix.DEEP] = 0.42; eg[NovaRemix.INDUSTRIAL] = 0.8;
        eg[NovaRemix.CUMBIA] = 0.6; eg[NovaRemix.SALSA] = 0.7; eg[NovaRemix.MERENGUE] = 0.78; eg[NovaRemix.VALLENATO] = 0.62; eg[NovaRemix.BACHATA] = 0.45; eg[NovaRemix.DEMBOW] = 0.7;
        int best = cand[0]; double bs = -1e9;
        for (int g : cand) {
            double d = NovaRemix.PRITMO[g] == null ? 0.3 : 9;
            if (NovaRemix.PRITMO[g] != null) {
                for (double x : new double[] { bpm, bpm * 2, bpm / 2 }) { double[] rg = NovaRemix.rango(g, x); double r = x < rg[0] ? rg[0] / x - 1 : x > rg[1] ? x / rg[1] - 1 : 0; d = Math.min(d, r); }
                d = d <= 0.25 ? d * 4 : 1 + (d - 0.25) * 12;
            }
            double sc = -d - 3 * Math.abs(e - eg[g]);
            boolean oscuro = g == NovaRemix.MELODIC || g == NovaRemix.DEEP || g == NovaRemix.TECHNO || g == NovaRemix.INDUSTRIAL;
            sc += menor >= 0.5 ? (oscuro ? 0.4 : 0) : (oscuro ? 0 : 0.3);
            if (g == NovaRemix.AMBIENT && e > 0.4) sc -= 1;
            if (g == NovaRemix.INDUSTRIAL && e < 0.6) sc -= 0.6;
            // (8.2 beta 6 · el que dicen tus etiquetas, primero; con canciones latinas, lo latino antes que lo de club; el
            // dembow, sin etiquetas, un poco menos que el hip-hop)
            if (g == pista) sc += 1.2;
            else if (lat && (NovaRemix.latino(g) || g == NovaRemix.DEMBOW)) sc += 0.5;
            else if (!lat && g == NovaRemix.DEMBOW) sc -= 0.2;
            if (evita != null) { int at = evita.lastIndexOf(g); if (at >= 0) sc -= 0.35 + 0.25 * (at + 1) / evita.size(); }
            if (sc > bs) { bs = sc; best = g; }
        }
        return best;
    }

    /** Los trozos de canción de los compases [j0, j1) de la línea: {canción, desde, hasta} (compases desde su trozo). */
    static List<int[]> tramos(NovaRemix.Plan p, Linea L, int j0, int j1) {
        List<int[]> out = new ArrayList<>();
        int[] u = null;
        for (int j = Math.max(0, j0); j < j1 && j < L.n; j++) {
            int dk = L.deck[j]; if (dk < 0 || dk >= p.order.size() || Double.isNaN(L.kb[j])) { u = null; continue; }
            int k = (int) Math.floor(L.kb[j]) - p.order.get(dk).body;
            if (u != null && u[0] == dk && k == u[2]) { u[2] = k + 1; continue; }
            u = new int[] { dk, k, k + 1 }; out.add(u);
        }
        return out;
    }

    /**
     * 8.2 beta 4 · Retoca una sección del plan p (la de los compases [j0, j1) de su línea) sin tocar lo demás: «otro» (otra
     * variante de su banda: otra batería, otro bajo y otros golpes; sin la banda, un arpegio o un filtro que se abre),
     * «subida» (una subida más larga antes de su drop; si es una subida, antes del drop que viene), «respiro» (que respire
     * más: la canción se aparta) y «calla» (sin la voz de Nova ahí). Lo que ha hecho, en una frase (null: ahí no se puede).
     */
    static String retoca(NovaRemix.Plan p, int j0, int j1, String que) {
        Linea L = linea(p);
        if (L.n <= 0 || j0 < 0 || j0 >= L.n) return null;
        j1 = Math.max(j0 + 1, Math.min(j1, L.n));
        double fin = L.r.total / (double) SR, t0 = j0 * L.bar, t1 = Math.min(fin, j1 * L.bar);
        Version v = new Version(p.seed, p);
        switch (que) {
            case "calla":
                p.calla.add(new double[] { t0, t1 });
                return "De " + mmss(t0) + " a " + mmss(t1) + " ya no hablo";
            case "otro": return otro(p, v, L, j0, j1);
            case "subida": return subidaLarga(p, v, L, j0, j1);
            case "respiro":
                if (!respiro(p, v, L, new double[] { j0, j1, 0, 0 })) return null;
                return "paron".equals(L.banda[j0]) ? "El respiro de " + mmss(t0) + " ahora respira más: la canción se aparta y vuelve en la subida"
                    : "De " + mmss(t0) + " a " + mmss(t1) + " ahora hay un respiro: la canción se aparta y vuelve después";
            default: return null;
        }
    }

    /** Otra variante de lo que suena en [j0, j1): su banda, con la siguiente; sin ella, un arpegio que casa con su tono o un filtro que se abre. */
    static String otro(NovaRemix.Plan p, Version v, Linea L, int j0, int j1) {
        double t0 = j0 * L.bar, t1 = j1 * L.bar;
        String cuando = mmss(t0);
        int hechos = 0; boolean bajo = false;
        if (p.banda) for (int i = 0; i < L.r.decks.size(); i++) {
            NovaRemix.Deck d = L.r.decks.get(i);
            int k0 = (int) Math.round(kDe(d, t0) - d.s.body), k1 = (int) Math.round(kDe(d, t1) - d.s.body);
            if (k1 <= k0 || !hayBanda(p, i, k0, k1)) continue;
            for (NovaSynth.Sonido so : trocea(p, i, k0, k1)) { so.alt = so.alt + 1; if (so.t.equals("bajo")) bajo = true; }
            hechos++;
        }
        if (hechos > 0) return "He cambiado mi banda de " + cuando + " a " + mmss(t1) + (bajo ? ": otra batería, otro bajo y otros golpes" : ": otra batería y otros golpes");
        List<int[]> tr = tramos(p, L, j0, j1);
        if (tr.isEmpty()) return null;
        int[] x = tr.get(0); int i = x[0], k0 = x[1], k1 = Math.max(x[2], k0 + 1);
        NovaRemix.Song s = p.order.get(i);
        if (p.novaSynth && s.keyOut >= 0 && !hay(p, "arpegio", i, k0)) {
            p.sonidos.add(new NovaSynth.Sonido("arpegio", i, k0, Math.min(16, k1 - k0), 0.2f, s.keyOut).forma(p.style == NovaRemix.ELECTRO ? "sierra" : "fm"));
            return "De " + cuando + " a " + mmss(t1) + " le he puesto un arpegio que casa con su tono";
        }
        if (p.novaFx) {
            pon(p, i, new NovaFx.Spec("paso_alto").p("frec", 20).p("reso", 0.3f).c("frec", k0 - 0.02f, 20, k0, 900, k0 + 2, 20).nova());
            return "En " + cuando + " le he puesto un filtro que se abre";
        }
        return null;
    }

    /** Una subida más larga (8 compases, o los que quepan, al menos 3) antes del drop de la sección (si es una subida, del que viene detrás). */
    static String subidaLarga(NovaRemix.Plan p, Version v, Linea L, int j0, int j1) {
        boolean esSubida = "subida".equals(L.banda[j0]) || (L.banda[j0] == null && L.parte[j0] == NovaRemix.Frases.SUBIDA);
        int jd = esSubida ? j1 : j0;
        if (jd <= 0 || jd >= L.n) return null;
        double td = jd * L.bar;
        // con la banda: desde donde su bajo pasa a «drop» (el más cercano), sus compases de antes, a subir
        if (p.banda) {
            NovaSynth.Sonido mejor = null; double bd = 1e9;
            for (NovaSynth.Sonido so : p.sonidos) {
                if (!so.banda() || !so.t.equals("bajo") || !so.parte.equals("drop") || so.pista < 0 || so.pista >= L.r.decks.size()) continue;
                double a = ini(L.r, so); if (Math.abs(a - td) < bd) { bd = Math.abs(a - td); mejor = so; }
            }
            if (mejor != null && bd <= 2.5 * L.bar) {
                Momento m = new Momento("drop", ini(L.r, mejor), mejor.pista, Math.round(mejor.compas), -1);
                int[] a = antes(p, m, 8); int i = a[0], c = a[1];
                int n = Math.min(8, c - a[2]);
                if (n >= 3 && hayBanda(p, i, c - n, c) && reparte(p, i, c - n, c, "subida", 0.45f, 1f, 0))
                    return "La subida antes del drop de " + mmss(m.t) + " ahora dura " + n + " compases";
            }
        }
        // sin ella: la subida de Nova, de 4 compases, con su redoble (si ahí no canta) y su golpe
        if (!p.novaSynth) return null;
        int dk = L.deck[jd]; if (dk < 0 || Double.isNaN(L.kb[jd])) return null;
        NovaRemix.Song s = p.order.get(dk);
        int c = (int) Math.floor(L.kb[jd]) - s.body;
        // (8.2 beta 4 · sin su banda, también donde empieza lo suyo o entra la canción: la subida va antes, a su ritmo, aunque
        //  ahí suene todavía la de antes —los sonidos de Nova van aparte de las canciones—; con su banda, como antes)
        boolean entra = c - 4 < 0;
        if (entra && (p.banda || jd < 4)) return null;
        final int fdk = dk, fc = c; final double tA = td - 4 * L.bar;
        p.sonidos.removeIf(so -> !so.banda() && (so.t.equals("subida") || so.t.equals("redoble")) && (so.pista == fdk ? so.compas >= fc - 4 && so.compas < fc
            : entra && so.pista >= 0 && so.pista < L.r.decks.size() && ini(L.r, so) < td - 0.05 && ini(L.r, so) + so.compases * L.bar > tA + 0.05));
        p.sonidos.add(new NovaSynth.Sonido("subida", dk, c - 4, 4, 0.36f, s.keyOut));
        int dp = L.deck[jd - 1];
        boolean red = !s.cantaEn(s.body + c - 1, s.body + c, true)
            && !(entra && dp >= 0 && dp != dk && !Double.isNaN(L.kb[jd - 1]) && p.order.get(dp).cantaEn(Math.floor(L.kb[jd - 1]), Math.floor(L.kb[jd - 1]) + 1, true));
        if (red) p.sonidos.add(new NovaSynth.Sonido("redoble", dk, c - 1, 1, 0.3f, s.keyOut));
        if (!hay(p, "golpe", dk, c)) p.sonidos.add(new NovaSynth.Sonido("golpe", dk, c, 2, 0.5f, s.keyOut));
        return "Antes del momento de " + mmss(td) + " ahora sube durante 4 compases" + (red ? ", con un redoble" : "");
    }
}
