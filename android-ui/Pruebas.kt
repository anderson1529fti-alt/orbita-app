package __PACKAGE__

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import com.getcapacitor.JSObject
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.WeakHashMap

/**
 * 6.1 · Solo para las pruebas del emulador. Desde que Órbita no tiene vista web, las pruebas le preguntan a Android cómo
 * va por una página escondida («www/index.html»), que hace lo mismo que hacía la de antes: «Capacitor.Plugins.OrbitaUi»
 * con «natInfo», «natUi»… Solo se abre en la versión de pruebas (la que se compila para depurar, o la que las pruebas
 * marcan para depurar); en la que se publica no se abre nunca: Órbita arranca sin ninguna vista web.
 */
object Pruebas {
    private val webs = WeakHashMap<Activity, WebView>()

    /** ¿Es la versión de pruebas? */
    fun enabled(ctx: Context): Boolean {
        if (ctx.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) return true
        return try {
            val t = ctx.assets.open("capacitor.config.json").bufferedReader().use { it.readText() }
            JSONObject(t).optJSONObject("android")?.optBoolean("webContentsDebuggingEnabled", false) == true
        } catch (t: Throwable) { false }
    }

    @SuppressLint("SetJavaScriptEnabled", "JavascriptInterface", "AddJavascriptInterface")
    fun attach(a: Activity, root: ViewGroup, ui: OrbitaUiPlugin) {
        if (!enabled(a)) return
        // (las pruebas, para medir la memoria como la de verdad: sin esta página)
        if (a.intent?.getBooleanExtra("orbita_sin_pruebas", false) == true) return
        WebView.setWebContentsDebuggingEnabled(true)
        val w = WebView(a)
        w.settings.javaScriptEnabled = true
        w.settings.domStorageEnabled = true   // (para leer lo que guardaba la versión de antes: «localStorage»)
        w.settings.allowFileAccess = false
        w.settings.allowContentAccess = false
        w.isFocusable = false; w.isClickable = false
        w.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        w.addJavascriptInterface(Puente(w, ui), "OrbitaPrueba")
        w.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(view: WebView, req: WebResourceRequest): WebResourceResponse? {
                val u = req.url
                if (u.host == "localhost" && u.path == "/index.html") {
                    return try { WebResourceResponse("text/html", "utf-8", a.assets.open("public/index.html")) } catch (t: Throwable) { null }
                }
                return WebResourceResponse("text/plain", "utf-8", 404, "No", emptyMap(), ByteArrayInputStream(ByteArray(0)))
            }
        }
        // (invisible, fuera de la pantalla y sin que se pueda tocar)
        w.alpha = 0f; w.translationX = -4000f
        root.addView(w, 0, FrameLayout.LayoutParams(1, 1))
        // (en «https://localhost», como la vista web de antes: así las pruebas ven también los datos que dejó la versión
        //  de antes y comprueban que han pasado tal cual a Android; «?pruebas» la distingue de la de YouTube)
        w.loadUrl("https://localhost/index.html?pruebas")
        webs[a] = w
    }

    fun detach(a: Activity) {
        val w = webs.remove(a) ?: return
        try {
            w.removeJavascriptInterface("OrbitaPrueba")
            (w.parent as? ViewGroup)?.removeView(w)
            w.destroy()
        } catch (ignored: Throwable) { }
    }

    /** Lo que pide la página: el método de [OrbitaUiPlugin] con ese nombre, y su respuesta de vuelta a la página. */
    private class Puente(val w: WebView, val ui: OrbitaUiPlugin) {
        private val main = Handler(Looper.getMainLooper())

        @JavascriptInterface
        fun call(id: String, method: String, args: String) {
            val m = try { ui.javaClass.getMethod(method, Llamada::class.java) } catch (t: Throwable) { null }
            if (m == null) { reply(id, false, "no existe: $method"); return }
            val data = try { JSObject(args.ifEmpty { "{}" }) } catch (t: Throwable) { JSObject() }
            val c = Llamada(data) { ok, d -> reply(id, ok, d) }
            try { m.invoke(ui, c) } catch (t: Throwable) { c.reject((t.cause ?: t).toString()) }
        }

        private fun reply(id: String, ok: Boolean, d: Any?) {
            val js = when (d) { null -> "null"; is JSONObject -> d.toString(); else -> JSONObject.quote(d.toString()) }
            main.post { try { w.evaluateJavascript("window.__orbitaRes(${JSONObject.quote(id)},$ok,$js)", null) } catch (ignored: Throwable) { } }
        }
    }

    // ---------------------------------------------------------------- 9.0 · lo que piden las pruebas, y lo que se les cuenta
    /** Lo que se haría tocando, y apuntar lo que suena (pruebas/emu.mjs). */
    fun onUi(type: String, o: JSONObject): Boolean {
        when (type) {
            "mzPrueba" -> mezcla()
            "quienPresenta" -> TuVoz.setWho(o.optString("v", "nova"))
            "entradaPon" -> { Entradas.elige(o.optString("v")); val n = o.optInt("calma", 1); if (n > 1) Prefs.set("entradaCalma", n) else Prefs.del("entradaCalma") }
            "platoPon" -> Plato.pon(o.optString("v"))
            "olaLenta" -> Muda.lenta = o.optInt("v", 1).coerceIn(1, 60)
            "hojaAbre" -> Ventanas.open(o.optString("id"))
            "fundido" -> { if (o.has("len")) Prefs.set("mixLen", o.optInt("len", 8)); if (o.has("largas")) Prefs.set("mixLong", o.optBoolean("largas")); Ajustes.set("mixStyle", o.optString("v", "auto")) }
            "sonidoGraba" -> { val s = ShortArray((o.optDouble("seg", 30.0) * 48000).toInt() * 2); NovaAudioIO.AndroidOutput.cintaN = 0; NovaAudioIO.AndroidOutput.cinta = s; grabado = null }
            "sonidoGuarda" -> guarda(o.optString("name", "sonido"))
            // (9.0 beta 3 · que suene por un aparato que aquí no hay, como lo diría Android: «bt8:MAZDA»)
            "finge" -> NovaCore.finge = o.optString("v").ifEmpty { null }
            "memoriaMide" -> memoria()
            else -> return false
        }
        return true
    }
    /** 9.0 beta 3 · Lo que le cuesta a la pantalla, con todo lo que haya guardado, que acabe una canción: apuntarla y volver a contar lo que enseña. */
    private fun memoria() {
        val h = Memoria.historial; val ya = System.currentTimeMillis()
        Memoria.mide("apunta") { h.suma(Memoria.makeEvent("prueba", 40.0, false, "Prueba", "Prueba", 40.0, false, "library", ya)) }
        Memoria.mide("mes") { Memoria.stats(30) }; Memoria.mide("siempre") { Memoria.stats(0) }; Memoria.mide("anio") { Recap.stats(Recap.year()) }; Memoria.mide("racha") { Memoria.streakDays() }
        Memoria.mide("sabe") { Cerebro.memFacts() }; Memoria.mide("tu") { Vivido.prueba() }; Memoria.mide("inicio") { Inicio.sync(false) }
        h.olvida(ya, ya + 1)
    }
    @Volatile private var grabado: JSONObject? = null
    /** Lo que ha salido por el altavoz desde «sonidoGraba», a un WAV en la carpeta de las muestras. */
    private fun guarda(name: String) {
        val s = NovaAudioIO.AndroidOutput.cinta ?: return; NovaAudioIO.AndroidOutput.cinta = null; val n = NovaAudioIO.AndroidOutput.cintaN; val sr = NovaAudioIO.AndroidOutput.cintaSr
        Thread {
            grabado = try {
                val f = File(File(Nativo.act!!.getExternalFilesDir(null), "muestras").also { it.mkdirs() }, "$name.wav")
                val b = ByteBuffer.allocate(44 + n * 2).order(ByteOrder.LITTLE_ENDIAN)
                b.put("RIFF".toByteArray()).putInt(36 + n * 2).put("WAVEfmt ".toByteArray()).putInt(16).putShort(1).putShort(2).putInt(sr).putInt(sr * 4).putShort(4).putShort(16).put("data".toByteArray()).putInt(n * 2)
                b.asShortBuffer().put(s, 0, n); f.writeBytes(b.array())
                JSONObject().put("name", name).put("seg", if (sr > 0) n / 2.0 / sr else 0.0).put("sr", sr)
            } catch (t: Throwable) { JSONObject().put("name", name).put("err", t.toString()) }
        }.start()
    }
    /** Lo de la 9 que no se ve desde fuera. */
    fun info(): JSONObject = JSONObject().put("dj", MezclaDj.info()).put("canta", Canta.info()).put("grabado", grabado ?: JSONObject()).put("mezclando", NovaCore.engine?.mezclando() == true).put("gira", Nova.spinning)
        .put("ids", JSONObject().also { o -> Lib.tracks.filter { !it.demo }.take(40).forEach { o.put(it.title, it.id) } })
        .put("halla", org.json.JSONArray(if (Aj.q.isBlank()) emptyList<String>() else AjustesBusca.busca(Aj.q, AjustesMapa.sitios()).take(4).map { it.sec + ": " + it.nombre }))
        .put("noche", JSONObject().put("hechas", Noche.hechas).put("sola", Noche.sola).put("faltan", Cerebro.porOir().size))
        .put("entrada", Entradas.elegida()).put("plato", Plato.modo()).put("puestas", org.json.JSONArray(Ventanas.puestas.map { if (it.va) it.id + " (se va)" else it.id }))
        .put("escribe", JSONObject().put("inicio", UiState.homeDraft).put("chat", UiState.chatDraft).put("mezcla", UiState.mezclaDraft)).put("oido", JSONObject().put("on", Ear.on).put("paso", Ear.step).put("falla", Ear.fail))
        .put("onb", Bienvenida.STEPS[Bienvenida.step]).put("vizg", JSONObject().put("panel", VizCtl.panel).put("oculta", VizCtl.chrome).put("estilo", VizCtl.scene()))

    /** 6.2 · (solo para la prueba) cómo planea Nova el paso entre dos canciones de mentira (120 BPM → otra), con y sin
     *  «Mezclas largas», y cómo lo recibe el motor: lo lee la prueba en natInfo().mz. */
    @Volatile var mz: JSONObject? = null
    fun mezcla() {
        fun ana(bpm: Double, key: Int) = Mezcla.Ana(mapOf("dur" to 200.0, "introStart" to 0.2, "outroEnd" to 199.5, "fadeStart" to 199.5, "bpm" to bpm,
            "conf" to 4.0, "gridIn" to 0.25, "gridOut" to 180.25, "downIn" to 0.25, "downOut" to 180.25, "barSure" to 0.5, "key" to key, "keyConf" to 0.5, "rms" to -12.0))
        fun f(b: Double, key: Int, long: Boolean): JSONObject {
            val x = Mezcla.fade(ana(120.0, 0), ana(b, key), 200.0, false, "auto", 8.0, false, long)
            val m = Player.delMotor("prueba", x, 1f)
            return JSONObject().put("xf", m.xf).put("at", m.at).put("st", m.st).put("style", x.style ?: -1).put("rate", m.rate).put("mark", m.mark).put("filas", (m.pts?.size ?: 0) / 6).put("fin", m.fin)
        }
        mz = JSONObject().put("off", f(112.0, 0, false)).put("on", f(112.0, 0, true)).put("lejos", f(150.0, 0, true)).put("choque", f(112.0, 6, true))
        // 6.2 · el orden de las mezclas: 40 canciones de prueba (siempre las mismas) y las canciones que hay en el móvil
        val r = java.util.Random(7)
        val ps = (0 until 40).map { i -> Armonia.Pieza("c$i", Mezcla.Perfil(null, bpm = listOf(92.0, 100.0, 120.0, 124.0, 128.0, 140.0)[r.nextInt(6)], conf = 3.0, tono = r.nextInt(24), energia = 0.15 + r.nextDouble() * 0.8), "a${r.nextInt(14)}") }
        fun choques(o: List<String>): Int { val by = ps.associateBy { it.id }; return (0 until o.size - 1).count { Mezcla.keyCompat(by[o[it]]!!.p.tono, by[o[it + 1]]!!.p.tono) == 0.0 } }
        val t0 = System.nanoTime(); val o = Armonia.ordenar(ps, "arco", 7); val ms = (System.nanoTime() - t0) / 1_000_000
        val lib = Cerebro.pool(free = true); Cerebro.ordenFallo = null
        val lo = Cerebro.arrangeArc(lib, "prueba").map { it.id }
        mz!!.put("orden", JSONObject().put("ms", ms).put("todas", o.sorted() == ps.map { it.id }.sorted()).put("antes", choques(Armonia.forma(ps, "arco").map { ps[it].id })).put("ahora", choques(o))
            .put("lib", lib.size).put("libOk", lo.sorted() == lib.map { it.id }.sorted()).put("fallo", Cerebro.ordenFallo ?: ""))
    }
}
