package __PACKAGE__;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * 8.0 fase 4 · «Nova DJ Studio»: el sintetizador de Nova, hecho aquí (sin sonidos ni bibliotecas de otros).
 *
 *  - Osciladores: analógico virtual (sierra y cuadrada sin aliasing, con polyBLEP; triángulo; seno), FM de dos
 *    operadores (el índice cae con su envolvente) y wavetable (cuatro formas que se funden, con versiones de menos
 *    armónicos para las notas agudas). Un segundo oscilador, unison (hasta 9 voces desafinadas y abiertas en estéreo)
 *    y ruido.
 *  - Filtro de estado variable (paso bajo, alto o banda) con resonancia, su envolvente, el LFO y el seguimiento de la
 *    nota; envolventes ADSR de volumen y de filtro; LFO (seno, triángulo, cuadrada, sierra o al azar) al tono, al
 *    filtro y al volumen; el arpegiador (sube, baja, sube y baja o al azar, en varias octavas).
 *  - La batería: bombo, caja, charles (cerrado y abierto) y palmas.
 *  - (8.0 fase 5) La caja de ritmos: los ritmos de techno, house, EDM, hip-hop, dembow y fiesta, para sus intros y
 *    finales de DJ.
 *  - Los sonidos de DJ: subidas, golpes, caídas de graves, bajadas, redobles, arpegios y colchones.
 *  - Sonido: un sonido de Nova tal como lo escribe la partitura (qué es, en qué canción, en qué compás, cuánto dura,
 *    su volumen y su tono). toca() lo convierte en sonido.
 *
 * Todo es estéreo intercalado a 44,1 kHz y siempre suena igual con la misma semilla. No usa nada de Android: se prueba
 * en el ordenador (pruebas/mezcla/sinte.sh).
 */
final class NovaSynth {
    static final int SR = 44100;
    private NovaSynth() { }

    // ======================================================================================== 1 · las piezas
    static final int SIERRA = 0, CUADRADA = 1, TRIANGULO = 2, SENO = 3, TABLA = 4, FM = 5;
    static final int PASO_BAJO = 0, PASO_ALTO = 1, BANDA = 2;
    static final int L_SENO = 0, L_TRIANGULO = 1, L_CUADRADA = 2, L_SIERRA = 3, L_AZAR = 4;
    static final int ARP_SUBE = 0, ARP_BAJA = 1, ARP_SUBE_BAJA = 2, ARP_AZAR = 3;

    /** Azar que siempre da lo mismo con la misma semilla (xorshift). */
    static final class Azar {
        long s;
        Azar(long seed) { s = seed == 0 ? 0x9E3779B97F4A7C15L : seed ^ 0x5DEECE66DL; for (int i = 0; i < 4; i++) u(); }
        double u() { s ^= s << 13; s ^= s >>> 7; s ^= s << 17; return (s >>> 11) * (1.0 / (1L << 53)); }
        double r() { return u() * 2 - 1; }
    }

    static double hz(double midi) { return 440 * Math.pow(2, (midi - 69) / 12.0); }

    /** El salto de una sierra o una cuadrada, suavizado (polyBLEP): así no se oyen pitidos falsos en las notas agudas. */
    static double blep(double t, double dt) {
        if (t < dt) { t /= dt; return t + t - t * t - 1; }
        if (t > 1 - dt) { t = (t - 1) / dt; return t * t + t + t + 1; }
        return 0;
    }

    // ---- la wavetable: 4 formas (suave, voz, brillante y hueca) y 8 versiones, de 128 armónicos a 1
    static final int TN = 2048, TF = 4, TL = 8;
    private static float[][][] tablas;
    static synchronized float[][][] tablas() {
        if (tablas != null) return tablas;
        float[][][] t = new float[TL][TF][TN + 1];
        double[] sn = new double[TN];
        for (int i = 0; i < TN; i++) sn[i] = Math.sin(2 * Math.PI * i / TN);
        double[] w = new double[TN];
        for (int lv = 0; lv < TL; lv++) {
            int maxH = 128 >> lv;
            for (int f = 0; f < TF; f++) {
                Arrays.fill(w, 0);
                for (int h = 1; h <= maxH; h++) {
                    double a = amp(f, h);
                    if (a < 1e-4) continue;
                    for (int i = 0; i < TN; i++) w[i] += a * sn[(int) (((long) h * i) % TN)];
                }
                double pk = 1e-9; for (double v : w) pk = Math.max(pk, Math.abs(v));
                for (int i = 0; i < TN; i++) t[lv][f][i] = (float) (w[i] / pk);
                t[lv][f][TN] = t[lv][f][0];
            }
        }
        return tablas = t;
    }
    private static double amp(int f, int h) {
        switch (f) {
            case 0: return h > 6 ? 0 : 1.0 / (h * h);                                         // suave: casi un seno
            case 1: return 0.35 / h + Math.exp(-(h - 5) * (h - 5) / 6.0) + 0.5 * Math.exp(-(h - 11) * (h - 11) / 10.0) * 0.6;   // voz: formantes
            case 2: return 1.0 / h;                                                           // brillante: sierra
            default: return (h & 1) == 1 ? 1.0 / h + 0.4 * Math.exp(-(h - 11) * (h - 11) / 8.0) : 0;   // hueca: impares
        }
    }
    /** La forma en pos (0 a 1, de suave a hueca) a la fase ph, con los armónicos que caben a hz. */
    static double tabla(float[][][] tb, double ph, double hz, double pos) { return tablaEn(tb, ph, nivel(hz), pos); }
    /** (8.2 beta 2) La versión de la tabla (de menos armónicos) que cabe a hz: se calcula una vez por nota si no cambia de tono. */
    static int nivel(double hz) {
        double allowed = SR * 0.45 / Math.max(1, hz);
        int lv = allowed >= 128 ? 0 : (int) Math.ceil(Math.log(128 / Math.max(1, allowed)) / Math.log(2));
        return lv >= TL ? TL - 1 : lv;
    }
    static double tablaEn(float[][][] tb, double ph, int lv, double pos) {
        double x = Math.max(0, Math.min(1, pos)) * (TF - 1);
        int f0 = Math.min(TF - 2, (int) x); double ff = x - f0;
        double ip = ph * TN; int i = (int) ip; double fr = ip - i; i &= TN - 1;
        float[] a = tb[lv][f0], b = tb[lv][f0 + 1];
        double va = a[i] + (a[i + 1] - a[i]) * fr, vb = b[i] + (b[i + 1] - b[i]) * fr;
        return va + (vb - va) * ff;
    }

    /** Envolvente ADSR (s): sube en a, cae a s en d, se queda mientras suena y se va en r desde donde esté. */
    static double adsr(double t, double gate, double a, double d, double s, double r) {
        if (t < gate) return env(t, a, d, s);
        double x = (t - gate) / Math.max(1e-4, r);
        if (x >= 1) return 0;
        double e = env(gate, a, d, s), y = 1 - x;
        return e * y * y;
    }
    private static double env(double t, double a, double d, double s) {
        if (t < a) return t / Math.max(1e-4, a);
        return s + (1 - s) * Math.exp(-(t - a) / Math.max(1e-4, d / 3));
    }

    /** Un sonido del sintetizador: todo lo que lo define. */
    static final class Patch {
        int osc = SIERRA, osc2 = -1;
        float semi2 = 12, mezcla2 = 0.4f, pulso = 0.5f, tabla = 0.5f, tablaFin = -1;
        float fmRatio = 2, fmIndice = 1.5f, fmCae = 0.6f;
        int voces = 1; float desafina = 0.2f, abre = 0.7f;   // unison: voces, semitonos de la más grave a la más aguda, ancho
        float ruido = 0;
        int filtro = PASO_BAJO; float corte = 12000, corteFin = -1, reso = 0.7f, envF = 0, sigue = 0;
        float a = 0.005f, d = 0.25f, s = 0.8f, r = 0.15f;
        float fa = 0.002f, fd = 0.25f, fs = 0f, fr = 0.2f;
        int lfo = L_SENO; float lfoHz = 0, lfoTono = 0, lfoCorte = 0, lfoVol = 0;
        float satura = 0, vol = 0.5f;
        Patch copia() {
            Patch p = new Patch();
            p.osc = osc; p.osc2 = osc2; p.semi2 = semi2; p.mezcla2 = mezcla2; p.pulso = pulso; p.tabla = tabla; p.tablaFin = tablaFin;
            p.fmRatio = fmRatio; p.fmIndice = fmIndice; p.fmCae = fmCae; p.voces = voces; p.desafina = desafina; p.abre = abre; p.ruido = ruido;
            p.filtro = filtro; p.corte = corte; p.corteFin = corteFin; p.reso = reso; p.envF = envF; p.sigue = sigue;
            p.a = a; p.d = d; p.s = s; p.r = r; p.fa = fa; p.fd = fd; p.fs = fs; p.fr = fr;
            p.lfo = lfo; p.lfoHz = lfoHz; p.lfoTono = lfoTono; p.lfoCorte = lfoCorte; p.lfoVol = lfoVol; p.satura = satura; p.vol = vol;
            return p;
        }
    }

    private static double lfoVal(int forma, double ph, double sh) {
        switch (forma) {
            case L_TRIANGULO: return 1 - 4 * Math.abs(ph - 0.5);
            case L_CUADRADA: return ph < 0.5 ? 1 : -1;
            case L_SIERRA: return 2 * ph - 1;
            case L_AZAR: return sh;
            default: return Math.sin(2 * Math.PI * ph);
        }
    }

    private static double osc(int kind, double ph, double dt, double pw, float[][][] tb, int lv, double pos, double pm, double idx) {
        switch (kind) {
            case SIERRA: return 2 * ph - 1 - blep(ph, dt);
            case CUADRADA: { double v = ph < pw ? 1 : -1; v += blep(ph, dt); double q = ph - pw; if (q < 0) q += 1; v -= blep(q, dt); return v; }
            case TRIANGULO: return 1 - 4 * Math.abs(ph - 0.5);
            case TABLA: return tablaEn(tb, ph, lv, pos);
            case FM: return Math.sin(2 * Math.PI * ph + idx * Math.sin(2 * Math.PI * pm));
            default: return Math.sin(2 * Math.PI * ph);
        }
    }

    /**
     * Toca una nota: de hz0 a hz1 (deslizándose, en escala de notas) mientras dura gate s, y luego su relajación. Estéreo
     * intercalado, gate + r s.
     */
    static float[] nota(Patch p, double hz0, double hz1, double gate, long seed) {
        int ng = Math.max(1, (int) Math.round(gate * SR)), n = ng + (int) Math.ceil(p.r * SR) + 1;
        float[] out = new float[n * 2];
        Azar az = new Azar(seed);
        int V = Math.max(1, Math.min(9, p.voces));
        double[] ph = new double[V], ph2 = new double[V], pm = new double[V], pm2 = new double[V], det = new double[V], gl = new double[V], gr = new double[V];
        for (int v = 0; v < V; v++) {
            double x = V == 1 ? 0 : v / (V - 1.0) * 2 - 1;
            det[v] = x * p.desafina / 2;
            double pan = (x * p.abre + 1) * Math.PI / 4;
            gl[v] = Math.cos(pan); gr[v] = Math.sin(pan);
            ph[v] = V == 1 ? 0 : az.u(); ph2[v] = V == 1 ? 0.25 : az.u();
        }
        double norm = Math.sqrt(2.0 / V);
        float[][][] tb = p.osc == TABLA || p.osc2 == TABLA ? tablas() : null;
        // (8.2 beta 2 · lo que no cambia en toda la nota, calculado una vez: el desafinado de cada voz, el intervalo del
        // segundo oscilador y, con wavetable, su versión para cada tono —solo se rehace si el tono se mueve—; sale igual)
        double[] dr = new double[V]; for (int v = 0; v < V; v++) dr[v] = Math.pow(2, det[v] / 12);
        final double d2 = Math.pow(2, p.semi2 / 12);
        final boolean glide = hz1 != hz0;
        double[] lf = new double[V], lf2 = new double[V]; int[] lvl = new int[V], lvl2 = new int[V];
        Arrays.fill(lf, -1); Arrays.fill(lf2, -1);
        NovaFx.Svf fl = new NovaFx.Svf(), fR = new NovaFx.Svf();
        double lph = 0, sh = 0;
        double c0 = p.corte, c1 = p.corteFin > 0 ? p.corteFin : p.corte;
        double drive = p.satura > 0 ? 1 + p.satura * 6 : 0, dn = drive > 0 ? Math.tanh(drive) : 1;
        double gateS = ng / (double) SR;
        for (int i = 0; i < n; i++) {
            double t = i / (double) SR, u = Math.min(1, i / (double) ng);
            double h = glide ? hz0 * Math.pow(hz1 / hz0, u) : hz0;
            double l = 0;
            if (p.lfoHz > 0) {
                lph += p.lfoHz / SR;
                if (lph >= 1) { lph -= 1; sh = az.r(); }
                l = lfoVal(p.lfo, lph, sh);
            }
            double hm = h * (p.lfoTono != 0 ? Math.pow(2, p.lfoTono * l / 12) : 1);
            double ea = adsr(t, gateS, p.a, p.d, p.s, p.r);
            double ef = p.envF != 0 || p.osc == FM || p.osc2 == FM ? adsr(t, gateS, p.fa, p.fd, p.fs, p.fr) : 0;
            if ((i & 15) == 0) {
                double c = c0 * Math.pow(c1 / c0, u) * Math.pow(2, p.envF * ef + p.lfoCorte * l);
                if (p.sigue != 0) c *= Math.pow(hm / 261.63, p.sigue);
                fl.set(c, p.reso); fR.set(c, p.reso);
            }
            double pos = p.tablaFin >= 0 ? p.tabla + (p.tablaFin - p.tabla) * u : p.tabla;
            double idx = p.fmIndice * (1 - p.fmCae + p.fmCae * ef);
            double L = 0, R = 0;
            for (int v = 0; v < V; v++) {
                double f = hm * dr[v], dt = Math.min(0.49, f / SR);
                if (tb != null && f != lf[v]) { lf[v] = f; lvl[v] = nivel(f); }
                double sv = osc(p.osc, ph[v], dt, p.pulso, tb, lvl[v], pos, pm[v], idx);
                ph[v] += dt; if (ph[v] >= 1) ph[v] -= 1;
                pm[v] += Math.min(0.49, f * p.fmRatio / SR); if (pm[v] >= 1) pm[v] -= 1;
                if (p.osc2 >= 0) {
                    double f2 = f * d2, dt2 = Math.min(0.49, f2 / SR);
                    if (tb != null && f2 != lf2[v]) { lf2[v] = f2; lvl2[v] = nivel(f2); }
                    sv += p.mezcla2 * osc(p.osc2, ph2[v], dt2, p.pulso, tb, lvl2[v], pos, pm2[v], idx);
                    ph2[v] += dt2; if (ph2[v] >= 1) ph2[v] -= 1;
                    pm2[v] += Math.min(0.49, f2 * p.fmRatio / SR); if (pm2[v] >= 1) pm2[v] -= 1;
                }
                L += sv * gl[v]; R += sv * gr[v];
            }
            L *= norm; R *= norm;
            if (p.ruido > 0) { L += p.ruido * az.r(); R += p.ruido * az.r(); }
            fl.run(L); fR.run(R);
            if (p.filtro == PASO_ALTO) { L = fl.hp; R = fR.hp; } else if (p.filtro == BANDA) { L = fl.bp; R = fR.bp; } else { L = fl.lp; R = fR.lp; }
            double g = ea * p.vol * (p.lfoVol != 0 ? 1 - p.lfoVol * (0.5 - 0.5 * l) : 1);
            L *= g; R *= g;
            if (drive > 0) { L = Math.tanh(L * drive) / dn; R = Math.tanh(R * drive) / dn; }
            out[2 * i] = (float) L; out[2 * i + 1] = (float) R;
        }
        return out;
    }

    /** Deja el pico de x en pk (así cada sonido sale con su nivel, sea cual sea su mezcla por dentro). */
    static float[] pico(float[] x, double pk) {
        double m = pico(x);
        if (m > 1e-9) { float g = (float) (pk / m); for (int i = 0; i < x.length; i++) x[i] *= g; }
        return x;
    }

    /** Suma src (desde su principio) en dst a partir de la trama at, con ganancia g. */
    static void suma(float[] dst, float[] src, int at, double g) {
        int n = Math.min(src.length / 2, dst.length / 2 - at);
        for (int i = Math.max(0, -at); i < n; i++) { dst[2 * (at + i)] += (float) (src[2 * i] * g); dst[2 * (at + i) + 1] += (float) (src[2 * i + 1] * g); }
    }

    /**
     * El arpegiador: las notas (midi) una tras otra, cada paso s, con su patrón y en oct octavas, durante dur s. Cada
     * nota suena largo (0 a 1) de su paso. Si el patch tiene corteFin, el filtro se va abriendo de nota en nota.
     */
    static float[] arpegio(Patch p, int[] notas, double paso, double largo, int patron, int oct, double dur, long seed) {
        int[] base = notas.clone(); Arrays.sort(base);
        ArrayList<Integer> up = new ArrayList<>();
        for (int o = 0; o < Math.max(1, oct); o++) for (int m : base) up.add(m + 12 * o);
        ArrayList<Integer> seq = new ArrayList<>();
        if (patron == ARP_BAJA) for (int i = up.size() - 1; i >= 0; i--) seq.add(up.get(i));
        else if (patron == ARP_SUBE_BAJA) { seq.addAll(up); for (int i = up.size() - 2; i >= 1; i--) seq.add(up.get(i)); }
        else seq.addAll(up);
        Azar az = new Azar(seed * 31 + 7);
        int steps = Math.max(1, (int) Math.floor(dur / paso + 1e-6));
        float[] out = new float[(int) Math.ceil((dur + p.r + 0.05) * SR) * 2];
        for (int k = 0; k < steps; k++) {
            int m = patron == ARP_AZAR ? up.get((int) (az.u() * up.size())) : seq.get(k % seq.size());
            Patch q = p.copia();
            if (p.corteFin > 0) { double u = k / (double) Math.max(1, steps - 1); q.corte = (float) (p.corte * Math.pow(p.corteFin / p.corte, u)); q.corteFin = -1; }
            float[] nt = nota(q, hz(m), hz(m), paso * largo, seed + k * 977L);
            suma(out, nt, (int) Math.round(k * paso * SR), 1);
        }
        return out;
    }

    // ======================================================================================== 2 · la batería
    /** Bombo: un seno que cae de tono muy deprisa, con un clic al principio. tono: la nota grave a la que cae (Hz). */
    static float[] bombo(double tono, long seed) {
        int n = (int) (0.55 * SR);
        float[] out = new float[n * 2];
        Azar az = new Azar(seed);
        NovaFx.Svf hpf = new NovaFx.Svf(); hpf.set(2500, 0.7);
        double ph = 0;
        for (int i = 0; i < n; i++) {
            double t = i / (double) SR;
            double f = tono + tono * 2.6 * Math.exp(-t / 0.032);
            ph += f / SR;
            double a = Math.min(1, t / 0.0015) * (t < 0.02 ? 1 : Math.exp(-(t - 0.02) / 0.17));
            hpf.run(az.r());
            double v = Math.sin(2 * Math.PI * ph) * a + hpf.hp * Math.exp(-t / 0.0025) * 0.35;
            v = Math.tanh(v * 1.5) / Math.tanh(1.5) * 0.9;
            out[2 * i] = out[2 * i + 1] = (float) v;
        }
        return pico(out, 0.9);
    }

    /** Caja: dos tonos que se apagan pronto y un golpe de ruido (la bordonera). */
    static float[] caja(long seed) {
        int n = (int) (0.36 * SR);
        float[] out = new float[n * 2];
        Azar az = new Azar(seed);
        NovaFx.Svf bl = new NovaFx.Svf(), br = new NovaFx.Svf(), hl = new NovaFx.Svf(), hr = new NovaFx.Svf();
        bl.set(3800, 0.8); br.set(3600, 0.8); hl.set(1200, 0.7); hr.set(1200, 0.7);
        for (int i = 0; i < n; i++) {
            double t = i / (double) SR;
            double tone = (Math.sin(2 * Math.PI * 185 * t) * 0.6 + Math.sin(2 * Math.PI * 330 * t) * 0.35) * Math.exp(-t / 0.055);
            double ne = Math.min(1, t / 0.001) * Math.exp(-t / 0.15);
            bl.run(az.r()); br.run(az.r());
            hl.run(bl.bp * 2.2); hr.run(br.bp * 2.2);
            out[2 * i] = (float) ((tone * 0.55 + hl.hp * ne * 0.85) * 0.8);
            out[2 * i + 1] = (float) ((tone * 0.55 + hr.hp * ne * 0.85) * 0.8);
        }
        return pico(out, 0.85);
    }

    /** Charles: seis cuadradas a frecuencias metálicas y algo de ruido, solo los agudos; cerrado, corto; abierto, largo. */
    static float[] charles(boolean abierto, long seed) {
        int n = (int) ((abierto ? 0.6 : 0.14) * SR);
        float[] out = new float[n * 2];
        Azar az = new Azar(seed);
        final double[] fq = { 205.3, 304.4, 369.6, 522.7, 540.0, 800.0 };
        double[] ph = new double[6];
        NovaFx.Svf b1 = new NovaFx.Svf(), h1 = new NovaFx.Svf(), b2 = new NovaFx.Svf(), h2 = new NovaFx.Svf();
        b1.set(10000, 1.2); h1.set(7000, 0.7); b2.set(10500, 1.2); h2.set(7000, 0.7);
        double dec = abierto ? 0.22 : 0.04;
        for (int i = 0; i < n; i++) {
            double t = i / (double) SR, m = 0;
            for (int k = 0; k < 6; k++) { ph[k] += fq[k] * 1.65 / SR; if (ph[k] >= 1) ph[k] -= 1; m += ph[k] < 0.5 ? 1 : -1; }
            m /= 6;
            double e = Math.min(1, t / 0.0008) * Math.exp(-t / dec);
            b1.run(m + az.r() * 0.35); h1.run(b1.bp); b2.run(m + az.r() * 0.35); h2.run(b2.bp);
            out[2 * i] = (float) (h1.hp * e * 1.6); out[2 * i + 1] = (float) (h2.hp * e * 1.6);
        }
        return pico(out, 0.7);
    }

    /** Palmas: tres golpecitos de ruido casi juntos y una cola corta (varias manos a la vez). */
    static float[] palmas(long seed) {
        int n = (int) (0.4 * SR);
        float[] out = new float[n * 2];
        Azar az = new Azar(seed);
        NovaFx.Svf l = new NovaFx.Svf(), r = new NovaFx.Svf();
        l.set(1150, 2.2); r.set(1250, 2.2);
        final double[] at = { 0, 0.0105, 0.0215, 0.031 };
        for (int i = 0; i < n; i++) {
            double t = i / (double) SR, e = 0;
            for (int k = 0; k < 4; k++) if (t >= at[k]) { double dt = t - at[k]; e = Math.max(e, k < 3 ? Math.exp(-dt / 0.0045) : Math.exp(-dt / 0.13) * 0.8); }
            l.run(az.r()); r.run(az.r());
            out[2 * i] = (float) (l.bp * e * 2.6); out[2 * i + 1] = (float) (r.bp * e * 2.6);
        }
        return pico(out, 0.8);
    }

    // ======================================================================================== 3 · los sonidos de DJ
    /**
     * La subida: ruido que se abre de grave a agudo y una sierra gorda (7 voces) que sube de la raíz a una octava (dos
     * con mucho), cada vez más fuerte. dur s; raiz: la nota de la canción que llega (Hz).
     */
    static float[] subida(double dur, double raiz, boolean dosOct, long seed) {
        int n = (int) Math.round(dur * SR);
        float[] out = new float[n * 2];
        Azar az = new Azar(seed);
        NovaFx.Svf l = new NovaFx.Svf(), r = new NovaFx.Svf();
        for (int i = 0; i < n; i++) {
            double u = i / (double) n;
            if ((i & 15) == 0) { double f = 300 * Math.pow(30, u), q = 0.8 + 2.2 * u; l.set(f, q); r.set(f * 1.04, q); }
            double e = u * u * Math.min(1, (n - i) / (SR * 0.006));
            l.run(az.r()); r.run(az.r());
            out[2 * i] = (float) (l.bp * e * 0.75); out[2 * i + 1] = (float) (r.bp * e * 0.75);
        }
        Patch p = new Patch();
        p.osc = SIERRA; p.voces = 7; p.desafina = 0.35f; p.abre = 0.9f; p.corte = 350; p.corteFin = 9000; p.reso = 1.1f;
        p.a = (float) (dur * 0.6); p.d = 0.1f; p.s = 1; p.r = 0.01f; p.vol = 0.38f;
        float[] saw = nota(p, raiz, raiz * (dosOct ? 4 : 2), dur, seed + 1);
        for (int i = 0; i < n && i < saw.length / 2; i++) {
            double u = i / (double) n, e = Math.sqrt(u) * Math.min(1, (n - i) / (SR * 0.006));
            out[2 * i] += (float) (saw[2 * i] * e); out[2 * i + 1] += (float) (saw[2 * i + 1] * e);
        }
        return pico(out, 0.8);
    }

    /** El golpe: un grave que cae como un trueno y un platillo de ruido, con su sala (3,5 s). */
    static float[] golpe(long seed) {
        int n = (int) (3.5 * SR);
        float[] out = new float[n * 2];
        Azar az = new Azar(seed);
        NovaFx.Svf lp = new NovaFx.Svf(), hp = new NovaFx.Svf(), lp2 = new NovaFx.Svf(), hp2 = new NovaFx.Svf();
        lp.set(7500, 0.7); hp.set(320, 0.7); lp2.set(7000, 0.7); hp2.set(320, 0.7);
        NovaFx.Fdn rv = new NovaFx.Fdn(1.6); rv.tiempo(2.8, 0.45);
        double ph = 0;
        for (int i = 0; i < n; i++) {
            double t = i / (double) SR;
            double f = 38 + 62 * Math.exp(-t / 0.09);
            ph += f / SR;
            double boom = Math.sin(2 * Math.PI * ph) * Math.min(1, t / 0.002) * Math.exp(-t / 0.85) * 0.75;
            double ce = Math.min(1, t / 0.001) * Math.exp(-t / 0.4);
            lp.run(az.r()); hp.run(lp.lp); lp2.run(az.r()); hp2.run(lp2.lp);
            double cl = hp.hp * ce * 0.5, cr = hp2.hp * ce * 0.5;
            rv.run(cl + boom * 0.15, cr + boom * 0.15);
            out[2 * i] = (float) (Math.tanh((boom + cl + rv.oL * 0.55) * 1.2) / Math.tanh(1.2));
            out[2 * i + 1] = (float) (Math.tanh((boom + cr + rv.oR * 0.55) * 1.2) / Math.tanh(1.2));
        }
        return pico(out, 0.9);
    }

    /** La caída de graves: un seno que baja dos octavas desde la raíz (entre 55 y 110 Hz), algo saturado. */
    static float[] caida(double raiz, double dur) {
        int n = (int) Math.round(dur * SR);
        float[] out = new float[n * 2];
        while (raiz > 110) raiz /= 2;
        while (raiz < 55) raiz *= 2;
        double ph = 0;
        for (int i = 0; i < n; i++) {
            double t = i / (double) SR, u = i / (double) n;
            double f = raiz * Math.pow(0.25, Math.pow(u, 1.5));
            ph += f / SR;
            double e = Math.min(1, t / 0.004) * Math.exp(-t / (dur * 0.45)) * Math.min(1, (n - i) / (SR * 0.02));
            double v = Math.sin(2 * Math.PI * ph) + 0.18 * Math.sin(4 * Math.PI * ph);
            v = Math.tanh(v * 1.8) / Math.tanh(1.8) * e * 0.8;
            out[2 * i] = out[2 * i + 1] = (float) v;
        }
        return pico(out, 0.85);
    }

    /** La bajada: ruido que se cierra de agudo a grave y se va apagando (lo contrario de una subida). */
    static float[] bajada(double dur, long seed) {
        int n = (int) Math.round(dur * SR);
        float[] out = new float[n * 2];
        Azar az = new Azar(seed);
        NovaFx.Svf l = new NovaFx.Svf(), r = new NovaFx.Svf();
        for (int i = 0; i < n; i++) {
            double u = i / (double) n;
            if ((i & 15) == 0) { double f = 9000 * Math.pow(250 / 9000.0, u); l.set(f, 1.6); r.set(f * 0.96, 1.6); }
            double e = Math.min(1, i / (SR * 0.01)) * Math.pow(1 - u, 1.5);
            l.run(az.r()); r.run(az.r());
            out[2 * i] = (float) (l.bp * e * 0.8); out[2 * i + 1] = (float) (r.bp * e * 0.8);
        }
        return pico(out, 0.7);
    }

    /**
     * El redoble: la caja cada vez más deprisa (corcheas, luego semicorcheas y en el último golpe fusas), cada vez más
     * fuerte y más aguda. golpes: cuántos tiempos dura; beat: lo que dura un tiempo (s).
     */
    static float[] redoble(int golpes, double beat, long seed) {
        int n = (int) Math.round((golpes * beat + 0.4) * SR);
        float[] out = new float[n * 2];
        float[] c = caja(seed);
        double[] hits = golpesRedoble(golpes, beat);
        int total = hits.length;
        for (int h = 0; h < total; h++) {
            double u = h / (double) Math.max(1, total - 1);
            suma(out, c, (int) Math.round(hits[h] * SR), 0.3 + 0.7 * u * u);
        }
        // (y un paso alto que sube: cada vez menos cuerpo, más tensión)
        NovaFx.Svf l = new NovaFx.Svf(), r = new NovaFx.Svf();
        int ne = (int) Math.round(golpes * beat * SR);
        for (int i = 0; i < n; i++) {
            if ((i & 15) == 0) { double u = Math.min(1, i / (double) Math.max(1, ne)); double f = 150 * Math.pow(8, u); l.set(f, 0.7); r.set(f, 0.7); }
            l.run(out[2 * i]); r.run(out[2 * i + 1]);
            out[2 * i] = (float) l.hp; out[2 * i + 1] = (float) r.hp;
        }
        return pico(out, 0.8);
    }

    /** Cuándo suena cada golpe del redoble (s): la primera mitad en corcheas, luego semicorcheas y el último tiempo en fusas. */
    static double[] golpesRedoble(int golpes, double beat) {
        ArrayList<Double> hits = new ArrayList<>();
        for (int k = 0; k < golpes; k++) {
            int left = golpes - k, sub = left > golpes / 2 && golpes >= 4 ? 2 : left > 1 ? 4 : 8;
            for (int j = 0; j < sub; j++) hits.add((k + j / (double) sub) * beat);
        }
        double[] o = new double[hits.size()]; for (int i = 0; i < o.length; i++) o[i] = hits.get(i);
        return o;
    }

    // ======================================================================================== 3b · la caja de ritmos
    /**
     * 8.0 fase 5 · Los ritmos de la caja de ritmos de Nova (para sus intros y finales de DJ): 16 pasos por compás de
     * bombo, caja, palmas, charles cerrado y charles abierto («X» fuerte, «x» normal, «o» flojo, «.» nada) y el swing
     * (cuánto se retrasan las semicorcheas de en medio de cada tiempo, en pasos).
     */
    static final String[] RITMOS = { "techno", "house", "edm", "hiphop", "dembow", "fiesta" };
    private static final String[][] PAT = {
        // bombo               caja                  palmas                charles cerrado       charles abierto
        { "X...X...X...X...", "................", "....x.......x...", "oooooooooooooooo", "..x...x...x...x." },   // techno
        { "X...X...X...X...", "................", "....X.......X...", "o.o.o.o.o.o.o.o.", "..x...x...x...x." },   // house
        { "X...X...X...X...", "....x.......x...", "....X.......X...", "..x...x...x...x.", "..............x." },   // edm
        { "X......x..x.....", "....X.......X...", "................", "x.x.x.x.x.x.x.x.", "................" },   // hip-hop (boom bap)
        { "X...x...X...x...", "...x..x....x..x.", "................", "o.o.o.o.o.o.o.o.", "................" },   // dembow
        { "X...X...X...X...", "................", "....x.......x...", "x.x.x.x.x.x.x.x.", "..o...o...o...o." },   // fiesta
    };
    private static final double[] SWING = { 0, 0.12, 0, 0.34, 0.1, 0 };
    static int ritmoIdx(String patron) { for (int i = 0; i < RITMOS.length; i++) if (RITMOS[i].equals(patron)) return i; return RITMOS.length - 1; }
    private static double vel(char c) { return c == 'X' ? 1 : c == 'x' ? 0.72 : c == 'o' ? 0.4 : 0; }

    /**
     * El ritmo patron durante pasos semicorcheas (beat: un golpe, s). crece: el primer cuarto, solo el bombo; luego
     * entran los charles y, en la segunda mitad, todo (como un DJ que va subiendo los canales de su caja de ritmos).
     */
    static float[] ritmo(String patron, int pasos, double beat, boolean crece, long seed) {
        int pi = ritmoIdx(patron);
        String[] pt = PAT[pi];
        double paso = beat / 4;
        int n = (int) Math.round((pasos * paso + 0.7) * SR);
        float[] out = new float[n * 2];
        double tono = pi == 0 ? 46 : pi == 3 ? 55 : 50;
        float[][] g = { bombo(tono, seed), caja(seed + 1), palmas(seed + 2), charles(false, seed + 3), charles(true, seed + 4) };
        final double[] mix = { 1, 0.62, 0.55, 0.42, 0.36 };
        Azar az = new Azar(seed + 5);
        for (int k = 0; k < pasos; k++) {
            int st = k % 16;
            double u = k / (double) Math.max(1, pasos);
            double t = k * paso + (st % 4 == 2 ? SWING[pi] * paso : 0);
            for (int v = 0; v < 5; v++) {
                double a = vel(pt[v].charAt(st));
                if (a <= 0) continue;
                if (crece && pasos >= 32 && ((v > 0 && u < 0.25) || ((v == 1 || v == 2 || v == 4) && u < 0.5))) continue;
                a *= mix[v] * (0.92 + 0.08 * az.u());
                suma(out, g[v], (int) Math.round(t * SR), a);
            }
        }
        return pico(out, 0.8);
    }

    /** Las tres notas del acorde del tono k (0-11 mayor, 12-23 menor), con la raíz en la octava de base (midi). */
    static int[] acorde(int k, int base) {
        int pc = ((k % 12) + 12) % 12; boolean menor = k >= 12;
        int r = base + ((pc - base % 12) + 12) % 12;
        return new int[] { r, r + (menor ? 3 : 4), r + 7 };
    }
    /** La raíz del tono k en la octava de base (midi). Sin tono: La. */
    static int raiz(int k, int base) { int pc = k < 0 ? 9 : k % 12; return base + ((pc - base % 12) + 12) % 12; }

    /** El patch del arpegio: «sierra» (analógico, para electrónica) o «fm» (campanitas, para fiesta y reguetón). */
    static Patch patchArpegio(boolean fm) {
        Patch p = new Patch();
        if (fm) {
            p.osc = FM; p.fmRatio = 3.5f; p.fmIndice = 2.4f; p.fmCae = 0.85f; p.voces = 2; p.desafina = 0.08f; p.abre = 0.6f;
            p.corte = 3000; p.corteFin = 9000; p.reso = 0.6f; p.a = 0.002f; p.d = 0.25f; p.s = 0.15f; p.r = 0.12f;
            p.fa = 0.001f; p.fd = 0.18f; p.fs = 0; p.fr = 0.1f; p.vol = 0.42f;
        } else {
            p.osc = SIERRA; p.osc2 = CUADRADA; p.semi2 = 12; p.mezcla2 = 0.3f; p.voces = 3; p.desafina = 0.12f; p.abre = 0.7f;
            p.corte = 500; p.corteFin = 5500; p.reso = 1.3f; p.envF = 1.8f; p.fa = 0.001f; p.fd = 0.12f; p.fs = 0; p.fr = 0.08f;
            p.a = 0.002f; p.d = 0.15f; p.s = 0.35f; p.r = 0.08f; p.vol = 0.4f;
        }
        return p;
    }

    /** El colchón: el acorde con una wavetable que va de suave a voz, 5 voces, entrando y saliendo despacio. */
    static float[] colchon(int[] notas, double dur, long seed) {
        Patch p = new Patch();
        p.osc = TABLA; p.tabla = 0.1f; p.tablaFin = 0.5f; p.voces = 5; p.desafina = 0.16f; p.abre = 0.9f;
        p.corte = 1700; p.reso = 0.6f; p.lfoHz = 0.22f; p.lfoCorte = 0.5f;
        p.a = (float) Math.min(2.5, dur * 0.35); p.d = 0.5f; p.s = 1; p.r = (float) Math.min(2.5, dur * 0.35); p.vol = 0.3f;
        double g = Math.max(0.2, dur - p.r);
        float[] out = null;
        for (int k = 0; k < notas.length; k++) {
            float[] nt = nota(p, hz(notas[k]), hz(notas[k]), g, seed + k * 131L);
            if (out == null) out = new float[nt.length]; suma(out, nt, 0, 1 / Math.sqrt(notas.length));
        }
        return out == null ? new float[2] : pico(out, 0.5);
    }

    // ======================================================================================== 4 · los sonidos de la partitura
    // (8.2 beta 2 · y las capas de su banda, NovaBanda: batería, bajo, acordes, melodía y textura)
    static final String[] TIPOS = { "subida", "golpe", "caida", "bajada", "redoble", "arpegio", "colchon", "ritmo", "bombo", "caja", "charles", "palmas",
        "bateria", "bajo", "acordes", "melodia", "textura" };
    static final String[] NOMBRES = { "Subida", "Golpe", "Caída de graves", "Bajada", "Redoble", "Arpegio", "Colchón", "Ritmo", "Bombo", "Caja", "Charles", "Palmas",
        "Batería", "Bajo", "Acordes", "Melodía", "Textura" };
    static String nombre(String t) { for (int i = 0; i < TIPOS.length; i++) if (TIPOS[i].equals(t)) return NOMBRES[i]; return t; }

    /** Un sonido de Nova en el remix: qué es, en qué canción (del orden), en qué compás de su trozo, cuánto dura, su volumen y su tono. */
    static final class Sonido {
        String t; int pista; float compas, compases, vol = 1; int tono = -1; String forma = "";
        // 8.2 beta 2 · los de la banda de Nova (NovaBanda): su papel en el remix (intro, groove, subida, drop, paron o
        // final), su energía al empezar y al acabar (0 a 1), sus dados, el acorde de cada golpe (0–11 mayor, 12–23 menor,
        // -1 no se sabe), si lleva palmas y caja (solo si la canción ya no lleva su batería) y en qué compás de su papel empieza
        String parte = ""; float energia = 1, energia2 = 1; long var; byte[] ac; boolean palmas = true; int compas0;
        // 8.2 beta 3 · otra variante de su receta (0: la de sus dados): Nova QC la cambia en un bloque que ya ha sonado igual
        // dos veces (otro charles, otro bajo, otros golpes de acorde u otra melodía; el bombo sigue igual)
        int alt;
        // 8.2 beta 5 · cómo entra el remix (NovaBanda.E_…: 0, la de antes) y, en la entrada «filtro», el paso bajo al empezar y al
        // acabar el sonido (Hz; 0: sin filtro)
        int entrada; float lp0, lp1;
        // 8.3 · «menos es más»: un sonido de la banda que acompaña a la canción sin quitarle su batería ni su bajo
        boolean apoyo;
        Sonido(String t, int pista, float compas, float compases, float vol, int tono) { this.t = t; this.pista = pista; this.compas = compas; this.compases = compases; this.vol = vol; this.tono = tono; }
        Sonido forma(String f) { forma = f; return this; }
        Sonido copia() {
            Sonido c = new Sonido(t, pista, compas, compases, vol, tono).forma(forma);
            c.parte = parte; c.energia = energia; c.energia2 = energia2; c.var = var; c.ac = ac == null ? null : ac.clone(); c.palmas = palmas; c.compas0 = compas0; c.alt = alt; c.entrada = entrada; c.lp0 = lp0; c.lp1 = lp1; c.apoyo = apoyo;
            return c;
        }
        /** 8.2 beta 2 · Si es de la banda de Nova. */
        boolean banda() { return NovaBanda.esCapa(t); }
        String json() {
            String b = "";
            if (banda()) {
                StringBuilder q = new StringBuilder(String.format(Locale.US, ",\"parte\":\"%s\",\"energia\":[%s,%s],\"dados\":%d,\"palmas\":%b,\"desde\":%d", parte,
                    NovaFx.num(energia), NovaFx.num(energia2), var, palmas, compas0));
                if (alt != 0) q.append(",\"variante\":").append(alt);
                if (entrada != 0) q.append(",\"entrada\":\"").append(NovaBanda.ENTRADAS[Math.max(0, Math.min(entrada, NovaBanda.ENTRADAS.length - 1))]).append('"');
                if (apoyo) q.append(",\"apoyo\":true");
                if (lp0 > 0) q.append(",\"filtro\":[").append(Math.round(lp0)).append(',').append(Math.round(lp1)).append(']');
                // (los acordes, donde cambian: «golpe:acorde»)
                if (ac != null) { q.append(",\"acordes\":\""); int last = -99; boolean first = true; for (int j = 0; j < ac.length; j++) if (ac[j] != last) { q.append(first ? "" : ",").append(j).append(':').append(NovaRemix.keyCode(ac[j])); last = ac[j]; first = false; } q.append('"'); }
                b = q.toString();
            }
            return String.format(Locale.US, "{\"t\":\"%s\",\"pista\":%d,\"compas\":%s,\"compases\":%s,\"vol\":%s,\"tono\":\"%s\"%s%s}", t, pista, NovaFx.num(compas), NovaFx.num(compases),
                NovaFx.num(vol), NovaRemix.keyCode(tono), forma.isEmpty() ? "" : ",\"forma\":\"" + forma + "\"", b);
        }
        static String json(List<Sonido> l) { StringBuilder b = new StringBuilder("["); for (int i = 0; i < l.size(); i++) { if (i > 0) b.append(','); b.append(l.get(i).json()); } return b.append(']').toString(); }
    }

    /** El sonido s, ya tocado (estéreo intercalado), con el tiempo de un golpe beat (s). */
    static float[] toca(Sonido s, double beat, long seed) {
        double dur = Math.max(beat, s.compases * 4 * beat);
        float[] out;
        switch (s.t) {
            case "subida": out = subida(dur, hz(raiz(s.tono, 45)), "dos".equals(s.forma), seed); break;
            case "golpe": out = golpe(seed); break;
            case "caida": out = caida(hz(raiz(s.tono, 33)), Math.max(1.2, Math.min(3.5, dur))); break;
            case "bajada": out = bajada(dur, seed); break;
            case "redoble": out = redoble(Math.max(1, (int) Math.round(dur / beat)), beat, seed); break;
            case "arpegio": out = pico(arpegio(patchArpegio("fm".equals(s.forma)), acorde(s.tono < 0 ? 21 : s.tono, 57), beat / 4, 0.7, ARP_SUBE, 2, dur, seed), 0.6); break;
            case "colchon": out = colchon(acorde(s.tono < 0 ? 21 : s.tono, 52), dur, seed); break;
            case "ritmo": out = ritmo(s.forma, Math.max(1, (int) Math.round(dur / beat * 4)), beat, s.compases >= 4, seed); break;
            case "bombo": out = bombo(48, seed); break;
            case "caja": out = caja(seed); break;
            case "charles": out = charles("abierto".equals(s.forma), seed); break;
            case "palmas": out = palmas(seed); break;
            case "bateria": case "bajo": case "acordes": case "melodia": case "textura": return NovaBanda.toca(s, beat, seed);   // (8.2 beta 2 · ya con su volumen)
            default: out = new float[2];
        }
        if (s.vol != 1) for (int i = 0; i < out.length; i++) out[i] *= s.vol;
        return out;
    }

    /**
     * Para escucharlos en el Estudio: unos segundos de cada sonido, en el tono k y a bpm. La batería suena con un ritmo
     * de dos compases; la subida y el redoble acaban en su golpe; la caída de graves empieza con el suyo.
     */
    static float[] demo(String t, int k, double bpm) { return demo(t, k, bpm, ""); }
    /** (8.0 fase 5) patron: el ritmo de la caja de ritmos para «ritmo» (el del estilo o la personalidad del remix). */
    static float[] demo(String t, int k, double bpm, String patron) { return pico(demo0(t, k, bpm, patron), 0.9); }
    private static float[] demo0(String t, int k, double bpm, String patron) {
        double b = 60 / bpm; int bt = (int) Math.round(b * SR);
        if (NovaBanda.esCapa(t)) return NovaBanda.demo(t, patron, k, bpm);   // (8.2 beta 2 · la banda, en el género del remix)
        switch (t) {
            case "ritmo": return ritmo(patron, 32, b, false, 21);
            case "bombo": case "caja": case "charles": case "palmas": {
                float[] out = new float[(int) ((8 * b + 0.7) * SR) * 2];
                float[] kk = bombo(48, 1), sn = caja(2), hh = charles(false, 3), ho = charles(true, 4), cl = palmas(5);
                for (int j = 0; j < 8; j++) {
                    int at = j * bt;
                    suma(out, kk, at, t.equals("bombo") ? 1 : 0.8);
                    if (j % 2 == 1) { if (!t.equals("bombo")) suma(out, t.equals("palmas") ? cl : sn, at, t.equals("charles") ? 0.6 : 1); }
                    if (!t.equals("bombo")) { suma(out, hh, at + bt / 2, t.equals("charles") ? 0.9 : 0.45); suma(out, j == 7 && t.equals("charles") ? ho : hh, at, t.equals("charles") ? 0.6 : 0.3); }
                }
                return out;
            }
            case "subida": case "redoble": {
                Sonido s = new Sonido(t, 0, 0, 2, 1, k);
                float[] a = toca(s, b, 11), g = golpe(12);
                int at = (int) Math.round(8 * b * SR);
                float[] out = new float[(at + g.length / 2) * 2];
                suma(out, a, 0, t.equals("redoble") ? 0.9 : 1); suma(out, g, at, 0.9);
                return out;
            }
            case "caida": {
                float[] g = golpe(12), c = caida(hz(raiz(k, 33)), 2.5);
                float[] out = new float[Math.max(g.length, c.length)];
                suma(out, g, 0, 0.8); suma(out, c, 0, 1);
                return out;
            }
            case "arpegio": return toca(new Sonido("arpegio", 0, 0, 2, 1, k), b, 13);
            case "colchon": return toca(new Sonido("colchon", 0, 0, 3, 1, k), b, 14);
            case "golpe": return golpe(12);
            case "bajada": return bajada(8 * b, 15);
            default: return new float[2];
        }
    }

    /** (8.0 fase 5) Lo que dura el sonido s, más o menos (s), con el tiempo de un golpe beat (s): para saber dónde acaba. */
    static double largo(Sonido s, double beat) {
        if (s.banda()) return NovaBanda.largo(s, beat);
        double dur = Math.max(beat, s.compases * 4 * beat);
        switch (s.t) {
            case "golpe": return 3.5;
            case "caida": return Math.max(1.2, Math.min(3.5, dur));
            case "bombo": case "caja": case "charles": case "palmas": return 0.6;
            default: return dur + 0.7;
        }
    }

    /** El pico (para probar). */
    static double pico(float[] x) { double p = 0; for (float v : x) p = Math.max(p, Math.abs(v)); return p; }
    static List<String> tipos() { return Arrays.asList(TIPOS); }
}
