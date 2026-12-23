package orbita

// 9.0 · Lo que el banco del fundido le pide al motor (en un archivo aparte: es lo único que sabe cómo es por fuera).
object Motor {
    fun reserva(e: NovaAudioEngine): Int = e.reserva(0)
    fun acabado(e: NovaAudioEngine): Boolean = e.acabado(0)
    /** El cambio que ha pensado el planificador, tal como se lo da la app al motor (PItem.cruce y PItem.engineItem). */
    fun item(b: String, f: Mezcla.Fade, g: Float) = NovaAudioEngine.Item(b, f.xf, f.at, f.st, g).also {
        it.rate = f.rate; it.gridA = f.gridA; it.beatA = f.beatA; it.gridB = f.gridB; it.beatB = f.beatB; it.pts = f.pts
        it.wait = f.wait; it.mark = f.mark; it.fin = f.fin; it.sa = f.sa; it.ecoT = f.ecoT; it.ecoBeat = f.ecoBeat; it.ecoG = f.ecoG
        it.truco = f.truco; it.trT = f.trT; it.trD = f.trD; it.trP = f.trP; it.trS = f.trS
    }
    fun empieza(f: Mezcla.Fade, durA: Double) = if (f.at > 0) f.at else maxOf(0.5, durA - f.xf)
    fun espera(f: Mezcla.Fade) = f.wait
    fun velocidad(f: Mezcla.Fade) = f.rate
    fun cuadra(f: Mezcla.Fade) = f.beatA > 0 && f.beatB > 0
    fun carga(e: NovaAudioEngine, src: String, at: Double, xf: Double) = if (xf > 0) e.load(0, src, at, true, xf) else e.load(0, src, at, true)
    fun gana(e: NovaAudioEngine, src: String, g: Float) = e.setSongGain(0, src, g)
    /** Un fundido suave de los de serie, y el mismo cambio s segundos antes. */
    fun suave(xf: Double, at: Double, fin: Double, sa: Double) = Mezcla.Fade(xf, at, sa, 0).also { it.fin = fin; it.sa = sa }
    fun antes(f: Mezcla.Fade, s: Double): Mezcla.Fade { f.at -= s; return f }
}
