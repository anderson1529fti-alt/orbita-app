package __PACKAGE__

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlin.math.max

/**
 * 9.0 beta 5 · Las hojas de «Buscar»: las radios de un género, lo que está por conseguir y la clave con la que YouTube deja buscar.
 */

// ================================================================ las radios de un género
@Composable
internal fun GeneroHoja(sk: Skin) {
    Ver.mira(); val p = sk.pal; val r = Buscar.radio; val g = Rebusca.GENEROS.firstOrNull { it.id == Buscar.rTag() } ?: Rebusca.GENEROS[0]; val l = r.list ?: emptyList(); val ls = rememberLazyListState(); val lv = Mov.nivel()
    Hoja("genero", sk, "Radios: ${g.nombre}", sc = null) {
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 14.dp, bottom = 6.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                TitularCabe(if (g.id.isEmpty()) "Radios populares" else "Radios de ${enFrase(g.nombre)}", sk)
                T(if (l.isEmpty()) "Las más escuchadas ahora" else if (l.size == 1) "Una emisora" else "${l.size}, de más a menos escuchadas", 14.5f * sk.tk, p.muted, Modifier.padding(top = 2.dp), lh = 1.35f, maxLines = 1)
            }
            Pais(sk)
        }
        // (otro país u otro género: desde arriba)
        val de = remember { arrayOf(r.de) }; if (de[0] != r.de) { de[0] = r.de; ls.requestScrollToItem(0) }
        LazyColumn(Modifier.fillMaxWidth(), ls, PaddingValues(bottom = Bar.inset.dp + 20.dp)) {
            if (r.stale) item("#vieja") { T("El directorio de radios no contesta ahora mismo: esta es la lista de la última vez.", 14f * sk.tk, p.muted, Modifier.padding(horizontal = 20.dp, vertical = 8.dp), lh = 1.42f) }
            if (l.isEmpty()) {
                if (r.loading) items(8, { "hueco-$it" }) { i -> Espera9(sk, i, true, Modifier.cascade(i)) }
                else if (r.err.isNotEmpty()) item("#mal") { Vacio9(if (Online.on()) "Las radios no contestan" else "Sin conexión", r.err, sk, dib = Dib.RADIO) { BotonAj("Probar otra vez", sk, Modifier.padding(top = 16.dp).spot("genero-otra"), true) { Buscar.loadRadios(true) } } }
                else item("#nada") { val aqui = Buscar.rCC(); Vacio9("Ninguna por aquí", if (aqui.isEmpty()) "El directorio no tiene radios de este género ahora mismo." else "No hay radios de este género en ${Rebusca.pais(aqui, "")}.", sk, dib = Dib.RADIO) { if (aqui.isNotEmpty()) BotonAj("Buscar en todo el mundo", sk, Modifier.padding(top = 16.dp).spot("genero-mundo"), true) { Buscar.setCC("") } } }
            }
            items(l.size, { l[it].id }, { "emisora" }) { i -> FilaEmisora(l[i], sk, "", "genero-$i", (if (lv == 0) Modifier else Modifier.animateItem()).cascade(i)) { Buscar.playStation(l[i].id, l) } }
        }
    }
}
/** «Rock» → «rock» (en mitad de una frase), pero «K-pop» o «R&B» se quedan como son. */
internal fun enFrase(s: String): String = if (s.length > 1 && s[0].isUpperCase() && s[1].isLowerCase()) s.replaceFirstChar { it.lowercase() } else s

// ================================================================ por conseguir
/** Las canciones que quieres tener: dónde están y, cuando una ya ha llegado a tu música, se nota. */
@Composable
internal fun DeseosHoja(sk: Skin) {
    Ver.mira(); val p = sk.pal; val n = Ver.n; val l = remember(n) { Deseos.all().asReversed() }; val ls = rememberLazyListState(); val lv = Mov.nivel(); var abierta by remember { mutableStateOf("") }
    val tengo = remember(n, UiState.tracks) { l.associate { Json.s(it["id"]) to Recos.inLibrary(Json.s(it["title"]), Json.s(it["artist"]))?.id } }
    Hoja("conseguir", sk, "Por conseguir", sc = null) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 8.dp)) { Titular("Por conseguir", sk); if (l.isNotEmpty()) T("Cuando las tengas en el móvil, aparecerán aquí con su portada.", 14.5f * sk.tk, p.muted, Modifier.padding(top = 2.dp), lh = 1.4f) }
        LazyColumn(Modifier.fillMaxWidth(), ls, PaddingValues(bottom = Bar.inset.dp + 20.dp)) {
            if (l.isEmpty()) item("#nada") { Vacio9("Nada apuntado", "Cuando algo te guste y no lo tengas, toca su «+» al buscarlo y se guarda aquí.", sk, dib = Dib.SUMA) }
            items(l.size, { Json.s(l[it]["id"]) }) { i -> Deseo9(l[i], tengo[Json.s(l[i]["id"])], abierta == Json.s(l[i]["id"]), sk, "conseguir-$i", (if (lv == 0) Modifier else Modifier.animateItem()).cascade(i)) { val id = Json.s(l[i]["id"]); abierta = if (abierta == id) "" else id } }
        }
    }
}
@Composable
private fun Deseo9(x: Map<String, Any?>, mia: String?, abierta: Boolean, sk: Skin, sitio: String, modifier: Modifier, abre: () -> Unit) {
    val p = sk.pal; val titulo = Json.s(x["title"]); val artista = Json.s(x["artist"]); val porque = Json.s(x["why"]); val t = remember(mia) { mia?.let { Lib.byId(it) }?.let { Player.uiTrack(it) } }; val gira = enciende(abierta)
    Column(modifier.fillMaxWidth()) {
        Renglon9(sk, mia != null && mia == UiState.nowId, sitio, Modifier, x["id"], cara = { if (t != null) Cover(t, sk, 50f, 10f) else Box(Modifier.size(50.dp).background(ink(.08f), sk.r(10f)), contentAlignment = Alignment.Center) { Dibuja(Dib.MUSICA, 22f, p.muted) } },
            fin = { Box(Modifier.size(44.dp).graphicsLayer { rotationZ = 90 * gira.value }, contentAlignment = Alignment.Center) { Dibuja(Dib.SIGUE, 20f, p.muted) } }, toca = abre) {
            T(titulo, 16f * sk.tk, p.fg, weight = FontWeight.Bold, lh = 1.3f, maxLines = 1)
            T(if (mia != null) "Ya la tienes" else listOf(artista, porque).filter { it.isNotEmpty() }.joinToString(", ").ifEmpty { "Sin artista" }, 14f * sk.tk, if (mia != null) p.good else p.muted, lh = 1.35f, maxLines = 1, weight = if (mia != null) FontWeight.SemiBold else FontWeight.Normal)
        }
        Abre(abierta) {
            HFlow(8.dp, 8.dp, Modifier.padding(start = 83.dp, end = 20.dp, top = 2.dp, bottom = 14.dp)) {
                if (mia != null) BotonAj("Ponerla", sk, Modifier.spot("$sitio-pon"), true) { Buscar.playLib(mia) }
                else { BotonAj("Oír un trozo", sk, Modifier.spot("$sitio-oye"), true) { Hojas.fuera("conseguir"); Buscar.otraVez("$titulo $artista".trim()) }; for ((n, url) in Buscar.links(titulo, artista)) BotonAj(n, sk, Modifier) { Nativo.openExternal(url) } }
                BotonAj("Quitar", sk, Modifier.spot("$sitio-quita")) { Deseos.del(Json.s(x["id"])) }
            }
        }
    }
}

// ================================================================ la clave de YouTube
@Composable
internal fun ClaveHoja(sk: Skin) {
    Ver.mira(); val p = sk.pal; val clave = Tubo.key()
    Hoja("claveyt", sk, "Clave de YouTube") {
        Titular("Buscar en YouTube desde aquí", sk)
        T("Google da gratis una clave con la que se pueden hacer unas 100 búsquedas al día. No pide tarjeta y se saca una sola vez.", 15f * sk.tk, p.muted, Modifier.padding(top = 6.dp), lh = 1.45f)
        Column(Modifier.padding(top = 18.dp), Arrangement.spacedBy(14.dp)) {
            Paso9(1, "Entra en la consola de Google con tu cuenta y crea un proyecto: el nombre da igual.", sk) { BotonAj("Abrir la consola", sk, Modifier.padding(top = 10.dp).spot("clave-consola")) { Nativo.openExternal("https://console.cloud.google.com/projectcreate") } }
            Paso9(2, "Busca «YouTube Data API v3» y pulsa «Habilitar».", sk) { BotonAj("Ir a esa página", sk, Modifier.padding(top = 10.dp).spot("clave-api")) { Nativo.openExternal("https://console.cloud.google.com/apis/library/youtube.googleapis.com") } }
            Paso9(3, "En «Credenciales», pulsa «Crear credenciales» y elige «Clave de API».", sk) { BotonAj("Ir a Credenciales", sk, Modifier.padding(top = 10.dp).spot("clave-cred")) { Nativo.openExternal("https://console.cloud.google.com/apis/credentials") } }
            Paso9(4, "Cópiala y pégala aquí:", sk) { CampoAj(clave, "Empieza por AIza", sk, Modifier.padding(top = 10.dp).spot("clave-campo"), max = 60, clave = true) { if (it.isEmpty()) Buscar.quitaClave() else if (Buscar.guardaClave(it)) Hojas.fuera("claveyt") } }
        }
        T("Se queda guardada solo en este móvil.", 14f * sk.tk, p.muted, Modifier.padding(top = 16.dp), lh = 1.4f)
        if (clave.isNotEmpty()) Row(Modifier.padding(top = 12.dp)) { BotonSeguro("Quitar la clave", sk, Modifier.spot("clave-quita")) { Buscar.quitaClave() } }
    }
}
@Composable
private fun Paso9(n: Int, texto: String, sk: Skin, mas: @Composable () -> Unit) =
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(14.dp)) {
        Box(Modifier.size(30.dp).background(ink(.1f), CircleShape), contentAlignment = Alignment.Center) { T("$n", 15f, sk.pal.fg, weight = FontWeight.Bold, lh = 1f, num = true) }
        Column(Modifier.weight(1f).padding(top = 4.dp)) { T(texto, 15.5f * sk.tk, sk.pal.fg, lh = 1.42f); mas() }
    }
