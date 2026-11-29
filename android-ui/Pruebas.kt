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
}
