import java.io.File

/** Fase C · banco de muestras: prep (texto → trozos con fonemas) y monta (trozos dichos → estilo con su cadena). */
fun main(a: Array<String>) {
    when (a[0]) {
        "prep" -> prep(File(a[1]), File(a[2]))
        "monta" -> monta(File(a[1]), File(a[2]), File(a[3]))
    }
}
private fun trozosDe(text: String, e: NovaVozStudio.Estilo): List<NovaVozStudio.Trozo> =
    if (e.natural()) listOf(NovaVozStudio.Trozo(NovaVozStudio.limpio(text).replace(Regex("[«»\"“”]"), "").replace(Regex("\\s+"), " ").trim()))
    else NovaVozStudio.dirige(text, null)
fun js(s: String) = "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\""
/** frases: «id|estilo|texto» por línea → una línea JSON por trozo. */
fun prep(frases: File, out: File) {
    val sb = StringBuilder()
    for (line in frases.readLines()) {
        if (line.isBlank() || line.startsWith("#")) continue
        val (id, est, text) = line.split("|", limit = 3)
        val e = NovaVozStudio.estilo(est)
        trozosDe(text, e).forEachIndexed { i, t ->
            val txt = NovaVozStudio.pronuncia(t.texto)
            val ph = Fonemas.sentences(txt, false)
            sb.append("{\"id\":").append(js(id)).append(",\"estilo\":").append(js(est)).append(",\"i\":").append(i)
                .append(",\"texto\":").append(js(t.texto)).append(",\"txt\":").append(js(txt))
                .append(",\"vel\":").append(e.vel * t.vel)
                .append(",\"ph\":[").append(ph.joinToString(",") { s -> "[" + s.joinToString(",") { js(it) } + "]" }).append("]}\n")
        }
    }
    out.writeText(sb.toString())
}
fun leeWav(f: File): Pair<FloatArray, Int> {
    val b = java.nio.ByteBuffer.wrap(f.readBytes()).order(java.nio.ByteOrder.LITTLE_ENDIAN)
    val sr = b.getInt(24); val n = (b.limit() - 44) / 2
    return FloatArray(n) { b.getShort(44 + 2 * it) / 32768f } to sr
}
/** dichos/<id>-<estilo>-<i>.wav → salida/<id>-<estilo>.wav (estéreo, 44,1 kHz, con su cadena). */
fun monta(frases: File, dichos: File, salida: File) {
    salida.mkdirs()
    for (line in frases.readLines()) {
        if (line.isBlank() || line.startsWith("#")) continue
        val (id, est, text) = line.split("|", limit = 3)
        val e = NovaVozStudio.estilo(est)
        val tr = trozosDe(text, e)
        val xs = ArrayList<FloatArray>(); var sr = 0
        for (i in tr.indices) { val f = File(dichos, "$id-$est-$i.wav"); if (!f.isFile) continue; val (x, s) = leeWav(f); sr = s; xs.add(x) }
        if (xs.size != tr.size) { System.err.println("falta $id-$est"); continue }
        val st = if (e.natural()) {
            // (sin efectos: tal cual, a 44,1 kHz, las dos orejas iguales)
            val m = NovaVozStudio.junta(xs, tr, sr, e, false)
            val r = remuestrea(m, sr, NovaVozStudio.SR); FloatArray(r.size * 2) { r[it / 2] }
        } else {
            val mono = NovaVozStudio.junta(xs, tr, sr, e, true)
            val cola = if (e.sala == "reverb_sala") 1.2 else if (e.eco > 0) 0.9 else if (e.salaMix > 0) 0.5 else 0.08
            NovaVozStudio.cadena(mono, sr, e, 0.5, cola)
        }
        File(salida, "$id-$est.wav").writeBytes(NovaVozStudio.wav(st, 2, NovaVozStudio.SR))
    }
}
fun remuestrea(x: FloatArray, de: Int, a: Int): FloatArray {
    if (de == a) return x
    val n = (x.size.toLong() * a / de).toInt(); val r = de.toDouble() / a
    return FloatArray(n) { val p = it * r; val i = p.toInt(); val f = (p - i).toFloat(); val u = x.getOrElse(i) { 0f }; val v = x.getOrElse(i + 1) { u }; u + (v - u) * f }
}
