package __PACKAGE__

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.SystemClock
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import java.util.WeakHashMap

/**
 * 6.1 · La pantalla de Órbita ([MainActivity]), sin Capacitor ni vista web: lo que hace al abrirse, al volver, al irse y
 * al cerrarse. Antes lo hacían Capacitor y sus plugins (el de la música, el del motor, el del despertador y el de las
 * pantallas); ahora, aquí, en este orden:
 *  - la ventana a pantalla completa (también por debajo de la hora y de la barra de abajo, como estaba la vista web en
 *    los móviles al día), con los iconos de arriba claros sobre el fondo oscuro;
 *  - «stage»: una vista vacía donde estaba la vista web; las capas de Órbita toman de ella su sitio y su tamaño. Cuando sale
 *    el teclado se encoge hasta él (como se encogía la web), así lo que se escribe queda a la vista;
 *  - el motor de sonido, el despertador (si se abrió porque suena) y las pantallas de Órbita ([OrbitaUiPlugin]).
 */
object Anfitrion {
    /** Cuándo se abrió la pantalla (para los tiempos de la animación de entrada). */
    @Volatile var t0 = 0L; private set
    private val uis = WeakHashMap<Activity, OrbitaUiPlugin>()

    /**
     * [fresh]: la pantalla se abre de cero (no es Android volviéndola a crear tras girar el móvil o cambiar el tema): si
     * además se abre desde el icono de Órbita, sale la animación de entrada aunque Órbita ya estuviera en marcha.
     */
    @JvmStatic @JvmOverloads fun create(a: AppCompatActivity, fresh: Boolean = false) {
        t0 = SystemClock.uptimeMillis()
        // 8.1 · lo que duran las animaciones (las del móvil, o las de Órbita si en Ajustes se pide animarla igualmente),
        // antes de crear ninguna pantalla
        try { Store.init(a) } catch (ignored: Throwable) { }
        try { Escala.init(a); Escala.instalar() } catch (ignored: Throwable) { }
        val win = a.window
        try {
            WindowCompat.setDecorFitsSystemWindows(win, false)
            @Suppress("DEPRECATION") run { win.statusBarColor = Color.TRANSPARENT; win.navigationBarColor = Color.TRANSPARENT }
            if (Build.VERSION.SDK_INT >= 29) { win.isStatusBarContrastEnforced = false; win.isNavigationBarContrastEnforced = false }
            WindowCompat.getInsetsController(win, win.decorView).let { it.isAppearanceLightStatusBars = false; it.isAppearanceLightNavigationBars = false }
            @Suppress("DEPRECATION") win.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        } catch (ignored: Throwable) { }
        // (8.4 beta 16 · la mascota Nova sigue tu dedo con los ojos, toques donde toques; no se queda con nada: solo mira)
        // (9.0 · y de donde tocas sale la ola de los colores nuevos: [Muda])
        val root = Raiz(a)
        root.setBackgroundColor(0xFF06050B.toInt())
        val stage = View(a)
        stage.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        stage.isFocusable = false
        root.addView(stage, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        a.setContentView(root)
        // el teclado: «stage» acaba donde empieza (9.0 · y la pantalla también; la barra de abajo se queda debajo de él. Acababa más abajo, lo que miden
        //  los botones del móvil: en las hojas y en la bienvenida, el teclado tapaba la parte de abajo del campo o del botón)
        ViewCompat.setOnApplyWindowInsetsListener(root) { _, ins ->
            try {
                val ime = ins.getInsets(WindowInsetsCompat.Type.ime()).bottom
                val nav = ins.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom
                val m = if (ime > nav) ime else 0
                val fuera = m > 0; if (UiState.teclado != fuera) UiState.teclado = fuera
                val lp = stage.layoutParams as FrameLayout.LayoutParams
                if (lp.bottomMargin != m) { lp.bottomMargin = m; stage.layoutParams = lp }
            } catch (ignored: Throwable) { }
            ins
        }
        try { NovaCore.init(a) } catch (ignored: Throwable) { }
        try { NovaAlarm.attach(a) } catch (ignored: Throwable) { }
        try { Recibir.cleanShared(a) } catch (ignored: Throwable) { }
        val ui = OrbitaUiPlugin(a, stage)
        uis[a] = ui
        ui.load(fresh)
        // (la página de las pruebas, solo en la versión de pruebas: cuando ya se ve Órbita, para no retrasar su arranque,
        //  que en la que se publica no la tiene)
        if (Pruebas.enabled(a)) stage.post { stage.postDelayed({ try { if (!a.isDestroyed) Pruebas.attach(a, root, ui) } catch (ignored: Throwable) { } }, 1200) }
    }

    /** Con Órbita abierta llega otra orden: el despertador que suena, algo compartido, un botón del widget. */
    @JvmStatic fun newIntent(a: Activity, i: Intent) {
        try { NovaAlarm.checkIntent(a, i) } catch (ignored: Throwable) { }
        try { Recibir.newIntent(i) } catch (ignored: Throwable) { }
    }

    @JvmStatic fun resume(a: Activity) { fluid(a); try { uis[a]?.onResume() } catch (ignored: Throwable) { } }

    /**
     * 6.2 · Que se mueva tan suave como deje la pantalla (90 o 120 imágenes por segundo, si las tiene): se le pide al
     * móvil su modo más rápido con la misma resolución. Con «Animaciones: ligeras», lo que el móvil decida (gasta menos).
     */
    @JvmStatic fun fluid(a: Activity) {
        try {
            val w = a.window
            @Suppress("DEPRECATION") val d = (if (Build.VERSION.SDK_INT >= 30) a.display else a.windowManager.defaultDisplay) ?: return
            val cur = d.mode
            val best = if (Nativo.lite()) null else d.supportedModes.filter { it.physicalWidth == cur.physicalWidth && it.physicalHeight == cur.physicalHeight }.maxByOrNull { it.refreshRate }
            val want = best?.modeId ?: 0
            val lp = w.attributes
            if (lp.preferredDisplayModeId != want) { lp.preferredDisplayModeId = want; w.attributes = lp }
        } catch (ignored: Throwable) { }
    }

    @JvmStatic fun pause(a: Activity) { try { uis[a]?.onPause() } catch (ignored: Throwable) { } }

    @JvmStatic fun destroy(a: Activity) {
        try { Pruebas.detach(a) } catch (ignored: Throwable) { }
        try { NovaAlarm.detach(a) } catch (ignored: Throwable) { }
        try { uis.remove(a)?.onDestroy() } catch (ignored: Throwable) { }
    }
}
