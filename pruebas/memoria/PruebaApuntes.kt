import java.util.Calendar

/* 9.0 beta 3 · Lo que le pides, lo que buscas y lo que haces con Nova ([Apuntes], [Obra]). */

private val HOY3 = ms(2026, 12, 23, 18)
private fun caja(m: java.util.TreeMap<String, String> = java.util.TreeMap()) = Apuntes(MADRID) { k, v -> if (v == null) m.remove(k) else m[k] = v }.also { it.lee(m.toList()) }

fun pruebaApuntes() {
    val m = java.util.TreeMap<String, String>(); val a = caja(m)
    // tres semanas entrenando a las 18 h, y cosas sueltas
    for (d in 1..20) a.apunta("algo para entrenar", "Algo para entrenar", ms(2026, 12, d, 18, d % 10))
    a.apunta("algo para entrenar", "algo para entrenar", ms(2026, 12, 21, 18, 5))
    for (d in listOf(3, 9, 15)) a.apunta("musica tranquila", "Música tranquila", ms(2026, 12, d, 23))
    a.apunta("pon a rosalia", "pon a Rosalía", ms(2026, 12, 22, 12)); a.apunta("jazz", "jazz", ms(2026, 12, 22, 19)); a.apunta("algo de rock", "algo de rock", ms(2026, 12, 23, 9))
    mira("cada cosa se guarda una vez, con cuántas", m.size == 5 && a.de("algo para entrenar")!!.n == 21, "${m.size} ${a.de("algo para entrenar")?.n}")
    mira("se queda con cómo lo dijiste la última vez", a.de("algo para entrenar")!!.t == "algo para entrenar")
    mira("las últimas, de la más nueva a la más antigua", a.ultimas(3).map { it.k } == listOf("algo de rock", "jazz", "pon a rosalia"), a.ultimas(3).map { it.k })
    mira("lo que más", a.masVeces(2).map { it.k } == listOf("algo para entrenar", "musica tranquila"), a.masVeces(2).map { it.k })
    mira("lo de una vez no es lo que más", a.masVeces(10).size == 2, a.masVeces(10).map { it.k })
    mira("a las 18 h, lo de entrenar", a.aEstaHora(HOY3, 3).map { it.k } == listOf("algo para entrenar"), a.aEstaHora(HOY3, 3).map { it.k })
    mira("a las 17 h también (una hora antes)", a.aEstaHora(ms(2026, 12, 23, 17), 3).map { it.k } == listOf("algo para entrenar"))
    mira("a las 23 h y a medianoche, lo tranquilo", a.aEstaHora(ms(2026, 12, 23, 23, 30), 3).map { it.k } == listOf("musica tranquila") && a.aEstaHora(ms(2026, 12, 24, 0, 10), 3).map { it.k } == listOf("musica tranquila"))
    mira("a las 6 de la mañana, nada", a.aEstaHora(ms(2026, 12, 23, 6), 3).isEmpty())
    run {   // cinco veces, pero la misma tarde: eso no es una costumbre
        val b = caja(); for (i in 0..4) b.apunta("reggae", "reggae", ms(2026, 12, 20, 18, i * 5)); mira("cinco veces la misma tarde no es una costumbre", b.aEstaHora(HOY3, 3).isEmpty())
        val c = caja(); for (i in 0..9) c.apunta("salsa", "salsa", ms(2025, 3, 1 + i, 18)); mira("ni lo que dejaste de pedir hace más de un año", c.aEstaHora(HOY3, 3).isEmpty())
    }
    val r = a.entre(ms(2026, 12, 22, 0), ms(2026, 12, 23, 0))
    mira("lo de ayer, en el orden en que lo pediste", r.map { it.second.k } == listOf("pon a rosalia", "jazz"), r.map { it.second.k })
    val b = caja(java.util.TreeMap(m)); mira("guardado y vuelto a leer, igual", b.masVeces(9).map { it.k + it.n } == a.masVeces(9).map { it.k + it.n } && b.ultimas(9).map { it.k } == a.ultimas(9).map { it.k } && b.aEstaHora(HOY3, 3).map { it.k } == listOf("algo para entrenar"))
    mira("olvidar uno", run { a.olvida("jazz"); a.de("jazz") == null && "jazz" !in m })
    mira("olvidar un rato: lo de ese rato deja de contar", run { val n = a.olvida(ms(2026, 12, 21, 0), ms(2026, 12, 23, 0)); n == 2 && a.de("pon a rosalia") == null && a.de("algo para entrenar")!!.n == 20 && a.entre(ms(2026, 12, 21, 0), ms(2026, 12, 23, 0)).isEmpty() }, a.ultimas(9).map { it.k + it.n })
    mira("olvidarlo todo", run { a.olvidaTodo(); m.isEmpty() && a.ultimas(9).isEmpty() })
    run {   // una costumbre: solo lo de esas horas o esos días
        val c = caja(); for (d in 1..8) { c.apunta("jazz", "Jazz", ms(2026, 12, d, 23)); c.apunta("salsa", "Salsa", ms(2026, 12, d, 11)) }; c.apunta("jazz", "Jazz", ms(2026, 12, 9, 12))
        val n = c.olvida(Rato(0, HOY3, "por las noches", intArrayOf(20, 5))); mira("olvidar lo de las noches deja lo de las mañanas", n == 1 && c.de("jazz")!!.n == 1 && c.de("salsa")!!.n == 8, "$n ${c.de("jazz")?.n} ${c.de("salsa")?.n}")
        val k = c.olvida(Rato(ms(2026, 12, 8, 0), ms(2026, 12, 10, 0), "esos dos días")); mira("… y un rato del calendario, por fechas", k == 2 && c.de("jazz") == null && c.de("salsa")!!.n == 7, "$k ${c.de("salsa")?.n}")
    }
    run {   // muchas: no pesa
        val x = java.util.TreeMap<String, String>(); val g = caja(x); val t = System.nanoTime(); for (i in 0 until 20000) g.apunta("cosa ${i % 5000}", "Cosa ${i % 5000}", ms(2024, 1, 1) + i * 3_600_000L); val t1 = System.nanoTime(); val l = caja(java.util.TreeMap(x)); val t2 = System.nanoTime()
        mira("veinte mil peticiones, sin perder ninguna", l.de("cosa 7")!!.n == 4 && x.size == 5000); println("      20000 peticiones (5000 distintas): apuntarlas ${(t1 - t) / 1_000_000} ms, leerlas ${(t2 - t1) / 1_000_000} ms, ${x.values.sumOf { it.length } / 1024} KB")
    }
    // un año entero de la misma cosa: solo se guardan las últimas fechas, pero se cuentan todas
    run { val x = java.util.TreeMap<String, String>(); val g = caja(x); for (d in 0 until 365) g.apunta("lo de siempre", "lo de siempre", ms(2025, 12, 23, 8) + d * 86_400_000L); mira("un año de lo mismo ocupa como una semana", g.de("lo de siempre")!!.n == 365 && x.values.first().length < 420, x.values.first().length) }

    // ---- qué se apunta de lo que le dices (lo que es una orden suelta, o cosas tuyas, no)
    for (q in listOf("algo para entrenar", "pon a rosalia", "musica tranquila para estudiar", "canciones de los 80", "hazme una mezcla de fiesta", "pon la radio", "que tiempo hace", "hablame de queen", "una hora de reggaeton", "jazz", "apagate en 30 minutos", "despiertame a las 7", "hazme un remix de regueton", "otra noche de fiesta", "mas musica de los 80"))
        mira("«$q» se apunta", Apuntes.vale(q))
    for (q in listOf("pausa", "siguiente", "para", "sigue", "sube el volumen", "volumen al 40", "si", "no", "vale", "gracias", "hola", "me gusta", "otra", "que te pedi ayer", "pon lo que te pedi ayer", "ponme lo mismo que te pedi anoche", "repite lo que te pedi", "olvida lo que he buscado", "que suena", "quien canta", "ayuda", "me llamo ana", "vivo en lima", "a", ""))
        mira("«$q» no se apunta", !Apuntes.vale(q))
    // (lo que depende de lo que sonaba o de lo que se acababa de pedir, dicho otro día no significa nada)
    for (q in listOf("mas como esta", "mas parecidas a esta", "algo parecido", "otra mezcla", "hazme otra", "hazme otra mezcla", "ponme otra", "otra igual", "otra mezcla parecida", "mas de este artista", "pon mas canciones de este grupo", "otra de ella", "mas de lo mismo", "repite la mezcla", "mas movida", "un poco mas tranquila", "que no se acabe", "hazla sin fin", "despues pon la bachata", "quita a bad bunny", "nada de regueton"))
        mira("«$q» no se apunta", !Apuntes.vale(q))

    // ---- lo que has hecho con ella
    val o = listOf(Obra(ms(2026, 12, 20, 22), "karaoke", "Despechá", listOf("d"), 8.4), Obra(ms(2026, 11, 2, 21), "remix", "Remix de fiesta", listOf("a", "b", "c")), Obra(ms(2026, 12, 1, 20), "karaoke", "Bailando", listOf("b"), 9.1))
    val o2 = o.map { Obra.lee(it.clave, it.guarda())!! }
    mira("lo hecho, guardado y vuelto a leer", o2.zip(o).all { (x, y) -> x.ts == y.ts && x.que == y.que && x.titulo == y.titulo && x.ids == y.ids && x.nota == y.nota }, o2.map { "${it.ts} ${it.que} ${it.titulo} ${it.ids} ${it.nota}" })
    mira("sus claves van por fecha", o.sortedBy { it.clave }.map { it.ts } == o.map { it.ts }.sorted())
    mira("dos cosas a la vez no se pisan", Obra(5, "remix", "a", listOf("1")).clave != Obra(5, "karaoke", "a", listOf("1")).clave)
}
