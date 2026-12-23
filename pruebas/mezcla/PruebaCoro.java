import java.io.*;
import java.util.*;

/**
 * 9.0 beta 2 · El estribillo (NovaEscucha.coro): lo que se canta igual varias veces. Con canciones inventadas aquí mismo —una base que se
 * repite, y encima sílabas distintas en cada estrofa e iguales en cada estribillo— se mira que lo encuentra, que sabe por dónde empieza y
 * que no se lo inventa.
 * Uso: pruebas/mezcla/coro.sh  (o «coro.sh cancion salida.wav "a8 E8 b8 E8"»: solo escribe esa canción, para la prueba del emulador)
 */
public class PruebaCoro {
    static int fails = 0;
    static void check(String que, boolean bien, String info) { System.out.println((bien ? "BIEN  " : "MAL   ") + que + (info.isEmpty() ? "" : "  " + info)); if (!bien) fails++; }

    static final int SR = 11025; static final double COMPAS = 2.5;
    /** Una canción: partes (letra, compases). Cada letra se canta siempre igual; «.» no se canta; en mayúscula, lo que suena fuerte; «r», unos metales (se repiten igual y no los canta nadie). */
    static float[] cancion(String partes, float[][] seguro, long semilla) {
        int c = 0; for (String s : partes.split(" ")) c += Integer.parseInt(s.substring(1)); int n = (int) (c * COMPAS * SR); float[] x = new float[n]; float[] p = new float[(int) (n / 2048.0)]; Random azar = new Random(semilla); int k0 = 0;
        // la base: bombo, platos y cuatro acordes, siempre igual
        double[][] ac = { { 110, 131, 165 }, { 98, 123, 147 }, { 131, 165, 196 }, { 87, 110, 131 } }; Random pl = new Random(5); float[] plato = new float[600]; for (int i = 0; i < 600; i++) plato[i] = (float) ((pl.nextDouble() - .5) * .05 * Math.exp(-i / 120.0));
        for (int i = 0; i < n; i++) {
            double t = i / (double) SR, g = COMPAS / 4; int b = (int) (t / g); double u = t - b * g; double v = .22 * Math.exp(-u * 14) * Math.sin(2 * Math.PI * (52 + 60 * Math.exp(-u * 30)) * u);
            int o = (int) ((t % (g / 2)) * SR); if (o < 600) v += plato[o]; for (double f : ac[(int) (t / COMPAS) % 4]) v += .018 * Math.sin(2 * Math.PI * f * t) + .009 * Math.sin(4 * Math.PI * f * t); x[i] = (float) v;
        }
        for (String s : partes.split(" ")) {
            char q = s.charAt(0); int nc = Integer.parseInt(s.substring(1)); double t0 = k0 * COMPAS, t1 = t0 + nc * COMPAS; k0 += nc; double fuerte = Character.isUpperCase(q) ? 1.5 : 1; if (fuerte > 1) for (int i = (int) (t0 * SR); i < Math.min(n, (int) (t1 * SR)); i++) x[i] *= 1.4f;
            if (q == '.') continue; Random r = new Random(q * 7919L); double t = t0 + .05; int sil = 0;
            while (t < t1 - .4) {
                double d = .13 + .2 * r.nextDouble(), f0 = (q == 'r' ? 330 : 165) * Math.pow(2, (new int[] { 0, 2, 3, 5, 7, 8, 10 })[r.nextInt(7)] / 12.0), f1 = 350 + 500 * r.nextDouble(), f2 = 1000 + 1500 * r.nextDouble(), am = (.7 + .5 * r.nextDouble()) * .11 * fuerte; int a = (int) (t * SR), m = (int) (d * SR); double ph = azar.nextDouble() * 6;
                for (int i = 0; i < m && a + i < n; i++) { double y = i / (double) SR, e = Math.min(1, Math.min(i, m - i) / 220.0), v = 0; ph += 2 * Math.PI * f0 * (1 + .008 * Math.sin(2 * Math.PI * 5.5 * y)) / SR; for (int z = 1; z <= 16; z++) { double fz = z * f0, w = Math.exp(-Math.pow((fz - f1) / 180, 2)) + .7 * Math.exp(-Math.pow((fz - f2) / 260, 2)) + .03; v += w * Math.sin(z * ph); } x[a + i] += (float) (v * e * am * .5); }
                t += d + .02 + (++sil % 9 == 0 ? .45 : .06 * r.nextDouble());
            }
            if (q != 'r') for (int i = (int) (t0 * SR / 2048); i < Math.min(p.length, (int) (t1 * SR / 2048)); i++) p[i] = .95f;
        }
        for (int i = 0; i < n; i++) x[i] += (float) (azar.nextGaussian() * .002); seguro[0] = p; return x;
    }
    static int[] busca(NovaEscucha.Red red, String partes) { float[][] p = new float[1][]; float[] x = cancion(partes, p, 11); return NovaEscucha.coro(red.bandas(x), p[0]); }
    /** ¿Son estas sus veces? (compás en que empieza y en que acaba cada una; el principio, a menos de 1,2 segundos; el final, a menos de un compás) */
    static boolean son(int[] c, int... v) { boolean b = c.length == v.length; for (int i = 0; b && i < v.length; i++) b = Math.abs(c[i] / 10.0 - v[i] * COMPAS) < (i % 2 == 0 ? 1.2 : 2.6); return b; }
    static String dice(int[] c) { StringBuilder b = new StringBuilder(); for (int i = 0; i + 1 < c.length; i += 2) b.append(String.format(Locale.US, "%s%.1f–%.1f", i > 0 ? " · " : "", c[i] / 10.0 / COMPAS, c[i + 1] / 10.0 / COMPAS)); return b.length() == 0 ? "ninguno" : "compases " + b; }

    public static void main(String[] a) throws Exception {
        if (a.length > 2) {
            float[] y = cancion(a[2], new float[1][], 11); java.nio.ByteBuffer w = java.nio.ByteBuffer.allocate(44 + 2 * y.length).order(java.nio.ByteOrder.LITTLE_ENDIAN);
            w.put("RIFF".getBytes()).putInt(36 + 2 * y.length).put("WAVEfmt ".getBytes()).putInt(16).putShort((short) 1).putShort((short) 1).putInt(SR).putInt(2 * SR).putShort((short) 2).putShort((short) 16).put("data".getBytes()).putInt(2 * y.length);
            for (float v : y) w.putShort((short) Math.max(-32767, Math.min(32767, v * 32767))); try (OutputStream o = new FileOutputStream(a[1])) { o.write(w.array()); } return;
        }
        NovaEscucha.Red red; try (InputStream in = new FileInputStream(a[0])) { red = new NovaEscucha.Red(in); } int[] c;
        c = busca(red, ".4 a16 e8 b16 e8 d8 e8 .4"); check("encuentra sus tres veces, y por dónde empieza cada una", son(c, 20, 28, 44, 52, 60, 68), dice(c));
        c = busca(red, "r8 a16 e8 r8 b16 e8 r8 d8"); check("unos metales que se repiten más que él, pero que no canta nadie, no son el estribillo", son(c, 24, 32, 56, 64), dice(c));
        c = busca(red, ".4 a12 p4 E8 b12 p4 E8 d8 E8"); check("con lo que lleva delante también repetido, empieza donde sube", son(c, 20, 28, 44, 52, 60, 68), dice(c));
        c = busca(red, ".4 a16 E8 F6 b16 E8 F6 d8 F6 .4"); check("si la última vez es solo su segunda mitad, las demás salen enteras", son(c, 20, 34, 50, 64, 72, 78), dice(c));
        c = busca(red, ".4 a16 b16 c12 d16 .4"); check("si no se repite nada, no se lo inventa", c.length == 0, dice(c));
        float[][] p = new float[1][]; float[] x = cancion(".4 r12 .8 r12 .4 r12 .8", p, 3); c = NovaEscucha.coro(red.bandas(x), p[0]); check("sin voz, no hay estribillo", c.length == 0, dice(c));
        x = cancion("a4 e4 e4", p, 3); check("una canción muy corta no la rompe", NovaEscucha.coro(red.bandas(x), p[0]).length == 0 && NovaEscucha.coro(new float[0], new float[0]).length == 0, "");
        check("ni el silencio", NovaEscucha.coro(red.bandas(new float[SR * 120]), new float[646]).length == 0, "");
        x = cancion(".4 a16 e8 b16 e8 d8 e8 g16 h16 e8 j16 .8", p, 5); float[] b = red.bandas(x); c = NovaEscucha.coro(b, p[0]); long t0 = System.nanoTime(); c = NovaEscucha.coro(b, p[0]); double ms = (System.nanoTime() - t0) / 1e6; check("y no tarda (una canción de cinco minutos y medio)", ms < 2500 && c.length == 8, String.format(Locale.US, "%.0f ms · %s", ms, dice(c)));
        System.out.println(fails == 0 ? "TODO BIEN" : fails + " MAL"); if (fails > 0) System.exit(1);
    }
}
