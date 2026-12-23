import java.io.*;
import java.nio.file.*;
import java.util.*;

/**
 * 9.0 beta 2 · La red que oye si alguien canta (NovaEscucha.Red, con lo que lleva la app en res/raw/nova_canta.bin):
 *  1) dice lo mismo que la de Python con la que aprendió (oye-referencia.txt), con un sonido inventado que hacen las dos igual;
 *  2) por trozos, en una canción larga, dice lo mismo que de una vez, y no tarda;
 *  3) sus tramos: ni un respiro es callarse ni un golpe suelto es cantar, y van y vuelven a mapa sin perder nada.
 * Uso: pruebas/mezcla/oye.sh
 */
public class PruebaOye {
    static int fails = 0;
    static void check(String que, boolean bien, String info) { System.out.println((bien ? "BIEN  " : "MAL   ") + que + (info.isEmpty() ? "" : "  " + info)); if (!bien) fails++; }

    static float[] inventado() {
        int n = 11025 * 12; float[] x = new float[n]; long s = 12345; double ph = 0;
        for (int i = 0; i < n; i++) {
            double t = i / 11025.0; int b = (int) (t / 1.5); s = (s * 1103515245 + 12345) & 0x7fffffff; double v = .02 * (s / 1073741824.0 - 1), fr = 220 * Math.pow(2, ((b * 5) % 12) / 12.0); ph += 2 * Math.PI * fr * (1 + .01 * Math.sin(2 * Math.PI * 5.5 * t)) / 11025;
            if (b % 2 == 0) for (int h = 1; h <= 13; h++) { double q = (h * fr - 700) / 900; v += Math.sin(h * ph) / h * Math.exp(-q * q) * .12; } else v += Math.sin(ph / 2) >= 0 ? .05 : -.05;
            x[i] = (float) v;
        }
        return x;
    }

    public static void main(String[] a) throws Exception {
        NovaEscucha.Red red; try (InputStream in = new FileInputStream(a[0])) { red = new NovaEscucha.Red(in); }
        String[] r = new String(Files.readAllBytes(Paths.get(a[1]))).trim().split("\\s+"); float[] x = inventado(); int T = (x.length - NovaEscucha.Red.N) / NovaEscucha.Red.HOP + 1; T -= T % 4;
        float[] y = red.oye(Arrays.copyOf(x, NovaEscucha.Red.N + NovaEscucha.Red.HOP * (T - 1))); double peor = 0; for (int i = 0; i < Math.min(y.length, r.length); i++) peor = Math.max(peor, Math.abs(y[i] - Float.parseFloat(r[i])));
        check("oye lo mismo que la red con la que aprendió", y.length == r.length && peor < 0.01, String.format("%d medidas de %d, se aparta %.4f como mucho", y.length, r.length, peor));

        // cuatro minutos: por dentro va por trozos de un minuto. Lo de en medio tiene que salir igual que oyéndolo suelto
        float[] g = new float[11025 * 240]; for (int i = 0; i < g.length; i++) g[i] = x[i % x.length] * (0.6f + 0.4f * (float) Math.sin(i / 90000.0));
        long t0 = System.nanoTime(); float[] z = red.oye(g); double ms = (System.nanoTime() - t0) / 1e6; int S = 4 * NovaEscucha.Red.HOP, de = 330 - 40; peor = 0;
        float[] w = red.oye(Arrays.copyOfRange(g, de * S, (de + 160) * S + NovaEscucha.Red.N)); double med = 0, mez = 0; for (int i = 40; i < 120; i++) { med += w[i]; mez += z[de + i]; } for (int i = 40; i < 120; i++) peor = Math.max(peor, Math.abs((w[i] - med / 80) - (z[de + i] - mez / 80)));
        check("una canción de cuatro minutos, por trozos: sin escalones donde se juntan", peor < 0.8, String.format("se aparta %.2f como mucho", peor));
        check("y no tarda", ms < 4000, String.format("%.0f ms", ms));
        check("una canción que no llega a un segundo no la rompe", red.oye(new float[500]).length == 0 && NovaEscucha.canta(red, new float[9000], null, 11025).length % 2 == 0, "");
        float[] nada = new float[11025 * 20]; check("el silencio no canta", NovaEscucha.canta(red, nada, nada, 11025).length == 0, Arrays.toString(NovaEscucha.canta(red, nada, nada, 11025)));

        // los tramos: canta de la medida 220 a la 259, con un respiro de dos en medio, y un golpe suelto más tarde
        float[] v = new float[600]; Arrays.fill(v, -2); for (int i = 220; i < 260; i++) v[i] = 2; v[240] = v[241] = -2; v[290] = 1; int[] t = NovaEscucha.tramos(v); double c = NovaEscucha.Red.CADA;
        check("los tramos: un respiro no es callarse, y un golpe suelto no es cantar", t.length == 2 && Math.abs(t[0] / 10.0 - 220 * c) < .06 && Math.abs(t[1] / 10.0 - 260 * c) < .06, Arrays.toString(t));
        // (canta hasta la 40 y desde la 540; de la 41 a la 60 y de la 561 a la 580 no está claro: en las orillas, la duda es voz; en medio, la de después de la 260, no)
        float[] du = new float[600]; Arrays.fill(du, -4); for (int i = 0; i < 600; i++) if (i <= 40 || i >= 220 && i < 260 || i >= 540 && i <= 560) du[i] = 2; else if (i <= 60 || i >= 260 && i < 280 || i > 560 && i <= 580) du[i] = -1.8f; int[] q = NovaEscucha.tramos(du);
        check("los tramos: donde se juntan dos canciones, la duda cuenta como voz; en medio, no", q.length == 6 && Math.abs(q[1] / 10.0 - 61 * c) < .06 && Math.abs(q[3] / 10.0 - 260 * c) < .06 && Math.abs(q[5] / 10.0 - 581 * c) < .06, Arrays.toString(q));
        int[] ida = { 10, 45, 80, 200, 215, 300 }; int[] vuelta = NovaEscucha.deMapa(NovaEscucha.deTramos(ida, 40)); boolean igual = vuelta.length == ida.length; for (int i = 0; igual && i < ida.length; i++) igual = Math.abs(ida[i] - vuelta[i]) <= 2;
        check("de tramos a mapa y vuelta", igual, Arrays.toString(vuelta));

        // lo seguro que está de cada medida (para la Mezcla de DJ, que mira los respiros de una frase) y guardado en letras, con el análisis
        float[] o = NovaEscucha.oido(red, g, g, 11025); check("lo oído, medida a medida, da los mismos tramos", Arrays.equals(NovaEscucha.tramos(o), NovaEscucha.canta(red, g, g, 11025)), o.length + " medidas");
        float[] du2 = { -6, -4, -2, -0.6f, 0.5f, 2, 5 }, p = NovaEscucha.seguro(du2); boolean sube = true; for (int i = 1; i < p.length; i++) sube &= p[i] > p[i - 1];
        check("cuanto más cree que canta, más seguro, de 0 a 1", sube && p[1] < 0.05 && Math.abs(p[3] - 0.5) < 0.01 && p[5] > 0.9 && p[6] <= 1, Arrays.toString(p));
        String le = NovaEscucha.letras(p); float[] vu = NovaEscucha.deLetras(le); peor = 0; for (int i = 0; i < p.length; i++) peor = Math.max(peor, Math.abs(vu[i] - p[i]));
        check("en letras (una por medida) y vuelta", le.length() == p.length && peor <= 1 / 30.0 + 1e-6 && le.matches("[A-P]+"), le);
        check("nada en letras es nada", NovaEscucha.letras(new float[0]).isEmpty() && NovaEscucha.deLetras("") == null && NovaEscucha.deLetras(null) == null, "");
        System.out.println(fails == 0 ? "TODO BIEN" : fails + " MAL"); if (fails > 0) System.exit(1);
    }
}
