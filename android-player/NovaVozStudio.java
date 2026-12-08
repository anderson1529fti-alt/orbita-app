package __PACKAGE__;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * NOVA Voice Studio · fase A: cómo dice Nova las cosas y cómo suena su voz.
 *
 *  1) La dirección: cada frase se parte en trozos y cada trozo lleva su velocidad, su tono, su volumen y su pausa.
 *     Pausas donde las haría una locutora (más largas al acabar una frase), los nombres de las canciones un poco más
 *     despacio, más fuertes y algo más agudos, el relleno («y ahora», «sigue») un poco más rápido, las preguntas que
 *     suben y los finales que caen. También entiende marcas escritas: [pausa], [pausa corta], *énfasis* y «nombres».
 *  2) La pronunciación: las palabras en inglés más comunes en la música, escritas como suenan, para que las diga
 *     bien la misma voz en español («DJ» → «Diyéi», «Remix» → «Rímix», «love» → «lov»…).
 *  3) El montaje: los trozos dichos, con su tono (cambiado sin cambiar lo que duran), su volumen, fundidos cortos y
 *     las pausas entre ellos.
 *  4) La cadena de estudio, con los ajustes de cada estilo: limpieza (graves que sobran), ecualizador, compresor,
 *     saturación, de-esser (las «s» que pitan), exciter (brillo), eco o sala y un limitador para que nunca distorsione.
 *     Signature, además, se dobla en armonía con dos voces más y un poco de vocoder.
 *
 * No usa nada de Android: se prueba en el ordenador (pruebas/mezcla/vozestudio.sh).
 */
final class NovaVozStudio {
    static final int SR = NovaFx.SR;
    private NovaVozStudio() { }

    // ======================================================================================== 1 · los estilos
    /** Un estilo de voz: cómo habla (velocidad, tono, pausas) y su cadena de estudio. */
    static final class Estilo {
        final String id, nombre, cuando;
        double vel = 1, semis = 0, pausas = 1;
        double hp = 80, fGraves = 180, graves = 0, fMedios = 3000, medios = 0, fAgudos = 9000, agudos = 0;
        double deEss = 6;                                  // lo que pueden bajar las «s», como mucho (dB)
        double umbral = -18, ratio = 2, ataque = 10, relaj = 150;
        double satura = 0, saturaMix = 0; boolean valvula;   // empuje (dB) y mezcla
        double exciter = 0;                               // brillo añadido (0 a 1)
        String sala = ""; double salaTam, salaOscuro = 0.5, salaMix;   // «placa» o «reverb_sala», y lo que se le manda
        double eco = 0, ecoGolpes = 0.75, ecoRealim = 0.3;  // eco al compás (mezcla)
        double armonia = 0, vocoder = 0;                  // Signature
        double nivel = -18;                               // lo fuerte que queda (dB RMS de la voz, sin las pausas)
        double ruido = 1, ritmo = 1;                      // fase C · la expresividad de la voz Piper (× noise_scale y × noise_w)
        Estilo(String id, String nombre, String cuando) { this.id = id; this.nombre = nombre; this.cuando = cuando; }
        boolean natural() { return id.equals("natural"); }
        /** 8.2 beta 1 · Una copia (para cambiarle algo sin tocar el estilo, como la voz seca del «Diyéi» del remix). */
        Estilo copia() {
            Estilo c = new Estilo(id, nombre, cuando);
            c.vel = vel; c.semis = semis; c.pausas = pausas;
            c.hp = hp; c.fGraves = fGraves; c.graves = graves; c.fMedios = fMedios; c.medios = medios; c.fAgudos = fAgudos; c.agudos = agudos;
            c.deEss = deEss; c.umbral = umbral; c.ratio = ratio; c.ataque = ataque; c.relaj = relaj;
            c.satura = satura; c.saturaMix = saturaMix; c.valvula = valvula; c.exciter = exciter;
            c.sala = sala; c.salaTam = salaTam; c.salaOscuro = salaOscuro; c.salaMix = salaMix;
            c.eco = eco; c.ecoGolpes = ecoGolpes; c.ecoRealim = ecoRealim; c.armonia = armonia; c.vocoder = vocoder;
            c.nivel = nivel; c.ruido = ruido; c.ritmo = ritmo;
            return c;
        }
    }

    static final Estilo NATURAL = new Estilo("natural", "Sin efectos", "La voz tal cual, sin cadena");
    static final Estilo RADIO = new Estilo("radio", "Radio", "Cálida, para presentar de día");
    static final Estilo DJ = new Estilo("dj", "DJ", "Enérgica, para los remix y las fiestas");
    static final Estilo CINE = new Estilo("cine", "Cinematic", "Profunda, para las intros y la noche");
    static final Estilo STUDIO = new Estilo("studio", "Studio", "Cercana, para el chat y las respuestas");
    static final Estilo FIRMA = new Estilo("firma", "Signature", "Sintética, su firma: «NOVA»");
    static {
        Estilo e = RADIO;
        e.semis = -1; e.hp = 80; e.fGraves = 200; e.graves = 3; e.fMedios = 3000; e.medios = 2; e.agudos = 1.5;
        e.umbral = -21; e.ratio = 3; e.ataque = 8; e.relaj = 120; e.satura = 4; e.saturaMix = 0.35; e.valvula = true;
        e.sala = "placa"; e.salaTam = 0; e.salaOscuro = 0.55; e.salaMix = 0.07;
        e.ruido = 1.05; e.ritmo = 1.1;
        e = DJ;
        e.vel = 1.08; e.pausas = 0.8; e.hp = 110; e.fGraves = 220; e.graves = 1; e.fMedios = 2900; e.medios = 4.5; e.fAgudos = 8000; e.agudos = 2.5;
        e.deEss = 7; e.umbral = -25; e.ratio = 5; e.ataque = 3; e.relaj = 90; e.satura = 9; e.saturaMix = 0.55; e.exciter = 0.3;
        e.eco = 0.13; e.ecoGolpes = 0.75; e.ecoRealim = 0.3; e.sala = "placa"; e.salaTam = 0.15; e.salaMix = 0.05; e.nivel = -16.5;
        e.ruido = 1.2; e.ritmo = 1.3;
        e = CINE;
        e.vel = 0.9; e.semis = -3; e.pausas = 1.5; e.hp = 60; e.fGraves = 150; e.graves = 4; e.fMedios = 2500; e.medios = 1; e.agudos = -1;
        e.deEss = 5; e.umbral = -20; e.ratio = 3; e.ataque = 12; e.relaj = 180; e.satura = 5; e.saturaMix = 0.3; e.valvula = true;
        e.sala = "reverb_sala"; e.salaTam = 0.3; e.salaOscuro = 0.6; e.salaMix = 0.2; e.nivel = -18.5;
        e.ruido = 0.82; e.ritmo = 0.8;
        e = STUDIO;
        e.hp = 75; e.fGraves = 180; e.graves = 1; e.fMedios = 3500; e.medios = 1.5; e.fAgudos = 10000; e.agudos = 1;
        e.umbral = -18; e.ratio = 2; e.ataque = 10; e.relaj = 150;
        e = FIRMA;
        e.pausas = 1.1; e.hp = 90; e.fGraves = 200; e.graves = 2; e.fMedios = 3000; e.medios = 3; e.agudos = 2;
        e.umbral = -22; e.ratio = 4; e.ataque = 6; e.relaj = 120; e.satura = 5; e.saturaMix = 0.35; e.exciter = 0.3;
        e.armonia = 0.55; e.vocoder = 0.4; e.sala = "placa"; e.salaTam = 0.3; e.salaMix = 0.11;
        e.ruido = 0.75; e.ritmo = 0.75;
    }
    static final Estilo[] ESTILOS = { RADIO, DJ, CINE, STUDIO, FIRMA };

    static Estilo estilo(String id) {
        if (id == null) return STUDIO;
        for (Estilo e : ESTILOS) if (e.id.equals(id)) return e;
        return id.equals("natural") ? NATURAL : STUDIO;
    }

    /**
     * «Automático»: el estilo que elige Nova según lo que va a decir. kind: «remix», «firma», «chat» (respuestas), «noche»,
     * o una presentación («siguiente», «favorita», «saludo», «ruleta»…). hora: 0 a 23. persona: la de Ajustes › Tu DJ.
     */
    static String auto(String kind, int hora, String persona) {
        String k = kind == null ? "" : kind;
        if (k.equals("remix")) return "dj";
        if (k.equals("firma")) return "firma";
        if (k.equals("chat") || k.equals("test") || k.equals("respuesta") || k.equals("aviso")) return "studio";
        if (k.equals("noche")) return "cine";
        boolean deNoche = hora >= 22 || hora < 7;
        if ("energica".equals(persona)) return deNoche ? "radio" : "dj";
        if ("tranquila".equals(persona) || deNoche) return "cine";
        return "radio";
    }

    // ======================================================================================== 2 · la dirección
    /** Un trozo de la frase: lo que se dice y cómo. */
    static final class Trozo {
        String texto;                  // lo que se dice (con su puntuación, para que la voz entone bien)
        double vel = 1, semis = 0, db = 0;
        int pausaMs;                   // silencio después
        boolean enfasis, relleno, pregunta, exclama, finalFrase;
        Trozo(String t) { texto = t; }
        String desc() {
            return String.format(Locale.US, "%s%s|%.2f|%.2f|%.1f|%d", enfasis ? "*" : "", texto, vel, semis, db, pausaMs);
        }
    }

    /** Las pausas (ms) según lo que acaba el trozo. */
    static int pausaDe(char p) {
        switch (p) {
            case '.': return 420;
            case '!': return 380;
            case '?': return 440;
            case '…': return 620;
            case ':': return 260;
            case ';': return 300;
            case ',': return 170;
            case '—': case '–': return 220;
            default: return 0;
        }
    }
    static final int PAUSA_ANTES_NOMBRE = 150, PAUSA_TRAS_NOMBRE = 90;
    private static final Pattern RELLENO = Pattern.compile("^(y ahora|ahora|ahora suena|ahora sigue|sigue|seguimos|y seguimos|y después|después|a continuación|con ustedes|"
        + "turno de|y ahora suena|sigue la fiesta con|te dejo con|te pongo|vamos con|vamos allá|ojo a esta|atención|y ahora,? con|empezamos con|seguimos con)$");
    private static final Pattern MARCA = Pattern.compile("\\[(pausa(?: corta| larga)?)\\]", Pattern.CASE_INSENSITIVE);
    private static boolean letras(String s) { for (int i = 0; i < s.length(); i++) if (Character.isLetterOrDigit(s.charAt(i))) return true; return false; }
    private static int nLetras(String s) { int n = 0; for (int i = 0; i < s.length(); i++) if (Character.isLetterOrDigit(s.charAt(i))) n++; return n; }
    private static boolean esPunto(char c) { return ",;:.!?…—–".indexOf(c) >= 0; }
    private static boolean finDeFrase(char c) { return ".!?…".indexOf(c) >= 0; }

    /** Lo que se enseña escrito: la frase sin las marcas de dirección. */
    static String limpio(String text) {
        String t = MARCA.matcher(text == null ? "" : text).replaceAll(" ");
        t = t.replace("*", "");
        return t.replaceAll("\\s+", " ").replaceAll(" ([,.;:!?…])", "$1").trim();
    }

    /** Un pedazo del texto: o un trozo con su texto, o una pausa escrita. */
    private static final class Seg { String t; boolean enf; int pausa; Seg(String t, boolean enf, int pausa) { this.t = t; this.enf = enf; this.pausa = pausa; } }

    /**
     * La dirección de una frase: sus trozos, cada uno con su velocidad, tono, volumen y pausa. nombres: palabras que son
     * nombres de canciones o de artistas (se dicen como los de «…»).
     */
    static List<Trozo> dirige(String text, List<String> nombres) {
        String t0 = text == null ? "" : text.replace('\n', ' ').replaceAll("\\s+", " ").trim();
        if (nombres != null) for (String nm : nombres) t0 = marcaNombre(t0, nm);
        // 1 · las marcas: «nombres», “nombres”, *énfasis* y [pausa]
        List<Seg> segs = new ArrayList<>();
        StringBuilder sb = new StringBuilder();
        boolean enf = false; char cierra = 0;
        for (int i = 0; i < t0.length(); i++) {
            char c = t0.charAt(i);
            if (c == '[') {
                int j = t0.indexOf(']', i);
                if (j > i) {
                    String m = t0.substring(i + 1, j).toLowerCase(Locale.ROOT).trim();
                    if (m.startsWith("pausa")) {
                        if (sb.length() > 0) { segs.add(new Seg(sb.toString(), enf, 0)); sb.setLength(0); }
                        segs.add(new Seg(null, false, m.contains("corta") ? 240 : m.contains("larga") ? 900 : 520));
                        i = j; continue;
                    }
                }
            }
            if (!enf && (c == '«' || c == '“' || c == '*' || (c == '"' && t0.indexOf('"', i + 1) > i))) {
                if (sb.length() > 0) segs.add(new Seg(sb.toString(), false, 0));
                sb.setLength(0); enf = true; cierra = c == '«' ? '»' : c == '“' ? '”' : c; continue;
            }
            if (enf && c == cierra) {
                if (sb.length() > 0) segs.add(new Seg(sb.toString(), true, 0));
                sb.setLength(0); enf = false; continue;
            }
            sb.append(c);
        }
        if (sb.length() > 0) segs.add(new Seg(sb.toString(), enf, 0));
        // 2 · los trozos: lo que no es un nombre se parte en su puntuación
        List<Trozo> out = new ArrayList<>();
        for (Seg s : segs) {
            if (s.t == null) { if (!out.isEmpty()) out.get(out.size() - 1).pausaMs = Math.max(out.get(out.size() - 1).pausaMs, s.pausa); continue; }
            if (s.enf) {
                String x = s.t.trim();
                if (!letras(x)) continue;
                Trozo tr = new Trozo(x); tr.enfasis = true; out.add(tr);
                continue;
            }
            StringBuilder cur = new StringBuilder();
            String x = s.t;
            for (int i = 0; i < x.length(); i++) {
                char c = x.charAt(i);
                cur.append(c);
                boolean corte = esPunto(c) && (i + 1 >= x.length() || x.charAt(i + 1) == ' ' || esPunto(x.charAt(i + 1)) == false && !Character.isDigit(x.charAt(i + 1)));
                // («1.500», «3,5», «3:45»: dentro de un número no se corta)
                if (esPunto(c) && i > 0 && i + 1 < x.length() && Character.isDigit(x.charAt(i - 1)) && Character.isDigit(x.charAt(i + 1))) corte = false;
                if (corte) {
                    // (los puntos seguidos, «...» o «?!», van juntos)
                    while (i + 1 < x.length() && esPunto(x.charAt(i + 1))) { cur.append(x.charAt(++i)); }
                    pon(out, cur.toString());
                    cur.setLength(0);
                }
            }
            if (cur.length() > 0) pon(out, cur.toString());
        }
        // 3 · cómo se dice cada uno
        for (int i = 0; i < out.size(); i++) {
            Trozo tr = out.get(i);
            char p = ult(tr.texto);
            int pz = pausaDe(p == '.' && tr.texto.endsWith("...") ? '…' : p);
            tr.pausaMs = Math.max(tr.pausaMs, pz);
            if (tr.enfasis) { tr.vel *= 0.92; tr.db += 1.5; tr.semis += 0.5; if (tr.pausaMs == 0) tr.pausaMs = PAUSA_TRAS_NOMBRE; }
            else {
                String bare = tr.texto.toLowerCase(Locale.ROOT).replaceAll("[¡!¿?.,;:…«»\"“”—–]", "").trim();
                if (RELLENO.matcher(bare).matches()) { tr.relleno = true; tr.vel *= 1.08; tr.db -= 0.5; }
            }
            if (i + 1 < out.size() && out.get(i + 1).enfasis && !tr.enfasis && tr.pausaMs < PAUSA_ANTES_NOMBRE) tr.pausaMs = PAUSA_ANTES_NOMBRE;
        }
        // las frases: preguntas que suben, exclamaciones con más fuerza y finales que caen
        int a = 0;
        for (int i = 0; i < out.size(); i++) {
            char p = ult(out.get(i).texto);
            boolean fin = finDeFrase(p) || i == out.size() - 1;
            if (!fin) continue;
            boolean preg = p == '?' || out.get(a).texto.startsWith("¿");
            boolean excl = p == '!' || out.get(a).texto.startsWith("¡");
            for (int k = a; k <= i; k++) { Trozo tr = out.get(k); tr.pregunta = preg; tr.exclama = excl; if (excl) { tr.db += 1; tr.vel *= 1.03; } }
            Trozo last = out.get(i);
            last.finalFrase = true;
            if (preg) last.semis += 0.8;
            else if (!excl) { last.semis -= 0.3; last.vel *= 0.97; }
            a = i + 1;
        }
        // 4 · lo que la voz lee: cada trozo que sigue en la misma frase acaba en coma (así no lo entona como un final)
        for (int i = 0; i < out.size(); i++) {
            Trozo tr = out.get(i);
            if (i + 1 < out.size() && !esPunto(ult(tr.texto))) tr.texto = tr.texto + ",";
            if (i == out.size() - 1 && !esPunto(ult(tr.texto))) tr.texto = tr.texto + ".";
        }
        if (!out.isEmpty()) out.get(out.size() - 1).pausaMs = 0;
        // (los trozos muy cortos van con el siguiente: «Sí, claro.»)
        for (int i = 0; i + 1 < out.size(); i++) {
            Trozo tr = out.get(i), nx = out.get(i + 1);
            // (y «de», «con», «y»… delante de un nombre van con el nombre: «de Los Rayos»)
            if (!tr.enfasis && nLetras(tr.texto) < 4 && !finDeFrase(ult(tr.texto))) {
                String tt = nx.enfasis ? tr.texto.replaceAll("[,;:]$", "") : tr.texto;
                nx.texto = tt + " " + nx.texto; nx.relleno = false; out.remove(i); i--;
            }
        }
        // (como mucho 14: lo que pase se junta por frases)
        while (out.size() > 14) {
            int best = -1;
            for (int i = 0; i + 1 < out.size(); i++) if (!out.get(i).enfasis && !out.get(i + 1).enfasis && !finDeFrase(ult(out.get(i).texto))) { best = i; break; }
            if (best < 0) best = out.size() - 2;
            Trozo tr = out.get(best), nx = out.get(best + 1);
            nx.texto = tr.texto + " " + nx.texto; nx.enfasis = nx.enfasis || tr.enfasis; out.remove(best);
        }
        return out;
    }
    private static void pon(List<Trozo> out, String s) {
        String x = s.trim();
        if (x.isEmpty()) return;
        if (!letras(x)) {
            // (solo puntuación: va con el trozo de antes)
            if (!out.isEmpty()) { Trozo tr = out.get(out.size() - 1); if (!esPunto(ult(tr.texto))) tr.texto = tr.texto + x.charAt(x.length() - 1); }
            return;
        }
        out.add(new Trozo(x));
    }
    private static char ult(String s) { String t = s.trim(); return t.isEmpty() ? 0 : t.charAt(t.length() - 1); }

    /** Marca como nombre (entre «») un título o un artista que sale en la frase (sin distinguir mayúsculas). */
    static String marcaNombre(String text, String nombre) {
        if (nombre == null) return text;
        String n = nombre.trim();
        if (n.length() < 2 || text.contains("«" + n + "»")) return text;
        int i = text.toLowerCase(Locale.ROOT).indexOf(n.toLowerCase(Locale.ROOT));
        if (i < 0) return text;
        // (palabras enteras, y no si ya está dentro de unas comillas)
        boolean izq = i == 0 || !Character.isLetterOrDigit(text.charAt(i - 1));
        boolean der = i + n.length() >= text.length() || !Character.isLetterOrDigit(text.charAt(i + n.length()));
        if (!izq || !der) return text;
        int ab = text.lastIndexOf('«', i), ce = text.lastIndexOf('»', i);
        if (ab > ce) return text;
        return text.substring(0, i) + "«" + text.substring(i, i + n.length()) + "»" + text.substring(i + n.length());
    }

    // ======================================================================================== 3 · la pronunciación
    /** Palabras en inglés (las que no son también palabras en español) → cómo suenan, para la voz en español. */
    static final Map<String, String> INGLES = new HashMap<>();
    static {
        String[] w = {
            "dj", "Diyéi", "djs", "diyéis", "remix", "rímix", "remixes", "rímixes", "remixed", "rimíxt", "feat", "con", "ft", "con", "featuring", "fíchurin", "by", "bai",
            "the", "de", "love", "lov", "you", "yu", "your", "yor", "baby", "béibi", "night", "náit", "tonight", "tunáit", "light", "láit", "lights", "láits",
            "high", "jái", "sky", "skái", "fly", "flái", "my", "mái", "heart", "jart", "girl", "guerl", "girls", "guerls", "boy", "bói", "boys", "bóis",
            "dance", "dans", "feel", "fil", "feeling", "fílin", "life", "láif", "live", "láif", "time", "táim", "world", "uórld", "dream", "drim", "dreams", "drims",
            "summer", "sámer", "party", "párti", "happy", "jápi", "forever", "foréver", "together", "tuguéder", "right", "ráit", "fire", "fáier", "stay", "stéi",
            "away", "euéi", "home", "jóum", "sweet", "suít", "street", "strit", "money", "máni", "crazy", "créisi", "lady", "léidi", "kiss", "kis", "eyes", "áis",
            "smile", "smáil", "beautiful", "biútiful", "midnight", "mídnait", "sunshine", "sánshain", "sunset", "sánset", "blue", "blu", "down", "dáun",
            "town", "táun", "rain", "réin", "shine", "sháin", "wild", "uáild", "young", "yang", "free", "fri", "gold", "góuld", "golden", "góulden",
            "yeah", "ié", "hey", "jéi", "house", "jáus", "techno", "tecno", "hip", "jip", "hop", "jop", "ambient", "ámbient", "edm", "i di em", "mc", "em si",
            "ok", "okéi", "okay", "okéi", "wow", "uáu", "show", "shóu", "hit", "jit", "hits", "jits", "new", "niú", "song", "song", "music", "miúsic", "sound", "sáund",
            "beat", "bit", "beats", "bits", "bass", "béis", "vs", "versus", "one", "uán", "two", "tu", "go", "góu", "know", "nóu", "all", "ol", "we", "uí",
            "with", "uiz", "what", "uát", "just", "yast", "like", "láik", "get", "guet", "up", "ap", "out", "áut", "night's", "náits", "don't", "dóunt", "i'm", "áim",
            "it's", "its", "can't", "kant", "sun", "san", "moon", "mun", "star", "star", "way", "uéi", "good", "gud", "bad", "bad", "back", "bak", "baby's", "béibis",
            "spotify", "Spótifai", "youtube", "iutúb", "playlist", "pléilist", "mix", "mix", "radio", "radio", "studio", "estudio", "cinematic", "cinemátic",
            "signature", "sígnachur", "club", "club", "drop", "drop", "remixer", "rimíxer", "original", "original", "extended", "eksténded", "edit", "édit",
            "version", "vérshon", "acoustic", "acústic", "unplugged", "anplágued", "deluxe", "delúks", "remastered", "rimásterd", "intro", "intro", "outro", "áutro"
        };
        for (int i = 0; i + 1 < w.length; i += 2) INGLES.put(w[i], w[i + 1]);
    }
    private static final Pattern PALABRA = Pattern.compile("[\\p{L}][\\p{L}'’]*");

    /** La frase, con las palabras en inglés escritas como suenan (para la voz en español). */
    static String pronuncia(String text) {
        if (text == null || text.isEmpty()) return "";
        String t = text.replaceAll("(?i)\\b(feat|ft)\\.(?=\\s)", "con").replaceAll("(?i)\\bhip[- ]hop\\b", "jip jop").replaceAll("(?i)\\bD\\.J\\.", "Diyéi");
        Matcher m = PALABRA.matcher(t);
        StringBuilder out = new StringBuilder(); int last = 0;
        while (m.find()) {
            String wd = m.group(), low = wd.toLowerCase(Locale.ROOT).replace('’', '\'');
            String r = INGLES.get(low);
            // (las siglas solas: «DJ» siempre; el resto, como palabra)
            if (r == null || r.equals(low)) continue;
            out.append(t, last, m.start()).append(r);
            last = m.end();
        }
        out.append(t.substring(last));
        return out.toString();
    }

    // ======================================================================================== 4 · el montaje
    /** Recorta el silencio de los lados (lo que esté 45 dB por debajo de su pico), dejando 12 ms. */
    static float[] recorta(float[] x, int sr) {
        float pk = 0; for (float v : x) pk = Math.max(pk, Math.abs(v));
        if (pk <= 0) return new float[0];
        float th = pk * 0.0056f;
        int win = Math.max(1, sr / 400);
        int a = 0, b = x.length - 1;
        while (a < b && Math.abs(x[a]) < th) a++;
        while (b > a && Math.abs(x[b]) < th) b--;
        int pad = sr * 12 / 1000;
        a = Math.max(0, a - pad); b = Math.min(x.length - 1, b + pad);
        float[] o = Arrays.copyOfRange(x, a, b + 1);
        int f = Math.min(o.length / 4, win * 2);
        for (int i = 0; i < f; i++) { float k = i / (float) f; o[i] *= k; o[o.length - 1 - i] *= k; }
        return o;
    }

    /** Cambia el tono (semitonos, ±3,8 como mucho) sin cambiar lo que dura: más rápido o más lento, y luego a su tiempo. */
    static float[] tono(float[] mono, int sr, double semis) {
        if (Math.abs(semis) < 0.05 || mono.length < sr / 20) return mono;
        double s = Math.max(-3.8, Math.min(3.8, semis)), p = Math.pow(2, s / 12);
        float[] st = new float[mono.length * 2];
        for (int i = 0; i < mono.length; i++) { st[2 * i] = mono[i]; st[2 * i + 1] = mono[i]; }
        // (sonando a sr, las sr/p muestras por segundo suenan p veces más agudas y duran 1/p)
        float[] r = NovaRemix.resample(st, mono.length, sr, (int) Math.round(sr / p));
        int rn = r.length / 2;
        NovaAudioEngine.Stretch str = new NovaAudioEngine.Stretch(sr);
        str.setTempo(1 / p);
        float[] g = new float[(int) (rn * p) + sr];
        int gn = 0;
        for (int off = 0; off < rn; off += 4096) {
            int c = Math.min(4096, rn - off);
            float[] o = str.process(Arrays.copyOfRange(r, off * 2, (off + c) * 2), c); int on = str.outFrames();
            if ((gn + on) * 2 > g.length) g = Arrays.copyOf(g, (gn + on) * 2 + sr);
            System.arraycopy(o, 0, g, gn * 2, on * 2); gn += on;
        }
        float[] o = str.flush(); int on = str.outFrames();
        if ((gn + on) * 2 > g.length) g = Arrays.copyOf(g, (gn + on) * 2);
        System.arraycopy(o, 0, g, gn * 2, on * 2); gn += on;
        int n = Math.min(gn, mono.length);
        float[] out = new float[n];
        for (int i = 0; i < n; i++) out[i] = g[2 * i];
        return out;
    }

    /**
     * Junta los trozos dichos (cada uno, un canal a sr) con su tono, su volumen y sus pausas. tonoDsp: si el tono se
     * cambia aquí (la voz propia) o ya lo puso la voz (la de Android). Devuelve un canal a sr.
     */
    static float[] junta(List<float[]> dichos, List<Trozo> trozos, int sr, Estilo e, boolean tonoDsp) {
        List<float[]> partes = new ArrayList<>(); int total = 0;
        float pkAll = 1e-9f;
        for (float[] d : dichos) if (d != null) for (float v : d) pkAll = Math.max(pkAll, Math.abs(v));
        for (int i = 0; i < trozos.size(); i++) {
            float[] d = i < dichos.size() ? dichos.get(i) : null;
            Trozo tr = trozos.get(i);
            if (d == null || d.length == 0) continue;
            float[] x = recorta(d, sr);
            double semis = (tonoDsp ? e.semis : 0) + tr.semis;
            if (tonoDsp || Math.abs(tr.semis) > 0) x = tonoDsp ? tono(x, sr, semis) : x;
            float g = (float) Math.pow(10, tr.db / 20);
            for (int k = 0; k < x.length; k++) x[k] *= g;
            partes.add(x); total += x.length;
            int pz = (int) Math.round(tr.pausaMs * e.pausas * sr / 1000.0);
            partes.add(new float[pz]); total += pz;
        }
        float[] out = new float[total]; int p = 0;
        for (float[] x : partes) { System.arraycopy(x, 0, out, p, x.length); p += x.length; }
        return out;
    }

    // ======================================================================================== 5 · la cadena
    /**
     * La cadena de estudio de un estilo: un canal a sr → estéreo a 44,1 kHz (izquierda, derecha, izquierda…), con
     * colaSeg segundos más para que acaben el eco y la sala. beatSec: un golpe, para el eco al compás.
     */
    static float[] cadena(float[] mono, int sr, Estilo e, double beatSec, double colaSeg) {
        int n0 = mono.length;
        float[] st = new float[n0 * 2];
        for (int i = 0; i < n0; i++) { st[2 * i] = mono[i]; st[2 * i + 1] = mono[i]; }
        float[] a = sr == SR ? st : NovaRemix.resample(st, n0, sr, SR);
        int n = a.length / 2;
        int cola = (int) Math.round(Math.max(0, colaSeg) * SR);
        float[] b = Arrays.copyOf(a, (n + cola) * 2);
        int N = n + cola;
        if (e.natural()) return limita(b, N, -1.0);
        // al nivel de trabajo (así los umbrales valen igual para todas las voces)
        double rms = rmsActivo(b, N);
        if (rms > 0) { float g = (float) (Math.pow(10, -20 / 20.0) / rms); for (int i = 0; i < N * 2; i++) b[i] *= g; }
        // Signature: dos voces más (una octava abajo y una quinta arriba) y algo de vocoder
        if (e.armonia > 0 || e.vocoder > 0) firma(b, N, e);
        // limpieza y ecualizador
        NovaAudioEngine.Biquad[] eq = new NovaAudioEngine.Biquad[4];
        for (int k = 0; k < 4; k++) eq[k] = new NovaAudioEngine.Biquad();
        eq[0].set(NovaAudioEngine.Biquad.HIGHPASS, e.hp, 0.707, 0, SR);
        eq[1].set(NovaAudioEngine.Biquad.LOWSHELF, e.fGraves, 0.707, e.graves, SR);
        eq[2].set(NovaAudioEngine.Biquad.PEAKING, e.fMedios, 0.9, e.medios, SR);
        eq[3].set(NovaAudioEngine.Biquad.HIGHSHELF, e.fAgudos, 0.707, e.agudos, SR);
        for (int i = 0; i < N; i++) { float l = b[2 * i], r = b[2 * i + 1]; for (NovaAudioEngine.Biquad q : eq) { l = q.l(l); r = q.r(r); } b[2 * i] = l; b[2 * i + 1] = r; }
        // compresor, saturación (con los efectos del Estudio) y de-esser (después: el compresor sube las «s»)
        List<NovaFx.Spec> fx = new ArrayList<>();
        fx.add(new NovaFx.Spec("compresor").p("umbral", (float) e.umbral).p("ratio", (float) e.ratio).p("ataque", (float) e.ataque).p("relaj", (float) e.relaj).p("ganancia", 0));
        if (e.satura > 0) fx.add(e.valvula ? new NovaFx.Spec("valvula").p("empuje", (float) e.satura).p("calidez", 0.5f).m((float) e.saturaMix)
            : new NovaFx.Spec("saturacion").p("empuje", (float) e.satura).p("tono", 11000).m((float) e.saturaMix));
        corre(fx, b, N, beatSec);
        if (e.deEss > 0) deEsser(b, N, e.deEss);
        if (e.exciter > 0) exciter(b, N, e.exciter);
        // eco al compás y sala
        fx.clear();
        if (e.eco > 0) fx.add(new NovaFx.Spec("ping_pong").p("tiempo", (float) e.ecoGolpes).p("realim", (float) e.ecoRealim).p("tono", 5000).m((float) e.eco));
        if (!e.sala.isEmpty() && e.salaMix > 0) fx.add(e.sala.equals("placa") ? new NovaFx.Spec("placa").p("tamano", (float) e.salaTam).p("oscuro", (float) e.salaOscuro).p("antes", 8).m((float) e.salaMix)
            : new NovaFx.Spec("reverb_sala").p("tamano", (float) e.salaTam).p("oscuro", (float) e.salaOscuro).p("antes", 25).m((float) e.salaMix));
        if (!fx.isEmpty()) corre(fx, b, N, beatSec);
        // a su nivel y con el limitador (techo −1 dB)
        double r2 = rmsActivo(b, N);
        if (r2 > 0) { float g = (float) (Math.pow(10, e.nivel / 20) / r2); for (int i = 0; i < N * 2; i++) b[i] *= g; }
        // (la cola, apagándose al final)
        int f = Math.min(N, SR / 8);
        if (cola > 0) for (int i = 0; i < f; i++) { float k = i / (float) f; b[2 * (N - 1 - i)] *= k; b[2 * (N - 1 - i) + 1] *= k; }
        return limita(b, N, -1.0);
    }

    private static void corre(List<NovaFx.Spec> specs, float[] b, int n, double beatSec) {
        NovaFx.Cadena c = NovaFx.cadena(specs, beatSec > 0 ? beatSec : 0.5, 0, null);
        for (int off = 0; off < n; off += 4096) c.run(b, off, Math.min(4096, n - off), off);
    }

    /** Limitador (con la misma pieza que el Estudio) y, por si acaso, nada por encima del techo. */
    static float[] limita(float[] b, int n, double techoDb) {
        List<NovaFx.Spec> l = new ArrayList<>();
        l.add(new NovaFx.Spec("limitador").p("techo", (float) techoDb).p("entrada", 0));
        corre(l, b, n, 0.5);
        float t = (float) Math.pow(10, techoDb / 20);
        for (int i = 0; i < n * 2; i++) { float v = b[i]; b[i] = v != v ? 0 : v > t ? t : v < -t ? -t : v; }
        return b;
    }

    /**
     * De-esser: mira las «s» (de 4,5 a 10 kHz) frente a toda la voz y, cuando pitan, baja los agudos (un estante en
     * 4,5 kHz que se mueve) hasta maxDb.
     */
    static void deEsser(float[] b, int n, double maxDb) {
        NovaAudioEngine.Biquad h1 = new NovaAudioEngine.Biquad(), h2 = new NovaAudioEngine.Biquad(), lp = new NovaAudioEngine.Biquad(), sh = new NovaAudioEngine.Biquad();
        h1.set(NovaAudioEngine.Biquad.HIGHPASS, 4500, 0.707, 0, SR); h2.set(NovaAudioEngine.Biquad.HIGHPASS, 4500, 0.707, 0, SR);
        lp.set(NovaAudioEngine.Biquad.LOWPASS, 10000, 0.707, 0, SR);
        sh.set(NovaAudioEngine.Biquad.HIGHSHELF, 4500, 0.707, 0, SR);
        final double atk = 1 - Math.exp(-1 / (0.0015 * SR)), rel = 1 - Math.exp(-1 / (0.06 * SR));
        final double rel2 = 1 - Math.exp(-1 / (0.03 * SR));
        // (pitan cuando la banda de las «s» está a menos de 6 dB del total, o pasa de −24 dB con la voz a −20 dB RMS,
        //  como la deja la cadena antes de llegar aquí; cada dB de más baja 0,8 dB)
        final double k = Math.pow(10, -6 / 20.0), T = Math.pow(10, -24 / 20.0);
        double es = 0, ef = 0, gr = 0;
        for (int i = 0; i < n; i += 32) {
            int z = Math.min(32, n - i);
            for (int q = 0; q < z; q++) {
                int j = 2 * (i + q);
                double m = (b[j] + b[j + 1]) * 0.5;
                double s = Math.abs(lp.l(h2.l(h1.l((float) m))));
                double fl = Math.abs(m);
                es += (s > es ? atk : rel) * (s - es);
                ef += (fl > ef ? atk : rel) * (fl - ef);
            }
            double over = Math.max(es > k * ef && es > 1e-5 ? 20 * Math.log10(es / (k * ef)) : 0, es > T ? 20 * Math.log10(es / T) : 0);
            double want = Math.min(maxDb, over * 0.8);
            gr += (want > gr ? 0.6 : rel2 * 32) * (want - gr);
            sh.target(NovaAudioEngine.Biquad.HIGHSHELF, 4500, 0.707, -gr, SR);
            for (int q = 0; q < z; q++) {
                int j = 2 * (i + q);
                if ((q & 7) == 0) sh.glide();
                b[j] = sh.l(b[j]); b[j + 1] = sh.r(b[j + 1]);
            }
        }
    }

    /** El de-esser con la voz llevada antes a −20 dB RMS (como en la cadena) y devuelta luego a su nivel (para el remix). */
    static void deEsserNivelado(float[] st, int n, double maxDb) {
        double r = rmsActivo(st, n);
        if (r <= 0) return;
        float g = (float) (Math.pow(10, -20 / 20.0) / r), inv = 1 / g;
        for (int i = 0; i < n * 2; i++) st[i] *= g;
        deEsser(st, n, maxDb);
        for (int i = 0; i < n * 2; i++) st[i] *= inv;
    }

    /** Exciter: los agudos de arriba (desde 3 kHz), saturados, se suman (dan brillo sin subir el volumen). */
    static void exciter(float[] b, int n, double cuanto) {
        NovaAudioEngine.Biquad a = new NovaAudioEngine.Biquad(), c = new NovaAudioEngine.Biquad();
        a.set(NovaAudioEngine.Biquad.HIGHPASS, 3000, 0.707, 0, SR); c.set(NovaAudioEngine.Biquad.HIGHPASS, 3000, 0.707, 0, SR);
        final double drive = 6, amt = 0.6 * cuanto;
        for (int i = 0; i < n; i++) {
            int j = 2 * i;
            float hl = a.l(b[j]), hr = a.r(b[j + 1]);
            float sl = c.l((float) (NovaFx.th(hl * drive) / drive * 2.2)), sr = c.r((float) (NovaFx.th(hr * drive) / drive * 2.2));
            b[j] += (float) (sl * amt); b[j + 1] += (float) (sr * amt);
        }
    }

    /** Signature: armonía (una octava abajo a un lado, una quinta arriba al otro) y un poco de vocoder con un acorde. */
    static void firma(float[] b, int n, Estilo e) {
        float[] m = new float[n];
        for (int i = 0; i < n; i++) m[i] = (b[2 * i] + b[2 * i + 1]) * 0.5f;
        float[] baja = armonizador(m, SR, -12), sube = armonizador(m, SR, 7);
        float[] voc = e.vocoder > 0 ? vocoder(m, SR, new double[] { 110, 164.81, 220, 277.18 }) : new float[n];
        float h = (float) e.armonia, v = (float) e.vocoder;
        for (int i = 0; i < n; i++) {
            b[2 * i] += h * (0.9f * baja[i] + 0.45f * sube[i]) + v * voc[i];
            b[2 * i + 1] += h * (0.45f * baja[i] + 0.9f * sube[i]) + v * voc[i];
        }
    }

    /** Un armonizador de los de siempre: dos cabezas que leen a otra velocidad, cruzándose (para Signature). */
    static float[] armonizador(float[] x, int sr, double semis) {
        double p = Math.pow(2, semis / 12);
        int W = (int) (0.045 * sr);                    // ventana de 45 ms
        float[] out = new float[x.length];
        double ph = 0, step = (1 - p) / W;             // lo que se mueve el retraso por muestra (en ventanas)
        for (int i = 0; i < x.length; i++) {
            double s = 0;
            for (int hh = 0; hh < 2; hh++) {
                double f = ph + hh * 0.5; f -= Math.floor(f);
                double d = f * W + 2, pos = i - d;
                int k = (int) Math.floor(pos); double fr = pos - k;
                double a = k >= 0 && k < x.length ? x[k] : 0, c = k + 1 >= 0 && k + 1 < x.length ? x[k + 1] : 0;
                double w = Math.sin(Math.PI * f);
                s += (a + (c - a) * fr) * w * w;
            }
            out[i] = (float) s;
            ph += step; ph -= Math.floor(ph);
        }
        return out;
    }

    /** Vocoder de 16 bandas: la voz (lo que dice) moldea un acorde de dientes de sierra (lo que suena). */
    static float[] vocoder(float[] x, int sr, double[] notas) {
        final int B = 16; final double f0 = 160, f1 = 7000;
        float[] out = new float[x.length];
        double[] ph = new double[notas.length];
        float[] car = new float[x.length];
        for (int i = 0; i < x.length; i++) {
            double s = 0;
            for (int k = 0; k < notas.length; k++) { ph[k] += notas[k] / sr; if (ph[k] >= 1) ph[k] -= 1; s += 2 * ph[k] - 1; }
            car[i] = (float) (s / notas.length + 0.15 * NovaFx.ruido());
        }
        double em = 0, eo = 0;
        for (int band = 0; band < B; band++) {
            double fc = f0 * Math.pow(f1 / f0, band / (double) (B - 1));
            double[] cm = bpCoefs(fc, 4.5, sr), cc = bpCoefs(fc, 4.5, sr);
            double[] zm = new double[4], zc = new double[4];
            double env = 0, atk = 1 - Math.exp(-1 / (0.004 * sr)), rel = 1 - Math.exp(-1 / (0.03 * sr));
            for (int i = 0; i < x.length; i++) {
                double mv = bq(cm, zm, x[i]), cv = bq(cc, zc, car[i]);
                double a = Math.abs(mv);
                env += (a > env ? atk : rel) * (a - env);
                out[i] += (float) (cv * env * 3);
            }
        }
        for (int i = 0; i < x.length; i++) { em += x[i] * x[i]; eo += out[i] * out[i]; }
        if (eo > 0) { float g = (float) Math.sqrt(em / eo); for (int i = 0; i < x.length; i++) out[i] *= g; }
        return out;
    }
    private static double[] bpCoefs(double f, double q, int sr) {
        double w0 = 2 * Math.PI * Math.min(f, sr * 0.45) / sr, al = Math.sin(w0) / (2 * q), a0 = 1 + al;
        return new double[] { al / a0, 0, -al / a0, -2 * Math.cos(w0) / a0, (1 - al) / a0 };
    }
    private static double bq(double[] c, double[] z, double x) {
        double y = c[0] * x + c[1] * z[0] + c[2] * z[1] - c[3] * z[2] - c[4] * z[3];
        z[1] = z[0]; z[0] = x; z[3] = z[2]; z[2] = y;
        return y;
    }

    // ======================================================================================== 6 · las medidas
    /** El nivel (RMS) de lo que suena, sin contar los silencios (en lineal; estéreo intercalado). */
    static double rmsActivo(float[] st, int n) {
        int W = SR / 50; double pk = 0;
        for (int i = 0; i < n * 2; i++) pk = Math.max(pk, Math.abs(st[i]));
        if (pk <= 0) return 0;
        double th = pk * pk * 1e-4, sum = 0; long cnt = 0;   // (las ventanas 40 dB por debajo del pico no cuentan)
        for (int a = 0; a + W <= n; a += W) {
            double s = 0;
            for (int i = a; i < a + W; i++) { double l = st[2 * i], r = st[2 * i + 1]; s += (l * l + r * r) * 0.5; }
            s /= W;
            if (s > th) { sum += s; cnt++; }
        }
        return cnt == 0 ? 0 : Math.sqrt(sum / cnt);
    }
    static double pico(float[] st) { double p = 0; for (float v : st) p = Math.max(p, Math.abs(v)); return p; }
    static double db(double lin) { return 20 * Math.log10(Math.max(1e-9, lin)); }

    /** Los silencios (de al menos minMs) entre lo que se dice: [empieza, acaba] en segundos. Un canal. */
    static List<double[]> silencios(float[] x, int sr, int minMs) {
        List<double[]> out = new ArrayList<>();
        int W = sr / 100; double pk = 0;
        for (float v : x) pk = Math.max(pk, Math.abs(v));
        if (pk <= 0) return out;
        double th = pk * 0.01;   // −40 dB del pico
        int start = -1, first = -1, lastSound = -1;
        for (int a = 0; a + W <= x.length; a += W) {
            double m = 0; for (int i = a; i < a + W; i++) m = Math.max(m, Math.abs(x[i]));
            boolean sil = m < th;
            if (!sil) {
                if (first < 0) first = a;
                if (start >= 0 && first >= 0 && start > first && (a - start) * 1000L / sr >= minMs) out.add(new double[] { start / (double) sr, a / (double) sr });
                start = -1; lastSound = a + W;
            } else if (start < 0) start = a;
        }
        return out;
    }
    static float[] izquierda(float[] st) { float[] m = new float[st.length / 2]; for (int i = 0; i < m.length; i++) m[i] = (st[2 * i] + st[2 * i + 1]) * 0.5f; return m; }

    /** El brillo: el centro de gravedad del espectro (Hz) de lo que suena. Un canal. */
    static double centroide(float[] x, int sr) {
        final int N = 2048; double num = 0, den = 0;
        double[] re = new double[N], im = new double[N];
        double pk = 0; for (float v : x) pk = Math.max(pk, Math.abs(v));
        for (int a = 0; a + N <= x.length; a += N / 2) {
            double e = 0;
            for (int i = 0; i < N; i++) { double w = 0.5 - 0.5 * Math.cos(2 * Math.PI * i / (N - 1)); re[i] = x[a + i] * w; im[i] = 0; e += x[a + i] * x[a + i]; }
            if (Math.sqrt(e / N) < pk * 0.03) continue;
            fft(re, im);
            for (int k = 1; k < N / 2; k++) { double mg = Math.sqrt(re[k] * re[k] + im[k] * im[k]); num += mg * k * sr / (double) N; den += mg; }
        }
        return den > 0 ? num / den : 0;
    }
    /** La energía de las «s» (4,5 a 10 kHz) frente a toda la voz, en dB. Un canal. */
    static double sibilancia(float[] x, int sr) {
        final int N = 2048; double hi = 0, all = 0;
        double[] re = new double[N], im = new double[N];
        for (int a = 0; a + N <= x.length; a += N / 2) {
            for (int i = 0; i < N; i++) { double w = 0.5 - 0.5 * Math.cos(2 * Math.PI * i / (N - 1)); re[i] = x[a + i] * w; im[i] = 0; }
            fft(re, im);
            for (int k = 1; k < N / 2; k++) { double f = k * sr / (double) N, p = re[k] * re[k] + im[k] * im[k]; all += p; if (f >= 4500 && f <= 10000) hi += p; }
        }
        return 10 * Math.log10(Math.max(1e-12, hi) / Math.max(1e-12, all));
    }
    /** El tono de la voz (Hz): la mediana de lo que da la autocorrelación en los trozos con voz. Un canal. */
    static double f0(float[] x, int sr) {
        int W = (int) (0.04 * sr), H = W / 2, lo = sr / 400, hi = sr / 70;
        double pk = 0; for (float v : x) pk = Math.max(pk, Math.abs(v));
        List<Double> fs = new ArrayList<>();
        for (int a = 0; a + W + hi <= x.length; a += H) {
            double e = 0; for (int i = a; i < a + W; i++) e += x[i] * x[i];
            if (Math.sqrt(e / W) < pk * 0.06) continue;
            double best = 0; int bl = -1;
            for (int L = lo; L <= hi; L++) {
                double s = 0, e2 = 0;
                for (int i = a; i < a + W; i++) { s += x[i] * x[i + L]; e2 += x[i + L] * x[i + L]; }
                double r = s / Math.sqrt(e * e2 + 1e-12);
                if (r > best) { best = r; bl = L; }
            }
            if (best > 0.6 && bl > 0) fs.add(sr / (double) bl);
        }
        if (fs.isEmpty()) return 0;
        java.util.Collections.sort(fs);
        return fs.get(fs.size() / 2);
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
                    int u = i + k, v = i + k + len / 2;
                    double xr = re[v] * cr - im[v] * ci, xi = re[v] * ci + im[v] * cr;
                    re[v] = re[u] - xr; im[v] = im[u] - xi; re[u] += xr; im[u] += xi;
                    double t = cr * wr - ci * wi; ci = cr * wi + ci * wr; cr = t;
                }
            }
        }
    }

    /** Un WAV de 16 bits (estéreo intercalado o un canal) en bytes. */
    static byte[] wav(float[] x, int canales, int sr) {
        int n = x.length;
        java.nio.ByteBuffer b = java.nio.ByteBuffer.allocate(44 + n * 2).order(java.nio.ByteOrder.LITTLE_ENDIAN);
        b.put("RIFF".getBytes()).putInt(36 + n * 2).put("WAVEfmt ".getBytes());
        b.putInt(16).putShort((short) 1).putShort((short) canales).putInt(sr).putInt(sr * canales * 2).putShort((short) (canales * 2)).putShort((short) 16);
        b.put("data".getBytes()).putInt(n * 2);
        for (float v : x) b.putShort((short) Math.round(Math.max(-1f, Math.min(1f, v)) * 32767f));
        return b.array();
    }
}
