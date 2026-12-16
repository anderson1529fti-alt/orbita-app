import java.io.*;
import java.util.Random;

/**
 * 8.4 beta 10 · Prueba de la grabación del karaoke (NovaToma): que tu voz quede en su sitio (con lo que tarda el
 * micrófono y lo que bailan los tiempos), a buen volumen, sin huecos, sin pasarse del máximo, y con otro tono igual de larga.
 */
public class PruebaToma {
    static int ok = 0, mal = 0;
    static void mira(String q, boolean b, String d) { if (b) ok++; else mal++; System.out.println((b ? "  bien  " : "  MAL   ") + q + "  (" + d + ")"); }

    public static void main(String[] a) throws Exception {
        File D = new File(System.getProperty("java.io.tmpdir"), "pruebatoma" + System.nanoTime()); D.mkdirs();
        int SR = 44100; double dur = 12;
        long tr = (long) (dur * SR);
        // la música: un golpe cada medio segundo (graves) y un acorde suave; la voz del cantante, de 2 a 4 s y de 7 a 9 s
        File fi = new File(D, "inst.pcm"), fv = new File(D, "voz.pcm");
        try (OutputStream oi = new BufferedOutputStream(new FileOutputStream(fi)); OutputStream ov = new BufferedOutputStream(new FileOutputStream(fv))) {
            for (long i = 0; i < tr; i++) {
                double t = i / (double) SR, ph = t % 0.5;
                double m = 0.35 * Math.exp(-ph * 18) * Math.sin(2 * Math.PI * 60 * ph) + 0.06 * (Math.sin(2 * Math.PI * 220 * t) + Math.sin(2 * Math.PI * 277 * t));
                double v = ((t > 2 && t < 4) || (t > 7 && t < 9)) ? 0.2 * Math.sin(2 * Math.PI * 330 * t) : 0;
                int mi = (int) Math.round(m * 32767), vi = (int) Math.round(v * 32767);
                oi.write(mi); oi.write(mi >> 8); oi.write(mi); oi.write(mi >> 8);
                ov.write(vi); ov.write(vi >> 8);
            }
        }
        // tú: un «la» (440 Hz) flojo (el micrófono llega bajo) de 2,0 a 3,0 s; el micrófono lo da 0,18 s tarde, a trozos de
        // 20 ms con los tiempos bailando ±6 ms; paras de 5 a 6 s (no se escribe) y sigues
        double lat = 0.18; int MS = NovaToma.SR_MIC;
        File ft = new File(D, "toma.pcm");
        NovaToma toma = new NovaToma(ft);
        Random rnd = new Random(3);
        float[] ch = new float[320];
        for (int c = 0; c * 320 < 11 * MS; c++) {
            double fin = (c + 1) * 320 / (double) MS;      // cuándo llega (en la canción)
            if (fin > 5 && fin < 6) continue;
            for (int i = 0; i < 320; i++) {
                double tt = (c * 320 + i) / (double) MS - lat;   // lo que cantaste en este momento de la canción
                ch[i] = (tt >= 2.0 && tt < 3.0) ? (float) (0.02 * Math.sin(2 * Math.PI * 440 * tt)) : (float) (0.0005 * (rnd.nextDouble() - 0.5));
            }
            toma.escribe(ch, 320, fin + (rnd.nextDouble() - 0.5) * 0.012);
        }
        mira("lo grabado: unos 10 s (sin la pausa)", Math.abs(toma.segundos() - 10) < 0.2, String.format("%.2f s", toma.segundos()));
        toma.close();
        float[] voz = NovaToma.lee(ft);
        // sin huecos en el «la»: medidas de 5 ms sin nada dentro de la nota
        int huecos = 0;
        for (double t = 2.2; t < 2.95; t += 0.005) {
            int q = (int) Math.round(t * MS); double s = 0;
            for (int k = q; k < q + 80; k++) s += voz[k] * voz[k];
            if (Math.sqrt(s / 80) < 0.003) huecos++;
        }
        mira("tu nota grabada sin huecos ni cortes", huecos == 0, huecos + " huecos");
        double mus = NovaToma.rmsMusica(fi, tr), vr = NovaToma.rmsVoz(fv, tr);
        float g = NovaToma.ganancia(voz, mus, vr);
        mira("la voz del cantante medida (0,14)", Math.abs(vr - 0.2 / Math.sqrt(2)) < 0.02, String.format("%.3f", vr));
        mira("tu voz se sube para que se oiga como la suya (×10)", Math.abs(g - 0.1414 / (0.02 / Math.sqrt(2))) < 1.2, String.format("×%.2f", g));

        // la mezcla, con el retraso medido
        NovaKaraoke.Fuente m = new NovaKaraoke.Fuente(fi, fv, () -> tr);
        m.acabada(); m.setGuia(0f);
        NovaToma.Mezcla mz = new NovaToma.Mezcla(m, voz, g, lat, tr);
        float[] out = new float[(int) tr * 2 + 4096]; int n = 0; float[] buf = new float[2048 * 2];
        while (true) { int k = mz.read(buf, 2048); if (k < 0) break; if (k == 0) continue; System.arraycopy(buf, 0, out, n * 2, k * 2); n += k; }
        mira("la mezcla dura lo que la canción", Math.abs(n - tr) < 10, n + " / " + tr);
        // dónde empieza tu «la» en la mezcla: la mezcla menos la música
        double em = 0, ev = 0; int on = -1;
        try (RandomAccessFile r = new RandomAccessFile(fi, "r")) {
            byte[] bb = new byte[(int) tr * 4]; r.readFully(bb);
            float mx = 0;
            for (int i = 0; i < n; i++) {
                double mu = (short) ((bb[4 * i] & 0xff) | (bb[4 * i + 1] << 8)) / 32768.0;
                double d = out[2 * i] - mu;
                if (on < 0 && Math.abs(d) > 0.05) on = i;
                double t = i / (double) SR;
                if (t > 2.2 && t < 2.8) { ev += d * d; em += 1; }
                mx = Math.max(mx, Math.abs(out[2 * i]));
            }
            double vrms = Math.sqrt(ev / Math.max(1, em));
            mira("tu voz entra donde cantaste (2,00 s ±30 ms)", Math.abs(on / (double) SR - 2.0) < 0.03, String.format("%.3f s", on / (double) SR));
            mira("tu voz suena como la del cantante (0,14 ±25 %)", Math.abs(vrms - 0.1414) < 0.035, String.format("%.3f", vrms));
            mira("nada pasa del máximo", mx <= 1.0f, String.format("pico %.3f", mx));
        }
        // fuerte de más: se redondea suave
        NovaKaraoke.Fuente m2 = new NovaKaraoke.Fuente(fi, fv, () -> tr); m2.acabada(); m2.setGuia(0f);
        NovaToma.Mezcla mz2 = new NovaToma.Mezcla(m2, voz, 80f, lat, tr);
        float mx2 = 0;
        while (true) { int k = mz2.read(buf, 2048); if (k < 0) break; for (int i = 0; i < k * 2; i++) mx2 = Math.max(mx2, Math.abs(buf[i])); }
        mira("muy fuerte: se redondea sin pasar de 1", mx2 <= 1.0f && mz2.recortes > 0, String.format("pico %.3f, %d redondeos", mx2, mz2.recortes));
        // con otro tono (+2): igual de larga
        NovaKaraoke.Fuente m3 = new NovaKaraoke.Fuente(fi, fv, () -> tr); m3.acabada(); m3.setGuia(0f); m3.setTono(2);
        NovaToma.Mezcla mz3 = new NovaToma.Mezcla(m3, voz, g, lat, tr);
        long n3 = 0;
        while (true) { int k = mz3.read(buf, 2048); if (k < 0) break; n3 += k; }
        mira("con otro tono dura lo mismo (±1 %)", Math.abs(n3 - tr) < tr * 0.01, n3 + " / " + tr);
        // sin voz grabada: no se sube nada
        mira("sin voz grabada: ganancia 1", NovaToma.ganancia(new float[MS * 5], mus, vr) == 1f, "");
        for (File f : D.listFiles()) f.delete(); D.delete();
        System.out.println("\n" + ok + "/" + (ok + mal) + " bien");
        if (mal > 0) System.exit(1);
    }
}
