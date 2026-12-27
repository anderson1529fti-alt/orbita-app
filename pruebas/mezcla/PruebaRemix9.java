import java.io.File;
import java.util.*;

/**
 * 9.0 · Lo nuevo del remix: efectos solo en la voz o solo en la base, los que cantan van en los acordes de la canción. Las canciones son
 * inventadas y se oyen de verdad: la música suena a la izquierda y la voz a la derecha, así que separarlas es quedarse con un lado y se ve
 * qué toca cada cosa. Uso: pruebas/mezcla/remix9.sh
 */
public class PruebaRemix9 {
    static final int SR = 44100;
    static int bien, mal;
    static void mira(String que, boolean ok, String como) { if (ok) bien++; else mal++; System.out.println((ok ? "BIEN  " : "MAL   ") + que + (como.isEmpty() ? "" : "  " + como)); }
    static String n(double v) { return String.format(Locale.US, "%.1f", v); }

    // ---------------------------------------------------------------- canciones inventadas, con su sonido
    static final Map<String, float[]> SONIDO = new HashMap<>();
    static final class Dec implements NovaAudioEngine.Decoder {
        final float[] w; int p; Dec(float[] w) { this.w = w; }
        public int sampleRate() { return SR; }
        public int channels() { return 2; }
        public long durationUs() { return w.length / 2 * 1000000L / SR; }
        public int read(float[] d, int max) { int k = Math.min(max, w.length / 2 - p); if (k <= 0) return -1; System.arraycopy(w, 2 * p, d, 0, 2 * k); p += k; return k; }
        public void seekUs(long us) { p = (int) Math.max(0, Math.min(w.length / 2, us * SR / 1000000L)); }
        public void close() { }
    }
    /** Separa por lados: la voz es lo de la derecha. */
    static final class Lados implements NovaRemix.Separator {
        int runs; public int ctx() { return 3072; } public int block() { return 65536; }
        public float[] vocals(float[] in) { runs++; float[] o = new float[block() * 2]; for (int i = 0; i < block(); i++) o[2 * i + 1] = in[2 * (ctx() + i) + 1]; return o; }
    }
    /** Las cuatro pistas de una de [hace]: la voz es el lado derecho y la batería, el izquierdo. */
    static final class Pistas implements NovaRemix.Stems {
        public int ctx() { return 3072; } public int block() { return 65536; } public int puede() { return 7; }
        public float[] vocals(float[] in) { return stems(in, NovaRemix.P_VOZ)[0]; }
        public float[][] stems(float[] in, int need) { float[][] o = new float[3][]; for (int k = 0; k < 3; k++) if ((need & 1 << k) != 0) { o[k] = new float[block() * 2]; if (k < 2) for (int i = 0; i < block(); i++) o[k][2 * i + 1 - k] = in[2 * (ctx() + i) + 1 - k]; } return o; }
    }
    /** compases a 120: a la izquierda, un tono por compás ([nota] sobre 220 Hz) con un golpe en cada pulso; a la derecha, la voz (600 Hz) en los compases [voz). */
    static NovaRemix.Song hace(String id, int bars, int tono, int[] nota, int... voz) { return hace(id, bars, tono, false, nota, voz); }
    /** rara: la voz es un soplido, con todas las frecuencias (así el robot canta su acorde entero). */
    static NovaRemix.Song hace(String id, int bars, int tono, boolean rara, int[] nota, int... voz) {
        final Random az = new Random(5); final double bar = 2; float[] w = new float[(int) (bars * bar * SR) * 2]; double ph = 0, pv = 0;
        for (int i = 0; i < w.length / 2; i++) {
            double t = i / (double) SR; int b = (int) (t / bar); double g = (t * 2) % 1; ph += 220 * Math.pow(2, nota[b % nota.length] / 12.0) / SR; pv += 600.0 / SR;
            boolean c = false; for (int k = 0; k + 1 < voz.length; k += 2) if (b >= voz[k] && b < voz[k + 1]) c = true;
            w[2 * i] = (float) (0.10 * Math.sin(2 * Math.PI * ph) + 0.12 * Math.exp(-g * 12) * Math.sin(2 * Math.PI * 70 * t)); w[2 * i + 1] = !c ? 0 : (float) (rara ? 0.12 * (az.nextDouble() * 2 - 1) : 0.12 * Math.sin(2 * Math.PI * pv));
        }
        SONIDO.put(id, w); return datos(id, bars, tono, voz);
    }
    /** La canción, sin su sonido: su rejilla, su tono y dónde canta. */
    static NovaRemix.Song datos(String id, int bars, int tono, int... voz) {
        final double bar = 2; NovaRemix.Song s = new NovaRemix.Song(id, id, id);
        s.dur = bars * bar; s.bpm = 120; s.key = tono; s.keyOut = tono; s.grid = true; s.conf = 4; s.energy = 0.6; s.loud = -8;   // (así suena floja y el compresor del final, que junta los dos lados, no actúa)
        s.barT = new double[bars + 1]; for (int i = 0; i <= bars; i++) s.barT[i] = i * bar;
        s.barE = new float[bars]; Arrays.fill(s.barE, -20);
        s.beats = new double[4 * bars]; for (int i = 0; i < 4 * bars; i++) s.beats[i] = i * bar / 4;
        s.fps = 20; s.ms = new float[(int) (s.dur * 20)]; Arrays.fill(s.ms, 0.01f);
        int[] t = new int[voz.length]; for (int i = 0; i < voz.length; i++) t[i] = (int) Math.round(voz[i] * bar * 10); s.vt = NovaEscucha.deTramos(t, s.dur);
        return s;
    }
    static NovaRemix.Opts solo(String fx) { NovaRemix.Opts o = new NovaRemix.Opts(); o.novaFx = false; o.novaSynth = false; o.banda = false; o.arreglos = false; o.stems = true; o.segT = new double[][] { { 0, 48 } }; o.fx = new String[] { fx }; return o; }
    static NovaRemix.Renderer motor(NovaRemix.Plan p, NovaRemix.Separator sp) { NovaRemix.Renderer r = new NovaRemix.Renderer(p, src -> new Dec(SONIDO.get(src)), new NovaRemix.Voices()).sep(sp); r.crudo = true; return r; }
    static float[] suena(NovaRemix.Renderer r) throws Exception {
        float[] all = new float[(int) (r.total + SR) * 2], buf = new float[8192]; int n = 0;
        while (true) { int k = r.read(buf, 4096); if (k < 0) break; System.arraycopy(buf, 0, all, n * 2, k * 2); n += k; }
        r.close(); return Arrays.copyOf(all, 2 * n);
    }
    static String fx(NovaFx.Spec... l) { return NovaFx.Spec.json(Arrays.asList(l)); }
    /** Lo fuerte que suena un lado (0 izquierda, 1 derecha) de a a b s (dB). */
    static double lado(float[] w, int l, double a, double b) { double s = 0; int k = 0; for (int i = (int) (a * SR); i < (int) (b * SR) && 2 * i + 1 < w.length; i++) { s += w[2 * i + l] * w[2 * i + l]; k++; } return 10 * Math.log10(s / Math.max(1, k) + 1e-20); }
    static double tono(float[] w, int l, double f, double a, double b) { double re = 0, im = 0; int i0 = (int) (a * SR), i1 = (int) (b * SR); for (int i = i0; i < i1; i++) { double q = 2 * Math.PI * f * i / SR, h = 0.5 - 0.5 * Math.cos(2 * Math.PI * (i - i0) / (i1 - i0)); re += w[2 * i + l] * h * Math.cos(q); im += w[2 * i + l] * h * Math.sin(q); } return 20 * Math.log10(4 * Math.hypot(re, im) / (i1 - i0) + 1e-12); }
    static double dif(float[] a, float[] b, int l, double t0, double t1) { double m = 0; for (int i = (int) (t0 * SR); i < (int) (t1 * SR) && 2 * i + 1 < Math.min(a.length, b.length); i++) m = Math.max(m, Math.abs(a[2 * i + l] - b[2 * i + l])); return m; }

    // ---------------------------------------------------------------- 1 · un efecto, solo en la voz o solo en la base
    static void aparte() throws Exception {
        System.out.println("== 1 · efectos solo en la voz o solo en la base");
        NovaRemix.Song s = hace("una", 24, 9, new int[] { 0, 3, 5, 7 }, 2, 10, 14, 22);
        NovaFx.Spec tapa = new NovaFx.Spec("paso_bajo").p("frec", 60), tv = tapa.copia(), tb = tapa.copia(); tv.en = "voz"; tb.en = "base";
        NovaFx.Spec ida = NovaFx.Spec.lista(fx(tv)).get(0); mira("se guarda y se lee en qué suena", ida.en.equals("voz") && NovaFx.Spec.lista(fx(tapa)).get(0).en.isEmpty() && tv.copia().en.equals("voz") && !fx(tapa).contains("\"en\""), fx(tv));
        float[] w0 = suena(motor(NovaRemix.plan(List.of(s.copy()), solo("[]")), new Lados()));
        NovaRemix.Renderer rv = motor(NovaRemix.plan(List.of(s.copy()), solo(fx(tv))), new Lados()); float[] wv = suena(rv);
        double t0 = rv.decks.get(0).outBar(0); mira("(la canción de la prueba suena desde el principio)", Math.abs(t0) < 0.01 && lado(w0, 0, 10, 14) > -30 && lado(w0, 1, 10, 14) > -30 && lado(w0, 1, 22, 26) < -80, n(t0) + " s · base " + n(lado(w0, 0, 10, 14)) + " · voz " + n(lado(w0, 1, 10, 14)) + " · callada " + n(lado(w0, 1, 22, 26)) + " dB");
        mira("solo en la voz: la voz cambia y la base se queda igual", dif(w0, wv, 0, 1, 44) < 2e-5 && lado(wv, 1, 10, 14) < lado(w0, 1, 10, 14) - 25, "base " + String.format(Locale.US, "%.6f", dif(w0, wv, 0, 1, 44)) + " · voz " + n(lado(wv, 1, 10, 14) - lado(w0, 1, 10, 14)) + " dB");
        float[] wb = suena(motor(NovaRemix.plan(List.of(s.copy()), solo(fx(tb))), new Lados()));
        mira("solo en la base: la base cambia y la voz se queda igual", dif(w0, wb, 1, 1, 44) < 2e-5 && tono(wb, 0, 220 * Math.pow(2, 5 / 12.0), 12.2, 13.8) < tono(w0, 0, 220 * Math.pow(2, 5 / 12.0), 12.2, 13.8) - 25, "voz " + String.format(Locale.US, "%.6f", dif(w0, wb, 1, 1, 44)));
        float[] ws = suena(motor(NovaRemix.plan(List.of(s.copy()), solo(fx(tv))), null));
        mira("sin poder separar la voz, el efecto va en toda la canción", lado(ws, 1, 10, 14) < lado(w0, 1, 10, 14) - 25 && tono(ws, 0, 220 * Math.pow(2, 5 / 12.0), 12.2, 13.8) < tono(w0, 0, 220 * Math.pow(2, 5 / 12.0), 12.2, 13.8) - 20, "");
        NovaRemix.Opts sin = solo(fx(tv)); sin.stems = false; NovaRemix.Renderer rs = motor(NovaRemix.plan(List.of(s.copy()), sin), null);
        mira("sin voces separadas en el móvil no se separa nada", rs.sepSecs() == 0, ""); rs.close();
        // solo se separa el rato en que suena (separar cuesta): del compás 4 al 8, con un poco de margen
        NovaFx.Spec rato = tv.copia().m(0).c("m", 4, 0, 4.01f, 1, 8, 1, 8.01f, 0); NovaRemix.Renderer rr = motor(NovaRemix.plan(List.of(s.copy()), solo(fx(rato))), new Lados()); double ss = rr.sepSecs(); float[] wr = suena(rr);
        mira("solo se separa la voz el rato en que hace falta", ss > 7.9 && ss < 12.5 && dif(w0, wr, 1, 0.5, 7.5) < 2e-5 && lado(wr, 1, 10, 14) < lado(w0, 1, 10, 14) - 25 && dif(w0, wr, 1, 18, 20) < 2e-5, n(ss) + " s de 48");
        // la cola de un eco puesto solo en la voz sigue sonando aunque ya no se separe
        NovaFx.Spec eco = new NovaFx.Spec("ping_pong").p("tiempo", 1).p("realim", 0.6f).m(0).c("m", 8, 0, 8.01f, 0.8f, 9.9f, 0.8f, 10, 0); eco.en = "voz"; float[] we = suena(motor(NovaRemix.plan(List.of(s.copy()), solo(fx(eco))), new Lados()));
        mira("un eco solo en la voz: su cola sigue, y la base no lleva eco", lado(we, 1, 20.3, 21) > -50 && Math.abs(lado(we, 0, 20.3, 21) - lado(w0, 0, 20.3, 21)) < 1.5, n(lado(we, 1, 20.3, 21)) + " dB");
        // voz troceada en la voz: la base sigue sonando tal cual y la voz suena también donde nadie cantaba
        NovaFx.Spec tr = new NovaFx.Spec("trocea").m(0).c("m", 9, 0, 9.01f, 1, 12, 1, 12.01f, 0); tr.en = "voz"; float[] wt = suena(motor(NovaRemix.plan(List.of(s.copy()), solo(fx(tr))), new Lados()));
        mira("voz troceada solo en la voz: la base sigue entera y la voz suena donde nadie cantaba", dif(w0, wt, 0, 1, 44) < 2e-5 && lado(w0, 1, 21, 23.5) < -80 && lado(wt, 1, 21, 23.5) > -45, n(lado(wt, 1, 21, 23.5)) + " dB");
        // juntos: uno en la voz, otro en la base y otro en todo
        NovaFx.Spec baja = new NovaFx.Spec("eq").p("ganancia", 0); float[] w3 = suena(motor(NovaRemix.plan(List.of(s.copy()), solo(fx(tv, tb, baja))), new Lados()));
        mira("uno en la voz y otro en la base, a la vez", lado(w3, 1, 10, 14) < lado(w0, 1, 10, 14) - 25 && tono(w3, 0, 220 * Math.pow(2, 5 / 12.0), 12.2, 13.8) < tono(w0, 0, 220 * Math.pow(2, 5 / 12.0), 12.2, 13.8) - 25, "");
    }

    // ---------------------------------------------------------------- 2 · los que cantan, en los acordes de la canción
    /** El acorde (0–11 mayor, 12–23 menor) que más se parece a lo que suena a la derecha: sus tres notas, en tres octavas. */
    static int acorde(float[] w, double a, double b) {
        double[] no = new double[12]; for (int k = 0; k < 12; k++) for (int o = 0; o < 3; o++) no[k] += Math.pow(10, tono(w, 1, 130.813 * Math.pow(2, k / 12.0 + o), a, b) / 10);
        double tot = 0; for (double x : no) tot += x; int mejor = -1; double mv = -1; for (int c = 0; c < 24; c++) { int r = c % 12, t = c < 12 ? 4 : 3; double v = Math.sqrt(no[r] / tot) + Math.sqrt(no[(r + t) % 12] / tot) + Math.sqrt(no[(r + 7) % 12] / tot); if (v > mv) { mv = v; mejor = c; } }
        return mejor;
    }
    static void acordes() throws Exception {
        System.out.println("== 2 · el robot canta en los acordes de la canción");
        NovaRemix.Song s = hace("ac", 24, 0, true, new int[] { 3 }, 0, 24);   // (en Do mayor: Do, La menor, Fa, Sol, cada cuatro compases; y uno que no es de su tono)
        s.acT = new double[] { 0, 8, 16, 24, 32, 36 }; s.acK = new byte[] { 0, 21, 5, 7, 6, 0 };
        NovaFx.Spec ro = new NovaFx.Spec("robot"); ro.en = "voz";
        for (int sh = 0; sh <= 1; sh++) {
            NovaRemix.Plan p = NovaRemix.plan(List.of(s.copy()), solo(fx(ro))); NovaRemix.Song q = p.order.get(0); if (sh == 1) { q.shift = 1; q.keyOut = 1; }
            float[] w = suena(motor(p, new Lados())); int[] es = { 0, 21, 5, 7 }; boolean ok = true; StringBuilder b = new StringBuilder();
            for (int k = 0; k < 4; k++) { int c = acorde(w, k * 8 + 1, k * 8 + 7.5); ok &= c == NovaRemix.shiftChord(es[k], sh); b.append(NovaRemix.keyCode(c)).append(' '); }
            mira("la voz de robot va cambiando con los acordes" + (sh == 1 ? ", también si la canción se ha subido medio tono" : ""), ok, b.toString());
            // (el quinto acorde, Fa sostenido mayor, no es de Do mayor: es que se ha oído mal; se queda en el de antes)
            int c5 = acorde(w, 32.5, 35.5); mira("… y un acorde que no es de su tono no lo canta: sigue en el de antes", c5 == NovaRemix.shiftChord(7, sh), NovaRemix.keyCode(c5));
        }
        // la subida del total acaba en la nota de la canción que manda
        NovaRemix.Opts o = solo("[]"); o.fxTotal = fx(new NovaFx.Spec("subida").p("dura", 16).p("fuerza", 6).c("activo", 3.999f, 0, 4, 1));
        NovaRemix.Song m = hace("su", 24, 5, new int[] { 3 }, 23, 24); float[] w = suena(motor(NovaRemix.plan(List.of(m), o), new Lados()));
        mira("una subida en el total llega a la nota de la canción (Fa)", tono(w, 1, 349.23, 15.5, 15.95) > tono(w, 1, 440, 15.5, 15.95) + 12 && lado(w, 1, 13, 15) > lado(w, 1, 8.5, 10) && lado(w, 1, 17, 20) < -70, n(tono(w, 1, 349.23, 15.5, 15.95)) + " dB");
    }

    // ---------------------------------------------------------------- 3 · Nova usa los efectos nuevos
    static final String[] NUEVAS = { "fundido:bombeo", "fundido:alrededor", "fundido:trocea", "fundido:robot", "filtro:bombeo", "filtro:alrededor", "bucle:trocea", "bucle:congela", "eco:congela", "eco:trocea",
        "corte:trocea", "corte:congela", "corte:medio", "rotura:trocea", "rotura:robot", "rotura:alrededor", "rotura:medio", "despedida:congela" };
    static final Set<String> TIPOS = Set.of("bombeo", "alrededor", "congela", "medio", "robot", "trocea", "subida");
    /** Como hace(), pero con sus partes (estrofas y estribillos): así Nova pone roturas. */
    static NovaRemix.Song conPartes(String id, int tono, int... voz) {
        NovaRemix.Song s = hace(id, 40, tono, true, new int[] { 0, 5, 7, 3 }, voz); s.secT = new double[] { 0, 16, 32, 48, 64 }; s.secK = new byte[] { 0, 1, 2, 1, 2 };
        for (int b = 0; b < 40; b++) s.barE[b] = b < 8 || b >= 24 && b < 32 ? -12 : -8; return s;
    }
    static void nova() throws Exception {
        System.out.println("== 3 · Nova usa los efectos nuevos");
        List<NovaRemix.Song> base = List.of(conPartes("n1", 0, 4, 12, 16, 40), conPartes("n2", 0, 0, 40), conPartes("n3", 21, 8, 24, 28, 40));
        int[] tts = { NovaRemix.BLEND, NovaRemix.FILTRO, NovaRemix.ROLL, NovaRemix.ECO, NovaRemix.CORTE }; String[] tn = { "fundido", "filtro", "bucle", "eco", "corte" };
        Map<String, Integer> salen = new TreeMap<>(), deClase = new HashMap<>(); int viejos = 0, sinVoz = 0, muchas = 0, callada = 0, planes = 0; Map<String, NovaRemix.Plan> una = new TreeMap<>();
        for (int fv = 1; fv <= 2; fv++) for (int st = 0; st < 2; st++) for (int q = 0; q < tts.length; q++) for (int sd = 1; sd <= 60; sd++) {
            NovaRemix.Opts o = new NovaRemix.Opts(); o.fxv = fv; o.stems = st == 1; o.seed = sd * 137 + q; o.style = q == 4 && sd % 4 == NovaRemix.CHILL ? NovaRemix.FIESTA : sd % 4; o.perSong = 60;
            if (sd % 5 == 0) o.perso = NovaRemix.TECHNO; else if (sd % 5 == 1) o.perso = NovaRemix.HOUSE; else if (sd % 5 == 2) o.perso = NovaRemix.EDM;
            o.order = new int[] { 0, 1, 2 }; o.tType = new int[] { tts[q], tts[q] }; o.tBars = new int[] { 4, 4 }; List<NovaRemix.Song> l = new ArrayList<>(); for (NovaRemix.Song s : base) l.add(s.copy());
            NovaRemix.Plan p = NovaRemix.plan(l, o); int v = 0;
            for (int i = 0; i < p.order.size(); i++) for (NovaFx.Spec e : p.fxDe(i)) {
                if (fv == 1 && (TIPOS.contains(e.t) || !e.en.isEmpty())) viejos++;
                if (e.en.equals("voz")) { v++; if (!p.stems) sinVoz++; if (i < p.vz.length && p.vz[i] == 1 && (p.trans[i] == NovaRemix.BLEND || p.trans[i] == NovaRemix.FILTRO) && e.ratos().get(0)[1] > p.order.get(i).len - 3) callada++; }
                if ((e.t.equals("robot") || e.t.equals("trocea")) && !e.en.equals("voz")) sinVoz++;
            }
            if (v > 3) muchas++;
            for (String r : p.recetas) if (fv == 1) { for (String x : NUEVAS) if (x.equals(r)) viejos++; } else { salen.merge(r, 1, Integer::sum); deClase.merge(r.substring(0, r.indexOf(':')), 1, Integer::sum); if (!una.containsKey(r)) una.put(r, p); }
            planes++;
        }
        List<String> faltan = new ArrayList<>(), pasan = new ArrayList<>(); for (String x : NUEVAS) { int k = salen.getOrDefault(x, 0), de = deClase.getOrDefault(x.substring(0, x.indexOf(':')), 1); if (k == 0) faltan.add(x); if (k > 0.3 * de) pasan.add(x + " " + k + "/" + de); }
        mira("Nova usa todos los nuevos", faltan.isEmpty(), faltan.isEmpty() ? NUEVAS.length + " recetas en " + planes + " remix" : "faltan " + faltan);
        mira("… y ninguno sale demasiado", pasan.isEmpty(), pasan.toString());
        mira("los remix guardados antes no los llevan (suenan igual que entonces)", viejos == 0, viejos + "");
        mira("los de la voz, solo si se puede separar, y solo en la voz", sinVoz == 0, sinVoz + "");
        mira("… como mucho tres por remix (separar cuesta)", muchas == 0, muchas + "");
        mira("… y nunca en una canción que se va sin su voz", callada == 0, callada + "");
        // cada uno, sonando de verdad
        List<String> malos = new ArrayList<>(); double pico = 0; for (String x : NUEVAS) {
            NovaRemix.Plan p = una.get(x); if (p == null) continue; NovaRemix.Renderer r = motor(p, p.stems ? new Lados() : null); r.crudo = false; float[] w = suena(r); double pk = 0; boolean roto = false; for (float y : w) { if (Float.isNaN(y)) roto = true; pk = Math.max(pk, Math.abs(y)); }
            pico = Math.max(pico, pk); if (roto || pk > 0.892 || w.length / 2 != r.total) malos.add(x);
        }
        mira("cada receta nueva suena limpia (sin pasarse ni romperse)", malos.isEmpty(), "pico " + String.format(Locale.US, "%.3f", pico) + " " + malos);
    }

    // ---------------------------------------------------------------- 4 · las combinaciones ya montadas
    /** Le da cuerpo a una de [hace], como el de una canción de verdad (medios y agudos, no solo un tono): a la izquierda, el acorde, el bombo y los platos; a la derecha, una voz con sus armónicos. */
    static void conCuerpo(String id, int[] nota) {
        final Random az = new Random(9); float[] w = SONIDO.get(id); double x = 0, v = 0, g0 = 0;
        for (int i = 0; i < w.length / 2; i++) {
            double t = i / (double) SR, f = 110 * Math.pow(2, nota[(int) (t / 2) % nota.length] / 12.0), pulso = (t * 2) % 1, medio = (t * 4 + 0.5) % 1;
            x += 0.45 * ((2 * ((f * t) % 1) - 1) + 0.6 * (2 * ((f * 1.4983 * t) % 1) - 1) - x); v += 0.4 * (2 * ((200 * t + 0.4 * Math.sin(2 * Math.PI * 5 * t)) % 1) - 1 - v); g0 += 0.02 * (v - g0);
            boolean canta = w[2 * i + 1] != 0;
            w[2 * i] = (float) (0.09 * x + 0.2 * Math.exp(-pulso * 14) * Math.sin(2 * Math.PI * 60 * t) + 0.05 * Math.exp(-medio * 25) * (az.nextDouble() * 2 - 1)); w[2 * i + 1] = canta ? (float) (0.12 * (v - g0)) : 0;
        }
    }
    /** Lo fuerte que se oye de a a b s (LUFS). */
    static double lufs(float[] w, double a, double b) { NovaFx.Medidor m = new NovaFx.Medidor(); for (int i = (int) (a * SR); i < (int) (b * SR) && 2 * i + 1 < w.length; i++) m.sale(w[2 * i], w[2 * i + 1]); return m.lufs(); }

    static void combos() throws Exception {
        System.out.println("== 4 · las combinaciones ya montadas");
        Set<String> ids = new HashSet<>(), nombres = new HashSet<>(); StringBuilder mal = new StringBuilder(); int conVoz = 0;
        for (NovaFx.Combo c : NovaFx.COMBOS) {
            if (!ids.add(c.id) || !nombres.add(c.nombre) || c.desc.length() < 15 || c.desc.length() > 90 || !c.desc.endsWith(".")) mal.append(c.id).append(" (nombre o frase) ");
            List<NovaFx.Spec> l = c.monta(); if (l.size() < 2 || l.size() > 4) mal.append(c.id).append(" (").append(l.size()).append(" efectos) ");
            for (NovaFx.Spec e : l) {
                NovaFx.Tipo t = NovaFx.tipo(e.t); if (t == null) { mal.append(c.id).append(" (").append(e.t).append(" no existe) "); continue; } if (!e.quien.isEmpty() || !e.on) mal.append(c.id).append(" (no es tuyo) "); if (e.en.equals("voz")) conVoz++;
                for (Map.Entry<String, Float> x : e.p.entrySet()) { NovaFx.Par q = null; for (NovaFx.Par y : t.p) if (y.id.equals(x.getKey())) q = y; if (q == null || q.oculto || x.getValue() < q.min || x.getValue() > q.max) mal.append(c.id).append(" (").append(e.t).append('.').append(x.getKey()).append(") "); }
            }
            if (c.monta().get(0) == l.get(0)) mal.append(c.id).append(" (no son copias) ");
        }
        mira("hay al menos diez, con su nombre, su frase y de dos a cuatro efectos que existen", NovaFx.COMBOS.length >= 10 && mal.length() == 0, NovaFx.COMBOS.length + " " + mal);
        mira("alguna va solo en la voz, y se encuentran por su nombre corto", conVoz >= 3 && NovaFx.combo("club") != null && NovaFx.combo("no-hay") == null, conVoz + "");
        NovaRemix.Song s = hace("co", 24, 9, true, new int[] { 0, 3, 5, 7 }, 2, 22); conCuerpo("co", new int[] { 0, 3, 5, 7 }); double l0 = lufs(suena(motor(NovaRemix.plan(List.of(s.copy()), solo("[]")), new Lados())), 8, 40);
        StringBuilder b = new StringBuilder(); boolean ok = true; Set<Long> huellas = new HashSet<>();
        for (NovaFx.Combo c : NovaFx.COMBOS) {
            float[] w = suena(motor(NovaRemix.plan(List.of(s.copy()), solo(NovaFx.Spec.json(c.monta()))), new Lados())); double l = lufs(w, 8, 40) - l0; boolean roto = false; double pk = 0, h = 0; for (int i = 0; i < w.length; i++) { if (Float.isNaN(w[i])) roto = true; pk = Math.max(pk, Math.abs(w[i])); if (i % 997 == 0) h += w[i] * (i % 13 + 1); }
            boolean bien = !roto && l > -5 && l < 3.5 && pk < 1.2 && huellas.add(Math.round(h * 1e4)); ok &= bien; b.append(bien ? "" : "✗ ").append(c.id).append(' ').append(n(l)).append(" · ");
        }
        mira("cada una suena limpia, distinta y ni mucho más fuerte ni mucho más floja (dB)", ok, b.toString());
    }

    // ---------------------------------------------------------------- 5 · el orden de las partes
    static String orden(NovaRemix.Plan p) { StringBuilder b = new StringBuilder(); for (NovaRemix.Song s : p.order) b.append((char) ('A' + s.idx)); return b.toString(); }
    /** Los cambios en los que una canción se sigue a sí misma sin que sea un salto a otra de sus partes. */
    static int consigo(NovaRemix.Plan p) { int k = 0; for (int i = 0; i + 1 < p.order.size(); i++) if (p.order.get(i).idx == p.order.get(i + 1).idx && p.trans[i] != NovaRemix.SALTO) k++; return k; }

    static void dos() throws Exception {
        System.out.println("== 5 · un remix de dos canciones");
        int mal2 = 0, corto = 0, planes = 0; String uno = "";
        for (double m : new double[] { 5, 12 }) for (int st = 0; st < 4; st++) for (int sd = 0; sd < 5; sd++) {
            NovaRemix.Opts o = new NovaRemix.Opts(); o.minutos = m; o.style = st; o.seed = sd * 31; NovaRemix.Plan p = NovaRemix.plan(new ArrayList<>(List.of(conPartes("d1", 0, 4, 12, 16, 40), conPartes("d2", 0, 0, 40))), o); planes++;
            if (consigo(p) > 0) { mal2++; uno = orden(p); } if (NovaRemix.duraPlan(p) < m * 60 * 0.8) corto++;
        }
        mira("con dos canciones, se van turnando: ninguna va detrás de sí misma", mal2 == 0, mal2 + " de " + planes + " " + uno);
        mira("… y dura lo que has pedido", corto == 0, corto + " de " + planes);
    }

    // ---------------------------------------------------------------- 6 · cómo suena un salto
    /** compases a 120: a la izquierda, una nota que no para (nota Hz) y un golpe en cada pulso; a la derecha, sus palabras: desde, hasta (en compases) y a qué frecuencia. */
    static NovaRemix.Song dice(String id, int bars, double nota, double... pal) {
        NovaRemix.Song s = hace(id, bars, 9, new int[] { 0 }); float[] w = SONIDO.get(id);
        for (int i = 0; i < w.length / 2; i++) {
            double t = i / (double) SR, k = t / 2, g = (t * 2) % 1, v = 0; for (int j = 0; j + 2 < pal.length; j += 3) if (k >= pal[j] && k < pal[j + 1]) v = 0.12 * Math.min(1, Math.min(k - pal[j], pal[j + 1] - k) * 2 / 0.01) * Math.sin(2 * Math.PI * pal[j + 2] * t);
            w[2 * i] = (float) (0.10 * Math.sin(2 * Math.PI * nota * t) + 0.12 * Math.exp(-g * 12) * Math.sin(2 * Math.PI * 70 * t)); w[2 * i + 1] = (float) v;
        }
        return s;
    }
    static NovaRemix.Song trozo(NovaRemix.Song s, int body, int len, boolean salta) { NovaRemix.Song o = s.planned(); o.fit = true; o.body = body; o.len = len; o.salta = salta; o.gain = 1; return o; }
    /** Un remix a mano: dos trozos y el paso que los junta. */
    static NovaRemix.Plan aMano(int paso, int x, double corre, NovaRemix.Song a, NovaRemix.Song b) {
        NovaRemix.Plan p = new NovaRemix.Plan(); p.T = 120; p.fxv = NovaRemix.FXV; p.order.add(a); p.order.add(b); p.fx.add(new ArrayList<>()); p.fx.add(new ArrayList<>());
        p.trans = new int[] { paso }; p.xBars = new int[] { x }; p.phrase = new boolean[1]; p.curves = new float[1][]; p.vz = new int[1]; p.paron = new boolean[1]; p.corre = new double[] { corre }; p.outro = 0; return p;
    }
    /** Lo más brusco que hay en un lado de a a b (lo que se separa cada muestra de la línea de las dos de antes). */
    static double brusco(float[] w, int l, double a, double b) { double m = 0; for (int i = (int) (a * SR); i < (int) (b * SR); i++) m = Math.max(m, Math.abs(w[2 * i + l] - 2 * w[2 * i - 2 + l] + w[2 * i - 4 + l])); return m; }
    /** Lo menos que suena un lado, de a a b, en ratos de d s. */
    static double hueco(float[] w, int l, double a, double b, double d) { double m = 99; for (double t = a; t + d <= b; t += d / 4) m = Math.min(m, lado(w, l, t, t + d)); return m; }
    /** Cuánto se ha corrido (ms) lo que suena a la izquierda en t frente a la canción en t2. */
    static double corrido(float[] w, float[] s, double t, double t2) { double mejor = -1, en = 0; for (int q = -900; q <= 900; q += 3) { double c = 0, a = 0, b = 0; for (int i = 0; i < SR; i += 5) { double x = w[2 * ((int) (t * SR) + i)], y = s[2 * ((int) (t2 * SR) + i + q)]; c += x * y; a += x * x; b += y * y; } c /= Math.sqrt(a * b); if (c > mejor) { mejor = c; en = q; } } return en * 1000 / SR; }

    static void saltos() throws Exception {
        System.out.println("== 6 · cómo suena un salto");
        // (una palabra que acaba antes del «uno», otra que ya es de lo que venía después, y la que entra en el otro sitio, con su principio antes del «uno»)
        NovaRemix.Song s = dice("sa", 20, 220, 4, 7.7, 600, 7.86, 8.5, 900, 11.875, 15.9, 1200);
        float[] w = suena(motor(aMano(NovaRemix.SALTO, 1, -2.5, trozo(s, 4, 4, false), trozo(s, 12, 4, true)), null));
        mira("la de antes acaba su palabra", tono(w, 1, 600, 6.5, 7.38) > -26, n(tono(w, 1, 600, 6.5, 7.38)) + " dB"); mira("… y la que ya no viene a cuento no se oye", tono(w, 1, 900, 7.75, 8.4) < -60, n(tono(w, 1, 900, 7.75, 8.4)) + " dB");
        mira("se entra con la palabra que empieza antes del «uno»", tono(w, 1, 1200, 7.8, 7.99) > -28 && tono(w, 1, 1200, 8.1, 9) > -26, n(tono(w, 1, 1200, 7.8, 7.99)) + " dB");
        mira("y el ritmo no se mueve", Math.abs(corrido(w, SONIDO.get("sa"), 8.2, 24.2)) < 5 && Math.abs(corrido(w, SONIDO.get("sa"), 5.2, 13.2)) < 5, n(corrido(w, SONIDO.get("sa"), 8.2, 24.2)) + " ms");
        // cantando a los dos lados y con otra música: ni un clic ni un hueco
        NovaRemix.Song a = dice("sb", 20, 220, 0, 20, 600), b = dice("sc", 20, 311, 0, 20, 1200); double lim = 0;
        for (double c : new double[] { 0, -4, 1.5 }) {
            w = suena(motor(aMano(NovaRemix.SALTO, 1, c, trozo(a, 4, 4, false), trozo(b, 12, 4, true)), null)); double t = 8 + c / 8, cl = brusco(w, 1, t - .06, t + .06), h = hueco(w, 0, t - .1, t + .1, .03) - hueco(w, 0, 5, 7, .03);
            mira("sin un clic ni un hueco, " + (c == 0 ? "en el «uno»" : c < 0 ? "un golpe antes" : "un poco después"), cl < .008 && h > -6, String.format(Locale.US, "%.4f · %.1f dB", cl, h));
            mira("… y cada una suena hasta ahí y desde ahí", tono(w, 1, 600, t - .4, t - .03) > -26 && tono(w, 1, 1200, t + .03, t + .4) > -26 && tono(w, 1, 1200, t - .4, t - .03) < -60, n(tono(w, 1, 600, t - .4, t - .03)) + " · " + n(tono(w, 1, 1200, t + .03, t + .4)) + " · antes " + n(tono(w, 1, 1200, t - .4, t - .03)));
            if (c == 0) mira("entre dos canciones, la palabra que acaba deja un eco flojo", tono(w, 1, 600, t + .05, t + 1) > -52 && tono(w, 1, 600, t + .05, t + 1) < -32, n(tono(w, 1, 600, t + .05, t + 1)) + " dB");
        }
        w = suena(motor(aMano(NovaRemix.SALTO, 1, 0, trozo(s, 5, 2, false), trozo(s, 12, 4, true)), null)); mira("… y en la misma, nada", tono(w, 1, 600, 4.05, 5) < -60, n(tono(w, 1, 600, 4.05, 5)) + " dB");
        saltoFuerte();
        // (la huella, con la que Nova evita que un remix se parezca a los últimos: una letra por cada paso, y ninguna repetida)
        Set<String> letras = new HashSet<>(); for (int t = 0; t <= NovaRemix.SALTO; t++) { if (t == NovaRemix.CORTES || t == NovaRemix.DROP) continue; NovaRemix.Plan p = aMano(t, 1, 0, trozo(a, 4, 4, false), trozo(b, 12, 4, true)); letras.add(NovaQC.huella(p, NovaQC.linea(p)).split("\\|")[5]); }
        mira("cada paso tiene su letra en la huella, también el salto", letras.size() == 8, letras + "");
        mira("lo que se escucha suelto en el Estudio lleva el mismo corte", NovaRemix.preview(aMano(NovaRemix.SALTO, 1, -2.5, trozo(s, 4, 4, false), trozo(s, 12, 4, true)), 0).corre[0] == -2.5, "");
    }

    /** Las partes de una canción: en qué compás empieza cada una y qué es. */
    static NovaRemix.Song partes(NovaRemix.Song s, int... q) { s.secT = new double[q.length / 2]; s.secK = new byte[q.length / 2]; for (int j = 0; j < s.secK.length; j++) { s.secT[j] = s.tBar(q[2 * j]); s.secK[j] = (byte) q[2 * j + 1]; } return s; }
    /** Los arreglos, los efectos y los sonidos que Nova le pone a un remix hecho a mano. */
    static NovaRemix.Plan viste(NovaRemix.Plan p, int estilo) { NovaRemix.Opts o = new NovaRemix.Opts(); o.style = p.style = estilo; p.novaFx = p.novaSynth = true; NovaRemix.arreglos(p, o); NovaRemix.efectos(p, o, p.order); NovaRemix.sonidos(p, o); return p; }
    /** Los sonidos t de Nova que empiezan en ese compás de esa canción del plan, con su volumen. */
    static List<Float> los(NovaRemix.Plan p, String t, int pista, double en) { List<Float> l = new ArrayList<>(); for (NovaSynth.Sonido x : p.sonidos) if (x.t.equals(t) && x.pista == pista && Math.abs(x.compas - en) < .01) l.add(x.vol); return l; }

    /** Un salto que entra en un estribillo se nota: la estrofa se queda sin graves y el estribillo entra de golpe. */
    static void saltoFuerte() throws Exception {
        final int E = NovaRemix.Frases.ESTROFA, C = NovaRemix.Frases.ESTRIBILLO; NovaRemix.Song s = partes(dice("sd", 40, 220, 0, 40, 600), 0, E, 12, C, 20, E, 32, C);
        NovaRemix.Plan f = viste(aMano(NovaRemix.SALTO, 1, 0, trozo(s, 0, 12, false), trozo(s, 32, 8, true)), NovaRemix.FIESTA), u = viste(aMano(NovaRemix.SALTO, 1, 0, trozo(s, 0, 12, false), trozo(s, 32, 8, true)), NovaRemix.REGUETON), c = viste(aMano(NovaRemix.SALTO, 1, 0, trozo(s, 4, 8, false), trozo(s, 32, 8, true)), NovaRemix.FIESTA);
        NovaRemix.Arreglo rf = NovaRemix.arreglo(f, "rotura", 0), ru = NovaRemix.arreglo(u, "rotura", 0), rc = NovaRemix.arreglo(c, "rotura", 0);
        mira("de una estrofa a un estribillo, los últimos cuatro compases van sin graves y entra de golpe", rf != null && rf.compas == 8 && rf.compases == 4 && los(f, "golpe", 0, 12).size() == 1, NovaRemix.Arreglo.json(f.arreglos));
        mira("… en reguetón, los dos últimos", ru != null && ru.compas == 10 && ru.compases == 2 && los(u, "golpe", 0, 12).size() == 1, NovaRemix.Arreglo.json(u.arreglos));
        mira("… y si el trozo es corto, solo un golpe suave", rc == null && los(c, "golpe", 0, 8).size() == 1 && los(c, "golpe", 0, 8).get(0) < .45 && los(c, "subida", 0, 4).isEmpty(), los(c, "golpe", 0, 8) + "");
        int nada = 0; for (int[] q : new int[][] { { 12, 8, 32, NovaRemix.FIESTA }, { 0, 12, 20, NovaRemix.FIESTA }, { 0, 12, 32, NovaRemix.CHILL } }) { NovaRemix.Plan p = viste(aMano(NovaRemix.SALTO, 1, 0, trozo(s, q[0], q[1], false), trozo(s, q[2], 8, true)), q[3]); if (NovaRemix.arreglo(p, "rotura", 0) == null && los(p, "golpe", 0, q[1]).isEmpty()) nada++; }
        mira("de un estribillo a otro, a una estrofa o en un remix tranquilo, nada", nada == 3, nada + " de 3");
        // (el corte puede caer antes del «uno», con la primera palabra del estribillo: los graves esperan al «uno», que es donde cae el golpe)
        f = viste(aMano(NovaRemix.SALTO, 1, -6, trozo(s, 0, 12, false), trozo(s, 32, 8, true)), NovaRemix.FIESTA); f.sonidos.clear(); float[] w = suena(motor(f, null)); double t = 24, a = tono(w, 0, 70, t - .5, t - .25), b = tono(w, 0, 70, t, t + .25), z = tono(w, 0, 70, t - 14, t - 13.75);
        mira("los graves vuelven justo en el «uno», aunque la palabra empiece antes", a < b - 20 && Math.abs(b - z) < 3 && tono(w, 1, 600, t - .7, t - .05) > -30, n(a) + " y luego " + n(b) + " (antes, " + n(z) + ")");
        // (con las cuatro pistas, se calla de verdad su batería: aquí, todo lo de la izquierda)
        f = viste(aMano(NovaRemix.SALTO, 1, -6, trozo(s, 0, 12, false), trozo(s, 32, 8, true)), NovaRemix.FIESTA); f.sonidos.clear(); f.stems = f.pistas = true; w = suena(motor(f, new Pistas())); a = tono(w, 0, 220, t - .6, t - .1); b = tono(w, 0, 220, t + .1, t + .6);
        mira("… también con las cuatro pistas", a < -60 && b > -24 && tono(w, 1, 600, t - .6, t - .1) > -26, n(a) + " y luego " + n(b));
        w = suena(motor(NovaRemix.preview(f, 0), new Pistas())); t = 10; a = tono(w, 0, 220, 4, t - .1); b = tono(w, 0, 220, t + .1, t + .6); mira("… y al escuchar solo ese paso en el Estudio", a < -60 && b > -24, n(a) + " y luego " + n(b));
    }

    // ---------------------------------------------------------------- 7 · la palabra de antes del «uno»
    static void antes() throws Exception {
        System.out.println("== 7 · la palabra de antes del «uno»");
        String[] nm = { "bucle", "eco", "corte" }; int[] ps = { NovaRemix.ROLL, NovaRemix.ECO, NovaRemix.CORTE };
        for (int k = 0; k < 3; k++) for (int vo = 0; vo < 2; vo++) {
            NovaRemix.Song a = dice("ta", 20, 220, 4, 7.4, 600), b = dice("tb", 20, 110, 11.8, 15.9, 1200); NovaRemix.Plan p = aMano(ps[k], k == 0 ? 2 : 1, -3.2, trozo(a, 4, 4, false), trozo(b, 12, 4, false)); p.stems = vo == 1; float[] w = suena(motor(p, vo == 1 ? new Lados() : null));
            boolean oye = tono(w, 1, 1200, 7.64, 7.98) > -30 && lado(w, 1, 7.64, 7.98) < -12, bajo = tono(w, 0, 110, 7.64, 7.98) < tono(w, 0, 110, 8.2, 9) - (vo == 1 && k < 2 ? 30 : 9), sigue = tono(w, 1, 1200, 8.05, 9) > -26 && Math.abs(corrido(w, SONIDO.get("tb"), 8.2, 24.2)) < 5;
            // (en un corte con las voces aparte, el frenazo de la que se va pasa él solo por los 110 Hz)
            mira("en un " + nm[k] + (vo == 1 ? ", con las voces aparte," : "") + " se oye entera, y la música de la nueva espera al «uno»", oye && bajo && sigue, n(tono(w, 1, 1200, 7.64, 7.98)) + " · " + n(tono(w, 0, 110, 7.64, 7.98)) + " y luego " + n(tono(w, 0, 110, 8.2, 9)));
        }
        NovaRemix.Song a = dice("ta", 20, 220, 4, 7.4, 600), b = dice("tb", 20, 110, 11.8, 15.9, 1200); float[] w = suena(motor(aMano(NovaRemix.ECO, 1, 0, trozo(a, 4, 4, false), trozo(b, 12, 4, false)), null)); mira("sin ella, la nueva entra en el «uno», como siempre", tono(w, 1, 1200, 7.6, 7.98) < -80, "");
    }

    // ---------------------------------------------------------------- 8 · la línea que se dibuja
    /** Lo que dice la línea de cada una de sus partes en [que] («» si no lo dice). */
    static List<String> dice(String js, String que) { List<String> l = new ArrayList<>(); for (String s : js.substring(js.indexOf("\"secciones\":[") + 13).split("(?<=\\}),?")) { if (!s.contains("\"k\"")) continue; java.util.regex.Matcher m = java.util.regex.Pattern.compile("\"" + que + "\":\"?([^\",}]*)").matcher(s); l.add(m.find() ? m.group(1) : ""); } return l; }
    static void linea() throws Exception {
        System.out.println("== 8 · la línea dice de quién es cada parte y cómo se entra en ella");
        final int E = NovaRemix.Frases.ESTROFA, C = NovaRemix.Frases.ESTRIBILLO; NovaRemix.Song a = partes(hace("la", 40, 9, new int[] { 0 }, 0, 40), 0, E, 12, C, 20, E, 32, C), b = partes(hace("l\"b", 40, 9, new int[] { 0 }, 0, 40), 0, E, 12, C, 20, E, 32, C);
        NovaRemix.Plan p = aMano(NovaRemix.SALTO, 1, 0, trozo(a, 8, 12, false), trozo(b, 12, 12, true)); String js = "{" + NovaQC.lineaJson(NovaQC.mira(p, null), p) + "}";
        mira("cada parte dice su canción por su clave, aunque dos se llamen igual", dice(js, "i").equals(List.of("la", "la", "l\\", "l\\")) && js.contains("\"i\":\"l\\\"b\""), dice(js, "i") + "");
        mira("… y al cambiar de canción, cómo se entra", dice(js, "u").equals(List.of("", "", "salto", "")), dice(js, "u") + "");
        int mal = 0, van = 0; String cual = "";
        for (int sd = 0; sd < 6; sd++) {
            NovaRemix.Opts o = new NovaRemix.Opts(); o.minutos = 5; o.style = sd % 2 * 2; o.seed = 11 + sd * 31; o.banda = sd > 3; if (o.banda) o.perso = NovaRemix.HOUSE; p = NovaRemix.plan(new ArrayList<>(List.of(conPartes("d1", 0, 4, 12, 16, 40), conPartes("d2", 0, 0, 40))), o); js = NovaQC.lineaJson(NovaQC.mira(p, null), p);
            List<String> pi = dice(js, "p"), u = dice(js, "u"), id = dice(js, "i"); int de = -1;
            for (int q = 0; q < pi.size(); q++) { int k = Integer.parseInt(pi.get(q)); String debe = k < 0 || de < 0 || k == de ? "" : NovaRemix.TNAME[p.trans[k - 1]]; if (!u.get(q).equals(debe) || !id.get(q).equals(k < 0 ? "" : p.order.get(k).id)) { mal++; cual = k + ": " + u.get(q) + ", no " + debe; } if (k >= 0) de = k; van++; }
        }
        mira("en remixes de verdad, todas", mal == 0 && van > 40, mal + " de " + van + " " + cual);
    }

    // ---------------------------------------------------------------- 9 · el Estudio, con una canción que sale varias veces
    static List<NovaRemix.Song> copias(List<NovaRemix.Song> l) { List<NovaRemix.Song> o = new ArrayList<>(); for (NovaRemix.Song s : l) o.add(s.copy()); return o; }
    /** Con frases que cruzan el compás: canta de 0,3 compases después de cada par a 0,2 compases antes del siguiente, así que muchas empiezan o acaban fuera del «uno». */
    static NovaRemix.Song conFrases(NovaRemix.Song s, double desde, double hasta) { int[] t = new int[2 * (s.bars() / 2)]; for (int k = 0; 2 * k < t.length; k++) { t[2 * k] = (int) Math.round((2 * k + desde) * 20); t[2 * k + 1] = (int) Math.round((2 * k + hasta) * 20); } s.vt = NovaEscucha.deTramos(t, s.dur); return s; }
    /** Una canción entera (sin sonido), con sus estrofas y sus estribillos: así Nova salta de una parte a otra y hace que dos se contesten. */
    static NovaRemix.Song larga(String id, int tono) {
        final int I = NovaRemix.Frases.INTRO, E = NovaRemix.Frases.ESTROFA, C = NovaRemix.Frases.ESTRIBILLO; NovaRemix.Song s = partes(datos(id, 104, tono, 8, 104), 0, I, 8, E, 24, C, 40, E, 56, C, 72, E, 80, C, 96, NovaRemix.Frases.FINAL);
        s.niv = new byte[3 * 104]; for (int k = 0; k < 104; k++) { int q = s.secK[s.secAt(k)]; s.barE[k] = q == C ? -8 : -12; for (int z = 0; z < 3; z++) s.niv[3 * k + z] = (byte) (2 * (120 + (q == C ? -20 : q == E ? -25 : z < 2 ? -44 : -30))); }
        s.coro = new int[] { 24 * 20 - 5, 40 * 20, 56 * 20 - 5, 72 * 20, 80 * 20 - 5, 96 * 20 }; return s;
    }
    /** La misma canción, a otro ritmo. */
    static NovaRemix.Song aRitmo(NovaRemix.Song s, double bpm) { double q = s.bpm / bpm; s.bpm = bpm; s.dur *= q; for (double[] x : new double[][] { s.barT, s.beats, s.secT }) for (int i = 0; i < x.length; i++) x[i] *= q; return s; }
    /** Las piezas del Estudio en ese orden: cada una, su canción, su trozo (en compases; null: el que elija Nova) y cómo se entra en ella (-1: lo que elija Nova). */
    static NovaRemix.Plan piezas(NovaRemix.Opts o, Object... q) {
        int n = q.length / 3; List<NovaRemix.Song> l = new ArrayList<>(); o.order = new int[n]; o.segT = new double[n][]; o.tType = new int[n - 1]; if (o.tBars == null) o.tBars = new int[n - 1];
        for (int i = 0; i < n; i++) { NovaRemix.Song s = ((NovaRemix.Song) q[3 * i]).copy(); int[] t = (int[]) q[3 * i + 1]; l.add(s); o.order[i] = i; o.segT[i] = t == null ? null : new double[] { s.barT[t[0]], s.barT[t[0] + t[1]] }; if (i > 0) o.tType[i - 1] = (Integer) q[3 * i + 2]; }
        return NovaRemix.plan(l, o);
    }
    static int[] en(int b, int l) { return new int[] { b, l }; }
    static NovaRemix.Opts limpio() { NovaRemix.Opts o = new NovaRemix.Opts(); o.novaFx = false; o.novaSynth = false; o.banda = false; o.arreglos = false; return o; }
    /** Un remix de Nova, como lo abre el Estudio: cada trozo, una pieza con su parte elegida y con el paso por el que se entraba en ella. */
    static NovaRemix.Plan alEstudio(NovaRemix.Plan p, List<NovaRemix.Song> base, NovaRemix.Opts de) {
        int n = p.order.size(); NovaRemix.Opts o = de.copia(); o.minutos = 0; o.order = new int[n]; o.segT = new double[n][]; o.tType = new int[n - 1]; o.tBars = new int[n - 1]; List<NovaRemix.Song> l = new ArrayList<>();
        for (int i = 0; i < n; i++) { NovaRemix.Song q = p.order.get(i); for (NovaRemix.Song s : base) if (s.id.equals(q.id)) l.add(s.copy()); o.order[i] = i; o.segT[i] = new double[] { q.barT[q.body], q.barT[q.body + q.len] }; if (i + 1 < n) { o.tType[i] = p.trans[i]; o.tBars[i] = p.xBars[i]; } }
        return NovaRemix.plan(l, o);
    }
    /** En qué se diferencian dos remix («» si en nada: qué suena, en qué orden, a qué ritmo, en qué tono, cómo se pasa de una a otra y lo que Nova pone encima). */
    static String distinto(NovaRemix.Plan p, NovaRemix.Plan q) {
        if (p.T != q.T) return "ritmo " + p.T + " y " + q.T; if (p.order.size() != q.order.size()) return "trozos " + p.order.size() + " y " + q.order.size();
        for (int i = 0; i < p.order.size(); i++) { NovaRemix.Song a = p.order.get(i), b = q.order.get(i); if (!a.id.equals(b.id) || a.body != b.body || a.len != b.len) return "trozo " + i + ": " + a.id + " " + a.body + "+" + a.len + " y " + b.id + " " + b.body + "+" + b.len; if (a.shift != b.shift) return "tono " + i + ": " + a.shift + " y " + b.shift; if ((a.vez == 0) != (b.vez == 0)) return "vez " + i + ": " + a.vez + " y " + b.vez; }
        for (int i = 0; i < p.trans.length; i++) if (p.trans[i] != q.trans[i] || p.xBars[i] != q.xBars[i]) return "paso " + i + ": " + p.trans[i] + "×" + p.xBars[i] + " y " + q.trans[i] + "×" + q.xBars[i]; else if (Math.abs(p.corre[i] - q.corre[i]) > 1e-9) return "corte " + i + ": " + p.corre[i] + " y " + q.corre[i];
        for (int i = 0; i < p.fx.size(); i++) if (!NovaFx.Spec.json(p.fx.get(i)).equals(NovaFx.Spec.json(q.fx.get(i)))) return "efectos " + i;
        return p.entrada != q.entrada || p.introBanda != q.introBanda ? "entrada" : !NovaRemix.Arreglo.json(p.arreglos).equals(NovaRemix.Arreglo.json(q.arreglos)) ? "arreglos" : !NovaSynth.Sonido.json(p.sonidos).equals(NovaSynth.Sonido.json(q.sonidos)) ? "sonidos" : !Arrays.equals(p.phrase, q.phrase) ? "frases" : "";
    }
    /** Lo que cuesta un reparto de medios tonos: cada canción que se mueve, 0,3; cada cambio, lo que choca. De salto en salto una canción no cambia de tono (si cambia, no vale) y ella y cada pareja se cuentan una vez. */
    static double cuesta(List<NovaRemix.Song> l, int[] sh) {
        double c = 0; Map<String, Integer> tono = new HashMap<>(); Set<String> par = new HashSet<>();
        for (int i = 0; i < sh.length; i++) {
            NovaRemix.Song s = l.get(i); if (!s.salta) { tono.clear(); par.clear(); } Integer t = tono.put(s.id, sh[i]); if (t != null && t != sh[i] || sh[i] != 0 && !s.fit) return 1e9; if (t == null) c += 0.3 * Math.abs(sh[i]); if (i == 0) continue;
            NovaRemix.Song a = l.get(i - 1); if (s.salta && !par.add(a.id.compareTo(s.id) < 0 ? a.id + s.id : s.id + a.id)) continue; c += (1 - NovaRemix.keyCompat(NovaRemix.shiftKey(a.key, sh[i - 1]), NovaRemix.shiftKey(s.key, sh[i]))) * (a.fit && s.fit ? 1 : 0.3);
        }
        return c;
    }

    static void estudio() throws Exception {
        System.out.println("== 9 · el Estudio: una canción puede salir varias veces");
        final int B = NovaRemix.BLEND, S = NovaRemix.SALTO, E = NovaRemix.ECO;
        NovaRemix.Song a = conFrases(conPartes("ea", 0, 0, 40), 0.3, 1.8), b = conFrases(conPartes("eb", 7, 0, 40), -0.2, 1.4), c = conFrases(conPartes("ec", 2, 0, 40), 0.1, 1.9);
        // --- el remix de Nova, abierto en el Estudio, es el mismo
        int van = 0, mal = 0, saltos = 0, cortos = 0, corridos = 0; String cual = ""; NovaRemix.Song la = conFrases(larga("la", 0), 0.3, 1.8), lb = conFrases(larga("lb", 7), -0.2, 1.4), lc = conFrases(larga("lc", 2), 0.1, 1.9);
        for (int sd = 0; sd < 60; sd++) {
            List<NovaRemix.Song> base = sd % 2 == 0 ? List.of(la, lb) : List.of(la, aRitmo(lb.copy(), 124), lc); NovaRemix.Opts o = new NovaRemix.Opts(); o.minutos = 4 + sd % 3 * 2; o.style = new int[] { NovaRemix.FIESTA, NovaRemix.REGUETON, NovaRemix.ELECTRO }[sd / 2 % 3]; o.seed = sd * 31; if (sd % 4 == 3) o.perso = sd % 8 == 3 ? NovaRemix.HOUSE : NovaRemix.TECHNO; NovaRemix.Opts o2 = o.copia();
            NovaRemix.Plan p = NovaRemix.plan(copias(base), o), q = alEstudio(p, base, o2); String d = distinto(p, q); van++; if (!d.isEmpty()) { mal++; cual = "(" + sd + ") " + d; }
            for (int i = 0; i < p.trans.length; i++) if (p.trans[i] == S) { saltos++; if (p.order.get(i + 1).len <= 4) cortos++; if (p.corre[i] != 0) corridos++; }
        }
        mira("un remix de Nova abierto ahí sale igual, con sus saltos, sus respuestas y todo lo que Nova le había puesto", mal == 0 && saltos > 60 && cortos > 20 && corridos > 20, mal + " de " + van + " distintos " + cual + " (" + saltos + " saltos, " + cortos + " a trozos cortos, " + corridos + " corridos)");
        // --- cada pieza, su parte; y de una a otra de la misma, un salto si no dices nada
        NovaRemix.Plan p = piezas(limpio(), a, en(8, 8), 0, a, en(24, 8), -1, b, en(16, 12), -1, a, en(16, 8), E);
        mira("cada vez suena la parte que has elegido", p.order.get(0).body == 8 && p.order.get(1).body == 24 && p.order.get(3).body == 16 && p.order.get(3).len == 8, NovaRemix.Song.class.getSimpleName() + " " + p.order.get(0).body + " " + p.order.get(1).body + " " + p.order.get(3).body);
        mira("de una parte a otra de la misma, un salto; entre dos, lo que elija Nova; y lo que dices tú, tal cual", p.trans[0] == S && p.trans[1] != S && p.trans[2] == E, Arrays.toString(p.trans));
        p = piezas(limpio(), a, en(8, 8), 0, a, en(24, 8), B); mira("… también si dices que se funda consigo misma", p.trans[0] == B && p.xBars[0] >= 4 && !p.order.get(1).salta, Arrays.toString(p.trans) + Arrays.toString(p.xBars));
        // --- el salto entre dos, si lo eliges, con su corte donde no parta una palabra
        NovaRemix.Song f = conFrases(conPartes("ef", 7, 0, 40), -0.2, 1.4); p = piezas(limpio(), a, en(8, 8), 0, f, en(16, 8), S);
        mira("un salto elegido entre dos canciones se queda, y se corta donde empieza la palabra", p.trans[0] == S && p.corre[0] <= -2.5 && p.corre[0] >= -4.5, p.trans[0] + " " + n(p.corre[0]));
        // --- el tono: de salto en salto no cambia
        Random az = new Random(3); mal = 0; int dan = 0, peor = 0; cual = "";
        for (int v = 0; v < 600; v++) {
            int n = 2 + az.nextInt(5); List<NovaRemix.Song> l = new ArrayList<>(); int[] k = { az.nextInt(24), az.nextInt(24), az.nextInt(24) }; boolean[] va = { true, az.nextInt(5) > 0, true };
            for (int i = 0; i < n; i++) { int q = az.nextInt(3); NovaRemix.Song s = new NovaRemix.Song("t" + q, "", ""); s.key = k[q]; s.fit = va[q]; s.salta = i > 0 && az.nextInt(3) > 0; l.add(s); }
            NovaRemix.shifts(l); int[] sh = new int[n]; double mejor = 1e9; for (int i = 0; i < n; i++) sh[i] = l.get(i).shift; double es = cuesta(l, sh);
            for (int m = 0, t = (int) Math.pow(3, n); m < t; m++) { int[] x = new int[n]; for (int i = 0, r = m; i < n; i++, r /= 3) x[i] = r % 3 - 1; mejor = Math.min(mejor, cuesta(l, x)); }
            dan++; if (es >= 1e9) { mal++; cual = Arrays.toString(sh); } else if (es > mejor + 1e-6) peor++;
        }
        mira("de salto en salto, una canción no cambia de tono", mal == 0, mal + " de " + dan + " " + cual); mira("… y se elige lo que menos choca", peor == 0, peor + " de " + dan + " mejorables");
        // --- el ritmo, el nombre y los avisos: una vez por canción
        NovaRemix.Song r = aRitmo(b.copy(), 128); double t2 = piezas(limpio(), a, null, 0, r, null, -1).T, t4 = piezas(limpio(), a, null, 0, r, null, -1, a, null, -1, a, null, -1).T; mira("que salga más veces no cambia el ritmo del remix", t2 == t4 && t2 > 120 && t2 < 128, t2 + " y " + t4);
        p = piezas(limpio(), a, null, 0, b, null, -1, a, null, -1, a, null, -1, b, null, -1); StringBuilder ve = new StringBuilder(); for (NovaRemix.Song s : p.order) ve.append(s.vez > 0 ? "2" : "1"); mira("Nova dice su nombre la primera vez, y no más", ve.toString().equals("11222"), ve.toString());
        p = piezas(limpio(), a, null, 0, aRitmo(c.copy(), 150), en(8, 8), -1, a, null, -1, aRitmo(c.copy(), 150), en(24, 8), -1); int av = 0; for (String w : p.warn) if (w.contains("«ec»")) av++; mira("si va a otro ritmo, se avisa una vez", av == 1, av + " " + p.warn.size());
        // --- lo que elige Nova para otra vez: otra parte, también si la elegida suena después
        p = piezas(limpio(), la, null, 0, lb, null, -1, la, null, -1); NovaRemix.Song x = p.order.get(0), y = p.order.get(2); int pisa = Math.min(x.body + x.len, y.body + y.len) - Math.max(x.body, y.body); NovaRemix.Plan p2 = piezas(limpio(), la, null, 0, lb, null, -1, la, en(x.body, x.len), -1); NovaRemix.Song z = p2.order.get(0);
        int pisa2 = Math.min(x.body + x.len, z.body + z.len) - Math.max(x.body, z.body); mira("la que no tiene parte elegida busca otra", pisa <= 2, pisa + " compases repetidos"); mira("… también si la elegida suena más tarde", pisa2 <= 2, pisa2 + " compases repetidos");
        // --- los trozos cortos
        p = piezas(limpio(), a, en(8, 8), 0, b, en(16, 2), S, a, en(18, 2), S, b, en(18, 6), S); mira("un trozo de dos compases se queda en dos", p.order.get(1).len == 2 && p.order.get(2).len == 2, p.order.get(1).len + " y " + p.order.get(2).len);
        NovaRemix.Opts vi = limpio(); vi.fxv = 1; p = piezas(vi, a, en(8, 8), 0, b, en(16, 2), E, a, en(18, 8), E); mira("… y en los proyectos de antes, en cuatro, como entonces", p.order.get(1).len == 4, p.order.get(1).len + "");
        // --- de una a ella misma, sin eco de lo que se va
        NovaRemix.Song e = dice("ee", 20, 220, 0, 8, 600, 12, 20, 1200); p = piezas(limpio(), e, en(4, 4), 0, e, en(8, 4), S); float[] w = suena(motor(p, null)); double pre = p.order.get(0).pre * 2;
        mira("al saltar en la misma no queda el eco de lo de antes", tono(w, 1, 600, pre + 7, pre + 7.9) > -26 && tono(w, 1, 600, pre + 8.05, pre + 9) < -60, n(tono(w, 1, 600, pre + 7, pre + 7.9)) + " y luego " + n(tono(w, 1, 600, pre + 8.05, pre + 9)) + " dB");
        // --- escuchar un trozo suelto: tal como suena dentro del remix (sin su voz y con su efecto), y nada más
        NovaRemix.Song g = hace("eg", 40, 0, new int[] { 0, 5, 7, 3 }, 0, 40); NovaRemix.Opts es = limpio(); es.stems = true; es.noVoz = new boolean[] { false, true, false }; es.fx = new String[] { null, fx(new NovaFx.Spec("eq").p("medios", -14).p("fmedios", 300)), null };
        p = piezas(es, a, en(8, 8), 0, g, en(16, 8), S, b, en(16, 8), S); w = suena(motor(p, new Lados())); double t0 = p.order.get(0).pre * 2 + 16; float[] so = suena(motor(NovaRemix.trozo(p, 1, 16), new Lados())); double d0 = lado(w, 0, t0 + 4, t0 + 12) - lado(so, 0, 4, 12);
        mira("un trozo suelto suena igual que dentro del remix, y dura lo suyo", Math.abs(d0) < .5 && lado(w, 0, t0 + 4, t0 + 12) > -50 && Math.abs(lado(so, 0, 14.2, 15.8) - lado(so, 0, 6.2, 7.8)) < .5 && Math.abs(so.length / 2.0 / SR - 16) < 1, n(d0) + " dB de diferencia, " + n(so.length / 2.0 / SR) + " s, " + n(lado(so, 0, 14.2, 15.8)) + " dB al final, " + n(lado(so, 0, 6.2, 7.8)) + " antes"); mira("… sin su voz, si va sin ella", lado(so, 1, 4, 12) < -55 && lado(w, 1, t0 + 4, t0 + 12) < -55, n(lado(so, 1, 4, 12)) + " y " + n(lado(w, 1, t0 + 4, t0 + 12)));
        es.fx = null; es.noVoz = null; NovaRemix.Plan sin = piezas(es, a, en(8, 8), 0, g, en(16, 8), S, b, en(16, 8), S); float[] s2 = suena(motor(NovaRemix.trozo(sin, 1, 4), new Lados())); mira("… con su efecto, si lo lleva", lado(s2, 0, 2, 7) - lado(so, 0, 2, 7) > 5, n(lado(s2, 0, 2, 7) - lado(so, 0, 2, 7)) + " dB"); mira("… y si es largo, solo el principio", Math.abs(s2.length / 2.0 / SR - 8) < 1 && sin.order.get(1).len == 8, n(s2.length / 2.0 / SR) + " s");
        // --- la huella y la variedad cuentan canciones, no piezas
        p = piezas(limpio(), a, en(8, 8), 0, a, en(24, 8), -1, b, en(16, 8), -1); mira("la huella cuenta las canciones, no las veces que salen", NovaQC.huella(p, NovaQC.linea(p)).split("\\|")[3].equals("2"), NovaQC.huella(p, NovaQC.linea(p)));
        p = piezas(limpio(), a, en(8, 8), 0, b, en(16, 8), -1, a, en(8, 8), -1); mira("… y un trozo repetido se nota que es el mismo", NovaQC.compas(p, 0, 2).equals(NovaQC.compas(p, 2, 2)), "");
        azar();
    }
    /** Piezas al azar, con pasos al azar, sonando de verdad: ni se rompe, ni se pasa, ni se queda en silencio, y cada paso se puede escuchar suelto. */
    static void azar() throws Exception {
        List<NovaRemix.Song> l = new ArrayList<>(); for (int i = 0; i < 3; i++) { NovaRemix.Song s = conPartes("az" + i, new int[] { 0, 7, 21 }[i], 0, 40); conCuerpo(s.id, new int[] { 0, 5, 7, 3 }); l.add(s); } l.set(2, aRitmo(l.get(2), 116)); SONIDO.put("az2", estira(SONIDO.get("az2"), 120 / 116.0));
        Random az = new Random(17); int rotos = 0, mudos = 0, pasos = 0, saltos = 0, consigo = 0; double pico = 0; String cual = "";
        for (int v = 0; v < 10; v++) {
            int n = 3 + az.nextInt(4); Object[] q = new Object[3 * n]; NovaRemix.Opts o = new NovaRemix.Opts(); o.style = v % 4; o.seed = v * 7; o.stems = v % 3 == 0; o.perso = v % 5 == 4 ? NovaRemix.HOUSE : -1; o.tBars = new int[n - 1];
            for (int i = 0; i < n; i++) { int k = i > 0 && az.nextInt(3) == 0 ? l.indexOf(q[3 * i - 3]) : az.nextInt(3), len = new int[] { 2, 2, 4, 6, 8, 12 }[az.nextInt(6)]; q[3 * i] = l.get(k); q[3 * i + 1] = az.nextInt(4) == 0 ? null : en(az.nextInt(38 - len), len); q[3 * i + 2] = new int[] { -1, 0, 1, 2, 3, 4, 5, 6, NovaRemix.SALTO, NovaRemix.SALTO }[az.nextInt(10)]; if (i > 0) { o.tBars[i - 1] = az.nextInt(3) * 4; if (q[3 * i] == q[3 * i - 3]) consigo++; } }
            NovaRemix.Plan p = piezas(o, q); for (int i = 0; i < p.trans.length; i++) { pasos++; if (p.trans[i] == NovaRemix.SALTO) saltos++; } String de = v + ": " + orden(p) + Arrays.toString(p.trans);
            for (int k = -1; k < p.trans.length; k += v < 4 ? 1 : 9) {
                NovaRemix.Renderer r = motor(k < 0 ? p : NovaRemix.preview(p, k), p.stems ? new Lados() : null); r.crudo = false; float[] w = suena(r); for (float s : w) { if (Float.isNaN(s)) { rotos++; cual = de + " NaN"; break; } pico = Math.max(pico, Math.abs(s)); } if (w.length / 2 != r.total) { rotos++; cual = de + " dura " + w.length / 2 + ", no " + r.total; }
                double fin = r.total / (double) SR - 3, m = hueco(w, 0, 0.6, Math.max(1.2, fin), 0.5); if (k < 0 && m < -55) { mudos++; cual = de + " silencio " + n(m); }
            }
        }
        mira("piezas y pasos al azar: suenan limpios, enteros y sin silencios", rotos == 0 && mudos == 0 && pico < 0.892, rotos + " rotos, " + mudos + " con silencio, pico " + String.format(Locale.US, "%.3f", pico) + " (" + pasos + " pasos, " + saltos + " saltos, " + consigo + " consigo misma) " + cual);
    }
    // ---------------------------------------------------------------- 10 · el remix sube y baja lo que suben y bajan las canciones
    /** Una canción como las que se venden, ya apretada y muy alta, a 120: partes de 16 compases, una floja y otra fuerte ([db] dB más), y así. */
    static NovaRemix.Song vendida(String id, int bars, int tono, double nota, double db) {
        final Random az = new Random(id.hashCode()); final double bar = 2; float[] w = new float[(int) (bars * bar * SR) * 2]; double ph = 0;
        for (int i = 0; i < w.length / 2; i++) {
            double t = i / (double) SR, g = (t * 2) % 1, v = (int) (t / bar) / 16 % 2 == 0 ? Math.pow(10, -db / 20) : 1; ph += nota / SR;
            double a = 0.7 * Math.exp(-g * 9) * Math.sin(2 * Math.PI * (50 * t + 1.2 * (1 - Math.exp(-g * 30)))), b = 0.35 * Math.sin(2 * Math.PI * ph), c = 0.28 * (Math.sin(8 * Math.PI * ph) + Math.sin(10 * Math.PI * ph) + Math.sin(12 * Math.PI * ph)), h = 0.4 * (az.nextDouble() * 2 - 1) * Math.exp(-((t * 4) % 1) * 9);
            w[2 * i] = (float) (v * 0.9 * Math.tanh(1.4 * (a + b + c + h))); w[2 * i + 1] = (float) (v * 0.9 * Math.tanh(1.4 * (a + b + 0.9 * c - h)));
        }
        SONIDO.put(id, w); NovaRemix.Song s = datos(id, bars, tono); double p = 0; int k = 0; for (int i = (int) (34 * SR); i < 62 * SR; i++) { p += w[2 * i] * w[2 * i] + w[2 * i + 1] * w[2 * i + 1]; k += 2; }
        s.loud = 10 * Math.log10(p / k); for (int i = 0; i < bars; i++) s.barE[i] = (float) (s.loud - (i / 16 % 2 == 0 ? db : 0)); return s;
    }
    /** Algo que suena como alguien diciendo [s] segundos: un zumbido con sus sílabas. */
    static NovaRemix.Clip voz(double s) { float[] x = new float[(int) (s * 22050)]; for (int i = 0; i < x.length; i++) { double t = i / 22050.0, f = 180 + 20 * Math.sin(t * 5); double v = 0; for (int h = 1; h < 12; h++) v += Math.sin(2 * Math.PI * f * h * t) / h; x[i] = (float) (0.25 * v * (0.35 + 0.65 * Math.abs(Math.sin(Math.PI * 4 * t)))); } return NovaRemix.voiceFx(x, 22050, 0.5, true); }
    static NovaMaster.Mide mide(float[] w) { NovaMaster.Mide m = new NovaMaster.Mide(false); m.push(w, w.length / 2); return m; }
    /** Lo mismo que hace la app con lo que sale en crudo: Nova lo escucha entero, decide y lo masteriza. */
    static NovaMaster.Mide acabado(float[] w, NovaMaster.Tramos t) throws Exception {
        File f = File.createTempFile("crudo", ".pcm"); f.deleteOnExit(); try (NovaMaster.Escritor e = new NovaMaster.Escritor(f)) { e.write(w, w.length / 2); }
        NovaMaster.Ajuste a = NovaMaster.decide(mide(w), t, -14, -1); NovaMaster.ajusta(f, a, null, null); NovaMaster.Mide d = new NovaMaster.Mide(true); float[] b = new float[8192]; try (NovaMaster.Toca q = new NovaMaster.Toca(f, a, d)) { while (q.read(b, 4096) >= 0) { } } f.delete(); return d;
    }
    /** Lo que sube de los compases flojos [a, a + 12) a los fuertes [b, b + 12) de la primera pista de un remix (LU). */
    static double salto(NovaMaster.Mide m, NovaRemix.Deck d, int a, int b) { return m.lufs(m.at(d.outBar(b + 1)), m.at(d.outBar(b + 12))) - m.lufs(m.at(d.outBar(a + 1)), m.at(d.outBar(a + 12))); }
    static void sube() throws Exception {
        System.out.println("== 10 · el remix sube y baja lo que suben y bajan las canciones");
        NovaRemix.Song s = vendida("ven", 64, 9, 55, 8), pareja = vendida("ven3", 32, 9, 110, 1.5); NovaMaster.Mide o = mide(SONIDO.get("ven")); double suyo = o.lufs(o.at(36), o.at(60)) - o.lufs(o.at(68), o.at(92));
        mira("(la canción de la prueba sube 8 dB en su parte fuerte)", Math.abs(suyo - 8) < 0.3, n(suyo));
        for (int st : new int[] { NovaRemix.FIESTA, NovaRemix.REGUETON, NovaRemix.ELECTRO }) {
            NovaRemix.Opts q = new NovaRemix.Opts(); q.style = st; q.novaSynth = false; q.banda = false; q.arreglos = false; q.segT = new double[][] { { 0, 128 } };
            NovaRemix.Renderer r = motor(NovaRemix.plan(List.of(s.copy()), q), null); NovaRemix.Deck d = r.decks.get(0); float[] w = suena(r); double c = salto(mide(w), d, 2, 18), f = salto(acabado(w, r.tramos()), d, 2, 18);
            mira(NovaRemix.SNAME[st] + ": la parte fuerte sigue subiendo casi lo mismo, en crudo y acabado", c > 0.85 * suyo && c < 1.15 * suyo && f > 0.8 * suyo && f < 1.15 * suyo, "suya " + n(suyo) + " · en crudo " + n(c) + " · acabado " + n(f));
            // (lo que se oye en el Estudio no pasa por el mastering, que escucha el remix entero: tiene que salir parecido él solo)
            NovaRemix.Renderer r2 = motor(NovaRemix.plan(List.of(s.copy()), q), null); r2.crudo = false; double e = salto(mide(suena(r2)), d, 2, 18); q.segT = new double[][] { { 0, 64 } };
            r2 = motor(NovaRemix.plan(List.of(pareja.copy()), q), null); r2.crudo = false; double l = mide(suena(r2)).lufs(); mira(NovaRemix.SNAME[st] + ": en el Estudio también sube, y suena igual de fuerte que el remix acabado", e > 0.8 * suyo && Math.abs(l + 14) < 1.5, "sube " + n(e) + " · " + n(l) + " LUFS");
        }
        // los trozos de una misma canción guardan su distancia, y las canciones se igualan entre ellas
        NovaRemix.Song b = vendida("ven2", 64, 9, 55, 8); NovaRemix.Opts q = new NovaRemix.Opts(); q.novaSynth = false; q.banda = false; q.arreglos = false;
        NovaRemix.Plan p = piezas(q, s, en(0, 16), NovaRemix.CORTE, s, en(16, 16), NovaRemix.CORTE, b, en(32, 16), NovaRemix.CORTE, b, en(16, 16), -1); NovaRemix.Renderer r = motor(p, null); float[] w = suena(r); NovaMaster.Tramos t = r.tramos(); NovaMaster.Mide m = acabado(w, t); double[] v = new double[4]; for (int i = 0; i < 4; i++) v[i] = m.lufs(m.at(t.manda[i] + 3), m.at(t.acaba[i] - 3));
        mira("una estrofa y el estribillo de la misma canción, en dos trozos: el estribillo entra igual de fuerte que en la canción", v[1] - v[0] > 0.8 * suyo && v[3] - v[2] > 0.8 * suyo, n(v[0]) + " " + n(v[1]) + " " + n(v[2]) + " " + n(v[3]));
        // sin aquel compresor la música suena más fuerte: lo que dice Nova y sus golpes, que van aparte, tienen que oírse por encima igual que antes
        for (int st : new int[] { NovaRemix.FIESTA, NovaRemix.REGUETON, NovaRemix.ELECTRO }) {
            double[] g = new double[2]; for (int mv = 1; mv <= 2; mv++) { NovaRemix.Opts x = new NovaRemix.Opts(); x.style = st; x.mv = mv; x.banda = false; x.arreglos = false; x.segT = new double[][] { { 0, 64 }, { 0, 64 } }; x.order = new int[] { 0, 1 }; NovaRemix.Plan z = NovaRemix.plan(List.of(pareja.copy(), b.copy()), x); NovaRemix.Voices vz = new NovaRemix.Voices(); vz.tag = voz(1.3); vz.end = voz(2); vz.names = new NovaRemix.Clip[] { voz(1), voz(1.1) };
                NovaRemix.Renderer y = new NovaRemix.Renderer(z, src -> new Dec(SONIDO.get(src)), vz); y.crudo = true; suena(y); java.util.regex.Matcher k = java.util.regex.Pattern.compile("\"margen\":(-?[0-9.]+)").matcher(y.qc()); g[mv - 1] = k.find() ? Double.parseDouble(k.group(1)) : Double.NaN; }
            mira(NovaRemix.SNAME[st] + ": Nova se oye por encima de la música igual que antes", Math.abs(g[1] - g[0]) < 1.5, n(g[0]) + " → " + n(g[1]) + " dB");
        }
        // y Nova, al probar los momentos fuertes, no baja su banda porque la canción, ahora sin apretar, dé picos más altos
        StringBuilder pb = new StringBuilder(); boolean okp = true; for (double[] u : new double[][] { { 1, 7, 1 }, { 2, 7, 0 }, { 2, 11, 1 } }) { NovaRemix.Opts x = new NovaRemix.Opts(); x.perso = NovaRemix.HOUSE; x.mv = (int) u[0]; NovaQC.Version ve = new NovaQC.Version(1, NovaRemix.plan(List.of(conPartes("pi", 0, 0, 40)), x)); NovaQC.Prueba pu = new NovaQC.Prueba(new NovaQC.Momento("drop", 10, 0, 8, -1)); pu.pico = u[1]; ve.pruebas.add(pu); boolean baja = NovaQC.corrigeOido(ve.plan, ve); okp &= ve.plan.banda && baja == (u[2] > 0); pb.append((int) u[0]).append(", pico ").append((int) u[1]).append(baja ? ": baja · " : ": no · "); }
        mira("su banda solo baja si de verdad se pasa de fuerte", okp, pb.toString());
        // y lo que toca ella sola antes de la primera canción es más flojo que la canción, pero se oye
        StringBuilder eb = new StringBuilder(); boolean oke = true; for (int[] u : new int[][] { { NovaRemix.HOUSE, NovaBanda.E_PERCU }, { NovaRemix.DEMBOW, NovaBanda.E_PERCU }, { NovaRemix.TECHNO, NovaBanda.E_AIRE }, { NovaRemix.EDM, NovaBanda.E_BOMBO }, { NovaRemix.HIPHOP, NovaBanda.E_GOLPE } }) {
            NovaRemix.Opts x = new NovaRemix.Opts(); x.perso = u[0]; x.entrada = u[1]; NovaRemix.Renderer y = motor(NovaRemix.plan(List.of(pareja.copy(), b.copy()), x), null); float[] wy = suena(y); NovaMaster.Mide my = acabado(wy, y.tramos()); NovaRemix.Deck d0 = y.decks.get(0);
            double sola = d0.outStart, x0 = d0.outBar(d0.s.body), le = my.lufs(my.at(0.1), my.at(sola - 0.1)) - my.lufs(my.at(x0 + 0.2), my.at(x0 + 16)); oke &= sola > 3 && le > -10.5 && le < -3; eb.append(NovaRemix.PNAME[u[0]]).append(' ').append(NovaBanda.ENTRADAS[u[1]]).append(' ').append(n(le)).append(" · "); }
        mira("la entrada de su banda, sola, se oye: entre 3 y 10 dB por debajo de la canción", oke, eb.toString());
        // los remixes guardados antes suenan como entonces
        StringBuilder l = new StringBuilder(); boolean ok = true; for (int mv = 0; mv <= NovaRemix.MV; mv++) for (int st : new int[] { NovaRemix.FIESTA, NovaRemix.ELECTRO }) { NovaRemix.Opts x = new NovaRemix.Opts(); x.style = st; x.mv = mv; boolean hay = false; for (NovaFx.Spec e : NovaRemix.plan(List.of(s.copy()), x).fxTotal) hay |= e.t.equals("compresor"); ok &= hay == mv < 2; l.append(mv).append(hay ? " con" : " sin").append(" · "); }
        mira("los remixes guardados antes llevan su compresor de siempre; los nuevos, no", ok && NovaRemix.MV == 2, l.toString());
    }

    // ---------------------------------------------------------------- 11 · los efectos que suenan una vez, en todo el remix
    static void frena() throws Exception {
        System.out.println("== 11 · un frenazo en todo el remix para el disco al final del todo, no antes");
        final NovaRemix.Song s = hace("fren", 40, 9, new int[] { 0 }, 4, 36); double[][] w = new double[4][]; String[] ids = { "", "frenazo_vinilo", "frenazo_cinta", "rebobinado" };
        for (int k = 0; k < ids.length; k++) {
            NovaRemix.Opts q = new NovaRemix.Opts(); q.novaFx = false; q.novaSynth = false; q.banda = false; q.arreglos = false; q.segT = new double[][] { { 0, 48 } }; q.fxTotal = k == 0 ? "[]" : fx(new NovaFx.Spec(ids[k]));
            NovaRemix.Renderer r = motor(NovaRemix.plan(List.of(s.copy()), q), null); NovaRemix.Deck d = r.decks.get(0); double cuerpo = d.outBar(d.s.body + d.s.len), fin = d.outEnd, b = d.beatSec; float[] x = suena(r);
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("\"silencios\":([0-9.]+)").matcher(r.qc());
            w[k] = new double[] { fin - cuerpo, lado(x, 0, cuerpo + b, fin - 3 * b), tono(x, 0, 220, fin - 0.6 * b, fin - 0.3 * b), m.find() ? Double.parseDouble(m.group(1)) : -1 };
            if (k == 0) { mira("(después de la canción hay un final de varios compases)", w[0][0] > 4 && w[0][1] > -40, n(w[0][0]) + " s · " + n(w[0][1]) + " dB"); continue; }
            mira(ids[k] + ": el final suena entero y no deja un silencio", Math.abs(w[k][1] - w[0][1]) < 1 && w[k][3] < 0.5, "final " + n(w[0][1]) + " → " + n(w[k][1]) + " dB · " + n(w[k][3]) + " s en silencio");
            if (k == 1) mira(ids[k] + ": y el disco se para en el último golpe (su nota se hunde)", w[k][2] < w[0][2] - 8, n(w[0][2]) + " → " + n(w[k][2]) + " dB");
        }
    }

    /** El mismo sonido, q veces más largo. */
    static float[] estira(float[] w, double q) { float[] o = new float[(int) (w.length / 2 * q) * 2]; for (int i = 0; i < o.length / 2; i++) { double x = i / q; int k = (int) x; double f = x - k; for (int l = 0; l < 2; l++) o[2 * i + l] = 2 * k + 2 + l < w.length ? (float) (w[2 * k + l] * (1 - f) + w[2 * k + 2 + l] * f) : 0; } return o; }

    public static void main(String[] a) throws Exception {
        String q = a.length > 0 ? a[0] : "";   // (una parte suelta: aparte, acordes, nova, combos, dos, saltos, antes, linea, estudio, sube, frena)
        if (q.isEmpty() || q.equals("aparte")) aparte(); if (q.isEmpty() || q.equals("acordes")) acordes(); if (q.isEmpty() || q.equals("nova")) nova(); if (q.isEmpty() || q.equals("combos")) combos(); if (q.isEmpty() || q.equals("dos")) dos(); if (q.isEmpty() || q.equals("saltos")) saltos(); if (q.isEmpty() || q.equals("antes")) antes(); if (q.isEmpty() || q.equals("linea")) linea(); if (q.isEmpty() || q.equals("estudio")) estudio(); if (q.isEmpty() || q.equals("sube")) sube();
        if (q.isEmpty() || q.equals("frena")) frena();
        System.out.println(bien + " de " + (bien + mal) + " bien"); if (mal > 0) System.exit(1);
    }
}
