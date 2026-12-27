// 9.0 beta 3 · Prueba en el ordenador de lo demás de la memoria sin límite: con qué se escucha (Aparatos), las partes que repites o te
// saltas (Partes) y las cosas con fecha que le cuentas (Citas).

fun pruebaAparatos() {
    fun c(tipo: Int, nombre: String, coche: Boolean = false, dichos: Map<String, String> = emptyMap()) = Aparatos.clase(tipo, nombre, coche, dichos)
    fun son(que: String?, vararg n: String) { for (x in n) mira("«$x» → ${que ?: "no se sabe: se pregunta"}", c(Aparatos.A2DP, x) == que, c(Aparatos.A2DP, x)) }
    mira("el altavoz del móvil → movil", c(2, "Redmi 15") == Con.MOVIL && c(1, "") == Con.MOVIL && c(24, "") == Con.MOVIL)
    mira("con cable, USB o audífonos → auriculares", listOf(3, 4, 22, 23, 26).all { c(it, "") == Con.AURICULARES })
    mira("la tele por HDMI, un equipo por cable o un altavoz BLE → altavoz", listOf(5, 6, 9, 10, 27, 29).all { c(it, "") == Con.ALTAVOZ })
    son(Con.AURICULARES, "Galaxy Buds2 Pro", "AirPods de Ana", "Carlos's AirPods", "WH-1000XM4", "LE_WF-1000XM5", "Redmi Buds 5", "JBL TUNE510BT", "JBL Wave Beam", "soundcore Life Q30", "Bose QC45", "Bose QuietComfort Ultra", "i7S TWS", "HUAWEI FreeBuds 5i", "Jabra Elite 75t", "Beats Studio3", "Marshall Major IV", "OPPO Enco Air", "Nothing Ear (2)", "HD 450BT", "MOMENTUM 4", "realme Buds Air 5", "CMF Buds Pro", "QCY-T13", "Auriculares de Leo")
    son(Con.ALTAVOZ, "JBL Flip 5", "JBL GO 3", "JBL Charge 4", "JBL PartyBox 110", "Echo Dot-4X1", "soundcore Motion+", "Sonos Roam", "Bose SoundLink Flex", "[TV] Samsung 7 Series", "LG-TV", "Xiaomi Soundbar", "Mi Portable BT Speaker", "Marshall Emberton", "UE BOOM 3", "Altavoz del salón", "SRS-XB13", "BRAVIA 4K", "LG XBOOM Go", "Google Home Mini", "Tribit XSound Go")
    son(Con.COCHE, "SEAT BT 1234", "My Volkswagen 4321", "VW PHONE", "BMW 12345", "Renault R-Link", "MY-CAR", "CAR MULTIMEDIA", "Ford SYNC", "Toyota Touch", "Uconnect", "Peugeot", "HYUNDAI", "KIA MOTORS", "MB Bluetooth", "Mercedes-Benz", "Audi MMI 1234", "SKODA BT", "CUPRA", "Dacia Media Nav", "Citroen", "NISSAN CONNECT", "Mazda", "HandsFreeLink", "Tesla Model 3", "Echo Auto", "Parrot CK3100", "Pioneer DEH-S320BT", "Android Auto", "Autoradio", "MINI 40123", "Opel IntelliLink", "Coche de Leo", "Fiat Blue&Me", "Volvo Car")
    // (el modelo de muchos coches se llama como unos auriculares: CX, i20, Air…: la marca del coche manda)
    son(Con.COCHE, "MAZDA CX-5", "Mazda CX-30", "Hyundai i20", "HYUNDAI i30 1234", "BMW i4", "BMW X1 M Sport", "Citroën C3", "CITROËN", "SEAT León", "ŠKODA", "Kia EV6", "Toyota C-HR", "Tesla Model Y", "Renault Clio", "CX-5", "CX-30", "Honda HR-V Elite", "Ford Tourneo", "Land Rover", "Range Rover Sport")
    son(Con.AURICULARES, "CX 400BT", "CX Plus True Wireless", "Sennheiser CX 150BT", "Parrot Zik 3", "i12", "i9s-TWS", "Porsche Design Headphones")
    son(null, "MI-XYZ123", "BT-2020", "OSCAR", "Carla", "T9", "")
    mira("si ya le has dicho qué es, eso manda", c(Aparatos.A2DP, "MI-XYZ123", false, mapOf("MI-XYZ123" to Con.COCHE)) == Con.COCHE && c(Aparatos.A2DP, "JBL Flip 5", false, mapOf("JBL Flip 5" to Con.COCHE)) == Con.COCHE)
    mira("con el móvil en modo coche, es el coche", c(Aparatos.A2DP, "MI-XYZ123", true) == Con.COCHE)
    mira("… también si Android dice que suena por el móvil (Android Auto lleva la música por su cuenta)", c(2, "Redmi 15", true) == Con.COCHE && c(25, "", true) == Con.COCHE)

    // con cada escucha se guarda lo que se vio, no lo que se creyó: si luego le dices qué es, cambia también lo de antes
    fun cr(tipo: Int, nombre: String, coche: Boolean = false) = Aparatos.cruda(tipo, nombre, coche)
    mira("lo que se sabe sin el nombre se guarda ya dicho", cr(2, "Redmi 15") == Con.MOVIL && cr(4, "") == Con.AURICULARES && cr(22, "Cable USB") == Con.AURICULARES && cr(9, "") == Con.ALTAVOZ && cr(21, "") == Con.COCHE && cr(23, "Audífono") == Con.AURICULARES)
    mira("un Bluetooth se guarda con su nombre", cr(8, "MI-XYZ123") == "bt8:MI-XYZ123" && cr(26, "Buds: los míos") == "bt26:Buds: los míos" && cr(8, "JBL Flip 5") == "bt8:JBL Flip 5", cr(26, "Buds: los míos"))
    mira("… y si no tiene nombre, con lo que diga su clase", cr(8, "") == "" && cr(8, "  ") == "" && cr(26, "") == Con.AURICULARES && cr(27, "") == Con.ALTAVOZ)
    mira("con Android Auto o en modo coche, el coche", cr(8, "MI-XYZ123", true) == Con.COCHE && cr(2, "", true) == Con.COCHE)
    mira("lo que no se sabe qué es (compartir pantalla) no se apunta", cr(25, "") == "")
    fun de(con: String, dichos: Map<String, String> = emptyMap()) = Aparatos.deCruda(con, dichos)
    mira("al leerlo, lo que ya estaba dicho se queda igual", Con.TODOS.all { de(it) == it } && de("") == "")
    mira("… y un Bluetooth es lo que diga su nombre", de("bt8:JBL Flip 5") == Con.ALTAVOZ && de("bt26:Buds: los míos") == Con.AURICULARES && de("bt8:SEAT BT 1234") == Con.COCHE && de("bt8:MI-XYZ123") == "")
    mira("… o lo que le hayas dicho tú", de("bt8:MI-XYZ123", mapOf("MI-XYZ123" to Con.COCHE)) == Con.COCHE && de("bt26:Buds: los míos", mapOf("Buds: los míos" to Con.ALTAVOZ)) == Con.ALTAVOZ)
    mira("algo raro no rompe nada", de("bt") == "" && de("btx:algo") == "" && de("nevera") == "")
    mira("y se sabe qué aparato era", Aparatos.deBt("bt26:Buds: los míos") == (26 to "Buds: los míos") && Aparatos.deBt("coche") == null && Aparatos.deBt("bt") == null)

    mira("en un Android de antes, si hay varios, manda el Bluetooth, luego el cable y al final el móvil", listOf(2, 1, 22, 8, 9).sortedBy { Aparatos.turno(it) } == listOf(8, 22, 9, 2, 1), listOf(2, 1, 22, 8, 9).sortedBy { Aparatos.turno(it) })

    // los aparatos con los que escuchas
    val hoy = ms(2026, 12, 23, 20); val DIA = 86_400_000L; val a = Aparato("MI-XYZ123")
    a.usa(8, 200.0, hoy - 3 * DIA); a.usa(8, 100.0, hoy - 2 * DIA)
    mira("cuenta cuánto lo usas, desde cuándo y hasta cuándo", a.n == 2 && a.sec == 300.0 && a.ts0 == hoy - 3 * DIA && a.ult == hoy - 2 * DIA && a.tipo == 8)
    mira("con dos canciones aún no pregunta", !Aparatos.duda(a, hoy)); a.usa(8, 190.0, hoy - DIA)
    mira("a la tercera sí: ese nombre no dice qué es", a.clase == "" && Aparatos.duda(a, hoy))
    mira("con una sola, si es larga (diez minutos), también", Aparatos.duda(Aparato("T9").also { it.usa(8, 700.0, hoy) }, hoy))
    mira("de lo que se sabe por el nombre no pregunta", !Aparatos.duda(Aparato("JBL Flip 5").also { x -> repeat(9) { x.usa(8, 200.0, hoy) } }, hoy) && Aparato("JBL Flip 5").clase == Con.ALTAVOZ)
    a.pregunta(hoy); mira("pregunta una vez, y no insiste", !Aparatos.duda(a, hoy + 1000) && !Aparatos.duda(a, hoy + 29 * DIA))
    mira("si no le contestas, otra al mes, y ya está", Aparatos.duda(a, hoy + 31 * DIA).also { a.pregunta(hoy + 31 * DIA) } && !Aparatos.duda(a, hoy + 400 * DIA))
    val b = Aparato.lee(a.nombre, a.guarda()); mira("guardado y vuelto a leer, igual", b != null && b.n == a.n && b.sec == a.sec && b.ts0 == a.ts0 && b.ult == a.ult && b.tipo == a.tipo && b.dicho == a.dicho && !Aparatos.duda(b, hoy + 400 * DIA) && b.guarda() == a.guarda())
    run { val x = Aparato("SEAT BT"); x.dicho = Aparato.NO; mira("«no, esto no es el coche»: deja de creer lo que decía el nombre", x.clase == "" && Aparato.lee("SEAT BT", x.guarda())!!.clase == "" && de("bt8:SEAT BT", mapOf("SEAT BT" to "")) == "") }
    a.dicho = Con.COCHE; mira("lo que le dices manda", a.clase == Con.COCHE && !Aparatos.duda(a, hoy + 900 * DIA) && Aparato.lee(a.nombre, a.guarda())!!.clase == Con.COCHE); mira("uno estropeado no rompe nada", Aparato.lee("x", "roto") == null)

    // si cambias a mitad de canción
    val r = Reparto(); mira("sin nada, no se sabe", r.mas() == "")
    r.suma("bt8:JBL Flip 5", 30.0); r.suma(Con.MOVIL, 50.0); r.suma("", 200.0); r.suma("bt8:JBL Flip 5", 40.0); mira("una canción cuenta con lo que más sonó", r.mas() == "bt8:JBL Flip 5", r.mas())
    r.limpia(); r.suma(Con.MOVIL, 1.0); mira("y la siguiente empieza de cero", r.mas() == Con.MOVIL)
}

fun pruebaPartes() {
    fun s(de: Double, a: Double, ts: Long) = Partes.Salto(de, a, ts)
    // arrastrar la barra son muchos saltos seguidos: cuenta uno, del principio al final
    val j = Partes.junta(listOf(s(60.0, 58.0, 1000), s(58.0, 52.0, 1400), s(52.0, 45.0, 2000), s(90.0, 45.0, 60_000)))
    mira("arrastrar la barra cuenta como un solo salto", j.size == 2 && j[0].de == 60.0 && j[0].a == 45.0 && j[1].de == 90.0, j.map { "${it.de}→${it.a}" })
    val p = Partes()
    repeat(3) { p.apunta(s(80.0, 60.0, 1000L + it * 100_000)) }
    mira("volver tres veces del 1:20 al 1:00: esa es la parte que repites", p.favorita(200.0)?.let { it.first == 60.0 && it.second == 80.0 } == true, p.favorita(200.0))
    p.apunta(s(83.0, 62.0, 900_000)); mira("… y otra casi igual la afina, no la cambia", p.favorita(200.0)?.let { it.first == 60.0 && it.second in 80.0..85.0 } == true, p.favorita(200.0))
    val q = Partes(); q.apunta(s(80.0, 60.0, 1)); mira("con una sola vez aún no se sabe", q.favorita(200.0) == null)
    val r = Partes(); repeat(4) { r.apunta(s(170.0, 0.0, it * 100_000L)) }; mira("volver a ponerla desde el principio no es una parte", r.favorita(200.0) == null, r.favorita(200.0))
    val t = Partes(); repeat(3) { t.apunta(s(2.0, 28.0, it * 100_000L)) }
    mira("saltarse siempre el principio: se sabe hasta dónde", t.saltada(200.0)?.let { it.first == 0.0 && it.second in 25.0..28.0 } == true, t.saltada(200.0)); mira("… y eso no es repetir", t.favorita(200.0) == null)
    val u = Partes.lee(Json.obj(Json.parse(Json.str(p.guarda())))!!); mira("guardada y vuelta a leer, igual", u.favorita(200.0) == p.favorita(200.0) && Json.str(u.guarda()) == Json.str(p.guarda()), Json.str(u.guarda()))
    val v = Partes(); v.apunta(s(50.0, 48.0, 1)); v.apunta(s(50.0, 48.0, 9_000_000)); mira("un toque de dos segundos no cuenta", v.favorita(200.0) == null && v.vacia)
}

fun pruebaCitas() {
    val ya = ms(2026, 12, 23, 21)
    fun d(y: Int, m: Int, d: Int) = ms(y, m, d, 0)
    fun va(q: String, dia: Long, que: String, tipo: String) { val c = Citas.lee(q, ya, MADRID); mira("«$q» → $que", c != null && c.dia == dia && c.que == que && c.tipo == tipo, c?.let { "${java.util.Date(it.dia)} «${it.que}» ${it.tipo}" } ?: "nada") }
    va("manana tengo un examen", d(2026, 12, 24), "tengo un examen", "suerte"); va("tengo un examen manana", d(2026, 12, 24), "tengo un examen", "suerte"); va("tengo examen de mates el viernes", d(2026, 12, 25), "tengo examen de mates", "suerte")
    va("pasado manana tengo una entrevista de trabajo", d(2026, 12, 25), "tengo una entrevista de trabajo", "suerte"); va("el 3 de enero me voy a londres", d(2027, 1, 3), "me voy a londres", "viaje"); va("el sabado es la boda de mi prima", d(2026, 12, 26), "es la boda de mi prima", "fiesta")
    va("el lunes que viene tengo dentista", d(2026, 12, 28), "tengo dentista", "salud"); va("dentro de tres dias es el cumpleanos de mi madre", d(2026, 12, 26), "es el cumpleanos de mi madre", "cumple"); va("en dos semanas me operan", d(2027, 1, 6), "me operan", "salud")
    va("el miercoles juego la final", d(2026, 12, 30), "juego la final", "deporte"); va("esta noche tengo una cena", d(2026, 12, 23), "tengo una cena", "fiesta"); va("el 15 tengo una reunion importante", d(2027, 1, 15), "tengo una reunion importante", "suerte")
    for (q in listOf("vivo en lima", "mi hermana se llama ana", "me gusta el rock por la manana", "los viernes salgo a correr", "manana", "tengo dos gatos", "el viernes")) mira("«$q» no es una cita", Citas.lee(q, ya, MADRID) == null, Citas.lee(q, ya, MADRID)?.que)
}
