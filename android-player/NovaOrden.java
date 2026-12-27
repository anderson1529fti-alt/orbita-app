package __PACKAGE__;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * 9.0 beta 4 · En qué orden suenan las partes de cada canción en un remix.
 *
 * Hasta ahora, cada vez que le tocaba, una canción sonaba con un trozo seguido. Ahora, en su turno:
 *  - puede sonar seguida, como siempre, pero por partes enteras;
 *  - puede abrir con su estribillo y volver atrás, a la estrofa que lleva a él;
 *  - puede acabar volviendo a su estribillo.
 * Y dos que casan pueden contestarse: unos compases una, unos compases la otra, estribillo contra estribillo, sin que ninguna pierda un verso.
 *
 * Un salto es un corte limpio en el compás. No se nota porque va de donde acaba una parte a donde empieza otra, y porque se corre un poco si ahí
 * alguien está a media palabra (NovaDj.salto). Las partes son las de NovaPartes: si de una canción no se saben, suena como siempre.
 * Nada de Android: pruebas/mezcla/partes.sh.
 */
final class NovaOrden {
    private static final int INTRO = NovaRemix.Frases.INTRO, ESTROFA = NovaRemix.Frases.ESTROFA, ESTRIBILLO = NovaRemix.Frases.ESTRIBILLO, SUBIDA = NovaRemix.Frases.SUBIDA, FINAL = NovaRemix.Frases.FINAL;
    /** Lo que gusta empezar por cada parte: intro, estrofa, estribillo, subida, drop, puente y final. */
    private static final double[] POR_DONDE = { 0.2, 1, 2.4, 2, 2.2, 0.3, -2 };
    /** Lo que cuesta un salto (tiene que ganarse el sitio), repetir en otro turno el dibujo del de antes y saltar en dos turnos seguidos. */
    private static final double SALTAR = 0.9, IGUAL = 0.9, SEGUIDOS = 0.7;
    /** Lo más que puede sumar lo que se busca en un turno (Gusto): el que, ni así, llegaría al mejor, no se mira. */
    private static final double PODRIA = 6.2;
    /** Los compases de cada estribillo que se reparten dos que se contestan, y lo más que puede costar cada cambio (a media palabra, 2). */
    private static final int REPARTEN = 8; private static final double CORTADO = 1.1;

    /** Un turno de una canción: los trozos que suenan seguidos ({desde, compases}) y su dibujo, para leer: «E»VE» abre con el estribillo y salta a la estrofa que lleva a él. */
    static final class Turno { int[][] tr; String forma = ""; double v = -1e9; }

    // ---------------------------------------------------------------------------------------- lo que se sabe de cada una
    /** Lo que hace falta de una canción para elegir sus trozos. */
    static final class Hoja {
        final NovaRemix.Song s; final int nb, n; final int[] sb, que; final byte[] K; final boolean[] si; final double[] cum; NovaDj.Mapa voz;
        Hoja(NovaRemix.Song s) {
            this.s = s; nb = s.bars(); sb = s.secBars(); n = sb.length; K = s.secK; que = new int[nb + 1]; for (int j = 0; j < n; j++) for (int k = sb[j]; k < fin(j); k++) que[k] = j; que[nb] = n - 1;
            // por dónde se puede cortar: donde empieza una parte y, dentro de una larga, cada ocho compases (un estribillo, solo si quedan otros ocho)
            si = new boolean[nb + 1]; if (s.cortes != null) for (double t : s.cortes) si[Math.min(nb, s.barAt(t))] = true; si[nb] = true;
            for (int j = 0; j < n; j++) { int deja = K[j] == ESTRIBILLO ? 8 : 4; for (int k = sb[j] + 8; k + deja <= fin(j); k += 8) si[k] = true; }
            cum = new double[nb + 1]; double m = 0; for (int k = 0; k < nb; k++) m += fuerza(k); m /= Math.max(1, nb); for (int k = 0; k < nb; k++) cum[k + 1] = cum[k] + fuerza(k) - m;
        }
        private double fuerza(int k) { return Math.max(-60, s.barE[k]); }
        int fin(int j) { return j + 1 < n ? sb[j + 1] : nb; }
        boolean fuerte(int k) { return k >= 0 && k < nb && NovaRemix.Frases.fuerte(K[que[k]]); }
        /** Si de b a e solo suena lo fuerte. */
        boolean todoFuerte(int b, int e) { for (int j = que[b]; j <= que[e - 1]; j++) if (!NovaRemix.Frases.fuerte(K[j])) return false; return true; }
        boolean parte(int k) { return k < nb && sb[que[k]] == k; }
        /** Las partes fuertes que caben enteras de b a e. */
        int enteras(int b, int e, int tope) { int c = 0; for (int j = que[b]; j <= que[e - 1]; j++) if (NovaRemix.Frases.fuerte(K[j]) && sb[j] >= b && Math.min(tope, fin(j)) <= e) c++; return c; }
        double media(int b, int e) { return (cum[e] - cum[b]) / Math.max(1, e - b); }
        /** Lo que gusta que se abra en b, si suena hasta e (una subida que no llega a nada, no). */
        double abre(int b, int e) { int j = que[b]; if (sb[j] != b) return 0; return POR_DONDE[K[j]] - (K[j] == SUBIDA && !(j + 1 < n && e > sb[j + 1] + 3) ? 2 : 0) - (b < 8 && K[j] != ESTRIBILLO ? (8 - b) * 0.12 : 0) - (b > nb * 0.75 ? 1.5 : 0); }
        /** Lo que gusta que se acabe en e (si la canción acaba con un estribillo, lo que quede de él suena en la salida). */
        double acaba(int e, int tope) { double v = K[que[e - 1]] == FINAL ? -1.5 : 0; return !(e == tope && K[n - 1] != FINAL || parte(e)) ? v : v + (fuerte(e - 1) ? 1.5 : 0.8); }
        /** Lo que se repite de lo que ya ha sonado de ella en otros turnos. */
        double repite(int b, int e, int total, List<int[]> usados) { double v = 0; if (usados != null) for (int[] u : usados) { int o = Math.min(e, u[0] + u[1]) - Math.max(b, u[0]); if (o > 0) v += 5.0 * o / total; if (b == u[0]) v += 3; } return v; }
        /** Su dibujo de b a e, una letra por parte. */
        void dibuja(int b, int e, StringBuilder o) { for (int j = que[b]; j <= que[e - 1]; j++) { char c = "IVESEPF".charAt(K[j]); if (o.length() == 0 || o.charAt(o.length() - 1) != c) o.append(c); } }
        NovaDj.Mapa voz() { if (voz == null) voz = new NovaDj.Mapa(s); return voz; }
    }
    /** Lo que se aparta de los compases pedidos. */
    private static double largo(int c, int quiere) { return 0.35 * Math.abs(c - quiere) / 4.0 + (c < quiere * 0.7 || c > quiere * 1.35 ? 0.8 : 0); }

    /** Su trozo, si suena seguida: {desde, compases}; null si no se saben sus partes o no hay ninguno que valga. usados: los que ya han sonado de ella. */
    static int[] trozo(NovaRemix.Song s, int quiere, boolean ultima, List<int[]> usados) {
        if (s.cortes == null) return null; Turno t = seguida(new Hoja(s), quiere, ultima, usados, null); return t.tr == null ? null : t.tr[0];
    }
    /** El mejor turno en que suena seguida: de unos [quiere] compases, que empiece por algo que se reconozca, lleve un estribillo entero y acabe donde acaba una parte. */
    private static Turno seguida(Hoja h, int quiere, boolean ultima, List<int[]> usados, Gusto g) {
        final int tope = h.nb - (ultima ? 2 : 1); Turno r = new Turno();
        for (int b = 0; b < tope; b++) if (h.si[b]) for (int e = b + 4; e <= tope; e++) {
            if (!h.si[e] && e != tope) continue; int c = e - b; if (c < quiere * 0.5 || c > quiere * 1.6 && c > 8) continue;
            int en = h.enteras(b, e, tope); double v = h.abre(b, e) + h.acaba(e, tope) + (en == 0 ? 0 : 2.5 + 0.4 * Math.min(2, en - 1)) + 0.2 * h.media(b, e) + 0.3 * h.media(b, Math.min(e, b + 8)) - largo(c, quiere) - h.repite(b, e, c, usados);
            if (v + PODRIA < r.v) continue; StringBuilder d = new StringBuilder(); if (g != null) { h.dibuja(b, e, d); v += g.de(h, b, e, b, e, d.toString(), false); }
            if (v > r.v) { r.v = v; r.tr = new int[][] { { b, c } }; r.forma = d.toString(); }
        }
        return r;
    }

    // ---------------------------------------------------------------------------------------- cada turno
    /** Lo que se busca en un turno, además de que suene bien: que no sea como los de antes, lo que salga en los dados y, si se van a contestar, que acabe o empiece con su estribillo. */
    private static final class Gusto {
        String antes = "", antes2 = ""; boolean acabaEn, empiezaEn; long dados; boolean suerte;
        double de(Hoja h, int b, int e, int b2, int e2, String dibujo, boolean salta) {
            double v = dibujo.equals(antes) ? -IGUAL : dibujo.equals(antes2) ? -IGUAL / 2 : 0; if (salta && antes.indexOf('»') >= 0) v -= SEGUIDOS;
            if (acabaEn && e2 - b2 >= REPARTEN && h.todoFuerte(e2 - REPARTEN, e2)) v += 2.5; if (empiezaEn && e - b >= REPARTEN && h.todoFuerte(b, b + REPARTEN)) v += 2.5;
            if (suerte) v += 0.7 * dado(dibujo.hashCode()) + 0.5 * dado(b * 131 + e2);
            return v;
        }
        /** De −1 a 1, siempre lo mismo para lo mismo. */
        private double dado(int x) { long z = dados * 0x9E3779B97F4A7C15L + x * 0xBF58476D1CE4E5B9L; z = (z ^ z >>> 30) * 0xBF58476D1CE4E5B9L; z = (z ^ z >>> 27) * 0x94D049BB133111EBL; z ^= z >>> 31; return (z >>> 11) / (double) (1L << 52) - 1; }
    }

    final NovaRemix.Plan p; private final Map<Integer, Hoja> hojas = new HashMap<>(); private final Map<Long, double[]> cortes = new HashMap<>();
    private List<NovaRemix.Song> vs = new ArrayList<>(); private int[] duelos = new int[0]; private String antes = "", antes2 = "";
    NovaOrden(NovaRemix.Plan p) { this.p = p; }

    private Hoja hoja(NovaRemix.Song s) { Hoja h = hojas.get(s.idx); if (h == null) hojas.put(s.idx, h = new Hoja(s)); return h; }
    /** El salto del compás ka de una al kb de otra: cuánto se corre y lo que cuesta. */
    private double[] salto(NovaRemix.Song a, int ka, NovaRemix.Song b, int kb) {
        long q = ((long) a.idx << 48) | ((long) b.idx << 32) | (long) ka << 16 | kb; double[] r = cortes.get(q); if (r == null) cortes.put(q, r = NovaDj.salto(hoja(a).voz(), ka, hoja(b).voz(), kb, a.id.equals(b.id))); return r;
    }

    /** Antes de repartir los turnos: entre quiénes pega que se contesten. */
    void empieza(List<NovaRemix.Song> turnos) {
        vs = turnos; antes = antes2 = ""; final int n = vs.size(); List<double[]> c = new ArrayList<>(); Random az = new Random(p.seed * 6271 + 5);
        for (int i = 0; i + 1 < n; i++) { double u = az.nextDouble(); if (!seContestan(vs.get(i), vs.get(i + 1))) continue; c.add(new double[] { i, 2 * NovaRemix.keyCompat(vs.get(i).keyOut, vs.get(i + 1).keyOut) - (i == 0 ? 0.6 : 0) - 0.6 * Math.abs(i / (n - 1.0) - 0.6) + (p.seed != 0 ? 0.8 * u : 0) }); }
        c.sort((x, y) -> Double.compare(y[1], x[1])); int max = p.minutos > 8 ? 2 : 1; int[] o = new int[max]; int k = 0; for (double[] x : c) if (k < max && (k == 0 || Math.abs(x[0] - o[0]) >= 3)) o[k++] = (int) x[0]; duelos = Arrays.copyOf(o, k);
    }
    /** Si dos seguidas pueden contestarse: al mismo ritmo, con tonos que casan, cada una con su voz y con un estribillo que se cante. */
    private boolean seContestan(NovaRemix.Song a, NovaRemix.Song b) { return !a.id.equals(b.id) && a.fit && b.fit && !a.inst && !b.inst && NovaRemix.keyCompat(a.keyOut, b.keyOut) >= 0.8 && canta(a) && canta(b); }
    private boolean canta(NovaRemix.Song s) { if (s.cortes == null) return false; Hoja h = hoja(s); for (int j = 0; j < h.n; j++) if (h.K[j] == ESTRIBILLO && h.fin(j) - h.sb[j] >= REPARTEN && s.cantaBars(h.sb[j], h.sb[j] + REPARTEN) >= 0.35) return true; return false; }
    private boolean duelo(int i) { for (int d : duelos) if (d == i) return true; return false; }

    /** El turno i (de los que se dieron en [empieza]): de unos [quiere] compases. null si no se saben las partes de esa canción. */
    Turno turno(int i, int quiere, List<int[]> usados) {
        final NovaRemix.Song s = vs.get(i); if (s.cortes == null) { antes2 = antes; antes = ""; return null; } final Hoja h = hoja(s); final boolean ultima = i == vs.size() - 1;
        Gusto g = new Gusto(); g.antes = antes; g.antes2 = antes2; g.acabaEn = duelo(i); g.empiezaEn = i > 0 && duelo(i - 1); g.suerte = p.seed != 0; g.dados = p.seed * 31 + i;
        Turno r = seguida(h, quiere, ultima, usados, g); saltando(h, quiere, ultima, usados, g, r); if (r.tr == null) return null; antes2 = antes; antes = r.forma; return r;
    }
    /** … y los que llevan un salto: abre con su estribillo y vuelve atrás, a lo que lleva a él; o vuelve a él para acabar. Se queda en r si gana. */
    private void saltando(Hoja h, int quiere, boolean ultima, List<int[]> usados, Gusto g, Turno r) {
        final int tope = h.nb - (ultima ? 2 : 1); if (quiere < 14) return;
        for (int b1 = 0; b1 < tope; b1++) if (h.si[b1] && h.parte(b1)) for (int e1 = b1 + 8; e1 <= tope; e1++) {
            if (!h.si[e1] || e1 - b1 > quiere * 1.6 - 8) continue; final boolean solo = h.todoFuerte(b1, e1), lleva = h.parte(e1) && h.fuerte(e1), sale = h.fuerte(e1 - 1) && (h.parte(e1) || e1 - h.sb[h.que[e1 - 1]] >= 8);
            if (!solo && !lleva && !sale) continue;
            for (int b2 = 0; b2 < tope; b2++) {
                if (!h.si[b2] || Math.abs(b2 - e1) < 4) continue; final boolean f2 = h.fuerte(b2); if (f2 ? solo || !h.parte(b2) : !solo || h.K[h.que[b2]] == INTRO || h.K[h.que[b2]] == FINAL) continue;
                double[] voz = null;
                for (int e2 = b2 + 8; e2 <= tope; e2++) {
                    if (!h.si[e2] && e2 != tope) continue; final int c = e1 - b1 + e2 - b2; if (c < quiere * 0.6 || c > quiere * 1.5) continue;
                    if (f2) { if (!h.todoFuerte(b2, e2)) break; } else if (h.enteras(b2, e2, tope) == 0) continue;
                    int en = h.enteras(b1, e1, tope) + h.enteras(b2, e2, tope); boolean mismo = Math.min(e1, e2) - Math.max(b1, b2) >= 8;
                    double v = h.abre(b1, e1) + h.acaba(e2, tope) + 2.5 + 0.4 * Math.min(2, en - 1) + 0.2 * (h.media(b1, e1) * (e1 - b1) + h.media(b2, e2) * (e2 - b2)) / c + 0.3 * h.media(b1, b1 + 8) - largo(c, quiere) - h.repite(b1, e1, c, usados) - h.repite(b2, e2, c, usados) - SALTAR - (mismo ? 0.4 : 0);
                    if (v + PODRIA < r.v) continue; if (voz == null) voz = salto(h.s, e1, h.s, b2); v -= voz[1];
                    StringBuilder d = new StringBuilder(); h.dibuja(b1, e1, d); d.append('»'); StringBuilder d2 = new StringBuilder(); h.dibuja(b2, e2, d2); d.append(d2); v += g.de(h, b1, e1, b2, e2, d.toString(), true);
                    if (v > r.v) { r.v = v; r.tr = new int[][] { { b1, e1 - b1 }, { b2, e2 - b2 } }; r.forma = d.toString(); }
                }
            }
        }
    }

    // ---------------------------------------------------------------------------------------- dos que se contestan
    /**
     * Con los trozos ya en su orden (p.order): donde una acaba con su estribillo y la siguiente empieza con el suyo, los ocho últimos compases de una y los ocho
     * primeros de la otra se reparten por turnos, de dos en dos o de cuatro en cuatro, según dónde respire cada una. Dura lo mismo: solo cambia el orden.
     */
    void contesta() {
        final int max = p.minutos > 8 ? 2 : 1; int hechos = 0, ultimo = -9;   // (nunca dos veces casi seguidas: con dos turnos por medio, como poco)
        // (primero, donde se había pensado; si ahí no ha podido ser, en otro sitio)
        for (int vuelta = 0; vuelta < 2 && hechos < max; vuelta++) for (int i = 0, t = 0; i + 1 < p.order.size() && hechos < max; i++) {
            NovaRemix.Song a = p.order.get(i), b = p.order.get(i + 1); if (b.salta) continue; t++; if (vuelta == 0 && !duelo(t - 1) || Math.abs(t - ultimo) < 3) continue;
            int n = reparto(a, b); if (n == 0) continue; int ka = a.body + a.len - REPARTEN, kb = b.body, m = REPARTEN / n, lb = b.len; List<NovaRemix.Song> l = new ArrayList<>();
            for (int k = 0; k < m; k++) {
                if (k > 0) l.add(otro(a, ka + n * k, n)); NovaRemix.Song y = otro(b, kb + n * k, k + 1 < m ? n : lb - n * k); if (k == 0) y.vez = b.vez; l.add(y);
            }
            a.len -= REPARTEN - n; p.order.remove(i + 1); p.order.addAll(i + 1, l); hechos++; ultimo = t; i += l.size() - 1;
        }
    }
    /** Con los pasos ya puestos: por dónde se corta cada salto. */
    void corre() { for (int i = 0; i < p.trans.length; i++) if (p.trans[i] == NovaRemix.SALTO) { NovaRemix.Song a = p.order.get(i), b = p.order.get(i + 1); p.corre[i] = salto(a, a.body + a.len, b, b.body)[0]; } }
    /** Un trozo más de la misma, al que se entra de un salto (ya se ha presentado). */
    static NovaRemix.Song otro(NovaRemix.Song s, int body, int len) { NovaRemix.Song o = s.planned(); o.body = body; o.len = len; o.pre = 0; o.salta = true; o.vez = Math.max(1, s.vez); return o; }
    /** De cuántos en cuántos compases se contestan a y b (2 o 4); 0, si no pueden. */
    private int reparto(NovaRemix.Song a, NovaRemix.Song b) {
        if (!seContestan(a, b) || a.len < REPARTEN || b.len < REPARTEN) return 0; Hoja ha = hoja(a), hb = hoja(b); int ka = a.body + a.len - REPARTEN, kb = b.body;
        if (!ha.todoFuerte(ka, ka + REPARTEN) || !hb.todoFuerte(kb, kb + REPARTEN) || a.cantaBars(ka, ka + REPARTEN) < 0.35 || b.cantaBars(kb, kb + REPARTEN) < 0.35) return 0;
        int r = 0; double mejor = CORTADO;
        for (int n : new int[] { 2, 4 }) {
            double c = 0, peor = 0; int k = 0;
            for (int j = 1; j * n <= REPARTEN; j++) {
                double u = salto(a, ka + n * j, b, kb + n * (j - 1))[1]; c += u; peor = Math.max(peor, u); k++;
                if (j * n < REPARTEN) { u = salto(b, kb + n * j, a, ka + n * j)[1]; c += u; peor = Math.max(peor, u); k++; }
            }
            // (a menos de 110 golpes, dos compases ya son un verso; más deprisa, cuatro)
            c = c / k + 0.15 * peor + (n == 2 == p.T <= 110 ? 0 : 0.25); if (c < mejor) { mejor = c; r = n; }
        }
        return r;
    }
}
