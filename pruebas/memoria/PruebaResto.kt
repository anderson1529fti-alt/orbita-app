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
    son(null, "MI-XYZ123", "BT-2020", "OSCAR", "Carla", "T9", "")
    mira("si ya le has dicho qué es, eso manda", c(Aparatos.A2DP, "MI-XYZ123", false, mapOf("MI-XYZ123" to Con.COCHE)) == Con.COCHE && c(Aparatos.A2DP, "JBL Flip 5", false, mapOf("JBL Flip 5" to Con.COCHE)) == Con.COCHE)
    mira("con el móvil en modo coche, es el coche", c(Aparatos.A2DP, "MI-XYZ123", true) == Con.COCHE)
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
    val ex = Citas.lee("manana tengo un examen", ya, MADRID)!!
    mira("ese día te desea suerte", Citas.saluda(ex.tipo, "un examen", 0)?.contains("examen") == true, Citas.saluda(ex.tipo, "un examen", 0)); mira("… al siguiente te pregunta", Citas.saluda(ex.tipo, "un examen", 1)?.startsWith("¿") == true, Citas.saluda(ex.tipo, "un examen", 1)); mira("… y luego, nada", Citas.saluda(ex.tipo, "un examen", 2) == null && Citas.saluda(ex.tipo, "un examen", -1) == null)
}
