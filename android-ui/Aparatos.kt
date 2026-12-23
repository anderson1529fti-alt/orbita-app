package __PACKAGE__

/*
 * 9.0 beta 3 · Con qué escuchas: el altavoz del móvil, unos auriculares, el coche o un altavoz. Sale de lo que dice Android de la salida
 * del sonido y, si es por Bluetooth, de su nombre. De los que no se sabe, Nova pregunta una vez; lo que le digas ([dichos]) manda siempre.
 */
object Aparatos {
    /** Bluetooth, para oír música (AudioDeviceInfo.TYPE_BLUETOOTH_A2DP). */
    const val A2DP = 8
    private val DEL_MOVIL = setOf(1, 2, 24); private val DE_CABEZA = setOf(3, 4, 11, 22, 23, 26); private val DE_SALA = setOf(5, 6, 9, 10, 13, 19, 27, 29, 31); private val DE_COCHE = setOf(21)

    private val COCHE = Regex("(?:^| )(?:cars?|coche|carro|auto|autoradio|car ?kit|car ?play|android auto|echo auto|hands ?free|handsfreelink|manos libres|seat|volkswagen|vw|bmw|audi|mmi|mercedes|mbux|mb|renault|r link|dacia|media nav|ford|sync|toyota|lexus|uconnect|jeep|fiat|blue me|alfa romeo|lancia|abarth|peugeot|citroen|ds automobiles|opel|vauxhall|intellilink|hyundai|kia|nissan|infiniti|mazda|honda|hft|acura|skoda|cupra|suzuki|subaru|mitsubishi|volvo|tesla|porsche|jaguar|land rover|range rover|chevrolet|mylink|gmc|cadillac|buick|chrysler|dodge|ram|mg4|byd|geely|chery|haval|parrot|kenwood|alpine|blaupunkt|deh|avh|mvh|avic|ck3100|mki9\\d00)(?: |$)|^mini \\d+$|^my ?car|handsfree")
    private val CABEZA = Regex("buds|pods|(?:^| )(?:auricular|auriculares|cascos|audifonos|headphones?|headset|earphones?|ear|earbuds?|w[hfi] ?(?:c|xb|1000|h)?\\w*|tws|i\\d{1,2}s?|qc ?\\d\\d|quietcomfort|studio ?\\d|solo ?\\d|powerbeats|beats|elite|evolve|talk|momentum|cx|hd ?\\d{3}\\w*|major|minor|motif|monitor ii|enco|freebuds|freelace|qcy|haylou|tozo|tune ?\\w*|tour|live ?\\w*|wave|vibe|endurance|reflect|life|liberty|space (?:one|q\\d+|nc)|p\\d\\di?|air ?\\d?|openrun|aeropex|shokz|xm\\d)(?: |$)")
    private val SALA = Regex("(?:^| )(?:tv|television|tele|bravia|soundbar|barra de sonido|sound bar|speaker|altavoz|altavoces|bafle|parlante|bocina|flip|go|charge|xtreme|clip|boombox|partybox|pulse|echo|alexa|dot|sonos|roam|move|homepod|google home|home mini|nest|chromecast|fire|soundlink|soundtouch|soundcore|motion|boom|megaboom|wonderboom|emberton|stanmore|acton|woburn|kilburn|middleton|willen|xboom|srs|xsound|tribit|bang olufsen|beosound|denon|yamaha|onkyo|equipo|hi ?fi|portable)(?: |\\d|$)|^\\[tv\\]")

    /**
     * Qué es: [Con.MOVIL], [Con.AURICULARES], [Con.COCHE] o [Con.ALTAVOZ]; null, un Bluetooth que por su nombre no se sabe. [tipo], el de
     * Android (AudioDeviceInfo); [coche], el móvil está en modo coche; [dichos], los que ya le has dicho qué son, por su nombre.
     */
    fun clase(tipo: Int, nombre: String, coche: Boolean = false, dichos: Map<String, String> = emptyMap()): String? {
        if (tipo in DEL_MOVIL) return Con.MOVIL
        dichos[nombre]?.let { return it }
        if (coche || tipo in DE_COCHE) return Con.COCHE
        val n = nombre.lowercase().replace(Regex("[_/+&().,'’-]"), " ").replace(Regex("\\s+"), " ").trim()
        // (lo que es de cabeza lo dice casi siempre su nombre: «Soundcore Life» son auriculares y «Soundcore Motion», un altavoz)
        if (CABEZA.containsMatchIn(n) && !Regex("(?:^| )(?:car|soundlink|motion|echo)(?: |$)").containsMatchIn(n)) return Con.AURICULARES
        if (COCHE.containsMatchIn(n)) return Con.COCHE
        if (SALA.containsMatchIn(n)) return Con.ALTAVOZ
        if (tipo in DE_CABEZA) return Con.AURICULARES
        if (tipo in DE_SALA) return Con.ALTAVOZ
        return null
    }
    /** Cómo se dice («el coche», «unos auriculares»…). */
    fun dice(c: String): String = when (c) { Con.COCHE -> "el coche"; Con.AURICULARES -> "auriculares"; Con.ALTAVOZ -> "un altavoz"; else -> "el altavoz del móvil" }
    fun enEl(c: String): String = when (c) { Con.COCHE -> "en el coche"; Con.AURICULARES -> "con auriculares"; Con.ALTAVOZ -> "en un altavoz"; else -> "con el altavoz del móvil" }
}
