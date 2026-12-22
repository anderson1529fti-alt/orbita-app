package __PACKAGE__

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color

/** 9.0 · Un dibujo de la app nueva, en un cuadro de 24: lo que va en línea y lo que va relleno. */
internal class Dibujo(val linea: String, val lleno: String = "")

/** Los dibujos de Inicio, la barra de abajo, los Ajustes y el Karaoke (todos de la misma mano: línea de 2, puntas redondas). */
internal object Dib {
    /** Un círculo, como trazo. */
    private fun o(x: Float, y: Float, r: Float): String = "M${x - r} ${y}a$r $r 0 1 0 ${2 * r} 0a$r $r 0 1 0 ${-2 * r} 0"

    val AJUSTES = Dibujo("M4 7h9M18 7h2M4 17h2M11 17h9" + o(15.5f, 7f, 2.4f) + o(8.5f, 17f, 2.4f))
    val MIC = Dibujo("M12 3.5a3 3 0 0 1 3 3v5a3 3 0 0 1-6 0v-5a3 3 0 0 1 3-3zM5.5 11.5a6.5 6.5 0 0 0 13 0M12 18v3")
    val MANDA = Dibujo("M12 19V5.5M6 11l6-6 6 6")
    val PARA = Dibujo("", "M8.6 6.6h6.8a2 2 0 0 1 2 2v6.8a2 2 0 0 1-2 2H8.6a2 2 0 0 1-2-2V8.6a2 2 0 0 1 2-2z")
    val BAJA = Dibujo("M6 9.5l6 6 6-6")
    val ATRAS = Dibujo("M15 5l-7 7 7 7")
    val SIGUE = Dibujo("M9 5l7 7-7 7")
    val SUMA = Dibujo("M12 5v14M5 12h14")
    val OTRAS = Dibujo("M19.5 12a7.5 7.5 0 1 1-2.3-5.4M19.5 3.5v4h-4")
    val MAS = Dibujo("", o(12f, 5f, 1.9f) + o(12f, 12f, 1.9f) + o(12f, 19f, 1.9f))
    val PLAY = Dibujo("", "M8 5.2v13.6a.8.8 0 0 0 1.22.68l11-6.8a.8.8 0 0 0 0-1.36l-11-6.8A.8.8 0 0 0 8 5.2z")
    val PAUSA = Dibujo("", "M7.8 5h1.4a1.3 1.3 0 0 1 1.3 1.3v11.4a1.3 1.3 0 0 1-1.3 1.3H7.8a1.3 1.3 0 0 1-1.3-1.3V6.3A1.3 1.3 0 0 1 7.8 5zM14.8 5h1.4a1.3 1.3 0 0 1 1.3 1.3v11.4a1.3 1.3 0 0 1-1.3 1.3h-1.4a1.3 1.3 0 0 1-1.3-1.3V6.3A1.3 1.3 0 0 1 14.8 5z")
    val SIG = Dibujo("M18.5 5.5v13", "M5.5 6.2v11.6a.8.8 0 0 0 1.25.66l8.4-5.8a.8.8 0 0 0 0-1.32l-8.4-5.8a.8.8 0 0 0-1.25.66z")
    val ANT = Dibujo("M5.5 5.5v13", "M18.5 6.2v11.6a.8.8 0 0 1-1.25.66l-8.4-5.8a.8.8 0 0 1 0-1.32l8.4-5.8a.8.8 0 0 1 1.25.66z")
    val ALEATORIO = Dibujo("M3.5 7h2.9c2 0 3.4 1 4.4 2.6l2.4 4.8c1 1.6 2.4 2.6 4.4 2.6h2.9M3.5 17h2.9c1.5 0 2.7-.6 3.6-1.6M14 8.6c.9-1 2.1-1.6 3.6-1.6h2.9M18 4.5L20.5 7 18 9.5M18 14.5l2.5 2.5-2.5 2.5")
    val REPITE = Dibujo("M17 3.2l3 3-3 3M20 6.2H8.2A4.2 4.2 0 0 0 4 10.4v.9M7 20.8l-3-3 3-3M4 17.8h11.8a4.2 4.2 0 0 0 4.2-4.2v-.9")
    val CORAZON = "M12 20s-7.5-4.6-7.5-10.2A4.2 4.2 0 0 1 12 7.4a4.2 4.2 0 0 1 7.5 2.4C19.5 15.4 12 20 12 20z"
    val CHARLA = Dibujo("M4.5 6.5a2 2 0 0 1 2-2h11a2 2 0 0 1 2 2v7.5a2 2 0 0 1-2 2H11l-4.5 4v-4a2 2 0 0 1-2-2zM8.5 9h7M8.5 12h4")
    val RULETA = Dibujo("M12 3.5a8.5 8.5 0 1 1-7.8 5.1M4 3.8v5h5" + o(12f, 12f, 2.6f))
    val RADIO = Dibujo("M7.8 7.8a6 6 0 0 0 0 8.4M16.2 7.8a6 6 0 0 1 0 8.4M4.9 4.9a10 10 0 0 0 0 14.2M19.1 4.9a10 10 0 0 1 0 14.2", o(12f, 12f, 2.2f))
    val MEZCLA = Dibujo("M6 4v6M6 15v5M12 4v2M12 11v9M18 4v9M18 18v2M3.5 12.5h5M9.5 8.5h5M15.5 15.5h5")
    val REMIX = Dibujo("M20.5 12A8.5 8.5 0 1 1 12 3.5M17 3v7.5" + o(12f, 12f, 2.5f), o(15.3f, 10.5f, 1.9f))
    val RELOJ = Dibujo("M12 8.5V13l3 2M5 4.5L3 6.5M19 4.5l2 2" + o(12f, 13f, 7.5f))
    // las pestañas
    val AHORA = Dibujo(o(12f, 12f, 8.5f) + o(12f, 12f, 3f))
    val BUSCAR = Dibujo("M20 20l-4.5-4.5" + o(11f, 11f, 6.5f))
    val MUSICA = Dibujo("M9.5 17.5V6l10-2v11.5" + o(7f, 17.5f, 2.5f) + o(17f, 15.5f, 2.5f))
    val CANTA = Dibujo("M14.6 4.2a4.2 4.2 0 1 1 5.2 5.2M13.4 6.1l4.5 4.5M13 8.2L4.6 17.3a1.5 1.5 0 0 0 .1 2a1.5 1.5 0 0 0 2 .1L15.8 11")
    val LISTAS = Dibujo("M4 6h16M4 12h10M4 18h7M17 11v7" + o(15.2f, 18f, 1.8f))
    val TU = Dibujo("M5 20c.6-3.8 3.4-5.5 7-5.5s6.4 1.7 7 5.5" + o(12f, 8f, 4f))
    // los Ajustes
    val SONIDO = Dibujo("M4 12v2M8 9v8M12 5v14M16 8v9M20 11v3")
    val ASPECTO = Dibujo("M12 3.5c4 4.3 6 7.4 6 10a6 6 0 0 1-12 0c0-2.6 2-5.7 6-10z")
    val CASA = Dibujo("M4 11l8-7 8 7v8.5h-5.5V14h-5v5.5H4z")
    val COPIA = Dibujo("M12 4v10M8 10.5l4 4 4-4M4.5 15v4.5h15V15")
    val APP = Dibujo("M12 8v.1M12 11.5V16.5" + o(12f, 12f, 8.5f))
    val BIEN = Dibujo("M5 12.5l4.5 4.5L19 7.5")
    val SUBE = Dibujo("M12 18.5V6M6.5 11.5L12 6l5.5 5.5")
    val BAJAR = Dibujo("M12 5.5V18M6.5 12.5L12 18l5.5-5.5")
    val QUITA = Dibujo("M6 6l12 12M18 6L6 18")
    val ESCUDO = Dibujo("M12 3.5l7 2.7v5.3c0 4.3-2.9 7.3-7 9-4.1-1.7-7-4.7-7-9V6.2zM8.8 12l2.3 2.3 4.2-4.4")
    val LLAVE = Dibujo("M11 13l8.5-8.5M16 8l2.5 2.5" + o(8f, 16f, 4f))
    val CEREBRO = Dibujo("M12 5.5c-2-2-6-1.3-6.3 1.8-2.5 1-2.7 4.6-.7 6-.4 3 2.5 4.9 4.7 3.7.9 1.3 2.3 1.3 2.3 0zM12 5.5c2-2 6-1.3 6.3 1.8 2.5 1 2.7 4.6.7 6 .4 3-2.5 4.9-4.7 3.7-.9 1.3-2.3 1.3-2.3 0")
    // el Karaoke
    val ESTRELLA = Dibujo("M12 3.8l2.5 5.2 5.7.7-4.2 3.9 1.1 5.6L12 16.5l-5.1 2.7L8 13.6 3.8 9.7l5.7-.7z")
    val NIVEL = Dibujo("M6 18v-4M12 18V10M18 18V5")
    val GRABA = Dibujo(o(12f, 12f, 8f), o(12f, 12f, 3.6f))
    val CASCOS = Dibujo("M5 13a7 7 0 0 1 14 0M5 13v3.5a1.5 1.5 0 0 0 3 0V14.5a1.5 1.5 0 0 0-3 0M19 13v3.5a1.5 1.5 0 0 1-3 0V14.5a1.5 1.5 0 0 1 3 0")
}

@Composable
internal fun Dibuja(d: Dibujo, size: Float, color: Color, modifier: Modifier = Modifier, sw: Float = 2f) {
    if (d.lleno.isEmpty()) Ico(d.linea, size, color, modifier, sw = sw)
    else if (d.linea.isEmpty()) Ico(d.lleno, size, color, modifier, fill = true)
    else Box(modifier) { Ico(d.linea, size, color, sw = sw); Ico(d.lleno, size, color, fill = true) }
}
