// 9.0 · Prueba en el ordenador de los Ajustes nuevos: el buscador (AjustesBusca.kt), que cada cosa que encuentra tiene su
// mando en la pantalla, y que ninguno de los ajustes de antes se ha quedado fuera.
// Uso: pruebas/ajustes/ajustes.sh
import AjustesBusca.Mando
import AjustesBusca.Pan
import AjustesBusca.Seccion
import java.io.File

var fallos = 0; var van = 0
fun mira(que: String, ok: Boolean, dato: Any? = "") { van++; if (!ok) fallos++; println((if (ok) "BIEN  " else "MAL   ") + que + (if (ok) "" else "  → $dato")) }

internal val MAPA = listOf(
    Seccion("son", "Sonido", "", listOf(
        Pan("entre", "Entre canciones", "fundido transición crossfade", listOf(Mando("entre.estilo", "", "mezcla fundido transicion") { listOf("Automática", "DJ", "Fundido", "Eco") }, Mando("entre.dura", "Duración del cruce", "segundos largo corto"), Mando("entre.largas", "Mezclas largas"))),
        Pan("eq", "Ecualizador", "graves agudos bajos", listOf(Mando("eq.ajuste", "") { listOf("Normal", "Más graves", "Más voz", "Altavoz del móvil") })),
        Pan("vol", "Volumen", "", listOf(Mando("vol.igual", "Volumen igualado"), Mando("vol.directo", "Sonido directo"))))),
    Seccion("nov", "Nova", "dj", listOf(
        Pan("habla", "Cuándo presenta", "hablar radio", listOf(Mando("habla.cuando", "") { listOf("Todas", "Solo al empezar") })),
        Pan("voz", "Su voz", "presentadora", listOf(Mando("voz.estilo", "Estilo") { listOf("Radio", "DJ") }, Mando("voz.vel", "Velocidad", "rápida despacio"), Mando("voz.tono", "Tono"))))),
    Seccion("des", "Despertador", "alarma", listOf(
        Pan("hora", "Hora", "días", emptyList()),
        Pan("suena", "Con qué te despierta", "música volumen", listOf(Mando("suena.musica", "") { listOf("Suave", "Tus favoritas") }, Mando("suena.minimo", "Volumen mínimo")))))
)
internal val S = AjustesBusca.sitios(MAPA)
fun nombres(q: String) = AjustesBusca.busca(q, S).map { it.nombre }
internal fun primero(q: String) = AjustesBusca.busca(q, S).firstOrNull()

fun busca() {
    mira("con «vo», lo mismo y en el mismo orden que en la maqueta", nombres("vo") == listOf("Volumen", "Volumen igualado", "Volumen mínimo", "Su voz", "Más voz", "Altavoz del móvil", "Tus favoritas", "Con qué te despierta"), nombres("vo"))
    mira("con una letra aún no busca", nombres("v").isEmpty() && nombres(" v ").isEmpty() && nombres("").isEmpty(), nombres("v"))
    mira("da igual si se escribe con tildes o en mayúsculas", nombres("MUSICA").isNotEmpty() && nombres("MUSICA") == nombres("música"), nombres("MUSICA"))
    mira("el nombre exacto va el primero, y el apartado antes que lo de dentro", primero("nova")?.let { it.sec == "nov" && it.peso == 0 } == true, nombres("nova"))
    mira("una opción lleva al mando donde está", primero("fundido")?.let { it.ancla == "entre.estilo" && it.nombre == "Fundido" && it.pan == "entre" && it.sec == "son" } == true, primero("fundido")?.ancla)
    mira("dice dónde está cada cosa", primero("volumen igualado")?.donde == "Sonido, Volumen" && primero("ecualizador")?.donde == "Sonido" && primero("despertador")?.donde == "Ajustes", listOf(primero("volumen igualado")?.donde, primero("ecualizador")?.donde, primero("despertador")?.donde))
    mira("se encuentra también por otras palabras", primero("crossfade")?.pan == "entre" && primero("alarma")?.sec == "des" && primero("despacio")?.ancla == "voz.vel", listOf(primero("crossfade")?.nombre, primero("alarma")?.nombre, primero("despacio")?.nombre))
    mira("varias palabras, en cualquier orden y de sitios distintos", primero("voz velocidad")?.ancla == "voz.vel" && primero("velocidad de su voz")?.ancla == "voz.vel" && primero("volumen despertador")?.ancla == "suena.minimo", listOf(nombres("voz velocidad"), nombres("velocidad de su voz"), nombres("volumen despertador")))
    mira("nunca más de ocho", (listOf("a", "o", "e", "ma", "al", "vo", "un").all { nombres(it).size <= 8 }) && AjustesBusca.busca("vo", S, 3).size == 3)
    mira("lo que no existe no sale", nombres("submarino").isEmpty() && nombres("voz submarino").isEmpty(), nombres("submarino"))
    mira("nada sale dos veces en el mismo sitio", S.groupBy { it.pan + "|" + it.nombre }.all { it.value.size == 1 }, S.groupBy { it.pan + "|" + it.nombre }.filter { it.value.size > 1 }.keys)
    mira("los mandos sin nombre propio no salen vacíos", S.none { it.nombre.isBlank() })
    mira("si se escribe con una falta, también lo encuentra", primero("bolumen igualado")?.ancla == "vol.igual" && primero("ecualisador")?.pan == "eq" && primero("belosidad")?.ancla == "voz.vel", listOf(nombres("bolumen igualado"), nombres("ecualisador"), nombres("belosidad")))
    mira("si sobra sitio, sale también lo que hay dentro de ese apartado", nombres("nova").let { it.first() == "Nova" && "Su voz" in it && "Cuándo presenta" in it }, nombres("nova"))
    val otro = AjustesBusca.sitios(listOf(Seccion("app", "Permisos", "", listOf(Pan("fuera", "Fuera de Órbita", "", listOf(Mando("fuera.voz", "Voz del móvil"))))), Seccion("nov", "Nova", "", listOf(Pan("voz", "Su voz", "", emptyList())))))
    mira("«voz» es «Su voz» antes que «Voz del móvil»", AjustesBusca.busca("voz", otro).map { it.nombre } == listOf("Su voz", "Voz del móvil"), AjustesBusca.busca("voz", otro).map { it.nombre })
    // (dos opciones que se llaman igual: el «Fundido» entre canciones y el de la portada al pasar de una a otra)
    val dos = AjustesBusca.sitios(listOf(Seccion("asp", "Aspecto", "", listOf(Pan("repro", "Reproductor", "", listOf(Mando("repro.paso", "Al cambiar de canción", "transicion de la portada") { listOf("Deslizar", "Fundido") }))))) + MAPA)
    mira("si dos se llaman igual, antes la que también se busca por esa palabra", AjustesBusca.busca("fundido", dos).take(2).map { it.sec } == listOf("son", "asp"), AjustesBusca.busca("fundido", dos).map { it.sec + ": " + it.nombre })
    mira("da igual el género, el plural o cómo vaya el verbo", primero("voz más rápido")?.ancla == "voz.vel" && primero("despertar")?.sec == "des" && primero("hable")?.pan == "habla", listOf(nombres("voz más rápido"), nombres("despertar"), nombres("hable")))
    mira("se puede escribir como se habla", primero("que no hable")?.pan == "habla" && primero("no quiero que hable")?.pan == "habla" && primero("quitar los agudos")?.pan == "eq" && primero("cambiar el volumen")?.nombre == "Volumen", listOf(nombres("que no hable"), nombres("no quiero que hable"), nombres("quitar los agudos"), nombres("cambiar el volumen")))
    mira("lo que solo se le parece va detrás de lo que encaja", nombres("largas").let { it.first() == "Mezclas largas" && it.last() == "Duración del cruce" && it.size == 2 }, nombres("largas"))
    mira("signos y espacios de más no molestan", primero("  ¿volumen   igualado? ")?.ancla == "vol.igual", nombres("  ¿volumen   igualado? "))
}

// ---------------------------------------------------------------- lo que se busca existe, y no se ha perdido nada
/** (sin lo que hay entre comentarios) */
fun codigo(f: File): String = f.readText().replace(Regex("/\\*.*?\\*/", RegexOption.DOT_MATCHES_ALL), "").replace(Regex("(?m)(^|\\s)//.*$"), "")

/** Cada mando del mapa del buscador ([AjustesMapa.kt]) está en su pantalla con el mismo nombre de sitio, y al revés. */
fun mapa(dir: File) {
    val m = codigo(File(dir, "AjustesMapa.kt")); val pantallas = dir.listFiles()!!.filter { it.name.startsWith("Ajustes") && it.name.endsWith(".kt") && it.name !in listOf("AjustesMapa.kt", "AjustesBusca.kt", "AjustesMandos.kt", "AjustesScreen.kt", "Ajustes.kt") }
    val c = pantallas.joinToString("\n") { codigo(it) }
    val mandos = Regex("Mando\\(\"([^\"]+)\"").findAll(m).map { it.groupValues[1] }.toList(); val panes = Regex("Pan\\(\"([^\"]+)\"").findAll(m).map { it.groupValues[1] }.toList()
    val enMandos = Regex("ancla(?: = |\\()\"([a-z]+\\.[a-z]+)\"").findAll(c).map { it.groupValues[1] }.toList(); val enPanes = Regex("Recuadro\\(\"([^\"]+)\"").findAll(c).map { it.groupValues[1] }.toList()
    mira("el mapa del buscador tiene los siete apartados", Regex("Seccion\\(\"([^\"]+)\"").findAll(m).map { it.groupValues[1] }.toList() == listOf("asp", "nov", "son", "des", "ini", "cop", "app"), Regex("Seccion\\(\"([^\"]+)\"").findAll(m).map { it.groupValues[1] }.toList())
    mira("cada recuadro del mapa existe en su pantalla", panes.isNotEmpty() && panes.toSet() == enPanes.toSet(), "solo en el mapa: ${panes - enPanes.toSet()}; solo en la pantalla: ${enPanes - panes.toSet()}")
    mira("cada mando del mapa existe en su pantalla", mandos.isNotEmpty() && mandos.toSet() == enMandos.toSet(), "solo en el mapa: ${mandos - enMandos.toSet()}; solo en la pantalla: ${enMandos - mandos.toSet()}")
    mira("ningún sitio está dos veces", mandos.size == mandos.toSet().size && panes.size == panes.toSet().size && enMandos.size == enMandos.toSet().size, enMandos.groupBy { it }.filter { it.value.size > 1 }.keys)
    mira("cada mando está en el recuadro que dice su nombre", mandos.all { it.substringBefore('.') in panes }, mandos.filter { it.substringBefore('.') !in panes })
}

/** Lo que se podía cambiar en los Ajustes de la 8.4, con lo que lo cambia hoy: tiene que seguir estando. */
val HABIA = listOf(
    "Alarma.cfg()", "Alarma.save(", "Alarma.wake(", "Alarma.openSettings(", "Alarma.checkPerms(true)", ".snooze", ".vol", ".talk", ".music", ".days", "\"list:",
    "\"aDirect\"", "\"mixStyle\"", "\"mixLen\"", "\"mixLong\"", "\"aLevel\"", "\"eqOn\"", "\"eqCustom\"", "Ajustes.setEq(", "Ajustes.saveEq(", "Ajustes.delEq(", "Player.applyEq()", "Player.resync()", "Player.applyNorm(",
    "Ajustes.setTheme(", "Estilos.apply(", "Estilos.applyMine(", "Estilos.delMine(", "Estilos.save(", "Estilos.mode(", "Estilos.setColor(", "Estilos.setTint(", "Estilos.setGlass(",
    "\"lkRound\"", "\"lkTitles\"", "\"lkText\"", "\"lkBg\"", "\"lkGlow\"", "\"startView\"", "Uso.setAnim(", "\"animSys\"", "\"lights\"", "\"haptics\"", "Diseno.setNp(", "Diseno.setPaso(", "Diseno.setHome(", "Uso.setInfo(",
    "Uso.moveTab(", "Uso.showTab(", "\"gLados\"", "\"gDoble\"", "\"gArriba\"", "\"gAbajo\"", "Uso.setBig(", "Uso.setDosCol(", "\"recOn\"", "\"recNova\"", "\"lkForYou\"", "\"lkTicker\"", "Recos.refresh(", "Plato.pon(",
    "\"mascota\"", "\"mascotaColor\"", "Ajustes.setDjName(", "Ajustes.setPersona(", "Bienvenida.setFreq(", "TuVoz.setWho(", "\"voiceOn\"", "Voz.use(", "\"allVoices\"", "Voz.test(", "VozPropia.install(", "VozPropia.remove()", "VozPropia.setOn(", "VozPropia.test()", "VozPropia.cancel()", "VozPropia.showList()", "VozEstudio.elige(", "VozEstudio.prueba(", "VozEstudio.pon(", "\"vRate\"", "\"vPitch\"",
    "Ajustes.setCity(", "\"city\"", "Saber.open(", "Comprension.install()", "Comprension.cancel()", "Comprension.setOn(", "Comprension.remove()", "Comprension.runCheck(", "Comprension.teach(", "Comprension.forget(", "CerebroGrande.install(", "CerebroGrande.pause()", "CerebroGrande.setOn(", "CerebroGrande.runCheck(", "CerebroGrande.tryIt(", "CerebroGrande.remove()", "\"sttOffline\"",
    "Copia.export()", "Copia.pickAndRestore()", "\"lastBackup\"", "Ajustes.checkUpdate(", "Nativo.openExternal(", "Biblio.connect(", "Ajustes.askMic()", "Ajustes.setKey(", "\"apiKey\"", "Bienvenida.open(true)", "Ajustes.copyDiag()", "Ajustes.versionLine()")
fun nadaPerdido(dir: File) {
    val c = dir.listFiles()!!.filter { (it.name.startsWith("Ajustes") && it.name.endsWith(".kt") && it.name != "Ajustes.kt") || it.name == "Cerebros.kt" }.joinToString("\n") { codigo(it) }
    val faltan = HABIA.filter { it !in c }
    mira("ninguno de los ${HABIA.size} mandos que había se ha perdido", faltan.isEmpty(), "faltan ${faltan.size}: $faltan")
}

fun main(a: Array<String>) {
    busca()
    val dir = File(a[0]); if (File(dir, "AjustesMapa.kt").exists()) mapa(dir) else mira("hay un mapa de los Ajustes", false)
    nadaPerdido(dir)
    println("$van pruebas, $fallos mal")
    if (fallos > 0) System.exit(1)
}
