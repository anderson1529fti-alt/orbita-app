package __PACKAGE__

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import java.io.File
import java.util.Calendar
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

/**
 * NOVA Voice Studio · fase A, en la app: Nova dice cada frase a trozos (con sus pausas, sus énfasis y su velocidad),
 * con las palabras en inglés mejor dichas, y su voz pasa por la cadena de estudio del estilo que toque (NovaVozStudio).
 * Vale para las dos voces: la propia (Piper) y la de Android. «Sin efectos» es la voz de antes, tal cual.
 *
 * Cada frase se hace en piezas: la primera, corta, para empezar enseguida; mientras suena una, se prepara la siguiente.
 * Las piezas hechas se guardan (unos 40 MB como mucho), y la presentación de la siguiente canción se prepara por
 * adelantado, así que casi siempre empieza al momento.
 */
object VozEstudio {
    /** Lo que se puede elegir en Ajustes › Tu DJ › Estilo de voz. */
    val IDS = listOf("auto", "radio", "dj", "cine", "studio", "firma", "natural")
    fun nombre(id: String): String = when (id) { "auto" -> "Automático"; "natural" -> "Sin efectos"; else -> NovaVozStudio.estilo(id).nombre }
    fun explica(id: String): String = when (id) {
        "auto" -> "Nova elige según el momento: Radio para presentar de día, Cinematic de noche, Studio en el chat y DJ en los remix."
        "natural" -> "La voz tal cual, sin pausas de locutora ni cadena de estudio (como antes)."
        else -> NovaVozStudio.estilo(id).cuando + "."
    }
    fun elegido(): String = Prefs.str("vozEstilo", "auto").let { if (it in IDS) it else "auto" }
    fun elige(id: String) { if (id in IDS) Ajustes.set("vozEstilo", id) }
    private fun hora(): Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    /** El estilo que toca para lo que va a decir (kind: «chat», «siguiente», «noche»…), o el que se pida. */
    private fun estiloPara(kind: String, pedido: String? = null): NovaVozStudio.Estilo {
        val e = pedido ?: elegido()
        return NovaVozStudio.estilo(if (e == "auto") NovaVozStudio.auto(kind, hora(), Nova.persona()) else e)
    }
    fun natural(kind: String, pedido: String? = null): Boolean = estiloPara(kind, pedido).natural()

    private val main = Handler(Looper.getMainLooper())
    private val ahora = Executors.newSingleThreadExecutor { r -> Thread(r, "nova-voz-estudio").apply { priority = Thread.NORM_PRIORITY } }
    private val antes = Executors.newSingleThreadExecutor { r -> Thread(r, "nova-voz-estudio-prepara").apply { priority = Thread.MIN_PRIORITY } }
    private val talk = Executors.newSingleThreadExecutor { r -> Thread(r, "nova-voz-estudio-habla") }
    private fun dir(): File = File(Nativo.act?.cacheDir ?: File(Store.root.parentFile!!.parentFile, "cache"), "nova-estudio").also { it.mkdirs() }

    // ---------------------------------------------------------------- lo último (para las pruebas y el diagnóstico)
    @Volatile var said = 0; private set
    @Volatile var last: Map<String, Any?> = emptyMap(); private set
    @Volatile var fails = 0
    val muestras = java.util.concurrent.CopyOnWriteArrayList<Map<String, Any?>>()
    private val secos = java.util.concurrent.ConcurrentHashMap<String, DoubleArray>()

    // ---------------------------------------------------------------- las piezas
    /** Las piezas de una frase: la primera corta (hasta su primer final de frase, o unas 45 letras), las otras, por frases. */
    private fun piezas(tr: List<NovaVozStudio.Trozo>): List<List<NovaVozStudio.Trozo>> {
        val out = ArrayList<List<NovaVozStudio.Trozo>>(); var cur = ArrayList<NovaVozStudio.Trozo>(); var len = 0
        for (t in tr) {
            cur.add(t); len += t.texto.length
            val lim = if (out.isEmpty()) 45 else 160
            if ((t.finalFrase && (out.isEmpty() || len >= 60)) || len >= lim) { out.add(cur); cur = ArrayList(); len = 0 }
        }
        if (cur.isNotEmpty()) out.add(cur)
        return out
    }
    private fun hash(s: String): String { var h = 2166136261L.toInt(); for (ch in s) { h = h xor ch.code; h *= 16777619 }; return java.lang.Long.toString(h.toLong() and 0xFFFFFFFFL, 36) }
    private fun vozId(own: Boolean): String = if (own) "p:" + Json.s(VozPropia.st()?.get("key")) + ":" + Json.d(VozPropia.st()?.get("speaker")).toInt() else "a:" + Prefs.str("voiceName", "")
    private fun f2(v: Double) = String.format(java.util.Locale.US, "%.2f", v)

    /** Un trozo dicho por la voz que toque (un canal y su frecuencia). */
    private fun dice(t: NovaVozStudio.Trozo, e: NovaVozStudio.Estilo, own: Boolean, prio: Int): Pair<FloatArray, Int>? {
        val txt = NovaVozStudio.pronuncia(t.texto)
        return if (own) VozPropia.pcm(txt, e.vel * t.vel, prio, 30000L)
        else Voz.pcm(txt, e.vel * t.vel, Math.pow(2.0, (e.semis + t.semis) / 12), 15000L)
    }

    /** Una pieza dicha y pasada por la cadena del estilo → su WAV (estéreo, 44,1 kHz). */
    private fun render(p: List<NovaVozStudio.Trozo>, e: NovaVozStudio.Estilo, own: Boolean, ultima: Boolean, prio: Int): File? {
        val key = "e" + hash(listOf(e.id, vozId(own), f2(Prefs.num("vRate", 1.0)), f2(Prefs.num("vPitch", 1.0)), ultima.toString(), p.joinToString("/") { it.desc() }).joinToString("|"))
        val f = File(dir(), "$key.wav")
        if (f.isFile && f.length() > 44) { f.setLastModified(System.currentTimeMillis()); return f }
        val dichos = ArrayList<FloatArray>(); var sr = 0
        for (t in p) {
            val r = dice(t, e, own, prio) ?: return null
            var x = r.first
            if (sr == 0) sr = r.second
            else if (r.second != sr) x = remuestrea(x, r.second, sr)
            dichos.add(x)
        }
        if (sr == 0) return null
        val mono = NovaVozStudio.junta(dichos, p, sr, e, own)
        if (mono.isEmpty()) return null
        // (lo que dura la voz dirigida, sin cadena, y sus pausas: para las muestras)
        if (secos.size > 100) secos.clear()
        secos["$key.wav"] = doubleArrayOf(mono.size / sr.toDouble(), NovaVozStudio.silencios(mono, sr, 120).size.toDouble())
        val cola = if (!ultima) 0.0 else if (e.sala == "reverb_sala") 1.2 else if (e.eco > 0) 0.9 else if (e.salaMix > 0) 0.5 else 0.08
        val st = NovaVozStudio.cadena(mono, sr, e, 0.5, cola)
        val tmp = File(dir(), "$key.wav.tmp")
        tmp.writeBytes(NovaVozStudio.wav(st, 2, NovaVozStudio.SR))
        if (!tmp.renameTo(f)) return null
        recorta()
        return f
    }
    /** Un WAV de los suyos (16 bits, cabecera de 44 bytes) → las muestras. */
    private fun leeSt(f: File): FloatArray? {
        val b = java.nio.ByteBuffer.wrap(f.readBytes()).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        if (b.limit() < 44 || b.getInt(0) != 0x46464952) return null
        val n = (b.limit() - 44) / 2
        return FloatArray(n) { b.getShort(44 + 2 * it) / 32768f }
    }
    private fun remuestrea(x: FloatArray, from: Int, to: Int): FloatArray {
        val st = FloatArray(x.size * 2); for (i in x.indices) { st[2 * i] = x[i]; st[2 * i + 1] = x[i] }
        val r = NovaRemix.resample(st, x.size, from, to)
        return FloatArray(r.size / 2) { r[2 * it] }
    }
    /** Las piezas guardadas ocupan como mucho unos 40 MB. */
    private fun recorta() {
        val fs = dir().listFiles() ?: return
        var total = fs.sumOf { it.length() }
        if (total <= 40L * 1048576 && fs.size <= 300) return
        var left = fs.size
        for (f in fs.sortedBy { it.lastModified() }) {
            if (total <= 30L * 1048576 && left <= 220) break
            total -= f.length(); if (f.delete()) left--
        }
    }

    // ---------------------------------------------------------------- hablar
    @Volatile private var current: android.media.MediaPlayer? = null
    @Volatile private var currentDone: CountDownLatch? = null

    /**
     * Lo dice con dirección y cadena. text: con sus marcas («nombres», *énfasis*, [pausa]); nombres: títulos o artistas
     * que pueden salir en la frase. fallback(lenta): si no puede (o tarda en empezar), lo dice la voz de antes.
     */
    fun speak(text: String, kind: String, pedido: String?, nombres: List<String>, my: () -> Boolean, onStart: (String) -> Unit, onEnd: () -> Unit, fallback: (Boolean) -> Unit) {
        val e = estiloPara(kind, pedido)
        val own = VozPropia.usable()
        val tr = NovaVozStudio.dirige(text, nombres)
        val ps = piezas(tr)
        if (ps.isEmpty()) { onEnd(); return }
        val t0 = SystemClock.uptimeMillis()
        val fs: List<Future<File?>> = ps.mapIndexed { i, p -> ahora.submit<File?> { if (my()) render(p, e, own, i == ps.size - 1, if (i == 0) 0 else 1) else null } }
        talk.execute {
            val first = try { fs[0].get(if (own) 6000L else 4000L, TimeUnit.MILLISECONDS) } catch (x: TimeoutException) { null } catch (x: Throwable) { null }
            if (!my()) return@execute
            if (first == null) {
                fails++
                last = mapOf("estilo" to e.id, "own" to own, "trozos" to tr.size, "piezas" to ps.size, "fb" to (if (fs[0].isDone) "error" else "lenta"), "firstMs" to (SystemClock.uptimeMillis() - t0))
                main.post { fallback(!fs[0].isDone) }; return@execute
            }
            val firstMs = SystemClock.uptimeMillis() - t0
            last = mapOf("estilo" to e.id, "own" to own, "trozos" to tr.size, "piezas" to ps.size, "fb" to "", "firstMs" to firstMs, "texto" to tr.joinToString(" / ") { it.desc() })
            main.post { onStart(e.id) }
            var cur = prepare(first)
            var curDone = CountDownLatch(1)
            for (i in ps.indices) {
                val mp = cur ?: break
                if (!my()) { try { mp.release() } catch (ignored: Throwable) { }; break }
                val d = curDone
                mp.setOnCompletionListener { d.countDown() }; mp.setOnErrorListener { _, _, _ -> d.countDown(); true }
                current = mp; currentDone = d
                try { mp.start() } catch (t: Throwable) { d.countDown() }
                var nextMp: android.media.MediaPlayer? = null
                if (i + 1 < ps.size) { val it = try { fs[i + 1].get(60, TimeUnit.SECONDS) } catch (t: Throwable) { null }; if (it != null && my()) nextMp = prepare(it) }
                d.await(40, TimeUnit.SECONDS)
                current = null; currentDone = null
                try { mp.release() } catch (ignored: Throwable) { }
                if (nextMp == null) break
                cur = nextMp; curDone = CountDownLatch(1)
            }
            said++
            if (own) VozPropia.contada(firstMs, ps.size)
            main.post { if (my()) onEnd() }
        }
    }
    private fun prepare(f: File): android.media.MediaPlayer? {
        val mp = android.media.MediaPlayer()
        return try {
            mp.setAudioAttributes(android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_MEDIA).setContentType(android.media.AudioAttributes.CONTENT_TYPE_SPEECH).build())
            mp.setDataSource(f.absolutePath); mp.prepare(); mp
        } catch (t: Throwable) { try { mp.release() } catch (ignored: Throwable) { }; null }
    }
    /** Se calla. */
    fun stop() { current?.let { try { it.stop() } catch (ignored: Throwable) { } }; currentDone?.countDown() }

    // ---------------------------------------------------------------- por adelantado
    /** Lo que Nova va a decir al empezar cada canción, decidido antes (así lo que se prepara es lo que se dice). */
    private val textos = java.util.concurrent.ConcurrentHashMap<String, String>()
    fun textoPara(t: Track): String = textos.getOrPut(t.id) { Player.intros[t.id] ?: Nova.introFor(t) }
    /** (lo toma quien presenta la canción: una sola vez) */
    fun tomaTexto(id: String): String? = textos.remove(id)
    /** La presentación de la siguiente canción, hecha por adelantado (sus dos primeras piezas). */
    fun prepara(t: Track) {
        if (t.net || !Nova.voiceOn() || Nova.freq() == "inicio") return
        val kind = if (Biblio.liked(t)) "favorita" else "siguiente"
        if (natural(kind)) return
        val own = VozPropia.usable()
        val text = textoPara(t)
        val e = estiloPara(kind)
        val tr = NovaVozStudio.dirige(text, listOf(t.title, t.artist))
        val ps = piezas(tr)
        antes.execute { for ((i, p) in ps.take(2).withIndex()) try { render(p, e, own, i == ps.size - 1, 2) } catch (ignored: Throwable) { } }
    }

    // ---------------------------------------------------------------- para la remezcla
    /** Una frase dicha con dirección (sus pausas y sus énfasis) pero sin cadena: un canal (la cadena la pone el remix). */
    fun dirigida(text: String, ms: Long): Pair<FloatArray, Int>? {
        val own = VozPropia.usable()
        val tr = NovaVozStudio.dirige(text, null)
        if (tr.isEmpty()) return null
        val e = NovaVozStudio.STUDIO
        val dichos = ArrayList<FloatArray>(); var sr = 0
        val t0 = SystemClock.uptimeMillis()
        for (t in tr) {
            if (SystemClock.uptimeMillis() - t0 > ms) return null
            val r = dice(t, e, own, 0) ?: return null
            var x = r.first
            if (sr == 0) sr = r.second else if (r.second != sr) x = remuestrea(x, r.second, sr)
            dichos.add(x)
        }
        val mono = NovaVozStudio.junta(dichos, tr, sr, e, own)
        return if (mono.isEmpty()) null else mono to sr
    }

    // ---------------------------------------------------------------- probar y las muestras
    /** Lo que dice al elegir un estilo en Ajustes. */
    fun prueba(id: String) {
        val n = Nova.name()
        val text = when (id) {
            "auto" -> "Así elijo yo el estilo según el momento. Ahora suena «Marea lenta», de Los Rayos."
            "natural" -> "Así sueno sin efectos, como antes. Te presento la siguiente canción."
            "firma" -> "Esto es… [pausa corta] *$n*. Mi firma."
            "dj" -> "¡Arriba esas manos! Esto es Diyéi $n, en tu Órbita."
            "cine" -> "Esta noche… [pausa] suena «Marea lenta», de Los Rayos."
            "studio" -> "Hola, soy $n. Así te contesto en el chat, cerca y clara."
            else -> "Esto es Órbita FM. Ahora suena «Marea lenta», de Los Rayos."
        }
        Voz.speak(text, if (id == "auto") "siguiente" else "prueba", id)
    }
    /** Una muestra para las pruebas: la frase entera con ese estilo, en un WAV (en la carpeta de la app que se puede leer). */
    fun muestra(text: String, id: String, name: String) {
        ahora.execute {
            val t0 = SystemClock.uptimeMillis()
            val e = NovaVozStudio.estilo(id); val own = VozPropia.usable()
            val out = File(Nativo.act?.getExternalFilesDir(null) ?: dir(), "muestras").also { it.mkdirs() }
            val m = LinkedHashMap<String, Any?>(); m["name"] = name; m["estilo"] = e.id; m["own"] = own
            try {
                // («Sin efectos» es la voz de antes: la frase de un tirón, sin dirección ni cadena)
                val tr = if (e.natural()) listOf(NovaVozStudio.Trozo(NovaVozStudio.limpio(text).replace(Regex("[«»\"“”]"), "").replace(Regex("\\s+"), " ").trim()))
                    else NovaVozStudio.dirige(text, null)
                val ps = if (e.natural()) listOf(tr) else piezas(tr)
                val parts = ps.mapIndexed { i, p -> render(p, e, own, i == ps.size - 1, 1) }
                if (parts.any { it == null }) throw IllegalStateException("una pieza no salió")
                // (las piezas, una detrás de otra, como suenan)
                val sts = parts.map { leeSt(it!!) ?: throw IllegalStateException("wav") }
                val st = FloatArray(sts.sumOf { it.size }); var at = 0
                for (x in sts) { System.arraycopy(x, 0, st, at, x.size); at += x.size }
                val pk = NovaVozStudio.pico(st)
                File(out, "$name.wav").writeBytes(NovaVozStudio.wav(st, 2, NovaVozStudio.SR))
                val mono = NovaVozStudio.izquierda(st)
                m["ms"] = SystemClock.uptimeMillis() - t0; m["dur"] = mono.size / NovaVozStudio.SR.toDouble(); m["pico"] = NovaVozStudio.db(pk)
                m["nivel"] = NovaVozStudio.db(NovaVozStudio.rmsActivo(st, st.size / 2)); m["trozos"] = tr.size; m["piezas"] = ps.size
                m["pausas"] = NovaVozStudio.silencios(mono, NovaVozStudio.SR, 120).size; m["brillo"] = NovaVozStudio.centroide(mono, NovaVozStudio.SR)
                // (la voz dirigida, antes de la cadena: lo que dura y sus pausas, también entre una pieza y la siguiente)
                val sec = parts.map { secos[it!!.name] }
                if (sec.all { it != null }) { m["habla"] = sec.sumOf { it!![0] }; m["pausasDir"] = sec.sumOf { it!![1] }.toInt() + ps.size - 1 }
                m["ok"] = true
            } catch (t: Throwable) { m["ok"] = false; m["err"] = (t.message ?: t.javaClass.simpleName).take(120); m["ms"] = SystemClock.uptimeMillis() - t0 }
            muestras.add(m)
        }
    }
}
