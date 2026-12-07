import java.io.File;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/**
 * NOVA Voice Studio · fase A · la prueba en el ordenador (pruebas/mezcla/vozestudio.sh):
 *  1) la dirección: dónde van las pausas, qué trozos van con énfasis (los nombres), cuáles son relleno, que las
 *     preguntas suben y los finales caen, las marcas escritas y que dentro de un número no se corta;
 *  2) la pronunciación de las palabras en inglés (y que el español no se toca);
 *  3) el montaje: las pausas caen donde tocan y miden lo que tienen que medir; el tono cambia sin cambiar lo que dura;
 *  4) la cadena de cada estilo con una voz de verdad (voz-prueba.wav, una frase dicha con espeak-ng): ningún estilo
 *     pasa del techo (−1 dB), cada uno queda a su nivel, se distinguen en brillo y en tono, el de-esser baja las «s» sin
 *     apagar la voz, Signature suena distinta (armonía y vocoder) y lo que tarda.
 * Uso: java PruebaVozEstudio <voz-prueba.wav> [carpeta para las muestras]
 */
public class PruebaVozEstudio {
    static int fails = 0;
    static void check(String name, boolean ok, String info) { System.out.println((ok ? "BIEN  " : "MAL   ") + name + "  " + info); if (!ok) fails++; }
    static String f(double v) { return String.format(Locale.US, "%.2f", v); }

    public static void main(String[] a) throws Exception {
        float[] voz = leeWav(new File(a[0]));
        int sr = srDe(new File(a[0]));
        File dir = new File(a.length > 1 ? a[1] : System.getProperty("java.io.tmpdir"), "vozestudio");
        dir.mkdirs();
        System.out.println("== NOVA Voice Studio · fase A");
        direccion();
        pronuncia();
        montaje(voz, sr);
        estilos(voz, sr, dir);
        deEsser(voz, sr);
        System.out.println("== NOVA Voice Studio · fase B (la firma de sonido)");
        firma(voz, sr, dir);
        System.out.println("== NOVA Voice Studio · fase C (la expresividad de cada estilo)");
        expresividad();
        System.out.println(fails == 0 ? "TODO BIEN" : ("FALLOS: " + fails));
        if (fails > 0) System.exit(1);
    }

    static String lista(List<NovaVozStudio.Trozo> t) { StringBuilder b = new StringBuilder(); for (NovaVozStudio.Trozo x : t) b.append('[').append(x.desc()).append("] "); return b.toString(); }

    // ---------------------------------------------------------------- 1 · la dirección
    static void direccion() {
        List<NovaVozStudio.Trozo> t = NovaVozStudio.dirige("Ahora suena «Marea lenta», de Los Rayos.", null);
        check("un nombre entre «»: tres trozos, el relleno más rápido, pausa antes del nombre y el nombre más despacio, más fuerte y más agudo",
            t.size() == 3 && t.get(0).relleno && t.get(0).vel > 1.05 && t.get(0).pausaMs >= 150 && t.get(1).enfasis && t.get(1).vel < 0.95 && t.get(1).db >= 1.4 && t.get(1).semis > 0.3
            && t.get(0).texto.equals("Ahora suena,") && t.get(1).texto.equals("Marea lenta,") && t.get(2).texto.equals("de Los Rayos.") && t.get(2).pausaMs == 0, lista(t));
        check("el final de la frase cae (un poco más grave y más despacio)", t.get(2).finalFrase && t.get(2).semis < 0 && t.get(2).vel < 1, lista(t));

        t = NovaVozStudio.dirige("Sigue Marea lenta, de Los Rayos.", Arrays.asList("Marea lenta", "Los Rayos"));
        check("los nombres de la canción y del artista se encuentran solos en la frase («de» va con el nombre)", t.size() == 3 && t.get(1).enfasis && t.get(2).enfasis && t.get(0).texto.equals("Sigue,") && t.get(2).texto.equals("de Los Rayos."), lista(t));

        t = NovaVozStudio.dirige("Esto es… [pausa] *Órbita*. [pausa corta] Y ahora, ¡arriba esas manos!", null);
        boolean ok = t.size() == 4 && t.get(0).pausaMs >= 620 && t.get(1).enfasis && t.get(1).pausaMs >= 420 && t.get(2).relleno && t.get(3).exclama && t.get(3).db >= 1
            && t.get(2).exclama;
        check("las marcas escritas: [pausa], *énfasis*, [pausa corta]; «¡…!» con más fuerza", ok, lista(t));
        check("lo que se enseña escrito va sin las marcas", NovaVozStudio.limpio("Esto es… [pausa] *Órbita*. [pausa corta] Y ahora.").equals("Esto es… Órbita. Y ahora."),
            NovaVozStudio.limpio("Esto es… [pausa] *Órbita*. [pausa corta] Y ahora."));

        t = NovaVozStudio.dirige("¿Te pongo algo tranquilo para descansar un rato?", null);
        check("una pregunta: un trozo que sube al final", t.size() == 1 && t.get(0).pregunta && t.get(0).semis >= 0.7, lista(t));

        t = NovaVozStudio.dirige("Son las 3:45 y llevamos 1.500 canciones, un 3,5 por ciento más.", null);
        check("dentro de un número no se corta («3:45», «1.500», «3,5»)", t.size() == 2 && t.get(0).texto.contains("3:45") && t.get(0).texto.contains("1.500") && t.get(1).texto.contains("3,5"), lista(t));

        t = NovaVozStudio.dirige("Buenas noches. Que descanses.", null);
        check("dos frases: pausa larga entre ellas y la última sin pausa", t.size() == 2 && t.get(0).pausaMs == 420 && t.get(1).pausaMs == 0, lista(t));

        t = NovaVozStudio.dirige("Sí, claro.", null);
        check("un trozo muy corto va con el siguiente («Sí, claro.»)", t.size() == 1 && t.get(0).texto.equals("Sí, claro."), lista(t));

        t = NovaVozStudio.dirige("Uno, dos, tres, cuatro, cinco, seis, siete, ocho, nueve, diez, once, doce, trece, catorce, quince, dieciséis, diecisiete.", null);
        check("como mucho 14 trozos", t.size() <= 14 && t.get(t.size() - 1).texto.endsWith("diecisiete."), t.size() + " trozos");

        check("Automático: remix → DJ, chat → Studio, de noche → Cinematic, de día → Radio, «NOVA» → Signature",
            NovaVozStudio.auto("remix", 12, "cercana").equals("dj") && NovaVozStudio.auto("chat", 12, "cercana").equals("studio") && NovaVozStudio.auto("siguiente", 23, "cercana").equals("cine")
            && NovaVozStudio.auto("siguiente", 12, "cercana").equals("radio") && NovaVozStudio.auto("firma", 12, "cercana").equals("firma") && NovaVozStudio.auto("siguiente", 12, "energica").equals("dj")
            && NovaVozStudio.auto("saludo", 9, "tranquila").equals("cine"), "");
    }

    // ---------------------------------------------------------------- 2 · la pronunciación
    static void pronuncia() {
        String[][] casos = {
            { "DJ Nova Remix", "Diyéi Nova rímix" },
            { "Love the night (feat. Kora)", "lov de náit (con Kora)" },
            { "Ahora suena Hip-Hop de la vieja escuela", "Ahora suena jip jop de la vieja escuela" },
            { "Ahora suena la canción que me gusta, de mi amigo, sin parar", "Ahora suena la canción que me gusta, de mi amigo, sin parar" },
            { "Remixed by NOVA", "rimíxt bai NOVA" },
            { "Un tema de house y techno", "Un tema de jáus y tecno" },
        };
        int bien = 0; StringBuilder s = new StringBuilder();
        for (String[] c : casos) { String r = NovaVozStudio.pronuncia(c[0]); if (r.equals(c[1])) bien++; else s.append(c[0]).append(" → ").append(r).append(" ≠ ").append(c[1]).append(" · "); }
        check("las palabras en inglés se escriben como suenan, y el español no se toca (" + casos.length + " frases)", bien == casos.length, s.toString());
    }

    // ---------------------------------------------------------------- 3 · el montaje
    static void montaje(float[] voz, int sr) {
        // tres trozos «dichos» (tres palabras de la voz de prueba, con su silencio de antes y de después)
        List<double[]> sil = NovaVozStudio.silencios(voz, sr, 60);
        List<float[]> dichos = new ArrayList<>();
        double prev = 0;
        for (double[] s : sil) { if (dichos.size() >= 3) break; if (s[0] - prev > 0.25) dichos.add(Arrays.copyOfRange(voz, (int) (Math.max(0, prev - 0.05) * sr), (int) (Math.min(voz.length / (double) sr, s[0] + 0.1) * sr))); prev = s[1]; }
        List<NovaVozStudio.Trozo> tr = NovaVozStudio.dirige("Ahora suena «Marea lenta». Y después, otra.", null);
        while (tr.size() > dichos.size()) tr.remove(tr.size() - 1);
        NovaVozStudio.Estilo e = NovaVozStudio.CINE;
        float[] m = NovaVozStudio.junta(dichos, tr, sr, e, false);
        List<double[]> got = NovaVozStudio.silencios(m, sr, 80);
        StringBuilder s = new StringBuilder("esperadas:");
        for (int i = 0; i + 1 < tr.size(); i++) s.append(' ').append(Math.round(tr.get(i).pausaMs * e.pausas));
        s.append(" · medidas:");
        for (double[] g : got) s.append(' ').append(Math.round((g[1] - g[0]) * 1000));
        // (cada pausa medida = la pedida, ±70 ms: el recorte deja 12 ms a cada lado y la ventana mide de 10 en 10)
        boolean ok = got.size() == tr.size() - 1;
        for (int i = 0; ok && i < got.size(); i++) ok = Math.abs((got.get(i)[1] - got.get(i)[0]) * 1000 - tr.get(i).pausaMs * e.pausas) < 70;
        check("el montaje: una pausa entre cada trozo, de lo que pide la dirección por las pausas del estilo (Cinematic: ×1,5)", ok && dichos.size() == 3, s.toString());

        // el tono, sin cambiar lo que dura
        float[] trozo = Arrays.copyOfRange(voz, 0, Math.min(voz.length, sr * 4));
        double f0 = NovaVozStudio.f0(trozo, sr);
        float[] baja = NovaVozStudio.tono(trozo, sr, -3), sube = NovaVozStudio.tono(trozo, sr, 0.5);
        double fb = NovaVozStudio.f0(baja, sr), fs = NovaVozStudio.f0(sube, sr);
        check("el tono: 3 semitonos más grave (×0,84) y medio más agudo (×1,03), durando lo mismo",
            Math.abs(fb / f0 - 0.841) < 0.04 && Math.abs(fs / f0 - 1.029) < 0.02 && Math.abs(baja.length - trozo.length) < sr / 50 && Math.abs(sube.length - trozo.length) < sr / 50,
            "f0 " + f(f0) + " → " + f(fb) + " (×" + f(fb / f0) + ") y " + f(fs) + " (×" + f(fs / f0) + ") · " + trozo.length + " → " + baja.length + ", " + sube.length);
    }

    // ---------------------------------------------------------------- 4 · los estilos
    /**
     * Fase C · la expresividad de la voz Piper en cada estilo (× noise_scale y × noise_w): dentro de lo que se midió con
     * Whisper sin que se entienda peor (de 0,5 a 0,85 y de 0,6 a 1,1 sobre 0,667 y 0,8: pruebas/voz-hd/), DJ la más viva,
     * Cinematic y Signature las más estables, y «Sin efectos» y Studio como siempre (así su caché sigue valiendo).
     */
    static void expresividad() {
        StringBuilder s = new StringBuilder(); boolean dentro = true;
        for (NovaVozStudio.Estilo e : NovaVozStudio.ESTILOS) {
            double ns = 0.667 * e.ruido, nw = 0.8 * e.ritmo;
            dentro &= ns >= 0.49 && ns <= 0.86 && nw >= 0.59 && nw <= 1.11;
            s.append(e.id).append(' ').append(f(ns)).append('/').append(f(nw)).append("  ");
        }
        check("la expresividad de cada estilo, dentro de lo medido", dentro, s.toString());
        check("DJ la más viva; Cinematic y Signature, más estables que Studio", NovaVozStudio.DJ.ritmo > NovaVozStudio.RADIO.ritmo && NovaVozStudio.RADIO.ritmo > NovaVozStudio.STUDIO.ritmo
            && NovaVozStudio.CINE.ruido < NovaVozStudio.STUDIO.ruido && NovaVozStudio.FIRMA.ruido < NovaVozStudio.STUDIO.ruido, s.toString());
        check("«Sin efectos» y Studio, como siempre", NovaVozStudio.NATURAL.ruido == 1 && NovaVozStudio.NATURAL.ritmo == 1 && NovaVozStudio.STUDIO.ruido == 1 && NovaVozStudio.STUDIO.ritmo == 1, "");
    }

    static void estilos(float[] voz, int sr, File dir) throws Exception {
        StringBuilder s = new StringBuilder();
        double[] cen = new double[5], niv = new double[5], pk = new double[5], f0s = new double[5];
        float[][] outs = new float[5][];
        long t0 = System.nanoTime();
        boolean techo = true, nivel = true, nan = false;
        for (int k = 0; k < 5; k++) {
            NovaVozStudio.Estilo e = NovaVozStudio.ESTILOS[k];
            // (la voz de Android cambia el tono ella misma; aquí, como con la voz propia: por la cadena del montaje)
            float[] x = NovaVozStudio.tono(voz, sr, e.semis);
            float[] st = NovaVozStudio.cadena(x, sr, e, 0.5, 0.6);
            outs[k] = st;
            for (float v : st) if (v != v) nan = true;
            pk[k] = NovaVozStudio.db(NovaVozStudio.pico(st));
            niv[k] = NovaVozStudio.db(NovaVozStudio.rmsActivo(st, st.length / 2));
            float[] m = NovaVozStudio.izquierda(st);
            cen[k] = NovaVozStudio.centroide(m, NovaVozStudio.SR);
            f0s[k] = NovaVozStudio.f0(Arrays.copyOfRange(m, 0, Math.min(m.length, NovaVozStudio.SR * 4)), NovaVozStudio.SR);
            techo &= pk[k] <= -0.99;
            nivel &= Math.abs(niv[k] - e.nivel) < 2.0;
            s.append(e.nombre).append(": pico ").append(f(pk[k])).append(" dB, nivel ").append(f(niv[k])).append(" (pide ").append(f(e.nivel)).append("), brillo ").append(Math.round(cen[k]))
                .append(" Hz, tono ").append(f(f0s[k])).append(" Hz · ");
            Files.write(new File(dir, "estilo-" + e.id + ".wav").toPath(), NovaVozStudio.wav(st, 2, NovaVozStudio.SR));
        }
        long ms = (System.nanoTime() - t0) / 1000000;
        double dur = voz.length / (double) sr;
        System.out.println("  " + s);
        check("ningún estilo pasa del techo (−1 dB) ni saca valores rotos", techo && !nan, "");
        check("cada estilo queda a su nivel (±2 dB)", nivel, "");
        // brillo: DJ (presencia y exciter) > Studio > Cinematic (graves y agudos bajados)
        int R = 0, D = 1, C = 2, S = 3, F = 4;
        check("se distinguen en brillo: DJ más brillante que Studio, y Cinematic más oscura", cen[D] > cen[S] * 1.05 && cen[C] < cen[S] * 0.95,
            "DJ " + Math.round(cen[D]) + " · Studio " + Math.round(cen[S]) + " · Cinematic " + Math.round(cen[C]) + " · Radio " + Math.round(cen[R]) + " · Signature " + Math.round(cen[F]));
        check("se distinguen en tono: Cinematic 3 semitonos más grave y Radio 1 más grave que Studio", Math.abs(f0s[C] / f0s[S] - 0.841) < 0.05 && Math.abs(f0s[R] / f0s[S] - 0.944) < 0.04,
            "Studio " + f(f0s[S]) + " · Radio " + f(f0s[R]) + " (×" + f(f0s[R] / f0s[S]) + ") · Cinematic " + f(f0s[C]) + " (×" + f(f0s[C] / f0s[S]) + ")");
        // Signature: suena distinta (la armonía y el vocoder): poco parecida a Studio aunque diga lo mismo al mismo tiempo
        double corr = correlacion(NovaVozStudio.izquierda(outs[S]), NovaVozStudio.izquierda(outs[F]));
        check("Signature suena distinta (armonía y vocoder): se parece poco a Studio", corr < 0.88, "parecido " + f(corr));
        // la cola: el eco y la sala acaban dentro de lo que se pidió
        check("lo que tarda: los cinco estilos de " + f(dur) + " s de voz en menos de 4 s", ms < 4000, ms + " ms");
    }

    static double correlacion(float[] a, float[] b) {
        int n = Math.min(a.length, b.length); double ab = 0, aa = 0, bb = 0;
        for (int i = 0; i < n; i++) { ab += a[i] * b[i]; aa += a[i] * a[i]; bb += b[i] * b[i]; }
        return ab / Math.sqrt(aa * bb + 1e-12);
    }

    // ---------------------------------------------------------------- 5 · el de-esser
    static void deEsser(float[] voz, int sr) {
        // la voz, con unas «s» que pitan (ruido de 5 a 9 kHz, cortito y fuerte) en cuatro sitios
        float[] st = new float[voz.length * 2];
        for (int i = 0; i < voz.length; i++) { st[2 * i] = voz[i]; st[2 * i + 1] = voz[i]; }
        float[] a = NovaRemix.resample(st, voz.length, sr, NovaVozStudio.SR);
        int n = a.length / 2, SR = NovaVozStudio.SR;
        float[] m = new float[n]; for (int i = 0; i < n; i++) m[i] = a[2 * i];
        double pk = 0; for (float v : m) pk = Math.max(pk, Math.abs(v));
        Random rnd = new Random(7);
        NovaAudioEngine.Biquad h = new NovaAudioEngine.Biquad(), l = new NovaAudioEngine.Biquad();
        h.set(NovaAudioEngine.Biquad.HIGHPASS, 5000, 0.707, 0, SR); l.set(NovaAudioEngine.Biquad.LOWPASS, 9000, 0.707, 0, SR);
        int[] at = { (int) (1.2 * SR), (int) (4.1 * SR), (int) (8.3 * SR), (int) (12.6 * SR) }; int L = (int) (0.12 * SR);
        for (int p : at) for (int i = 0; i < L && p + i < n; i++) { double w = Math.sin(Math.PI * i / L); m[p + i] += (float) (l.l(h.l((float) (rnd.nextGaussian() * pk * 0.9))) * w); }
        NovaVozStudio.Estilo con = NovaVozStudio.STUDIO;
        double was = con.deEss;
        con.deEss = 0; float[] sin = NovaVozStudio.izquierda(NovaVozStudio.cadena(m, SR, con, 0.5, 0));
        con.deEss = was; float[] dee = NovaVozStudio.izquierda(NovaVozStudio.cadena(m, SR, con, 0.5, 0));
        // lo que suenan las «s» (de 5 a 9 kHz, en sus sitios) y lo que suena el resto de la voz, con y sin de-esser
        NovaAudioEngine.Biquad[] fs = new NovaAudioEngine.Biquad[4];
        for (int k = 0; k < 4; k++) fs[k] = new NovaAudioEngine.Biquad();
        fs[0].set(NovaAudioEngine.Biquad.HIGHPASS, 5000, 0.707, 0, SR); fs[1].set(NovaAudioEngine.Biquad.LOWPASS, 9000, 0.707, 0, SR);
        fs[2].set(NovaAudioEngine.Biquad.HIGHPASS, 5000, 0.707, 0, SR); fs[3].set(NovaAudioEngine.Biquad.LOWPASS, 9000, 0.707, 0, SR);
        double sS = 0, sD = 0, rS = 0, rD = 0;
        for (int i = 0; i < Math.min(sin.length, dee.length); i++) {
            float bs = fs[1].l(fs[0].l(sin[i])), bd = fs[3].l(fs[2].l(dee[i]));
            boolean enS = false; for (int p : at) if (i >= p + L / 4 && i < p + 3 * L / 4) enS = true;
            boolean lejos = true; for (int p : at) if (i >= p - SR / 5 && i < p + L + SR / 5) lejos = false;
            if (enS) { sS += bs * bs; sD += bd * bd; } else if (lejos) { rS += sin[i] * sin[i]; rD += dee[i] * dee[i]; }
        }
        double bajaR = 10 * Math.log10(rS / rD), bajaS = 10 * Math.log10(sS / sD) - bajaR;   // (frente al resto: al final todo vuelve a su nivel)
        check("el de-esser: las «s» que pitan (de 5 a 9 kHz) bajan al menos 3 dB y el resto de la voz casi nada (menos de 1 dB)", bajaS >= 3 && Math.abs(bajaR) < 1.0,
            "las «s» −" + f(bajaS) + " dB frente al resto · el resto " + f(-bajaR) + " dB · sibilancia " + f(NovaVozStudio.sibilancia(sin, SR)) + " → " + f(NovaVozStudio.sibilancia(dee, SR)) + " dB");
    }

    // ---------------------------------------------------------------- fase B · la firma
    /** La energía de x (un canal) a hz, entre a y b (tramas): Goertzel. */
    static double energia(float[] x, int a, int b, double hz) {
        double w = 2 * Math.PI * hz / SR, c = 2 * Math.cos(w), s1 = 0, s2 = 0;
        for (int i = Math.max(0, a); i < Math.min(b, x.length); i++) { double s0 = x[i] + c * s1 - s2; s2 = s1; s1 = s0; }
        return s1 * s1 + s2 * s2 - c * s1 * s2;
    }
    static final int SR = NovaFirma.SR;
    static void firma(float[] voz, int sr, File dir) throws Exception {
        long t0 = System.currentTimeMillis();
        StringBuilder info = new StringBuilder(); boolean dura = true, techo = true, nan = false;
        for (String t : new String[] { NovaFirma.SINTONIA, NovaFirma.CORTINILLA, NovaFirma.CIERRE }) for (double b : new double[] { 0.45, 0.5, 0.3, 0.8 }) {
            float[] x = NovaFirma.toca(t, 7, b, NovaFirma.SEMILLA);
            double d = x.length / 2.0 / SR, pk = NovaVozStudio.db(NovaVozStudio.pico(x));
            double min = t.equals(NovaFirma.CORTINILLA) ? 1.4 : 2.2, max = t.equals(NovaFirma.CORTINILLA) ? 3.0 : 4.4;
            if (d < min || d > max) dura = false;
            if (pk > -0.99) techo = false;
            for (float v : x) if (v != v) nan = true;
            if (b == 0.5) info.append(t).append(' ').append(f(d)).append(" s (pico ").append(f(pk)).append(") ");
        }
        check("la sintonía (2,2 a 4,4 s), la cortinilla (1,4 a 3 s) y el cierre duran lo suyo, con un golpe de 0,3 a 0,8 s", dura, info.toString());
        check("ninguna pasa del techo (−1 dB) ni tiene nada roto", techo && !nan, "");
        // siempre igual (es su firma) y en el tono que toque: la nota larga de arriba (la novena) es la que más suena
        float[] a1 = NovaFirma.sintonia(7, 0.5, NovaFirma.SEMILLA), a2 = NovaFirma.sintonia(7, 0.5, NovaFirma.SEMILLA);
        check("con la misma semilla, la sintonía sale idéntica (así se reconoce)", java.util.Arrays.equals(a1, a2), "");
        StringBuilder tb = new StringBuilder(); boolean tonos = true;
        for (int k : new int[] { 7, 2, 0 }) {
            float[] m = NovaVozStudio.izquierda(NovaFirma.sintonia(k, 0.5, NovaFirma.SEMILLA));
            int top = NovaFirma.raiz(k) + 14;
            int a = (int) (0.80 * SR), b = (int) (1.5 * SR);   // (la nota de arriba suena desde 1,5 golpes = 0,75 s)
            double e0 = energia(m, a, b, NovaSynth.hz(top)), eUp = energia(m, a, b, NovaSynth.hz(top + 1)), eDn = energia(m, a, b, NovaSynth.hz(top - 1));
            double r = 10 * Math.log10(e0 / Math.max(eUp, eDn));
            if (r < 10) tonos = false;
            tb.append("tono ").append(k).append(": la novena ").append(f(r)).append(" dB sobre sus vecinas · ");
        }
        check("en el tono que toque: la nota de arriba suena en su sitio (10 dB más que un semitono arriba o abajo)", tonos, tb.toString());
        // la voz encima: la música baja mientras habla, y nada pasa del techo
        float[] mus = new float[SR * 3 * 2];
        for (int i = 0; i < SR * 3; i++) { float v = (float) (0.3 * Math.sin(2 * Math.PI * 200 * i / SR)); mus[2 * i] = v; mus[2 * i + 1] = v; }
        float[] vz = new float[SR * 2];   // (una «voz» de 1 s a 2 kHz)
        for (int i = 0; i < SR; i++) { float v = (float) (0.25 * Math.sin(2 * Math.PI * 2000 * i / SR) * Math.sin(Math.PI * i / SR)); vz[2 * i] = v; vz[2 * i + 1] = v; }
        float[] cv = NovaFirma.conVoz(mus, vz, 1.0, 5);
        float[] cl = NovaVozStudio.izquierda(cv);
        double antes = energia(cl, (int) (0.2 * SR), (int) (0.8 * SR), 200), durante = energia(cl, (int) (1.3 * SR), (int) (1.7 * SR), 200) * (0.6 / 0.4) * (0.6 / 0.4);
        double baja = 10 * Math.log10(antes / durante);
        check("con la voz encima, la música baja mientras habla (unos 5 dB) y nada pasa del techo", baja > 3 && baja < 7 && NovaVozStudio.db(NovaVozStudio.pico(cv)) <= -0.99, "baja " + f(baja) + " dB");
        // con la voz de prueba, dicha como Signature: «NOVA» sobre la sintonía, y «Remixed by…» sobre el cierre
        float[] m = new float[voz.length]; System.arraycopy(voz, 0, m, 0, voz.length);
        float[] nova = NovaVozStudio.cadena(NovaVozStudio.recorta(java.util.Arrays.copyOf(m, Math.min(m.length, (int) (0.7 * sr))), sr), sr, NovaVozStudio.FIRMA, 0.5, 0.6);
        float[] s1 = NovaFirma.conVoz(NovaFirma.sintonia(-1, 0.5, NovaFirma.SEMILLA), nova, NovaFirma.vozEn(NovaFirma.SINTONIA, 0.5), 5);
        float[] s2 = NovaFirma.conVoz(NovaFirma.cierre(-1, 0.5, NovaFirma.SEMILLA), nova, NovaFirma.vozEn(NovaFirma.CIERRE, 0.5), 5);
        int c1 = NovaFirma.cuerpo(s1);
        check("«NOVA» sobre la sintonía: sale entera, sin pasar del techo, y lo que suena de verdad acaba antes que la cola", NovaVozStudio.db(NovaVozStudio.pico(s1)) <= -0.99 && c1 > SR && c1 < s1.length / 2,
            "dura " + f(s1.length / 2.0 / SR) + " s · suena hasta " + f(c1 / (double) SR) + " s · el cierre " + f(s2.length / 2.0 / SR) + " s");
        java.nio.file.Files.write(new File(dir, "firma-sintonia.wav").toPath(), NovaVozStudio.wav(s1, 2, SR));
        java.nio.file.Files.write(new File(dir, "firma-cierre.wav").toPath(), NovaVozStudio.wav(s2, 2, SR));
        java.nio.file.Files.write(new File(dir, "firma-cortinilla.wav").toPath(), NovaVozStudio.wav(NovaFirma.conVoz(NovaFirma.cortinilla(-1, 0.5, NovaFirma.SEMILLA), nova, NovaFirma.vozEn(NovaFirma.CORTINILLA, 0.5), 5), 2, SR));
        long ms = System.currentTimeMillis() - t0;
        check("hacerlas es rápido (las 12, la voz y las 3 muestras en menos de 8 s)", ms < 8000, ms + " ms");
    }

    // ---------------------------------------------------------------- un WAV
    static int srDe(File fl) throws Exception { ByteBuffer b = ByteBuffer.wrap(Files.readAllBytes(fl.toPath())).order(ByteOrder.LITTLE_ENDIAN); return b.getInt(24); }
    static float[] leeWav(File fl) throws Exception {
        ByteBuffer b = ByteBuffer.wrap(Files.readAllBytes(fl.toPath())).order(ByteOrder.LITTLE_ENDIAN);
        int ch = b.getShort(22), p = 12, data = -1, len = 0;
        while (p + 8 <= b.limit()) { int id = b.getInt(p), sz = b.getInt(p + 4); if (id == 0x61746164) { data = p + 8; len = sz; break; } p += 8 + sz + (sz & 1); }
        int n = Math.min(len, b.limit() - data) / 2 / ch;
        float[] x = new float[n];
        for (int i = 0; i < n; i++) x[i] = b.getShort(data + 2 * i * ch) / 32768f;
        return x;
    }
}
