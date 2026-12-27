package __PACKAGE__

import java.text.Normalizer

/*
 * 9.0 beta 3 · Con qué escuchas: el altavoz del móvil, unos auriculares, el coche o un altavoz. Sale de lo que dice Android de la salida
 * del sonido y, si es por Bluetooth, de su nombre. De los que no se sabe, Nova pregunta una vez; lo que le digas ([dichos]) manda siempre.
 */
object Aparatos {
    /** Bluetooth, para oír música (AudioDeviceInfo.TYPE_BLUETOOTH_A2DP). */
    const val A2DP = 8
    private val DEL_MOVIL = setOf(1, 2, 24); private val DE_CABEZA = setOf(3, 4, 11, 22, 23, 26); private val DE_SALA = setOf(5, 6, 9, 10, 13, 19, 27, 29, 31); private val DE_COCHE = setOf(21)

    /** Lo que solo puede ser una cosa. La marca de un coche va antes que lo demás: «MAZDA CX-5» o «Hyundai i20» llevan un modelo que también es de auriculares. */
    private val DE_VERDAD = Regex("buds|pods|(?:^| )(?:auricular|auriculares|cascos|audifonos|headphones?|headset|earphones?|earbuds?|zik)(?: |$)")
    private val MARCA = Regex("(?:^| )(?:seat|volkswagen|vw|bmw|audi|mercedes|renault|dacia|ford|toyota|lexus|jeep|fiat|alfa romeo|lancia|abarth|peugeot|citroen|opel|vauxhall|hyundai|kia|nissan|infiniti|mazda|honda|acura|skoda|cupra|suzuki|subaru|mitsubishi|volvo|tesla|porsche|jaguar|land rover|range rover|chevrolet|cadillac|buick|chrysler|dodge|byd|geely|chery|haval|cx \\d\\d?)(?: |$)")
    private val COCHE = Regex("(?:^| )(?:cars?|coche|carro|auto|autoradio|car ?kit|car ?play|android auto|echo auto|hands ?free|handsfreelink|manos libres|mmi|mbux|mb|r link|media nav|sync|uconnect|blue me|ds automobiles|intellilink|hft|mylink|gmc|ram|mg4|parrot|kenwood|alpine|blaupunkt|deh|avh|mvh|avic|ck3100|mki9\\d00)(?: |$)|^mini \\d+$|^my ?car|handsfree")
    private val CABEZA = Regex("(?:^| )(?:ear|w[hfi] ?(?:c|xb|1000|h)?\\w*|tws|i\\d{1,2}s?|qc ?\\d\\d|quietcomfort|studio ?\\d|solo ?\\d|powerbeats|beats|elite|evolve|talk|momentum|cx|hd ?\\d{3}\\w*|major|minor|motif|monitor ii|enco|freebuds|freelace|qcy|haylou|tozo|tune ?\\w*|tour|live ?\\w*|wave|vibe|endurance|reflect|life|liberty|space (?:one|q\\d+|nc)|p\\d\\di?|air ?\\d?|openrun|aeropex|shokz|xm\\d)(?: |$)")
    private val SALA = Regex("(?:^| )(?:tv|television|tele|bravia|soundbar|barra de sonido|sound bar|speaker|altavoz|altavoces|bafle|parlante|bocina|flip|go|charge|xtreme|clip|boombox|partybox|pulse|echo|alexa|dot|sonos|roam|move|homepod|google home|home mini|nest|chromecast|fire|soundlink|soundtouch|soundcore|motion|boom|megaboom|wonderboom|emberton|stanmore|acton|woburn|kilburn|middleton|willen|xboom|srs|xsound|tribit|bang olufsen|beosound|denon|yamaha|onkyo|equipo|hi ?fi|portable)(?: |\\d|$)|^\\[tv\\]")

    /**
     * Qué es: [Con.MOVIL], [Con.AURICULARES], [Con.COCHE] o [Con.ALTAVOZ]; null, un Bluetooth que por su nombre no se sabe. [tipo], el de
     * Android (AudioDeviceInfo); [coche], el móvil está en modo coche; [dichos], los que ya le has dicho qué son, por su nombre.
     */
    fun clase(tipo: Int, nombre: String, coche: Boolean = false, dichos: Map<String, String> = emptyMap()): String? {
        dichos[nombre]?.let { return it }
        if (coche || tipo in DE_COCHE) return Con.COCHE   // (con Android Auto, el sonido se va por su cuenta: Android puede decir que suena por el móvil)
        if (tipo in DEL_MOVIL) return Con.MOVIL
        val n = Normalizer.normalize(nombre.lowercase(), Normalizer.Form.NFD).replace(Regex("[\\u0300-\\u036f]"), "").replace(Regex("[_/+&().,'’-]"), " ").replace(Regex("\\s+"), " ").trim()
        // (lo que es de cabeza lo dice casi siempre su nombre: «Soundcore Life» son auriculares y «Soundcore Motion», un altavoz)
        if (DE_VERDAD.containsMatchIn(n)) return Con.AURICULARES
        if (MARCA.containsMatchIn(n)) return Con.COCHE
        if (CABEZA.containsMatchIn(n) && !Regex("(?:^| )(?:car|soundlink|motion|echo)(?: |$)").containsMatchIn(n)) return Con.AURICULARES
        if (COCHE.containsMatchIn(n)) return Con.COCHE
        if (SALA.containsMatchIn(n)) return Con.ALTAVOZ
        if (tipo in DE_CABEZA) return Con.AURICULARES
        if (tipo in DE_SALA) return Con.ALTAVOZ
        return null
    }

    private val BLUETOOTH = setOf(7, A2DP, 26, 27, 30)
    /**
     * Lo que se guarda con cada escucha: lo que se vio, no lo que se creyó. De un Bluetooth, su clase y su nombre («bt8:MAZDA»): si un día le
     * dices a Nova qué es, lo de antes cambia también. De lo demás, lo que es; y "" si no se sabe.
     */
    fun cruda(tipo: Int, nombre: String, coche: Boolean = false): String = if (!coche && tipo in BLUETOOTH && nombre.isNotBlank()) "bt$tipo:$nombre" else clase(tipo, nombre.trim(), coche) ?: ""
    /** La clase y el nombre de un Bluetooth guardado así; null, si no es uno. */
    fun deBt(con: String): Pair<Int, String>? { val i = con.indexOf(':'); return if (i < 3 || !con.startsWith("bt")) null else con.substring(2, i).toIntOrNull()?.let { it to con.substring(i + 1) } }
    /** Lo que es hoy lo que se guardó: con lo que le hayas dicho ([dichos]). "" si no se sabe. */
    fun deCruda(con: String, dichos: Map<String, String> = emptyMap()): String = if (con in Con.TODOS) con else deBt(con)?.let { (t, n) -> clase(t, n, false, dichos) } ?: ""

    /** El orden en que un Android de antes elige por dónde suena la música, si hay varias cosas conectadas. */
    fun turno(tipo: Int): Int = when (tipo) { A2DP, 23, 26, 27, 30 -> 0; 3, 4, 11, 22 -> 1; 12, 13 -> 2; 9, 10, 5, 6, 19 -> 3; 2 -> 4; 24 -> 5; 1 -> 6; else -> 7 }

    private const val MES = 30 * 86_400_000L
    /** ¿Le pregunta Nova qué es? Cuando lo usas (tres canciones o diez minutos) y el nombre no lo dice. Una vez, y si no contestas, otra al mes. */
    fun duda(a: Aparato, ahora: Long): Boolean = a.nombre.isNotBlank() && a.clase.isEmpty() && (a.n >= 3 || a.sec >= 600) && (a.veces == 0 || a.veces == 1 && ahora - a.cuando >= MES)

    /** Cómo se dice («el coche», «unos auriculares»…). */
    fun dice(c: String): String = when (c) { Con.COCHE -> "el coche"; Con.AURICULARES -> "auriculares"; Con.ALTAVOZ -> "un altavoz"; else -> "el altavoz del móvil" }
    fun enEl(c: String): String = when (c) { Con.COCHE -> "en el coche"; Con.AURICULARES -> "con auriculares"; Con.ALTAVOZ -> "en un altavoz"; else -> "con el altavoz del móvil" }
}

/** Un Bluetooth con el que escuchas: cuánto y desde cuándo, lo que le has dicho a Nova que es ([dicho], de [Con]; "" si nada; [NO], que no es lo que creía) y cuándo te lo ha preguntado. */
class Aparato(val nombre: String) {
    var tipo = Aparatos.A2DP; var dicho = ""; var n = 0; var sec = 0.0; var ts0 = 0L; var ult = 0L; var veces = 0; var cuando = 0L
    /** Lo que es ("" si no se sabe). */
    val clase: String get() = if (dicho == NO) "" else dicho.ifEmpty { Aparatos.clase(tipo, nombre) ?: "" }
    fun usa(t: Int, s: Double, ts: Long) { tipo = t; n++; sec += s; if (ts0 == 0L || ts < ts0) ts0 = ts; if (ts > ult) ult = ts }
    fun pregunta(ts: Long) { veces++; cuando = ts }
    /** El mismo, de una copia de seguridad: lo que más se ha usado de los dos, y lo que le dijiste que es si aquí aún no se lo has dicho. */
    fun junta(o: Aparato) { if (o.n > n) { n = o.n; sec = o.sec; if (o.ult > ult) tipo = o.tipo }; if (o.ts0 != 0L && (ts0 == 0L || o.ts0 < ts0)) ts0 = o.ts0; ult = maxOf(ult, o.ult); if (dicho.isEmpty()) dicho = o.dicho; if (o.veces > veces) { veces = o.veces; cuando = o.cuando } }
    fun guarda(): String = Json.str(linkedMapOf<String, Any?>("t" to tipo, "n" to n, "s" to Math.round(sec), "a" to ts0, "u" to ult).also { if (dicho.isNotEmpty()) it["d"] = dicho; if (veces > 0) { it["q"] = veces; it["qt"] = cuando } })
    companion object {
        const val NO = "?"
        fun lee(k: String, v: String): Aparato? = Json.obj(Json.parseOr(v, null))?.let { m -> Aparato(k).also { a ->
            a.tipo = Json.l(m["t"]).toInt(); a.n = Json.l(m["n"]).toInt(); a.sec = Json.d(m["s"]); a.ts0 = Json.l(m["a"]); a.ult = Json.l(m["u"]); a.dicho = Json.s(m["d"]).takeIf { it in Con.TODOS || it == NO } ?: ""; a.veces = Json.l(m["q"]).toInt(); a.cuando = Json.l(m["qt"])
        } }
    }
}

/** Con qué ha sonado una canción: si cambias a la mitad (te quitas los auriculares), cuenta con lo que más. */
class Reparto {
    private val m = LinkedHashMap<String, Double>()
    fun suma(con: String, sec: Double) { if (con.isNotEmpty() && sec > 0) m[con] = (m[con] ?: 0.0) + sec }
    fun mas(): String = m.entries.maxByOrNull { it.value }?.key ?: ""
    fun limpia() = m.clear()
}
