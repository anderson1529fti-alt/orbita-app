package __PACKAGE__

/*
 * 9.0 beta 3 · Lo que se le pide a la memoria de Nova: «pon lo que escuchaba en verano», «¿cuántas veces he puesto esta?», «¿qué te
 * pedí ayer?», «mi parte favorita», «esto es el coche»… Aquí solo se entiende la frase (ya sin tildes ni mayúsculas); la respuesta la da
 * [Recordar]. Lo que no es de la memoria («pon música de verano», «algo para la noche») devuelve null y sigue su camino de siempre.
 */
object Pregunta {
    enum class Que { PON, QUE, ARTISTAS, VECES, CUANTO, PRIMERA, ULTIMA, GUSTOS, NUEVAS, DETRAS, PEDI, BUSCO, PARTE, PON_PARTE, CON_QUE, APARATO, HICE, SOBRE, DATO, OLVIDA }
    /** Qué se pide, de qué rato, [de] qué canción o artista («esta», la que suena) y algo más ([extra]). */
    class P(val que: Que, val rato: Rato? = null, val de: String = "", val extra: String = "")

    /** Lo que se dice para que lo ponga. */
    private const val PON = "(?:(?:vuelve a )?(?:pon(?:er|me|nos|melo|lo)?|reproduce|reproduceme)|quiero (?:oir|escuchar|volver a (?:oir|escuchar|poner))|sigue con|repite)(?: otra vez| de nuevo)?"
    /** Escuchar, en todas sus formas de pasado y de costumbre. */
    private const val OIR = "(?:escuchaba|escuche|escucho|he escuchado|estaba escuchando|estuve escuchando|he estado escuchando|suelo escuchar|solia escuchar|oia|oi|oigo|he oido|estaba oyendo|suelo oir|ponia|puse|pongo|he puesto|suelo poner|solia poner|estuve poniendo|sonaba|sono|sonaron|suena|ha sonado|han sonado|ha estado sonando)"
    private val COLA = Regex("^(?:la |el )?(?:cancion |tema |artista |grupo |cantante )?(?:de |a |que se llama |llamada )?")
    /** El nombre que queda: «a Rosalía», «la canción Bailando», «esta» → limpio. */
    private fun nombre(s: String): String {
        var x = s.trim(); if (Regex("^(?:a |de )?(?:est[aeo]|es[aeo]|la que suena|lo que suena)(?: cancion| tema| artista| grupo)?$").matches(x)) return "esta"
        x = x.replace(Regex("^(?:a|de|del|con) (?=.)"), "").replace(Regex("^(?:la cancion|el tema|la de|el artista|la artista|el grupo|la banda) (?=.)"), "").replace(COLA, "").replace(Regex(" (?:contigo|yo|mas|musica|por favor)$"), "").trim()
        return if (Regex("^(?:la|el|lo|las|los|musica|yo|mas|canciones|la musica|algo|nada)?$").matches(x)) "" else x
    }

    fun lee(q0: String, cuando: (String) -> Cuando.Hallado?): P? {
        val q = q0.replace(Regex("^(?:oye |a ver |y |dime |cuentame |sabes |me dices |recuerdame )+(?=.)"), "").replace(Regex("(?: por favor| porfa)$"), "").trim()
        fun g(re: String) = Regex(re).find(q)
        if (g("^que h?e escuchado este ano$") != null) return null   // (eso es «Tu año», que lo cuenta entero: [Recap])
        // ---- olvida…
        g("^(?:olvida|olvidate de|borra|elimina|quita) (?:lo que (?:he buscado|busque|estuve buscando)|mis busquedas|las busquedas|el historial de busquedas)(.*)$")?.let { return P(Que.OLVIDA, cuando(it.groupValues[1].trim())?.rato, extra = "busca") }
        g("^(?:olvida|olvidate de|borra|elimina) (?:lo que te (?:he pedido|pedi|suelo pedir)|mis peticiones)(.*)$")?.let { return P(Que.OLVIDA, cuando(it.groupValues[1].trim())?.rato, extra = "pide") }
        g("^(?:olvida|olvidate de|borra|elimina) (?:lo que (?:mas )?$OIR|lo|la musica|las canciones)( .+)$")?.let { m -> val h = cuando(m.groupValues[1].trim()) ?: return@let; if (nombre(h.resto).isEmpty()) return P(Que.OLVIDA, h.rato, extra = "escuchas") }
        // ---- con qué se oye
        g("^(?:ahora )?(?:(?:est[oae]|esos?|estos|estas) )?(no )?(?:es|son) (?:el |la |los |las |mi |mis |un |una |unos )?(?:altavoz del |equipo del |manos libres del )?(coche|carro|auto|furgoneta|camion|auriculares|cascos|audifonos|altavoz|bafle|parlante|bocina|tele|television)$")?.let { return P(Que.APARATO, extra = (if (it.groupValues[1].isNotEmpty()) "no " else "") + cosa(it.groupValues[2])) }
        g("^(?:ya )?(?:estoy|voy) (?:en|con) (?:el |los |mi |mis )?(coche|carro|auto|furgoneta|camion|auriculares|cascos|audifonos)$")?.let { return P(Que.APARATO, extra = cosa(it.groupValues[1])) }
        if (g("^(?:con que|donde|en que aparato) (?:suelo escuchar|escucho|oigo|pongo)(?: yo)?(?: mas)?(?: la)?(?: musica| mi musica)?(?: mas)?$") != null) return P(Que.CON_QUE)
        // ---- tu parte favorita
        val parte = "(?:mi parte (?:favorita|preferida)|la parte que (?:mas|siempre) (?:me gusta|repito)|la parte que (?:repito|me gusta) (?:siempre|mas)|que parte (?:repito|me gusta) mas|mi trozo favorito|mi momento favorito)"
        g("^(?:$PON|salta a|ve a|vete a|llevame a) (?:a )?$parte(.*)$")?.let { return P(Que.PON_PARTE, de = nombre(it.groupValues[1]).ifEmpty { "esta" }) }
        g("^(?:cual es )?$parte(.*)$")?.let { return P(Que.PARTE, de = nombre(it.groupValues[1]).ifEmpty { "esta" }) }
        // ---- lo que le has contado
        g("^(?:cuando (?:es|cae) mi cumple(?:anos)?|que dia (?:es mi cumple(?:anos)?|cumplo anos))$")?.let { return P(Que.DATO, extra = "cumple") }
        g("^(?:donde vivo|en que ciudad vivo|de donde soy)$")?.let { return P(Que.DATO, extra = if (q.startsWith("de donde")) "de" else "vive") }
        g("^(?:en que|de que|donde) trabajo$")?.let { return P(Que.DATO, extra = "trabajo") }; g("^que estudio$")?.let { return P(Que.DATO, extra = "estudia") }
        g("^(?:cuantos anos tengo|que edad tengo)$")?.let { return P(Que.DATO, extra = "edad") }
        g("^(?:cual|quien) es mi (cancion|artista|grupo|cantante|banda|disco|estilo|genero) (?:favorit|preferid)[oa]$")?.let { return P(Que.DATO, extra = "favorita " + it.groupValues[1]) }
        g("^(?:que sabes|que recuerdas|te acuerdas|que tienes apuntado) (?:de|sobre) (mi .+|mis .+)$")?.let { return P(Que.SOBRE, de = it.groupValues[1]) }
        g("^(?:te acuerdas de )?(?:lo )?que te (?:conte|dije|he contado|he dicho) (?:de|del|sobre) (?:el |la |los |las )?(.+)$")?.let { return P(Que.SOBRE, de = it.groupValues[1]) }
        // ---- lo que has buscado y lo que le has pedido
        g("^(?:(?:que|cuales) (?:he buscado|busque|estuve buscando|suelo buscar|busco)|(?:cuales son )?mis (?:ultimas )?busquedas|(?:que|cual) (?:es|fue) lo (?:ultimo|que mas) que? ?(?:he buscado|busque|busco)|lo (?:ultimo )?que (?:he buscado|busque))(.*)$")?.let { return P(Que.BUSCO, cuando(it.groupValues[1].trim())?.rato) }
        g("^(?:$PON) (?:a hacer )?lo (?:mismo )?que te (?:pedi|he pedido|suelo pedir)(.*)$")?.let { m -> return P(Que.PON, cuando(m.groupValues[1].trim())?.rato, extra = "pedido") }
        g("^que (?:es lo que )?(?:mas )?te (?:pedi|he pedido|suelo pedir|pido|pedia)(.*)$")?.let { m -> val h = cuando(m.groupValues[1].trim()); if (h != null || Regex("(?:^| )(?:mas|suelo|pido)(?: |$)").containsMatchIn(q)) return P(Que.PEDI, h?.rato) }
        // ---- lo que has hecho con ella
        if (g("^(?:cual (?:es|ha sido|fue)|dime) mi (?:mejor nota|record)(?: (?:de|en el|del|en) karaoke| cantando)?$") != null) return P(Que.HICE, extra = "nota")
        g("^(?:que|cuant[oa]s) (?:karaokes?|canciones|veces)? ?(?:he (?:cantado|hecho)|cante|hice)(.*)$")?.let { m -> if (q.contains("karaoke") || q.contains("cant")) { val x = m.groupValues[1].replace(Regex("^ (?:en el )?karaoke"), ""); if (Regex("(?:karaoke|cantado|cante)").containsMatchIn(q)) return P(Que.HICE, cuando(x.trim())?.rato, extra = "karaoke") } }
        g("^(?:que|cuant[oa]s) (remix(?:es)?|remezclas?|mezclas?|mashups?|sesiones)(?: de dj)? (?:he hecho|hice|he guardado|te he pedido|has hecho|hemos hecho)(.*)$")?.let { m -> val k = m.groupValues[1]; return P(Que.HICE, cuando(m.groupValues[2].trim())?.rato, extra = if (k.startsWith("rem")) "remix" else if (k.startsWith("mash")) "mashup" else "mezcla") }
        // ---- gustos y novedades
        g("^(?:(?:como|en que) )?(?:han? cambiado|cambio|cambiaron)(?: mucho)? (?:mis gustos|mi musica|mi gusto|lo que escucho)(.*)$")?.let { return P(Que.GUSTOS, cuando(it.groupValues[1].trim())?.rato) }
        g("^(?:que me gustaba|cuales eran mis gustos|como eran mis gustos)(.*)$")?.let { return P(Que.GUSTOS, cuando(it.groupValues[1].trim())?.rato) }
        g("^(?:que|cuantas) (?:canciones nuevas|musica nueva|artistas nuevos|cosas nuevas)?(?: ?)(?:he descubierto|descubri|he conocido|(?<=nuev[oa]s? )(?:he escuchado|escuche|he oido))(.*)$")?.let { return P(Que.NUEVAS, cuando(it.groupValues[1].trim())?.rato) }
        g("^(?:que|cual) (?:cancion )?(?:pongo|suelo poner|escucho|suelo escuchar) (?:despues|detras) de (.+)$")?.let { return P(Que.DETRAS, de = nombre(it.groupValues[1]).ifEmpty { "esta" }) }
        // ---- la primera y la última vez
        if (g("^(?:cual (?:fue|es)|que) la primera cancion que (?:escuche|puse|oi|sono)(?: contigo| en orbita| aqui)?$") != null) return P(Que.PRIMERA)
        g("^cuando fue la primera vez que $OIR (.+)$")?.let { return P(Que.PRIMERA, de = nombre(it.groupValues[1])) }
        g("^(?:cuando|que dia) (?:escuche|puse|oi) (.+) por primera vez$")?.let { return P(Que.PRIMERA, de = nombre(it.groupValues[1])) }
        g("^(?:cuando (?:descubri|conoci|empece a (?:escuchar|oir))|desde cuando (?:escucho|pongo|oigo|conozco)) (.+)$")?.let { return P(Que.PRIMERA, de = nombre(it.groupValues[1])) }
        g("^cuando fue la ultima vez que $OIR (.+)$")?.let { return P(Que.ULTIMA, de = nombre(it.groupValues[1])) }
        g("^(?:cuando|que dia) (?:escuche|puse|oi) (.+) por ultima vez$")?.let { return P(Que.ULTIMA, de = nombre(it.groupValues[1])) }
        g("^(?:hace cuanto|cuanto hace|cuanto tiempo hace|desde cuando) que no $OIR (.+)$")?.let { return P(Que.ULTIMA, de = nombre(it.groupValues[1])) }
        // ---- cuántas veces, cuánto rato
        if (g("^cuantas veces (?:la|lo) $OIR$") != null) return P(Que.VECES, de = "esta")
        g("^cuantas veces $OIR (.+)$")?.let { m -> val h = cuando(m.groupValues[1]); val n = nombre(h?.resto ?: m.groupValues[1]); if (n.isNotEmpty()) return P(Que.VECES, h?.rato, n) }
        g("^cuant[oa]s (canciones|temas) $OIR(.*)$")?.let { m -> val h = cuando(m.groupValues[2].trim()); return P(Que.CUANTO, h?.rato, nombre(h?.resto ?: m.groupValues[2]), "canciones") }
        g("^cuant(?:o tiempo|o|as horas|os minutos)(?: de musica| de)? (?:$OIR|llevo)(.*)$")?.let { m -> val h = cuando(m.groupValues[1].trim()); return P(Que.CUANTO, h?.rato, nombre((h?.resto ?: m.groupValues[1]).replace(Regex("(?:^| )(?:escuchando|escuchad[oa]|musica)(?= |$)"), ""))) }
        // ---- pon lo que escuchaba…
        pon(q, cuando)?.let { return it }
        // ---- qué escuchaba, a quién
        que(q, cuando)?.let { return it }
        return null
    }

    private val ES_UN = Regex("^(?:(?:pues|si|es|son|el|la|los|las|mi|mis|un|una|unos|en|con) )*(coche|carro|auto|furgoneta|camion|auriculares|cascos|audifonos|altavoz|bafle|parlante|bocina|tele|television)(?: (?:de|del|inalambricos|bluetooth)(?: .*)?)?$")
    /** Lo que es un aparato, dicho a secas («el coche», «mis cascos») porque se lo acaba de preguntar; null, si habla de otra cosa. */
    fun esUn(q: String): String? = ES_UN.find(q)?.let { cosa(it.groupValues[1]) }
    private fun cosa(s: String): String = when (s) { "coche", "carro", "auto", "furgoneta", "camion" -> Con.COCHE; "auriculares", "cascos", "audifonos" -> Con.AURICULARES; else -> Con.ALTAVOZ }

    /** «Una mezcla de lo que escuchaba en verano» es «pon lo que escuchaba en verano». */
    private val UNA_MEZCLA = Regex("^(?:(?:hazme|haz|preparame|prepara|creame|crea|ponme|pon|quiero|dame) )?una (?:mezcla|lista|playlist|sesion) (?:de|con) (?=(?:lo|la|las|los|mis?) )")
    /** Lo que se pone de la memoria: tiene que nombrar lo que escuchabas («lo que…», «lo de…», «mis canciones de…»), no un tipo de música. */
    private fun pon(q0: String, cuando: (String) -> Cuando.Hallado?): P? {
        val q = UNA_MEZCLA.replace(q0, "pon "); val m = Regex("^(?:$PON )?(.+)$").find(q) ?: return null; val manda = Regex("^$PON ").containsMatchIn(q); val x = m.groupValues[1]
        if (Regex("^(?:lo|la musica|las canciones|mis canciones|mi musica|las) de siempre$").matches(x)) return P(Que.PON, extra = "siempre")
        if (!manda && !x.startsWith("lo de ") && !x.startsWith("lo del ")) return null
        if (Regex("^(?:lo ultimo que (?:escuche|puse|he escuchado|he puesto|sono|oi)|lo que estaba (?:escuchando|sonando|oyendo|puesto)(?: antes)?|lo que (?:escuchaba|sonaba|ponia) antes de cerrar|lo de antes)$").matches(x)) return P(Que.PON, extra = "ultimo")
        // «lo que [más] escuchaba [de Rosalía] en verano»
        Regex("^(?:lo|la musica|las canciones|canciones|los temas|la cancion)(?: de (.+?))? que (?:yo )?(mas )?(?:(me (?:pusiste|has puesto|ponias|pusieron))|(descubri|he descubierto)|$OIR)(?: yo)?(?: mas)?( .*)?$").find(x)?.let { r ->
            val t = r.groupValues[5].trim(); val h = cuando(t); val n = nombre(r.groupValues[1].ifEmpty { h?.resto ?: t }); val extra = if (r.groupValues[3].isNotEmpty()) "nova" else if (r.groupValues[4].isNotEmpty()) "nuevas" else ""
            return if (h == null && n.isEmpty() && extra.isEmpty() && !Regex("(?:^| )(?:mas|suelo)(?: |$)").containsMatchIn(x)) null else P(Que.PON, h?.rato, n, extra)
        }
        // «mis canciones más escuchadas [de este año]»
        Regex("^(?:lo|mis canciones|las canciones|mi musica|los temas) mas (?:escuchad[oa]s?|oid[oa]s?|puest[oa]s?)( .*)?$").find(x)?.let { r -> val h = cuando(r.groupValues[1].trim()); return P(Que.PON, h?.rato, nombre(h?.resto ?: r.groupValues[1])) }
        // «lo de anoche», «mis canciones del verano», «mi música del coche»: si no queda nada más por decir
        Regex("^(?:lo|mis canciones|mi musica|mis temas|la musica que escucho)( (?:de|del|en|con|por) .+)$").find(x)?.let { r -> val h = cuando(r.groupValues[1].trim()) ?: return null; return if (nombre(h.resto).isEmpty()) P(Que.PON, h.rato) else null }
        return null
    }

    /** «¿Qué escuchaba en verano?», «¿cuál fue mi canción del año pasado?», «¿a quién escucho más?». */
    private fun que(q: String, cuando: (String) -> Cuando.Hallado?): P? {
        fun fin(que: Que, t: String, extra: String = "", sola: Boolean = false): P? {
            val h = cuando(t.trim()); val n = nombre((h?.resto ?: t).replace(Regex("(?:^| )mas(?= |$)"), " ")); return if (h == null && !sola && n.isEmpty()) null else P(que, h?.rato, n, extra)
        }
        val mas = Regex("(?:^| )(?:mas|suelo|solia)(?: |$)").containsMatchIn(q)
        Regex("^cual(?:es)? (?:es|fue|era|ha sido|son|eran|fueron) (?:mis?|las?|los) (cancion|canciones|tema|temas|artistas?|cantantes?|grupos?)(?: (?:mas escuchad[oa]s?|mas puest[oa]s?|que mas $OIR|que $OIR mas))?( .*)?$").find(q)?.let { r ->
            val k = r.groupValues[1]; val una = k in listOf("cancion", "tema", "artista", "cantante", "grupo"); val t = r.groupValues[2]; val h = cuando(t.trim()); if (h == null && !mas) return null
            return P(if (Regex("^(?:artista|cantante|grupo)").containsMatchIn(k)) Que.ARTISTAS else Que.QUE, h?.rato, nombre(h?.resto ?: t), if (una) "una" else "")
        }
        Regex("^(?:que (?:artistas?|cantantes?|grupos?)|a (?:quien|quienes|que artistas?|que cantantes?|que grupos?)) (?:mas )?$OIR( .*)?$").find(q)?.let { return fin(Que.ARTISTAS, it.groupValues[1], sola = mas) }
        Regex("^(?:(?:te acuerdas de |que es |que fue )?lo que|que(?: (?:musica|canciones|cancion|temas|cosas))?) (?:yo )?(?:mas )?$OIR(?: yo)?( .*)?$").find(q)?.let { r ->
            // («qué suena», «qué pongo hoy»: eso no pregunta por lo de antes)
            if (Regex("^que (?:(?:cancion|tema|musica) )?(?:suena|pongo|oigo)(?: hoy| ahora(?: mismo)?| despues| luego| a continuacion| esta (?:noche|tarde|manana)| yo)?$").matches(q) || q == "que escucho" || q == "que escucho hoy" || q == "que escucho ahora") return null
            return fin(Que.QUE, r.groupValues[1], sola = mas)
        }
        return null
    }
}
