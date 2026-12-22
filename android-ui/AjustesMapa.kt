package __PACKAGE__

import __PACKAGE__.AjustesBusca.Mando
import __PACKAGE__.AjustesBusca.Pan
import __PACKAGE__.AjustesBusca.Seccion

/**
 * 9.0 · Qué hay en los Ajustes: los siete apartados, sus recuadros y sus mandos, con el nombre que se ve y las palabras con
 * las que alguien los buscaría. Las pantallas usan estas mismas listas de opciones, así que lo que se encuentra es lo que
 * hay; pruebas/ajustes comprueba que cada mando de aquí está en su pantalla, y al revés.
 */
internal object AjustesMapa {
    // ---------------------------------------------------------------- las opciones, con los nombres que se ven
    val MODO = listOf("oscuro" to "Oscuro", "claro" to "Claro", "negro" to "Negro puro")
    /** Los colores de la app; «tuyo» es el que se hace a mano. */
    val COLOR = Momento.THEMES.map { it.id to when (it.id) { "cover" -> "La portada"; "custom" -> "El tuyo"; else -> it.name } }
    val TINTE = listOf("orbita" to "Violeta", "color" to "Tu color", "gris" to "Grises")
    val ESQUINAS = listOf("redondo" to "Redondas", "suave" to "Suaves", "recto" to "Rectas")
    val LETRA = listOf("orbita" to "Órbita", "limpia" to "Limpia", "retro" to "Retro")
    val TEXTO = listOf("s" to "Pequeño", "m" to "Normal", "l" to "Grande")
    val FONDO = listOf("aurora" to "Aurora", "quieto" to "Quieto", "portada" to "Portada", "negro" to "Negro")
    val REPRO = listOf("clasico" to "Clásico", "sangre" to "Portada", "vinilo" to "Vinilo", "compacto" to "Compacto")
    val MEZCLA = Mezcla.MIX_ORDER.map { it to Mezcla.MIX_STYLES.getValue(it).first }
    val CUERPO = listOf("mascota" to "Mascota", "circulo" to "Círculo de siempre")
    val CUANDO = listOf("siempre" to "Todas", "aveces" to "1 de cada 3", "inicio" to "Al empezar", "nunca" to "Nunca")
    val QUIEN = listOf("nova" to "Su voz", "mine" to "Mi voz", "mix" to "Las dos")
    val INICIO = listOf("nueva" to "Con todo", "limpia" to "Más limpia")
    val SE_ABRE = listOf("inicio" to "Ahora", "biblioteca" to "Música", "buscar" to "Buscar", "tu" to "Tú")
    val BOTONES = listOf("normal" to "Normales", "grande" to "Grandes")
    val TUMBADO = listOf("dos" to "Dos columnas", "una" to "Una columna")
    val SUENA = listOf("suave" to "Suave", "daily" to "Tu mezcla del día", "favs" to "Tus favoritas", "radio" to "La radio de Nova", "list" to "Una lista")
    val POSPONE = listOf("5" to "5 min", "10" to "10 min", "15" to "15 min")
    /** Lo que ocupa Órbita, por partes (en el orden de [Peso.partes]). */
    val PESO = listOf("Remixes y mezclas", "Voces y cerebros", "Portadas y letras", "Tus grabaciones", "Lo que sé de ti", "Canciones del karaoke", "Canciones traídas a Órbita")

    /** Los nombres cortos del ecualizador (los largos no caben en una ficha). */
    fun eq(id: String): String = when (id) { "graves" -> "Más graves"; "voces" -> "Más voz"; "agudos" -> "Más agudos"; "noche" -> "Noche"; else -> Mezcla.eqPreset(id)?.name ?: "" }
    /** Todos los del ecualizador: los de siempre, el que se dibuja a mano y los míos. */
    fun ecualizadores(): List<Pair<String, String>> = Mezcla.EQ_PRESETS.map { it.id to eq(it.id) } + Mezcla.eqMine().map { "mine-" + Json.s(it["id"]) to Json.s(it["name"]) }
    private fun Iterable<Pair<String, String>>.nombres() = map { it.second }

    // ---------------------------------------------------------------- el mapa
    val MAPA: List<Seccion> = listOf(
        Seccion("asp", "Aspecto", "diseño apariencia tema personalizar cambiar bonito", listOf(
            Pan("tema", "Tema", "temas estilo look aspecto", listOf(
                Mando("tema.lista", "", "tema") { Estilos.LIST.map { it.name } + Estilos.mine().map { Json.s(it["name"]) } },
                Mando("tema.guarda", "Guardar mi tema", "crear tema propio mis temas nombre borrar"))),
            Pan("color", "Color", "colores tono pintar", listOf(
                Mando("color.lista", "", "color de la app acento") { COLOR.nombres() },
                Mando("color.tuyo", "Intensidad", "color propio a mi gusto saturacion segundo color fondos y textos") { listOf("Segundo color", "Fondos y textos") },
                Mando("color.modo", "Modo", "noche dia modo oscuro claro amoled oled bateria pantalla negra") { MODO.nombres() })),
            Pan("forma", "Forma y letra", "personaliza fuente tipografia", listOf(
                Mando("forma.esquinas", "Esquinas", "bordes redondos cuadrados") { ESQUINAS.nombres() },
                Mando("forma.titulos", "Letra de los títulos", "fuente tipografia tipo de letra") { LETRA.nombres() },
                Mando("forma.texto", "Tamaño del texto", "letra grande letra pequeña leer mejor vista") { TEXTO.nombres() },
                Mando("forma.fondo", "Fondo", "imagen de fondo luces detras") { FONDO.nombres() },
                Mando("forma.brillo", "Brillo de los efectos", "resplandor neon luz efectos"),
                Mando("forma.cristal", "Recuadros de cristal", "transparente glass vidrio"))),
            Pan("mueve", "Movimiento", "animaciones rendimiento bateria va lento fluidez", listOf(
                Mando("mueve.anim", "Animaciones", "rapido lento quieto particulas gastar menos bateria rendimiento") { Uso.ANIM.nombres() },
                Mando("mueve.sistema", "Animar aunque el móvil no anime", "animaciones quitadas ahorro de bateria opciones de desarrollo"),
                Mando("mueve.luces", "Luces con la música", "halo latido ritmo destellos"),
                Mando("mueve.vibra", "Vibración al tocar", "haptico vibrar toque"),
                Mando("mueve.abrir", "Animación al abrir", "entrada intro arranque inicio de la app") { Entradas.OPCIONES.nombres() })),
            Pan("repro", "Reproductor", "pantalla de la cancion diseño portadas", listOf(
                Mando("repro.diseno", "Diseño del reproductor", "pantalla de la cancion") { REPRO.nombres() },
                Mando("repro.paso", "Al cambiar de canción", "transicion de la portada pasar") { Diseno.PASO.nombres() },
                Mando("repro.ve", "Qué se ve en el reproductor", "informacion datos mostrar minutos kbps") { Uso.INFO.nombres() })))),
        Seccion("nov", "Nova", "dj locutora mascota asistente", listOf(
            Pan("como", "Cómo es", "personalidad mascota caracter forma de ser", listOf(
                Mando("como.caracter", "Personalidad", "caracter humor forma de hablar") { Nova.PERSONAS.values.map { it.name } },
                Mando("como.cuerpo", "Cuerpo", "mascota muñeco animacion quitar mascota") { CUERPO.nombres() },
                Mando("como.color", "Del color de la portada", "color de la mascota"),
                Mando("como.nombre", "Su nombre", "cambiar el nombre de nova llamar dj"))),
            Pan("habla", "Cuándo presenta", "hablar canciones radio callar silencio presentar", listOf(
                Mando("habla.cuando", "", "cuando habla presentar canciones menos") { CUANDO.nombres() },
                Mando("habla.quien", "Quién presenta", "grabar mi voz por turnos") { QUIEN.nombres() })),
            Pan("voz", "Su voz", "voz propia hd kokoro piper presentadora robot hablar callar silencio quitar voz", listOf(
                Mando("voz.on", "", "callar"),
                Mando("voz.cual", "Cambiar de voz", "voz propia hd natural robotica instalar descargar idiomas voces del sistema mujer hombre"),
                Mando("voz.estilo", "Estilo", "estilo de voz efectos cadena") { VozEstudio.IDS.map { VozEstudio.nombre(it) } },
                Mando("voz.vel", "Velocidad", "hablar mas despacio rapido lento velocidad de la voz"),
                Mando("voz.tono", "Tono", "voz grave aguda tono de la voz"),
                Mando("voz.firma", "Sintonía de Nova", "firma jingle cortinilla remixed by"),
                Mando("voz.prueba", "Escuchar cómo queda", "probar voz oir"))),
            Pan("sabe", "Lo que sabe", "nombre memoria cerebro ia inteligencia", listOf(
                Mando("sabe.nombre", "Cómo te llama", "mi nombre como me llamo"),
                Mando("sabe.ver", "Lo que sé de ti", "memoria recuerdos gustos borrar mis datos privacidad"),
                Mando("sabe.ciudad", "Tu ciudad", "tiempo clima ubicacion donde vivo"),
                Mando("sabe.entiende", "Entenderte sin internet", "comprension cerebro ordenes"),
                Mando("sabe.escucha", "Escucharte sin internet", "microfono reconocimiento de voz del movil dictado"),
                Mando("sabe.grande", "Cerebro grande", "conversar charlar modelo ia descargar sin internet"))))),
        Seccion("son", "Sonido", "audio musica oir escuchar", listOf(
            Pan("entre", "Entre canciones", "fundido mezclas transicion crossfade cruce", listOf(
                Mando("entre.estilo", "", "mezcla fundido transicion crossfade") { MEZCLA.nombres() },
                Mando("entre.dura", "Duración del cruce", "segundos fundido largo corto"),
                Mando("entre.largas", "Mezclas largas", "compases dj"))),
            Pan("eq", "Ecualizador", "graves agudos bajos preajustes sonido", listOf(
                Mando("eq.on", "", "quitar"),
                Mando("eq.ajuste", "", "ecualizador ajuste") { ecualizadores().nombres() },
                Mando("eq.bandas", "Las diez bandas", "graves medios agudos bajos frecuencias hercios a mano"),
                Mando("eq.guarda", "Guardar mi ecualizador", "nombre ajuste propio borrar"))),
            Pan("vol", "Volumen", "mas alto fuerte bajito", listOf(
                Mando("vol.igual", "Volumen igualado", "normalizar mismo volumen canciones bajitas"),
                Mando("vol.directo", "Sonido directo", "calidad original sin efectos hifi puro"))))),
        Seccion("des", "Despertador", "alarma despertar mañana", listOf(
            Pan("hora", "Hora", "alarma dias", listOf(
                Mando("hora.on", "", "alarma"),
                Mando("hora.ruedas", "", "hora de la alarma"),
                Mando("hora.dias", "Días", "repetir entre semana fin de semana") { Alarma.DAYS.map { (_, _, n) -> n.replaceFirstChar { it.uppercase() } } })),
            Pan("suena", "Con qué te despierta", "musica volumen tono de alarma", listOf(
                Mando("suena.musica", "", "musica para despertar") { SUENA.nombres() },
                Mando("suena.minimo", "Volumen mínimo", "volumen del despertador fuerte"),
                Mando("suena.saludo", "Nova te da los buenos días", "saludo hora tiempo"),
                Mando("suena.pospone", "Posponer", "repetir snooze cinco minutos mas") { POSPONE.nombres() },
                Mando("suena.prueba", "Probar ahora", "probar el despertador alarma"))))),
        Seccion("ini", "Inicio", "pantalla principal ahora pestañas portada", listOf(
            Pan("dis", "Diseño", "inicio minimal sencillo limpio", listOf(
                Mando("dis.diseno", "", "diseño de inicio") { INICIO.nombres() })),
            Pan("plato", "Debajo de Nova", "vinilo portada grande visualizador disco tocadiscos", listOf(
                Mando("plato.cual", "", "visualizador disco debajo de nova") { Plato.MODOS.nombres() })),
            Pan("tabs", "Pestañas", "barra de abajo orden ordenar esconder ocultar menu", listOf(
                Mando("tabs.lista", "", "pestaña barra de abajo") { TABS.map { it.nombre } })),
            Pan("ve", "Qué se ve en Inicio", "quitar ocultar mostrar recomendaciones", listOf(
                Mando("ve.que", "", "pantalla de inicio recomendaciones deezer") { listOf("Para ti hoy", "Propuestas de Nova", "Descubre canciones", "Cinta de titulares") },
                Mando("ve.abre", "Órbita se abre en", "primera pantalla al abrir empezar") { SE_ABRE.nombres() })),
            Pan("gestos", "Gestos y tamaño", "forma de usarla deslizar dedo", listOf(
                Mando("gestos.lados", "Deslizar para cambiar de canción", "gesto a los lados siguiente anterior"),
                Mando("gestos.arriba", "Subir la barra para abrir el reproductor", "gesto arriba"),
                Mando("gestos.abajo", "Bajar el reproductor para cerrarlo", "gesto abajo"),
                Mando("gestos.doble", "Dos toques en la portada", "doble toque me gusta pausa"),
                Mando("gestos.tam", "Botones", "tamaño botones grandes controles") { BOTONES.nombres() },
                Mando("gestos.ancho", "Con el móvil tumbado", "horizontal tablet columnas girar apaisado") { TUMBADO.nombres() })))),
        Seccion("cop", "Copia", "copia de seguridad espacio guardar datos", listOf(
            Pan("hacer", "Copia de seguridad", "copia restaurar guardar backup exportar cambiar de movil", listOf(
                Mando("hacer.copia", "Hacer copia", "exportar backup guardar"),
                Mando("hacer.restaura", "Restaurar", "recuperar importar copia"))),
            Pan("pesa", "Lo que ocupa Órbita", "espacio almacenamiento memoria megas gigas lleno", listOf(
                Mando("pesa.lista", "", "espacio ocupa") { PESO },
                Mando("pesa.vacia", "Vaciar portadas y letras", "borrar cache liberar espacio limpiar"))))),
        Seccion("app", "Permisos", "version app ayuda", listOf(
            Pan("perm", "Permisos", "microfono musica alarmas notificaciones", listOf(
                Mando("perm.musica", "Tu música", "permiso canciones del movil archivos"),
                Mando("perm.micro", "Micrófono", "permiso hablar grabar"),
                Mando("perm.avisos", "Avisos y alarmas", "permiso notificaciones"),
                Mando("perm.bloqueo", "Pantalla de bloqueo", "controles notificacion segundo plano se corta bateria"))),
            Pan("fuera", "Fuera de Órbita", "widget compartir texto a voz", listOf(
                Mando("fuera.widget", "Widget", "pantalla de inicio del movil"),
                Mando("fuera.comparte", "Compartir con Órbita", "youtube whatsapp archivos enviar"),
                Mando("fuera.voz", "Voz del móvil", "motor de voz google texto a voz"))),
            Pan("clave", "Clave de la IA", "claude api key inteligencia artificial", listOf(
                Mando("clave.campo", "", "clave"))),
            Pan("ver", "Versión de Órbita", "novedades actualizacion numero", listOf(
                Mando("ver.busca", "Buscar actualización", "version nueva actualizar"),
                Mando("ver.nuevo", "Qué hay de nuevo", "novedades cambios de esta version"),
                Mando("ver.bienvenida", "Ver la bienvenida", "tutorial ayuda empezar"),
                Mando("ver.diagnostico", "Copiar diagnóstico", "fallo problema error soporte"))))))

    /** Lo que se puede buscar ahora mismo (los temas y los ecualizadores propios cambian). */
    fun sitios(): List<AjustesBusca.Sitio> = AjustesBusca.sitios(MAPA)
    fun nombre(sec: String): String = MAPA.firstOrNull { it.id == sec }?.nombre ?: ""
    fun dibujo(sec: String): Dibujo = when (sec) { "asp" -> Dib.ASPECTO; "son" -> Dib.SONIDO; "nov" -> Dib.CHARLA; "ini" -> Dib.CASA; "des" -> Dib.RELOJ; "cop" -> Dib.COPIA; else -> Dib.ESCUDO }
}
