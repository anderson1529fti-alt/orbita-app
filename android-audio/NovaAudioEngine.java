package __PACKAGE__;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;

/**
 * El motor de sonido de Órbita. Un plato pone las canciones una detrás de otra (pegadas, o con la mezcla que ha pensado
 * Mezcla.kt), y después va el estudio de sonido: ecualizador de 10 bandas, limitador y volumen general. Cada canción se
 * decodifica en su propio hilo y se convierte a la frecuencia de la salida con un remuestreador de calidad. Este archivo
 * no usa nada de Android: así se puede probar en un ordenador.
 */
public final class NovaAudioEngine {

    /** Lee una canción como sonido: muestras intercaladas en coma flotante. */
    public interface Decoder {
        int sampleRate();
        int channels();
        long durationUs();
        /** Rellena dst; devuelve las tramas leídas, 0 si aún no hay nada (vuelve a intentarlo) o -1 al terminar. */
        int read(float[] dst, int maxFrames) throws Exception;
        void seekUs(long us) throws Exception;
        void close();
    }

    public interface DecoderFactory { Decoder open(String src) throws Exception; }

    /** 9.0 · ¿Se le pueden pedir decimales a Android? A lo que ya viene sin comprimir (un WAV), no: les cambia el nombre a los números
        sin cambiarlos, y la canción duraba la mitad y sonaba a ruido. Se deja como viene y se pasa aquí. */
    public static boolean pideDecimales(String mime) { return !"audio/raw".equalsIgnoreCase(mime); }
    /** Lo que ocupa cada número, según cómo vengan ([enc], los de AudioFormat: 3 de 8 bits, 2 de 16, 21 de 24, 22 de 32 y 4 con decimales). */
    public static int bytesDe(int enc) { return enc == 3 ? 1 : enc == 21 ? 3 : enc == 22 || enc == 4 ? 4 : 2; }
    /** Pasa a decimales lo que trae [b] (de su posición a su límite) y lo deja en [d] desde [at], donde tiene que caber. Devuelve cuántos son. */
    public static int aDecimales(java.nio.ByteBuffer b, int enc, float[] d, int at) {
        int n = b.remaining() / bytesDe(enc), p = b.position();
        if (enc == 4) b.asFloatBuffer().get(d, at, n);
        else if (enc == 3) for (int i = 0; i < n; i++) d[at + i] = ((b.get(p + i) & 255) - 128) / 128f;
        else if (enc == 21) for (int i = 0, q = p; i < n; i++, q += 3) d[at + i] = ((b.get(q) & 255) | (b.get(q + 1) & 255) << 8 | b.get(q + 2) << 16) / 8388608f;
        else if (enc == 22) { java.nio.IntBuffer s = b.asIntBuffer(); for (int i = 0; i < n; i++) d[at + i] = s.get() / 2147483648f; }
        else { java.nio.ShortBuffer s = b.asShortBuffer(); for (int i = 0; i < n; i++) d[at + i] = s.get() / 32768f; }
        return n;
    }

    /** La salida de sonido (estéreo). write() espera hasta que cabe: es lo que marca el ritmo. */
    public interface Output {
        int sampleRate();
        void start();
        void write(float[] stereo, int frames);
        void pause();
        void flush();
        void close();
        /** 4.0b3 · Cuántas tramas de las ya escritas aún no se oyen (lo que espera en la salida + el altavoz o el Bluetooth). */
        long latencyFrames();
    }

    public interface Listener {
        void onEvent(String type, int slot, String src, double pos, double dur, String msg);
        void onSpectrum(byte[] bins);
    }

    public static final int SLOTS = 2;
    private static final int BLOCK = 512;

    private final DecoderFactory factory;
    private final Output out;
    private final Listener listener;
    private final int rate;
    private final Slot[] slots = new Slot[SLOTS];
    private final Object lock = new Object();
    private volatile boolean running = true;
    private Thread thread;

    // estudio de sonido
    private final Biquad[] eq = new Biquad[10];
    private volatile float[] eqGains = new float[10];
    private volatile boolean eqOn = false, direct = false;
    private volatile float pre = 1f;
    private float masterNow = 1f;
    private volatile float master = 1f;
    // 3.6: el temporizador para dormir baja todo poco a poco (aunque la app esté dormida)
    private volatile float sleepGain = 1f;
    /* 3.9: fundido para pausar (otra app suena, se desconectan los auriculares) o para volver: lo hace el motor solo,
       aunque la app esté dormida. fadeNow va de 0 a 1 en línea recta y se aplica al cuadrado (al oído baja parejo). */
    private volatile float fadeGoal = 1f, fadeStep = 0f;
    private float fadeNow = 1f;
    private volatile Runnable fadeDone;
    private volatile boolean fadeReset;
    private volatile float fadeResetTo = 1f;
    private final Limiter limiter;
    private volatile boolean viz = false;
    private final Spectrum spectrum;
    private final Bands bands;
    private boolean outPlaying = false;

    public static final double[] EQ_FREQS = { 31, 62, 125, 250, 500, 1000, 2000, 4000, 8000, 16000 };

    public NovaAudioEngine(DecoderFactory factory, Output out, Listener listener) {
        this.factory = factory;
        this.out = out;
        this.listener = listener;
        this.rate = out.sampleRate();
        for (int i = 0; i < SLOTS; i++) slots[i] = new Slot(i);
        for (int i = 0; i < 10; i++) eq[i] = new Biquad();
        setEq(new float[10], false);
        limiter = new Limiter(rate);
        spectrum = new Spectrum(rate);
        bands = new Bands(rate);
    }

    public int rate() { return rate; }

    public void start() {
        thread = new Thread(this::loop, "orbita-audio");
        thread.setPriority(Thread.MAX_PRIORITY);
        thread.start();
    }

    public void release() {
        running = false;
        synchronized (lock) { lock.notifyAll(); }
        for (Slot s : slots) s.descarga();
        try { if (thread != null) thread.join(1500); } catch (InterruptedException ignored) { }
        try { out.close(); } catch (Throwable ignored) { }
    }

    // ---------------------------------------------------------------- órdenes
    public void load(int slot, String src, double startAt, boolean play) { load(slot, src, startAt, play, 0.12); }
    /** 9.0 · Pone una canción. Lo que sonaba sigue hasta que esta tiene sonido, y entonces se va en xf segundos: nunca hay un silencio en medio. */
    public void load(int slot, String src, double startAt, boolean play, double xf) { slots[slot].carga(src, startAt, play, xf, null); wake(); }
    public void play(int slot) { slots[slot].pon(true); wake(); }
    public void pause(int slot) { slots[slot].pon(false); }
    public void stop(int slot) { slots[slot].descarga(); }
    public void seek(int slot, double pos) { slots[slot].mueve(pos); wake(); }
    public void setVolume(int slot, float v) { slots[slot].volume = clamp(v, 0f, 1f); }
    public void setNorm(int slot, float g) { slots[slot].norm = clamp(g, 0f, 4f); }
    /** El volumen igualado de una canción (con su nombre: en un fundido, cada una el suyo). Si ya suena, se mueve poco a poco hasta él. */
    public void setSongGain(int slot, String src, float g) { if (src != null && !Float.isNaN(g)) slots[slot].gana(src, g); }
    /** Las siguientes canciones en orden, con sus mezclas: el motor las encadena solo aunque la app esté dormida. */
    public void setItems(int slot, List<Item> items) { final Slot.Toma t = slots[slot].toma; if (t != null) t.cola(items); }
    /** Lo que suena ahora mismo en el plato (null: nada puesto). */
    public String source(int slot) { final Slot.Toma t = slots[slot].toma; return t == null ? null : t.ring.punto.src; }
    /** Cuántas tramas hay ya descodificadas por delante de lo que suena, y si ya no queda nada que leer. */
    int reserva(int slot) { final Slot.Toma t = slots[slot].toma; return t == null ? 0 : t.ring.available(); }
    boolean acabado(int slot) { final Slot.Toma t = slots[slot].toma; return t == null || t.eof || t.failed; }
    /** 9.0 · No tiene nada puesto, o lo que tiene no se ha podido abrir. */
    public boolean rota(int slot) { final Slot.Toma t = slots[slot].toma; return t == null || t.failed; }
    public void setMaster(float v) { master = clamp(v, 0f, 1f); }
    public void setSleepGain(float v) { sleepGain = clamp(v, 0f, 1f); }
    /** 3.9 · Lleva el volumen del fundido a goal (0…1) en ms milisegundos; al llegar, done (en otro hilo). */
    public void fadeTo(float goal, int ms, Runnable done) {
        goal = clamp(goal, 0f, 1f);
        final float from = fadeReset ? fadeResetTo : fadeNow;   // si hay un «ya» pendiente, se parte de él
        fadeStep = Math.abs(goal - from) / Math.max(1f, ms * rate / 1000f);
        fadeDone = done; fadeGoal = goal;
    }
    /** El fundido, ya en v (sin transición): cancela uno a medias. */
    public void fadeSet(float v) { fadeDone = null; v = clamp(v, 0f, 1f); fadeResetTo = v; fadeGoal = v; fadeReset = true; }
    public float fadeLevel() { return fadeReset ? fadeResetTo : fadeNow; }
    /** 4.0b2 · ¿Está bajando para pausar? (un fundido hacia 0 con algo pendiente al acabar) */
    public boolean fadingOut() { return fadeDone != null && fadeGoal < 0.01f; }
    public void setDirect(boolean d) { direct = d; }
    /** 4.0b3 · Con Bluetooth, el sonido se vuelve a comprimir (SBC, AAC, LDAC…) y esa compresión puede pasarse un poco de
     *  los picos: el techo baja a -2 dB para que los auriculares nunca reciban algo que tengan que recortar. */
    private volatile boolean bt;
    public void setBluetooth(boolean on) { if (on != bt) { bt = on; limiter.ceiling(on ? -2f : -1f); } }
    public void setViz(boolean on) { viz = on; }
    public boolean anyPlaying() { for (Slot s : slots) if (s.playing) return true; return false; }
    public double position(int slot) { return slots[slot].posicion(0); }
    public double duration(int slot) { final Slot.Toma t = slots[slot].toma; return t == null ? 0 : t.ring.punto.durUs / 1e6; }
    public boolean playing(int slot) { final Slot s = slots[slot]; final Slot.Toma t = s.toma; return s.playing && (t == null || !t.failed); }

    /** Ganancias en dB por banda; el volumen se baja antes lo justo para que subir bandas nunca distorsione. */
    public void setEq(float[] gains, boolean on) {
        float[] g = new float[10];
        for (int i = 0; i < 10 && gains != null && i < gains.length; i++) g[i] = clamp(gains[i], -12f, 12f);
        for (int i = 0; i < 10; i++) eq[i].target(i == 0 ? Biquad.LOWSHELF : i == 9 ? Biquad.HIGHSHELF : Biquad.PEAKING, EQ_FREQS[i], 1.41, g[i], rate);
        eqGains = g;
        eqOn = on;
        double peak = on ? peakDb(g) : 0;
        // 3.5b3: se baja la mitad de lo que sube (antes 0,85): el limitador cuida los picos y el sonido no queda flojo
        pre = (float) Math.pow(10, -peak * 0.5 / 20);
    }

    /** El punto más alto de la curva del ecualizador (en dB), mirando de 20 Hz a 20 kHz. */
    public double peakDb(float[] g) {
        Biquad[] probe = new Biquad[10];
        for (int i = 0; i < 10; i++) { probe[i] = new Biquad(); probe[i].set(i == 0 ? Biquad.LOWSHELF : i == 9 ? Biquad.HIGHSHELF : Biquad.PEAKING, EQ_FREQS[i], 1.41, g[i], rate); }
        double mx = 0;
        for (int k = 0; k < 96; k++) {
            double f = 20 * Math.pow(1000, k / 95.0), m = 1;
            for (Biquad b : probe) m *= b.magnitude(f, rate);
            mx = Math.max(mx, m);
        }
        return Math.max(0, 20 * Math.log10(mx));
    }

    private void wake() { synchronized (lock) { lock.notifyAll(); } }

    // ---------------------------------------------------------------- el hilo de sonido
    private void loop() {
        final float[] mix = new float[BLOCK * 2], tmp = new float[BLOCK * 2];
        long lastSpec = 0;
        while (running) {
            boolean any = false;
            for (Slot s : slots) if (s.playing) { any = true; break; }
            if (!any) {
                if (outPlaying) { out.pause(); outPlaying = false; limiter.reset(); specQ.clear(); }
                synchronized (lock) {
                    boolean still = true;
                    for (Slot s : slots) if (s.playing) still = false;
                    if (still && running) { try { lock.wait(5000); } catch (InterruptedException e) { return; } }
                }
                continue;
            }
            if (!outPlaying) { out.start(); outPlaying = true; }
            java.util.Arrays.fill(mix, 0f);
            int nPlay = 0; boolean ovl = false;
            for (Slot s : slots) if (s.playing) { nPlay++; ovl |= s.render(mix, tmp, BLOCK); }
            /* 3.7 · dos canciones a la vez (un fundido): el limitador cuida aunque esté puesto el sonido directo */
            mixingNow = nPlay > 1 || ovl;
            if (viz) bands.push(mix, BLOCK);   // 3.9: antes del volumen general: las luces no dependen de lo alto que lo tengas
            process(mix, BLOCK);
            out.write(mix, BLOCK);
            outFrames += BLOCK;
            try { long lt = out.latencyFrames(); latNow = lt < 0 ? 0 : Math.min(lt, 2L * rate); } catch (Throwable ignored) { }
            for (Slot s : slots) s.afterBlock();
            if (viz) {
                long now = System.nanoTime();
                spectrum.push(mix, BLOCK);
                /* 4.0b3 · lo que ve el visualizador se guarda con «cuándo se va a oír» y se entrega en ese momento: antes
                   llegaba en cuanto se escribía, entre 0,2 s (altavoz) y 0,5 s (Bluetooth) antes de oírse. Un golpe de
                   bombo se apunta en el momento justo (no espera a la siguiente foto). */
                boolean hit = (bands.flags & 1) != 0 && now - lastSpec > 8_000_000L;
                if (hit || now - lastSpec > 33_000_000L) {
                    lastSpec = now;
                    try { byte[] b = spectrum.bins(); bands.fill(b, 768); specQ.add(new Object[] { outFrames, b }); } catch (Throwable ignored) { }
                    while (specQ.size() > 120) { Object[] o = specQ.poll(); Object[] nx = specQ.peek(); if (nx != null) ((byte[]) nx[1])[774] |= ((byte[]) o[1])[774]; }
                }
                long heard = outFrames - latNow; byte[] due = null; int fl = 0;
                while (!specQ.isEmpty() && (Long) specQ.peek()[0] <= heard) { byte[] b = (byte[]) specQ.poll()[1]; fl |= b[774]; due = b; }
                if (due != null) { due[774] = (byte) fl; try { listener.onSpectrum(due); } catch (Throwable ignored) { } }
            } else if (!specQ.isEmpty()) specQ.clear();
        }
    }

    /* 4.0b3 · lo que lleva escrito la salida, lo que tarda en oírse y las fotos del visualizador esperando a su momento */
    private long outFrames;
    private volatile long latNow;
    private final ArrayDeque<Object[]> specQ = new ArrayDeque<>();
    /** Cuánto tarda en oírse lo que sale del motor ahora mismo (segundos). */
    public double latency() { return latNow / (double) rate; }
    /** 4.0b3 · Por dónde va lo que SE OYE (lo de position() menos lo que aún espera en la salida): para la barra, la letra
     *  y el ritmo de las luces. */
    public double heardPosition(int slot) { return slots[slot].posicion(latNow); }

    private volatile boolean mixingNow;
    /** 8.4 beta 16 · Si ahora mismo suenan dos canciones a la vez (un fundido o una mezcla): la mascota Nova se pone a los platos. */
    public boolean mezclando() { for (Slot s : slots) if (s.playing && s.dos) return true; return false; }
    private void process(float[] buf, int frames) {
        final float target = master * sleepGain;
        final boolean useEq = eqOn && !direct;
        final float p = useEq ? pre : 1f;
        final boolean limit = !direct || mixingNow;
        if (fadeReset) { fadeReset = false; fadeNow = fadeResetTo; }
        final float fg = fadeGoal, fs = fadeStep;
        for (int i = 0; i < frames; i++) {
            masterNow += (target - masterNow) * 0.0015f;
            if (fadeNow != fg) fadeNow = fadeNow < fg ? Math.min(fg, fadeNow + fs) : Math.max(fg, fadeNow - fs);
            float l = buf[2 * i] * p, r = buf[2 * i + 1] * p;
            if (useEq) for (Biquad b : eq) { l = b.l(l); r = b.r(r); }
            /* 3.7 · el limitador mira 3 ms por delante (el sonido sale con ese retraso, siempre el mismo): baja el volumen
               ANTES de que llegue el pico, así ningún pico se recorta en seco (antes, en los fundidos, crujía) */
            limiter.push(l, r, limit); l = limiter.outL; r = limiter.outR;
            final float fq = fadeNow * fadeNow;
            l *= masterNow * fq; r *= masterNow * fq;
            buf[2 * i] = l > 1f ? 1f : (l < -1f ? -1f : l);
            buf[2 * i + 1] = r > 1f ? 1f : (r < -1f ? -1f : r);
        }
        if (useEq) for (Biquad b : eq) b.glide();
        if (fadeNow == fadeGoal && fadeDone != null) { final Runnable r = fadeDone; fadeDone = null; new Thread(r, "nova-fundido").start(); }
    }

    private void emit(String type, int slot, String src, double pos, double dur, String msg) {
        try { listener.onEvent(type, slot, src, pos, dur, msg); } catch (Throwable ignored) { }
    }

    // ---------------------------------------------------------------- un plato
    /**
     * Una canción de la cola. xf: segundos de cambio para entrar en ella (0 = pegada, sin hueco); at: en qué segundo de
     * la anterior empieza el cambio (0 = al final); st: desde qué segundo empieza esta; g: su volumen igualado (NaN = el que haya).
     *
     * 9.0 · El cambio lo escribe el planificador (Mezcla.fade) como una PARTITURA y el motor solo la toca: lo que se piensa
     * es lo que se oye, y se puede probar entero en un ordenador (pruebas/mezcla/fundido.sh).
     */
    public static final class Item {
        public final String src; public final double xf, at, st; public final float g;
        /** El ritmo cuadrado (beatA y beatB a 0: sin cuadrar): la velocidad de esta respecto a la que suena, y las rejillas de pulsos de las dos. */
        public double rate = 1, gridA, beatA, gridB, beatB;
        /** Filas de seis: el segundo (de la que se va, contando desde at), cuánto se oye cada una (0…1: la que se va y la que
         *  entra), el paso alto y el paso bajo de la que se va y el paso alto de la que entra, en Hz (16 y 20000 = quitados).
         *  Sin partitura (null), un fundido suave. */
        public float[] pts;
        /** Segundos desde at hasta que empieza a sonar esta, y hasta que pasa a ser «la que suena» (−1: a la mitad). */
        public double wait, mark = -1;
        /** Dónde deja de oírse la que se va (0: no se sabe) y dónde empieza a oírse esta (−1: en st). */
        public double fin, sa = -1;
        /** El eco: en el segundo ecoT (desde at) la que se va se corta, y sus últimos ecoBeat segundos se repiten cada vez más bajo, empezando en ecoG. */
        public double ecoT = -1, ecoBeat, ecoG;
        /** 9.0 beta 2 · El truco con que se despide la que se va, con lo último que ha sonado de ella: 1 rodillo (repite el golpe que empieza en
         *  trS a trocitos cada vez más cortos: medio pulso, un cuarto y, el último pulso, un octavo), 2 freno (el plato se para) y 3 rebobina
         *  (el plato, hacia atrás). Empieza en el segundo trT (desde at), dura trD, y trP es su pulso. */
        public int truco; public double trT = -1, trD, trP, trS;
        public Item(String src, double xf, double at, double st, float g) { this.src = src; this.xf = Math.max(0, xf); this.at = at; this.st = Math.max(0, st); this.g = g; }
        public static Item plain(String src) { return new Item(src, 0, 0, 0, Float.NaN); }
    }
    /** El fundido suave de siempre: la nueva sube primero, la otra aguanta un poco y se va, y los graves cambian de manos en medio. */
    private static final float[] SUAVE = {
        0f, 1f, 0f, 16f, 20000f, 250f,   .3f, 1f, .5455f, 16f, 20000f, 250f,   .45f, .7857f, .8182f, 16f, 20000f, 250f,
        .55f, .6429f, 1f, 63.2f, 20000f, 63.2f,   .65f, .5f, 1f, 250f, 20000f, 16f,   1f, 0f, 1f, 250f, 20000f, 16f };
    private static float[] suave(double xf) { final float[] p = SUAVE.clone(); for (int i = 0; i < p.length; i += 6) p[i] *= (float) xf; return p; }
    private static float curva(double u) { return u >= 1 ? 1f : u <= 0 ? 0f : (float) Math.sin(u * Math.PI / 2); }

    /** Un trozo de sonido ya decodificado y a la frecuencia de salida, esperando a entrar en el anillo. */
    static final class Fifo {
        float[] buf = new float[16384]; int start, len;
        int frames() { return len; }
        void clear() { start = 0; len = 0; }
        void push(float[] src, int frames) {
            if (start + len + frames > buf.length / 2) {
                if (len + frames > buf.length / 2) { float[] nb = new float[(len + frames) * 4]; System.arraycopy(buf, start * 2, nb, 0, len * 2); buf = nb; }
                else System.arraycopy(buf, start * 2, buf, 0, len * 2);
                start = 0;
            }
            System.arraycopy(src, 0, buf, (start + len) * 2, frames * 2); len += frames;
        }
        float l(int i) { return buf[(start + i) * 2]; }
        float r(int i) { return buf[(start + i) * 2 + 1]; }
        void drop(int n) { n = Math.min(n, len); start += n; len -= n; if (len == 0) start = 0; }
    }

    /** 9.0 · Lo fuerte que se oye algo (sin contar lo más hondo de los graves): la media de los últimos 0,4 s. */
    private static final class Fuerza {
        private float bl, br; private double s; private int n; double p;
        void oye(float l, float r) { bl += (l - bl) * 0.0156f; br += (r - br) * 0.0156f; final float a = l - bl, b = r - br; s += a * a + b * b; n++; }
        void junta(int rate) { if (n > 0) { p += (s / n - p) * (1 - Math.exp(-n / (0.4 * rate))); s = 0; n = 0; } }
        void de(Fifo f, float g) { final int m = Math.min(4096, f.frames()); for (int i = 0; i < m; i++) oye(f.l(i) * g, f.r(i) * g); p = n > 0 ? s / n : 0; s = 0; n = 0; }
    }

    /**
     * Un plato. 9.0 · Cada vez que se pone una canción (o se vuelve a abrir la misma) hay una TOMA nueva, con su hilo, su
     * anillo y su cola: la de antes no se espera ni se corta. Lo que ya tenía descodificado (hasta 2 s) sigue sonando hasta que
     * la nueva tiene sonido de verdad, y entonces se va: así cambiar a mano o mover la barra nunca deja un silencio, aunque el
     * móvil tarde en abrir la canción.
     */
    private final class Slot {
        final int id;
        volatile boolean playing;
        volatile float volume = 1f, norm = 1f;
        volatile Toma toma;
        /** El volumen igualado de cada canción, con su nombre: el de una nunca se le pega a otra. */
        private final LinkedHashMap<String, Float> ganancias = new LinkedHashMap<String, Float>(32, .75f, true) {
            @Override protected boolean removeEldestEntry(java.util.Map.Entry<String, Float> e) { return size() > 24; }
        };

        Slot(int id) { this.id = id; }

        void gana(String src, float g) { synchronized (ganancias) { ganancias.put(src, clamp(g, 0f, 4f)); } }
        float gana(String src) { synchronized (ganancias) { final Float g = ganancias.get(src); return g == null ? 1f : g; } }

        /** Pone una canción desde un segundo. Si ya sonaba algo, se va en xf segundos cuando esta tenga sonido. */
        synchronized void carga(String src, double at, boolean play, double xf, List<Item> luego) {
            final Toma v = toma; final Punto p = v == null ? null : v.ring.punto;
            final Toma n = new Toma(src, Math.max(0, at), play && playing ? xf : 0, p != null && p.src.equals(src) ? p.durUs : 0);
            if (luego != null) n.cola.addAll(luego);
            toma = n; playing = play;
            if (v != null) v.deja();
            n.hilo.start();
        }
        synchronized void descarga() { final Toma v = toma; toma = null; playing = false; if (v != null) v.deja(); }
        synchronized void pon(boolean p) {
            final Toma t = toma;
            if (!p) { limpia = true; playing = false; return; }
            if (t == null || t.failed) return;
            if (t.eof && t.ring.available() == 0) carga(t.ring.punto.src, 0, true, 0, null);   // ya había acabado: otra vez desde el principio
            else playing = true;
        }
        synchronized void mueve(double pos) {
            final Toma t = toma; if (t == null) return; pos = Math.max(0, pos);
            /* si ya se estaban preparando las siguientes (o estaban entrando), se vuelve a abrir esta y se conservan todas, en orden */
            if (!t.mueve(pos, playing ? 0.12 : 0)) { final List<Item> resto = t.resto(); carga(t.ring.punto.src, pos, playing, 0.12, resto); }
        }
        double posicion(long atras) { final Toma t = toma; if (t == null) return 0; final Ring r = t.ring; return r.punto.en(r.leido() - atras, rate); }

        // ---- lo que sigue, hasta «Toma», solo lo toca el hilo de sonido
        private Ring suena;                 // lo que sonaba en el último trozo
        private boolean listo;              // ya tiene sonido y ha empezado a salir
        private double nivel, entra;        // cuánto ha entrado (0…1) y en cuántos segundos entra
        private float volNow = 1f;
        private volatile boolean limpia;    // en pausa no se queda nada a medias
        private boolean acabando;
        volatile boolean dos;               // suenan dos canciones a la vez (una mezcla)
        private final ArrayList<Cola> colas = new ArrayList<>();

        /** Lo que le quedaba por sonar a lo de antes. */
        private final class Cola {
            final Ring r; final float g; double u = 1;
            Cola(Ring r, float g) { this.r = r; this.g = g; }
            /** Suma un trozo, bajando «baja» por trama. false cuando ya no queda nada. */
            boolean suma(float[] mix, float[] tmp, int frames, double baja) {
                final int hay = r.available();
                if (hay < rate * 6 / 100) baja = Math.max(baja, u / Math.max(1, hay));   // se le acaba el sonido: que no haga «clic»
                final int n = r.read(tmp, frames);
                for (int i = 0; i < n; i++) { u = Math.max(0, u - baja); final float q = g * volNow * curva(u); mix[2 * i] += tmp[2 * i] * q; mix[2 * i + 1] += tmp[2 * i + 1] * q; }
                return n == frames && u > 0;
            }
        }

        /** Suma este plato al bloque (con su volumen). Devuelve si hay más de una cosa sonando. */
        boolean render(float[] mix, float[] tmp, int frames) {
            final Toma t = toma; if (t == null) return false;
            if (limpia) { limpia = false; colas.clear(); }
            final Ring r = t.ring;
            if (r != suena) {
                if (r.xf <= 0) colas.clear();
                else if (suena != null && nivel > 0 && suena.available() > 0) colas.add(new Cola(suena, curva(nivel)));
                if (colas.size() > 4) colas.remove(0);
                suena = r; listo = false; nivel = 0; dos = false;
            }
            final boolean ultimo = t.eof; final int hay = r.available();
            if (!listo && (hay >= 2048 || ultimo && hay > 0)) { listo = true; entra = colas.isEmpty() ? 0.005 : 0.35 * r.xf; }
            final double baja = listo || ultimo ? 1 / (Math.max(0.02, r.xf) * rate) : t.failed ? 1 / (0.3 * rate) : 0;
            boolean varias = false;
            for (int k = colas.size() - 1; k >= 0; k--) { varias = true; if (!colas.get(k).suma(mix, tmp, frames, baja)) colas.remove(k); }
            if (listo) {
                final int n = r.read(tmp, frames); final float tv = volume * norm; final double sube = 1 / (entra * rate);
                /* si el que descodifica no da abasto (un archivo por internet, el móvil ahogado), el sonido sale y vuelve con un
                   fundido mínimo, y espera a tener un poco guardado: un hueco limpio en vez de una ristra de chasquidos */
                final boolean seca = n < frames && !ultimo;
                for (int i = 0; i < n; i++) {
                    volNow += (tv - volNow) * 0.004f;
                    float q = volNow;
                    if (nivel < 1) { nivel = Math.min(1, nivel + sube); q *= curva(nivel); }
                    if (seca) q *= (n - i) / (float) n;
                    mix[2 * i] += tmp[2 * i] * q; mix[2 * i + 1] += tmp[2 * i + 1] * q;
                }
                if (seca) { listo = false; nivel = 0; }
                if (n > 0) avanza(t, r);
                if (r.space() >= rate / 2) t.despierta();
            }
            acabando = ultimo && r.available() == 0 && colas.isEmpty();
            if (t.failed && colas.isEmpty() && r.available() == 0) playing = false;
            return varias || dos;
        }

        /** Lo que pasa en las tramas que ya han salido: empieza otra canción, cambia la velocidad, suenan dos… */
        private void avanza(Toma t, Ring r) {
            final long va = r.leido(); Marca m;
            while ((m = r.toca(va)) != null) {
                if (m.p != null) r.punto = m.p;
                if (m.dos != 0) dos = m.dos > 0;
                if (m.it != null) { t.oida(m.it); emit("gapless", id, m.p.src, r.punto.en(va, rate), m.p.durUs / 1e6, null); }
            }
        }

        void afterBlock() {
            final Toma t = toma;
            if (!acabando || t == null || t.dicha || t.ring != suena) return;
            t.dicha = true; acabando = false; playing = false;
            emit("ended", id, suena.punto.src, posicion(0), suena.punto.durUs / 1e6, null);
        }

        // ---------------------------------------------------------------- una toma
        private final class Toma implements Runnable {
            final Thread hilo; private final String primera;
            /** Lo que tocan a la vez la app, el hilo de sonido y el que descodifica va con este cerrojo (siempre un momento). */
            private final Object cambio = new Object();
            volatile Ring ring;
            volatile boolean viva = true, eof, failed;
            boolean dicha;
            private volatile boolean mover; private double moverA;
            private boolean cruzando;                                      // hay un cambio a medias
            private final ArrayDeque<Item> cola = new ArrayDeque<>();      // las siguientes
            private final ArrayDeque<Item> dentro = new ArrayDeque<>();    // las que ya están en el anillo (o entrando) pero aún no se oyen
            private Abierta lista;

            Toma(String src, double at, double xf, long durUs) {
                primera = src; ring = new Ring(rate * 2, xf, new Punto(src, durUs, 0, at, 1, at)); mover = at > 0; moverA = at;
                hilo = new Thread(this, "orbita-plato-" + id); hilo.setPriority(Thread.MAX_PRIORITY);
            }

            void deja() { viva = false; hilo.interrupt(); }
            /** Mueve la barra sin volver a abrir la canción. false si ya se preparaba la siguiente (o si ya se había leído entera). */
            boolean mueve(double pos, double xf) {
                synchronized (cambio) {
                    if (!viva || eof || failed || cruzando || !dentro.isEmpty()) return false;
                    final Punto p = ring.punto;
                    ring = new Ring(rate * 2, xf, new Punto(p.src, p.durUs, 0, pos, 1, pos)); moverA = pos; mover = true;
                }
                despierta(); return true;
            }
            List<Item> resto() { synchronized (cambio) { final ArrayList<Item> l = new ArrayList<>(dentro); l.addAll(cola); return l; } }
            void oida(Item it) { synchronized (cambio) { dentro.removeFirstOccurrence(it); } }
            /** Las siguientes, en orden. Las que ya están dentro no se repiten. */
            void cola(List<Item> l) {
                synchronized (cambio) {
                    cola.clear(); if (l != null) for (Item x : l) if (x != null && x.src != null && !x.src.isEmpty()) cola.add(x);
                    for (Item d : dentro) if (!cola.isEmpty() && cola.peek().src.equals(d.src)) { final Item x = cola.poll(); if (!Float.isNaN(x.g)) gana(x.src, x.g); }
                }
            }
            private Item siguiente() { synchronized (cambio) { return cola.peek(); } }
            private void quita(Item it) { synchronized (cambio) { if (cola.peek() == it) cola.poll(); } }
            /** Se queda con la siguiente para hacer el cambio. false si justo ahora se ha movido la barra o ha cambiado la cola. */
            private boolean coge(Item it, Ring r) {
                synchronized (cambio) {
                    if (mover || ring != r || cola.peek() != it) return false;
                    cola.poll(); dentro.add(it); cruzando = true; if (!Float.isNaN(it.g)) gana(it.src, it.g);
                    return true;
                }
            }

            /* 8.4 beta 16 · con el depósito lleno (2 s de música), el que descodifica duerme hasta que se ha gastado medio segundo,
               y entonces lo repone de una vez: el móvil descansa. */
            private final Object hueco = new Object();
            private volatile boolean duerme;
            private void lleno(Ring r) throws InterruptedException {
                synchronized (hueco) {
                    duerme = true;
                    try { while (viva && running && !mover && ring == r && r.space() < rate / 2) hueco.wait(3000); } finally { duerme = false; }
                }
            }
            void despierta() { if (duerme) synchronized (hueco) { hueco.notifyAll(); } }

            // ---- la siguiente, abierta con tiempo
            /** Se abre en su propio hilo 15 segundos antes de hacer falta: una tarjeta de memoria lenta o un archivo por internet tardan, y no se debe notar. */
            private final class Abierta implements Runnable {
                final String src; final double st; Decoder d; volatile boolean hecha; private boolean tirada;
                Abierta(String src, double st) { this.src = src; this.st = st; }
                @Override public void run() {
                    Decoder x = null;
                    try { x = factory.open(src); if (st > 0.0005) x.seekUs((long) (st * 1e6)); } catch (Throwable e) { cierra(x); x = null; }
                    synchronized (this) { if (tirada) cierra(x); else d = x; hecha = true; }
                    despierta();
                }
                synchronized void tira() { tirada = true; cierra(d); d = null; }
            }
            private Abierta prepara(Item it, double st) {
                if (lista != null && !lista.src.equals(it.src)) suelta();
                if (lista == null) { lista = new Abierta(it.src, st); final Thread h = new Thread(lista, "orbita-abre-" + id); h.setPriority(Thread.MAX_PRIORITY - 1); h.start(); }
                return lista;
            }
            private void suelta() { if (lista != null) { lista.tira(); lista = null; } }
            private Pista estrena(Item it, double st, Resampler sigue) throws Exception {
                final Abierta l = lista; lista = null; final Pista b = new Pista(it.src, l.d, gana(it.src));
                if (Math.abs(l.st - st) > 0.0005) b.d.seekUs((long) (st * 1e6));
                b.pos = st; if (sigue != null && sigue.rate() == b.d.sampleRate()) b.rs = sigue;
                return b;
            }

            // ---- una canción que se está leyendo
            private final class Pista {
                final String src; final Decoder d; final double dur; final Fifo f = new Fifo(); final Fuerza fuerza = new Fuerza();
                Resampler rs; Stretch ts;
                double pos, vel = 1, vuelve;      // por qué segundo de su archivo va, a qué velocidad y cuánto se acerca a la suya en cada trama
                boolean leida; float g;
                double entra = 1, sube;           // (para entrar sin mezcla: cuánto ha entrado y cuánto sube en cada trama)
                double callada;                   // segundos seguidos sin oírse nada
                Pista(String src, Decoder d, float g) { this.src = src; this.d = d; this.g = g; dur = d.durationUs() / 1e6; }
                boolean acabada() { return leida && f.frames() == 0; }
                /** Lee hasta tener n tramas (o hasta el final). false si ahora mismo no hay nada que leer. */
                boolean llena(int n) throws Exception {
                    while (!leida && f.frames() < n) {
                        final int ch = Math.max(1, d.channels());
                        if (rs == null || rs.rate() != d.sampleRate()) { rs = new Resampler(d.sampleRate(), rate); if (ts == null) rs.setSpeed(vel); }
                        final int k = d.read(in, Math.min(4096, in.length / ch));
                        if (k == 0) return f.frames() > 0;
                        if (k < 0) { leida = true; if (ts != null) { final float[] o = ts.flush(); if (ts.outFrames() > 0) f.push(o, ts.outFrames()); } break; }
                        final float[] o = rs.process(toStereo(in, k, ch), k);
                        if (ts != null) { final float[] s = ts.process(o, rs.outFrames()); if (ts.outFrames() > 0) f.push(s, ts.outFrames()); } else f.push(o, rs.outFrames());
                    }
                    return true;
                }
                void salta(double a) throws Exception {
                    d.seekUs((long) (a * 1e6)); f.clear(); leida = false; pos = a; ts = null; if (rs != null) rs.reset(); corre(1); vuelve = 0; callada = 0; entra = 1;
                }
                void corre(double v) { vel = v; if (ts != null) ts.setTempo(v); else if (rs != null) rs.setSpeed(v); }
                void gasta(int m) { f.drop(m); pos += m * vel / rate; }
                /** El volumen igualado se mueve hacia el que toca, 3 dB por segundo como mucho. */
                float iguala(int m) {
                    final float meta = gana(src); if (g == meta) return g;
                    final double k = Math.pow(10, 3.0 / 20 * m / rate);
                    return g = (float) (meta > g ? Math.min(meta, Math.max(g, 0.001) * k) : Math.max(meta, g / k));
                }
                /** Después de una mezcla con el ritmo cuadrado, vuelve a su velocidad: en 32 s si no cambia el tono, en 16 si cambia (muy poco). */
                void vuelveAlSuyo() { if (Math.abs(vel - 1) > 1e-4) vuelve = (1 - vel) / ((ts != null ? 32.0 : 16.0) * rate); else corre(1); }
            }

            private final float[] in = new float[4096 * 8];
            private float[] sale = new float[4096 * 2], estereo = new float[0];
            private float[] toStereo(float[] de, int frames, int ch) {
                if (ch == 2) return de;
                if (estereo.length < frames * 2) estereo = new float[frames * 2];
                for (int i = 0; i < frames; i++) { estereo[2 * i] = de[i * ch]; estereo[2 * i + 1] = de[i * ch + (ch == 1 ? 0 : 1)]; }
                return estereo;
            }

            // ---- las marcas del anillo
            private long anclaF = Long.MIN_VALUE / 4; private double anclaV = 1, desde;
            /** «Aquí empieza esta canción». */
            private void empieza(Ring r, Item it, Pista p) {
                desde = p.pos; anclaV = p.vel; anclaF = r.escrito();
                r.marca(new Marca(r.escrito(), new Punto(p.src, p.d.durationUs(), r.escrito(), p.pos, p.vel, p.pos), it, 0));
            }
            /** 6.2 · Un «ancla»: a partir de aquí, lo que suena va por este segundo y a esta velocidad (así la barra, la letra y las
             *  luces no se despistan). Solo hace falta con la velocidad cambiada (cada 1/8 s) y una vez más al volver a la normal. */
            private void ancla(Ring r, Pista p) {
                final long w = r.escrito(); if (p.vel == 1 && anclaV == 1 || p.vel != 1 && Math.abs(p.vel - anclaV) < 0.002 && w - anclaF < rate / 8) return;
                anclaF = w; anclaV = p.vel;
                r.marca(new Marca(w, new Punto(p.src, p.d.durationUs(), w, p.pos, p.vel, desde), null, 0));
            }

            // ---- el hilo que descodifica: llena el anillo por delante de lo que suena y hace los cambios entre canciones
            @Override public void run() {
                Pista a = null; Cruce x = null; double alFinal = -1;   // (≥ 0: la que tocaba no se pudo abrir; la de después entra suave antes de ese segundo)
                try {
                    if (!viva) return;
                    a = new Pista(primera, factory.open(primera), gana(primera));
                    synchronized (cambio) { final Punto p = ring.punto; ring.punto = new Punto(p.src, a.d.durationUs(), p.f, p.pos, p.v, p.de); desde = p.de; a.pos = p.pos; }
                    if (viva) emit("loaded", id, primera, a.pos, a.dur, null);
                    while (viva && running) {
                        final Ring r; double to = Double.NaN;
                        synchronized (cambio) { r = ring; if (mover) { mover = false; to = moverA; } }
                        if (!Double.isNaN(to)) {
                            a.salta(to); desde = to; anclaV = 1; anclaF = Long.MIN_VALUE / 4; alFinal = -1;
                            if (viva) emit("seeked", id, a.src, to, a.dur, null);
                            continue;
                        }
                        final int cabe = r.space();
                        if (cabe < 256) { lleno(r); continue; }
                        if (x != null) {
                            if (!x.toca(r, cabe)) Thread.sleep(1);
                            if (x.hecho) { a = x.b; x = null; synchronized (cambio) { cruzando = false; } }
                            continue;
                        }

                        // ¿toca ya pasar a la siguiente? (en segundos del archivo de esta)
                        final Item nx = siguiente(); double at = -1, fin = a.dur; boolean suave = alFinal >= 0;
                        if (nx != null && !a.leida) {
                            if (suave) { fin = alFinal; at = Math.max(0.01, fin - 4); }
                            else if (nx.xf > 0.05) {
                                if (nx.fin > 0) fin = a.dur > 0 ? Math.min(nx.fin, a.dur) : nx.fin;
                                at = nx.at > 0 ? nx.at : fin > 0 ? Math.max(0.01, fin - nx.xf) : -1;
                                /* si ya se ha pasado el momento (se ha movido la barra, o la siguiente ha tardado en abrirse), nada de
                                   prisas: la canción sigue hasta casi su final y ahí entra la otra, suave */
                                if (at > 0 && a.pos > at + 0.25) { suave = true; at = Math.max(0.01, fin - 4); }
                                // sin analizar no se sabe dónde deja de oírse: si lleva un segundo callada, ya
                                if (nx.fin <= 0 && a.callada >= 1 && a.dur > 0 && a.pos > a.dur - 20) { suave = true; at = 0.01; fin = a.pos; }
                            } else at = nx.at > 0 ? nx.at : -1;
                        }
                        if (nx != null) { final double falta = (at > 0 ? at : a.dur > 0 ? a.dur : a.pos) - a.pos; if (falta < 15 || a.leida) prepara(nx, suave && nx.sa >= 0 ? nx.sa : nx.st); }
                        if (at > 0 && a.pos >= at - 1e-6 && lista.hecha) {
                            if (lista.d == null) { suelta(); quita(nx); if (nx.xf > 0.05) alFinal = fin; continue; }   // no se puede abrir: la de después
                            if (nx.xf <= 0.05 && !suave) { a.leida = true; a.f.clear(); }                              // un corte seco: esta acaba aquí
                            else if (coge(nx, r)) {
                                x = new Cruce(a, nx, at, fin, suave); alFinal = -1;
                                r.marca(new Marca(r.escrito(), null, null, 1));
                                continue;
                            } else continue;
                        }
                        if (!a.llena(2048)) { Thread.sleep(2); continue; }
                        if (a.f.frames() > 0) {
                            int m = Math.min(Math.min(a.f.frames(), cabe), a.vuelve != 0 ? 1024 : 4096);
                            if (at > a.pos) m = (int) Math.max(1, Math.min(m, Math.ceil((at - a.pos) * rate / a.vel)));
                            solo(a, r, m, nx != null && nx.xf <= 0.05 ? at : -1);
                            continue;
                        }

                        // se acabó esta: la siguiente, pegada
                        if (nx == null) {
                            /* 3.6 · aún no hay siguiente: mientras suena lo ya escrito (hasta 2 s) se espera, por si llega la lista (la
                               app despertando, repetir una, otra vuelta de la lista) */
                            synchronized (cambio) { if (mover || !cola.isEmpty()) continue; if (r.available() <= rate / 20) { eof = true; return; } }
                            Thread.sleep(15); continue;
                        }
                        if (lista == null) continue;   // (9.0 · se ha acabado mucho antes de lo que decía: la siguiente ni se había empezado a abrir)
                        if (!lista.hecha) { Thread.sleep(4); continue; }
                        if (lista.d == null) { suelta(); quita(nx); continue; }
                        if (!coge(nx, r)) continue;
                        final boolean pegada = nx.xf <= 0.05 && nx.at <= 0;
                        final Pista b = estrena(nx, !pegada && nx.sa >= 0 && nx.xf > 0.05 ? nx.sa : nx.st, pegada && a.vel == 1 && a.ts == null ? a.rs : null);
                        if (!pegada || b.pos > 0) { b.entra = 0; b.sube = 1 / ((nx.xf > 0.05 ? 0.15 : 0.005) * rate); }
                        cierra(a.d); a = b; alFinal = -1; empieza(r, nx, a);
                        synchronized (cambio) { cruzando = false; }
                    }
                } catch (InterruptedException e) {
                    // cambio de canción
                } catch (Throwable t) {
                    if (viva && toma == this) { failed = true; emit("error", id, a == null ? primera : a.src, posicion(0), a == null ? 0 : a.dur, String.valueOf(t.getMessage())); }
                } finally {
                    if (a != null) cierra(a.d);
                    if (x != null) cierra(x.b.d);
                    suelta();
                }
            }

            /** Escribe m tramas de una canción que suena sola. corte: dónde se cambia en seco (−1: en ningún sitio). */
            private void solo(Pista a, Ring r, int m, double corte) {
                final float g0 = a.g, g1 = a.iguala(m); float pico = 0;
                for (int i = 0; i < m; i++) {
                    float q = g0 + (g1 - g0) * i / m;
                    if (a.entra < 1) { a.entra = Math.min(1, a.entra + a.sube); q *= curva(a.entra); }
                    if (corte > 0) { final double c = (corte - a.pos) * rate / a.vel - i; if (c < rate / 100) q *= (float) Math.max(0, c / (rate / 100)); }
                    final float l = a.f.l(i) * q, d = a.f.r(i) * q; sale[2 * i] = l; sale[2 * i + 1] = d; a.fuerza.oye(l, d);
                    final float v = Math.max(Math.abs(l), Math.abs(d)); if (v > pico) pico = v;
                }
                a.fuerza.junta(rate); a.callada = pico < 0.0015f ? a.callada + m / (double) rate : 0;
                r.write(sale, m); a.gasta(m); ancla(r, a);
                if (a.vuelve != 0) {
                    double v = a.vel + a.vuelve * m; if (a.vuelve > 0 ? v >= 1 : v <= 1) { v = 1; a.vuelve = 0; }
                    a.corre(v);
                }
            }

            // ---------------------------------------------------------------- un cambio de canción
            /** El cambio a medias: las dos canciones y la partitura, por donde va (t: segundos de la que se va desde el principio del cambio). */
            private final class Cruce {
                final Pista a, b; final Item it; boolean hecho;
                private float[] p; private int fila; private double t, xf, espera, marca, ultima; private boolean marcada, cuadra;
                private final double rate0;
                // lo que dice la partitura ahora mismo, y por dónde va de verdad (nada cambia de golpe)
                private double ua, ub, ha, la, hb; private float gA = 1f, gB = 0f, h = 1f, dA, dB, dh, wA, wL, wB;
                private final Biquad hpA = new Biquad(), lpA = new Biquad(), hpB = new Biquad();
                private final Fuerza fa = new Fuerza(), fb = new Fuerza();
                // el eco: su memoria (el último pulso), por dónde se escribe, por dónde va y sus filtros
                private float[] ec; private int ecN, ecW, ecQ = -1; private float ecL, ecR; private final Biquad ecH = new Biquad(); private double ecoT = -1;
                // el truco: lo último de la que se va (hasta trN tramas), cuántas lleva guardadas, por dónde lee y cuántas lleva tocadas
                private int truco, trN; private float[] tr; private long trW, trQ; private double trR, trV, finA; private float tl, td; private final Biquad trH = new Biquad(), trL = new Biquad(); private final Fuerza ft = new Fuerza();

                Cruce(Pista a, Item it, double at, double fin, boolean suave) throws Exception {
                    this.a = a; this.it = it; double st = it.st;
                    if (suave) {
                        xf = Math.max(0.3, Math.min(4, fin - a.pos)); p = suave(xf); marca = xf / 2; if (it.sa >= 0) st = it.sa; rate0 = 1;
                    } else {
                        xf = it.xf; p = it.pts != null && it.pts.length >= 12 ? it.pts : suave(xf); espera = it.wait; marca = it.mark >= 0 ? Math.min(it.mark, xf) : xf / 2;
                        cuadra = it.beatA > 0 && it.beatB > 0; rate0 = cuadra ? it.rate : 1; t = Math.max(0, a.pos - at);
                        st += Math.max(0, t - espera) * rate0;   // (si llega un pelín tarde, la nueva también: no se descuadran)
                        final double antes = it.truco == 1 ? it.trT - it.trS : it.truco == 3 ? it.trD * 1.3 : 0;   // (lo que necesita de lo que ya ha sonado)
                        if (it.truco > 0 && it.trT > 0 && it.trD > 0.1 && t <= it.trT - antes) { truco = it.truco; trN = (int) ((Math.max(antes, it.trD) + 0.1) * rate); tr = new float[trN * 2]; trL.now(Biquad.LOWPASS, 5000, rate); }
                        if (it.ecoT > 0 && it.ecoBeat > 0.05 && t < it.ecoT) { ecoT = it.ecoT; ecN = (int) Math.round(it.ecoBeat * rate); ec = new float[ecN * 2]; ecH.now(Biquad.HIGHPASS, 250, rate); }
                    }
                    for (int i = 0; i < p.length; i += 6) if (p[i + 1] > 0.01f) ultima = i + 6 < p.length ? p[i + 6] : xf;
                    finA = truco == 2 ? it.trT + it.trD * 0.6 : ultima;   // (el plato que se para aún toca un poco más de canción)
                    b = estrena(it, st, null); final double v = cuadra ? rate0 * a.vel : 1;
                    if (Math.abs(v - 1) > 0.012) b.ts = new Stretch(rate);
                    b.corre(v); a.fuerza.junta(rate); fa.p = a.fuerza.p;
                }

                private void lee() {
                    while (fila + 12 <= p.length && p[fila + 6] <= t) fila += 6;
                    if (fila + 12 > p.length || t <= p[fila]) { ua = p[fila + 1]; ub = p[fila + 2]; ha = p[fila + 3]; la = p[fila + 4]; hb = p[fila + 5]; return; }
                    final int q = fila + 6; final double k = (t - p[fila]) / Math.max(1e-6, p[q] - p[fila]);
                    ua = p[fila + 1] + (p[q + 1] - p[fila + 1]) * k; ub = p[fila + 2] + (p[q + 2] - p[fila + 2]) * k;
                    ha = va(p[fila + 3], p[q + 3], k); la = va(p[fila + 4], p[q + 4], k); hb = va(p[fila + 5], p[q + 5], k);
                }
                private double va(float x, float y, double k) { return x == y ? x : x * Math.pow(y / x, k); }
                private float hacia(float w, boolean on) { final float k = 1f / (0.03f * rate); return on ? Math.min(1f, w + k) : Math.max(0f, w - k); }

                /** Toca un trocito del cambio (10 ms como mucho). false si ahora mismo no hay sonido que tocar. */
                boolean toca(Ring r, int cabe) throws Exception {
                    final boolean conA = t < Math.max(ultima, finA) + 0.02;
                    if (conA && !a.llena(480)) return false;
                    /* la que se va se ha acabado antes de lo previsto (el archivo dura menos de lo que dice): la nueva sube del todo en
                       0,4 s desde donde esté, sin esperar a la partitura */
                    if (a.acabada() && ultima - t > 0.5) {
                        lee();
                        if (ub < 0.95 || t < espera) {
                            p = new float[] { (float) t, 0f, (float) ub, 16f, 20000f, (float) hb, (float) (t + 0.4), 0f, 1f, 16f, 20000f, 16f };
                            fila = 0; xf = t + 0.4; espera = Math.min(espera, t); marca = Math.min(marca, t); ecoT = -1; ultima = finA = t; truco = 0;
                        }
                    }
                    final boolean conB = t >= espera - 1e-6;
                    if (conB && !b.llena(480)) return false;
                    if (conB && b.fuerza.p == 0 && fb.p == 0) { b.fuerza.de(b.f, b.g); fb.p = b.fuerza.p; }
                    if (conB && !marcada && t >= marca - 1e-6) { marcada = true; empieza(r, it, b); }
                    if (t >= xf - 1e-6 || conB && b.acabada()) { acaba(r); return true; }
                    int m = Math.min(cabe, 480);
                    if (conA && !a.acabada()) m = Math.min(m, a.f.frames());
                    if (conB) m = Math.min(m, b.f.frames());
                    m = hasta(m, espera); m = hasta(m, marca); m = hasta(m, xf); m = hasta(m, ecoT); if (truco > 0) m = hasta(m, it.trT);
                    if (m <= 0) return false;

                    final float ga0 = a.g, ga1 = conA ? a.iguala(m) : a.g, gb0 = b.g, gb1 = conB ? b.iguala(m) : b.g; final double paso = a.vel / rate, t0 = t;
                    final int quedaA = a.leida ? a.f.frames() : Integer.MAX_VALUE; final boolean eco = ecoT >= 0 && t >= ecoT - 1e-6, juega = truco > 0 && t >= it.trT - 1e-6;
                    for (int i = 0; i < m; i++) {
                        if ((i & 31) == 0) compas(t0 + i * paso, Math.min(32, m - i));
                        gA += dA; gB += dB; h += dh;
                        float al = 0, ar = 0, bl = 0, br = 0;
                        if (conA && i < a.f.frames()) {
                            float q = ga0 + (ga1 - ga0) * i / m; if (quedaA - i < 240) q *= (quedaA - i) / 240f;   // (si el archivo acaba en seco, sin «clic»)
                            al = a.f.l(i) * q; ar = a.f.r(i) * q; a.fuerza.oye(al, ar);
                            if (truco > 0 && (truco == 2 || !juega)) { final int w = (int) (trW++ % trN) * 2; tr[w] = al; tr[w + 1] = ar; }
                            if (ec != null && ecQ < 0 && !eco) { ec[2 * ecW] = al; ec[2 * ecW + 1] = ar; if (++ecW == ecN) ecW = 0; }
                            /* 4.0b3 · los filtros oyen la canción desde el principio y entran y salen mezclándose en 30 ms: sin chasquidos */
                            float fl = hpA.l(al), fr = hpA.r(ar); wA = hacia(wA, ha > 17); al += (fl - al) * wA; ar += (fr - ar) * wA;
                            fl = lpA.l(al); fr = lpA.r(ar); wL = hacia(wL, la < 19000); al += (fl - al) * wL; ar += (fr - ar) * wL;
                            fa.oye(al, ar);
                        }
                        if (conB) {
                            final float q = gb0 + (gb1 - gb0) * i / m; bl = b.f.l(i) * q; br = b.f.r(i) * q; b.fuerza.oye(bl, br);
                            final float fl = hpB.l(bl), fr = hpB.r(br); wB = hacia(wB, hb > 17); bl += (fl - bl) * wB; br += (fr - br) * wB;
                            fb.oye(bl, br);
                        }
                        final float qa = gA * h, qb = gB * h; sale[2 * i] = al * qa + bl * qb; sale[2 * i + 1] = ar * qa + br * qb;
                        if (juega) { truco(); final float q = h * (1 - gA); sale[2 * i] += tl * q; sale[2 * i + 1] += td * q; }
                        if (eco) eco(i);
                    }
                    r.write(sale, m);
                    if (conA && !a.acabada()) a.gasta(m); else a.pos += m * paso;
                    if (conB) b.gasta(m);
                    t = t0 + m * paso;
                    if (marcada) ancla(r, b); else ancla(r, a);
                    if (cuadra && conB && t < ultima) {
                        /* los pulsos de las dos, en fase (como un DJ que toca el plato): una corrección pequeña y suave */
                        double err = (a.pos - it.gridA) / it.beatA - (b.pos - it.gridB) / it.beatB; err -= Math.floor(err); if (err > 0.5) err -= 1;
                        final double quiere = rate0 * a.vel * (1 + Math.max(-0.008, Math.min(0.008, err * 0.12)));
                        b.corre(b.vel + (quiere - b.vel) * 0.12);
                    }
                    return true;
                }
                private int hasta(int m, double s) { return s > t + 1e-6 ? (int) Math.max(1, Math.min(m, Math.ceil((s - t) * rate / a.vel - 1e-6))) : m; }

                /** Cada 32 tramas: lo que pide la partitura y el margen (con las dos fuertes a la vez, bajan juntas lo justo para que no suene más fuerte que una sola). */
                private void compas(double s, int n) {
                    t = s; lee(); if (truco > 0 && t >= it.trT - 1e-6) { ua = 0; if (truco == 1) trH.now(Biquad.HIGHPASS, 20 * Math.pow(25, Math.min(1, (t - it.trT) / it.trD)), rate); }
                    if (ha > 17 || wA > 0) hpA.now(Biquad.HIGHPASS, Math.max(16, ha), rate); if (la < 19000 || wL > 0) lpA.now(Biquad.LOWPASS, Math.min(la, rate * 0.45), rate); if (hb > 17 || wB > 0) hpB.now(Biquad.HIGHPASS, Math.max(16, hb), rate);
                    a.fuerza.junta(rate); b.fuerza.junta(rate); fa.junta(rate); fb.junta(rate); ft.junta(rate);
                    final double S = gA * gA * fa.p + gB * gB * fb.p + (trQ > 0 ? ft.p : 0), T = 1.12 * Math.max(a.fuerza.p, b.fuerza.p); final float hq = S > T && S > 0 ? (float) Math.sqrt(T / S) : 1f, tope = 1f / (0.008f * rate);
                    dA = clamp((curva(ua) - gA) / n, -tope, tope); dB = clamp((curva(ub) - gB) / n, -tope, tope); dh = (hq - h) * (n / (0.05f * rate)) / n;
                }

                private void eco(int i) {
                    if (ecQ < 0) { ecQ = 0; ecL = ecR = 0; }
                    final int k = ecQ / ecN, j = ecQ % ecN; if (k > 5) return;
                    final int borde = rate / 200; final float e = (float) (it.ecoG * Math.pow(0.5, k)) * Math.min(1f, Math.min(j, ecN - 1 - j) / (float) borde), q = (float) (1 - Math.exp(-2 * Math.PI * 6000 * Math.pow(0.6, k) / rate));
                    final int o = ((ecW + j) % ecN) * 2; ecL += (ec[o] - ecL) * q; ecR += (ec[o + 1] - ecR) * q; ecQ++;
                    sale[2 * i] += ecH.l(ecL * e); sale[2 * i + 1] += ecH.r(ecR * e);
                }

                /** 9.0 beta 2 · Una trama del truco (en tl y td), leída de lo último que ha sonado de la que se va. */
                private void truco() {
                    if (trQ == 0) { trV = a.vel; trR = trW - 2; if (truco == 3) trH.now(Biquad.HIGHPASS, 150, rate); }
                    final double s = trQ++ * trV / rate, u = s / it.trD; float g;   // (segundos de la que se va, y cuánto lleva del truco)
                    if (u >= 1) { tl = td = 0; ft.oye(0, 0); return; }
                    if (truco == 1) {
                        final double x = s / it.trP, falta = it.trD / it.trP - x + 1e-7, corte = falta > 2 ? 0.5 : falta > 1 ? 0.25 : 0.125;
                        final double e = (corte - (falta - 1e-7) % corte) % corte, en = Math.min(e, corte - e) * it.trP;
                        trR = trW - (it.trT - it.trS - e * it.trP) * rate / trV; g = (float) Math.min(1, en / 0.003);
                    } else {
                        final double v = truco == 2 ? 1 - 0.65 * u - 0.35 * u * u : 3.2 * (u < 0.08 ? u / 0.08 : Math.pow((1 - u) / 0.92, 1.6));
                        if (truco == 2) trR += v; else trR -= v;
                        g = (float) Math.min(1, v * (truco == 2 ? 10 : 4));
                    }
                    final long k = (long) Math.floor(trR); if (k < 0 || k < trW - trN || k + 1 >= trW) { tl = td = 0; return; }
                    final int i = (int) (k % trN) * 2, j = (int) ((k + 1) % trN) * 2; final float f = (float) (trR - k);
                    tl = (tr[i] + (tr[j] - tr[i]) * f) * g; td = (tr[i + 1] + (tr[j + 1] - tr[i + 1]) * f) * g;
                    if (truco != 2) { tl = trH.l(tl); td = trH.r(td); }
                    if (truco == 3) { tl = trL.l(tl) * 0.63f; td = trL.r(td) * 0.63f; }
                    ft.oye(tl, td);
                }

                /** Hecho: la nueva sigue sola (y si iba acelerada o frenada, vuelve despacio a su velocidad). */
                private void acaba(Ring r) {
                    if (!marcada) { marcada = true; empieza(r, it, b); }
                    r.marca(new Marca(r.escrito(), null, null, -1));
                    b.g *= h * gB; b.vuelveAlSuyo(); cierra(a.d); hecho = true;
                }
            }
        }
    }
    private static void cierra(Decoder d) { if (d != null) try { d.close(); } catch (Throwable ignored) { } }

    // ---------------------------------------------------------------- piezas de sonido
    /** Por dónde va lo que suena: en la trama f del anillo, el segundo pos de la canción src, a velocidad v (y nunca antes de «de», donde empezó). */
    private static final class Punto {
        final String src; final long durUs, f; final double pos, v, de;
        Punto(String src, long durUs, long f, double pos, double v, double de) { this.src = src; this.durUs = durUs; this.f = f; this.pos = pos; this.v = v; this.de = de; }
        double en(long t, int rate) { return Math.max(de, pos + (t - f) * v / rate); }
    }
    /** Algo que pasa al llegar a una trama del anillo: por dónde va lo que suena, empieza otra canción (it), o empiezan (1) o dejan (−1) de sonar dos a la vez. */
    private static final class Marca {
        final long f; final Punto p; final Item it; final int dos;
        Marca(long f, Punto p, Item it, int dos) { this.f = f; this.p = p; this.it = it; this.dos = dos; }
    }
    /** Un anillo de muestras estéreo (un escritor y un lector) que sabe qué canción va en cada trama. */
    static final class Ring {
        private final float[] buf;
        private final int cap;
        private volatile long w, r;
        /** En cuántos segundos se va lo que sonaba antes que esto (0: ya). */
        final double xf;
        volatile Punto punto;
        private final ArrayDeque<Marca> marcas = new ArrayDeque<>();
        Ring(int frames, double xf, Punto p) { cap = frames; buf = new float[frames * 2]; this.xf = xf; punto = p; }
        int available() { return (int) (w - r); }
        int space() { return cap - available(); }
        long escrito() { return w; }
        long leido() { return r; }
        void marca(Marca m) { synchronized (marcas) { marcas.add(m); } }
        /** La siguiente marca, si ya ha salido la trama en la que va. */
        Marca toca(long va) { synchronized (marcas) { final Marca m = marcas.peek(); return m != null && m.f <= va ? marcas.poll() : null; } }
        void write(float[] src, int frames) {
            int p = (int) (w % cap), k = Math.min(frames, cap - p);
            System.arraycopy(src, 0, buf, p * 2, k * 2); if (frames > k) System.arraycopy(src, k * 2, buf, 0, (frames - k) * 2);
            w += frames;
        }
        int read(float[] dst, int frames) {
            final int n = Math.min(frames, available()), p = (int) (r % cap), k = Math.min(n, cap - p);
            System.arraycopy(buf, p * 2, dst, 0, k * 2); if (n > k) System.arraycopy(buf, 0, dst, k * 2, (n - k) * 2);
            r += n;
            return n;
        }
    }

    /** Cambio de frecuencia con un filtro de seno cardinal con ventana (32 puntos): limpio, sin «metal» ni pitidos. */
    static final class Resampler {
        private static final int TAPS = 32, PHASES = 512;
        private static final java.util.Map<Integer, float[][]> TABLES = new java.util.HashMap<>();
        private final float[][] table;
        private final int inRate, outRate;
        private double step;
        private double pos;          // posición en la entrada, relativa al historial
        private float[] hist = new float[TAPS * 2];   // las últimas TAPS tramas (estéreo)
        private float[] outBuf = new float[0];
        private int outFrames;
        private float[] work = new float[0];

        Resampler(int inRate, int outRate) {
            this.inRate = inRate; this.outRate = outRate;
            this.step = inRate / (double) outRate;
            /* al bajar la frecuencia, el filtro corta antes (si no, aparecerían pitidos) */
            double cutoff = 0.95 * Math.min(1.0, outRate / (double) inRate);
            int key = (int) Math.round(cutoff * 10000);
            synchronized (TABLES) { float[][] t = TABLES.get(key); if (t == null) { t = makeTable(cutoff); TABLES.put(key, t); } table = t; }
            reset();
        }
        int rate() { return inRate; }
        void setSpeed(double r) { step = inRate * Math.max(0.8, Math.min(1.25, r)) / (double) outRate; }
        int outFrames() { return outFrames; }
        void reset() { java.util.Arrays.fill(hist, 0f); pos = TAPS / 2.0; }

        private static float[][] makeTable(double cutoff) {
            float[][] t = new float[PHASES + 1][TAPS];
            for (int ph = 0; ph <= PHASES; ph++) {
                double frac = ph / (double) PHASES;
                double sum = 0;
                for (int k = 0; k < TAPS; k++) {
                    double x = k - (TAPS / 2 - 1) - frac;
                    double sinc = x == 0 ? 1 : Math.sin(Math.PI * x * cutoff) / (Math.PI * x * cutoff);
                    double wpos = (k - frac + 0.5) / TAPS;           // ventana de Blackman
                    double win = 0.42 - 0.5 * Math.cos(2 * Math.PI * wpos) + 0.08 * Math.cos(4 * Math.PI * wpos);
                    t[ph][k] = (float) (sinc * win);
                    sum += t[ph][k];
                }
                for (int k = 0; k < TAPS; k++) t[ph][k] /= (float) sum;
            }
            return t;
        }

        /** in: tramas estéreo; devuelve el búfer de salida (outFrames() tramas). */
        float[] process(float[] in, int frames) {
            if (inRate == outRate && step == 1.0) {
                if (outBuf.length < frames * 2) outBuf = new float[frames * 2];
                System.arraycopy(in, 0, outBuf, 0, frames * 2); outFrames = frames; return outBuf;
            }
            int total = TAPS + frames;
            if (work.length < total * 2) work = new float[total * 2];
            System.arraycopy(hist, 0, work, 0, TAPS * 2);
            System.arraycopy(in, 0, work, TAPS * 2, frames * 2);
            int maxOut = (int) Math.ceil(frames / step) + 4;
            if (outBuf.length < maxOut * 2) outBuf = new float[maxOut * 2];
            int n = 0;
            final double limit = total - TAPS / 2.0;
            while (pos < limit) {
                int ip = (int) Math.floor(pos);
                double frac = pos - ip;
                float[] co = table[(int) Math.round(frac * PHASES)];
                int base = ip - (TAPS / 2 - 1);
                float l = 0, r = 0;
                for (int k = 0; k < TAPS; k++) {
                    int j = base + k;
                    if (j < 0 || j >= total) continue;
                    float c = co[k];
                    l += work[2 * j] * c; r += work[2 * j + 1] * c;
                }
                outBuf[2 * n] = l; outBuf[2 * n + 1] = r; n++;
                pos += step;
            }
            pos -= frames;
            System.arraycopy(work, frames * 2, hist, 0, TAPS * 2);
            outFrames = n;
            return outBuf;
        }
    }

    /**
     * 6.2 · Cambia la velocidad SIN cambiar el tono (WSOLA, lo que hacen los programas de DJ). El sonido se corta en
     * tramos de 70 ms; cada tramo nuevo se busca, a ±8 ms de donde le toca, en el punto que mejor encaja con el final
     * del anterior, y los dos se funden en 10 ms. A velocidad 1 los tramos van seguidos: sale exactamente lo que entra.
     * La salida n corresponde a la entrada n·velocidad (±8 ms como mucho, sin que el error se acumule).
     */
    static final class Stretch {
        private final int S, O, H;          // tramo, solape y media ventana de búsqueda (en tramas)
        private double tempo = 1;
        private float[] buf = new float[0]; // lo que ha entrado y aún hace falta (estéreo)
        private int len;                    // tramas en buf
        private double pos;                 // dónde le tocaría empezar al tramo siguiente (en buf)
        private int last = -1;              // dónde empezó el tramo anterior (en buf)
        private final float[] tail;         // las O tramas del final del tramo anterior (para el solape)
        private boolean first = true, done;
        private float[] outBuf = new float[0];
        private int outFrames;

        Stretch(int rate) {
            S = Math.max(64, (int) Math.round(0.070 * rate));
            O = Math.max(16, (int) Math.round(0.010 * rate));
            H = Math.max(8, (int) Math.round(0.008 * rate));
            tail = new float[O * 2];
        }
        void setTempo(double t) { tempo = Math.max(0.8, Math.min(1.25, t)); }
        /** 8.4 beta 14 · Para el modo práctica del karaoke: más lento (hasta la mitad) o más deprisa (hasta el doble). */
        void setTempoLibre(double t) { tempo = Math.max(0.5, Math.min(2.0, t)); }
        double tempo() { return tempo; }
        int outFrames() { return outFrames; }

        /** in: tramas estéreo; devuelve el búfer de salida (outFrames() tramas, puede ser 0). */
        float[] process(float[] in, int frames) {
            outFrames = 0;
            if (done) return outBuf;
            if ((len + frames) * 2 > buf.length) buf = java.util.Arrays.copyOf(buf, Math.max((len + frames) * 2, buf.length * 2));
            System.arraycopy(in, 0, buf, len * 2, frames * 2); len += frames;
            final int step = S - O;
            while (true) {
                int best;
                if (first) {
                    if (len < S) break;
                    best = 0;
                } else if (tempo == 1.0) {
                    best = last + step;                       // seguido: sin buscar, sale igual que entra
                    if (best + S > len) break;
                } else {
                    int p = (int) Math.floor(pos);
                    int lo = Math.max(0, p - H), hi = p + H;
                    if (hi + S > len) break;
                    best = search(lo, hi);
                }
                if (outBuf.length < (outFrames + step) * 2) outBuf = java.util.Arrays.copyOf(outBuf, Math.max((outFrames + step) * 2, outBuf.length * 2));
                int o = outFrames * 2;
                if (first) System.arraycopy(buf, 0, outBuf, o, step * 2);
                else {
                    for (int i = 0; i < O; i++) {
                        float u = (i + 0.5f) / O, v = 1f - u;
                        int b = (best + i) * 2;
                        outBuf[o + 2 * i] = tail[2 * i] * v + buf[b] * u;
                        outBuf[o + 2 * i + 1] = tail[2 * i + 1] * v + buf[b + 1] * u;
                    }
                    System.arraycopy(buf, (best + O) * 2, outBuf, o + O * 2, (S - 2 * O) * 2);
                }
                System.arraycopy(buf, (best + step) * 2, tail, 0, O * 2);
                outFrames += step;
                last = best; first = false;
                pos += step * tempo;
            }
            // lo que ya no hará falta, fuera
            if (!first) {
                int keep = Math.min((int) Math.floor(pos) - H, last + step);
                if (keep > 0) {
                    System.arraycopy(buf, keep * 2, buf, 0, (len - keep) * 2);
                    len -= keep; pos -= keep; last -= keep;
                }
            }
            return outBuf;
        }

        /** Dónde encaja mejor el tramo nuevo con el final del anterior: primero a saltos de 2, luego afinando. */
        private int search(int lo, int hi) {
            int best = lo; double bc = Double.NEGATIVE_INFINITY;
            for (int k = lo; k <= hi; k += 2) { double c = corr(k, 2); if (c > bc) { bc = c; best = k; } }
            int b0 = best; bc = Double.NEGATIVE_INFINITY;
            for (int k = Math.max(lo, b0 - 2); k <= Math.min(hi, b0 + 2); k++) { double c = corr(k, 1); if (c > bc) { bc = c; best = k; } }
            return best;
        }
        private double corr(int k, int every) {
            double num = 0, den = 1e-9;
            for (int i = 0; i < O; i += every) {
                float t = tail[2 * i] + tail[2 * i + 1];
                int b = (k + i) * 2; float c = buf[b] + buf[b + 1];
                num += t * c; den += c * c;
            }
            return num / Math.sqrt(den);
        }

        /** Al acabar la canción: el final del último tramo y lo que quedaba detrás, tal cual. Una sola vez. */
        float[] flush() {
            outFrames = 0;
            if (done) return outBuf;
            done = true;
            int from = first ? 0 : Math.min(len, last + S);
            int n = (first ? 0 : O) + Math.max(0, len - from);
            if (outBuf.length < n * 2) outBuf = new float[n * 2];
            int o = 0;
            if (!first) { System.arraycopy(tail, 0, outBuf, 0, O * 2); o = O; }
            if (len > from) System.arraycopy(buf, from * 2, outBuf, o * 2, (len - from) * 2);
            outFrames = n; len = 0;
            return outBuf;
        }
    }

    /** Un filtro del ecualizador (fórmulas de Robert Bristow-Johnson, las mismas que usa el navegador). */
    static final class Biquad {
        static final int PEAKING = 0, LOWSHELF = 1, HIGHSHELF = 2, HIGHPASS = 3, LOWPASS = 4;
        double b0 = 1, b1, b2, a1, a2;
        double tb0 = 1, tb1, tb2, ta1, ta2;
        double l1, l2, r1, r2, lo1, lo2, ro1, ro2;
        boolean flat = true;

        void set(int type, double f, double q, double gainDb, int fs) {
            double[] c = coefs(type, f, q, gainDb, fs);
            b0 = tb0 = c[0]; b1 = tb1 = c[1]; b2 = tb2 = c[2]; a1 = ta1 = c[3]; a2 = ta2 = c[4];
            flat = gainDb == 0;
        }
        /** Cambia hacia los nuevos valores poco a poco (sin chasquidos al mover una banda). */
        void target(int type, double f, double q, double gainDb, int fs) {
            double[] c = coefs(type, f, q, gainDb, fs);
            tb0 = c[0]; tb1 = c[1]; tb2 = c[2]; ta1 = c[3]; ta2 = c[4];
            if (flat && gainDb != 0) { b0 = tb0; b1 = tb1; b2 = tb2; a1 = ta1; a2 = ta2; }
            flat = false;
        }
        void glide() {
            final double k = 0.2;
            b0 += (tb0 - b0) * k; b1 += (tb1 - b1) * k; b2 += (tb2 - b2) * k; a1 += (ta1 - a1) * k; a2 += (ta2 - a2) * k;
        }
        static double[] coefs(int type, double f, double q, double gainDb, int fs) {
            double A = Math.pow(10, gainDb / 40), w0 = 2 * Math.PI * Math.min(f, fs * 0.49) / fs, cs = Math.cos(w0), sn = Math.sin(w0);
            double b0, b1, b2, a0, a1, a2;
            if (type == HIGHPASS || type == LOWPASS) {
                double alpha = sn / (2 * q);
                if (type == HIGHPASS) { b0 = (1 + cs) / 2; b1 = -(1 + cs); b2 = (1 + cs) / 2; }
                else { b0 = (1 - cs) / 2; b1 = 1 - cs; b2 = (1 - cs) / 2; }
                a0 = 1 + alpha; a1 = -2 * cs; a2 = 1 - alpha;
            } else if (type == PEAKING) {
                double alpha = sn / (2 * q);
                b0 = 1 + alpha * A; b1 = -2 * cs; b2 = 1 - alpha * A; a0 = 1 + alpha / A; a1 = -2 * cs; a2 = 1 - alpha / A;
            } else {
                double alpha = sn / 2 * Math.sqrt(2), sa = 2 * Math.sqrt(A) * alpha;
                if (type == LOWSHELF) {
                    b0 = A * ((A + 1) - (A - 1) * cs + sa); b1 = 2 * A * ((A - 1) - (A + 1) * cs); b2 = A * ((A + 1) - (A - 1) * cs - sa);
                    a0 = (A + 1) + (A - 1) * cs + sa; a1 = -2 * ((A - 1) + (A + 1) * cs); a2 = (A + 1) + (A - 1) * cs - sa;
                } else {
                    b0 = A * ((A + 1) + (A - 1) * cs + sa); b1 = -2 * A * ((A - 1) + (A + 1) * cs); b2 = A * ((A + 1) + (A - 1) * cs - sa);
                    a0 = (A + 1) - (A - 1) * cs + sa; a1 = 2 * ((A - 1) - (A + 1) * cs); a2 = (A + 1) - (A - 1) * cs - sa;
                }
            }
            return new double[] { b0 / a0, b1 / a0, b2 / a0, a1 / a0, a2 / a0 };
        }
        double magnitude(double f, int fs) {
            double w = 2 * Math.PI * f / fs, c1 = Math.cos(w), s1 = Math.sin(w), c2 = Math.cos(2 * w), s2 = Math.sin(2 * w);
            double nr = b0 + b1 * c1 + b2 * c2, ni = -(b1 * s1 + b2 * s2), dr = 1 + a1 * c1 + a2 * c2, di = -(a1 * s1 + a2 * s2);
            return Math.sqrt((nr * nr + ni * ni) / (dr * dr + di * di));
        }
        /** Para los barridos de los fundidos: cambia ya (cada 10 ms), sin perder lo que lleva dentro. */
        void now(int type, double f, int fs) { double[] c = coefs(type, f, 0.707, 0, fs); b0 = tb0 = c[0]; b1 = tb1 = c[1]; b2 = tb2 = c[2]; a1 = ta1 = c[3]; a2 = ta2 = c[4]; flat = false; }
        void reset() { l1 = l2 = r1 = r2 = lo1 = lo2 = ro1 = ro2 = 0; }
        /** Deja pasar todo tal cual (pero sigue llevando la cuenta de lo que pasa, para entrar sin chasquido). */
        void identity() { b0 = tb0 = 1; b1 = tb1 = b2 = tb2 = a1 = ta1 = a2 = ta2 = 0; flat = true; }
        float l(float x) { double y = b0 * x + b1 * l1 + b2 * l2 - a1 * lo1 - a2 * lo2; l2 = l1; l1 = x; lo2 = lo1; lo1 = y; return (float) y; }
        float r(float x) { double y = b0 * x + b1 * r1 + b2 * r2 - a1 * ro1 - a2 * ro2; r2 = r1; r1 = x; ro2 = ro1; ro1 = y; return (float) y; }
    }

    /**
     * Limitador de seguridad con anticipación. 4.0b3: rehecho. El de la 3.7 bajaba el volumen demasiado tarde y, en el
     * último momento, lo ajustaba muestra a muestra: en los picos eso equivale a recortar la onda (sonaba «sucio» cuando
     * dos canciones fuertes se juntaban en un fundido). Ahora:
     *  1) cada muestra pide la ganancia que necesita para no pasar de -1 dB;
     *  2) se toma la menor de las que piden las muestras que vienen en los próximos 5 ms;
     *  3) baja al instante a ese valor y vuelve despacio (220 ms);
     *  4) esa curva se suaviza con una media de 5 ms.
     * Como el sonido sale con 5 ms de retraso, la media ya ha llegado abajo cuando el pico sale: nunca se pasa del umbral y
     * el volumen nunca da saltos de una muestra a otra. Sin trabajo (o apagado), la ganancia es exactamente 1.
     */
    static final class Limiter {
        private volatile float thr;
        private final float rel;
        private final int L;                         // muestras de anticipación (5 ms)
        private final float[] dl, dr, need;          // retraso (izquierda, derecha) y lo que pidió cada muestra
        private final long[] qi; private final float[] qv; private int qh, qt;   // mínimo de la ventana (cola monótona)
        private final double[] avg; private double sum;   // la media de los últimos L valores
        private long n;
        private float hold = 1f;
        float outL, outR;
        Limiter(int fs) { this(fs, -1f); }
        Limiter(int fs, float ceilDb) {
            thr = (float) Math.pow(10, ceilDb / 20.0);
            L = Math.max(32, Math.round(0.005f * fs));
            dl = new float[L]; dr = new float[L]; need = new float[L];
            qi = new long[L + 3]; qv = new float[L + 3];
            avg = new double[L];
            rel = (float) (1 - Math.exp(-1 / (0.22 * fs)));
            reset();
        }
        int delay() { return L; }
        /** El techo, en dB (‑1 normalmente; ‑2 con Bluetooth). */
        void ceiling(float db) { thr = (float) Math.pow(10, db / 20.0); }
        int clamps;   // (pruebas) veces que hizo falta el seguro
        /** Al quedarse en silencio (pausa, fin): se vacía el retraso, para que nada de lo anterior salga al volver a sonar. */
        void reset() {
            java.util.Arrays.fill(dl, 0f); java.util.Arrays.fill(dr, 0f); java.util.Arrays.fill(need, 1f);
            java.util.Arrays.fill(avg, 1.0); sum = L; qh = qt = 0; hold = 1f;
        }
        /** Entra una muestra; sale (en outL/outR) la de hace L muestras, ya con su volumen. on=false: no pide bajar (y en
         *  cuanto termina lo que estaba bajando, pasa tal cual: ganancia 1 exacta). */
        void push(float l, float r, boolean on) {
            final int w = (int) (n % L);
            float pk = Math.max(Math.abs(l), Math.abs(r));
            float want = on && pk > thr ? thr / pk : 1f;
            float ol = dl[w], or = dr[w], oNeed = need[w];
            dl[w] = l; dr[w] = r; need[w] = want;
            // el mínimo de lo que piden las L+1 últimas muestras (la que sale ahora y las L que vienen detrás)
            final int cap = qi.length;
            while (qh != qt && qv[(qt - 1 + cap) % cap] >= want) qt = (qt - 1 + cap) % cap;
            qi[qt] = n; qv[qt] = want; qt = (qt + 1) % cap;
            while (qh != qt && qi[qh] < n - L) qh = (qh + 1) % cap;
            float h = qh != qt ? qv[qh] : 1f;
            // baja al instante, sube despacio
            if (h < hold) hold = h; else { hold += (h - hold) * rel; if (hold > 0.99995f) hold = 1f; }
            // media de L: suave, y cuando el pico sale ya ha llegado abajo
            final int k = (int) (n % L);
            sum += hold - avg[k]; avg[k] = hold;
            float g = (float) (sum / L);
            if (g > 0.99995f) g = 1f;
            if (g > oNeed) { g = oNeed; clamps++; }   // (seguro: con lo anterior no llega a pasar)
            outL = ol * g; outR = or * g;
            n++;
            if ((n & 0xFFFF) == 0) { double t = 0; for (double v : avg) t += v; sum = t; }   // sin errores que se acumulen
        }
    }

    /** Lo que ve el visualizador: 256 bandas como las del navegador (de -100 a -30 dB, suavizadas) y la forma de la onda. */
    static final class Spectrum {
        private final float[] win = new float[512], hist = new float[512], smooth = new float[256];
        private int n;
        Spectrum(int fs) { for (int i = 0; i < 512; i++) win[i] = (float) (0.5 - 0.5 * Math.cos(2 * Math.PI * i / 511)); }
        void push(float[] st, int frames) {
            for (int i = 0; i < frames; i++) { hist[n] = (st[2 * i] + st[2 * i + 1]) * 0.5f; n = (n + 1) & 511; }
        }
        byte[] bins() {
            double[] re = new double[512], im = new double[512];
            for (int i = 0; i < 512; i++) re[i] = hist[(n + i) & 511] * win[i];
            fft(re, im);
            byte[] out = new byte[776];   // 256 bandas + 512 de onda + 8 de instrumentos (3.9)
            for (int k = 0; k < 256; k++) {
                double mag = Math.sqrt(re[k] * re[k] + im[k] * im[k]) / 512;
                smooth[k] = (float) (0.8 * smooth[k] + 0.2 * mag);
                double db = 20 * Math.log10(smooth[k] + 1e-12);
                int v = (int) Math.round((db + 100) / 70 * 255);
                out[k] = (byte) Math.max(0, Math.min(255, v));
            }
            /* y la forma de la onda (para el estilo «Ondas»): 512 muestras, 128 = silencio */
            for (int i = 0; i < 512; i++) { int v = Math.round(128 + hist[(n + i) & 511] * 127); out[256 + i] = (byte) Math.max(0, Math.min(255, v)); }
            return out;
        }
        private static void fft(double[] re, double[] im) {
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
                        int a = i + k, b = a + len / 2;
                        double xr = re[b] * cr - im[b] * ci, xi = re[b] * ci + im[b] * cr;
                        re[b] = re[a] - xr; im[b] = im[a] - xi; re[a] += xr; im[a] += xi;
                        double t = cr * wr - ci * wi; ci = cr * wi + ci * wr; cr = t;
                    }
                }
            }
        }
    }

    /**
     * 3.9 · Lo que suena, por instrumentos, para las luces: bombo (graves de menos de 110 Hz), bajo (60-250 Hz),
     * caja (1,5-5 kHz), voz (300-3400 Hz) y platillos (más de 7 kHz). Cada uno con su envolvente, y los golpes
     * (cuando su energía salta por encima de la media de los últimos 0,35 s). Ocho bytes: bombo, bajo, caja, voz,
     * platillos, nivel (de 0 a 255, de -60 a 0 dB) y los golpes desde el último envío (1 bombo, 2 caja, 4 platillos).
     */
    static final class Bands {
        private final Biquad kLp = new Biquad(), kLp2 = new Biquad(), bHp = new Biquad(), bLp = new Biquad(), sHp = new Biquad(), sLp = new Biquad(),
            vHp = new Biquad(), vLp = new Biquad(), hHp = new Biquad();
        private final float att, rel, slow, relK;
        private final int fs;
        private float eK, eB, eS, eV, eH, eL, aK, aS, aH;
        private long n, lastK = -1_000_000, lastS = -1_000_000, lastH = -1_000_000;
        private volatile int flags;
        Bands(int fs) {
            this.fs = fs;
            kLp.set(Biquad.LOWPASS, 110, 0.707, 0, fs); kLp2.set(Biquad.LOWPASS, 110, 0.707, 0, fs);
            bHp.set(Biquad.HIGHPASS, 60, 0.707, 0, fs); bLp.set(Biquad.LOWPASS, 250, 0.707, 0, fs);
            sHp.set(Biquad.HIGHPASS, 1500, 0.707, 0, fs); sLp.set(Biquad.LOWPASS, 5000, 0.707, 0, fs);
            vHp.set(Biquad.HIGHPASS, 300, 0.707, 0, fs); vLp.set(Biquad.LOWPASS, 3400, 0.707, 0, fs);
            hHp.set(Biquad.HIGHPASS, 7000, 0.707, 0, fs);
            att = (float) (1 - Math.exp(-1 / (0.004 * fs))); rel = (float) (1 - Math.exp(-1 / (0.10 * fs)));
            relK = (float) (1 - Math.exp(-1 / (0.16 * fs))); slow = (float) (1 - Math.exp(-1 / (0.35 * fs)));
        }
        private float env(float e, float x, float r) { return e + (x - e) * (x > e ? att : r); }
        void push(float[] st, int frames) {
            for (int i = 0; i < frames; i++) {
                float x = (st[2 * i] + st[2 * i + 1]) * 0.5f;
                float k = Math.abs(kLp2.l(kLp.l(x))), b = Math.abs(bLp.l(bHp.l(x))), sn = Math.abs(sLp.l(sHp.l(x))), v = Math.abs(vLp.l(vHp.l(x))), h = Math.abs(hHp.l(x));
                eK = env(eK, k, relK); eB = env(eB, b, rel); eS = env(eS, sn, rel); eV += (v - eV) * slow * 4; eH = env(eH, h, rel); eL += (Math.abs(x) - eL) * slow * 4;
                aK += (eK - aK) * slow; aS += (eS - aS) * slow; aH += (eH - aH) * slow;
                if ((n & 63) == 0) {
                    if (eK > aK * 1.45f && eK > 0.02f && n - lastK > fs * 0.22) { flags |= 1; lastK = n; }
                    // la caja suena sobre todo entre 1,5 y 5 kHz; un platillo, mucho más arriba (así no se confunden)
                    if (eS > aS * 1.6f && eS > 0.01f && eS > eH * 0.6f && n - lastS > fs * 0.14) { flags |= 2; lastS = n; }
                    if (eH > aH * 1.6f && eH > 0.004f && eH > eS * 0.8f && n - lastH > fs * 0.07) { flags |= 4; lastH = n; }
                }
                n++;
            }
        }
        private static byte db(float e) { double d = 20 * Math.log10(e + 1e-7); return (byte) Math.max(0, Math.min(255, (int) Math.round((d + 60) / 60 * 255))); }
        void fill(byte[] out, int at) {
            if (out.length < at + 8) return;
            out[at] = db(eK); out[at + 1] = db(eB); out[at + 2] = db(eS); out[at + 3] = db(eV); out[at + 4] = db(eH); out[at + 5] = db(eL);
            out[at + 6] = (byte) flags; out[at + 7] = 0; flags = 0;
        }
    }

    private static float clamp(float v, float a, float b) { return v < a ? a : (v > b ? b : v); }
}
