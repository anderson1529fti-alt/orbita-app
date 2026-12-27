package __PACKAGE__

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context

/**
 * 9.0 beta 2 · Mientras el móvil carga, Nova escucha tu música, también con Órbita cerrada: Android avisa cuando está enchufado
 * ([JobScheduler]) y las canciones que faltan ([Cerebro.porOir]) se analizan de una en una, sin prisa, hasta que no queda ninguna, se
 * desenchufa o se acaba el rato que da Android (diez minutos cada vez; si queda algo, sigue en el siguiente). Así, cuando llega el
 * cambio de una canción a otra, ya se sabe dónde canta cada una. (9.0 beta 5 · Y, con wifi, trae las letras que faltan: [Cosecha].)
 */
class OrbitaNoche : JobService() {
    /** El rato de ahora (si Android lo corta, ya es otro: quien estuviera escuchando lo deja). */
    @Volatile private var turno = 0

    override fun onStartJob(p: JobParameters): Boolean {
        val mio = ++turno
        Thread({
            try { if (abre()) { escucha(mio); Cosecha.noche(this) { mio == turno } } } catch (t: Throwable) { Nativo.note("noche: ${t.message}") }
            if (mio == turno) { Noche.apunta(); jobFinished(p, false) }
        }, "orbita-noche").apply { priority = Thread.MIN_PRIORITY }.start()
        return true
    }
    /** Se ha desenchufado o se ha acabado el rato: lo que quede, para la próxima. */
    override fun onStopJob(p: JobParameters): Boolean { turno++; Noche.apunta(); return true }

    /** Con Órbita cerrada, solo hace falta su base de datos y la lista de canciones (nada de pantallas ni de motor). */
    private fun abre(): Boolean {
        Store.init(this)
        if (!Migra.done()) return false
        if (!Lib.loaded) { Lib.load(); Noche.sola = true }
        return true
    }
    private fun escucha(mio: Int) {
        while (mio == turno) {
            // (con Órbita a la vista ya las va escuchando ella, más despacio: que no se note)
            if (Nativo.on && Nativo.awake) { Thread.sleep(15000); if (Cerebro.porOir().isEmpty()) return; continue }
            val t = Cerebro.porOir().firstOrNull() ?: return
            if (Analizador.yMe(t)) Noche.hechas++ else t.anaFail = true
            Thread.sleep(1200)   // (un respiro: que el móvil no se caliente mientras carga)
        }
    }
}

object Noche {
    private const val ID = 9001
    /** Las que ha escuchado desde que se abrió este proceso, y si lo abrió ella, con Órbita cerrada (las pruebas). */
    @Volatile var hechas = 0; @Volatile var sola = false

    /** Que Android avise cuando el móvil esté cargando, si queda algo por escuchar o alguna letra por traer (nunca en el hilo de la pantalla). */
    fun pide(ctx: Context) {
        val js = ctx.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler ?: return
        if (Cerebro.porOir().isEmpty() && !(Cosecha.deNoche() && Cosecha.faltan().isNotEmpty())) { js.cancel(ID); return }
        if (js.allPendingJobs.any { it.id == ID }) return
        fun aviso(queda: Boolean) = JobInfo.Builder(ID, ComponentName(ctx, OrbitaNoche::class.java)).setRequiresCharging(true).setBackoffCriteria(30_000, JobInfo.BACKOFF_POLICY_LINEAR).setPersisted(queda).build()
        // (que siga pedido aunque se apague el móvil; sin ese permiso, hasta que se apague)
        try { js.schedule(aviso(true)) } catch (e: Throwable) { js.schedule(aviso(false)) }
    }
    /** Se guarda cuándo fue y cuántas escuchó. */
    fun apunta() { if (hechas > 0 && Store.ready) Prefs.set("noche", mapOf("at" to System.currentTimeMillis(), "n" to hechas)) }
}
