import java.util.Random

/* 9.0 beta 3 · Lo que Nova contesta cuando le preguntas a su memoria ([Recordar]). */

private val YA3 = ms(2026, 12, 23, 18)
private class C(val id: String, val t: String, val a: String, val net: Boolean = false)
private val DESPECHA = C("d", "Despechá", "ROSALÍA"); private val BIZ = C("b", "Bizcochito", "ROSALÍA"); private val TITI = C("ti", "Tití Me Preguntó", "Bad Bunny"); private val OJITOS = C("o", "Ojitos Lindos", "Bad Bunny")
private val TARARA = C("e", "Tu calorro", "Estopa"); private val COCHE = C("co", "Rolling in the Deep", "Adele"); private val VIEJA = C("vi", "Borrada", "Los de Antes"); private val TUBO = C("yt:1", "Vídeo suelto", "Canal", true)
private val TODAS3 = listOf(DESPECHA, BIZ, TITI, OJITOS, TARARA, COCHE, VIEJA, TUBO)

/** Una vida inventada: en verano de 2026, reguetón (Despechá la que más); en otoño, Estopa; en el coche, Adele; y lo de ayer. */
private fun vida(): List<Escucha> {
    val l = ArrayList<Escucha>(); fun p(c: C, ts: Long, sec: Double = 180.0, con: String = "movil", src: String = "library", el: Boolean = false) {
        val k = java.util.Calendar.getInstance(MADRID).also { it.timeInMillis = ts }
        l.add(Escucha(ts, c.id, sec, if (sec >= 170) 0.95 else 0.2, sec < 60, k.get(java.util.Calendar.HOUR_OF_DAY), k.get(java.util.Calendar.DAY_OF_WEEK) - 1, src, c.t, c.a, c.net, con, el))
    }
    p(TARARA, ms(2025, 9, 1, 10))
    for (d in 1..28) { p(TARARA, ms(2025, 11, d, 20)); if (d % 2 == 0) p(VIEJA, ms(2025, 11, d, 20, 5)) }
    for (d in 1..30) { p(DESPECHA, ms(2026, 7, d, 17)); if (d % 2 == 0) p(TITI, ms(2026, 7, d, 17, 5)); if (d % 3 == 0) p(BIZ, ms(2026, 7, d, 17, 10)); if (d % 10 == 0) p(VIEJA, ms(2026, 7, d, 17, 15)); if (d % 15 == 0) p(TUBO, ms(2026, 7, d, 18)) }
    for (d in 1..20) { p(TARARA, ms(2026, 11, d, 21)); p(OJITOS, ms(2026, 11, d, 21, 5), src = "mix") }
    for (d in 1..10) p(COCHE, ms(2026, 12, d, 8), con = "coche")
    p(BIZ, ms(2026, 12, 22, 9), con = "auriculares", el = true); p(OJITOS, ms(2026, 12, 22, 9, 5), src = "mix", con = "auriculares"); p(BIZ, ms(2026, 12, 22, 22), con = "auriculares"); p(TITI, ms(2026, 12, 22, 22, 5), sec = 20.0, con = "auriculares")
    return l.sortedBy { it.ts }
}
private class F(ev: List<Escucha> = vida(), override val ahora: Long = YA3, val nombre: String = "", private val suena: C? = null) : Recordar.Fuente {
    val db = BaseFalsa(ev); override val h = historial(db, { ahora }).also { it.carga(); it.abre() }
    override val tz = MADRID; override val azar = Random(3)
    override fun norma(s: String) = clave(s); override fun artista(s: String) = clave(s)
    override fun hay(id: String) = id !in setOf("vi", "yt:1")
    override fun suena(): Recordar.Cual? = suena?.let { Recordar.Cual(it.id, it.t, it.a, 200.0) }
    override fun titulo(id: String): Recordar.Cual? = TODAS3.firstOrNull { it.id == id && hay(id) }?.let { Recordar.Cual(it.id, it.t, it.a, 200.0) }
    override fun enCasa(k: String): Recordar.Cual? = TODAS3.firstOrNull { hay(it.id) && clave(it.t) == k }?.let { Recordar.Cual(it.id, it.t, it.a, 200.0) }
    override fun genero(artista: String) = when (clave(artista)) { "rosalia", "bad bunny" -> "reguetón"; "estopa" -> "rumba"; "adele" -> "pop"; else -> "" }
    override val pide = Apuntes(MADRID) { _, _ -> }; override val busca = Apuntes(MADRID) { _, _ -> }
    val saltos = HashMap<String, Partes>(); override fun partes(id: String) = saltos[id]
    var obras = ArrayList<Obra>(); override fun hecho() = obras
    var datos = ArrayList<Map<String, Any?>>(); override fun datos() = datos
    var aparato: Recordar.Salida? = null; override fun salida() = aparato
}
private fun di(q: String, f: F = F()): Recordar.R { val p = Pregunta.lee(q) { Cuando.busca(it, f.ahora, MADRID, false, null, f.h.estreno()?.ts ?: 0) } ?: error("«$q» no es de la memoria"); return Recordar.contesta(p, f) }
private fun dice(q: String, vararg trozos: String, f: F = F(), ids: List<String>? = null, ya: Boolean? = null): Recordar.R {
    val r = di(q, f); val falta = trozos.filter { !r.texto.contains(it) }
    mira("«$q» → ${r.texto}", falta.isEmpty() && (ids == null || r.ids.toSet() == ids.toSet() && r.ids.size == ids.size) && (ya == null || r.ya == ya), "falta $falta · ids ${r.ids} · ya ${r.ya}"); return r
}

fun pruebaRecordar() {
    // ---- pon lo que escuchaba…
    val v = dice("pon lo que escuchaba en verano", "en verano", "«Despechá»", ids = listOf("d", "ti", "b"), ya = true)
    mira("la que más, entre las primeras; y la lista tiene nombre", "d" in v.ids.take(2) && v.lista == "En verano", "${v.ids} ${v.lista}")
    dice("pon lo de ayer", "ayer", ids = listOf("b", "o"), ya = true).also { mira("lo de ayer va en el orden en que sonó, sin repetir ni lo que saltaste", it.ids == listOf("b", "o"), it.ids) }
    dice("pon lo del coche", "en el coche", ids = listOf("co"), ya = true)
    dice("pon lo que me pusiste ayer", ids = listOf("o"), ya = true)
    dice("pon lo que descubri en verano", ids = listOf("d", "ti", "b"), ya = true)
    dice("pon lo que escuchaba de rosalia en verano", "ROSALÍA", ids = listOf("d", "b"), ya = true)
    dice("pon lo de siempre", ids = listOf("d", "e", "o", "ti", "b", "co"), ya = true)
    dice("pon lo que mas escucho", ya = true); dice("pon lo ultimo que escuche", ids = listOf("b"), ya = true)
    dice("pon lo que escuchaba en agosto", "agosto", ids = emptyList()).also { mira("si no hay nada, no pone nada", !it.ya && it.ids.isEmpty()) }
    dice("pon lo que escuchaba en verano de 2024", "1 de septiembre de 2025", ids = emptyList())
    run { val f = F(vida().filter { it.id == "vi" || it.ts > ms(2026, 12, 1) }); dice("pon lo que escuchaba en julio", "«Borrada»", "ya no", f = f, ids = emptyList()) }
    run { val f = F(); f.pide.apunta("algo para entrenar", "Algo para entrenar", ms(2026, 12, 22, 18)); f.pide.apunta("jazz", "Jazz", ms(2026, 12, 22, 19)); val r = dice("repite lo que te pedi ayer", f = f); mira("repite lo último que le pediste ayer", r.pide == "Jazz", r.pide) }

    // ---- qué escuchaba, a quién
    dice("que escuchaba en verano", "En verano", "«Despechá»", "30 veces", "«Tití Me Preguntó»", "¿Te las pongo?", ids = listOf("d", "ti", "b"), ya = false)
    dice("que he escuchado hoy", "hoy", "nada", ids = emptyList()); dice("que escucho en el coche", "En el coche", "«Rolling in the Deep»", ids = listOf("co"), ya = false)
    dice("cual fue mi cancion del verano", "«Despechá»", "ROSALÍA", "30 veces", "¿Te la pongo?", ids = listOf("d"), ya = false)
    dice("a quien escuchaba en verano", "En verano", "ROSALÍA", "Bad Bunny"); dice("cual es mi artista mas escuchado", "Estopa", "49 veces")
    // ---- cuántas veces, cuánto
    dice("cuantas veces he escuchado despecha", "«Despechá»", "30 veces"); dice("cuantas veces he escuchado esta cancion", "30 veces", f = F(suena = DESPECHA)); dice("cuantas veces he escuchado esta cancion", "no suena ninguna canción tuya")
    dice("cuantas veces he puesto a rosalia", "ROSALÍA", "42 veces"); dice("cuantas veces escuche despecha en noviembre", "en noviembre", "ninguna"); dice("cuantas veces he puesto lo que no existe", "no me suena")
    dice("cuantas veces he escuchado tu calorro de estopa", "«Tu calorro»", "49 veces")
    dice("cuantas canciones escuche ayer", "Ayer", "3 canciones"); dice("cuanto he escuchado hoy", "hoy", "nada"); dice("cuantas horas he escuchado a estopa", "Estopa", "2 horas y media")
    // ---- la primera y la última vez
    dice("cuando escuche despecha por primera vez", "«Despechá»", "1 de julio", "miércoles"); dice("cuando fue la ultima vez que puse despecha", "30 de julio", "hace casi 5 meses"); dice("cual fue la primera cancion que escuche contigo", "«Tu calorro»", "1 de septiembre de 2025")
    dice("hace cuanto que no pongo bizcochito", "ayer")
    // ---- gustos y novedades
    dice("como han cambiado mis gustos", "Hace un año", "Estopa", "en verano, a ROSALÍA", "ahora, a Bad Bunny"); dice("que he descubierto este mes", "«Rolling in the Deep»", "¿Te la pongo?", ids = listOf("co"), ya = false)
    run { val f = F(vida().filter { it.ts > ms(2026, 12, 15) }); dice("como han cambiado mis gustos", "poco", f = f) }
    dice("que pongo despues de despecha", "«Tití Me Preguntó»")
    // ---- lo que le pides y lo que buscas
    run {
        val f = F(); f.pide.apunta("algo para entrenar", "Algo para entrenar", ms(2026, 12, 22, 18)); f.pide.apunta("jazz", "jazz", ms(2026, 12, 22, 19)); for (i in 1..4) f.pide.apunta("algo tranquilo", "algo tranquilo", ms(2026, 12, i, 23)); f.busca.apunta("quevedo", "Quevedo", ms(2026, 12, 22, 10)); f.busca.apunta("jazz fm", "Jazz FM", ms(2026, 12, 20, 10))
        dice("que te pedi ayer", "Ayer", "«Algo para entrenar»", "«jazz»", f = f); dice("que es lo que mas te pido", "«algo tranquilo»", "4 veces", f = f); dice("que te pedi el lunes", "nada", f = f)
        dice("que he buscado", "«Quevedo»", "«Jazz FM»", f = f); dice("que busque ayer", "«Quevedo»", f = f).also { mira("y no lo de antes", !it.texto.contains("Jazz")) }
        dice("que he buscado", "nada")
    }
    // ---- tu parte favorita
    run {
        val f = F(suena = DESPECHA); val p = Partes(); for (i in 1..3) p.apunta(Partes.Salto(80.0, 50.0, ms(2026, 7, i))); f.saltos["d"] = p
        dice("cual es mi parte favorita", "0:50", "1:20", f = f).also { mira("ofrece ponerla", it.parte == 50.0 && it.ids == listOf("d") && !it.ya, "${it.parte} ${it.ids} ${it.ya}") }
        dice("pon mi parte favorita", f = f).also { mira("la pone", it.parte == 50.0 && it.ids == listOf("d") && it.ya, "${it.parte} ${it.ids} ${it.ya}") }; dice("cual es mi parte favorita de bizcochito", "Bizcochito", "todavía", f = f)
    }
    // ---- con qué escuchas
    dice("con que escucho musica", "coche", "auriculares")
    run {
        val f = F(); f.aparato = Recordar.Salida("MAZDA", "", true); dice("esto es el coche", "MAZDA", "coche", f = f).also { mira("lo apunta", it.aparato == "coche") }
        f.aparato = Recordar.Salida("", "movil", false); dice("esto es el coche", "conect", f = f).also { mira("por el altavoz del móvil, no", it.aparato.isEmpty()) }
        f.aparato = Recordar.Salida("MAZDA", "coche", true); dice("esto no es el coche", f = f).also { mira("y si no lo es, lo olvida", it.aparato == "?", it.aparato) }
        f.aparato = null; dice("esto es el coche", f = f).also { mira("sin nada conectado, tampoco", it.aparato.isEmpty()) }
        f.aparato = Recordar.Salida("", "coche", false); dice("esto es el coche", "ya lo sé", "en el coche", f = f).also { mira("con Android Auto ya lo sabe", it.aparato.isEmpty(), it.aparato) }
        f.aparato = Recordar.Salida("", "auriculares", false); dice("estos son mis auriculares", "ya lo sé", "con auriculares", f = f); dice("esto es el coche", "conect", f = f)
    }
    // ---- lo que has hecho
    run {
        val f = F(); f.obras.addAll(listOf(Obra(ms(2026, 11, 2, 21), "remix", "Fiesta total", listOf("d", "b")), Obra(ms(2026, 12, 1, 20), "karaoke", "Bizcochito", listOf("b"), 91.0), Obra(ms(2026, 12, 20, 22), "karaoke", "Despechá", listOf("d"), 84.0)))
        dice("que karaokes he hecho", "2 karaokes", "«Despechá»", "«Bizcochito»", f = f); dice("cual es mi mejor nota", "91", "«Bizcochito»", f = f); dice("cuantos remixes he hecho", "un remix", "«Fiesta total»", f = f); dice("que canciones he cantado este mes", "2", f = f); dice("cuantos mashups he hecho", "ningún", f = f)
    }
    // ---- lo que le has contado
    run {
        val f = F(); f.datos.addAll(listOf(mapOf("id" to "1", "k" to "dato", "t" to "Mi hermana se casa en junio", "ts" to ms(2026, 5, 3)), mapOf("id" to "2", "k" to "cumple", "t" to "Tu cumpleaños es el 3 de mayo", "v" to "3 de mayo", "ts" to ms(2026, 5, 3)), mapOf("id" to "3", "k" to "dato", "t" to "Mañana tengo un examen de física", "ts" to ms(2026, 12, 1))))
        dice("que sabes de mi hermana", "«Mi hermana se casa en junio»", f = f); dice("te acuerdas de lo que te dije del examen", "examen de física", f = f); dice("que sabes de mi perro", "recuerda que", f = f); dice("cuando es mi cumpleanos", "3 de mayo", f = f); dice("donde vivo", "no me lo has", f = f)
        // (lo que aún no sabe, dicho como se dice)
        for ((que, como) in listOf("cancion" to "canción favorita", "artista" to "artista favorito", "grupo" to "grupo favorito", "cantante" to "cantante favorito", "banda" to "banda favorita", "disco" to "disco favorito", "estilo" to "estilo favorito", "genero" to "género favorito"))
            dice("cual es mi $que ${if (que == "cancion" || que == "banda") "favorita" else "favorito"}", "«mi $como es…»", f = f)
    }
    // ---- olvida
    dice("olvida lo que escuche ayer", "ayer", "4 escuchas", "¿").also { mira("pide permiso antes de borrar", it.olvida == "escuchas" && it.rato != null && !it.ya, it.olvida) }
    dice("olvida lo que escucho en el coche", "en el coche", "10 escuchas").also { mira("lo de una costumbre, también", it.olvida == "escuchas" && it.rato?.con == "coche", it.olvida) }
    dice("olvida lo que escucho en el coche", "15 escuchas", f = F((1..5).map { Escucha(ms(2024, 3, it, 8), "co", 180.0, .95, false, 8, 1, "library", COCHE.t, COCHE.a, false, "coche") } + vida())).also { mira("… y cuenta también las de hace años, que son las que se borran", it.olvida == "escuchas", it.olvida) }
    dice("olvida lo que he buscado", "nada").also { mira("si no hay nada que olvidar, no pregunta", it.olvida.isEmpty()) }
    run { val f = F(); f.busca.apunta("quevedo", "Quevedo", ms(2026, 12, 22, 10)); dice("olvida lo que he buscado", "¿", f = f).also { mira("lo de buscar, también", it.olvida == "busca") } }
    // ---- lo que se contesta a lo que ofrece
    run {
        val pon = Recordar.R("¿Te las pongo?", listOf("a")); val borra = Recordar.R("¿Lo olvido?", olvida = "escuchas")
        for (q in listOf("ponlas", "ponmelas", "si ponlas", "venga ponmelas", "ponla", "ponlo", "pues ponlas", "reproducelas", "ponlas todas", "pon eso", "quiero oirlas", "si ponmela por favor")) mira("«$q»: que las ponga", Recordar.responde(q, pon) == 1, Recordar.responde(q, pon))
        for (q in listOf("olvidalas", "borralas", "borralo", "si olvidalo", "si borralas", "olvidalo todo", "si olvidalas todas", "eliminalas", "borralo todo")) mira("«$q»: que lo olvide", Recordar.responde(q, borra) == 1, Recordar.responde(q, borra))
        mira("«olvídalo», a secas, no se sabe: pregunta otra vez", Recordar.responde("olvidalo", borra) == 2, Recordar.responde("olvidalo", borra))
        for (q in listOf("pon rock", "que suena", "ponlas mas alto", "borra mi nombre", "olvida que vivo en lima", "si", "no")) mira("«$q» no lo contesta la memoria", Recordar.responde(q, pon) == 0 && Recordar.responde(q, borra) == 0, listOf(Recordar.responde(q, pon), Recordar.responde(q, borra)))
        mira("«ponlas» no vale para borrar, ni «bórralas» para poner", Recordar.responde("ponlas", borra) == 0 && Recordar.responde("borralas", pon) == 0 && Recordar.responde("olvidalo", pon) == 0)
    }
    // ---- sin escuchas
    run { val f = F(emptyList()); for (q in listOf("pon lo de siempre", "que escuchaba en verano", "cuantas veces he escuchado despecha", "cual es mi artista mas escuchado", "con que escucho musica", "como han cambiado mis gustos", "cual fue la primera cancion que escuche contigo", "pon lo ultimo que escuche", "que he descubierto este mes")) { val r = di(q, f); mira("recién instalada, «$q» → ${r.texto}", r.texto.length > 10 && r.ids.isEmpty() && !r.ya, r.ids) } }

    // ---- cómo se dicen las cosas
    mira("segundos dichos", listOf(40.0 to "menos de un minuto", 60.0 to "un minuto", 600.0 to "10 minutos", 3600.0 to "una hora", 5400.0 to "una hora y media", 9000.0 to "2 horas y media", 36000.0 to "10 horas", 7500.0 to "2 horas").all { (s, t) -> Recordar.rato(s) == t }, listOf(40.0, 60.0, 600.0, 3600.0, 5400.0, 9000.0, 36000.0, 7500.0).map { Recordar.rato(it) })
    mira("hace cuánto", listOf(ms(2026, 12, 23, 9) to "hoy", ms(2026, 12, 22, 9) to "ayer", ms(2026, 12, 20) to "hace 3 días", ms(2026, 12, 9) to "hace 2 semanas", ms(2026, 11, 20) to "hace un mes", ms(2026, 6, 24) to "hace medio año", ms(2025, 12, 20) to "hace un año", ms(2024, 12, 20) to "hace 2 años").all { (t, s) -> Recordar.hace(t, YA3, MADRID) == s },
        listOf(ms(2026, 12, 23, 9), ms(2026, 12, 22, 9), ms(2026, 12, 20), ms(2026, 12, 9), ms(2026, 11, 20), ms(2026, 6, 24), ms(2025, 12, 20), ms(2024, 12, 20)).map { Recordar.hace(it, YA3, MADRID) })

    // ---- lo que propone ella: lo que no parabas de poner hace un tiempo y has dejado
    fun temas(n: Int, k: Int) = (0 until n).map { C("$k-$it", "Tema $k $it", "Quien ${it % 3}") }
    fun pone(l: List<C>, hace: Int, dias: Int, con: String = "movil") = (0 until dias).flatMap { d -> l.mapIndexed { i, c -> val ts = YA3 - (hace - d) * 86_400_000L + i * 240_000L; Escucha(ts, c.id, 180.0, .95, false, 18, 1, "library", c.t, c.a, false, con) } }
    val anio = temas(6, 1); val mes = temas(6, 2); val hoy = temas(6, 3); val pone1 = pone(anio, 370, 9); val pone2 = pone(mes, 40, 9); val pone3 = pone(hoy, 12, 11)
    fun antes(l: List<Escucha>) = Recordar.deAntes(F(l.sortedBy { it.ts }))
    antes(pone1 + pone2 + pone3).let { mira("propone lo de hace un año, por estas fechas", it?.titulo == "Hace un año" && it.ids.toSet() == anio.map { x -> x.id }.toSet() && "Hace un año" in it.dice, "${it?.titulo} ${it?.ids}") }
    antes(pone2 + pone3).let { mira("si no llega tan atrás, lo de hace un mes", it?.titulo == "Hace un mes" && it.ids.toSet() == mes.map { x -> x.id }.toSet(), "${it?.titulo} ${it?.ids}") }
    mira("lo que sigues poniendo no hace falta recordarlo", antes(pone(anio, 370, 9) + pone(anio, 12, 9)) == null, antes(pone(anio, 370, 9) + pone(anio, 12, 9))?.ids)
    mira("con cuatro días de música no propone nada", antes(pone3) == null); mira("ni con una canción suelta de hace un año", antes(pone(temas(2, 5), 370, 9) + pone3) == null)

    // ---- y lo que se le puede pedir
    fun vienen(l: List<Escucha>, con: String = "movil") = F(l.sortedBy { it.ts }).let { Recordar.vienen(it.h.cuenta(0), con, YA3) }
    mira("al principio no propone nada de su memoria", vienen(pone(hoy, 3, 2)).isEmpty(), vienen(pone(hoy, 3, 2)))
    val larga = pone1 + pone2 + pone3 + pone(temas(4, 6), 20, 9, "coche"); val v1 = vienen(larga, "coche"); val v2 = vienen(larga)
    mira("en el coche, lo primero, lo del coche", v1.firstOrNull() == "Pon lo del coche", v1); mira("en casa, no", v2.none { "coche" in it }, v2); mira("y lo de hace un año", v2.any { "hace un año" in it }, v2)
    mira("si solo llega a unos meses, lo de hace un mes", vienen(pone2 + pone3).let { x -> x.any { "hace un mes" in it } && x.none { "año" in it } }, vienen(pone2 + pone3))
    for (t in (v1 + v2 + vienen(pone(mes, 120, 9) + pone2 + pone3)).distinct()) { val p = Pregunta.lee(clave(t)) { Cuando.busca(it, YA3, MADRID, false, null, ms(2025, 9, 1)) }; mira("«$t» lo entiende ella misma", p?.que == Pregunta.Que.PON, p?.que) }
}
