// 9.0 beta 3 · Prueba en el ordenador de lo que Nova entiende cuando se le pregunta por lo que recuerda (Pregunta.kt): qué se le pide,
// de qué canción o artista y de qué rato. Lo que no es de la memoria («pon música de verano», «qué hora es»…) no lo toca.

private val YA = ms(2026, 12, 23, 21)
private fun lee(q: String): Pregunta.P? = Pregunta.lee(q) { Cuando.busca(it, YA, MADRID, false, 10 to 3, ms(2024, 3, 1)) }
private fun va(q: String, que: Pregunta.Que, rato: String = "", de: String = "", extra: String = "") {
    val p = lee(q)
    mira("«$q» → $que${if (de.isNotEmpty()) " de «$de»" else ""}${if (rato.isNotEmpty()) ", $rato" else ""}${if (extra.isNotEmpty()) " ($extra)" else ""}",
        p != null && p.que == que && (p.rato?.dice ?: "") == rato && p.de == de && p.extra == extra, p?.let { "${it.que} de «${it.de}» rato «${it.rato?.dice ?: ""}» extra «${it.extra}»" } ?: "nada")
}

fun pruebaPregunta() {
    // ---- pon…
    for (q in listOf("pon lo que escuchaba en verano", "ponme lo que mas escuchaba en verano", "quiero oir lo que escuchaba en verano", "pon las canciones que escuchaba en verano", "ponme la musica que oia en verano",
        "pon lo del verano", "pon mis canciones del verano", "vuelve a poner lo que ponia en verano", "reproduce lo que mas sonaba en verano", "ponme lo que escuchaba yo en verano")) va(q, Pregunta.Que.PON, "en verano")
    va("pon lo de anoche", Pregunta.Que.PON, "anoche"); va("lo de ayer", Pregunta.Que.PON, "ayer"); va("vuelve a poner lo de ayer", Pregunta.Que.PON, "ayer"); va("ponme otra vez lo de esta manana", Pregunta.Que.PON, "esta mañana")
    va("pon lo del coche", Pregunta.Que.PON, "en el coche"); va("ponme mi musica del coche", Pregunta.Que.PON, "en el coche"); va("pon lo que escucho en el coche", Pregunta.Que.PON, "en el coche")
    va("ponme lo que suelo escuchar los domingos", Pregunta.Que.PON, "los domingos"); va("pon lo que escucho por las noches", Pregunta.Que.PON, "por la noche"); va("pon lo que escuchaba hace un ano", Pregunta.Que.PON, "hace un año")
    va("hazme una mezcla de lo que escuchaba en verano", Pregunta.Que.PON, "en verano"); va("una mezcla con lo que mas he escuchado este ano", Pregunta.Que.PON, "este año"); va("hazme una lista con mis canciones mas escuchadas", Pregunta.Que.PON); va("ponme una mezcla de lo que escucho en el coche", Pregunta.Que.PON, "en el coche")
    va("pon lo que escuchaba de rosalia en verano", Pregunta.Que.PON, "en verano", "rosalia"); va("ponme lo de estopa que escuchaba en verano", Pregunta.Que.PON, "en verano", "estopa")
    va("pon lo que mas he escuchado este ano", Pregunta.Que.PON, "este año"); va("pon lo que mas escucho", Pregunta.Que.PON); va("ponme mis canciones mas escuchadas", Pregunta.Que.PON); va("pon lo mas escuchado del mes pasado", Pregunta.Que.PON, "el mes pasado")
    va("pon lo de siempre", Pregunta.Que.PON, extra = "siempre"); va("lo de siempre", Pregunta.Que.PON, extra = "siempre"); va("ponme mis canciones de siempre", Pregunta.Que.PON, extra = "siempre")
    va("pon lo ultimo que escuche", Pregunta.Que.PON, extra = "ultimo"); va("pon lo que estaba escuchando antes", Pregunta.Que.PON, extra = "ultimo"); va("sigue con lo que estaba escuchando", Pregunta.Que.PON, extra = "ultimo")
    va("pon lo que me pusiste ayer", Pregunta.Que.PON, "ayer", extra = "nova"); va("pon lo que descubri en verano", Pregunta.Que.PON, "en verano", extra = "nuevas"); va("ponme lo que he descubierto este mes", Pregunta.Que.PON, "este mes", extra = "nuevas")
    va("repite lo que te pedi ayer", Pregunta.Que.PON, "ayer", extra = "pedido"); va("pon lo que te pedi anoche", Pregunta.Que.PON, "anoche", extra = "pedido")
    // ---- qué…
    for (q in listOf("que escuchaba en verano", "que musica escuchaba en verano", "que canciones ponia en verano", "que oia en verano", "que estuve escuchando en verano", "que es lo que mas escuchaba en verano", "que sonaba en verano", "cuales eran mis canciones en verano",
        "dime que escuchaba en verano", "te acuerdas de lo que escuchaba en verano", "que cancion escuchaba mas en verano")) va(q, Pregunta.Que.QUE, "en verano")
    va("que he escuchado hoy", Pregunta.Que.QUE, "hoy"); va("que sono anoche", Pregunta.Que.QUE, "anoche"); va("que canciones puse ayer", Pregunta.Que.QUE, "ayer"); va("que escuche ayer por la tarde", Pregunta.Que.QUE, "ayer por la tarde")
    va("que escucho en el coche", Pregunta.Que.QUE, "en el coche"); va("que suelo escuchar los domingos", Pregunta.Que.QUE, "los domingos"); va("que escucho mas", Pregunta.Que.QUE); va("cual es mi cancion mas escuchada", Pregunta.Que.QUE, extra = "una"); va("cual fue mi cancion del verano", Pregunta.Que.QUE, "en verano", extra = "una")
    va("cual es la cancion que mas he escuchado", Pregunta.Que.QUE, extra = "una"); va("que he escuchado de rosalia este mes", Pregunta.Que.QUE, "este mes", "rosalia")
    va("que artistas escuchaba en verano", Pregunta.Que.ARTISTAS, "en verano"); va("a quien escuchaba en verano", Pregunta.Que.ARTISTAS, "en verano"); va("cual es mi artista mas escuchado", Pregunta.Que.ARTISTAS, extra = "una"); va("cual fue mi artista del ano pasado", Pregunta.Que.ARTISTAS, "el año pasado", extra = "una"); va("a quien escucho mas", Pregunta.Que.ARTISTAS)
    // ---- cuántas veces, cuánto
    va("cuantas veces he escuchado despecha", Pregunta.Que.VECES, de = "despecha"); va("cuantas veces he puesto a rosalia este mes", Pregunta.Que.VECES, "este mes", "rosalia"); va("cuantas veces ha sonado esta cancion", Pregunta.Que.VECES, de = "esta"); va("cuantas veces he escuchado esta", Pregunta.Que.VECES, de = "esta"); va("cual es mi parte favorita", Pregunta.Que.PARTE, de = "esta"); va("pon lo de siempre", Pregunta.Que.PON, extra = "siempre"); va("olvida lo de ayer", Pregunta.Que.OLVIDA, "ayer", extra = "escuchas"); va("cuantas veces la he escuchado", Pregunta.Que.VECES, de = "esta")
    va("cuantas veces escuche la cancion bailando en verano", Pregunta.Que.VECES, "en verano", "bailando"); va("cuantas canciones escuche ayer", Pregunta.Que.CUANTO, "ayer", extra = "canciones"); va("cuanto he escuchado hoy", Pregunta.Que.CUANTO, "hoy")
    va("cuanto tiempo he escuchado musica esta semana", Pregunta.Que.CUANTO, "esta semana"); va("cuantas horas he escuchado a estopa", Pregunta.Que.CUANTO, de = "estopa"); va("cuantos minutos llevo hoy", Pregunta.Que.CUANTO, "hoy")
    // ---- la primera y la última vez
    for (q in listOf("cuando escuche despecha por primera vez", "cuando fue la primera vez que escuche despecha", "cuando descubri despecha", "desde cuando escucho despecha", "cuando conoci la cancion despecha")) va(q, Pregunta.Que.PRIMERA, de = "despecha")
    va("cual fue la primera cancion que escuche contigo", Pregunta.Que.PRIMERA); va("cuando empece a escuchar a rosalia", Pregunta.Que.PRIMERA, de = "rosalia")
    for (q in listOf("cuando fue la ultima vez que puse despecha", "cuando escuche despecha por ultima vez", "hace cuanto que no pongo despecha", "cuanto hace que no escucho despecha")) va(q, Pregunta.Que.ULTIMA, de = "despecha")
    // ---- gustos, novedades, lo que pones detrás
    va("como han cambiado mis gustos", Pregunta.Que.GUSTOS); va("como ha cambiado mi musica este ano", Pregunta.Que.GUSTOS, "este año"); va("han cambiado mis gustos desde el verano", Pregunta.Que.GUSTOS, "desde el verano"); va("que me gustaba antes", Pregunta.Que.GUSTOS, "antes")
    va("que he descubierto este mes", Pregunta.Que.NUEVAS, "este mes"); va("que canciones nuevas he escuchado este mes", Pregunta.Que.NUEVAS, "este mes")
    va("que pongo despues de despecha", Pregunta.Que.DETRAS, de = "despecha"); va("que suelo poner despues de esta", Pregunta.Que.DETRAS, de = "esta")
    // ---- lo que le pides y lo que buscas
    va("que te pedi ayer", Pregunta.Que.PEDI, "ayer"); va("que es lo que mas te pido", Pregunta.Que.PEDI); va("que te suelo pedir por la noche", Pregunta.Que.PEDI, "por la noche"); va("que te he pedido hoy", Pregunta.Que.PEDI, "hoy")
    va("que he buscado", Pregunta.Que.BUSCO); va("que busque ayer", Pregunta.Que.BUSCO, "ayer"); va("mis busquedas", Pregunta.Que.BUSCO); va("que fue lo ultimo que busque", Pregunta.Que.BUSCO); va("que estuve buscando la semana pasada", Pregunta.Que.BUSCO, "la semana pasada")
    // ---- tu parte favorita
    va("cual es mi parte favorita", Pregunta.Que.PARTE, de = "esta"); va("cual es mi parte favorita de despecha", Pregunta.Que.PARTE, de = "despecha"); va("que parte repito mas de esta cancion", Pregunta.Que.PARTE, de = "esta")
    va("pon mi parte favorita", Pregunta.Que.PON_PARTE, de = "esta"); va("salta a mi parte favorita", Pregunta.Que.PON_PARTE, de = "esta"); va("ponme mi parte favorita de despecha", Pregunta.Que.PON_PARTE, de = "despecha"); va("pon la parte que siempre repito", Pregunta.Que.PON_PARTE, de = "esta"); va("ve a la parte que mas me gusta", Pregunta.Que.PON_PARTE, de = "esta")
    // ---- con qué escuchas
    va("con que escucho musica", Pregunta.Que.CON_QUE); va("con que escucho mas la musica", Pregunta.Que.CON_QUE); va("donde escucho mas musica", Pregunta.Que.CON_QUE)
    va("esto es el coche", Pregunta.Que.APARATO, extra = "coche"); va("este es mi coche", Pregunta.Que.APARATO, extra = "coche"); va("estoy en el coche", Pregunta.Que.APARATO, extra = "coche"); va("esto son mis auriculares", Pregunta.Que.APARATO, extra = "auriculares"); va("esto es un altavoz", Pregunta.Que.APARATO, extra = "altavoz"); va("esto no es el coche", Pregunta.Que.APARATO, extra = "no coche")
    // ---- lo que has hecho
    va("que karaokes he hecho", Pregunta.Que.HICE, extra = "karaoke"); va("que canciones he cantado este mes", Pregunta.Que.HICE, "este mes", extra = "karaoke"); va("cual es mi mejor nota", Pregunta.Que.HICE, extra = "nota"); va("cual es mi mejor nota de karaoke", Pregunta.Que.HICE, extra = "nota"); va("cuantos remixes he hecho", Pregunta.Que.HICE, extra = "remix"); va("que mezclas de dj he hecho", Pregunta.Que.HICE, extra = "mezcla")
    // ---- lo que le has contado
    va("que sabes de mi hermana", Pregunta.Que.SOBRE, de = "mi hermana"); va("que te conte de mi hermana", Pregunta.Que.SOBRE, de = "mi hermana"); va("te acuerdas de lo que te dije del examen", Pregunta.Que.SOBRE, de = "examen")
    va("cuando es mi cumpleanos", Pregunta.Que.DATO, extra = "cumple"); va("donde vivo", Pregunta.Que.DATO, extra = "vive"); va("en que trabajo", Pregunta.Que.DATO, extra = "trabajo"); va("cuantos anos tengo", Pregunta.Que.DATO, extra = "edad"); va("cual es mi cancion favorita", Pregunta.Que.DATO, extra = "favorita cancion"); va("quien es mi artista favorito", Pregunta.Que.DATO, extra = "favorita artista")
    // ---- olvida
    va("olvida lo que he buscado", Pregunta.Que.OLVIDA, extra = "busca"); va("borra mis busquedas", Pregunta.Que.OLVIDA, extra = "busca"); va("olvida lo que te he pedido", Pregunta.Que.OLVIDA, extra = "pide"); va("olvida lo que te pedi ayer", Pregunta.Que.OLVIDA, "ayer", extra = "pide")
    va("olvida lo que escuche ayer", Pregunta.Que.OLVIDA, "ayer", extra = "escuchas"); va("borra lo que sono anoche", Pregunta.Que.OLVIDA, "anoche", extra = "escuchas"); va("olvida lo del coche", Pregunta.Que.OLVIDA, "en el coche", extra = "escuchas"); va("olvida lo de esta tarde", Pregunta.Que.OLVIDA, "esta tarde", extra = "escuchas")
    // (lo que se le contesta cuando pregunta qué es un aparato)
    va("es el coche", Pregunta.Que.APARATO, extra = "coche"); va("son mis auriculares", Pregunta.Que.APARATO, extra = "auriculares"); va("es un altavoz", Pregunta.Que.APARATO, extra = "altavoz"); va("no es el coche", Pregunta.Que.APARATO, extra = "no coche"); va("no son mis auriculares", Pregunta.Que.APARATO, extra = "no auriculares")
    // (y si lo dice a secas, porque se lo acaba de preguntar)
    for ((q, c) in listOf("el coche" to "coche", "coche" to "coche", "mis auriculares" to "auriculares", "unos cascos" to "auriculares", "un altavoz" to "altavoz", "el altavoz del salon" to "altavoz", "la tele" to "altavoz", "pues el coche" to "coche", "el coche de mi padre" to "coche", "en el coche" to "coche", "es mi coche" to "coche"))
        mira("«$q», cuando pregunta qué es: $c", Pregunta.esUn(q) == c, Pregunta.esUn(q))
    for (q in listOf("pon algo para el coche", "musica de coche", "no", "si", "que es eso", "pon rock", "ninguna de las tres")) mira("«$q» no dice qué es", Pregunta.esUn(q) == null, Pregunta.esUn(q))
    // ---- lo que NO es de la memoria
    for (q in listOf("pon musica de verano", "pon musica de navidad", "ponme algo de verano", "pon algo para la noche", "pon canciones de los 80", "pon lo nuevo de bad bunny", "pon lo mejor de estopa", "ponme a rosalia", "pon algo para el coche", "pon musica para conducir",
        "pon algo tranquilo por la noche", "cada noche ponme algo tranquilo", "los viernes por la noche al abrir pon modo fiesta", "no me pongas regueton por la manana", "me encanta el rap", "que hora es", "que suena", "que tiempo hace hoy", "que me recomiendas hoy", "que puedo escuchar hoy",
        "que me pones esta noche", "que pongo hoy", "que tal", "que sabes de rosalia", "que sabes de mi", "que te he pedido", "que recuerdas", "olvida todo", "olvida que vivo en lima", "busca despecha", "busca algo de verano", "despiertame manana a las ocho", "recuerda que manana tengo un examen", "hoy estoy triste", "ayer fue un mal dia",
        "ponme el estribillo de despecha", "salta al estribillo", "una hora de fiesta", "manana trabajo", "sesion de tarde", "pon la radio", "pon todas mis canciones", "pon mis favoritas", "la noche de anoche", "en verano hace calor", "quien canta", "de quien es esta", "a que hora sono la alarma", "pon verano azul", "cuantas canciones tengo",
        "que suena despues", "que suena luego", "hazme una mezcla de rock", "una mezcla con gasolina", "hazme una lista para correr", "una mezcla de verano", "una mezcla de lo que quieras", "que cancion suena despues", "que suena ahora", "que suena ahora mismo",
        "que he escuchado este ano", "mi ano en orbita", "resumen de mi ano"))   // (las tres últimas abren «Tu año», que lo cuenta entero)
        mira("«$q» no es de la memoria", lee(q) == null, lee(q)?.let { "${it.que} de «${it.de}» rato «${it.rato?.dice ?: ""}» extra «${it.extra}»" })
}
