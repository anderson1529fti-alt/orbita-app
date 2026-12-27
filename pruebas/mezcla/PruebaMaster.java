import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 8.0 fase 7 · La prueba del mastering (pruebas/mezcla/master.sh): las tres bandas suman lo mismo, el volumen (LUFS) y
 * el pico real se miden como dice la norma (y como los mide ffmpeg), el limitador no deja pasar nada del techo, Nova
 * corrige lo que tiene que corregir en un remix de mentira (una canción mucho más fuerte, un paso con dos bajos, graves
 * en contra) y no toca uno que está bien, el crudo vuelve igual, y el WAV y el FLAC se leen con ffmpeg tal cual (el FLAC,
 * bit a bit y con su huella MD5).
 */
public class PruebaMaster {
    static final int SR = NovaMaster.SR;
    static int fails = 0;
    static File dir;
    static void check(String name, boolean ok, String info) { System.out.println((ok ? "BIEN  " : "MAL   ") + name + "  " + info); if (!ok) fails++; }
    static String f(double v) { return String.format(Locale.US, "%.2f", v); }
    static double db(double x) { return 20 * Math.log10(Math.abs(x) + 1e-12); }

    public static void main(String[] a) throws Exception {
        dir = new File(a.length > 0 ? a[0] : System.getProperty("java.io.tmpdir"), "master");
        dir.mkdirs();
        System.out.println("== 8.0 fase 7 · mastering");
        bandas();
        medir();
        limitador();
        crudo();
        remixMal();
        remixBien();
        remixPaso();
        remixTrozos();
        wavFlac();
        velocidad();
        System.out.println(fails == 0 ? "TODO BIEN" : ("FALLOS: " + fails));
        if (fails > 0) System.exit(1);
    }

    // ---------------------------------------------------------------- 1 · las tres bandas
    static void bandas() {
        double peor = 0; StringBuilder s = new StringBuilder();
        for (double fq : new double[] { 40, 120, 400, 1000, 5000, 9000, 15000 }) {
            NovaMaster.Split sp = new NovaMaster.Split();
            double mx = 0;
            for (int i = 0; i < SR; i++) {
                sp.run(Math.sin(2 * Math.PI * fq * i / SR));
                if (i > SR / 2) mx = Math.max(mx, Math.abs(sp.lo + sp.mi + sp.hi));
            }
            peor = Math.max(peor, Math.abs(db(mx))); s.append((int) fq).append(" Hz ").append(f(db(mx))).append(" · ");
        }
        check("bandas: las tres juntas suenan igual en todas las frecuencias (±0,05 dB)", peor < 0.05, s.toString());
        // cada banda, en su sitio
        NovaMaster.Split sp = new NovaMaster.Split();
        double lo = 0, hi = 0;
        for (int i = 0; i < SR; i++) { sp.run(Math.sin(2 * Math.PI * 50 * i / SR)); if (i > SR / 2) { lo = Math.max(lo, Math.abs(sp.lo)); hi = Math.max(hi, Math.abs(sp.hi)); } }
        check("bandas: un bajo de 50 Hz va a los graves", db(lo) > -0.5 && db(hi) < -60, "graves " + f(db(lo)) + " dB · agudos " + f(db(hi)) + " dB");
    }

    // ---------------------------------------------------------------- 2 · medir (LUFS y pico real)
    static void medir() throws Exception {
        NovaMaster.Mide m = new NovaMaster.Mide(true);
        for (int i = 0; i < SR * 10; i++) { double v = 0.1 * Math.sin(2 * Math.PI * 997 * i / SR); m.push(v, v); }
        check("medir: un seno de 997 Hz a -20 dBFS en los dos canales da -20 LUFS", Math.abs(m.lufs() + 20) < 0.1, f(m.lufs()) + " LUFS");
        // el pico entre muestras: un seno a SR/4 desfasado 45°: las muestras quedan a 0,354 y el pico real es 0,5
        NovaMaster.Mide t = new NovaMaster.Mide(true);
        for (int i = 0; i < SR; i++) { double v = 0.5 * Math.sin(2 * Math.PI * (SR / 4.0) * i / SR + Math.PI / 4); t.push(v, v); }
        check("medir: el pico real ve lo que cae entre muestras (seno a 11 kHz: -9,0 dB en muestras, -6,0 dB de verdad)", Math.abs(t.tpDb() + 6.02) < 0.15 && Math.abs(t.picoDb() + 9.03) < 0.05, "muestras " + f(t.picoDb()) + " · real " + f(t.tpDb()) + " dBTP");
        // ruido rosa (más o menos) y lo mismo con ffmpeg
        float[] x = rosa(SR * 12, 0.2, 7);
        NovaMaster.Mide r = new NovaMaster.Mide(true); r.push(x, x.length / 2);
        File w = new File(dir, "rosa.wav"); escribeF(w, x);
        double[] ff = ebur(w);
        check("medir: con ruido, el mismo volumen y el mismo pico real que ffmpeg (±0,2)", ff != null && Math.abs(ff[0] - r.lufs()) < 0.2 && Math.abs(ff[1] - r.tpDb()) < 0.25,
            "Órbita " + f(r.lufs()) + " LUFS " + f(r.tpDb()) + " dBTP · ffmpeg " + (ff == null ? "?" : f(ff[0]) + " LUFS " + f(ff[1]) + " dBTP"));
    }

    // ---------------------------------------------------------------- 3 · el limitador
    static void limitador() throws Exception {
        // un ruido con golpes muy por encima de 0 dB (+9 dB) y agudos que caen entre muestras
        int n = SR * 8;
        float[] x = rosa(n, 0.5, 3);
        for (int b = 0; b < 16; b++) for (int i = 0; i < 2000; i++) { int k = b * SR / 2 + i; double env = Math.exp(-i / 400.0) * 2.8; double v = env * Math.sin(2 * Math.PI * (SR / 4.0) * k / SR + Math.PI / 4); x[2 * k] += v; x[2 * k + 1] += v; }
        NovaMaster.Ajuste aj = new NovaMaster.Ajuste();
        aj.techo = -1; aj.gain = 0; aj.thr[0] = aj.thr[1] = aj.thr[2] = 99;
        File c = new File(dir, "lim.pcm");
        try (NovaMaster.Escritor e = new NovaMaster.Escritor(c)) { e.write(x, n); }
        NovaMaster.Mide m = new NovaMaster.Mide(true);
        float[] out = new float[n * 2]; int at = 0;
        try (NovaMaster.Toca t = new NovaMaster.Toca(c, aj, m)) { float[] buf = new float[2048 * 2]; int k; while ((k = t.read(buf, 2048)) >= 0) { System.arraycopy(buf, 0, out, at * 2, k * 2); at += k; } }
        File w = new File(dir, "lim.wav"); escribeF(w, out);
        double[] ff = ebur(w);
        check("limitador: nada pasa de -1 dBTP aunque entre a +9 dB (Órbita y ffmpeg)", m.tpDb() <= -1.0 + 0.02 && ff != null && ff[1] <= -0.95, "entra " + f(db(peak(x))) + " dB · sale " + f(m.tpDb()) + " dBTP · ffmpeg " + (ff == null ? "?" : f(ff[1])));
        // un golpe suelto: sale en su sitio (el retraso del limitador se quita) y salen todas las tramas
        float[] g = new float[SR * 2 * 2]; g[2 * SR] = 0.5f; g[2 * SR + 1] = 0.5f;
        File c2 = new File(dir, "golpe.pcm");
        try (NovaMaster.Escritor e = new NovaMaster.Escritor(c2)) { e.write(g, SR * 2); }
        float[] o2 = new float[g.length]; int at2 = 0;
        try (NovaMaster.Toca t = new NovaMaster.Toca(c2, aj, null)) { float[] buf = new float[2048 * 2]; int k; while ((k = t.read(buf, 2048)) >= 0) { System.arraycopy(buf, 0, o2, at2 * 2, k * 2); at2 += k; } }
        int first = -1; for (int i = 0; i < SR * 2 && first < 0; i++) if (Math.abs(o2[2 * i]) > 0.01) first = i;
        check("limitador: sale todo y en su sitio (un golpe en la trama 44100 sale en la 44100)", at == n && at2 == SR * 2 && first == SR, at + " de " + n + " · golpe en " + first);
    }

    // ---------------------------------------------------------------- 4 · el crudo
    static void crudo() throws Exception {
        float[] x = rosa(SR * 3, 0.9, 11);
        x[100] = 3.5f;   // (hasta +12 dB cabe)
        File c = new File(dir, "crudo.pcm");
        try (NovaMaster.Escritor e = new NovaMaster.Escritor(c)) { e.write(x, x.length / 2); }
        float[] y = new float[x.length]; int at = 0;
        try (NovaMaster.Lector l = new NovaMaster.Lector(c)) { float[] buf = new float[1000 * 2]; int k; while ((k = l.read(buf, 1000)) >= 0) { System.arraycopy(buf, 0, y, at * 2, k * 2); at += k; } }
        double mx = 0; for (int i = 0; i < x.length; i++) mx = Math.max(mx, Math.abs(x[i] - y[i]));
        check("crudo: lo que se guarda vuelve igual (error de menos de 2 bits, con 12 dB de margen)", at == x.length / 2 && mx < 2.5 / (32767 * 0.25), "error " + String.format(Locale.US, "%.6f", mx) + " · " + c.length() / 1024 + " KB por 3 s");
    }

    // ---------------------------------------------------------------- 5 · un remix con problemas
    /** Una canción de mentira en dos capas, {graves (bombo y bajo), resto (acordes y charles)}; bajoContra: el bajo, en contra en un canal. */
    static float[][] cancion(int n, double vol, double nota, long seed, boolean bajoContra) {
        float[] g = new float[n * 2], x = new float[n * 2];
        Random r = new Random(seed);
        double beat = SR * 60 / 124.0;
        for (int i = 0; i < n; i++) {
            double t = i / (double) SR, pb = (i % beat) / beat;
            double kick = Math.exp(-pb * 18) * Math.sin(2 * Math.PI * (50 + 80 * Math.exp(-pb * 30)) * t) * 0.9;
            double bass = 0.35 * Math.sin(2 * Math.PI * nota * t) * (pb < 0.8 ? 1 : 0.3);
            double ch = 0.12 * (Math.sin(2 * Math.PI * nota * 4 * t) + Math.sin(2 * Math.PI * nota * 5 * t) + Math.sin(2 * Math.PI * nota * 6 * t));
            double hat = (r.nextDouble() * 2 - 1) * 0.06 * Math.exp(-((i + beat / 2) % beat) / beat * 25);
            g[2 * i] = (float) ((kick + bass) * vol); g[2 * i + 1] = (float) ((kick + (bajoContra ? -bass : bass)) * vol);
            x[2 * i] = (float) ((ch + hat + (r.nextDouble() * 2 - 1) * 0.01) * vol); x[2 * i + 1] = (float) ((ch * 0.9 + hat) * vol);
        }
        return new float[][] { g, x };
    }
    static class Mezcla { float[] x; NovaMaster.Tramos t; }
    /**
     * Canciones de 24 s con pasos de 6 s (fundido de igual potencia). dobleBajo: en el 2.º paso los graves de las dos van
     * enteros (lo demás, fundido); entero: en el 2.º paso las dos suenan enteras a la vez.
     */
    static Mezcla mezcla(double[] vols, boolean dobleBajo, boolean contra, boolean entero) {
        int song = SR * 24, x = SR * 6, n = vols.length;
        int total = n * song - (n - 1) * x;
        float[] out = new float[total * 2];
        double[] manda = new double[n], acaba = new double[n], pa = new double[n], pz = new double[n];
        double[] notas = { 55, 49, 61.7, 52 };
        for (int s = 0; s < n; s++) {
            int st = s * (song - x);
            float[][] c = cancion(song, vols[s], notas[s % 4], 100 + s, contra && s == 1);
            for (int i = 0; i < song; i++) {
                double g = 1;
                if (s > 0 && i < x) g = Math.sin(i / (double) x * Math.PI / 2);
                if (s < n - 1 && i >= song - x) g = Math.cos((i - (song - x)) / (double) x * Math.PI / 2);
                double gg = g;
                boolean p2 = (s == 1 && i >= song - x) || (s == 2 && i < x);
                if (dobleBajo && p2) gg = 1;
                if (entero && p2) { g = 1; gg = 1; }
                out[2 * (st + i)] += c[0][2 * i] * gg + c[1][2 * i] * g; out[2 * (st + i) + 1] += c[0][2 * i + 1] * gg + c[1][2 * i + 1] * g;
            }
            pa[s] = st / (double) SR; pz[s] = (st + x) / (double) SR;
            manda[s] = s == 0 ? 0 : (st + x / 2.0) / SR;
        }
        for (int s = 0; s < n; s++) acaba[s] = s + 1 < n ? manda[s + 1] : total / (double) SR;
        Mezcla m = new Mezcla(); m.x = out; m.t = new NovaMaster.Tramos(manda, acaba, pa, pz, total / (double) SR);
        return m;
    }
    static String masteriza(Mezcla mz, String nombre, NovaMaster.Ajuste[] ajOut, NovaMaster.Mide[] antesOut) throws Exception {
        File c = new File(dir, nombre + ".pcm");
        NovaMaster.Mide antes = new NovaMaster.Mide(false);
        try (NovaMaster.Escritor e = new NovaMaster.Escritor(c)) { antes.push(mz.x, mz.x.length / 2); e.write(mz.x, mz.x.length / 2); }
        NovaMaster.Ajuste aj = NovaMaster.decide(antes, mz.t, -14, -1);
        NovaMaster.ajusta(c, aj, null, null);
        NovaMaster.Mide d = new NovaMaster.Mide(true);
        File w = new File(dir, nombre + ".wav");
        try (NovaMaster.Toca t = new NovaMaster.Toca(c, aj, d); NovaMaster.Wav o = new NovaMaster.Wav(w)) { NovaMaster.vuelca(t, o, null, null, 0); }
        ajOut[0] = aj; antesOut[0] = d;
        return NovaMaster.informe(aj, d, null);
    }
    static void remixMal() throws Exception {
        // la 2.ª canción, 7 dB más fuerte; en el paso a la 3.ª, los dos bajos enteros; y su bajo, en contra en un canal
        Mezcla mz = mezcla(new double[] { 0.25, 0.56, 0.25 }, true, true, false);
        NovaMaster.Ajuste[] aj = new NovaMaster.Ajuste[1]; NovaMaster.Mide[] d = new NovaMaster.Mide[1];
        String inf = masteriza(mz, "mal", aj, d);
        System.out.println("      revisión: " + inf);
        NovaMaster.Ajuste a = aj[0];
        double[] ff = ebur(new File(dir, "mal.wav"));
        check("remix con problemas: sale a -14 LUFS (±0,5) y sin pasar de -1 dBTP (Órbita y ffmpeg)", Math.abs(d[0].lufs() + 14) <= 0.5 && d[0].tpDb() <= -0.98 && ff != null && Math.abs(ff[0] + 14) <= 0.6 && ff[1] <= -0.9,
            f(d[0].lufs()) + " LUFS " + f(d[0].tpDb()) + " dBTP · ffmpeg " + (ff == null ? "?" : f(ff[0]) + " LUFS " + f(ff[1]) + " dBTP") + " · " + a.vueltas + " vueltas");
        check("remix con problemas: ve el salto de la 2.ª (antes > 3,5 dB) y lo iguala (después < 3,5 dB)", inf.contains("\"t\":\"igualar\",\"i\":1") && inf.matches(".*\"saltosAntes\":\\[\\{.*") && inf.contains("\"saltos\":[]"),
            "antes " + arr(a.lv) + " · después " + grab(inf, "\"pistas\":(\\[[^\\]]*\\])", 2));
        check("remix con problemas: baja los graves del paso con dos bajos", inf.contains("\"t\":\"graves\",\"i\":2"), grab(inf, "(\\{\"t\":\"graves\"[^}]*\\})", 1));
        check("remix con problemas: los graves en contra van al centro (correlación de graves de " + f(a.corrGraves) + " a casi 1)", a.corrGraves < 0.8 && d[0].corr(true, 0, d[0].ne) > 0.98 && inf.contains("\"t\":\"mono\""), "después " + f(d[0].corr(true, 0, d[0].ne)));
        check("remix con problemas: la nota es «corregido»", inf.contains("\"nota\":\"corregido\""), grab(inf, "\"nota\":\"(\\w+)\"", 1));
    }
    static void remixBien() throws Exception {
        Mezcla mz = mezcla(new double[] { 0.3, 0.3, 0.3, 0.3 }, false, false, false);
        NovaMaster.Ajuste[] aj = new NovaMaster.Ajuste[1]; NovaMaster.Mide[] d = new NovaMaster.Mide[1];
        String inf = masteriza(mz, "bien", aj, d);
        System.out.println("      revisión: " + inf);
        check("remix que está bien: no corrige nada (solo el volumen final) y lo deja a -14 LUFS", inf.contains("\"correcciones\":[]") && inf.contains("\"nota\":\"bien\"") && Math.abs(d[0].lufs() + 14) <= 0.5 && d[0].tpDb() <= -0.98,
            f(d[0].lufs()) + " LUFS " + f(d[0].tpDb()) + " dBTP · limitador hasta " + f(aj[0].grMax) + " dB");
        // y casi no se nota: el volumen de cada momento y el reparto de graves, medios y agudos siguen como entraron
        NovaMaster.Mide in = new NovaMaster.Mide(false); in.push(mz.x, mz.x.length / 2);
        float[] o = read16(new File(dir, "bien.wav"));
        NovaMaster.Mide out = new NovaMaster.Mide(false); out.push(o, o.length / 2);
        double ce = envCorr(in, out), dg = out.banda(0, 0, out.ne) - in.banda(0, 0, in.ne), da = out.banda(2, 0, out.ne) - in.banda(2, 0, in.ne);
        check("remix que está bien: suena como entró (el volumen de cada momento se parece > 0,95; graves y agudos ±1 dB)", ce > 0.95 && Math.abs(dg) < 1 && Math.abs(da) < 1, "parecido " + f(ce) + " · graves " + f(dg) + " dB · agudos " + f(da) + " dB");
    }
    static void remixPaso() throws Exception {
        // en el 2.º paso las dos suenan enteras a la vez: se amontonan
        Mezcla mz = mezcla(new double[] { 0.3, 0.3, 0.3 }, false, false, true);
        NovaMaster.Ajuste[] aj = new NovaMaster.Ajuste[1]; NovaMaster.Mide[] d = new NovaMaster.Mide[1];
        String inf = masteriza(mz, "paso", aj, d);
        check("paso que se amontona: lo ve y lo baja", inf.contains("\"t\":\"paso\",\"i\":2"), grab(inf, "(\\{\"t\":\"paso\"[^}]*\\})", 1));
    }
    /** 9.0 beta 4 · Con varios trozos de cada canción, el volumen se iguala canción a canción: entre sus trozos queda lo que hay en ella. */
    static void remixTrozos() throws Exception {
        // A (floja y fuerte, 5 dB) y B, que es 6 dB más alta, en cuatro trozos: A floja, B floja, A fuerte, B fuerte
        Mezcla mz = mezcla(new double[] { 0.12, 0.24, 0.213, 0.427 }, false, false, false); mz.t.de = new int[] { 7, 3, 7, 3 };
        NovaMaster.Mide antes = new NovaMaster.Mide(false); antes.push(mz.x, mz.x.length / 2); NovaMaster.Ajuste a = NovaMaster.decide(antes, mz.t, -14, -1); double[] r = new double[4]; for (int i = 0; i < 4; i++) r[i] = a.ride.at((a.s0[i] + a.s1[i]) / 2);
        check("dos canciones en cuatro trozos: los de la misma canción se mueven igual, y la que iba más alta baja", Math.abs(r[0] - r[2]) < 1e-9 && Math.abs(r[1] - r[3]) < 1e-9 && r[0] - r[1] > 3 && r[0] - r[1] < 6.5, arr(r) + " · iban " + arr(a.lv));
        mz.t.de = new int[] { 7, 7, 7, 7 }; NovaMaster.Ajuste b = NovaMaster.decide(antes, mz.t, -14, -1); boolean quieta = b.ride.vacia();
        check("cuatro trozos de una sola canción: no se toca ninguno", quieta && b.corr0.toString().indexOf("igualar") < 0, b.corr0.toString());
        // (sin saber de qué canción es cada uno —las mezclas de siempre—, cada trozo por su cuenta, como hasta ahora)
        mz.t.de = null; NovaMaster.Ajuste c = NovaMaster.decide(antes, mz.t, -14, -1); mz.t.de = new int[] { 0, 1, 2, 3 }; NovaMaster.Ajuste d = NovaMaster.decide(antes, mz.t, -14, -1); boolean igual = true; for (int i = 0; i < 4; i++) igual &= Math.abs(c.ride.at((c.s0[i] + c.s1[i]) / 2) - d.ride.at((d.s0[i] + d.s1[i]) / 2)) < 1e-9;
        check("cuatro canciones distintas se igualan una a una, como siempre", igual && !c.ride.vacia(), "");
    }
    /** El parecido del volumen de cada 100 ms (en dB) entre dos medidas. */
    static double envCorr(NovaMaster.Mide a, NovaMaster.Mide b) {
        int n = Math.min(a.ne, b.ne); double sa = 0, sb = 0, ab = 0, aa = 0, bb = 0; int k = 0;
        double[] x = new double[n], y = new double[n];
        for (int i = 0; i < n; i++) { x[i] = 10 * Math.log10(a.e[i] + 1e-10); y[i] = 10 * Math.log10(b.e[i] + 1e-10); sa += x[i]; sb += y[i]; k++; }
        sa /= k; sb /= k;
        for (int i = 0; i < n; i++) { ab += (x[i] - sa) * (y[i] - sb); aa += (x[i] - sa) * (x[i] - sa); bb += (y[i] - sb) * (y[i] - sb); }
        return ab / Math.sqrt(aa * bb + 1e-30);
    }

    // ---------------------------------------------------------------- 6 · WAV y FLAC
    static void wavFlac() throws Exception {
        String[] nombres = { "silencio", "constante", "ruido", "seno", "mezcla", "bordes", "corto" };
        boolean all = true, md5ok = true; StringBuilder s = new StringBuilder();
        double ratioMez = 0;
        for (String nm : nombres) {
            float[] x = senal(nm);
            File w = new File(dir, "fl-" + nm + ".wav"), fl = new File(dir, "fl-" + nm + ".flac");
            try (NovaMaster.Wav o = new NovaMaster.Wav(w)) { o.write(x, x.length / 2); }
            try (NovaMaster.Flac o = new NovaMaster.Flac(fl, "Prueba · " + nm, "Nova")) { o.write(x, x.length / 2); }
            byte[] a = pcm(w), b = pcm(fl);
            boolean same = a != null && b != null && java.util.Arrays.equals(a, b) && a.length == x.length * 2;
            byte[] want = md5(a), got = new byte[16];
            try (java.io.RandomAccessFile r = new java.io.RandomAccessFile(fl, "r")) { r.seek(8 + 18); r.readFully(got); }
            boolean mok = a != null && java.util.Arrays.equals(want, got);
            all &= same; md5ok &= mok;
            double ratio = fl.length() / (double) Math.max(1, w.length());
            if (nm.equals("mezcla")) ratioMez = ratio;
            s.append(nm).append(same ? " igual" : " DISTINTO").append(" ").append(f(ratio * 100)).append(" % · ");
        }
        check("FLAC: ffmpeg lo lee bit a bit igual que el WAV (silencio, constante, ruido, seno, mezcla, bordes, corto)", all, s.toString());
        check("FLAC: la huella MD5 es la del sonido", md5ok, "");
        check("FLAC: una mezcla ocupa bastante menos que en WAV (< 80 %)", ratioMez < 0.8 && ratioMez > 0.05, f(ratioMez * 100) + " %");
        String tags = run("ffprobe", "-v", "error", "-show_entries", "format_tags=title,artist", "-of", "default=nw=1", new File(dir, "fl-mezcla.flac").getPath());
        check("FLAC: lleva el título y el artista", tags != null && tags.contains("Prueba · mezcla") && tags.contains("Nova"), tags == null ? "?" : tags.replace('\n', ' '));
        String wi = run("ffprobe", "-v", "error", "-show_entries", "stream=sample_rate,channels,bits_per_sample", "-of", "default=nw=1", new File(dir, "fl-mezcla.wav").getPath());
        check("WAV: 44,1 kHz, estéreo, 16 bits", wi != null && wi.contains("sample_rate=44100") && wi.contains("channels=2") && wi.contains("bits_per_sample=16"), wi == null ? "?" : wi.replace('\n', ' '));
    }
    static float[] senal(String nm) {
        int n = nm.equals("corto") ? 1234 : SR * 3 + 777;
        float[] x = new float[n * 2];
        Random r = new Random(nm.hashCode());
        for (int i = 0; i < n; i++) {
            double l = 0, rr = 0;
            switch (nm) {
                case "constante": l = 0.25; rr = -0.5; break;
                case "ruido": l = r.nextDouble() * 2 - 1; rr = r.nextDouble() * 2 - 1; break;
                case "seno": l = 0.8 * Math.sin(2 * Math.PI * 440 * i / SR); rr = 0.8 * Math.sin(2 * Math.PI * 660 * i / SR); break;
                case "bordes": l = (i / 3) % 2 == 0 ? 1.2 : -1.2; rr = -l; break;
                case "silencio": break;
                default: { double t = i / (double) SR; l = 0.4 * Math.sin(2 * Math.PI * 110 * t) + 0.2 * Math.sin(2 * Math.PI * 523 * t + Math.sin(t * 3)) + 0.02 * (r.nextDouble() - 0.5); rr = 0.4 * Math.sin(2 * Math.PI * 110 * t + 0.3) + 0.2 * Math.sin(2 * Math.PI * 659 * t); }
            }
            x[2 * i] = (float) l; x[2 * i + 1] = (float) rr;
        }
        return x;
    }

    // ---------------------------------------------------------------- 7 · lo que tarda
    static void velocidad() throws Exception {
        Mezcla mz = mezcla(new double[] { 0.3, 0.3, 0.3, 0.3, 0.3, 0.3 }, false, false, false);
        File c = new File(dir, "vel.pcm");
        try (NovaMaster.Escritor e = new NovaMaster.Escritor(c)) { e.write(mz.x, mz.x.length / 2); }
        NovaMaster.Mide antes = new NovaMaster.Mide(false); antes.push(mz.x, mz.x.length / 2);
        NovaMaster.Ajuste aj = NovaMaster.decide(antes, mz.t, -14, -1);
        long t0 = System.nanoTime();
        NovaMaster.Mide d = new NovaMaster.Mide(true);
        float[] buf = new float[4096 * 2];
        try (NovaMaster.Toca t = new NovaMaster.Toca(c, aj, d)) { while (t.read(buf, 4096) >= 0) { } }
        double secs = (System.nanoTime() - t0) / 1e9, audio = mz.x.length / 2.0 / SR;
        check("lo que tarda: una vuelta de mastering (cadena + medir) va mucho más rápida que el sonido", secs < audio / 10, f(audio) + " s de remix en " + f(secs) + " s (×" + f(audio / secs) + ")");
    }

    // ---------------------------------------------------------------- ayudas
    static float[] rosa(int n, double vol, long seed) {
        Random r = new Random(seed);
        float[] x = new float[n * 2];
        double b0 = 0, b1 = 0, b2 = 0, c0 = 0, c1 = 0, c2 = 0;
        for (int i = 0; i < n; i++) {
            double w = r.nextGaussian(), v = r.nextGaussian();
            b0 = 0.99765 * b0 + w * 0.0990460; b1 = 0.96300 * b1 + w * 0.2965164; b2 = 0.57000 * b2 + w * 1.0526913;
            c0 = 0.99765 * c0 + v * 0.0990460; c1 = 0.96300 * c1 + v * 0.2965164; c2 = 0.57000 * c2 + v * 1.0526913;
            x[2 * i] = (float) ((b0 + b1 + b2 + w * 0.1848) * vol * 0.12); x[2 * i + 1] = (float) ((c0 + c1 + c2 + v * 0.1848) * vol * 0.12);
        }
        return x;
    }
    static double peak(float[] x) { double m = 0; for (float v : x) m = Math.max(m, Math.abs(v)); return m; }
    static double corrAt(float[] a, float[] b, int n) {
        double ab = 0, aa = 0, bb = 0;
        for (int i = 0; i < 2 * n && i < b.length; i++) { ab += a[i] * b[i]; aa += a[i] * a[i]; bb += b[i] * b[i]; }
        return ab / Math.sqrt(aa * bb + 1e-30);
    }
    static String arr(double[] v) { StringBuilder b = new StringBuilder("["); for (int i = 0; i < v.length; i++) b.append(i > 0 ? "," : "").append(Double.isNaN(v[i]) ? "-" : f(v[i])); return b.append("]").toString(); }
    static String grab(String s, String re, int g) { Matcher m = Pattern.compile(re).matcher(s); if (!m.find()) return "?"; if (g == 2 && m.find()) return m.group(1); return m.group(1); }
    static void escribeF(File w, float[] x) throws IOException {
        // (WAV de 32 bits en coma flotante, para que ffmpeg mida lo mismo que Órbita)
        ByteBuffer h = ByteBuffer.allocate(44 + x.length * 4).order(ByteOrder.LITTLE_ENDIAN);
        h.put("RIFF".getBytes()).putInt(36 + x.length * 4).put("WAVE".getBytes()).put("fmt ".getBytes()).putInt(16).putShort((short) 3).putShort((short) 2).putInt(SR).putInt(SR * 8).putShort((short) 8).putShort((short) 32);
        h.put("data".getBytes()).putInt(x.length * 4);
        for (float v : x) h.putFloat(v);
        try (FileOutputStream o = new FileOutputStream(w)) { o.write(h.array()); }
    }
    static float[] read16(File w) throws IOException {
        byte[] b = Files.readAllBytes(w.toPath());
        ByteBuffer bb = ByteBuffer.wrap(b, 44, b.length - 44).order(ByteOrder.LITTLE_ENDIAN);
        float[] x = new float[(b.length - 44) / 2];
        for (int i = 0; i < x.length; i++) x[i] = bb.getShort() / 32768f;
        return x;
    }
    static String run(String... cmd) {
        try {
            Process p = new ProcessBuilder(cmd).redirectErrorStream(true).start();
            byte[] o = p.getInputStream().readAllBytes();
            p.waitFor();
            return new String(o, "UTF-8");
        } catch (Exception e) { return null; }
    }
    /** {LUFS integrado, pico real dBTP} según ffmpeg (ebur128); null si no hay ffmpeg. */
    static double[] ebur(File w) {
        String o = run("ffmpeg", "-nostats", "-hide_banner", "-i", w.getPath(), "-af", "ebur128=peak=true", "-f", "null", "-");
        if (o == null) return null;
        int at = o.lastIndexOf("Summary:");
        if (at < 0) return null;
        String s = o.substring(at);
        Matcher mi = Pattern.compile("I:\\s+(-?[0-9.]+) LUFS").matcher(s), mp = Pattern.compile("Peak:\\s+(-?[0-9.inf]+) dBFS").matcher(s);
        if (!mi.find() || !mp.find()) return null;
        return new double[] { Double.parseDouble(mi.group(1)), mp.group(1).contains("inf") ? -200 : Double.parseDouble(mp.group(1)) };
    }
    /** El sonido de un WAV o un FLAC según ffmpeg (16 bits, intercalado). */
    static byte[] pcm(File f) {
        try {
            Process p = new ProcessBuilder("ffmpeg", "-v", "error", "-i", f.getPath(), "-f", "s16le", "-acodec", "pcm_s16le", "-").redirectError(ProcessBuilder.Redirect.INHERIT).start();
            byte[] o; try (InputStream in = p.getInputStream()) { o = in.readAllBytes(); }
            return p.waitFor() == 0 ? o : null;
        } catch (Exception e) { return null; }
    }
    static byte[] md5(byte[] b) { try { return MessageDigest.getInstance("MD5").digest(b == null ? new byte[0] : b); } catch (Exception e) { return new byte[16]; } }
}
