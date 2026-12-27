// 8.0 fase 1 · Prueba en el ordenador de los efectos de Nova DJ Studio (NovaFx.java), sin Android.
// Uso: pruebas/mezcla/efectos.sh   (compila NovaAudioEngine.java y NovaFx.java sin su paquete y esta prueba, y la corre)
// Toca cada efecto con ruido, un golpe y un tono, y mide lo que sale: que no haya valores rotos ni se dispare, que cada
// filtro corte donde debe, que los ecos lleguen a su tiempo, que la reverb se apague como debe, que el compresor y el
// limitador hagan lo suyo, que las curvas muevan los mandos y que la revisión mida el volumen como las plataformas.
import java.util.*;

public class PruebaEfectos {
    static final int SR = 44100;
    static int fails = 0, oks = 0;
    static void check(String name, boolean ok, String info) { System.out.println((ok ? "BIEN  " : "MAL   ") + name + "  " + info); if (ok) oks++; else fails++; }
    static String f1(double v) { return String.format(Locale.US, "%.1f", v); }
    static String f3(double v) { return String.format(Locale.US, "%.3f", v); }

    static final double BEAT = 0.5;   // 120 golpes por minuto

    static NovaFx.Efecto fx(String id, Object... kv) { return fx(id, null, kv); }
    static NovaFx.Efecto fx(String id, NovaFx.Reloj r, Object... kv) {
        NovaFx.Spec s = new NovaFx.Spec(id);
        for (int i = 0; i + 1 < kv.length; i += 2) {
            if (kv[i + 1] instanceof float[]) s.c((String) kv[i], (float[]) kv[i + 1]);
            else if (kv[i].equals("m")) s.m(((Number) kv[i + 1]).floatValue());
            else s.p((String) kv[i], ((Number) kv[i + 1]).floatValue());
        }
        return NovaFx.crear(s, BEAT, 0, r);
    }
    static float[] run(NovaFx.Efecto e, float[] in) {
        NovaFx.Cadena c = new NovaFx.Cadena(); c.fx.add(e);
        float[] b = in.clone();
        int n = b.length / 2;
        for (int i = 0; i < n; i += 1024) c.run(b, i, Math.min(1024, n - i), i);
        return b;
    }
    static float[] sine(double f, double amp, double secs) { int n = (int) (secs * SR); float[] b = new float[2 * n]; for (int i = 0; i < n; i++) { float v = (float) (amp * Math.sin(2 * Math.PI * f * i / SR)); b[2 * i] = v; b[2 * i + 1] = v; } return b; }
    static float[] noise(double amp, double secs) { Random r = new Random(7); int n = (int) (secs * SR); float[] b = new float[2 * n]; for (int i = 0; i < 2 * n; i++) b[i] = (float) (amp * (r.nextDouble() * 2 - 1)); return b; }
    static float[] impulse(double secs) { int n = (int) (secs * SR); float[] b = new float[2 * n]; b[0] = 1; b[1] = 1; return b; }
    /** Nivel (dB, RMS) de [a, b) segundos. */
    static double rms(float[] b, double a, double z) { int i0 = (int) (a * SR), i1 = Math.min(b.length / 2, (int) (z * SR)); double s = 0; for (int i = i0; i < i1; i++) s += b[2 * i] * b[2 * i] + b[2 * i + 1] * b[2 * i + 1]; return 10 * Math.log10(s / Math.max(1, 2 * (i1 - i0)) + 1e-20); }
    static double rmsL(float[] b, double a, double z) { int i0 = (int) (a * SR), i1 = Math.min(b.length / 2, (int) (z * SR)); double s = 0; for (int i = i0; i < i1; i++) s += b[2 * i] * b[2 * i]; return 10 * Math.log10(s / Math.max(1, i1 - i0) + 1e-20); }
    static double rmsR(float[] b, double a, double z) { int i0 = (int) (a * SR), i1 = Math.min(b.length / 2, (int) (z * SR)); double s = 0; for (int i = i0; i < i1; i++) s += b[2 * i + 1] * b[2 * i + 1]; return 10 * Math.log10(s / Math.max(1, i1 - i0) + 1e-20); }
    static double peak(float[] b) { double p = 0; for (float v : b) p = Math.max(p, Math.abs(v)); return p; }
    static boolean finite(float[] b) { for (float v : b) if (Float.isNaN(v) || Float.isInfinite(v)) return false; return true; }
    /** Dónde (s) está el máximo de un canal en [a, b) s. */
    static double argmax(float[] b, int ch, double a, double z) { int i0 = (int) (a * SR), i1 = Math.min(b.length / 2, (int) (z * SR)); int bi = i0; double bv = -1; for (int i = i0; i < i1; i++) { double v = Math.abs(b[2 * i + ch]); if (v > bv) { bv = v; bi = i; } } return bi / (double) SR; }

    /** Cuánto le llega después al oído izquierdo que al derecho (ms, con decimales): dónde más se parecen. */
    static double retardo(float[] b, double a, double z) {
        int i0 = (int) (a * SR), i1 = (int) (z * SR), M = 60; double best = -1e18; int bk = 0; double[] c = new double[2 * M + 1];
        for (int k = -M; k <= M; k++) { double s = 0; for (int i = i0; i < i1; i++) s += b[2 * (i + k)] * b[2 * i + 1]; c[k + M] = s; if (s > best) { best = s; bk = k; } }
        double d = 0; if (bk > -M && bk < M) { double y0 = c[bk + M - 1], y1 = c[bk + M], y2 = c[bk + M + 1]; d = 0.5 * (y0 - y2) / (y0 - 2 * y1 + y2); }
        return (bk + d) * 1000.0 / SR;
    }
    /** La energía media de una banda (dB): varios tonos repartidos por ella. */
    static double goertzelBanda(float[] b, double f0, double f1, double a, double z) { double s = 0; int n = 24; for (int k = 0; k < n; k++) s += Math.pow(10, goertzel(b, f0 * Math.pow(f1 / f0, k / (n - 1.0)), a, z) / 10); return 10 * Math.log10(s / n + 1e-20); }
    /** Toda la energía de una banda (dB), con una transformada: para lo que tiene notas sueltas, que con tonos repartidos no se ven. */
    static double banda(float[] b, double f0, double f1, double a, double z) {
        int N = 4096, i0 = (int) (a * SR), i1 = (int) (z * SR), k = 0; double s = 0;
        for (int q = i0; q + N <= i1; q += N / 2, k++) { double[] re = new double[N], im = new double[N]; for (int i = 0; i < N; i++) re[i] = b[2 * (q + i)] * (0.5 - 0.5 * Math.cos(2 * Math.PI * i / N)); NovaTrucos.fft(re, im); for (int i = (int) (f0 * N / SR); i <= f1 * N / SR; i++) s += re[i] * re[i] + im[i] * im[i]; }
        return 10 * Math.log10(s / Math.max(1, k) / N / N + 1e-20);
    }
    /** Una voz de mentira: pulsos a f0 por dos formantes, una vocal detrás de otra. */
    static float[] vocal(double f0, double[] v1, double s1, double[] v2, double s2) {
        int n1 = (int) (s1 * SR), n = n1 + (int) (s2 * SR); float[] b = new float[2 * n]; double ph = 0; double[][] z = new double[2][2]; double mx = 0; double[] y = new double[n];
        for (int i = 0; i < n; i++) {
            ph += f0 / SR; double x = 0; if (ph >= 1) { ph -= 1; x = 1; }
            double[] fs = i < n1 ? v1 : v2; double o = 0;
            for (int k = 0; k < 2; k++) { double w = 2 * Math.PI * fs[k] / SR, q = Math.exp(-Math.PI * 90 / SR), v = x + 2 * q * Math.cos(w) * z[k][0] - q * q * z[k][1]; z[k][1] = z[k][0]; z[k][0] = v; o += v * (1 - q); }
            y[i] = o; mx = Math.max(mx, Math.abs(o));
        }
        for (int i = 0; i < n; i++) b[2 * i] = b[2 * i + 1] = (float) (0.5 * y[i] / mx);
        return b;
    }

    public static void main(String[] a) {
        // ---------------------------------------------------------------- 1 · todos, con lo de partida: nada roto ni disparado
        System.out.println("== 1 · cada efecto, con sus mandos de partida (ruido, golpe y tono)");
        float[] nz = noise(0.25, 3), im = impulse(3), sn = sine(440, 0.5, 3);
        long t0 = System.nanoTime();
        for (NovaFx.Tipo t : NovaFx.TIPOS) {
            boolean ok = true; double pk = 0; String bad = "";
            for (float[] in : new float[][] { nz, im, sn }) {
                float[] o = run(NovaFx.crear(new NovaFx.Spec(t.id), BEAT, 0, null), in);
                if (!finite(o)) { ok = false; bad = "valores rotos"; }
                pk = Math.max(pk, peak(o));
            }
            if (pk > 4) { ok = false; bad = "se dispara"; }
            check(t.id, ok, "pico " + f3(pk) + " " + bad);
        }
        double ms = (System.nanoTime() - t0) / 1e6;
        check("tiempo de los " + NovaFx.TIPOS.length + " efectos", ms < 60000, String.format(Locale.US, "%.0f ms para %d × 9 s de sonido", ms, NovaFx.TIPOS.length));
        // también con los mandos al máximo y al mínimo
        for (NovaFx.Tipo t : NovaFx.TIPOS) for (int ext = 0; ext < 2; ext++) {
            NovaFx.Spec s = new NovaFx.Spec(t.id);
            for (NovaFx.Par p : t.p) if (!p.oculto) s.p(p.id, ext == 0 ? p.min : p.max);
            float[] o = run(NovaFx.crear(s, BEAT, 0, null), nz);
            double pk = peak(o);
            if (!finite(o) || pk > 8) check(t.id + (ext == 0 ? " (mínimos)" : " (máximos)"), false, "pico " + f3(pk));
        }
        check("todos al mínimo y al máximo", true, "sin valores rotos ni disparados (si no, sale arriba)");

        // ---------------------------------------------------------------- 2 · filtros
        System.out.println("== 2 · filtros");
        double ref100 = rms(sine(100, 0.5, 1), 0.3, 1), ref5k = rms(sine(5000, 0.5, 1), 0.3, 1), ref1k = rms(sine(1000, 0.5, 1), 0.3, 1);
        double lb100 = rms(run(fx("paso_bajo", "frec", 500, "reso", 0), sine(100, 0.5, 1)), 0.3, 1) - ref100;
        double lb5k = rms(run(fx("paso_bajo", "frec", 500, "reso", 0), sine(5000, 0.5, 1)), 0.3, 1) - ref5k;
        check("paso bajo a 500 Hz", Math.abs(lb100) < 3 && lb5k < -30, "100 Hz " + f1(lb100) + " dB · 5 kHz " + f1(lb5k) + " dB");
        double hp100 = rms(run(fx("paso_alto", "frec", 1000, "reso", 0), sine(100, 0.5, 1)), 0.3, 1) - ref100;
        double hp5k = rms(run(fx("paso_alto", "frec", 1000, "reso", 0), sine(5000, 0.5, 1)), 0.3, 1) - ref5k;
        check("paso alto a 1 kHz", hp100 < -30 && Math.abs(hp5k) < 3, "100 Hz " + f1(hp100) + " dB · 5 kHz " + f1(hp5k) + " dB");
        double bp1k = rms(run(fx("paso_banda", "frec", 1000), sine(1000, 0.5, 1)), 0.3, 1) - ref1k;
        double bp100 = rms(run(fx("paso_banda", "frec", 1000), sine(100, 0.5, 1)), 0.3, 1) - ref100;
        check("paso banda a 1 kHz", Math.abs(bp1k) < 2 && bp100 < -12, "1 kHz " + f1(bp1k) + " dB · 100 Hz " + f1(bp100) + " dB");
        double nt1k = rms(run(fx("notch", "frec", 1000), sine(1000, 0.5, 1)), 0.3, 1) - ref1k;
        double nt100 = rms(run(fx("notch", "frec", 1000), sine(100, 0.5, 1)), 0.3, 1) - ref100;
        check("notch a 1 kHz", nt1k < -20 && Math.abs(nt100) < 3, "1 kHz " + f1(nt1k) + " dB · 100 Hz " + f1(nt100) + " dB");
        double rs = rms(run(fx("resonante", "frec", 1000, "reso", 0.9, "empuje", 0), sine(1000, 0.05, 1)), 0.3, 1) - rms(sine(1000, 0.05, 1), 0.3, 1);
        check("resonante: sube en su frecuencia", rs > 6, "1 kHz " + f1(rs) + " dB");
        double cmb = rms(run(fx("peine", "frec", 200, "realim", 0.8), sine(200, 0.1, 1)), 0.3, 1) - rms(run(fx("peine", "frec", 200, "realim", 0.8), sine(300, 0.1, 1)), 0.3, 1);
        check("peine: refuerza su tono frente a otro", cmb > 6, "200 Hz frente a 300 Hz: " + f1(cmb) + " dB");
        float[] vo = noise(0.3, 1);
        double fa = rms(run(fx("formante", "vocal", 0), vo), 0.3, 1), fi = rms(run(fx("formante", "vocal", 2), vo), 0.3, 1);
        double aLo = rms(run(fx("paso_bajo", "frec", 1200), run(fx("formante", "vocal", 0), vo)), 0.3, 1) - fa, iLo = rms(run(fx("paso_bajo", "frec", 1200), run(fx("formante", "vocal", 2), vo)), 0.3, 1) - fi;
        check("formante: la «a» tiene más graves que la «i»", aLo > iLo + 3, "por debajo de 1,2 kHz: a " + f1(aLo) + " dB · i " + f1(iLo) + " dB");

        // ---------------------------------------------------------------- 3 · ecos
        System.out.println("== 3 · ecos");
        float[] pp = run(fx("ping_pong", "tiempo", 0.75, "realim", 0.5), impulse(2));
        double eL = argmax(pp, 0, 0.01, 0.6), eR = argmax(pp, 1, 0.01, 1.0);
        check("ping-pong: izquierda a 3/4 de golpe y derecha al doble", Math.abs(eL - 0.375) < 0.003 && Math.abs(eR - 0.75) < 0.003, "izq " + f3(eL) + " s · der " + f3(eR) + " s");
        float[] dbo = run(fx("dub", "tiempo", 0.5, "realim", 0.6), impulse(2));
        double ed = argmax(dbo, 0, 0.01, 0.4);
        check("dub: primer eco a medio golpe", Math.abs(ed - 0.25) < 0.005, f3(ed) + " s");
        float[] ci = run(fx("cinta", "tiempo", 1, "realim", 0.4, "vaiven", 0.3), impulse(2));
        double ec = argmax(ci, 0, 0.01, 0.7);
        check("cinta: primer eco a un golpe (con vaivén)", Math.abs(ec - 0.5) < 0.01, f3(ec) + " s");
        double tail = rms(run(fx("dub", "tiempo", 0.5, "realim", 1.05), impulse(6)), 5, 6);
        check("dub con repeticiones al máximo: se ensucia pero no se dispara", tail < 0 && finite(run(fx("dub", "realim", 1.05), noise(0.5, 4))), "nivel a los 5 s " + f1(tail) + " dB");
        // beat repeat: en la segunda mitad de cada 4 golpes repite 1/4 de golpe
        float[] ramp = new float[2 * SR * 4]; for (int i = 0; i < SR * 4; i++) { ramp[2 * i] = (float) ((i % 2000) / 2000.0); ramp[2 * i + 1] = ramp[2 * i]; }
        float[] br = run(fx("beat_repeat", "largo", 0.25, "cada", 4, "cuanto", 0.5), ramp);
        int z0 = (int) (1.0 * SR), L = (int) (0.25 * 0.5 * SR);
        double dif = 0; for (int i = 200; i < L - 200; i++) dif = Math.max(dif, Math.abs(br[2 * (z0 + L + i)] - br[2 * (z0 + i)]));
        double same = 0; for (int i = 200; i < 2000; i++) same = Math.max(same, Math.abs(br[2 * (int) (0.3 * SR + i)] - ramp[2 * (int) (0.3 * SR + i)]));
        check("beat repeat: repite el trozo en su zona y deja pasar el resto", dif < 1e-6 && same < 1e-6, "diferencia entre repeticiones " + f3(dif) + " · fuera de la zona " + f3(same));
        float[] rvIn = noise(0.3, 3), rv = minus(run(fx("eco_reverso", "tiempo", 1, "realim", 0), rvIn), rvIn);
        // (lo que lee al revés: el trozo de 0 a 0,5 s sale de 0,5 a 1 s dado la vuelta)
        double corr = 0, e1 = 0, e2 = 0; for (int i = 0; i < SR / 4; i++) { double x = rv[2 * (SR / 2 + SR / 8 + i)], y = rvIn[2 * (SR / 2 - SR / 8 - i - 1)]; corr += x * y; e1 += x * x; e2 += y * y; }
        corr /= Math.sqrt(e1 * e2 + 1e-20);
        check("eco al revés: lo que sale es lo de antes, dado la vuelta", corr > 0.6 && peak(rv) < 1.5, "parecido " + f3(corr) + " · nivel " + f1(rms(rv, 1, 3) - rms(rvIn, 1, 3)) + " dB · pico " + f3(peak(rv)));

        // ---------------------------------------------------------------- 4 · reverbs
        System.out.println("== 4 · reverbs");
        for (String id : new String[] { "reverb_sala", "placa", "shimmer", "muelle" }) {
            float[] o = run(fx(id), impulse(8));
            double l1 = rms(o, 0.05, 0.25), l2 = rms(o, 1.0, 1.2), l3 = rms(o, 7.5, 8);
            check(id + ": cola que se apaga", l1 > -60 && l2 < l1 && l3 < l1 - 40, "0,05 s " + f1(l1) + " · 1 s " + f1(l2) + " · 7,5 s " + f1(l3) + " dB");
        }
        // tiempo de reverb (RT60) de la sala: de -5 a -35 dB en la integral de Schroeder
        {
            NovaFx.Efecto e = fx("reverb_sala", "tamano", 0.5, "oscuro", 0.2, "antes", 0);
            float[] o = run(e, impulse(10));
            int n = o.length / 2; double[] sch = new double[n]; double acc = 0;
            for (int i = n - 1; i >= 0; i--) { acc += o[2 * i] * o[2 * i] + o[2 * i + 1] * o[2 * i + 1]; sch[i] = acc; }
            double t5 = -1, t35 = -1;
            for (int i = 0; i < n; i++) { double d = 10 * Math.log10(sch[i] / sch[0]); if (t5 < 0 && d <= -5) t5 = i / (double) SR; if (t35 < 0 && d <= -35) { t35 = i / (double) SR; break; } }
            double rt = (t35 - t5) * 2, want = 1.2 + Math.pow(0.5, 1.5) * 5.5;
            check("sala: se apaga en su tiempo (RT60)", rt > want * 0.6 && rt < want * 1.4, "medido " + f1(rt) + " s · buscado " + f1(want) + " s");
        }
        // en envío: al bajar su mezcla a cero, la cola sigue
        {
            NovaFx.Reloj r = c -> c * 4 * BEAT;   // (un compás = 2 s)
            float[] in = noise(0.2, 4); for (int i = (int) (1.0 * SR); i < 4 * SR; i++) { in[2 * i] = 0; in[2 * i + 1] = 0; }
            float[] o = run(fx("reverb_sala", r, "m", 0.5f, "m", new float[] { 0, 0.5f, 0.5f, 0 }), in);
            check("en envío, la cola sigue aunque la mezcla baje a cero", rms(o, 1.1, 1.4) > -70, "de 1,1 a 1,4 s: " + f1(rms(o, 1.1, 1.4)) + " dB");
        }
        float[] rrIn = noise(0.2, 4), rr = minus(run(fx("reverb_reversa", "cada", 2), rrIn), rrIn);
        double up = rms(rr, 1.75, 1.95) - rms(rr, 1.05, 1.25);
        check("reverb al revés: crece hacia el golpe", up > 6, "final del ciclo frente al principio: " + f1(up) + " dB");

        // lo que suena el efecto (mojado) frente al original, con la mezcla al máximo: ni perdido ni por encima
        {
            float[] in = noise(0.2, 6); StringBuilder sb = new StringBuilder(); boolean ok = true;
            for (String id : new String[] { "ping_pong", "dub", "cinta", "eco_reverso", "reverb_sala", "placa", "muelle", "shimmer", "reverb_reversa" }) {
                double w = rms(minus(run(fx(id), in), in), 2, 6) - rms(in, 2, 6);
                sb.append(id).append(' ').append(f1(w)).append(" · ");
                if (w < -14 || w > 3) ok = false;
            }
            check("nivel de ecos y reverbs (mezcla al máximo) frente al original, entre -14 y +3 dB", ok, sb.toString());
        }

        // ---------------------------------------------------------------- 5 · distorsión
        System.out.println("== 5 · distorsión");
        float[] sat = run(fx("saturacion", "empuje", 18, "tono", 20000), sine(200, 0.5, 1));
        double h3 = goertzel(sat, 600, 0.3, 1) - goertzel(sat, 200, 0.3, 1);
        check("saturación: añade armónicos", h3 > -30, "3.º armónico " + f1(h3) + " dB");
        float[] tub = run(fx("valvula", "empuje", 18, "calidez", 1), sine(200, 0.5, 1));
        double h2 = goertzel(tub, 400, 0.3, 1) - goertzel(tub, 200, 0.3, 1), dcv = 0; for (int i = SR / 2; i < SR; i++) dcv += tub[2 * i]; dcv /= SR / 2;
        check("válvula: armónicos pares y sin continua", h2 > -35 && Math.abs(dcv) < 0.01, "2.º armónico " + f1(h2) + " dB · continua " + f3(dcv));
        float[] bc = run(fx("bitcrusher", "bits", 4, "muestreo", 44100), sine(100, 0.9, 0.5));
        boolean q = true; for (int i = 0; i < bc.length; i++) { double v = bc[i] * 8; if (Math.abs(v - Math.round(v)) > 1e-4) { q = false; break; } }
        check("bitcrusher a 4 bits: solo 16 niveles", q, "");
        float[] lf = run(fx("lofi", "edad", 1, "ruido", 0), sine(8000, 0.5, 1));
        check("lo-fi viejo: se va el brillo", rms(lf, 0.3, 1) - rms(sine(8000, 0.5, 1), 0.3, 1) < -12, "8 kHz " + f1(rms(lf, 0.3, 1) - rms(sine(8000, 0.5, 1), 0.3, 1)) + " dB");
        float[] ws = run(fx("waveshaper", "forma", 1, "empuje", 12, "salida", 0), sine(200, 0.5, 1));
        check("waveshaper doblando: sigue acotado", peak(ws) <= 1.01, "pico " + f3(peak(ws)));

        // ---------------------------------------------------------------- 6 · dinámica
        System.out.println("== 6 · dinámica");
        double eqLo = rms(run(fx("eq", "graves", 6), sine(50, 0.2, 1)), 0.3, 1) - rms(sine(50, 0.2, 1), 0.3, 1);
        double eqHi = rms(run(fx("eq", "agudos", 6), sine(15000, 0.2, 1)), 0.3, 1) - rms(sine(15000, 0.2, 1), 0.3, 1);
        double eqMid = rms(run(fx("eq", "medios", -9, "fmedios", 1000), sine(1000, 0.2, 1)), 0.3, 1) - rms(sine(1000, 0.2, 1), 0.3, 1);
        check("ecualizador: graves +6, agudos +6, medios -9", Math.abs(eqLo - 6) < 1 && Math.abs(eqHi - 6) < 1 && Math.abs(eqMid + 9) < 1, "50 Hz " + f1(eqLo) + " · 15 kHz " + f1(eqHi) + " · 1 kHz " + f1(eqMid) + " dB");
        float[] cin = sine(1000, 0.5, 2);
        double cOut = 20 * Math.log10(peakAt(run(fx("compresor", "umbral", -18, "ratio", 4, "ataque", 1, "relaj", 100), cin), 1, 2)), cIn = 20 * Math.log10(0.5);
        double cWant = -18 + (cIn + 18) / 4;
        check("compresor -18 dB, 4:1", Math.abs(cOut - cWant) < 1.5, "entra " + f1(cIn) + " · sale " + f1(cOut) + " · esperado " + f1(cWant) + " dB");
        float[] lm = run(fx("limitador", "techo", -3, "entrada", 6), noise(0.9, 2));
        check("limitador a -3 dB con +6 de entrada: nunca pasa del techo", 20 * Math.log10(peak(lm)) <= -3 + 0.01, "pico " + f1(20 * Math.log10(peak(lm))) + " dB");

        // ---------------------------------------------------------------- 7 · creativos
        System.out.println("== 7 · creativos");
        float[] dc = new float[2 * SR * 4]; Arrays.fill(dc, 0.5f);
        float[] sl = run(fx("slicer", "trozo", 0.25, "patron", 1, "fondo", 1), dc);
        // patrón 1 (x.x.x.…): el 2.º trozo (de 0,125 a 0,25 s) en silencio y el 3.º sonando
        check("slicer: corta al ritmo", rms(sl, 0.14, 0.24) < -40 && rms(sl, 0.26, 0.32) > -8, "trozo apagado " + f1(rms(sl, 0.14, 0.24)) + " dB · encendido " + f1(rms(sl, 0.26, 0.32)) + " dB");
        float[] pu = run(fx("puerta", "cada", 1, "fondo", 1, "forma", 0), dc);
        check("puerta rítmica: cae con cada golpe y vuelve", rms(pu, 0.505, 0.53) < rms(pu, 0.9, 0.99) - 10, "justo tras el golpe " + f1(rms(pu, 0.505, 0.53)) + " dB · al final " + f1(rms(pu, 0.9, 0.99)) + " dB");
        float[] st = run(fx("stutter", "largo", 0.125, "cuanto", 0.25), ramp);
        int s0 = (int) (1.5 * SR), sl2 = (int) (0.125 * 0.5 * SR);
        double sd = 0; for (int i = 200; i < sl2 * 0.7; i++) sd = Math.max(sd, Math.abs(st[2 * (s0 + sl2 + i)] - st[2 * (s0 + 2 * sl2 + i)]));
        check("stutter: repite el trocito en el último cuarto del compás", sd < 1e-6, "diferencia " + f3(sd));
        for (String id : new String[] { "frenazo_cinta", "frenazo_vinilo" }) {
            NovaFx.Reloj r = c -> c * 4 * BEAT;
            float[] o = run(fx(id, r, "dura", 2, "activo", new float[] { 0, 0, 0.5f, 0, 0.5001f, 1 }), sine(440, 0.5, 4));
            // frena desde 1 s, en 2 golpes (1 s): antes suena igual, a mitad más grave, y después silencio
            double before = rms(o, 0.5, 0.95) - rms(sine(440, 0.5, 1), 0.5, 0.95), after = rms(o, 2.1, 3.5);
            double fMid = zeroCross(o, 1.3, 1.5);
            check(id + ": suena, se va poniendo grave y se para", Math.abs(before) < 0.1 && fMid < 400 && after < -80, "antes " + f1(before) + " dB · a mitad " + f1(fMid) + " Hz · después " + f1(after) + " dB");
        }

        // ---------------------------------------------------------------- 7b · (8.2 beta 7) de mesa de DJ
        System.out.println("== 7b · de mesa de DJ");
        {
            double lo = rms(run(fx("filtro_dj", "color", -0.8), sine(100, 0.5, 1)), 0.3, 1) - ref100, hi = rms(run(fx("filtro_dj", "color", -0.8), sine(5000, 0.5, 1)), 0.3, 1) - ref5k;
            double lo2 = rms(run(fx("filtro_dj", "color", 0.8), sine(100, 0.5, 1)), 0.3, 1) - ref100, hi2 = rms(run(fx("filtro_dj", "color", 0.8), sine(5000, 0.5, 1)), 0.3, 1) - ref5k;
            float[] in = noise(0.3, 1);
            check("filtro de mesa: a la izquierda tapa, a la derecha afina, en medio no toca nada", Math.abs(lo) < 3 && hi < -30 && lo2 < -30 && Math.abs(hi2) < 3 && maxDiff(run(fx("filtro_dj", "color", 0), in), in) < 1e-6,
                "izquierda: 100 Hz " + f1(lo) + " · 5 kHz " + f1(hi) + " dB · derecha: 100 Hz " + f1(lo2) + " · 5 kHz " + f1(hi2) + " dB · " + NovaFx.tipo("filtro_dj").p[0].texto(-0.4f) + " · " + NovaFx.tipo("filtro_dj").p[0].texto(0));
            for (String id : new String[] { "flanger", "phaser" }) {
                // (un tono fijo: el barrido lo hace subir y bajar a lo largo de su ciclo, 4 golpes = 2 s)
                float[] o = run(fx(id, "cada", 4, "fondo", 1, "realim", 0.5), sine(1000, 0.3, 4.5));
                double mn = 99, mx = -99;
                for (double t = 0.5; t < 4.4; t += 0.05) { double v = rms(o, t, t + 0.05); mn = Math.min(mn, v); mx = Math.max(mx, v); }
                check(id + ": barre al ritmo (el tono sube y baja de nivel)", mx - mn > 6 && finite(o) && peak(o) < 1.5, "de " + f1(mn) + " a " + f1(mx) + " dB");
            }
            // espiral: un tono corto de 440 Hz; con un golpe de tiempo (0,5 s) y +5 semitonos, cada eco sube: 587 y 784 Hz
            float[] tn = new float[2 * SR * 3]; for (int i = 0; i < SR / 10; i++) { float v = (float) (0.5 * Math.sin(2 * Math.PI * 440 * i / SR)); tn[2 * i] = v; tn[2 * i + 1] = v; }
            float[] sp = minus(run(fx("espiral", "tiempo", 1, "realim", 0.8, "subida", 5), tn), tn);
            double eSp = argmax(sp, 0, 0.3, 0.8), f1z = zeroCross(sp, 0.52, 0.58), f2z = zeroCross(sp, 1.02, 1.08);
            check("espiral: un eco por golpe y cada uno más agudo", Math.abs(eSp - 0.55) < 0.06 && Math.abs(f1z / 587.3 - 1) < 0.06 && Math.abs(f2z / 784 - 1) < 0.07 && NovaFx.tipo("espiral").p[2].texto(5).equals("+5 semitonos"),
                "primer eco " + f3(eSp) + " s · " + f1(f1z) + " Hz · segundo " + f1(f2z) + " Hz · " + NovaFx.tipo("espiral").p[2].texto(-1));
            // hélice: ruido 1 s y silencio; congelada desde 0,9 s, a los 3 s sigue repitiendo su golpe (0,5 s) igual
            NovaFx.Reloj r = c -> c * 4 * BEAT;
            float[] hin = noise(0.3, 4); for (int i = SR; i < 4 * SR; i++) { hin[2 * i] = 0; hin[2 * i + 1] = 0; }
            float[] hz = run(fx("helice", r, "tiempo", 1, "realim", 0.3, "congela", new float[] { 0, 0, 0.449f, 0, 0.45f, 1 }), hin), hn = run(fx("helice", "tiempo", 1, "realim", 0.3), hin);
            double cr = 0, ea = 0, eb = 0; int d = (int) (0.5 * SR); for (int i = 3 * SR; i < (int) (3.4 * SR); i++) { double x = hz[2 * i], y = hz[2 * (i + d)]; cr += x * y; ea += x * x; eb += y * y; }
            cr /= Math.sqrt(ea * eb + 1e-20);
            check("hélice: congelada, repite su último golpe sin apagarse", rms(hz, 3, 3.5) > -25 && cr > 0.95 && rms(hn, 3, 3.5) < rms(hz, 3, 3.5) - 20,
                "congelada a los 3 s " + f1(rms(hz, 3, 3.5)) + " dB (parecido " + f3(cr) + ") · sin congelar " + f1(rms(hn, 3, 3.5)) + " dB");
            // ruido: sobre silencio, un soplido con su filtro (más agudos que graves) y siempre el mismo
            float[] nz0 = new float[2 * SR], nzA = run(fx("ruido", "frec", 3000, "nivel", -14), nz0), nzB = run(fx("ruido", "frec", 3000, "nivel", -14), nz0);
            double gl = goertzel(nzA, 200, 0.1, 1), gh = goertzel(nzA, 8000, 0.1, 1);
            check("barrido de ruido: suena, sin graves, y siempre igual", rms(nzA, 0.1, 1) > -30 && rms(nzA, 0.1, 1) < -8 && gh > gl + 20 && maxDiff(nzA, nzB) == 0,
                f1(rms(nzA, 0.1, 1)) + " dB · 200 Hz " + f1(gl) + " · 8 kHz " + f1(gh) + " dB");
            // tono: una octava arriba y abajo, sin cambiar lo que dura; en 0, tal cual
            float[] s440 = sine(440, 0.4, 1.5);
            double tUp = zeroCross(run(fx("tono", "st", 12), s440), 0.3, 1.4), dn = zeroCross(run(fx("tono", "st", -12), s440), 0.3, 1.4);
            check("tono: +12 y −12 semitonos (440 Hz a 880 y 220), y en 0 no toca nada", Math.abs(tUp / 880 - 1) < 0.03 && Math.abs(dn / 220 - 1) < 0.03 && maxDiff(run(fx("tono", "st", 0), s440), s440) < 1e-6,
                f1(tUp) + " Hz · " + f1(dn) + " Hz");
            // rebobinado y scratch, con una rampa (el valor dice de qué momento es): desde 1 s, durante 2 golpes (1 s)
            float[] rp = new float[2 * SR * 4]; for (int i = 0; i < SR * 4; i++) { rp[2 * i] = (float) (0.2 * i / SR); rp[2 * i + 1] = rp[2 * i]; }
            float[] rb = run(fx("rebobinado", r, "dura", 2, "activo", new float[] { 0, 0, 0.4999f, 0, 0.5f, 1 }), rp);
            double v1 = rb[2 * (int) (1.1 * SR)], v2 = rb[2 * (int) (1.3 * SR)], v3 = rb[2 * (int) (1.5 * SR)], in1 = rp[2 * SR];
            check("rebobinado: igual hasta que entra, luego hacia atrás cada vez más despacio, y se para", maxDiff(Arrays.copyOf(rb, 2 * (SR - 100)), Arrays.copyOf(rp, 2 * (SR - 100))) < 1e-6 && v1 < in1 && v2 < v1 && v3 < v2 && rms(rb, 2.05, 3.5) < -80,
                "valor a 1,1 s " + f3(v1) + " · 1,3 s " + f3(v2) + " · 1,5 s " + f3(v3) + " (al entrar " + f3(in1) + ") · después " + f1(rms(rb, 2.05, 3.5)) + " dB");
            float[] sc = run(fx("scratch", r, "dura", 2, "cada", 0.25, "activo", new float[] { 0, 0, 0.4999f, 0, 0.5f, 1 }), rp);
            double mxv = 0, mnv = 9; int vueltas = 0; double prev = 0, dir = 0;
            for (int i = (int) (1.01 * SR); i < (int) (1.99 * SR); i += 32) { double v = sc[2 * i]; mxv = Math.max(mxv, v); mnv = Math.min(mnv, v); }
            for (int i = (int) (1.01 * SR); i < (int) (1.99 * SR); i += 64) { double v = sc[2 * i]; double dd = Math.signum(v - prev); if (i > (int) (1.01 * SR) + 64 && dd != 0 && dd != dir && dir != 0) vueltas++; if (dd != 0) dir = dd; prev = v; }
            check("scratch: adelante y atrás sobre lo que acaba de sonar, y luego vuelve tal cual", mxv <= in1 + 1e-3 && vueltas >= 8 && maxDiff(Arrays.copyOfRange(sc, (int) (2.05 * SR) * 2, 4 * SR * 2), Arrays.copyOfRange(rp, (int) (2.05 * SR) * 2, 4 * SR * 2)) < 1e-6,
                "de " + f3(mnv) + " a " + f3(mxv) + " (al entrar " + f3(in1) + ") · " + vueltas + " cambios de sentido");
        }

        // ---------------------------------------------------------------- 7c · (9.0) los nuevos
        System.out.println("== 7c · los de la 9.0: bombeo, alrededor, congelar, medio tiempo, robot, subida afinada y voz troceada");
        {
            // bombeo: un tono de 1 kHz se hunde con cada golpe y vuelve; el bombo (60 Hz) se queda como está
            float[] t1k = sine(1000, 0.4, 4), t60 = sine(60, 0.4, 4);
            float[] bo = run(fx("bombeo", "fondo", 1, "vuelve", 0.6), t1k), bg = run(fx("bombeo", "fondo", 1, "vuelve", 0.6), t60);
            double hunde = rms(bo, 2.02, 2.05) - rms(t1k, 2.02, 2.05), vuelve = rms(bo, 2.42, 2.49) - rms(t1k, 2.42, 2.49), grave = rms(bg, 2.02, 2.05) - rms(t60, 2.02, 2.05);
            check("bombeo: lo de arriba se hunde con el golpe y vuelve; los graves no", hunde < -12 && vuelve > -1.5 && Math.abs(grave) < 1, "con el golpe " + f1(hunde) + " dB · antes del siguiente " + f1(vuelve) + " dB · 60 Hz " + f1(grave) + " dB");
            // … y si el bombo cae 30 ms después del golpe, va con el bombo
            float[] kk = sine(1000, 0.2, 6); for (int k = 0; k < 12; k++) for (int i = 0; i < SR / 8; i++) { int j = (int) ((k * BEAT + 0.03) * SR) + i; if (2 * j + 1 >= kk.length) break; float v = (float) (0.7 * Math.exp(-i / (0.03 * SR)) * Math.sin(2 * Math.PI * 55 * i / SR)); kk[2 * j] += v; kk[2 * j + 1] += v; }
            float[] ko = run(fx("bombeo", "fondo", 1, "vuelve", 0.6), kk);
            double antesB = goertzel(ko, 1000, 4.005, 4.027) - goertzel(kk, 1000, 4.005, 4.027), conB = goertzel(ko, 1000, 4.055, 4.077) - goertzel(kk, 1000, 4.055, 4.077);
            check("bombeo: se agarra al bombo de verdad, no solo al compás", antesB > -3 && conB < -9, "justo antes del bombo " + f1(antesB) + " dB · con el bombo " + f1(conB) + " dB");
            check("bombeo a cero: no toca nada", maxDiff(run(fx("bombeo", "fondo", 0), t1k), t1k) < 0.02, "");

            // alrededor: una vuelta cada 8 golpes (4 s). Al cuarto de vuelta está a la derecha; a los tres cuartos, a la izquierda; delante y detrás, en medio
            float[] nzm = noise(0.25, 8.2); for (int i = 0; i < nzm.length; i += 2) nzm[i + 1] = nzm[i];
            float[] al = run(fx("alrededor", "cada", 8, "fondo", 1), nzm);
            double der = rmsR(al, 0.9, 1.1) - rmsL(al, 0.9, 1.1), izq = rmsL(al, 2.9, 3.1) - rmsR(al, 2.9, 3.1), del = Math.abs(rmsL(al, 3.95, 4.05) - rmsR(al, 3.95, 4.05)), det = Math.abs(rmsL(al, 1.95, 2.05) - rmsR(al, 1.95, 2.05));
            check("alrededor: pasa por la derecha y por la izquierda, y delante y detrás está en medio", der > 5 && izq > 5 && del < 1.5 && det < 1.5, "derecha +" + f1(der) + " dB · izquierda +" + f1(izq) + " dB · delante " + f1(del) + " · detrás " + f1(det));
            double lag = retardo(al, 0.95, 1.05);
            check("alrededor: a la derecha, al oído izquierdo le llega un poco después (como de verdad)", lag > 0.4 && lag < 0.95, f3(lag) + " ms");
            double brD = goertzelBanda(al, 6000, 9000, 3.9, 4.1) - goertzelBanda(al, 6000, 9000, 1.9, 2.1);
            check("alrededor: detrás suena más apagado que delante", brD > 2, "de 6 a 9 kHz, " + f1(brD) + " dB menos");
            float[] alg = run(fx("alrededor", "cada", 8, "fondo", 1), sine(70, 0.4, 4.2));
            check("alrededor: los graves se quedan en el centro", Math.abs(rmsL(alg, 0.9, 1.1) - rmsR(alg, 0.9, 1.1)) < 1, f1(rmsL(alg, 0.9, 1.1) - rmsR(alg, 0.9, 1.1)) + " dB de lado a lado");
            double lo8 = 99, hi8 = -99; for (double tt = 0.3; tt < 7.9; tt += 0.2) { double v = rms(al, tt, tt + 0.2); lo8 = Math.min(lo8, v); hi8 = Math.max(hi8, v); }
            check("alrededor: gira sin que suba ni baje el volumen", hi8 - lo8 < 3.5, "entre " + f1(lo8) + " y " + f1(hi8) + " dB");

            // congelar: un acorde de 1 s y silencio; congelado desde 0,9 s, a los 3 s sigue sonando ese acorde, liso
            NovaFx.Reloj r = c -> c * 4 * BEAT;
            float[] ac = new float[2 * SR * 5]; for (int i = 0; i < SR; i++) { float v = (float) (0.15 * (Math.sin(2 * Math.PI * 440 * i / SR) + Math.sin(2 * Math.PI * 554.37 * i / SR) + Math.sin(2 * Math.PI * 659.26 * i / SR))); ac[2 * i] = v; ac[2 * i + 1] = v; }
            float[] cg = run(fx("congela", r, "dura", 8, "activo", new float[] { 0, 0, 0.449f, 0, 0.45f, 1 }), ac);
            double nv = rms(cg, 3, 4) - rms(ac, 0.5, 0.9), n1 = goertzel(cg, 440, 3, 4), n2 = goertzel(cg, 554.37, 3, 4), n3 = goertzel(cg, 659.26, 3, 4), nf = goertzelBanda(cg, 480, 520, 3, 4), mnC = 99, mxC = -99;
            for (double tt = 2; tt < 4.7; tt += 0.1) { double v = rms(cg, tt, tt + 0.1); mnC = Math.min(mnC, v); mxC = Math.max(mxC, v); }
            check("congelar: la nota se queda sonando, igual de fuerte y sin latir", Math.abs(nv) < 4 && Math.min(n1, Math.min(n2, n3)) > nf + 15 && mxC - mnC < 6, "a los 3 s " + f1(nv) + " dB · 440 " + f1(n1) + " · 554 " + f1(n2) + " · 659 " + f1(n3) + " · entre notas " + f1(nf) + " dB · de " + f1(mnC) + " a " + f1(mxC));
            float[] cs2 = run(fx("congela", r, "dura", 2, "activo", new float[] { 0, 0, 0.449f, 0, 0.45f, 1 }), ac), cs3 = run(fx("congela", r, "dura", 8, "activo", new float[] { 0, 0, 0.449f, 0, 0.45f, 1, 1.5f, 1, 1.501f, 0 }), ac);
            check("congelar: dura lo que se le dice y se apaga poco a poco; si se suelta, vuelve la canción", rms(cs2, 1.6, 1.9) > rms(ac, 0.5, 0.9) - 4 && rms(cs2, 2.6, 2.7) < rms(cs2, 1.6, 1.9) - 12 && rms(cs2, 2.0, 2.1) > rms(cs2, 1.6, 1.9) - 8 && rms(cs3, 3.2, 5) < -100, "a 1,8 s " + f1(rms(cs2, 1.6, 1.9)) + " · a 2 s " + f1(rms(cs2, 2.0, 2.1)) + " · a 2,6 s " + f1(rms(cs2, 2.6, 2.7)) + " dB");
            check("congelar: hasta que se congela, pasa tal cual", maxDiff(Arrays.copyOf(cg, 2 * (int) (0.88 * SR)), Arrays.copyOf(ac, 2 * (int) (0.88 * SR))) < 1e-6, "");
            // (con un golpe de batería justo antes: se queda con la nota, no con el golpe)
            float[] ag = ac.clone(); Random rg = new Random(3); for (int i = 0; i < SR / 40; i++) { int j = (int) (0.88 * SR) + i; float v = (float) ((rg.nextDouble() * 2 - 1) * 0.8 * Math.exp(-i / (0.006 * SR))); ag[2 * j] += v; ag[2 * j + 1] += v; }
            float[] cb = run(fx("congela", r, "dura", 8, "activo", new float[] { 0, 0, 0.449f, 0, 0.45f, 1 }), ag);
            double g1 = goertzel(cb, 440, 3, 4), gf = goertzelBanda(cb, 2000, 6000, 3, 4);
            check("congelar: con un golpe encima, se queda con la nota y no con el ruido", g1 > gf + 15, "440 " + f1(g1) + " · de 2 a 6 kHz " + f1(gf) + " dB");

            // medio tiempo: cada compás, su primera mitad al doble de largo (y una octava más grave, o en su tono)
            float[] ck = new float[2 * SR * 6]; for (int k = 0; k < 24; k++) for (int i = 0; i < 400; i++) { int j = (int) (k * 0.25 * SR) + i; float v = (float) (0.8 * Math.exp(-i / 60.0) * Math.sin(2 * Math.PI * 3000 * i / SR)); ck[2 * j] = v; ck[2 * j + 1] = v; }
            float[] mt = run(fx("medio", "cada", 4, "tono", -12), ck);
            // (los golpes que entran cada 0,25 s salen cada 0,5 s: en el compás que empieza en 2 s, en 2, 2,5, 3 y 3,5)
            double si = rms(mt, 2.0, 2.02), no = rms(mt, 2.25, 2.27), si2 = rms(mt, 2.5, 2.52), no2 = rms(mt, 2.75, 2.77), si3 = rms(mt, 3.5, 3.52);
            check("medio tiempo: los golpes van al doble de despacio", si > no + 20 && si2 > no2 + 20 && si3 > no + 20, "en su sitio " + f1(si) + ", " + f1(si2) + " y " + f1(si3) + " dB · entre medias " + f1(no) + " y " + f1(no2) + " dB");
            double z1 = zeroCross(run(fx("medio", "cada", 4, "tono", -12), sine(440, 0.4, 4)), 2.2, 3.8), z2 = zeroCross(run(fx("medio", "cada", 4, "tono", 0), sine(440, 0.4, 4)), 2.2, 3.8);
            check("medio tiempo: una octava abajo, o en su tono", Math.abs(z1 / 220 - 1) < 0.02 && Math.abs(z2 / 440 - 1) < 0.04, f1(z1) + " Hz · " + f1(z2) + " Hz");

            // robot: una voz de mentira a 150 Hz que dice «a» y luego «i» sale en la nota elegida (La), y se sigue distinguiendo qué dice
            float[] vz = vocal(150, new double[] { 700, 1150 }, 1.5, new double[] { 300, 2300 }, 1.5);
            float[] ro = run(fx("robot", "nota", 9, "acorde", 0, "claro", 0.2), vz);
            double pA = goertzel(ro, 220, 0.4, 1.4), pV = Math.max(goertzel(ro, 150, 0.4, 1.4), goertzel(ro, 300, 0.4, 1.4));
            check("robot: canta en la nota elegida, no en la de quien canta", pA > pV + 12, "La " + f1(pA) + " dB · la de la voz " + f1(pV) + " dB");
            double aM = banda(ro, 600, 1300, 0.4, 1.4) - banda(ro, 1900, 2700, 0.4, 1.4), iM = banda(ro, 600, 1300, 1.9, 2.9) - banda(ro, 1900, 2700, 1.9, 2.9), aV = banda(vz, 600, 1300, 0.4, 1.4) - banda(vz, 1900, 2700, 0.4, 1.4), iV = banda(vz, 600, 1300, 1.9, 2.9) - banda(vz, 1900, 2700, 1.9, 2.9);
            check("robot: se entiende lo que dice (la «a» no suena como la «i»)", aM > iM + 8, "medios frente a agudos: a " + f1(aM) + " · i " + f1(iM) + " dB (en la voz, " + f1(aV) + " y " + f1(iV) + ")");
            float[] vs = Arrays.copyOf(vz, vz.length + 2 * SR * 2); float[] rs1 = run(fx("robot"), vs);
            check("robot: si no canta nadie, no suena", rms(rs1, 4, 5) < -60 && Math.abs(rms(rs1, 0.4, 2.8) - rms(vz, 0.4, 2.8)) < 5, "en silencio " + f1(rms(rs1, 4, 5)) + " dB · cantando " + f1(rms(rs1, 0.4, 2.8) - rms(vz, 0.4, 2.8)) + " dB frente a la voz");

            // robot que sigue la canción: con «El de la canción», canta el acorde que suena en cada momento (Do mayor y luego La menor)
            {
                float[] va = vocal(150, new double[] { 700, 1150 }, 1.5, new double[] { 700, 1150 }, 1.5);
                NovaTrucos.Robot rk = (NovaTrucos.Robot) fx("robot", "nota", -1, "acorde", 4, "claro", 0); rk.canta = s -> s < 1.5 ? 0 : 21; float[] rc = run(rk, va);
                double doG = Math.max(goertzel(rc, 392, 0.4, 1.4), goertzel(rc, 196, 0.4, 1.4)), doA = Math.max(goertzel(rc, 220, 0.4, 1.4), goertzel(rc, 440, 0.4, 1.4)), laG = Math.max(goertzel(rc, 392, 1.9, 2.9), goertzel(rc, 196, 1.9, 2.9)), laA = Math.max(goertzel(rc, 220, 1.9, 2.9), goertzel(rc, 440, 1.9, 2.9));
                double doE = goertzel(rc, 329.63, 0.4, 1.4), laC = goertzel(rc, 523.25, 1.9, 2.9), laCs = goertzel(rc, 554.4, 1.9, 2.9);
                check("robot: sigue los acordes de la canción (Do mayor y luego La menor)", doG > doA + 12 && laA > laG + 12 && doE > doA + 8 && laC > laCs + 12, "en Do, Sol " + f1(doG) + " y La " + f1(doA) + " dB · en La menor, La " + f1(laA) + " y Sol " + f1(laG) + " dB");
                double salto = 0, norm = 0; for (int i = (int) (1.3 * SR); i < 1.7 * SR; i++) { double dd2 = Math.abs(rc[2 * i] - 2.0 * rc[2 * i - 2] + rc[2 * i - 4]); if (i > 1.495 * SR && i < 1.52 * SR) salto = Math.max(salto, dd2); else norm = Math.max(norm, dd2); }
                check("robot: cambia de acorde sin chasquido", salto < norm * 1.6, f1(salto / norm) + "× lo de al lado");
                NovaTrucos.Robot rn = (NovaTrucos.Robot) fx("robot", "nota", -1, "acorde", 0, "claro", 0); rn.canta = s -> -1; rn.propia = 4; rn.listo(); float[] rm = run(rn, va);   // (no se saben los acordes: la nota de su tono, Mi)
                check("robot: si no se saben los acordes, canta en el tono de la canción", Math.max(goertzel(rm, 329.63, 0.4, 2.8), goertzel(rm, 164.8, 0.4, 2.8)) > Math.max(goertzel(rm, 220, 0.4, 2.8), goertzel(rm, 261.63, 0.4, 2.8)) + 12, "");
                check("robot: con una nota elegida y «El de la canción», quintas", maxDiff(run(fx("robot", "nota", 4, "acorde", 4), va), run(fx("robot", "nota", 4, "acorde", 3), va)) == 0, "");
            }

            // subida afinada: al final de su trozo sube, cada vez más fuerte, hasta la nota de la canción justo en el compás, y ahí se calla
            {
                float[] can = sine(110, 0.2, 7); NovaFx.Reloj re = c -> c * 4 * BEAT;
                for (int como = 0; como < 3; como++) {
                    NovaTrucos.Subida su = (NovaTrucos.Subida) fx("subida", re, "dura", 8, "nota", -1, "como", como, "activo", new float[] { 0.999f, 0, 1, 1 }); su.propia = 16;   // (Mi menor; de 2 a 6 s)
                    float[] y = run(su, can), so = new float[y.length]; for (int i = 0; i < y.length; i++) so[i] = y[i] - can[i];
                    double v1 = rms(so, 2.5, 3), v2 = rms(so, 4, 4.5), v3 = rms(so, 5.4, 5.9);
                    check("subida «" + NovaTrucos.SUBIDAS[como] + "»: crece hasta el compás y ahí se calla", rms(so, 0, 1.95) < -90 && rms(so, 6.05, 7) < -90 && v2 > v1 + 2 && v3 > v2 + 2 && v3 > -22 && v3 < -8, f1(v1) + ", " + f1(v2) + " y " + f1(v3) + " dB");
                    double mi = -200, otra = -200; for (int k = 0; k < 12; k++) for (int o = 0; o < 3; o++) { double v = goertzel(so, 164.81 * Math.pow(2, o + k / 12.0), 5.93, 5.985); if (k == 0) mi = Math.max(mi, v); else if (k != 7 && k != 3 && k != 1 && k != 11) otra = Math.max(otra, v); }
                    check("subida «" + NovaTrucos.SUBIDAS[como] + "»: acaba en la nota de la canción", mi > otra + 5, "Mi " + f1(mi) + " dB · las que no pegan " + f1(otra) + " dB");
                    double ch = 0; for (int i = (int) (1.99 * SR); i < 2.02 * SR; i++) ch = Math.max(ch, Math.abs(so[2 * i] - 2.0 * so[2 * i - 2] + so[2 * i - 4])); check("subida «" + NovaTrucos.SUBIDAS[como] + "»: entra sin chasquido", ch < 0.01, String.format(Locale.US, "%.4f", ch));
                }
                float[] floja = sine(110, 0.02, 7); NovaTrucos.Subida s2 = (NovaTrucos.Subida) fx("subida", re, "dura", 8, "activo", new float[] { 0.999f, 0, 1, 1 }), s3 = (NovaTrucos.Subida) fx("subida", re, "dura", 8, "activo", new float[] { 0.999f, 0, 1, 1 });
                float[] y2 = run(s2, floja), y3 = run(s3, can); for (int i = 0; i < y2.length; i++) { y2[i] -= floja[i]; y3[i] -= can[i]; }
                check("subida: tan fuerte como pide la canción (una canción floja, una subida floja)", Math.abs(rms(y3, 5, 5.9) - rms(y2, 5, 5.9) - 20) < 1.5, f1(rms(y3, 5, 5.9)) + " y " + f1(rms(y2, 5, 5.9)) + " dB");
            }

            // voz troceada: en el primer compás solo canta un trozo (de 1 a 1,25 s); en el siguiente, ese trozo suena donde dice el patrón
            float[] vt = new float[2 * SR * 6]; for (int k = 0; k < 3; k++) for (int i = 0; i < SR / 4; i++) { int j = (int) ((k * 2 + 1) * SR) + i; float e = Math.min(1f, Math.min(i / 200f, (SR / 4 - i) / 200f)), v = (float) (0.4 * e * Math.sin(2 * Math.PI * 330 * i / SR)); vt[2 * j] = v; vt[2 * j + 1] = v; }
            float[] tr = run(fx("trocea", "trozo", 0.25, "patron", 0, "notas", 0), vt);
            int suena = 0, bien = 0; for (int k = 0; k < 16; k++) { double v = rms(tr, 2 + k * 0.125 + 0.01, 2 + k * 0.125 + 0.05); if (v > -30) { suena++; if (Math.abs(goertzel(tr, 330, 2 + k * 0.125 + 0.01, 2 + k * 0.125 + 0.05) - v) < 6) bien++; } }
            check("voz troceada: el trozo que canta se toca varias veces en el compás, con ritmo", suena >= 6 && suena <= 13 && bien == suena, suena + " de 16 sitios");
            float[] tn2 = run(fx("trocea", "trozo", 0.25, "patron", 0, "notas", 1), vt); int otras = 0;
            for (int k = 0; k < 16; k++) { double tt = 2 + k * 0.125; if (rms(tn2, tt + 0.01, tt + 0.05) > -30) { double z = zeroCross(tn2, tt + 0.012, tt + 0.05); if (Math.abs(z / 330 - 1) > 0.08) { otras++; double st12 = 12 * Math.log(z / 330) / Math.log(2); if (Math.min(Math.abs(st12 - 7), Math.min(Math.abs(st12 - 12), Math.min(Math.abs(st12 - 5), Math.min(Math.abs(st12 + 5), Math.abs(st12 + 12))))) > 0.8) otras += 100; } } }
            check("voz troceada con melodía: cambia de nota, y siempre a notas que casan (cuartas, quintas y octavas)", otras >= 2 && otras < 100, otras + " trozos en otra nota");
            check("voz troceada: siempre suena igual", maxDiff(tn2, run(fx("trocea", "trozo", 0.25, "patron", 0, "notas", 1), vt)) == 0, "");
            // (si se enciende a mitad, ya sabe lo que se cantó antes)
            float[] tm = run(fx("trocea", r, "trozo", 0.25, "m", new float[] { 0, 0, 0.99f, 0, 1, 1 }), vt);
            check("voz troceada: al encenderse ya sabe lo que se acaba de cantar", rms(tm, 2.0, 2.9) > -30 && maxDiff(Arrays.copyOf(tm, 2 * (int) (1.95 * SR)), Arrays.copyOf(vt, 2 * (int) (1.95 * SR))) < 1e-6, f1(rms(tm, 2.0, 2.9)) + " dB");
            // (encendidos desde el principio, sin saber aún qué ha sonado: pasan de la canción a lo suyo sin chasquido)
            float[] s2 = sine(220, 0.4, 4.2), sm = run(fx("medio"), s2), sr = run(fx("trocea"), s2); double chM = 0, chT = 0, nor = 0;
            for (int i = (int) (1.95 * SR); i < 2.1 * SR; i++) { chM = Math.max(chM, Math.abs(sm[2 * i] - 2.0 * sm[2 * i - 2] + sm[2 * i - 4])); chT = Math.max(chT, Math.abs(sr[2 * i] - 2.0 * sr[2 * i - 2] + sr[2 * i - 4])); nor = Math.max(nor, Math.abs(s2[2 * i] - 2.0 * s2[2 * i - 2] + s2[2 * i - 4])); }
            check("medio tiempo y voz troceada: empiezan sin chasquido", chM < nor * 6 && chT < nor * 12, "frente a la onda: " + f1(chM / nor) + "× y " + f1(chT / nor) + "×");
            // (y el robot, igual de fuerte con una voz floja, con una fuerte y con otro acorde)
            double vf = 0, vmx = 0; for (float am : new float[] { 0.05f, 1 }) for (int aa = 0; aa < 4; aa++) { float[] vq = vz.clone(); for (int i = 0; i < vq.length; i++) vq[i] *= am; double d = rms(run(fx("robot", "nota", 4, "acorde", aa), vq), 0.6, 2.8) - rms(vq, 0.6, 2.8); vf += Math.abs(d); vmx = Math.max(vmx, Math.abs(d)); }
            check("robot: suena igual de fuerte que la voz, sea floja o fuerte y con cualquier acorde", vmx < 2, "de media " + f1(vf / 8) + " dB, lo que más " + f1(vmx));
            // en el catálogo
            NovaFx.Tipo rb = NovaFx.tipo("robot"), bd = NovaFx.tipo("trocea");
            check("los nuevos, en el catálogo: con su familia y sus mandos en palabras", NovaFx.TIPOS.length == 46 && NovaFx.unaVez("subida") && NovaFx.FAMILIAS.length == NovaFx.FAMILIA_NOMBRE.length && rb.familia.equals("voz") && NovaFx.tipo("trocea").familia.equals("voz")
                && rb.p[rb.idx("nota")].texto(9).equals("La") && rb.p[rb.idx("nota")].texto(-1).equals("La de la canción") && bd.p[2].texto(0).equals("Su nota") && bd.p[2].texto(1).equals("Melodía 1") && NovaFx.unaVez("congela") && rb.p[rb.idx("acorde")].texto(2).equals("Acorde menor") && NovaFx.tipo("alrededor").p[0].texto(16).equals("4 compases"), NovaFx.TIPOS.length + " efectos · " + NovaFx.tipo("alrededor").p[0].texto(16));
        }

        // ---------------------------------------------------------------- 8 · curvas, mezcla y partitura
        System.out.println("== 8 · curvas, mezcla y partitura");
        {
            NovaFx.Reloj r = c -> c * 4 * BEAT;
            NovaFx.Efecto e = fx("paso_bajo", r, "frec", new float[] { 0, 20000, 1, 300 });
            float[] o = run(e, sine(3000, 0.3, 2.5));
            double early = rms(o, 0.05, 0.25) - rms(sine(3000, 0.3, 1), 0.05, 0.25), late = rms(o, 2.1, 2.4) - rms(sine(3000, 0.3, 1), 0.05, 0.25);
            check("curva: el filtro se cierra a lo largo de un compás", Math.abs(early) < 2 && late < -30, "al principio " + f1(early) + " dB · al final " + f1(late) + " dB");
            float[] o2 = run(fx("bitcrusher", "bits", 3, "m", 0.0f), sine(300, 0.4, 0.5));
            check("mezcla 0 en serie: pasa tal cual", maxDiff(o2, sine(300, 0.4, 0.5)) < 1e-6, "");
        }
        {
            List<NovaFx.Spec> l = new ArrayList<>();
            l.add(new NovaFx.Spec("reverb_sala").m(0.3f).p("tamano", 0.7f).c("m", 0, 0, 2.5f, 0.35f).nova());
            l.add(new NovaFx.Spec("eq").p("graves", -2.5f).p("agudos", 1.5f));
            NovaFx.Spec off = new NovaFx.Spec("bitcrusher"); off.on = false; l.add(off);
            String j1 = NovaFx.Spec.json(l), j2 = NovaFx.Spec.json(NovaFx.Spec.lista(j1));
            check("partitura de efectos: se escribe y se lee igual", j1.equals(j2) && NovaFx.Spec.lista(j1).size() == 3, j1);
            check("partitura rota o vacía: lista vacía, sin cerrarse", NovaFx.Spec.lista("[{\"t\":\"reverb_sala\",").isEmpty() && NovaFx.Spec.lista(null).isEmpty() && NovaFx.Spec.lista("[{\"t\":\"no_existe\"}]").isEmpty(), "");
            NovaFx.Par fr = NovaFx.tipo("paso_bajo").p[0], tm = NovaFx.tipo("ping_pong").p[0];
            check("mandos: escala de notas y textos", Math.abs(fr.valor(fr.pos(1000)) - 1000) < 0.5 && fr.texto(1200).equals("1,2 kHz") && tm.texto(0.25f).equals("1/4 de golpe") && NovaFx.tipo("eq").p[0].texto(-3).equals("−3,0 dB"),
                fr.texto(1200) + " · " + tm.texto(0.25f) + " · " + NovaFx.tipo("eq").p[0].texto(-3) + " · " + NovaFx.tipo("formante").p[0].texto(2));
        }

        // ---------------------------------------------------------------- 8b · (8.0 fase 2) vaivenes y curvas dibujadas
        System.out.println("== 8b · vaivenes y curvas dibujadas");
        {
            // un paso bajo con su frecuencia en vaivén (ola, cada compás): el tono de 2 kHz sube y baja con el compás
            NovaFx.Spec s = new NovaFx.Spec("paso_bajo").p("frec", 2000).v("frec", 0, 4, 0.8f);
            NovaFx.Efecto e = NovaFx.crear(s, BEAT, 0, c -> c * 4 * BEAT);
            float[] o = run(e, sine(2000, 0.3, 4.5));
            // (golpe 0: el centro; golpe 1: arriba, más abierto; golpe 3: abajo, más cerrado)
            double vUp = rms(o, 0.45, 0.55), vDn = rms(o, 1.45, 1.55), vUp2 = rms(o, 2.45, 2.55), vDn2 = rms(o, 3.45, 3.55);
            check("vaivén (ola, cada compás): el filtro se abre y se cierra al ritmo, una y otra vez", vUp - vDn > 12 && vUp2 - vDn2 > 12 && Math.abs(vUp - vUp2) < 1.5 && finite(o),
                "arriba " + f1(vUp) + " dB · abajo " + f1(vDn) + " dB · arriba otra vez " + f1(vUp2) + " dB · abajo " + f1(vDn2) + " dB");
            // la mezcla en vaivén cuadrado (cada 2 golpes): medio golpe sonando el efecto y medio golpe sin él
            NovaFx.Spec sq = new NovaFx.Spec("bitcrusher").p("bits", 3).m(0.5f).v("m", 2, 2, 1);
            float[] in = sine(300, 0.4, 2.2), o2 = run(NovaFx.crear(sq, BEAT, 0, null), in);
            double wet = rms(minus(o2, in), 0.1, 0.4), dry = rms(minus(o2, in), 0.6, 0.9);
            check("vaivén de la mezcla (cuadrado): entra y sale al ritmo", wet > -25 && dry < -80, "con efecto " + f1(wet) + " dB · sin efecto " + f1(dry) + " dB");
            // al azar: cambia en cada vuelta, pero siempre igual (el mismo remix suena igual dos veces)
            NovaFx.Vaiven az = new NovaFx.Vaiven(new float[] { 5, 1, 1, 0 });
            boolean igual = true, moves = false; double prev = az.onda(0.1);
            for (int k = 1; k < 16; k++) { double v = az.onda(k + 0.1); if (Math.abs(v - prev) > 0.05) moves = true; prev = v; if (v != new NovaFx.Vaiven(new float[] { 5, 1, 1, 0 }).onda(k + 0.6) || v < -1 || v > 1) igual = false; }
            check("vaivén al azar: un valor por vuelta, entre −1 y 1, y siempre el mismo", igual && moves, "");
            // en la partitura
            List<NovaFx.Spec> l = new ArrayList<>();
            l.add(new NovaFx.Spec("resonante").p("frec", 900).v("frec", 1, 8, 0.5f).v("m", 0, 2, 0.3f).c("reso", 0, 0.2f, 4, 0.9f));
            String j1 = NovaFx.Spec.json(l), j2 = NovaFx.Spec.json(NovaFx.Spec.lista(j1));
            NovaFx.Spec back = NovaFx.Spec.lista(j1).get(0);
            check("vaivenes en la partitura: se escriben y se leen igual", j1.equals(j2) && back.v.size() == 2 && back.v.get("frec")[1] == 8 && back.copia().v.get("m")[2] == 0.3f, j1);
            check("vaivén roto (forma o cada raros): se arregla al leerlo", NovaFx.Spec.lista("[{\"t\":\"paso_bajo\",\"v\":{\"frec\":[9,0,7]}}]").get(0).v.get("frec")[0] == 5
                && NovaFx.Spec.lista("[{\"t\":\"paso_bajo\",\"v\":{\"frec\":[9,0,7]}}]").get(0).v.get("frec")[1] == 4, "");
            // una curva dibujada (33 puntos, como las del Estudio) con un vaivén encima: el vaivén va alrededor de la curva
            float[] pts = new float[66];
            NovaFx.Par fr = NovaFx.tipo("paso_bajo").p[0];
            for (int k = 0; k < 33; k++) { pts[2 * k] = k * 2 / 32f; pts[2 * k + 1] = fr.valor(0.3f + 0.6f * k / 32f); }
            NovaFx.Spec dib = new NovaFx.Spec("paso_bajo").c("frec", pts).v("frec", 0, 1, 0.1f);
            NovaFx.Efecto eDib = NovaFx.crear(dib, BEAT, 0, c -> c * 4 * BEAT);
            float[] o3 = run(eDib, sine(1500, 0.3, 4.2));
            check("curva dibujada con vaivén: se abre a lo largo de dos compases", rms(o3, 3.6, 4.0) - rms(o3, 0.05, 0.45) > 10 && finite(o3),
                "al principio " + f1(rms(o3, 0.05, 0.45)) + " dB · al final " + f1(rms(o3, 3.6, 4.0)) + " dB");
        }

        // ---------------------------------------------------------------- 9 · la revisión (LUFS)
        System.out.println("== 9 · la revisión");
        {
            NovaFx.Medidor m = new NovaFx.Medidor();
            float[] s = sine(1000, 0.1, 10);
            for (int i = 0; i < s.length / 2; i++) { m.antes(s[2 * i], s[2 * i + 1]); m.sale(s[2 * i], s[2 * i + 1]); }
            double l = m.lufs();
            check("seno de 1 kHz a -20 dB en los dos lados: -20 LUFS", Math.abs(l + 20) < 0.3, f1(l) + " LUFS");
            NovaFx.Medidor m2 = new NovaFx.Medidor();
            float[] s2 = sine(1000, 0.1, 10), s3 = sine(1000, 0.4, 10);
            for (int i = 0; i < s2.length / 2; i++) m2.sale(s2[2 * i], s2[2 * i + 1]);
            for (int i = 0; i < s3.length / 2; i++) { m2.antes(s3[2 * i] * 3, s3[2 * i + 1] * 3); m2.sale(s3[2 * i], s3[2 * i + 1]); }
            double a1 = m2.lufs(m2.at(1), m2.at(9)), a2 = m2.lufs(m2.at(11), m2.at(19));
            check("tramos: un salto de 12 dB se ve", Math.abs((a2 - a1) - 12) < 0.5 && m2.satura > 0 && m2.aplasta > 0, "primer tramo " + f1(a1) + " · segundo " + f1(a2) + " LUFS · satura " + m2.satura + " · aplasta " + m2.aplasta);
            NovaFx.Medidor m3 = new NovaFx.Medidor();
            for (int i = 0; i < SR * 5; i++) m3.sale(0, 0);
            check("silencio: -70", m3.lufs() <= -70, f1(m3.lufs()));
        }

        // ---------------------------------------------------------------- 10 · lo que tarda (el móvil va unas 3 o 4 veces más despacio)
        System.out.println("== 10 · lo que tarda");
        {
            float[] big = noise(0.3, 60);
            StringBuilder sb = new StringBuilder(); double worst = 0; String wn = "";
            for (NovaFx.Tipo t : NovaFx.TIPOS) {
                NovaFx.Spec s = new NovaFx.Spec(t.id);
                if (NovaFx.unaVez(t.id)) s.c("activo", 0, 1, 1000, 1);
                NovaFx.Efecto e = NovaFx.crear(s, BEAT, 0, c -> c * 2);
                long a0 = System.nanoTime(); run(e, big); double x = (System.nanoTime() - a0) / 1e6;
                sb.append(t.id).append(' ').append(String.format(Locale.US, "%.0f", x)).append(" ms · ");
                if (x > worst) { worst = x; wn = t.id; }
            }
            System.out.println("      por minuto de sonido: " + sb);
            check("el más lento, por minuto de sonido", worst < 3000, wn + " " + String.format(Locale.US, "%.0f ms", worst));
        }
        System.out.println();
        System.out.println(oks + " de " + (oks + fails) + " bien");
        System.exit(fails == 0 ? 0 : 1);
    }

    static double peakAt(float[] b, double a, double z) { double p = 0; for (int i = (int) (a * SR); i < Math.min(b.length / 2, (int) (z * SR)); i++) p = Math.max(p, Math.abs(b[2 * i])); return p; }
    static float[] minus(float[] x, float[] y) { float[] o = new float[x.length]; for (int i = 0; i < x.length; i++) o[i] = x[i] - y[i]; return o; }
    static double maxDiff(float[] x, float[] y) { double d = 0; for (int i = 0; i < Math.min(x.length, y.length); i++) d = Math.max(d, Math.abs(x[i] - y[i])); return d; }
    /** Nivel (dB) de una frecuencia en [a, b) s del canal izquierdo. */
    static double goertzel(float[] b, double f, double a, double z) {
        int i0 = (int) (a * SR), i1 = Math.min(b.length / 2, (int) (z * SR)); double w = 2 * Math.PI * f / SR, c = 2 * Math.cos(w), s1 = 0, s2 = 0;
        for (int i = i0; i < i1; i++) { double s = b[2 * i] + c * s1 - s2; s2 = s1; s1 = s; }
        double pw = s1 * s1 + s2 * s2 - c * s1 * s2; return 10 * Math.log10(pw / ((i1 - i0) * (double) (i1 - i0)) + 1e-30);
    }
    /** Frecuencia (Hz) por los cruces por cero del canal izquierdo en [a, b) s. */
    static double zeroCross(float[] b, double a, double z) { int i0 = (int) (a * SR), i1 = Math.min(b.length / 2, (int) (z * SR)); int k = 0; for (int i = i0 + 1; i < i1; i++) if ((b[2 * i - 2] < 0) != (b[2 * i] < 0)) k++; return k / 2.0 / (z - a); }
}
