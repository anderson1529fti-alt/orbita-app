package __PACKAGE__;

import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.RandomAccessFile;

/**
 * 8.3 beta 3 · El karaoke: la canción sin su voz.
 *
 * [separa] lee la canción entera, le quita la voz con el separador de voces (el mismo de los remix, por tandas de unos
 * 6 s con su contexto a cada lado) y la deja en dos archivos: la música (estéreo) y la voz (mono, para la «voz guía»),
 * los dos en 16 bits a 44,1 kHz. Los va escribiendo según separa, así que se puede cantar antes de que acabe.
 *
 * [Fuente] lo lee para sonar: la música más la voz guía (de 0 a 1, cambia suave) y, si se pide, en otro tono sin cambiar
 * el ritmo (más rápida y aguda, o más lenta y grave, y el ritmo de vuelta a su sitio: como hace el remix).
 *
 * Sin nada de Android: se prueba en el ordenador (pruebas/mezcla/karaoke.sh).
 */
public final class NovaKaraoke {
    static final int SR = 44100;
    /** El tono, como mucho tres semitonos arriba o abajo (el estirador va de 0,8 a 1,25 de velocidad). */
    static final int TONO_MAX = 3;

    private NovaKaraoke() { }

    /** Cómo va: tramas ya separadas (y escritas) de las que más o menos tiene la canción. Devuelve false para pararlo. */
    public interface Avance { boolean va(long hechas, long total); }

    /** Lo que ha salido al separar. */
    public static final class Hecho {
        public long frames;        // tramas de la música (y de la voz)
        public long ms;            // lo que ha tardado
        public int tandas;         // tandas del separador
        public double vozRms;      // cuánto canta (la voz que ha sacado, de media)
        public double musRms;      // y la música sin ella
    }

    // ---------------------------------------------------------------- separar
    /**
     * Le quita la voz a la canción entera: la música va a [inst] (estéreo) y la voz a [voz] (mono), en 16 bits, en el orden
     * en que suenan. Lo que se puede leer ya, en todo momento, es lo que dice [av] (lo escrito, ya en el archivo).
     */
    public static Hecho separa(NovaAudioEngine.Decoder dec, NovaRemix.Separator sp, File inst, File voz, Avance av) throws Exception {
        final int C = sp.ctx(), G = sp.block();
        final long t0 = System.nanoTime();
        final long total = Math.max(1, Math.round(dec.durationUs() / 1e6 * SR));
        Lector rd = new Lector(dec);
        float[] win = new float[(G + 2 * C) * 2];
        // (al principio, a la izquierda, silencio como contexto; luego lo que suena)
        int got = rd.pull(win, C, G + C);
        long have = got;                 // tramas de verdad que hay desde la posición t (la de win[C])
        Hecho h = new Hecho();
        double ev = 0, em = 0;
        byte[] bi = new byte[G * 4], bv = new byte[G * 2];
        try (OutputStream oi = new BufferedOutputStream(new FileOutputStream(inst), 1 << 16);
             OutputStream ov = new BufferedOutputStream(new FileOutputStream(voz), 1 << 16)) {
            long t = 0;
            while (have > 0) {
                float[] vo = sp.vocals(win);
                h.tandas++;
                int n = (int) Math.min(G, have);
                for (int i = 0; i < n; i++) {
                    float l = win[2 * (C + i)], r = win[2 * (C + i) + 1];
                    float vl = vo != null ? vo[2 * i] : 0f, vr = vo != null ? vo[2 * i + 1] : 0f;
                    float ml = l - vl, mr = r - vr, vm = (vl + vr) * 0.5f;
                    ev += vm * vm; em += (ml * ml + mr * mr) * 0.5;
                    pcm(bi, 4 * i, ml); pcm(bi, 4 * i + 2, mr); pcm(bv, 2 * i, vm);
                }
                oi.write(bi, 0, n * 4); ov.write(bv, 0, n * 2);
                oi.flush(); ov.flush();
                t += n;
                h.frames = t;
                if (av != null && !av.va(t, Math.max(total, t))) throw new InterruptedException("parado");
                if (n < G) break;
                // la ventana avanza una tanda: lo que era el centro y la derecha pasa a ser el contexto de la izquierda
                System.arraycopy(win, G * 2, win, 0, 2 * C * 2);
                java.util.Arrays.fill(win, 2 * C * 2, win.length, 0f);
                int more = rd.pull(win, 2 * C, G);
                // (lo que hay desde la nueva t: lo que quedaba de antes menos la tanda hecha, más lo leído)
                have = have - G + more;
            }
        }
        h.ms = (System.nanoTime() - t0) / 1_000_000;
        h.vozRms = Math.sqrt(ev / Math.max(1, h.frames));
        h.musRms = Math.sqrt(em / Math.max(1, h.frames));
        return h;
    }

    private static void pcm(byte[] b, int o, float v) {
        int s = Math.round(Math.max(-1f, Math.min(1f, v)) * 32767f);
        b[o] = (byte) s; b[o + 1] = (byte) (s >> 8);
    }

    /** Lee la canción ya a 44,1 kHz y en estéreo, tanto como se le pida (con silencio al final). */
    private static final class Lector {
        final NovaAudioEngine.Decoder dec; final int ch; final NovaAudioEngine.Resampler rs;
        final float[] dbuf, sbuf; float[] fifo = new float[SR * 2]; int fl; boolean eof;
        Lector(NovaAudioEngine.Decoder dec) {
            this.dec = dec; ch = Math.max(1, dec.channels());
            rs = dec.sampleRate() == SR ? null : new NovaAudioEngine.Resampler(dec.sampleRate(), SR);
            dbuf = new float[2048 * ch]; sbuf = new float[2048 * 2];
        }
        /** Pone en dst (desde la trama at) hasta n tramas; devuelve cuántas había de verdad. */
        int pull(float[] dst, int at, int n) throws Exception {
            int zero = 0;
            while (fl < n && !eof) {
                int got = dec.read(dbuf, 2048);
                if (got < 0) { eof = true; break; }
                if (got == 0) { if (++zero > 400) { eof = true; break; } Thread.sleep(2); continue; }
                zero = 0;
                if (ch == 2) System.arraycopy(dbuf, 0, sbuf, 0, got * 2);
                else for (int i = 0; i < got; i++) { float l = dbuf[i * ch], r = ch >= 2 ? dbuf[i * ch + 1] : l; sbuf[2 * i] = l; sbuf[2 * i + 1] = r; }
                float[] o = sbuf; int on = got;
                if (rs != null) { o = rs.process(sbuf, got); on = rs.outFrames(); }
                if ((fl + on) * 2 > fifo.length) fifo = java.util.Arrays.copyOf(fifo, Math.max((fl + on) * 2, fifo.length * 2));
                System.arraycopy(o, 0, fifo, fl * 2, on * 2); fl += on;
            }
            int k = Math.min(n, fl);
            System.arraycopy(fifo, 0, dst, at * 2, k * 2);
            System.arraycopy(fifo, k * 2, fifo, 0, (fl - k) * 2); fl -= k;
            return k;
        }
    }

    // ---------------------------------------------------------------- sonar
    /** Lo que suena en el karaoke: la música, la voz guía y el tono. */
    public static final class Fuente implements AutoCloseable {
        /** Cuántas tramas se pueden leer ya (las que lleva separadas; si ya acabó, todas). */
        public interface Listo { long tramas(); }
        private final RandomAccessFile fi, fv;
        private final Listo listo;
        private volatile boolean fin;      // ya está toda separada (lo que hay es todo)
        private long pos;                  // la trama de los archivos por la que va
        private volatile float guia;       // la voz guía que se pide (0…1)
        private float g;                   // la que suena (va hacia la pedida, suave)
        private volatile int tono, tonoUsado;
        // 8.4 beta 14 · la velocidad (el modo práctica: más lenta sin cambiar el tono)
        private volatile double vel = 1, velUsada = 1;
        private NovaAudioEngine.Resampler rs; private NovaAudioEngine.Stretch st;
        private final byte[] bi = new byte[1024 * 4], bv = new byte[1024 * 2];
        private final float[] raw = new float[1024 * 2];
        private float[] out = new float[SR * 2]; private int ol;

        public Fuente(File inst, File voz, Listo listo) throws IOException {
            fi = new RandomAccessFile(inst, "r"); fv = new RandomAccessFile(voz, "r"); this.listo = listo;
        }
        /** Ya no se va a separar más: lo que hay es toda la canción. */
        public void acabada() { fin = true; }
        public void setGuia(float v) { guia = Math.max(0f, Math.min(1f, v)); }
        public float guia() { return guia; }
        /** En semitonos (−3…3); 0, el de la canción. */
        public void setTono(int s) { tono = Math.max(-TONO_MAX, Math.min(TONO_MAX, s)); }
        public int tono() { return tono; }
        /** 8.4 beta 14 · La velocidad (de 0,5 a 1: más lenta, en el mismo tono; 1, la de la canción). */
        public void setVelocidad(double v) { vel = Math.max(0.5, Math.min(1.0, v)); }
        public double velocidad() { return vel; }
        /** Por dónde va (s) lo que ya ha salido de aquí. */
        public synchronized double seg() { return pos / (double) SR; }
        public synchronized void seek(double s) { pos = Math.max(0, Math.round(s * SR)); ol = 0; rs = null; st = null; tonoUsado = 0; velUsada = 1; }

        /**
         * Llena dst con hasta n tramas estéreo. Devuelve las que ha puesto, 0 si aún no hay (Nova va separando por detrás:
         * hay que esperar) o −1 al acabar la canción.
         */
        public synchronized int read(float[] dst, int n) throws IOException {
            int t = tono; double v = vel;
            if (t != tonoUsado || v != velUsada) {
                // (otro tono u otra velocidad: lo que quedaba con lo de antes se tira; se sigue desde donde iba)
                ol = 0; tonoUsado = t; velUsada = v;
                if (t == 0 && v == 1) { rs = null; st = null; }
                else {
                    double pf = Math.pow(2, t / 12.0);
                    rs = t == 0 ? null : new NovaAudioEngine.Resampler((int) Math.round(SR * pf), SR);
                    // (leída más deprisa sube de tono; el estirador la devuelve a su ritmo, o a la velocidad de practicar)
                    st = new NovaAudioEngine.Stretch(SR); st.setTempoLibre(v / pf);
                }
            }
            if (t == 0 && v == 1) {
                int k = crudo(dst, n);
                return k;
            }
            // con otro tono o más lenta: se lee la música, se cambia de velocidad (y tono) y el estirador la deja a su ritmo
            int guard = 0;
            while (ol < n && guard++ < 64) {
                int k = crudo(raw, 1024);
                if (k < 0) { if (ol == 0) return -1; break; }
                if (k == 0) break;
                float[] r = raw; int rn = k;
                if (rs != null) { r = rs.process(raw, k); rn = rs.outFrames(); }
                float[] o = st.process(r, rn); int on = st.outFrames();
                if ((ol + on) * 2 > out.length) out = java.util.Arrays.copyOf(out, Math.max((ol + on) * 2, out.length * 2));
                System.arraycopy(o, 0, out, ol * 2, on * 2); ol += on;
            }
            int k = Math.min(n, ol);
            if (k == 0) return 0;
            System.arraycopy(out, 0, dst, 0, k * 2);
            System.arraycopy(out, k * 2, out, 0, (ol - k) * 2); ol -= k;
            return k;
        }

        /** La música con la voz guía, tal cual (en su tono). */
        private int crudo(float[] dst, int n) throws IOException {
            long have = listo.tramas() - pos;
            if (have <= 0) return fin ? -1 : 0;
            int k = (int) Math.min(n, Math.min(have, 1024));
            fi.seek(pos * 4); fi.readFully(bi, 0, k * 4);
            fv.seek(pos * 2); fv.readFully(bv, 0, k * 2);
            final float tg = guia, step = 1f / (SR * 0.08f);   // (la voz guía cambia en unos 80 ms)
            for (int i = 0; i < k; i++) {
                if (g < tg) g = Math.min(tg, g + step); else if (g > tg) g = Math.max(tg, g - step);
                float l = s16(bi, 4 * i), r = s16(bi, 4 * i + 2), v = s16(bv, 2 * i) * g;
                dst[2 * i] = l + v; dst[2 * i + 1] = r + v;
            }
            pos += k;
            return k;
        }

        private static float s16(byte[] b, int o) { return (short) ((b[o] & 0xff) | (b[o + 1] << 8)) / 32768f; }

        @Override public void close() { try { fi.close(); } catch (IOException ignored) { } try { fv.close(); } catch (IOException ignored) { } }
    }

    /** Desde cuántos segundos separados se puede empezar a cantar sin que la canción alcance a Nova (con 10 s de margen). */
    public static double puedeEmpezar(double dur, double hechos, double velocidad) {
        if (velocidad <= 0) return dur;
        double margen = 10;
        // al ritmo de la canción, lo separado va por delante si: hechos + v·t ≥ t + margen, para todo t hasta acabar
        if (velocidad >= 1) return Math.min(dur, margen);
        return Math.min(dur, (1 - velocidad) * dur + margen);
    }
}
