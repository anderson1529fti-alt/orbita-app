package __PACKAGE__;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 8.0 fase 1 · «Nova DJ Studio»: los efectos, hechos aquí (sin bibliotecas de otros).
 *
 *  - El catálogo (TIPOS): cada efecto con su nombre, su familia y sus mandos (mínimo, máximo, valor de partida).
 *  - Spec: un efecto tal como lo escribe la partitura (sus mandos, su mezcla y, si las tiene, sus curvas en compases).
 *  - Efecto y Cadena: el sonido. Una cadena por canción y otra para el total; cada efecto procesa en su sitio, a trozos
 *    de 32 tramas (estéreo intercalado, 44,1 kHz), y sus mandos siguen sus curvas.
 *  - Medidor: la revisión básica (volumen integrado como el de las plataformas, ITU-R BS.1770; picos; lo que el
 *    limitador tuvo que aplastar; y el volumen de cada tramo, para ver saltos de una canción a otra).
 *
 * Ecos y reverbs van «en envío»: su mezcla es lo que les llega, y su cola sigue sonando aunque la mezcla baje a cero. El
 * resto va «en serie»: su mezcla es cuánto se oye el sonido procesado frente al original.
 *
 * No usa nada de Android: se prueba en el ordenador (pruebas/mezcla/efectos.sh).
 */
public final class NovaFx {
    static final int SR = 44100;
    private NovaFx() { }

    // ======================================================================================== 1 · el catálogo
    /** Un mando de un efecto. */
    static final class Par {
        final String id, nombre, unidad; final float min, max, def; final boolean log, oculto;
        Par(String id, String nombre, float min, float max, float def, boolean log, String unidad, boolean oculto) {
            this.id = id; this.nombre = nombre; this.min = min; this.max = max; this.def = def; this.log = log; this.unidad = unidad; this.oculto = oculto;
        }
        float lim(float v) { return Float.isNaN(v) ? def : v < min ? min : v > max ? max : v; }
        /** De la posición del mando (0 a 1) a su valor. */
        float valor(float u) { u = u < 0 ? 0 : u > 1 ? 1 : u; return log ? (float) (min * Math.pow(max / (double) min, u)) : min + (max - min) * u; }
        /** De su valor a la posición del mando (0 a 1). */
        float pos(float v) { v = lim(v); return log ? (float) (Math.log(v / (double) min) / Math.log(max / (double) min)) : (v - min) / (max - min); }
        /** Su valor, para leerlo: «1,2 kHz», «-6 dB», «1/4 de golpe», «35 %». */
        String texto(float v) {
            v = lim(v);
            String s;
            switch (unidad) {
                case "Hz": s = v >= 1000 ? fmt(v >= 9950 ? "%.0f kHz" : "%.1f kHz", v / 1000) : fmt("%.0f Hz", v); break;
                case "dB": s = fmt(Math.abs(v) < 0.05 ? "0 dB" : "%.1f dB", v); break;
                case "ms": s = fmt(v < 10 ? "%.1f ms" : "%.0f ms", v); break;
                case "%": s = fmt("%.0f %%", v * 100); break;
                case "bits": s = fmt("%.0f bits", v); break;
                case ":1": s = fmt("%.1f:1", v); break;
                case "vocal": s = "a e i o u".split(" ")[Math.round(v)]; break;
                case "patron": s = "Patrón " + (Math.round(v) + 1); break;
                case "golpes": s = golpes(v); break;
                case "st": s = Math.abs(v) < 0.05 ? "0 semitonos" : (v > 0 ? "+" : "") + fmt(Math.abs(v - Math.round(v)) < 0.05 ? "%.0f" : "%.1f", v) + (Math.abs(Math.abs(v) - 1) < 0.05 ? " semitono" : " semitonos"); break;
                case "nota": { int k = Math.round(v); s = k < 0 ? "La de la canción" : NovaTrucos.NOTAS[k]; break; }
                case "acorde": s = NovaTrucos.ACORDES[Math.round(v)]; break;
                case "subida": s = NovaTrucos.SUBIDAS[Math.round(v)]; break;
                case "melodia": s = Math.round(v) == 0 ? "Su nota" : "Melodía " + Math.round(v); break;
                case "vuelta": s = v >= 3.9f && Math.abs(v / 4 - Math.round(v / 4)) < 0.03f ? Math.round(v / 4) + (Math.round(v / 4) == 1 ? " compás" : " compases") : golpes(v); break;
                case "color": s = Math.abs(v) < 0.02 ? "Abierto" : (v < 0 ? "Tapa " : "Afina ") + fmt("%.0f %%", Math.abs(v) * 100); break;
                default: s = fmt("%.2f", v);
            }
            return s;
        }
    }
    private static final float[] FR = { 1 / 32f, 1 / 16f, 1 / 8f, 3 / 16f, 1 / 4f, 3 / 8f, 1 / 2f, 3 / 4f, 1, 1.5f, 2, 3, 4, 6, 8 };
    private static final String[] FN = { "1/32", "1/16", "1/8", "3/16", "1/4", "3/8", "1/2", "3/4", "1", "1,5", "2", "3", "4", "6", "8" };
    static String golpes(float v) {
        for (int i = 0; i < FR.length; i++) if (Math.abs(v - FR[i]) <= FR[i] * 0.03f) return FN[i] + (FR[i] <= 1 ? (FR[i] < 1 ? " de golpe" : " golpe") : " golpes");
        return fmt("%.2f golpes", v);
    }
    static String fmt(String f, double v) { return String.format(Locale.US, f, v).replace('.', ',').replace('-', '−'); }

    /** Un efecto del catálogo. */
    static final class Tipo {
        final String id, nombre, familia, ayuda; final boolean envio; final Par[] p;
        Tipo(String id, String nombre, String familia, boolean envio, String ayuda, Par... p) {
            this.id = id; this.nombre = nombre; this.familia = familia; this.envio = envio; this.ayuda = ayuda; this.p = p;
        }
        int idx(String pid) { for (int k = 0; k < p.length; k++) if (p[k].id.equals(pid)) return k; return -1; }
    }
    private static Par P(String id, String n, float a, float b, float d, String u) { return new Par(id, n, a, b, d, false, u, false); }
    private static Par L(String id, String n, float a, float b, float d, String u) { return new Par(id, n, a, b, d, true, u, false); }
    private static Par H(String id, String n, float a, float b, float d, String u) { return new Par(id, n, a, b, d, false, u, true); }

    static final String[] FAMILIAS = { "filtros", "ecos", "reverbs", "distorsion", "dinamica", "creativos", "voz", "dj" };
    static final String[] FAMILIA_NOMBRE = { "Filtros", "Ecos", "Reverbs", "Distorsión", "Dinámica", "Creativos", "Voz", "Mesa de DJ" };

    static final Tipo[] TIPOS = {
        // --- filtros
        new Tipo("paso_bajo", "Paso bajo", "filtros", false, "Deja los graves y quita los agudos: el sonido se oye tapado.",
            L("frec", "Frecuencia", 40, 20000, 1200, "Hz"), P("reso", "Resonancia", 0, 1, 0.2f, "%")),
        new Tipo("paso_alto", "Paso alto", "filtros", false, "Quita los graves: el sonido se queda fino.",
            L("frec", "Frecuencia", 20, 12000, 300, "Hz"), P("reso", "Resonancia", 0, 1, 0.2f, "%")),
        new Tipo("paso_banda", "Paso banda", "filtros", false, "Deja solo una franja, como una radio o un teléfono.",
            L("frec", "Frecuencia", 80, 12000, 1000, "Hz"), P("ancho", "Ancho", 0, 1, 0.45f, "%")),
        new Tipo("notch", "Notch", "filtros", false, "Quita una franja estrecha, como un hueco.",
            L("frec", "Frecuencia", 40, 16000, 1000, "Hz"), P("ancho", "Ancho", 0, 1, 0.3f, "%")),
        new Tipo("resonante", "Resonante", "filtros", false, "Un paso bajo que silba en su frecuencia: el de los barridos.",
            L("frec", "Frecuencia", 60, 14000, 900, "Hz"), P("reso", "Resonancia", 0, 1, 0.75f, "%"), P("empuje", "Empuje", 0, 1, 0.3f, "%")),
        new Tipo("peine", "Peine", "filtros", false, "Ecos muy cortos que dan un tono metálico.",
            L("frec", "Tono", 40, 2000, 220, "Hz"), P("realim", "Repetición", -0.95f, 0.95f, 0.7f, "%"), P("suave", "Suavidad", 0, 1, 0.3f, "%")),
        new Tipo("formante", "Formante", "filtros", false, "Hace que el sonido diga vocales: a, e, i, o, u.",
            P("vocal", "Vocal", 0, 4, 0, "vocal"), P("reso", "Resonancia", 0, 1, 0.6f, "%")),
        // --- ecos
        new Tipo("ping_pong", "Ping-pong", "ecos", true, "Un eco que salta de un lado al otro.",
            L("tiempo", "Tiempo", 1 / 16f, 2, 0.75f, "golpes"), P("realim", "Repeticiones", 0, 0.95f, 0.45f, "%"), L("tono", "Tono", 500, 20000, 7000, "Hz")),
        new Tipo("dub", "Dub", "ecos", true, "Eco oscuro que se repite y se ensucia, como en el dub.",
            L("tiempo", "Tiempo", 1 / 16f, 2, 0.75f, "golpes"), P("realim", "Repeticiones", 0, 1.05f, 0.7f, "%"), L("tono", "Tono", 300, 8000, 1800, "Hz")),
        new Tipo("cinta", "De cinta", "ecos", true, "Eco de cinta antigua, que ondula un poco.",
            L("tiempo", "Tiempo", 1 / 16f, 2, 0.5f, "golpes"), P("realim", "Repeticiones", 0, 0.95f, 0.45f, "%"), P("vaiven", "Vaivén", 0, 1, 0.35f, "%")),
        new Tipo("beat_repeat", "Beat repeat", "ecos", false, "Repite un trozo al compás, como un DJ que lo pulsa.",
            L("largo", "Trozo", 1 / 16f, 1, 0.25f, "golpes"), L("cada", "Cada", 1, 8, 4, "golpes"), P("cuanto", "Cuánto", 0, 1, 0.5f, "%")),
        new Tipo("eco_reverso", "Eco al revés", "ecos", true, "Cada eco suena hacia atrás.",
            L("tiempo", "Tiempo", 1 / 4f, 2, 1, "golpes"), P("realim", "Repeticiones", 0, 0.9f, 0.35f, "%")),
        // --- reverbs
        new Tipo("reverb_sala", "Sala", "reverbs", true, "Como sonar en una sala grande.",
            P("tamano", "Tamaño", 0, 1, 0.6f, "%"), P("oscuro", "Oscuridad", 0, 1, 0.45f, "%"), P("antes", "Antes", 0, 150, 20, "ms")),
        new Tipo("placa", "Placa", "reverbs", true, "Reverb brillante y densa, de estudio.",
            P("tamano", "Tamaño", 0, 1, 0.5f, "%"), P("oscuro", "Oscuridad", 0, 1, 0.25f, "%"), P("antes", "Antes", 0, 150, 8, "ms")),
        new Tipo("muelle", "Muelle", "reverbs", true, "El rebote metálico de los amplificadores antiguos.",
            P("tension", "Tensión", 0, 1, 0.5f, "%"), P("dura", "Duración", 0, 1, 0.5f, "%"), L("tono", "Tono", 800, 8000, 3500, "Hz")),
        new Tipo("shimmer", "Shimmer", "reverbs", true, "Reverb que brilla una octava por encima.",
            P("tamano", "Tamaño", 0, 1, 0.75f, "%"), P("brillo", "Brillo", 0, 1, 0.5f, "%"), P("oscuro", "Oscuridad", 0, 1, 0.35f, "%")),
        new Tipo("reverb_reversa", "Reverb al revés", "reverbs", true, "La reverb crece hacia cada golpe, como tocada al revés.",
            P("tamano", "Tamaño", 0, 1, 0.6f, "%"), L("cada", "Cada", 0.5f, 8, 2, "golpes")),
        // --- distorsión
        new Tipo("saturacion", "Saturación", "distorsion", false, "Calienta y engorda el sonido.",
            P("empuje", "Empuje", 0, 24, 6, "dB"), L("tono", "Tono", 1000, 20000, 12000, "Hz"), P("salida", "Volumen", -18, 6, 0, "dB")),
        new Tipo("valvula", "Válvula", "distorsion", false, "Distorsión suave y cálida, de válvula.",
            P("empuje", "Empuje", 0, 24, 8, "dB"), P("calidez", "Calidez", 0, 1, 0.5f, "%"), P("salida", "Volumen", -18, 6, 0, "dB")),
        new Tipo("bitcrusher", "Bitcrusher", "distorsion", false, "Sonido de consola antigua.",
            P("bits", "Bits", 2, 16, 8, "bits"), L("muestreo", "Muestreo", 400, 44100, 11025, "Hz")),
        new Tipo("lofi", "Lo-fi", "distorsion", false, "Como una cinta vieja o una radio.",
            P("edad", "Edad", 0, 1, 0.5f, "%"), P("ruido", "Ruido", 0, 1, 0.3f, "%"), P("vaiven", "Vaivén", 0, 1, 0.4f, "%")),
        new Tipo("waveshaper", "Waveshaper", "distorsion", false, "Dobla la onda: de suave a muy sucio.",
            P("forma", "Forma", 0, 1, 0.3f, "%"), P("empuje", "Empuje", 0, 24, 6, "dB"), P("salida", "Volumen", -18, 6, -3, "dB")),
        // --- dinámica
        new Tipo("eq", "Ecualizador", "dinamica", false, "Graves, medios y agudos.",
            P("graves", "Graves", -15, 15, 0, "dB"), P("medios", "Medios", -15, 15, 0, "dB"), L("fmedios", "Frecuencia de los medios", 200, 5000, 1000, "Hz"), P("agudos", "Agudos", -15, 15, 0, "dB")),
        new Tipo("compresor", "Compresor", "dinamica", false, "Iguala lo fuerte y lo flojo.",
            P("umbral", "Umbral", -40, 0, -18, "dB"), L("ratio", "Ratio", 1, 20, 4, ":1"), L("ataque", "Ataque", 0.1f, 100, 10, "ms"),
            L("relaj", "Relajación", 20, 1000, 150, "ms"), P("ganancia", "Ganancia", 0, 24, 0, "dB")),
        new Tipo("limitador", "Limitador", "dinamica", false, "No deja que nada pase del techo.",
            P("techo", "Techo", -12, 0, -1, "dB"), P("entrada", "Entrada", 0, 18, 0, "dB")),
        // --- creativos
        new Tipo("stutter", "Stutter", "creativos", false, "Repite trocitos muy rápido al final de cada compás.",
            L("largo", "Trozo", 1 / 32f, 1 / 2f, 1 / 8f, "golpes"), P("cuanto", "Cuánto", 0, 1, 0.25f, "%"), P("acelera", "Acelera", 0, 1, 0, "%")),
        new Tipo("slicer", "Slicer", "creativos", false, "Corta el sonido en trozos al ritmo.",
            L("trozo", "Trozos", 1 / 8f, 1, 1 / 4f, "golpes"), P("patron", "Patrón", 0, 7, 0, "patron"), P("fondo", "Profundidad", 0, 1, 1, "%")),
        new Tipo("puerta", "Puerta rítmica", "creativos", false, "El volumen bombea con cada golpe.",
            L("cada", "Cada", 1 / 4f, 4, 1, "golpes"), P("fondo", "Profundidad", 0, 1, 0.6f, "%"), P("forma", "Forma", 0, 1, 0.3f, "%")),
        new Tipo("frenazo_cinta", "Frenazo de cinta", "creativos", false, "Al final de su trozo, la cinta se para poco a poco.",
            H("activo", "Frenar", 0, 1, 0, "%"), L("dura", "Duración", 1 / 4f, 8, 2, "golpes")),
        new Tipo("frenazo_vinilo", "Frenazo de vinilo", "creativos", false, "Al final de su trozo, el disco se para como al pulsar stop.",
            H("activo", "Frenar", 0, 1, 0, "%"), L("dura", "Duración", 1 / 4f, 4, 1, "golpes")),
        // --- 8.2 beta 7 · de mesa de DJ: los de las mesas de club (el filtro de un solo mando, flanger, phaser, ecos que suben
        // o se congelan, el barrido de ruido, el tono, el rebobinado y el scratch)
        new Tipo("filtro_dj", "Filtro de mesa", "dj", false, "Un solo mando, como en la mesa: a la izquierda tapa el sonido, a la derecha lo afina.",
            P("color", "Filtro", -1, 1, 0, "color"), P("reso", "Resonancia", 0, 1, 0.3f, "%")),
        new Tipo("flanger", "Flanger", "dj", false, "Un barrido de avión que sube y baja al ritmo.",
            L("cada", "Ciclo", 1, 32, 16, "golpes"), P("fondo", "Profundidad", 0, 1, 0.7f, "%"), P("realim", "Realimentación", -0.9f, 0.9f, 0.6f, "%")),
        new Tipo("phaser", "Phaser", "dj", false, "El sonido gira, como si diera vueltas, al ritmo.",
            L("cada", "Ciclo", 1, 32, 8, "golpes"), P("fondo", "Profundidad", 0, 1, 0.8f, "%"), P("realim", "Realimentación", 0, 0.9f, 0.5f, "%")),
        new Tipo("espiral", "Espiral", "dj", true, "Un eco que sube de tono en cada repetición.",
            L("tiempo", "Tiempo", 1 / 16f, 2, 0.5f, "golpes"), P("realim", "Repeticiones", 0, 0.95f, 0.6f, "%"), P("subida", "Subida", -12, 12, 5, "st")),
        new Tipo("helice", "Hélice", "dj", true, "Un eco que, al congelarlo, se queda repitiendo su último trozo sin parar.",
            L("tiempo", "Tiempo", 1 / 8f, 2, 1, "golpes"), P("realim", "Repeticiones", 0, 0.95f, 0.5f, "%"), P("congela", "Congelar", 0, 1, 0, "%")),
        new Tipo("ruido", "Barrido de ruido", "dj", false, "Un soplido de ruido blanco que sube o baja con su filtro: el de las subidas.",
            L("frec", "Frecuencia", 200, 16000, 2000, "Hz"), P("reso", "Resonancia", 0, 1, 0.4f, "%"), P("nivel", "Volumen", -36, 0, -14, "dB")),
        new Tipo("tono", "Tono", "dj", false, "Sube o baja el tono sin cambiar el ritmo.",
            P("st", "Tono", -12, 12, 0, "st")),
        new Tipo("rebobinado", "Rebobinado", "dj", false, "Al final de su trozo, el disco gira hacia atrás y se para, como al rebobinarlo con la mano.",
            H("activo", "Rebobinar", 0, 1, 0, "%"), L("dura", "Duración", 1 / 4f, 2, 1, "golpes")),
        new Tipo("scratch", "Scratch", "dj", false, "Al final de su trozo, el disco va adelante y atrás bajo la mano.",
            H("activo", "Rascar", 0, 1, 0, "%"), L("dura", "Duración", 1 / 4f, 4, 1, "golpes"), L("cada", "Cada", 1 / 8f, 1, 1 / 4f, "golpes")),
        // --- 9.0 · los nuevos (NovaTrucos)
        new Tipo("bombeo", "Bombeo", "dinamica", false, "La música se aparta con cada bombo y vuelve, como en una discoteca.",
            L("cada", "Cada", 1 / 2f, 4, 1, "golpes"), P("fondo", "Profundidad", 0, 1, 0.7f, "%"), P("vuelve", "Tarda en volver", 0.1f, 1, 0.6f, "%")),
        new Tipo("alrededor", "Alrededor", "creativos", false, "El sonido gira alrededor de tu cabeza. Se nota con auriculares.",
            L("cada", "Una vuelta", 4, 64, 16, "vuelta"), P("fondo", "Cuánto", 0, 1, 0.8f, "%")),
        new Tipo("congela", "Congelar", "creativos", false, "Al final de su trozo, la última nota se queda sonando y se apaga poco a poco.",
            H("activo", "Congelar", 0, 1, 0, "%"), L("dura", "Duración", 1, 16, 4, "golpes"), P("brillo", "Brillo", 0, 1, 0.5f, "%")),
        new Tipo("subida", "Subida afinada", "dj", false, "Al final de su trozo, crece hasta el compás y llega en la nota de la canción.",
            H("activo", "Subir", 0, 1, 0, "%"), L("dura", "Duración", 4, 32, 16, "vuelta"), P("nota", "Nota", -1, 11, -1, "nota"), P("como", "Sonido", 0, NovaTrucos.SUBIDAS.length - 1, 0, "subida"), P("fuerza", "Fuerza", -18, 6, 0, "dB")),
        new Tipo("medio", "Medio tiempo", "creativos", false, "Todo va a la mitad de velocidad, sin salirse del ritmo.",
            L("cada", "Cada", 2, 8, 4, "golpes"), P("tono", "Tono", -12, 0, -12, "st")),
        new Tipo("robot", "Robot", "voz", false, "La voz canta como un robot, en los acordes de la canción o en la nota que quieras, y se sigue entendiendo.",
            P("nota", "Nota", -1, 11, -1, "nota"), P("acorde", "Acorde", 0, 4, 4, "acorde"), P("claro", "Claridad", 0, 1, 0.35f, "%")),
        new Tipo("trocea", "Voz troceada", "voz", false, "Coge trozos de lo que se acaba de cantar y los toca con ritmo.",
            L("trozo", "Trozo", 1 / 8f, 1, 1 / 4f, "golpes"), P("patron", "Patrón", 0, NovaTrucos.PATRONES - 1, 0, "patron"), P("notas", "Notas", 0, NovaTrucos.MELODIAS, 0, "melodia")),
    };

    /** 9.0 beta 4 · Una combinación ya montada: varios efectos que se ponen de un toque. */
    static final class Combo {
        final String id, nombre, desc; private final Spec[] l;
        Combo(String id, String nombre, String desc, Spec... l) { this.id = id; this.nombre = nombre; this.desc = desc; this.l = l; }
        /** Sus efectos, para ponerlos (copias: cada canción, los suyos). */
        List<Spec> monta() { List<Spec> o = new ArrayList<>(); for (Spec s : l) o.add(s.copia()); return o; }
    }
    static final Combo[] COMBOS = {
        new Combo("club", "Club", "La música se aparta con cada bombo y todo pega más.",
            new Spec("bombeo").p("cada", 1).p("fondo", 0.65f).p("vuelve", 0.55f).en("base"), new Spec("eq").p("graves", 2.5f).p("agudos", 1.5f), new Spec("compresor").p("umbral", -14).p("ratio", 2).p("ataque", 15).p("relaj", 140).p("ganancia", 2)),
        new Combo("agua", "Bajo el agua", "Todo suena hundido y se mece despacio.",
            new Spec("paso_bajo").p("frec", 900).p("reso", 0.3f).v("frec", 0, 16, 0.3f), new Spec("flanger").p("cada", 16).p("fondo", 0.5f).p("realim", 0.4f).m(0.4f), new Spec("placa").p("tamano", 0.6f).p("oscuro", 0.5f).m(0.25f)),
        new Combo("tunel", "Túnel 8D", "El sonido da vueltas a tu cabeza. Con auriculares.",
            new Spec("alrededor").p("cada", 16).p("fondo", 1), new Spec("placa").p("tamano", 0.65f).p("oscuro", 0.35f).m(0.2f)),
        new Combo("gigante", "Voz gigante", "Su voz llena la sala, y la música se queda igual.",
            new Spec("eq").p("medios", 1.5f).p("fmedios", 2500).p("agudos", 2).en("voz"), new Spec("ping_pong").p("tiempo", 0.75f).p("realim", 0.35f).p("tono", 6000).m(0.2f).en("voz"), new Spec("reverb_sala").p("tamano", 0.85f).p("oscuro", 0.4f).p("antes", 45).m(0.3f).en("voz")),
        new Combo("lluvia", "Lluvia de voz", "Su voz cae a trozos, con ecos de un lado a otro.",
            new Spec("trocea").p("trozo", 0.25f).p("patron", 2).p("notas", 1).m(0.85f).en("voz"), new Spec("ping_pong").p("tiempo", 0.75f).p("realim", 0.5f).p("tono", 6500).m(0.35f).en("voz"), new Spec("placa").p("tamano", 0.6f).m(0.25f).en("voz")),
        new Combo("espacial", "Robot espacial", "Un robot canta los acordes y su voz brilla.",
            new Spec("robot").p("claro", 0.4f).en("voz"), new Spec("shimmer").p("tamano", 0.7f).p("brillo", 0.45f).m(0.3f).en("voz")),
        new Combo("lenta", "A cámara lenta", "Todo a la mitad de velocidad y más grave.",
            new Spec("medio").p("cada", 4).p("tono", -12), new Spec("reverb_sala").p("tamano", 0.7f).p("oscuro", 0.5f).m(0.22f)),
        new Combo("sucio", "Dembow sucio", "La base, rota y con más bajo. La voz, limpia.",
            new Spec("saturacion").p("empuje", 11).p("tono", 9000).p("salida", -3).m(0.6f).en("base"), new Spec("bombeo").p("cada", 1).p("fondo", 0.45f).p("vuelve", 0.45f).en("base"), new Spec("eq").p("graves", 3).en("base")),
        new Combo("radio", "Radio antigua", "Como si saliera de una radio de hace un siglo.",
            new Spec("paso_banda").p("frec", 1300).p("ancho", 0.5f), new Spec("saturacion").p("empuje", 12).p("tono", 6000).p("salida", 6), new Spec("lofi").p("edad", 0.55f).p("ruido", 0.25f).p("vaiven", 0.25f).m(0.7f)),
        new Combo("vinilo", "Vinilo viejo", "Con su chisporroteo, cálido y un poco torcido.",
            new Spec("lofi").p("edad", 0.4f).p("ruido", 0.4f).p("vaiven", 0.35f).m(0.8f), new Spec("valvula").p("empuje", 6).p("calidez", 0.7f).p("salida", 4).m(0.6f), new Spec("eq").p("graves", 1.5f).p("agudos", -3)),
        new Combo("estadio", "Estadio", "En directo, delante de miles de personas.",
            new Spec("reverb_sala").p("tamano", 0.95f).p("oscuro", 0.5f).p("antes", 70).m(0.32f), new Spec("eq").p("graves", 2).p("medios", 1).p("fmedios", 2000), new Spec("compresor").p("umbral", -14).p("ratio", 1.8f).p("ataque", 20).p("relaj", 220).p("ganancia", 1)),
        new Combo("sueno", "Sueño", "Flota, brilla y va girando muy despacio.",
            new Spec("paso_bajo").p("frec", 5500).p("reso", 0.15f), new Spec("phaser").p("cada", 32).p("fondo", 0.6f).p("realim", 0.35f).m(0.45f), new Spec("shimmer").p("tamano", 0.8f).p("brillo", 0.4f).m(0.32f)),
    };
    static Combo combo(String id) { for (Combo c : COMBOS) if (c.id.equals(id)) return c; return null; }

    /** 8.2 beta 7 · Los que suenan una vez, al final de su trozo (frenazos, rebobinado, scratch y, desde la 9.0, congelar y la subida): su mando oculto «activo». */
    static boolean unaVez(String id) { return id.startsWith("frenazo") || id.equals("rebobinado") || id.equals("scratch") || id.equals("congela") || id.equals("subida"); }

    static Tipo tipo(String id) { for (Tipo t : TIPOS) if (t.id.equals(id)) return t; return null; }

    // ======================================================================================== 2 · la partitura de un efecto
    /** Un efecto escrito en la partitura: su tipo, si está encendido, su mezcla, sus mandos y (si las tiene) sus curvas. */
    public static final class Spec {
        String t; boolean on = true; float m = 1;
        final Map<String, Float> p = new LinkedHashMap<>();
        /** Curvas: «m» (la mezcla) o el id de un mando → {compás, valor, compás, valor…}, compases desde su trozo. */
        final Map<String, float[]> c = new LinkedHashMap<>();
        /** 8.0 fase 2 · Vaivenes: «m» o el id de un mando → {forma, cada (golpes), cuánto (0 a 1), fase (0 a 1)}. */
        final Map<String, float[]> v = new LinkedHashMap<>();
        String quien = "";   // «nova» si lo puso Nova (así el Estudio sabe cuáles son tuyos)
        /** 9.0 beta 4 · En qué suena: «» (toda la canción), «voz» (solo su voz) o «base» (solo su música). Sin poder separar la voz, en todo. */
        String en = "";
        Spec(String t) { this.t = t; }
        Spec p(String k, float v) { p.put(k, v); return this; }
        Spec m(float v) { m = v; return this; }
        Spec c(String k, float... xv) { c.put(k, xv); return this; }
        /** Un vaivén al ritmo: forma (0 ola, 1 triángulo, 2 cuadrada, 3 sierra que sube, 4 sierra que baja, 5 al azar), cada cuántos golpes y cuánto. */
        Spec v(String k, int forma, float cada, float cuanto) { v.put(k, new float[] { forma, cada, cuanto, 0 }); return this; }
        Spec nova() { quien = "nova"; return this; }
        Spec en(String e) { en = e; return this; }
        Spec copia() {
            Spec s = new Spec(t); s.on = on; s.m = m; s.p.putAll(p);
            for (Map.Entry<String, float[]> e : c.entrySet()) s.c.put(e.getKey(), e.getValue().clone());
            for (Map.Entry<String, float[]> e : v.entrySet()) s.v.put(e.getKey(), e.getValue().clone());
            s.quien = quien; s.en = en; return s;
        }
        /** 9.0 beta 4 · Los ratos en que hace algo: {desde, hasta} en compases desde su trozo (vacío: nunca; sin curva, todo él). */
        List<double[]> ratos() {
            List<double[]> o = new ArrayList<>(); boolean una = unaVez(t); float[] xv = c.get(una ? "activo" : "m");
            if (!on || !una && m <= 0 && xv == null) return o;
            if (xv == null || xv.length < 2) { o.add(new double[] { Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY }); return o; }
            int n = xv.length / 2; Integer[] k = new Integer[n]; for (int i = 0; i < n; i++) k[i] = i; Arrays.sort(k, (a, b) -> Float.compare(xv[2 * a], xv[2 * b]));
            // (uno que suena una vez, desde que se pone en marcha hasta el final: lo que dure lo sabe él)
            double a = xv[2 * k[0] + 1] > 0 ? Double.NEGATIVE_INFINITY : Double.NaN;
            for (int i = 1; i < n; i++) {
                boolean s0 = xv[2 * k[i - 1] + 1] > 0, s1 = xv[2 * k[i] + 1] > 0;
                if (!s0 && s1 && Double.isNaN(a)) a = xv[2 * k[i - 1]]; else if (!s1 && !Double.isNaN(a) && !una) { o.add(new double[] { a, xv[2 * k[i]] }); a = Double.NaN; }
            }
            if (!Double.isNaN(a)) o.add(new double[] { a, Double.POSITIVE_INFINITY });
            return o;
        }
        /** Una copia con sus curvas movidas dx compases (para escuchar un paso suelto). */
        Spec mueve(double dx) { Spec s = copia(); for (float[] v : s.c.values()) for (int k = 0; k + 1 < v.length; k += 2) v[k] += (float) dx; return s; }

        String json() {
            StringBuilder b = new StringBuilder();
            b.append("{\"t\":\"").append(t).append("\",\"on\":").append(on).append(",\"m\":").append(num(m));
            if (!quien.isEmpty()) b.append(",\"de\":\"").append(quien).append('"');
            if (!en.isEmpty()) b.append(",\"en\":\"").append(en).append('"');
            b.append(",\"p\":{"); boolean f = true;
            for (Map.Entry<String, Float> e : p.entrySet()) { if (!f) b.append(','); f = false; b.append('"').append(e.getKey()).append("\":").append(num(e.getValue())); }
            b.append('}');
            if (!c.isEmpty()) {
                b.append(",\"c\":{"); f = true;
                for (Map.Entry<String, float[]> e : c.entrySet()) {
                    if (!f) b.append(','); f = false;
                    b.append('"').append(e.getKey()).append("\":[");
                    float[] v = e.getValue();
                    for (int k = 0; k < v.length; k++) { if (k > 0) b.append(','); b.append(num(v[k])); }
                    b.append(']');
                }
                b.append('}');
            }
            if (!v.isEmpty()) {
                b.append(",\"v\":{"); f = true;
                for (Map.Entry<String, float[]> e : v.entrySet()) {
                    if (!f) b.append(','); f = false;
                    float[] w = e.getValue();
                    b.append('"').append(e.getKey()).append("\":[").append(num(w[0])).append(',').append(num(w[1])).append(',').append(num(w[2])).append(',').append(num(w[3])).append(']');
                }
                b.append('}');
            }
            return b.append('}').toString();
        }
        static Spec de(Object o) {
            if (!(o instanceof Map)) return null;
            Map<?, ?> m = (Map<?, ?>) o;
            Object t = m.get("t");
            if (!(t instanceof String) || tipo((String) t) == null) return null;
            Spec s = new Spec((String) t);
            if (m.get("on") instanceof Boolean) s.on = (Boolean) m.get("on");
            if (m.get("m") instanceof Double) s.m = ((Double) m.get("m")).floatValue();
            if (m.get("de") instanceof String) s.quien = (String) m.get("de");
            if ("voz".equals(m.get("en")) || "base".equals(m.get("en"))) s.en = (String) m.get("en");
            if (m.get("p") instanceof Map) for (Map.Entry<?, ?> e : ((Map<?, ?>) m.get("p")).entrySet()) if (e.getValue() instanceof Double) s.p.put(String.valueOf(e.getKey()), ((Double) e.getValue()).floatValue());
            if (m.get("c") instanceof Map) for (Map.Entry<?, ?> e : ((Map<?, ?>) m.get("c")).entrySet()) {
                if (!(e.getValue() instanceof List)) continue;
                List<?> l = (List<?>) e.getValue();
                float[] v = new float[l.size() & ~1];
                for (int k = 0; k < v.length; k++) v[k] = l.get(k) instanceof Double ? ((Double) l.get(k)).floatValue() : 0;
                if (v.length >= 2) s.c.put(String.valueOf(e.getKey()), v);
            }
            if (m.get("v") instanceof Map) for (Map.Entry<?, ?> e : ((Map<?, ?>) m.get("v")).entrySet()) {
                if (!(e.getValue() instanceof List)) continue;
                List<?> l = (List<?>) e.getValue();
                if (l.size() < 3) continue;
                float[] w = new float[4];
                for (int k = 0; k < 4 && k < l.size(); k++) w[k] = l.get(k) instanceof Double ? ((Double) l.get(k)).floatValue() : 0;
                w[0] = Math.max(0, Math.min(FORMAS.length - 1, Math.round(w[0])));
                w[1] = Math.max(1 / 16f, Math.min(64, w[1] > 0 ? w[1] : 4));
                w[2] = Math.max(0, Math.min(1, w[2]));
                s.v.put(String.valueOf(e.getKey()), w);
            }
            return s;
        }
        /** Una lista de efectos desde su JSON (lo que no se entienda, se salta; null o roto: lista vacía). */
        static List<Spec> lista(String json) {
            List<Spec> out = new ArrayList<>();
            if (json == null || json.trim().isEmpty()) return out;
            try {
                Object o = leer(json);
                if (o instanceof List) for (Object e : (List<?>) o) { Spec s = de(e); if (s != null) out.add(s); }
            } catch (Throwable ignored) { }
            return out;
        }
        static String json(List<Spec> l) {
            StringBuilder b = new StringBuilder("[");
            for (int i = 0; i < l.size(); i++) { if (i > 0) b.append(','); b.append(l.get(i).json()); }
            return b.append(']').toString();
        }
    }
    static String num(double v) {
        if (Double.isNaN(v) || Double.isInfinite(v)) return "0";
        if (v == Math.rint(v) && Math.abs(v) < 1e9) return Long.toString((long) v);
        String s = String.format(Locale.US, "%.4f", v).replaceAll("0+$", "");
        if (s.endsWith(".")) s = s.substring(0, s.length() - 1);
        return s.equals("-0") ? "0" : s;
    }

    /** Un lector de JSON pequeño (Map, List, Double, String, Boolean o null), para no depender de Android. */
    static Object leer(String s) { return new Lector(s).valor(); }
    private static final class Lector {
        final String s; int i;
        Lector(String s) { this.s = s; }
        void esp() { while (i < s.length() && Character.isWhitespace(s.charAt(i))) i++; }
        Object valor() {
            esp();
            char c = s.charAt(i);
            if (c == '{') {
                i++; Map<String, Object> m = new LinkedHashMap<>(); esp();
                if (s.charAt(i) == '}') { i++; return m; }
                while (true) { esp(); String k = cadena(); esp(); i++; m.put(k, valor()); esp(); char d = s.charAt(i++); if (d == '}') return m; }
            }
            if (c == '[') {
                i++; List<Object> l = new ArrayList<>(); esp();
                if (s.charAt(i) == ']') { i++; return l; }
                while (true) { l.add(valor()); esp(); char d = s.charAt(i++); if (d == ']') return l; }
            }
            if (c == '"') return cadena();
            if (s.startsWith("true", i)) { i += 4; return Boolean.TRUE; }
            if (s.startsWith("false", i)) { i += 5; return Boolean.FALSE; }
            if (s.startsWith("null", i)) { i += 4; return null; }
            int a = i;
            while (i < s.length() && "+-0123456789.eE".indexOf(s.charAt(i)) >= 0) i++;
            return Double.parseDouble(s.substring(a, i));
        }
        String cadena() {
            StringBuilder b = new StringBuilder(); i++;
            while (true) {
                char c = s.charAt(i++);
                if (c == '"') return b.toString();
                if (c != '\\') { b.append(c); continue; }
                char e = s.charAt(i++);
                if (e == 'n') b.append('\n'); else if (e == 't') b.append('\t');
                else if (e == 'u') { b.append((char) Integer.parseInt(s.substring(i, i + 4), 16)); i += 4; }
                else b.append(e);
            }
        }
    }

    // ======================================================================================== 3 · las curvas y el reloj
    /** Del compás (desde el principio del trozo de la canción, o del remix) a segundos del remix. */
    interface Reloj { double seg(double compas); }

    /** Una curva en segundos: de un punto a otro en línea recta (los mandos de escala de notas, en esa escala). */
    static final class Curva {
        final double[] t; final float[] v; final boolean log;
        Curva(double[] t, float[] v, boolean log) { this.t = t; this.v = v; this.log = log; }
        float at(double s) {
            int n = t.length;
            if (s <= t[0]) return v[0];
            if (s >= t[n - 1]) return v[n - 1];
            int lo = 0, hi = n - 1;
            while (hi - lo > 1) { int m = (lo + hi) >>> 1; if (t[m] <= s) lo = m; else hi = m; }
            double u = (s - t[lo]) / Math.max(1e-9, t[hi] - t[lo]);
            if (log && v[lo] > 0 && v[hi] > 0) return (float) Math.exp(Math.log(v[lo]) + (Math.log(v[hi]) - Math.log(v[lo])) * u);
            return (float) (v[lo] + (v[hi] - v[lo]) * u);
        }
        /** Desde los puntos de la partitura {compás, valor…}, con su reloj (null si no hay al menos un punto). */
        static Curva de(float[] xv, Reloj r, Par par) {
            if (xv == null || xv.length < 2) return null;
            int n = xv.length / 2;
            Integer[] ord = new Integer[n];
            for (int k = 0; k < n; k++) ord[k] = k;
            Arrays.sort(ord, (a, b) -> Float.compare(xv[2 * a], xv[2 * b]));
            double[] t = new double[n]; float[] v = new float[n];
            for (int k = 0; k < n; k++) { int j = ord[k]; t[k] = r.seg(xv[2 * j]); v[k] = par != null ? par.lim(xv[2 * j + 1]) : Math.max(0, Math.min(1, xv[2 * j + 1])); }
            for (int k = 1; k < n; k++) if (t[k] < t[k - 1]) t[k] = t[k - 1];
            return new Curva(t, v, par != null && par.log);
        }
    }

    /** 8.0 fase 2 · Las formas del vaivén y cada cuánto puede ir (en golpes). */
    static final String[] FORMAS = { "Ola", "Triángulo", "Cuadrada", "Sierra que sube", "Sierra que baja", "Al azar" };
    static final float[] CADA = { 1 / 4f, 1 / 2f, 1, 2, 4, 8, 16, 32 };
    static final String[] CADA_NOMBRE = { "1/4 de golpe", "1/2 golpe", "1 golpe", "2 golpes", "1 compás", "2 compases", "4 compases", "8 compases" };

    /** Un vaivén: mueve un mando arriba y abajo al ritmo, alrededor de donde está (en la escala de su mando). */
    static final class Vaiven {
        final int forma; final double cada, cuanto, fase;
        Vaiven(float[] w) { forma = (int) w[0]; cada = Math.max(1 / 16.0, w[1]); cuanto = Math.max(0, Math.min(1, w[2])); fase = w.length > 3 ? w[3] : 0; }
        /** De −1 a 1, en el golpe g. */
        double onda(double g) {
            double x = g / cada + fase, ph = x - Math.floor(x);
            switch (forma) {
                case 1: return ph < 0.5 ? 4 * ph - 1 : 3 - 4 * ph;
                case 2: return ph < 0.5 ? 1 : -1;
                case 3: return 2 * ph - 1;
                case 4: return 1 - 2 * ph;
                case 5: { long k = (long) Math.floor(x) * 0x9E3779B97F4A7C15L; k ^= (k >>> 29); k *= 0xBF58476D1CE4E5B9L; k ^= (k >>> 32); return ((k >>> 11) * 0x1.0p-53) * 2 - 1; }
                default: return Math.sin(2 * Math.PI * ph);
            }
        }
        /** El valor de un mando movido por el vaivén (par null: la mezcla, de 0 a 1). */
        float mueve(Par par, float v, double g) {
            double d = cuanto * 0.5 * onda(g);
            if (par == null) return (float) Math.max(0, Math.min(1, v + d));
            return par.valor((float) Math.max(0, Math.min(1, par.pos(v) + d)));
        }
    }

    // ======================================================================================== 4 · el sonido
    /** Un efecto sonando. b: estéreo intercalado; off y n, en tramas; t0, la trama del remix (para ir al compás). */
    abstract static class Efecto {
        final Tipo tipo; final float[] p; float m = 1; boolean on = true;
        Curva[] cur; Curva curM;
        /** (fase 2) los vaivenes de cada mando y de la mezcla, y el valor de los mandos sin moverse */
        Vaiven[] vai; Vaiven vaiM; float[] base;
        final double beat, grid0;            // segundos por golpe, y dónde cae un primer golpe de compás (s)
        private float mAntes = -1; private boolean dormido = true; private long quieto = Long.MAX_VALUE / 4;
        private final float[] seco = new float[64];
        Efecto(Tipo t, double beat, double grid0) {
            tipo = t; p = new float[t.p.length];
            for (int k = 0; k < p.length; k++) p[k] = t.p[k].def;
            this.beat = Math.max(0.2, Math.min(1.5, beat)); this.grid0 = grid0;
        }
        /** Recalcula lo suyo tras cambiar algún mando. */
        void listo() { }
        abstract void proc(float[] b, int off, int n, long t0);
        /** (9.0) Lo que suena mientras está parado: los que necesitan saber qué se oyó antes (la voz troceada, congelar…) lo apuntan. */
        void oye(float[] b, int off, int n, long t0) { }
        /** Vacía su memoria (al despertar después de estar parado). */
        void limpia() { }
        /** Segundos que sigue sonando sin entrada. */
        double cola() { return 0; }
        /** Golpes desde la rejilla, en la trama t. */
        final double golpe(long t) { return (t / (double) SR - grid0) / beat; }
        final int frames(double golpes) { return (int) Math.round(golpes * beat * SR); }

        final void bloque(float[] b, int off, int n, long t, double s) {
            if (cur != null || vai != null) {
                boolean ch = false; double g = vai != null ? golpe(t) : 0;
                for (int k = 0; k < p.length; k++) {
                    Curva c = cur != null ? cur[k] : null; Vaiven w = vai != null ? vai[k] : null;
                    if (c == null && w == null) continue;
                    float v = c != null ? c.at(s) : base[k];
                    if (w != null) v = w.mueve(tipo.p[k], v, g);
                    if (v != p[k]) { p[k] = v; ch = true; }
                }
                if (ch) listo();
            }
            float m1 = curM != null ? curM.at(s) : m;
            if (vaiM != null) m1 = vaiM.mueve(null, m1, golpe(t));
            if (!on) m1 = 0;
            m1 = m1 < 0 ? 0 : m1 > 1 ? 1 : m1;
            float m0 = mAntes < 0 ? m1 : mAntes;
            mAntes = m1;
            if (m0 <= 0 && m1 <= 0) {
                // parado: los de envío siguen hasta que se acaba su cola; los de serie, ya
                quieto += n;
                if (!tipo.envio || quieto > (cola() + 0.05) * SR) { dormido = true; oye(b, off, n, t); return; }
            } else quieto = 0;
            if (dormido) { limpia(); dormido = false; }
            final int a = 2 * off, z = 2 * n;
            System.arraycopy(b, a, seco, 0, z);
            if (tipo.envio) {
                for (int i = 0; i < n; i++) { float g = m0 + (m1 - m0) * i / n; b[a + 2 * i] *= g; b[a + 2 * i + 1] *= g; }
                proc(b, off, n, t);
                for (int i = 0; i < z; i++) b[a + i] += seco[i];
            } else {
                proc(b, off, n, t);
                if (m0 < 1 || m1 < 1) for (int i = 0; i < n; i++) {
                    float g = m0 + (m1 - m0) * i / n;
                    b[a + 2 * i] = seco[2 * i] + (b[a + 2 * i] - seco[2 * i]) * g;
                    b[a + 2 * i + 1] = seco[2 * i + 1] + (b[a + 2 * i + 1] - seco[2 * i + 1]) * g;
                }
            }
        }
    }

    /** Una cadena de efectos, en orden. */
    static final class Cadena {
        final List<Efecto> fx = new ArrayList<>();
        boolean vacia() { return fx.isEmpty(); }
        void run(float[] b, int off, int n, long t0) {
            if (fx.isEmpty()) return;
            for (int i = 0; i < n; i += 32) {
                int k = Math.min(32, n - i);
                long t = t0 + i;
                double s = t / (double) SR;
                for (Efecto e : fx) e.bloque(b, off + i, k, t, s);
            }
            for (int i = 2 * off, z = 2 * (off + n); i < z; i++) { float v = b[i]; if (v != v || v > 8f || v < -8f) b[i] = v != v ? 0 : v > 0 ? 8f : -8f; }
        }
        double cola() { double c = 0; for (Efecto e : fx) c = Math.max(c, e.cola()); return c; }
        /** 9.0 · Los que cantan (el robot y la subida) van con los acordes de su canción (null: no se saben) y en su tono (−1: tampoco). */
        void canta(NovaTrucos.Acordes a, int tono) {
            for (Efecto e : fx) {
                if (e instanceof NovaTrucos.Robot) { NovaTrucos.Robot r = (NovaTrucos.Robot) e; r.canta = a; r.propia = tono; r.listo(); }
                else if (e instanceof NovaTrucos.Subida) ((NovaTrucos.Subida) e).propia = tono;
            }
        }
    }

    /** Hace la cadena de lo que dice la partitura. beat: segundos por golpe; grid0: dónde cae un primer golpe (s). */
    static Cadena cadena(List<Spec> specs, double beat, double grid0, Reloj r) {
        Cadena c = new Cadena();
        if (specs == null) return c;
        for (Spec s : specs) {
            Efecto e = crear(s, beat, grid0, r);
            if (e != null) c.fx.add(e);
        }
        return c;
    }

    static Efecto crear(Spec s, double beat, double grid0, Reloj r) {
        Tipo t = tipo(s.t);
        if (t == null || !s.on) return null;
        Efecto e = nuevo(t, beat, grid0);
        for (int k = 0; k < t.p.length; k++) { Float v = s.p.get(t.p[k].id); if (v != null) e.p[k] = t.p[k].lim(v); }
        e.m = Math.max(0, Math.min(1, s.m));
        if (r != null && !s.c.isEmpty()) {
            for (int k = 0; k < t.p.length; k++) {
                Curva cv = Curva.de(s.c.get(t.p[k].id), r, t.p[k]);
                if (cv != null) { if (e.cur == null) e.cur = new Curva[t.p.length]; e.cur[k] = cv; }
            }
            e.curM = Curva.de(s.c.get("m"), r, null);
        }
        if (!s.v.isEmpty()) {
            for (int k = 0; k < t.p.length; k++) {
                float[] w = s.v.get(t.p[k].id);
                if (w != null && !t.p[k].oculto && w[2] > 0) { if (e.vai == null) e.vai = new Vaiven[t.p.length]; e.vai[k] = new Vaiven(w); }
            }
            float[] wm = s.v.get("m");
            if (wm != null && wm[2] > 0) e.vaiM = new Vaiven(wm);
        }
        e.base = e.p.clone();
        e.listo();
        return e;
    }

    private static Efecto nuevo(Tipo t, double b, double g) {
        switch (t.id) {
            case "paso_bajo": return new Filtro(t, b, g, 0);
            case "paso_alto": return new Filtro(t, b, g, 1);
            case "paso_banda": return new Filtro(t, b, g, 2);
            case "notch": return new Filtro(t, b, g, 3);
            case "resonante": return new Filtro(t, b, g, 4);
            case "peine": return new Peine(t, b, g);
            case "formante": return new Formante(t, b, g);
            case "ping_pong": return new Eco(t, b, g, 0);
            case "dub": return new Eco(t, b, g, 1);
            case "cinta": return new Eco(t, b, g, 2);
            case "beat_repeat": return new Repite(t, b, g, false);
            case "eco_reverso": return new Reverso(t, b, g);
            case "reverb_sala": return new Reverb(t, b, g, 0);
            case "placa": return new Reverb(t, b, g, 1);
            case "shimmer": return new Reverb(t, b, g, 2);
            case "reverb_reversa": return new Reverb(t, b, g, 3);
            case "muelle": return new Muelle(t, b, g);
            case "saturacion": return new Satura(t, b, g, 0);
            case "valvula": return new Satura(t, b, g, 1);
            case "waveshaper": return new Satura(t, b, g, 2);
            case "bitcrusher": return new Crusher(t, b, g);
            case "lofi": return new Lofi(t, b, g);
            case "eq": return new Eq(t, b, g);
            case "compresor": return new Compresor(t, b, g);
            case "limitador": return new Limitador(t, b, g);
            case "stutter": return new Repite(t, b, g, true);
            case "slicer": return new Slicer(t, b, g);
            case "puerta": return new Puerta(t, b, g);
            case "frenazo_cinta": return new Frenazo(t, b, g, false);
            case "frenazo_vinilo": return new Frenazo(t, b, g, true);
            case "filtro_dj": return new FiltroDj(t, b, g);
            case "flanger": return new Flanger(t, b, g);
            case "phaser": return new Phaser(t, b, g);
            case "espiral": return new Espiral(t, b, g);
            case "helice": return new Helice(t, b, g);
            case "ruido": return new Ruido(t, b, g);
            case "tono": return new TonoFx(t, b, g);
            case "rebobinado": return new Rebobina(t, b, g);
            case "bombeo": return new NovaTrucos.Bombeo(t, b, g);
            case "alrededor": return new NovaTrucos.Alrededor(t, b, g);
            case "congela": return new NovaTrucos.Congela(t, b, g);
            case "subida": return new NovaTrucos.Subida(t, b, g);
            case "medio": return new NovaTrucos.Medio(t, b, g);
            case "robot": return new NovaTrucos.Robot(t, b, g);
            case "trocea": return new NovaTrucos.Trocea(t, b, g);
            default: return new Scratch(t, b, g);
        }
    }

    // ---------------------------------------------------------------------------------------- piezas
    static double db(double v) { return Math.pow(10, v / 20); }
    /** tanh rápida (aproximación de Padé, exacta en ±3 y plana desde ahí). */
    static double th(double x) { if (x >= 3) return 1; if (x <= -3) return -1; double x2 = x * x; return x * (27 + x2) / (27 + 9 * x2); }

    /** Filtro de estado variable (Zavalishin): estable aunque se mueva rápido. Da paso bajo, banda y alto a la vez. */
    static final class Svf {
        double g, k = 1.4, a1, a2, a3, c1, c2, lp, bp, hp;
        void set(double f, double q) {
            g = Math.tan(Math.PI * Math.max(10, Math.min(f, SR * 0.45)) / SR); k = 1 / Math.max(0.05, q);
            a1 = 1 / (1 + g * (g + k)); a2 = g * a1; a3 = g * a2;
        }
        double run(double x) {
            double v3 = x - c2, v1 = a1 * c1 + a2 * v3, v2 = c2 + a2 * c1 + a3 * v3;
            c1 = 2 * v1 - c1; c2 = 2 * v2 - c2;
            lp = v2; bp = v1; hp = x - k * v1 - v2;
            return v2;
        }
        void limpia() { c1 = c2 = 0; }
    }

    /** Una línea de retraso estéreo (tamaño en potencia de dos), con lectura entre muestras. */
    static final class Linea {
        final float[] l, r; final int mask; int w;
        Linea(int frames) { int n = Integer.highestOneBit(Math.max(64, frames)) << 1; l = new float[n]; r = new float[n]; mask = n - 1; }
        int largo() { return l.length - 2; }
        void put(float a, float b) { l[w] = a; r[w] = b; w = (w + 1) & mask; }
        /** Lo que entró hace d tramas (d ≥ 1: 1 es lo último). */
        float L(double d) { return lee(l, d); }
        float R(double d) { return lee(r, d); }
        private float lee(float[] x, double d) {
            if (d < 1) d = 1; else if (d > l.length - 2) d = l.length - 2;
            double pos = w - d; int i = (int) Math.floor(pos); float f = (float) (pos - i);
            float a = x[i & mask], b = x[(i + 1) & mask];
            return a + (b - a) * f;
        }
        void limpia() { Arrays.fill(l, 0f); Arrays.fill(r, 0f); }
    }

    private static long semilla = 0x2545F4914F6CDD1DL;
    static double ruido() { semilla ^= semilla << 13; semilla ^= semilla >>> 7; semilla ^= semilla << 17; return ((semilla >>> 11) * (1.0 / (1L << 53))) * 2 - 1; }

    // ---------------------------------------------------------------------------------------- filtros
    static final class Filtro extends Efecto {
        final int modo;   // 0 bajo · 1 alto · 2 banda · 3 notch · 4 resonante
        final Svf[] s = { new Svf(), new Svf(), new Svf(), new Svf() };
        double drv = 1, gin = 1;
        Filtro(Tipo t, double b, double g, int modo) { super(t, b, g); this.modo = modo; }
        @Override void listo() {
            double f = p[0];
            if (modo <= 1) {
                // (de 24 dB por octava, como el filtro de una mesa de DJ; la resonancia, en la segunda etapa)
                double q2 = 1.307 * (1 + p[1] * p[1] * 7);
                s[0].set(f, 0.541); s[1].set(f, 0.541); s[2].set(f, q2); s[3].set(f, q2);
            } else if (modo <= 3) {
                double q = 0.5 * Math.pow(2, (1 - p[1]) * 5);
                s[0].set(f, q); s[1].set(f, q);
            } else {
                double q = 0.707 + p[1] * p[1] * 22;
                s[0].set(f, q); s[1].set(f, q);
                drv = 1 + p[2] * 4; gin = 1 / (1 + p[1] * 0.8);
            }
        }
        @Override void limpia() { for (Svf v : s) v.limpia(); }
        @Override void proc(float[] b, int off, int n, long t0) {
            for (int i = 0; i < n; i++) {
                int j = 2 * (off + i);
                for (int c = 0; c < 2; c++) {
                    double x = b[j + c], y;
                    Svf a = s[c], z = s[2 + c];
                    switch (modo) {
                        case 0: y = z.run(a.run(x)); break;
                        case 1: a.run(x); z.run(a.hp); y = z.hp; break;
                        case 2: a.run(x); y = a.bp * a.k; break;
                        case 3: a.run(x); y = a.lp + a.hp; break;
                        default: a.run(x * gin * drv); y = th(a.lp) / drv;
                    }
                    b[j + c] = (float) y;
                }
            }
        }
    }

    static final class Peine extends Efecto {
        final float[] bl = new float[4096], br = new float[4096]; int w; double d = 200, ll, lr;
        Peine(Tipo t, double b, double g) { super(t, b, g); }
        @Override void listo() { d = Math.max(2, SR / (double) p[0]); }
        @Override void limpia() { Arrays.fill(bl, 0f); Arrays.fill(br, 0f); ll = lr = 0; }
        @Override void proc(float[] b, int off, int n, long t0) {
            final double fb = p[1], a = 1 - p[2] * 0.85, norm = 1 - Math.abs(fb) * 0.6;
            for (int i = 0; i < n; i++) {
                int j = 2 * (off + i);
                double pos = w - d; int k = (int) Math.floor(pos); double f = pos - k;
                double yl = bl[k & 4095] + (bl[(k + 1) & 4095] - bl[k & 4095]) * f, yr = br[k & 4095] + (br[(k + 1) & 4095] - br[k & 4095]) * f;
                ll += a * (yl - ll); lr += a * (yr - lr);
                double ol = b[j] + fb * ll, or = b[j + 1] + fb * lr;
                bl[w] = (float) ol; br[w] = (float) or; w = (w + 1) & 4095;
                b[j] = (float) (ol * norm); b[j + 1] = (float) (or * norm);
            }
        }
    }

    private static final float[][] VOC = { { 730, 1090, 2440 }, { 530, 1840, 2480 }, { 270, 2290, 3010 }, { 570, 840, 2410 }, { 300, 870, 2240 } };
    static final class Formante extends Efecto {
        final Svf[] s = new Svf[6];
        Formante(Tipo t, double b, double g) { super(t, b, g); for (int k = 0; k < 6; k++) s[k] = new Svf(); }
        @Override void listo() {
            float v = Math.max(0, Math.min(4, p[0]));
            int a = (int) Math.floor(v), z = Math.min(4, a + 1); double u = v - a, q = 3 + p[1] * 15;
            for (int k = 0; k < 3; k++) {
                double f = Math.exp(Math.log(VOC[a][k]) * (1 - u) + Math.log(VOC[z][k]) * u);
                s[k].set(f, q); s[k + 3].set(f, q);
            }
        }
        @Override void limpia() { for (Svf v : s) v.limpia(); }
        @Override void proc(float[] b, int off, int n, long t0) {
            final double[] gk = { 1, 0.6, 0.35 };
            for (int i = 0; i < n; i++) {
                int j = 2 * (off + i);
                for (int c = 0; c < 2; c++) {
                    double x = b[j + c], y = 0;
                    for (int k = 0; k < 3; k++) { Svf f = s[3 * c + k]; f.run(x); y += f.bp * f.k * gk[k]; }
                    b[j + c] = (float) (y * 1.5);
                }
            }
        }
    }

    // ---------------------------------------------------------------------------------------- ecos
    static final class Eco extends Efecto {
        final int modo;   // 0 ping-pong · 1 dub · 2 cinta
        final Linea a; double dl = -1, ca, ll, lr, hl, hr, ph1, ph2;
        Eco(Tipo t, double b, double g, int modo) { super(t, b, g); this.modo = modo; a = new Linea(frames(2) + 2048); }
        @Override void listo() { double fc = modo == 2 ? 3800 : p[2]; ca = 1 - Math.exp(-2 * Math.PI * fc / SR); }
        @Override void limpia() { a.limpia(); ll = lr = hl = hr = 0; dl = -1; }
        @Override double cola() { double fb = Math.min(0.97, p[1]); return fb <= 0 ? p[0] * beat : Math.min(12, p[0] * beat * Math.log(0.001) / Math.log(fb)); }
        @Override void proc(float[] b, int off, int n, long t0) {
            final double want = Math.max(16, p[0] * beat * SR), fb = p[1], ch = 1 - Math.exp(-2 * Math.PI * 140 / SR);
            if (dl < 0) dl = want;
            for (int i = 0; i < n; i++) {
                int j = 2 * (off + i);
                dl += (want - dl) * 0.0006;   // (el tiempo cambia suave: sin chasquidos)
                double inL = b[j], inR = b[j + 1], oL, oR;
                if (modo == 0) {
                    oL = a.L(dl); oR = a.R(dl);
                    ll += ca * (oR - ll); lr += ca * (oL - lr);
                    a.put((float) ((inL + inR) * 0.7 + ll * fb), (float) (lr * fb));
                } else if (modo == 1) {
                    oL = a.L(dl); oR = a.R(dl * 1.0123);
                    ll += ca * (oL - ll); lr += ca * (oR - lr);
                    hl += ch * (ll - hl); hr += ch * (lr - hr);
                    double fl = th((ll - hl) * 1.3) / 1.3, fr = th((lr - hr) * 1.3) / 1.3;
                    a.put((float) (inL + fb * (fl * 0.88 + fr * 0.12)), (float) (inR + fb * (fr * 0.88 + fl * 0.12)));
                } else {
                    ph1 += 2 * Math.PI * 0.55 / SR; ph2 += 2 * Math.PI * 6.3 / SR;
                    if (ph1 > 2 * Math.PI) ph1 -= 2 * Math.PI;
                    if (ph2 > 2 * Math.PI) ph2 -= 2 * Math.PI;
                    double v = p[2], mL = 1 + v * (0.003 * Math.sin(ph1) + 0.0011 * Math.sin(ph2)), mR = 1 + v * (0.003 * Math.sin(ph1 + 1.3) + 0.0011 * Math.sin(ph2 + 2.1));
                    oL = a.L(dl * mL); oR = a.R(dl * mR);
                    ll += ca * (oL - ll); lr += ca * (oR - lr);
                    hl += ch * (ll - hl); hr += ch * (lr - hr);
                    a.put((float) (inL + fb * th((ll - hl) * 1.2) / 1.2), (float) (inR + fb * th((lr - hr) * 1.2) / 1.2));
                }
                b[j] = (float) oL; b[j + 1] = (float) oR;
            }
        }
    }

    /** Beat repeat y stutter: guarda un trozo al empezar su zona y lo repite hasta el final de la zona. */
    static final class Repite extends Efecto {
        final boolean tart; final float[] cap; final int capN;
        long zona = Long.MIN_VALUE;
        Repite(Tipo t, double b, double g, boolean tart) { super(t, b, g); this.tart = tart; capN = frames(1) + 64; cap = new float[capN * 2]; }
        @Override void limpia() { zona = Long.MIN_VALUE; }
        @Override void proc(float[] b, int off, int n, long t0) {
            final double V = tart ? 4 : p[1], cu = tart ? p[1] : p[2];
            for (int i = 0; i < n; i++) {
                int j = 2 * (off + i);
                long t = t0 + i;
                double pb = golpe(t), w = Math.floor(pb / V), ph = pb - w * V, rz = V * (1 - cu);
                if (cu <= 0.001 || ph < rz) { zona = Long.MIN_VALUE; continue; }
                long zs = Math.round((grid0 + (w * V + rz) * beat) * SR);
                if (zona != zs) { zona = zs; }
                long rel = t - zs;
                if (rel < 0) rel = 0;
                double L = p[0] * beat * SR;
                if (tart && p[2] > 0) L *= 1 - p[2] * 0.75 * Math.min(1, (ph - rz) / Math.max(1e-6, V - rz));
                int Li = (int) Math.max(64, Math.min(capN - 1, L));
                if (rel < capN && rel < Li) {
                    // (el primer trozo suena tal cual y se guarda)
                    cap[2 * (int) rel] = b[j]; cap[2 * (int) rel + 1] = b[j + 1];
                    if (rel >= Li - 88) { float e = (Li - rel) / 88f; b[j] *= e; b[j + 1] *= e; }
                    continue;
                }
                int pos = (int) (rel % Li);
                float e = Math.min(1f, Math.min(pos / 88f, (Li - pos) / 88f));
                if (tart && pos > 0.8 * Li) e *= (float) ((Li - pos) / (0.2 * Li));
                b[j] = cap[2 * pos] * e; b[j + 1] = cap[2 * pos + 1] * e;
            }
        }
    }

    /** Eco al revés: dos cabezas que leen hacia atrás lo último que entró, con ventanas que se cruzan. */
    static final class Reverso extends Efecto {
        final Linea a; double ph;
        Reverso(Tipo t, double b, double g) { super(t, b, g); a = new Linea(2 * frames(2) + 1024); }
        @Override void limpia() { a.limpia(); ph = 0; }
        @Override double cola() { double fb = Math.max(0.05, p[1]); return Math.min(12, 2 * p[0] * beat * (1 + Math.log(0.001) / Math.log(fb))); }
        @Override void proc(float[] b, int off, int n, long t0) {
            final double L = Math.max(256, Math.min(a.largo() / 2.0 - 4, p[0] * beat * SR)), fb = p[1];
            for (int i = 0; i < n; i++) {
                int j = 2 * (off + i);
                double oL = 0, oR = 0;
                for (int h = 0; h < 2; h++) {
                    double f = ph + h * 0.5; if (f >= 1) f -= 1;
                    double d = 1 + 2 * f * L, w = Math.sin(Math.PI * f); w *= w;
                    oL += a.L(d) * w; oR += a.R(d) * w;
                }
                a.put((float) (b[j] + fb * oL), (float) (b[j + 1] + fb * oR));
                ph += 1 / L; if (ph >= 1) ph -= 1;
                b[j] = (float) oL; b[j + 1] = (float) oR;
            }
        }
    }

    // ---------------------------------------------------------------------------------------- reverbs
    /** Reverb de 8 líneas que se realimentan mezcladas (Hadamard), con difusores a la entrada y algo de vaivén. */
    static final class Fdn {
        final float[][] d = new float[8][]; final int[] mask = new int[8], w = new int[8]; final double[] len = new double[8];
        final double[] g = new double[8], z = new double[8], y = new double[8], h = new double[8];
        final float[][] ap = new float[4][]; final int[] apn = new int[4], apw = new int[4];
        double damp, apg = 0.6, m1, m2, oL, oR;
        static final int[] LENS = { 1557, 1617, 1491, 1422, 1277, 1356, 1188, 1116 };
        static final int[] APS = { 142, 107, 379, 277 };
        Fdn(double escala) {
            for (int k = 0; k < 8; k++) {
                len[k] = LENS[k] * escala;
                int sz = Integer.highestOneBit((int) len[k] + 40) << 1;
                d[k] = new float[sz]; mask[k] = sz - 1;
            }
            for (int k = 0; k < 4; k++) { apn[k] = (int) Math.max(8, APS[k] * Math.min(1.5, escala)); ap[k] = new float[apn[k]]; }
        }
        void tiempo(double rt60, double oscuro) {
            for (int k = 0; k < 8; k++) g[k] = Math.pow(10, -3.0 * len[k] / (SR * Math.max(0.1, rt60)));
            damp = Math.max(0, Math.min(0.92, oscuro * 0.85));
        }
        void limpia() { for (float[] x : d) Arrays.fill(x, 0f); for (float[] x : ap) Arrays.fill(x, 0f); Arrays.fill(z, 0); }
        private double ap(int k, double x) { float bv = ap[k][apw[k]]; double yv = -apg * x + bv; ap[k][apw[k]] = (float) (x + apg * yv); apw[k] = (apw[k] + 1) % apn[k]; return yv; }
        void run(double inL, double inR) {
            double l = ap(1, ap(0, inL)), r = ap(3, ap(2, inR));
            m1 += 2 * Math.PI * 0.71 / SR; m2 += 2 * Math.PI * 0.93 / SR;
            if (m1 > 2 * Math.PI) m1 -= 2 * Math.PI;
            if (m2 > 2 * Math.PI) m2 -= 2 * Math.PI;
            for (int k = 0; k < 8; k++) {
                double dd = len[k] + (k == 0 ? 7 * Math.sin(m1) : k == 5 ? 7 * Math.sin(m2) : 0);
                double pos = w[k] - dd; int i = (int) Math.floor(pos); double f = pos - i;
                float a = d[k][i & mask[k]], b = d[k][(i + 1) & mask[k]];
                y[k] = a + (b - a) * f;
                z[k] = y[k] * (1 - damp) + z[k] * damp;
            }
            // Hadamard de 8 (rápida), normalizada
            for (int k = 0; k < 8; k++) h[k] = z[k];
            for (int s = 1; s < 8; s <<= 1) for (int i = 0; i < 8; i += s << 1) for (int k = i; k < i + s; k++) { double a = h[k], b = h[k + s]; h[k] = a + b; h[k + s] = a - b; }
            final double nrm = 0.35355339059327373;
            for (int k = 0; k < 8; k++) {
                double in = (k & 1) == 0 ? l : r;
                if (k == 2 || k == 5 || k == 7) in = -in;
                d[k][w[k]] = (float) (h[k] * nrm * g[k] + in * 0.5);
                w[k] = (w[k] + 1) & mask[k];
            }
            oL = (y[0] - y[2] + y[4] + y[6]) * 0.45; oR = (y[1] + y[3] - y[5] + y[7]) * 0.45;
        }
    }

    /** Sala, placa, shimmer y al revés: la misma reverb con otro tamaño, brillo o envolvente. */
    static final class Reverb extends Efecto {
        final int modo;   // 0 sala · 1 placa · 2 shimmer · 3 al revés
        final Fdn f; final Linea pre = new Linea(SR / 5);
        final float[] ob = new float[4096]; int ow; double oph, sl, sh;   // (shimmer: la octava de arriba)
        double rt = 2, preD = 1;
        Reverb(Tipo t, double b, double g, int modo) {
            super(t, b, g); this.modo = modo;
            f = new Fdn(modo == 1 ? 0.85 : modo == 2 ? 1.6 : 1.35);
            if (modo == 1) f.apg = 0.72;
        }
        @Override void listo() {
            double sz = p[0];
            switch (modo) {
                case 0: rt = 1.2 + Math.pow(sz, 1.5) * 5.5; f.tiempo(rt, p[1]); preD = p[2] * SR / 1000.0; break;
                case 1: rt = 0.8 + sz * 3.2; f.tiempo(rt, p[1]); preD = p[2] * SR / 1000.0; break;
                case 2: rt = 2.5 + sz * 6; f.tiempo(rt, p[2]); preD = 0.012 * SR; break;
                default: rt = 1.5 + sz * 4; f.tiempo(rt, 0.4); preD = 0.005 * SR;
            }
        }
        @Override void limpia() { f.limpia(); pre.limpia(); Arrays.fill(ob, 0f); sl = sh = 0; }
        @Override double cola() { return Math.min(14, rt * (modo == 2 ? 1.6 : 1)); }
        @Override void proc(float[] b, int off, int n, long t0) {
            final double sc = modo == 2 ? p[1] * 0.42 : 0, cl = 1 - Math.exp(-2 * Math.PI * 6000 / SR), ch = 1 - Math.exp(-2 * Math.PI * 300 / SR);
            final double cada = modo == 3 ? p[1] : 1;
            for (int i = 0; i < n; i++) {
                int j = 2 * (off + i);
                pre.put(b[j], b[j + 1]);
                double l = pre.L(Math.max(1, preD)), r = pre.R(Math.max(1, preD));
                if (modo == 2) {
                    // la octava de arriba de lo que ya suena, de vuelta a la entrada (dos cabezas que corren el doble)
                    double mono = (f.oL + f.oR) * 0.5;
                    ob[ow] = (float) mono; ow = (ow + 1) & 4095;
                    double s = 0;
                    for (int hh = 0; hh < 2; hh++) {
                        double ph = oph + hh * 0.5; if (ph >= 1) ph -= 1;
                        double dd = 1 + 2048 * (1 - ph), pos = ow - dd; int k = (int) Math.floor(pos); double fr = pos - k;
                        double v = ob[k & 4095] + (ob[(k + 1) & 4095] - ob[k & 4095]) * fr, wv = Math.sin(Math.PI * ph);
                        s += v * wv * wv;
                    }
                    oph += 1 / 2048.0; if (oph >= 1) oph -= 1;
                    sl += cl * (s - sl); sh += ch * (sl - sh);
                    double sv = (sl - sh) * sc;
                    l += sv; r += sv;
                }
                f.run(l, r);
                double oL = f.oL, oR = f.oR;
                if (modo == 3) {
                    double ph = golpe(t0 + i) / cada; ph -= Math.floor(ph);
                    double env = ph * ph * 2.4 * Math.min(1, (1 - ph) * cada * beat * SR / 132.0);
                    oL *= env; oR *= env;
                }
                b[j] = (float) oL; b[j + 1] = (float) oR;
            }
        }
    }

    /** Muelle: muchos pasatodo seguidos (el sonido se estira: el «boing») dentro de un bucle con retraso. */
    static final class Muelle extends Efecto {
        static final int NA = 24;
        final double[][] x1 = new double[2][NA], y1 = new double[2][NA];
        final Linea dl = new Linea(SR / 10); final Svf[] bp = { new Svf(), new Svf() };
        double D = 1500, fb = 0.7;
        Muelle(Tipo t, double b, double g) { super(t, b, g); }
        @Override void listo() { D = (0.025 + (1 - p[0]) * 0.045) * SR; fb = 0.55 + p[1] * 0.38; bp[0].set(p[2], 0.9); bp[1].set(p[2], 0.9); }
        @Override void limpia() { dl.limpia(); for (double[] a : x1) Arrays.fill(a, 0); for (double[] a : y1) Arrays.fill(a, 0); bp[0].limpia(); bp[1].limpia(); }
        @Override double cola() { return Math.min(8, D / SR * Math.log(0.001) / Math.log(fb)); }
        @Override void proc(float[] b, int off, int n, long t0) {
            final double a = 0.62;
            for (int i = 0; i < n; i++) {
                int j = 2 * (off + i);
                double fl = dl.L(D), fr = dl.R(D * 1.013), o0 = 0, o1 = 0;
                for (int c = 0; c < 2; c++) {
                    double v = (c == 0 ? b[j] : b[j + 1]) * 0.6 + fb * (c == 0 ? fl : fr);
                    for (int k = 0; k < NA; k++) { double yv = a * v + x1[c][k] - a * y1[c][k]; x1[c][k] = v; y1[c][k] = yv; v = yv; }
                    bp[c].run(v);
                    double o = bp[c].bp * bp[c].k;
                    if (c == 0) o0 = o; else o1 = o;
                }
                dl.put((float) o0, (float) o1);
                b[j] = (float) (o0 * 1.4); b[j + 1] = (float) (o1 * 1.4);
            }
        }
    }

    // ---------------------------------------------------------------------------------------- distorsión
    static final class Satura extends Efecto {
        final int modo;   // 0 saturación · 1 válvula · 2 waveshaper
        final Svf[] tono = { new Svf(), new Svf() }; double g = 1, mk = 1, out = 1, bias, hpl, hpr, xl, xr;
        Satura(Tipo t, double b, double gg, int modo) { super(t, b, gg); this.modo = modo; }
        @Override void listo() {
            if (modo == 0) { g = db(p[0]); mk = 1 / Math.sqrt(g); out = db(p[2]); tono[0].set(p[1], 0.707); tono[1].set(p[1], 0.707); }
            else if (modo == 1) { g = db(p[0]); mk = 1 / Math.sqrt(g); out = db(p[2]); bias = p[1] * 0.6; }
            else { g = db(p[1]); mk = 1 / Math.sqrt(g); out = db(p[2]); }
        }
        @Override void limpia() { tono[0].limpia(); tono[1].limpia(); hpl = hpr = xl = xr = 0; }
        @Override void proc(float[] b, int off, int n, long t0) {
            final double dc = 1 - Math.exp(-2 * Math.PI * 12 / SR), fm = p[0];
            for (int i = 0; i < n; i++) {
                int j = 2 * (off + i);
                for (int c = 0; c < 2; c++) {
                    double x = b[j + c] * g, y;
                    if (modo == 0) y = tono[c].run(th(x));
                    else if (modo == 1) {
                        y = th(x + bias) - th(bias);
                        // (la válvula deja algo de continua: se quita)
                        if (c == 0) { hpl += dc * (y - hpl); y -= hpl; } else { hpr += dc * (y - hpr); y -= hpr; }
                    } else {
                        double soft = th(x), hard = x > 1 ? 1 : x < -1 ? -1 : x, fold = Math.sin(Math.PI / 2 * x);
                        y = fm < 0.5 ? soft + (hard - soft) * fm * 2 : hard + (fold - hard) * (fm - 0.5) * 2;
                    }
                    b[j + c] = (float) (y * mk * out);
                }
            }
        }
    }

    static final class Crusher extends Efecto {
        double ph = 1, hl, hr;
        Crusher(Tipo t, double b, double g) { super(t, b, g); }
        @Override void limpia() { ph = 1; hl = hr = 0; }
        @Override void proc(float[] b, int off, int n, long t0) {
            final double lv = Math.pow(2, p[0] - 1), st = p[1] / SR;
            for (int i = 0; i < n; i++) {
                int j = 2 * (off + i);
                ph += st;
                if (ph >= 1) { ph -= Math.floor(ph); hl = Math.round(b[j] * lv) / lv; hr = Math.round(b[j + 1] * lv) / lv; }
                b[j] = (float) hl; b[j + 1] = (float) hr;
            }
        }
    }

    static final class Lofi extends Efecto {
        final Svf[] lp = { new Svf(), new Svf(), new Svf(), new Svf() }; final Linea wow = new Linea(2048);
        double hpl, hpr, ch, ph1, ph2, crk, hiss;
        Lofi(Tipo t, double b, double g) { super(t, b, g); }
        @Override void listo() {
            double fc = 12000 * Math.pow(0.2, p[0]);
            for (Svf s : lp) s.set(fc, 0.707);
            ch = 1 - Math.exp(-2 * Math.PI * (60 + p[0] * 240) / SR);
        }
        @Override void limpia() { for (Svf s : lp) s.limpia(); wow.limpia(); hpl = hpr = crk = hiss = 0; }
        @Override void proc(float[] b, int off, int n, long t0) {
            final double ed = p[0], rz = p[1], vv = p[2], side = 1 - 0.7 * ed, rate = rz * 14.0 / SR;
            for (int i = 0; i < n; i++) {
                int j = 2 * (off + i);
                ph1 += 2 * Math.PI * 0.5 / SR; ph2 += 2 * Math.PI * 5.7 / SR;
                if (ph1 > 2 * Math.PI) ph1 -= 2 * Math.PI;
                if (ph2 > 2 * Math.PI) ph2 -= 2 * Math.PI;
                wow.put(b[j], b[j + 1]);
                double d = 24 + vv * (16 * Math.sin(ph1) + 3 * Math.sin(ph2));
                double l = wow.L(d), r = wow.R(d);
                double mid = (l + r) * 0.5, sd = (l - r) * 0.5 * side;
                l = mid + sd; r = mid - sd;
                l = lp[2].run(lp[0].run(l)); r = lp[3].run(lp[1].run(r));
                hpl += ch * (l - hpl); hpr += ch * (r - hpr);
                l -= hpl; r -= hpr;
                // soplido y crujidos de disco
                hiss += 0.25 * (ruido() - hiss);
                if (Math.abs(ruido()) < rate) crk = (ruido() > 0 ? 1 : -1) * (0.04 + 0.12 * Math.abs(ruido())) * rz;
                double nz = hiss * rz * 0.012 + crk; crk *= 0.72;
                b[j] = (float) (th((l + nz) * 1.3) / 1.3); b[j + 1] = (float) (th((r + nz) * 1.3) / 1.3);
            }
        }
    }

    // ---------------------------------------------------------------------------------------- dinámica
    static final class Eq extends Efecto {
        final NovaAudioEngine.Biquad lo = new NovaAudioEngine.Biquad(), mi = new NovaAudioEngine.Biquad(), hi = new NovaAudioEngine.Biquad();
        Eq(Tipo t, double b, double g) { super(t, b, g); }
        @Override void listo() {
            lo.set(NovaAudioEngine.Biquad.LOWSHELF, 100, 0.707, p[0], SR);
            mi.set(NovaAudioEngine.Biquad.PEAKING, p[2], 0.9, p[1], SR);
            hi.set(NovaAudioEngine.Biquad.HIGHSHELF, 8000, 0.707, p[3], SR);
        }
        @Override void limpia() { lo.reset(); mi.reset(); hi.reset(); }
        @Override void proc(float[] b, int off, int n, long t0) {
            for (int i = 0; i < n; i++) {
                int j = 2 * (off + i);
                b[j] = hi.l(mi.l(lo.l(b[j]))); b[j + 1] = hi.r(mi.r(lo.r(b[j + 1])));
            }
        }
    }

    static final class Compresor extends Efecto {
        double env, g0 = -1, atk, rel, mk = 1;
        Compresor(Tipo t, double b, double g) { super(t, b, g); }
        @Override void listo() { atk = Math.exp(-1 / (p[2] * SR / 1000.0)); rel = Math.exp(-1 / (p[3] * SR / 1000.0)); mk = db(p[4]); }
        @Override void limpia() { env = 0; g0 = -1; }
        /** Lo que baja (multiplicador, con la ganancia) para un nivel e. */
        private double gan(double e) {
            final double T = p[0], R = p[1], W = 6, x = 20 * Math.log10(e + 1e-9);
            double yv;
            if (2 * (x - T) < -W) yv = x;
            else if (2 * Math.abs(x - T) <= W) { double u = x - T + W / 2; yv = x + (1 / R - 1) * u * u / (2 * W); }
            else yv = T + (x - T) / R;
            return db(yv - x) * mk;
        }
        @Override void proc(float[] b, int off, int n, long t0) {
            // (el nivel se sigue muestra a muestra; la ganancia se calcula cada 8 y va en línea recta entre medias)
            if (g0 < 0) g0 = gan(env);
            for (int i = 0; i < n; i += 8) {
                int k = Math.min(8, n - i);
                for (int q = 0; q < k; q++) {
                    int j = 2 * (off + i + q);
                    double lv = Math.max(Math.abs(b[j]), Math.abs(b[j + 1]));
                    env = lv > env ? atk * env + (1 - atk) * lv : rel * env + (1 - rel) * lv;
                }
                double g1 = gan(env);
                for (int q = 0; q < k; q++) {
                    int j = 2 * (off + i + q);
                    double g = g0 + (g1 - g0) * (q + 1) / k;
                    b[j] = (float) (b[j] * g); b[j + 1] = (float) (b[j + 1] * g);
                }
                g0 = g1;
            }
        }
    }

    /** Limitador sin retraso (así no descuadra la canción frente a las otras): baja al instante y vuelve en 60 ms. */
    static final class Limitador extends Efecto {
        double g = 1; final double rel = 1 - Math.exp(-1 / (0.06 * SR));
        Limitador(Tipo t, double b, double gg) { super(t, b, gg); }
        @Override void limpia() { g = 1; }
        @Override void proc(float[] b, int off, int n, long t0) {
            final double thr = db(p[0]), in = db(p[1]);
            for (int i = 0; i < n; i++) {
                int j = 2 * (off + i);
                double l = b[j] * in, r = b[j + 1] * in, pk = Math.max(Math.abs(l), Math.abs(r));
                double want = pk > thr ? thr / pk : 1;
                if (want < g) g = want; else g += (want - g) * rel;
                l *= g; r *= g;
                b[j] = (float) (l > thr ? thr : l < -thr ? -thr : l); b[j + 1] = (float) (r > thr ? thr : r < -thr ? -thr : r);
            }
        }
    }

    // ---------------------------------------------------------------------------------------- creativos
    private static final int[] PATRON = { 0xFFFF, 0xAAAA, 0xEEEE, 0x9292, 0xDADA, 0xBBAE, 0xFF00, 0x8888 };
    static final class Slicer extends Efecto {
        double gs = 1;
        Slicer(Tipo t, double b, double g) { super(t, b, g); }
        @Override void limpia() { gs = 1; }
        @Override void proc(float[] b, int off, int n, long t0) {
            final int pat = PATRON[Math.max(0, Math.min(7, Math.round(p[1])))];
            final double dv = p[0], fondo = p[2], sm = 1 - Math.exp(-1 / (0.0015 * SR));
            for (int i = 0; i < n; i++) {
                int j = 2 * (off + i);
                double st = golpe(t0 + i) / dv, k = Math.floor(st), u = st - k;
                int step = (int) (((long) k % 16 + 16) % 16);
                boolean onS = ((pat >> (15 - step)) & 1) == 1 && u < 0.7;
                double want = onS ? 1 : 1 - fondo;
                gs += (want - gs) * sm;
                b[j] = (float) (b[j] * gs); b[j + 1] = (float) (b[j + 1] * gs);
            }
        }
    }

    /** Puerta rítmica: el volumen cae con cada golpe y vuelve (como el «bombeo» de la música electrónica). */
    static final class Puerta extends Efecto {
        double gs = 1;
        Puerta(Tipo t, double b, double g) { super(t, b, g); }
        @Override void limpia() { gs = 1; }
        @Override void proc(float[] b, int off, int n, long t0) {
            final double dv = p[0], fondo = p[1], fm = p[2], sm = 1 - Math.exp(-1 / (0.0025 * SR));
            for (int i = 0; i < n; i++) {
                int j = 2 * (off + i);
                double st = golpe(t0 + i) / dv, u = st - Math.floor(st);
                double suave = Math.pow(Math.min(1, u / 0.85), 0.7), cuad = u < 0.5 ? 0 : 1;
                double want = 1 - fondo * (1 - (suave + (cuad - suave) * fm));
                gs += (want - gs) * sm;
                b[j] = (float) (b[j] * gs); b[j + 1] = (float) (b[j + 1] * gs);
            }
        }
    }

    /** Frenazo de cinta o de vinilo: se lee cada vez más despacio (y más grave) hasta pararse. */
    static final class Frenazo extends Efecto {
        final boolean vinilo; float[] bl, br; int mask; long w; boolean para; double rp, el, fade = 1;
        Frenazo(Tipo t, double b, double g, boolean vinilo) { super(t, b, g); this.vinilo = vinilo; }
        @Override void limpia() { para = false; fade = 1; }
        private void sitio() {
            int need = Integer.highestOneBit(frames(tipo.p[1].max) + 4096) << 1;
            if (bl == null || bl.length < need) { bl = new float[need]; br = new float[need]; mask = need - 1; }
        }
        @Override void proc(float[] b, int off, int n, long t0) {
            boolean act = p[0] >= 0.5f;
            if (!act && !para && fade >= 1) return;
            sitio();
            final double D = Math.max(64, p[1] * beat * SR);
            for (int i = 0; i < n; i++) {
                int j = 2 * (off + i);
                bl[(int) (w & mask)] = b[j]; br[(int) (w & mask)] = b[j + 1];
                if (act && !para) { para = true; rp = w; el = 0; }
                if (!act && para) { para = false; fade = 0; }
                if (para) {
                    double u = el / D; el++;
                    double v = u >= 1 ? 0 : vinilo ? (1 - u) * (1 - u) : 1 - u * u * 0.35 - u * 0.65;
                    if (v < 0) v = 0;
                    double amp = Math.min(1, v * 10);
                    if (rp < w - mask + 2) rp = w - mask + 2;
                    long k = (long) Math.floor(rp); double f = rp - k;
                    float l0 = bl[(int) (k & mask)], l1 = bl[(int) ((k + 1) & mask)], r0 = br[(int) (k & mask)], r1 = br[(int) ((k + 1) & mask)];
                    b[j] = (float) ((l0 + (l1 - l0) * f) * amp); b[j + 1] = (float) ((r0 + (r1 - r0) * f) * amp);
                    rp += v;
                } else if (fade < 1) {
                    b[j] *= (float) fade; b[j + 1] *= (float) fade;
                    fade = Math.min(1, fade + 1 / (0.01 * SR));
                }
                w++;
            }
        }
    }

    // ---------------------------------------------------------------------------------------- 8.2 beta 7 · de mesa de DJ
    /** Una onda triángulo de 0 a 1 (0 al empezar cada vuelta). */
    static double tri(double ph) { ph -= Math.floor(ph); return ph < 0.5 ? 2 * ph : 2 - 2 * ph; }

    /** El filtro de un solo mando de las mesas: a la izquierda paso bajo (hasta 80 Hz), a la derecha paso alto (hasta 8 kHz). */
    static final class FiltroDj extends Efecto {
        final Svf l = new Svf(), r = new Svf(); double c;
        FiltroDj(Tipo t, double b, double g) { super(t, b, g); }
        @Override void listo() {
            c = p[0];
            double a = Math.abs(c), q = 0.707 + p[1] * 5 * Math.min(1, a * 4);
            double f = c < 0 ? 20000 * Math.pow(80 / 20000.0, a) : 20 * Math.pow(8000 / 20.0, a);
            l.set(f, q); r.set(f, q);
        }
        @Override void limpia() { l.limpia(); r.limpia(); }
        @Override void proc(float[] b, int off, int n, long t0) {
            if (Math.abs(c) < 0.01) { l.limpia(); r.limpia(); return; }
            final boolean lp = c < 0;
            for (int i = 0; i < n; i++) {
                int j = 2 * (off + i);
                l.run(b[j]); r.run(b[j + 1]);
                b[j] = (float) (lp ? l.lp : l.hp); b[j + 1] = (float) (lp ? r.lp : r.hp);
            }
        }
    }

    /** Flanger: un retraso de 0,3 a 7 ms que sube y baja al ritmo (en triángulo; el lado derecho, un cuarto de vuelta después), realimentado. */
    static final class Flanger extends Efecto {
        final Linea a = new Linea(1024);
        Flanger(Tipo t, double b, double g) { super(t, b, g); }
        @Override void limpia() { a.limpia(); }
        @Override void proc(float[] b, int off, int n, long t0) {
            final double cada = p[0], fondo = p[1], fb = p[2], norm = 1 - 0.45 * Math.abs(fb), ms = SR / 1000.0;
            for (int i = 0; i < n; i++) {
                int j = 2 * (off + i);
                double ph = golpe(t0 + i) / cada;
                double dL = (0.3 + 6.7 * fondo * tri(ph)) * ms, dR = (0.3 + 6.7 * fondo * tri(ph + 0.25)) * ms;
                double yL = a.L(dL), yR = a.R(dR), xL = b[j], xR = b[j + 1];
                a.put((float) (xL + fb * yL), (float) (xR + fb * yR));
                b[j] = (float) (0.5 * (xL + yL) * norm); b[j + 1] = (float) (0.5 * (xR + yR) * norm);
            }
        }
    }

    /** Phaser: 6 pasatodos que barren de 180 Hz hacia arriba al ritmo (el lado derecho, un cuarto de vuelta después), realimentado. */
    static final class Phaser extends Efecto {
        final double[] xl = new double[6], yl = new double[6], xr = new double[6], yr = new double[6]; double fbl, fbr;
        Phaser(Tipo t, double b, double g) { super(t, b, g); }
        @Override void limpia() { Arrays.fill(xl, 0); Arrays.fill(yl, 0); Arrays.fill(xr, 0); Arrays.fill(yr, 0); fbl = fbr = 0; }
        private static double coef(double f) { double k = Math.tan(Math.PI * Math.min(f, SR * 0.45) / SR); return (k - 1) / (k + 1); }
        private static double cadena(double x, double a, double[] xs, double[] ys) {
            for (int s = 0; s < 6; s++) { double y = a * x + xs[s] - a * ys[s]; xs[s] = x; ys[s] = y; x = y; }
            return x;
        }
        @Override void proc(float[] b, int off, int n, long t0) {
            final double ph = golpe(t0) / p[0], top = Math.log(1 + p[1] * 25);
            final double aL = coef(180 * Math.exp(top * tri(ph))), aR = coef(180 * Math.exp(top * tri(ph + 0.25))), fb = p[2];
            for (int i = 0; i < n; i++) {
                int j = 2 * (off + i);
                double xL = b[j], xR = b[j + 1];
                double yL = cadena(xL + fb * fbl, aL, xl, yl), yR = cadena(xR + fb * fbr, aR, xr, yr);
                fbl = yL; fbr = yR;
                b[j] = (float) (0.5 * (xL + yL)); b[j + 1] = (float) (0.5 * (xR + yR));
            }
        }
    }

    /**
     * Cambia el tono sin cambiar el ritmo: dos lecturas de una línea que corren a otra velocidad (ratio: 2, una octava arriba)
     * y se cruzan en una ventana de 60 ms, con el volumen de las dos siempre igual. Retrasa unos 30 ms.
     */
    static final class Desplaza {
        final Linea a = new Linea(4096); double ph; static final double W = 0.06 * SR;
        void limpia() { a.limpia(); ph = 0; }
        void run(double inL, double inR, double ratio, double[] out) {
            a.put((float) inL, (float) inR);
            ph += (1 - ratio) / W; ph -= Math.floor(ph);
            double p2 = ph + 0.5; p2 -= Math.floor(p2);
            double d1 = 2 + ph * W, d2 = 2 + p2 * W, g1 = Math.sin(Math.PI * ph), g2 = Math.sin(Math.PI * p2);
            out[0] = g1 * a.L(d1) + g2 * a.L(d2); out[1] = g1 * a.R(d1) + g2 * a.R(d2);
        }
    }

    /** Tono: sube o baja hasta una octava sin cambiar el ritmo (cerca de 0, se queda con el original). */
    static final class TonoFx extends Efecto {
        final Desplaza d = new Desplaza(); final double[] o = new double[2]; double r = 1, w;
        TonoFx(Tipo t, double b, double g) { super(t, b, g); }
        @Override void listo() { r = Math.pow(2, p[0] / 12.0); w = Math.min(1, Math.abs(p[0]) / 0.5); }
        @Override void limpia() { d.limpia(); }
        @Override void proc(float[] b, int off, int n, long t0) {
            for (int i = 0; i < n; i++) {
                int j = 2 * (off + i);
                double xL = b[j], xR = b[j + 1];
                d.run(xL, xR, r, o);
                if (w <= 0) continue;
                b[j] = (float) (xL + (o[0] - xL) * w); b[j + 1] = (float) (xR + (o[1] - xR) * w);
            }
        }
    }

    /** Espiral: un eco cuyas repeticiones suben (o bajan) de tono cada vez, sin graves ni agudos de más en la vuelta. */
    static final class Espiral extends Efecto {
        final Linea a; final Desplaza d = new Desplaza(); final double[] o = new double[2]; double dl = -1, hl, hr, ll, lr;
        Espiral(Tipo t, double b, double g) { super(t, b, g); a = new Linea(frames(2) + 4096); }
        @Override void limpia() { a.limpia(); d.limpia(); dl = -1; hl = hr = ll = lr = 0; }
        @Override double cola() { double fb = Math.min(0.97, p[1]); return fb <= 0 ? p[0] * beat : Math.min(12, p[0] * beat * Math.log(0.001) / Math.log(fb)); }
        @Override void proc(float[] b, int off, int n, long t0) {
            // (el cambio de tono retrasa media ventana: el retraso se acorta lo mismo, para que cada eco caiga a su tiempo)
            final double want = Math.max(16, p[0] * beat * SR - Desplaza.W / 2), fb = p[1], ratio = Math.pow(2, p[2] / 12.0);
            final double ch = 1 - Math.exp(-2 * Math.PI * 160 / SR), cl = 1 - Math.exp(-2 * Math.PI * 9000 / SR);
            if (dl < 0) dl = want;
            for (int i = 0; i < n; i++) {
                int j = 2 * (off + i);
                dl += (want - dl) * 0.0006;
                // (lo que sale ya va cambiado de tono: así cada repetición, también la primera, sube un poco más)
                d.run(a.L(dl), a.R(dl), ratio, o);
                ll += cl * (o[0] - ll); lr += cl * (o[1] - lr);
                hl += ch * (ll - hl); hr += ch * (lr - hr);
                a.put((float) (b[j] + fb * th((ll - hl) * 1.1) / 1.1), (float) (b[j + 1] + fb * th((lr - hr) * 1.1) / 1.1));
                b[j] = (float) o[0]; b[j + 1] = (float) o[1];
            }
        }
    }

    /** Hélice: un eco que, al congelarlo, deja de escuchar y se queda repitiendo su último trozo sin apagarse. */
    static final class Helice extends Efecto {
        final Linea a; double dl = -1, k;
        Helice(Tipo t, double b, double g) { super(t, b, g); a = new Linea(frames(2) + 2048); }
        @Override void limpia() { a.limpia(); dl = -1; k = 0; }
        @Override double cola() { if (p[2] >= 0.5f) return 30; double fb = Math.min(0.97, p[1]); return fb <= 0 ? p[0] * beat : Math.min(12, p[0] * beat * Math.log(0.001) / Math.log(fb)); }
        @Override void proc(float[] b, int off, int n, long t0) {
            final double want = Math.max(16, p[0] * beat * SR), fb = p[1], kz = p[2] >= 0.5f ? 1 : 0, dk = 1 / (0.012 * SR);
            if (dl < 0) dl = want;
            for (int i = 0; i < n; i++) {
                int j = 2 * (off + i);
                // (congelado, el tiempo no se mueve: si se moviera, el trozo que se repite cambiaría de tono)
                if (k <= 0) dl += (want - dl) * 0.0006;
                k += kz > k ? Math.min(dk, kz - k) : -Math.min(dk, k - kz);
                double oL = a.L(dl), oR = a.R(dl);
                a.put((float) (k * oL + (1 - k) * (b[j] + fb * oL)), (float) (k * oR + (1 - k) * (b[j + 1] + fb * oR)));
                b[j] = (float) oL; b[j + 1] = (float) oR;
            }
        }
    }

    /** Barrido de ruido: ruido blanco (siempre el mismo) por un paso alto resonante, encima del sonido. */
    static final class Ruido extends Efecto {
        final Svf l = new Svf(), r = new Svf(); long z = 0x2545F4914F6CDD1DL; double g;
        Ruido(Tipo t, double b, double g) { super(t, b, g); }
        @Override void listo() { double q = 0.6 + p[1] * 6; l.set(p[0], q); r.set(p[0], q); g = db(p[2]) * 1.7 / (1 + p[1] * 1.5); }
        @Override void limpia() { l.limpia(); r.limpia(); z = 0x2545F4914F6CDD1DL; }
        private double u() { z ^= z << 13; z ^= z >>> 7; z ^= z << 17; return ((z >>> 11) * 0x1.0p-53) * 2 - 1; }
        @Override void proc(float[] b, int off, int n, long t0) {
            for (int i = 0; i < n; i++) {
                int j = 2 * (off + i);
                l.run(u() * g); r.run(u() * g);
                b[j] += (float) l.hp; b[j + 1] += (float) r.hp;
            }
        }
    }

    /** Rebobinado (backspin): al activarse, el disco sale hacia atrás de un manotazo (hasta 3 veces su velocidad) y se va frenando hasta pararse. */
    static final class Rebobina extends Efecto {
        float[] bl, br; int mask; long w; boolean para; double rp, el, fade = 1;
        Rebobina(Tipo t, double b, double g) { super(t, b, g); }
        @Override void limpia() { para = false; fade = 1; }
        private void sitio() {
            int need = Integer.highestOneBit((int) (frames(tipo.p[1].max) * 1.4) + 4096) << 1;
            if (bl == null || bl.length < need) { bl = new float[need]; br = new float[need]; mask = need - 1; }
        }
        @Override void proc(float[] b, int off, int n, long t0) {
            boolean act = p[0] >= 0.5f;
            sitio();
            // (siempre guarda lo que suena: al rebobinar, lee lo de antes)
            if (!act && !para && fade >= 1) { for (int i = 0; i < n; i++) { int j = 2 * (off + i); bl[(int) (w & mask)] = b[j]; br[(int) (w & mask)] = b[j + 1]; w++; } return; }
            final double D = Math.max(64, p[1] * beat * SR);
            for (int i = 0; i < n; i++) {
                int j = 2 * (off + i);
                if (act && !para) { para = true; rp = w - 1; el = 0; }
                if (!act && para) { para = false; fade = 0; }
                // (mientras rebobina no guarda nada: así lo de antes sigue ahí)
                if (!para) { bl[(int) (w & mask)] = b[j]; br[(int) (w & mask)] = b[j + 1]; w++; }
                if (para) {
                    double u = el / D; el++;
                    double v = u >= 1 ? 0 : u < 0.08 ? -3.2 * u / 0.08 : -3.2 * Math.pow((1 - u) / 0.92, 1.6);
                    double amp = u >= 1 ? 0 : Math.min(1, Math.abs(v) * 4 + (u < 0.08 ? 1 : 0));
                    if (rp < w - mask + 2) rp = w - mask + 2;
                    long k = (long) Math.floor(rp); double f = rp - k;
                    float l0 = bl[(int) (k & mask)], l1 = bl[(int) ((k + 1) & mask)], r0 = br[(int) (k & mask)], r1 = br[(int) ((k + 1) & mask)];
                    b[j] = (float) ((l0 + (l1 - l0) * f) * amp); b[j + 1] = (float) ((r0 + (r1 - r0) * f) * amp);
                    rp += v;
                } else if (fade < 1) {
                    b[j] *= (float) fade; b[j + 1] *= (float) fade;
                    fade = Math.min(1, fade + 1 / (0.01 * SR));
                }
            }
        }
    }

    /**
     * Scratch: al activarse, la mano lleva el disco adelante y atrás sobre un trozo de lo que acaba de sonar (una ida y vuelta
     * cada «cada» golpes; a la vuelta, el fader casi cerrado), durante «dura» golpes; luego vuelve el sonido de verdad.
     */
    static final class Scratch extends Efecto {
        float[] bl, br; int mask; long w; boolean para, hecho; double base, el, fade = 1, ga;
        Scratch(Tipo t, double b, double g) { super(t, b, g); }
        @Override void limpia() { para = hecho = false; fade = 1; }
        private void sitio() {
            int need = Integer.highestOneBit(frames(tipo.p[2].max) + 4096) << 1;
            if (bl == null || bl.length < need) { bl = new float[need]; br = new float[need]; mask = need - 1; }
        }
        @Override void proc(float[] b, int off, int n, long t0) {
            boolean act = p[0] >= 0.5f;
            if (!act) hecho = false;
            sitio();
            // (siempre guarda lo que suena: la mano rasca lo de justo antes)
            if (!act && !para && fade >= 1) { for (int i = 0; i < n; i++) { int j = 2 * (off + i); bl[(int) (w & mask)] = b[j]; br[(int) (w & mask)] = b[j + 1]; w++; } return; }
            final double D = Math.max(64, p[1] * beat * SR), C = Math.max(64, p[2] * beat * SR), S = 1.8 * C / Math.PI, kg = 1 / (0.003 * SR);
            for (int i = 0; i < n; i++) {
                int j = 2 * (off + i);
                if (act && !para && !hecho) { para = true; base = w - S - 16; el = 0; ga = 0; }
                if (para && (!act || el >= D)) { para = false; hecho = act; fade = 0; }
                // (mientras rasca no guarda nada: así el trozo sigue ahí)
                if (!para) { bl[(int) (w & mask)] = b[j]; br[(int) (w & mask)] = b[j + 1]; w++; }
                if (para) {
                    double ph = el / C; el++;
                    double pos = base + S * (1 - Math.cos(2 * Math.PI * ph)) / 2;
                    // (a la vuelta, el fader casi cerrado; el volumen cambia en unos 3 ms, sin chasquidos)
                    double fr = ph - Math.floor(ph);
                    ga += ((fr < 0.5 ? 1 : 0.3) - ga) * kg;
                    double amp = ga;
                    if (pos < w - mask + 2) pos = w - mask + 2;
                    long k = (long) Math.floor(pos); double f = pos - k;
                    float l0 = bl[(int) (k & mask)], l1 = bl[(int) ((k + 1) & mask)], r0 = br[(int) (k & mask)], r1 = br[(int) ((k + 1) & mask)];
                    b[j] = (float) ((l0 + (l1 - l0) * f) * amp); b[j + 1] = (float) ((r0 + (r1 - r0) * f) * amp);
                } else if (fade < 1) {
                    b[j] *= (float) fade; b[j + 1] *= (float) fade;
                    fade = Math.min(1, fade + 1 / (0.01 * SR));
                }
            }
        }
    }

    // ======================================================================================== 5 · la revisión
    /**
     * La revisión básica de lo que sale: el volumen como lo miden las plataformas (LUFS, ITU-R BS.1770: filtro K, bloques
     * de 400 ms, con las dos puertas), el pico más alto, cuántas muestras pasaban de 0 dB antes del limitador y cuánto
     * rato tuvo que aplastar más de 6 dB. Guarda la energía de cada 100 ms para medir luego cualquier tramo.
     */
    static final class Medidor {
        final double[] s1, s2;   // los dos filtros del filtro K (b0, b1, b2, a1, a2)
        final double[] zl = new double[4], zr = new double[4], ql = new double[4], qr = new double[4];
        final int sub = SR / 10; int cnt; double acc, preB, postB;
        float[] e = new float[2048]; int ne;
        boolean[] ap = new boolean[2048];   // (en cada trozo de 100 ms: si el limitador aplastó más de 6 dB)
        double pico; long satura; int aplasta;
        Medidor() {
            double K = Math.tan(Math.PI * 1681.974450955533 / SR), Q = 0.7071752369554196, Vh = Math.pow(10, 3.999843853973347 / 20), Vb = Math.pow(Vh, 0.4996667741545416);
            double a0 = 1 + K / Q + K * K;
            s1 = new double[] { (Vh + Vb * K / Q + K * K) / a0, 2 * (K * K - Vh) / a0, (Vh - Vb * K / Q + K * K) / a0, 2 * (K * K - 1) / a0, (1 - K / Q + K * K) / a0 };
            K = Math.tan(Math.PI * 38.13547087602444 / SR); Q = 0.5003270373238773;
            a0 = 1 + K / Q + K * K;
            s2 = new double[] { 1, -2, 1, 2 * (K * K - 1) / a0, (1 - K / Q + K * K) / a0 };
        }
        private static double bq(double[] c, double[] z, double x) {
            double y = c[0] * x + c[1] * z[0] + c[2] * z[1] - c[3] * z[2] - c[4] * z[3];
            z[1] = z[0]; z[0] = x; z[3] = z[2]; z[2] = y;
            return y;
        }
        /** Antes del limitador. */
        void antes(double l, double r) { double a = Math.max(Math.abs(l), Math.abs(r)); if (a > 1.0) satura++; if (a > preB) preB = a; }
        /** Lo que sale. */
        void sale(double l, double r) {
            double kl = bq(s2, ql, bq(s1, zl, l)), kr = bq(s2, qr, bq(s1, zr, r));
            acc += kl * kl + kr * kr;
            double a = Math.max(Math.abs(l), Math.abs(r));
            if (a > pico) pico = a;
            if (a > postB) postB = a;
            if (++cnt == sub) {
                if (ne == e.length) { e = Arrays.copyOf(e, ne * 2); ap = Arrays.copyOf(ap, ne * 2); }
                boolean a2 = preB > 1e-4 && postB > 1e-6 && preB / postB > 2;
                ap[ne] = a2; e[ne++] = (float) (acc / sub);
                if (a2) aplasta++;
                acc = 0; cnt = 0; preB = postB = 0;
            }
        }
        /** El volumen integrado (LUFS) de los trozos de 100 ms [a, b); -70 si es silencio. */
        double lufs(int a, int b) {
            a = Math.max(0, a); b = Math.min(ne, b);
            int nb = b - a - 3;
            if (nb <= 0) return -70;
            double[] z = new double[nb];
            for (int j = 0; j < nb; j++) z[j] = (e[a + j] + e[a + j + 1] + e[a + j + 2] + e[a + j + 3]) / 4.0;
            double s = 0; int k = 0;
            for (double v : z) if (-0.691 + 10 * Math.log10(v + 1e-20) > -70) { s += v; k++; }
            if (k == 0) return -70;
            double rel = -0.691 + 10 * Math.log10(s / k) - 10;
            s = 0; k = 0;
            for (double v : z) { double lj = -0.691 + 10 * Math.log10(v + 1e-20); if (lj > -70 && lj > rel) { s += v; k++; } }
            return k == 0 ? -70 : -0.691 + 10 * Math.log10(s / k);
        }
        double lufs() { return lufs(0, ne); }
        /** La parte (0 a 1) de los trozos [a, b) en que el limitador aplastó más de 6 dB. */
        double aplastado(int a, int b) { a = Math.max(0, a); b = Math.min(ne, b); if (b <= a) return 0; int k = 0; for (int i = a; i < b; i++) if (ap[i]) k++; return k / (double) (b - a); }
        /** El trozo de 100 ms donde cae el segundo s. */
        int at(double s) { return (int) Math.floor(s * 10); }
        double picoDb() { return 20 * Math.log10(pico + 1e-12); }
    }
}
