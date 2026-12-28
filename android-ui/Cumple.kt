package __PACKAGE__

import android.os.Handler
import android.os.Looper
import java.util.Calendar
import java.util.concurrent.Executors
import kotlin.math.max
import kotlin.math.roundToInt
import __PACKAGE__.Entiende.Que

/**
 * 9.0 · Lo que Nova hace con lo que entiende [Entiende], con su cerebro descargado o sin él: las órdenes de todos los días y «pon X», buscado
 * en lo que tienes. Lo que ya se nota solo («siguiente», «pausa») lo contesta escrito; lo demás, de viva voz. Cuando algo no se puede (no
 * suena nada, es una emisora en directo, hace falta internet) lo dice y, si puede, ofrece otra cosa.
 */
internal object Cumple {
    private val main = Handler(Looper.getMainLooper())
    private val hilo = Executors.newSingleThreadExecutor { r -> Thread(r, "nova-cumple") }
    private fun say(t: String) = Ordenes.say(t)
    private fun corto(t: String) = Ordenes.corto(t)
    /** Lo que se hará si a esto contestas que sí. */
    private fun ofrece(vararg o: Pair<String, Any?>) { Charla.offer = mapOf(*o) + ("until" to System.currentTimeMillis() + 60_000) }
    private fun titulo(t: Track) = "«${Remix.spokenTitle(t.title)}»"

    private const val DIRECTO = "Es una emisora en directo: no se puede ir atrás ni adelante."
    private fun nada() { say("Ahora mismo no suena nada. ¿Te pongo algo?"); ofrece("surprise" to true) }
    private fun sorpresa() { Libreta.cumplido(); Mezclas.create(surprise = true, autoplay = true) }

    // ================================================================ las órdenes de todos los días
    /** [clean]: como se ha dicho, para los nombres. */
    fun orden(d: Entiende.Dicho, clean: String) {
        val t = Player.oye(); val suena = t != null && Player.oyendo(); val sesion = Previa.manda()
        val vivo = t != null && !sesion && t.net && Bar.dur <= 0
        fun bis() = Prefs.str("repeat", "off")
        when (d.que) {
            Que.PAUSA -> if (suena) { corto("Pausa."); Player.fadePause() } else corto(if (t != null) "Ya está en pausa." else "Ahora mismo no suena nada.")
            Que.SIGUE -> if (t == null) { if (!Player.resumeSession(true)) sorpresa() } else if (suena) corto("Ya está sonando ${titulo(t)}.") else { corto("Seguimos."); Player.resume() }
            Que.MUSICA -> if (t == null) sorpresa() else if (!suena) { corto("Seguimos con ${titulo(t)}."); Player.resume() } else { say("Ya está sonando ${titulo(t)}. ¿Te pongo otra cosa?"); ofrece("surprise" to true) }
            Que.SIGUIENTE, Que.NO_GUSTA -> if (t == null) nada() else { corto("Siguiente."); Player.next(false) }
            Que.ANTERIOR -> if (t == null) nada() else { corto(if (sesion || Player.qi > 0 || bis() == "all") "La de antes." else "Antes de esta no hay ninguna: la pongo desde el principio."); Player.prev(ya = true) }
            Que.PRINCIPIO -> if (t == null) nada() else if (vivo) say(DIRECTO) else { corto("Otra vez desde el principio."); if (sesion) MezclaDj.aLa(MezclaDj.va) else { Player.seek(0.0, false); if (!suena) Player.resume() } }
            Que.EN_BUCLE -> if (t == null) nada() else if (sesion) say("En mitad de una mezcla no la repito: se perdería la unión.") else if (vivo) say("Es una emisora en directo: no la puedo repetir.") else { corto("La repito hasta que me digas."); Player.setRepeat("one"); if (!suena) Player.resume() }
            Que.TODO_EN_BUCLE -> if (t == null) nada() else { corto("Cuando acabe la lista, vuelvo a empezar."); Player.setRepeat("all") }
            Que.SIN_BUCLE -> if (bis() == "off") say("No estoy repitiendo nada. Si no quieres volver a oírla, dime «no me la pongas más».") else { corto("Ya no repito."); Player.setRepeat("off") }
            Que.AL_AZAR -> if (t == null) { Player.setShuffle(true); Libreta.cumplido(); Todo.startAll() } else if (sesion) say("En una sesión el orden es parte de la mezcla.") else { corto("Lo que viene, barajado."); Player.setShuffle(true) }
            Que.SIN_AZAR -> if (Prefs.bool("shuffle", false)) { corto("Sin barajar."); Player.setShuffle(false) } else corto("Ya va en orden.")
            Que.TODAS -> { Libreta.cumplido(); Todo.startAll() }
            Que.SORPRESA -> sorpresa()
            Que.SUBE -> Nativo.volumeStep(+1)
            Que.BAJA -> Nativo.volumeStep(-1)
            Que.VOLUMEN -> Nativo.volumeSet(d.n)
            Que.GUSTA -> if (t == null) nada() else if (t.net) say("Lo que suena viene de internet: en favoritas solo guardo canciones de tu música.") else if (Biblio.liked(t)) say("Ya la tenías en favoritas.") else { Biblio.like(t.id); say(Cerebro.pickFresh(listOf("Guardada en tus favoritas.", "Apuntada: favorita.", "Hecho, a favoritas."))) }
            Que.YA_NO_GUSTA -> if (t == null) nada() else if (t.net || !Biblio.liked(t)) say("No la tenías en favoritas.") else { Biblio.like(t.id); say("Hecho: ya no está en tus favoritas.") }
            Que.NUNCA -> if (t == null) nada() else if (t.net) { corto("Viene de internet: me la salto."); Player.next(false) } else { Cerebro.banTrack(t); if (sesion) Player.next(false) }
            Que.SALTA, Que.MINUTO -> if (t == null) nada() else if (sesion) say("En mitad de una mezcla no salto: se perdería la unión.") else if (vivo) say(DIRECTO) else salta(d, suena)
            Que.DUERME -> duerme(d.n, "")
            Que.DUERME_A -> { val c = Calendar.getInstance(); val a = c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE); val m = EnPalabras.faltan(a, d.n, d.texto == "clara"); duerme(m, EnPalabras.hora((a + m) % 1440, true)) }
            Que.DUERME_FIN -> if (t == null) nada() else if (Bar.dur <= 0) say("Es una emisora en directo: no acaba nunca. Dime en cuántos minutos me apago.") else { Libreta.cumplido(); say(if (sesion) "Vale: cuando acabe la mezcla, me apago." else "Vale: cuando acabe esta, me apago."); Player.setSleep("track") }
            Que.NO_DUERME -> if (Player.sleepLeft() == null) say("No tengo puesto el temporizador: sigo hasta que me digas.") else { say("Vale, no me apago."); Player.setSleep("off") }
            Que.CUANTO_DUERME -> say(Player.sleepLeft()?.let { val m = (it / 60000.0).roundToInt(); if (m < 1) "Me apago en menos de un minuto." else "Me apago en ${EnPalabras.rato(m)}." } ?: "No tengo puesto el temporizador. Dime, por ejemplo, «apágate en media hora».")
            Que.ABRE -> abre(d.texto, t)
            Que.SIN_LETRA -> { Ventanas.lyOn = false; corto("Fuera la letra.") }
            Que.MODO -> { Estilos.mode(d.texto); corto(when (d.texto) { "claro" -> "Modo claro."; "negro" -> "En negro puro."; else -> "Modo oscuro." }) }
            Que.RADIO -> if (Radio.on && Player.source == "radio") corto("El modo radio ya está puesto.") else { Libreta.cumplido(); Nova.radioButton() }
            Que.SIN_RADIO -> if (vivo) { corto("Radio apagada."); Player.fadePause() } else if (Radio.on) { Radio.set(false, true); corto("Modo radio apagado.") } else corto("El modo radio ya estaba apagado.")
            Que.EMISORA -> if (!Online.on()) say("Para las emisoras necesito internet.") else { Libreta.cumplido(); val g = if (d.texto.isEmpty()) "" else Rebusca.genero(d.texto); if (g != null) { ve("buscar"); Buscar.abreGenero(g) } else { Buscar.otraVez(Entiende.comoLoDijo(clean, d.texto)); Buscar.mira("radios") } }
            Que.GUARDA -> guarda(if (d.texto.isEmpty()) "" else Cerebro.cap(Entiende.comoLoDijo(clean, d.texto)))
            Que.BUSCA -> { Buscar.otraVez(Entiende.comoLoDijo(clean, d.texto)); if (d.n == 1) Buscar.mira("letras") }
            Que.YOUTUBE -> when (d.texto) { "" -> Nativo.openExternal("https://www.youtube.com"); "@" -> if (t == null) nada() else if (t.net) say("Lo que suena viene de internet: no sé cuál es su vídeo.") else Tubo.clip(t); else -> { Libreta.cumplido(); Tubo.find(Entiende.comoLoDijo(clean, d.texto)) } }
            Que.QUE_SUENA -> if (t == null) nada() else say("Suena ${Cerebro.nameOf(t)}." + ((if (t.net) null else Cerebro.cachedFact(t.artist))?.let { " " + Online.shortFact(it) } ?: ""))
            Que.DISCO -> if (t == null) nada() else say(if (t.net || t.album.isBlank()) "No sé de qué disco es: la canción no lo dice." else "Es del disco «${t.album}».")
            Que.QUE_VIENE -> if (t == null) nada() else say(viene(sesion, vivo, bis()))
            Que.CUANTO_FALTA -> if (t == null) nada() else say(if (Bar.dur <= 0) "Es una emisora en directo: no acaba nunca." else (if (sesion) "La mezcla dura " else "Dura ") + "${EnPalabras.dura(Bar.dur.roundToInt())}. " + EnPalabras.dura((Bar.dur - Bar.pos).roundToInt()).let { if (it == "nada") "Está acabando." else (if (it.startsWith("un")) "Le queda " else "Le quedan ") + it + "." })
            Que.CUANTAS -> say(cuantas(d.texto))
            Que.CUANTAS_DE -> cuantasDe(d.texto, clean)
            Que.DIA -> { val c = Calendar.getInstance(); say("Hoy es ${Momento.DAYS[c.get(Calendar.DAY_OF_WEEK) - 1]}, ${c.get(Calendar.DAY_OF_MONTH)} de ${Recap.MESES[c.get(Calendar.MONTH)]}.") }
            Que.HORA -> { val c = Calendar.getInstance(); val h = EnPalabras.hora(c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE)); say((if (h.startsWith("la ")) "Es " else "Son ") + h + ".") }
            Que.ANIO -> { Libreta.cumplido(); Recap.open(0) }
            Que.AYUDA -> ayuda()
        }
    }

    private fun salta(d: Entiende.Dicho, suena: Boolean) {
        val dur = Bar.dur; val a = if (d.que == Que.SALTA) Player.position() + d.n else d.n.toDouble()
        if (a >= dur - 1) { if (d.que == Que.SALTA) { corto("Se acaba antes: siguiente."); Player.next(false) } else say("Esta dura ${EnPalabras.dura(dur.roundToInt())}: no llega hasta ahí."); return }
        corto(if (d.que == Que.MINUTO) "Desde ${reloj(a)}." else if (a <= 0) "Desde el principio." else Cerebro.cap(EnPalabras.dura(Math.abs(d.n))) + (if (d.n > 0) " más adelante." else " atrás."))
        Player.seek(max(0.0, a)); if (!suena) Player.resume()
    }

    /** Se apaga dentro de [min] minutos; [hora], si es la hora lo que se ha dicho. */
    private fun duerme(min: Int, hora: String) {
        if (min > 1440) { say("Como mucho puedo esperar un día entero. Dime menos tiempo."); return }
        Libreta.cumplido(); say(if (hora.isEmpty()) "Vale, me apago en ${EnPalabras.rato(min)}." else "Vale, me apago a $hora, dentro de ${EnPalabras.rato(min)}."); Player.setSleep("$min")
    }

    // ---------------------------------------------------------------- ir a un sitio de la app
    private fun ve(sitio: String) { if (Ventanas.npOpen) Ventanas.close("np"); Nativo.go(sitio) }
    private fun abre(sitio: String, t: Track?) {
        fun ajuste(sec: String, ancla: String = "") { ve("ajustes"); Aj.entra(sec, if (ancla.isEmpty()) null else AjustesMapa.sitios().firstOrNull { it.ancla == ancla }) }
        when (sitio) {
            "musica" -> ve("biblioteca"); "listas", "buscar", "inicio", "tu", "ajustes" -> ve(sitio)
            "aspecto" -> ajuste("asp"); "despertador" -> ajuste("des"); "ecualizador" -> ajuste("son", "eq.ajuste")
            "dormir" -> Ventanas.open("sleep")
            "cola" -> if (Player.queue.isEmpty()) nada() else Ventanas.open("cola")
            "reproductor" -> if (t == null) nada() else Ventanas.open("np")
            "letra" -> if (t == null) nada() else { Ventanas.open("np"); Ventanas.lyOn = true }
            "favoritas" -> Montones.favoritas()?.let { Montones.abre(it) } ?: say("Aún no tienes favoritas. Dale al corazón de las que más te gusten.")
        }
    }

    // ---------------------------------------------------------------- guardar y contar
    private fun guarda(nombre: String) {
        if (Previa.manda()) { say("Tu sesión se guarda sola en tu música en cuanto termine de hacerla."); return }
        val mx = Mezclas.mix?.takeIf { m -> Player.source == "mix" && Player.current()?.id in m.ids }
        val ids = mx?.ids ?: Player.queue.filter { Lib.byId(it)?.net == false }.distinct()
        if (ids.size < 2) { say("Ahora mismo no hay ninguna lista que guardar. Pídeme una mezcla y, si te gusta, dime «guárdala como lista»."); return }
        if (Listas.ya(ids)) { say("Ya la tenías guardada en tus listas."); return }
        val n = nombre.ifEmpty { mx?.name ?: Cerebro.cap(Momento.moment().label) }; Listas.saveIds(n, ids); say("Hecho: la tienes en tus listas como «$n».")
    }
    private fun viene(sesion: Boolean, vivo: Boolean, bis: String): String {
        if (sesion) return MezclaDj.ses.getOrNull(MezclaDj.va + 1)?.let { Lib.byId(it) }?.let { "Después entra ${Cerebro.nameOf(it)}." } ?: "Es la última de tu sesión."
        if (vivo) return "Es una emisora en directo: no sé qué pondrán."
        if (bis == "one") return "Esta otra vez: la tienes en repetir."
        val x = Player.queue.getOrNull(Player.qi + 1) ?: if (bis == "all") Player.queue.firstOrNull() else null
        return x?.let { Lib.byId(it) }?.let { "Después viene ${Cerebro.nameOf(it)}." } ?: "Es la última: cuando acabe, no viene nada más."
    }
    private fun cuantas(que: String): String {
        fun n(k: Int, una: String, varias: String) = if (k == 0) "Aún no tienes $varias." else "Tienes ${if (k == 1) una else "${Retrato.miles(k)} $varias"}."
        return when (que) {
            "artistas" -> n(Musica.artistas(UiState.tracks).count { it.clave.isNotEmpty() }, "un artista", "artistas")
            "discos" -> n(Musica.discos(UiState.tracks).count { it.clave.isNotEmpty() }, "un disco", "discos")
            "listas" -> n(Lib.playlists.size, "una lista", "listas")
            "favoritas" -> n(Lib.tracks.count { Biblio.liked(it) }, "una canción favorita", "canciones favoritas")
            else -> n(Lib.tracks.count { !it.net }, "una canción", "canciones")
        }
    }
    private fun cuantasDe(de: String, clean: String) {
        val n = Entiende.comoLoDijo(clean, de); val g = Cerebro.genreOf(de); val suyas = Cerebro.estilosTuyos()[Hallar.llana(de)]
        // (un artista que se llame así; si no, ¿es un estilo?; y si tampoco, uno que se le parezca)
        mira({ c -> Entiende.tal(n, c, "artista") ?: if (g != null || suyas != null) null else Entiende.halla(Entiende.Pide(de, "artista", false), n, c) { false } }) { h ->
            say(if (h != null) son(h.ids.size, h.nombre) else son(suyas?.size ?: if (g == null) 0 else Lib.tracks.count { !it.net && g in Cerebro.trackGenres(it) }, n))
        }
    }
    private fun son(n: Int, de: String) = if (n == 0) "No encuentro nada de $de en tu música." else "Tienes ${if (n == 1) "una canción" else "${Retrato.miles(n)} canciones"} de $de."

    private fun ayuda() {
        val x = Lib.tracks.filter { !it.net && !it.demo }.maxByOrNull { Biblio.plays(it) }?.let { Remix.spokenTitle(it.title) } ?: "mi canción favorita"
        say("Pídeme una canción, un artista o una lista: «pon $x». O una mezcla: «una hora de algo tranquilo». Dime «sáltate esta», «otra vez», «más bajo», «salta al estribillo» o «apágate en media hora». " +
            "Pregúntame quién canta, qué viene después o qué escuchabas en verano. Y enséñame lo que te gusta: «no me pongas reguetón por la mañana».")
    }

    // ================================================================ «pon X»
    private var vez = 0; private var hecha = 0
    /** Si ya ha acabado con lo último que se le dijo (para hacer la segunda parte de «pon Gasolina y sube el volumen»). */
    fun idle(): Boolean = hecha >= vez
    /** Mira en lo tuyo sin parar la pantalla y, con lo que haya ([sigue]; null, no ha podido), hace lo que toque. Si entretanto se pide otra cosa, lo de antes ya no. */
    private fun <T> mira(busca: (Entiende.Catalogo) -> T?, sigue: (T?) -> Unit) {
        val g = ++vez; val l = UiState.tracks.ifEmpty { Lib.tracks.map { Player.uiTrack(it) } }; val f = Buscar.firma()
        hilo.execute {
            val r = try { busca(Buscar.catalogo(l, f)) } catch (t: Throwable) { Nativo.note("lo que se pide: $t"); null }
            main.post { if (g == vez) sigue(r); hecha = max(hecha, g) }
        }
    }

    /** Lo nombrado en la frase ([l]); [falta]: lo que se ha nombrado y no tienes. */
    private class Es(val l: List<Entiende.Hallado>, val falta: String = "")
    private fun que(p: Entiende.Pide?, raw: String, clean: String, c: Entiende.Catalogo): Es {
        if (p == null) return Es(listOfNotNull(Entiende.tal(clean, c)))
        val n = Entiende.comoLoDijo(clean, p.nombre); Entiende.varias(n, c, p.tipo).let { if (it.isNotEmpty()) return Es(it) }
        val h = Entiende.halla(p, n, c, Cerebro::esEstilo) ?: return Es(emptyList()); if (h.tipo.isNotEmpty()) return Es(listOf(h))
        if (p.nombre.split(' ').size > 8) return Es(emptyList())
        // (con su cerebro descargado: si tiene claro que es un ánimo dicho de otra forma, una mezcla)
        if (p.tipo.isEmpty() && Comprension.usable()) try { val r = Comprension.classify(raw); if (r.ok && r.intent?.startsWith("m_") == true) return Es(emptyList()) } catch (ignored: Throwable) { }
        return Es(emptyList(), n.take(60))
    }

    /**
     * «Pon Gasolina», «quiero oír a Queen», «Rosas»: si nombra algo tuyo, lo pone; si no lo tienes, lo dice y ofrece buscarlo; y si no nombra nada
     * («pon algo tranquilo»), [loDemas]. false: ni lo mira, no puede ser un nombre.
     */
    fun nombra(raw: String, q: String, clean: String, loDemas: () -> Unit): Boolean {
        val p = Entiende.pide(q); if (p == null && (Charla.siONo(q) || Charla.quick(q) != null || q.split(' ').size > 8)) return false
        mira({ c -> que(p, raw, clean, c) }) { r -> if (r == null || r.l.isEmpty() && r.falta.isEmpty()) loDemas() else if (r.l.isEmpty()) noEsta(r.falta, p!!, q, loDemas) else if (p?.luego == true && Player.oye() != null) despues(r.l) else pon(r.l, p?.como ?: "") }
        return true
    }

    // ---------------------------------------------------------------- juntarlas
    /** «Haz un remix de Gasolina», «un mashup de X y Y», «mezcla X con Y»: su hoja, con esas ya puestas. Si no nombra ninguna que tengas, [loDemas]. false: no le toca. */
    fun junta(j: Entiende.Junta, clean: String, loDemas: () -> Unit): Boolean {
        if (j.nombres.isEmpty() && j.modo != "mashup") return false
        if (Remix.busy) { say("Estoy terminando otra cosa. En cuanto acabe, me lo pides otra vez."); return true }
        if (j.nombres.isEmpty()) { hoja(j.modo, emptyList()); return true }
        val t = Player.oye()?.takeIf { !it.net }; val esta = t?.let { Entiende.Hallado("cancion", listOf(it.id), it.title, it.artist) }
        mira({ c -> Entiende.canciones(Entiende.comoLoDijo(clean, j.nombres), c, esta) { Cerebro.esEstilo(it) || NovaRemix.Pide.de(it).algo() } }) { r ->
            // (de un artista, la suya que más escuchas)
            val s = (r?.las ?: emptyList()).mapNotNull { h -> h.ids.mapNotNull { Lib.byId(it) }.filter { Remix.usable(it) }.maxByOrNull { Biblio.plays(it) } }.distinct()
            if (r == null || s.isEmpty() || j.modo == "mezcla" && s.size < 2 && r.faltan.isEmpty() && r.como.isEmpty()) loDemas() else hoja(j.modo, s, r.faltan, (listOf(j.como) + r.como).joinToString(" ").trim())
        }
        return true
    }
    /** Con estas: las que [faltan] (no las tienes) se dicen, y [como] se quiere, a «Pídeselo a Nova». */
    private fun hoja(modo: String, l: List<Track>, faltan: List<String> = emptyList(), como: String = "") {
        val x = Cerebro.listES(l.map { titulo(it) }); Libreta.cumplido(); Charla.offer = null; val no = if (faltan.isEmpty()) "" else "No tengo ${faltan.joinToString(" ni ") { "«$it»" }} en tu música. "
        say(no + when {
            l.isEmpty() -> "¡Vamos a por un mashup! La voz de una sobre la música de otra: elige la pareja que más te guste."
            l.size == 1 -> if (no.isEmpty()) "¡Vamos! Mira con cuáles casa $x y elige." else "Mira con cuáles casa $x y elige."
            modo == "mezcla" -> "${if (no.isEmpty()) "¡Marchando! " else "Van "}$x, unidas como un DJ. Si te cuadra, toca «Mezclar»."
            modo == "mashup" -> "¡Vamos! La voz de ${titulo(l[0])} sobre la música de ${titulo(l[1])}."
            else -> "¡Marchando! $x, juntas. Ahora dime cómo lo quieres."
        })
        main.postDelayed({
            val ids = l.map { it.id }
            if (modo == "mezcla") { MezclaDj.con(ids); Ventanas.open("mezcladj") }
            else { Remix.pickModo(modo); Remix.open(ids.singleOrNull()); if (ids.size > 1) RemixDuo.pon(ids); if (modo == "remix" && NovaRemix.Pide.de(como).algo()) Remix.ponPide(como) }
        }, 600)
    }

    // ---------------------------------------------------------------- parecidas a una
    /**
     * «Canciones como Gasolina», «algo parecido a Queen», «más como esta»: lo que más se le parece, sin fin. «Una mezcla con Gasolina»: ella, y
     * detrás las que casan. Si no nombra nada tuyo (un estilo, «para bailar»), [loDemas]; si nombra una que no tienes, lo dice.
     */
    fun parecido(k: Entiende.Parecido, clean: String, q: String, loDemas: () -> Unit) {
        if (k.a.isEmpty()) { Libreta.cumplido(); Cerebro.moreLikeThis(); return }
        val n = Entiende.comoLoDijo(clean, k.a)
        mira({ c -> if (Cerebro.esEstilo(k.a)) null else if (k.mezcla) Entiende.tal(n, c, "cancion") else Entiende.halla(Entiende.Pide(k.a, "", false), n, c, Cerebro::esEstilo) }) { h ->
            val t = h?.ids?.mapNotNull { Lib.byId(it) }?.maxByOrNull { Biblio.plays(it) }
            if (h == null || t == null && (k.a.split(' ').size > 5 || SUELTO.containsMatchIn(k.a))) loDemas() else if (t == null) noEsta(n, Entiende.Pide(k.a, "", false), q, loDemas) else {
                val l = Cerebro.similarTo(t, 25).map { it.id }.filter { k.mezcla || h.tipo == "artista" || it !in h.ids }
                if (l.isEmpty()) { say("Aún no conozco bien tu música: escucha unas cuantas canciones más y me lo pides otra vez."); return@mira }
                Libreta.cumplido(); Charla.offer = null
                say(if (k.mezcla) "Empiezo por ${titulo(t)}, y detrás van las que mejor casan con ella." else "Marchando música en la onda de ${if (h.tipo == "cancion") titulo(t) else h.nombre}.")
                Player.playQueue(if (k.mezcla) listOf(t.id) + l else l, src = "mix"); Player.mixEndless = mapOf("like" to t.id); if (Radio.on) Radio.set(false, true)
            }
        }
    }
    /** Lo que no es el nombre de nada: «de antes», «para el coche», «las que…». */
    private val SUELTO = Regex("^(?:de|del|para|en|cuando|si|una?|unos|unas|mi|mis|tu|tus|lo|las?|los|el|por|al|hoy|ayer|antes|siempre|ahora)(?: |$)")

    private fun noEsta(n: String, p: Entiende.Pide, q: String, loDemas: () -> Unit) {
        if (p.tipo == "lista") {   // («una lista para correr» es una mezcla; «mi lista Correr», una suya)
            if (Regex("(?:^| )una (?:lista|playlist)(?: |$)").containsMatchIn(q)) { loDemas(); return }
            say("No tienes ninguna lista que se llame «$n». ¿Te hago una mezcla así?"); ofrece("req" to n); return
        }
        val no = when (p.tipo) { "artista" -> "No tengo nada de $n en tu música."; "disco" -> "No tengo ningún disco que se llame «$n»."; else -> "No tengo «$n» en tu música." }
        if (Online.on()) { say("$no ¿Miro en internet?"); ofrece("busca" to n) } else say(no)
    }

    private fun pon(todas: List<Entiende.Hallado>, como: String) {
        // («pon a Shakira y a Queen», y de Shakira no tienes nada: se dice, y va Queen)
        val l = todas.filter { it.tipo.isNotEmpty() }; if (l.size < todas.size) corto("De ${Cerebro.listES(todas.filter { it.tipo.isEmpty() }.map { it.nombre })} no tengo nada.")
        Libreta.cumplido(); Charla.offer = null; val h = l[0]; val ids = l.flatMap { it.ids }.filter { Lib.byId(it) != null }
        val una = if (ids.size == 1) Lib.byId(ids[0]) else null
        when {
            ids.isEmpty() -> say("No encuentro «${h.nombre}» en tu música.")
            una != null -> cancion(una, if (h.tipo == "artista") "De ${h.nombre} solo tienes una: ${titulo(una)}." else "")
            h.tipo == "cancion" -> { corto("Marchando: ${Cerebro.listES(l.map { "«${it.nombre}»" })}."); ya(ids) }
            h.tipo == "artista" -> Ordenes.mixFromChat("canciones " + Cerebro.listES(l.map { "de ${it.nombre}" }))
            else -> { val m = h.m; if (m?.tipo != "nova") corto(if (h.tipo == "disco") "Va el disco «${h.nombre}»." else "Va tu lista «${h.nombre}»."); if (m != null) Montones.suena(m, como == "azar") }
        }
        if (como == "bucle" && ids.isNotEmpty()) Player.setRepeat(if (una != null) "one" else "all")
    }

    /** Una canción por su nombre. */
    private fun cancion(t: Track, dice: String) {
        val va = Player.current()?.takeIf { !it.net && !Previa.manda() }
        if (va?.id == t.id) {
            if (Player.playing && Player.position() < 20) { corto("Ya está sonando."); return }
            corto("Otra vez desde el principio."); Player.seek(0.0, false); if (!Player.playing) Player.resume(); return
        }
        corto(dice.ifEmpty { Cerebro.pickFresh(listOf("Marchando", "Ahí va", "Vamos con")).let { "$it${if (it == "Vamos con") "" else ":"} ${Cerebro.nameOf(t)}." } })
        ya(listOf(t.id))
    }
    /** Estas, ahora mismo, y lo que venía sigue detrás. Si no sonaba nada tuyo, detrás va la radio de Nova. */
    private fun ya(ids: List<String>) {
        if (Player.current()?.net != false || Previa.manda()) { Buscar.playLas(ids); return }
        if (ids.size == 1) Player.playNext(ids[0]) else Player.replaceAhead(ids + Player.queue.drop(Player.qi + 1).filter { it !in ids })
        Player.jumpTo(Player.qi + 1)
    }

    /** «Después pon X»: detrás de la que suena, sin quitar lo que ya venía. De un artista, una de las suyas. */
    private fun despues(todas: List<Entiende.Hallado>) {
        val l = todas.filter { it.tipo.isNotEmpty() }
        if (Previa.manda()) { say("En mitad de tu sesión no puedo meter otra. Cuando acabe, pídemela otra vez."); return }
        Libreta.cumplido(); Charla.offer = null; val h = l[0]; val vienen = Player.queue.drop(max(0, Player.qi)).toSet() + Biblio.history().take(10)
        val ids = l.flatMap { x -> if (x.tipo == "artista") listOfNotNull((x.ids.filter { it !in vienen && it !in Cerebro.ban }.ifEmpty { x.ids }).randomOrNull()) else x.ids }.filter { Lib.byId(it) != null }
        if (ids.isEmpty()) { say("No encuentro «${h.nombre}» en tu música."); return }
        say(if (ids.size == 1) "Hecho: después suena ${Cerebro.nameOf(Lib.byId(ids[0])!!)}." else if (h.tipo == "disco") "Hecho: después va el disco «${h.nombre}»." else if (h.tipo == "lista") "Hecho: después va tu lista «${h.nombre}»." else "Hecho: después van ${Cerebro.listES(ids.map { titulo(Lib.byId(it)!!) })}.")
        if (ids.size == 1) Player.playNext(ids[0]) else Player.replaceAhead(ids + Player.queue.drop(Player.qi + 1))
    }
}
