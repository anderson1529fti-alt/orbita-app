// 9.0 beta 3 · los nombres con acentos que Android lee mal (Acentos.kt): «LÃ¡mpara de escritorio» vuelve a ser «Lámpara de escritorio»

import java.nio.charset.Charset

fun pruebaAcentos() {
    fun es(a: Any?, b: Any?) = mira("$b", a == b, a)
    val win = Charset.forName("windows-1252"); val lat = Charsets.ISO_8859_1
    // cómo lo lee mal Android: cada letra con acento son dos (o tres) números, y saca una letra de cada uno. (Los cinco números que Windows no usa los deja como están)
    fun rota(s: String, c: Charset = win): String = s.toByteArray(Charsets.UTF_8).joinToString("") { b -> val n = b.toInt() and 255; if (c == win && n in setOf(0x81, 0x8d, 0x8f, 0x90, 0x9d)) n.toChar().toString() else String(byteArrayOf(b), c) }

    es(rota("Lámpara de escritorio"), "LÃ¡mpara de escritorio")          // (tal como salió en el Android de pruebas)
    es(Acentos.lee("LÃ¡mpara de escritorio"), "Lámpara de escritorio")
    val bien = listOf("Corazón sin cara", "CORAZÓN SIN CARA", "El niño del año", "Ñandú", "¿Quién será?", "¡Ay, mamá!", "Mañana será otro día", "AQUÍ Y ALLÁ", "Demà, allà", "Déjà vu", "São Paulo", "NÃO", "CORAÇÃO", "Für Elise",
        "Motörhead", "Sigur Rós", "Björk", "Beyoncé", "“Comillas” y más…", "En vivo – 2004", "Don’t stop", "Ça va", "Łódź", "Şarkı", "București", "Кино", "Ωmega", "東京", "사랑", "Fuego 🔥", "10 € — «así»")
    for (b in bien) {
        es(Acentos.lee(rota(b)), b); es(Acentos.lee(rota(b, lat)), b)
        es(Acentos.lee(rota(rota(b))), b)                                  // (estropeado dos veces: el archivo ya venía mal)
        mira("«$b», que está bien, se queda igual", Acentos.lee(b) === b)
    }
    // las que llevan letras parecidas a las rotas, pero están bien
    for (b in listOf("", "Faros", "Pulso (Remix) [2004]", "BEYONCÉ’S", "CAFÉ…", "¿QUÉ…?", "OLÉ—OLÉ", "ADIÓS…", "AMÓ…", "PERÚ…", "ASÍ…", "Ã", "Ã a", "JOÃO & MÃE", "L’ÊTRE", "À «bout»", "Â", "MENÚ™")) mira("«$b» se queda igual", Acentos.lee(b) == b)
    // si solo una parte está rota, no se toca: no se sabe qué es
    es(Acentos.lee("LÃ¡mpara – Ñandú"), "LÃ¡mpara – Ñandú")

    // lo escuchado con el nombre roto cuenta con el bueno, y una copia de antes encuentra su canción
    val e = Escucha.from(mapOf("ts" to 1_700_000_000_000L, "id" to "dev:5", "sec" to 100, "pct" to .9, "title" to "LÃ¡mpara", "artist" to "JosÃ© Vela"))!!
    es(e.title + " · " + e.artist, "Lámpara · José Vela")
    es(Reconoce.casa(listOf(Reconoce.Ficha("dev:20", "LÃ¡mpara", "JosÃ© Vela", 200.0)), listOf(Reconoce.Ficha("dev:31", "Lámpara", "José Vela", 200.4)), ::clave), mapOf("dev:20" to "dev:31"))
    es(Reconoce.vuelven(listOf(Reconoce.Ficha("dev:20", "LÃ¡mpara", "JosÃ© Vela")), listOf(Reconoce.Ficha("dev:31", "Lámpara", "José Vela", 200.4)), ::clave), mapOf("dev:20" to "dev:31"))
    // y no cuesta nada: sesenta mil nombres
    val muchos = List(60000) { if (it % 40 == 0) "CanciÃ³n $it" else "Canción número $it de la lista" }; muchos.forEach { Acentos.lee(it) }
    val t0 = System.nanoTime(); val n = muchos.count { Acentos.lee(it).startsWith("Canción") }; val ms = (System.nanoTime() - t0) / 1e6
    mira("sesenta mil nombres, en menos de 60 ms", n == 60000 && ms < 60, "$n, ${Math.round(ms)} ms")
}
