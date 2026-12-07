package __PACKAGE__

/**
 * Fase 4, parte 2 · «Órbita se ha actualizado»: lo nuevo de la versión que se acaba de instalar, una vez (lo que la web
 * enseñaba con «showNews»). Lo de cada versión, con lo que va en negrita entre asteriscos dobles.
 */
object Novedades {
    val NEWS = mapOf(
        "8.0" to listOf(
            "**Nova DJ Studio (fase 1): efectos.** Órbita tiene su propio motor de efectos, con 30: filtros (paso bajo, alto y banda, notch, resonante, peine y formante), ecos (ping-pong, dub, de cinta, beat repeat y al revés), reverbs (sala, placa, muelle, shimmer y al revés), distorsión (saturación, válvula, bitcrusher, lo-fi y waveshaper), dinámica (ecualizador, compresor y limitador) y creativos (stutter, slicer, puerta rítmica y frenazos de cinta y de vinilo).",
            "**Los remix de Nova, con efectos:** una sala que crece en los fundidos, ecos en los filtros, bombeo o sonido de consola en los bucles, una despedida con reverb y, en el total, ecualizador y compresor según el estilo.",
            "**El Estudio:** la Cabina de DJ crece y pasa a ser el Estudio. Toca una canción para ponerle tus efectos (con sus mandos), toca «Efectos del total» para los de todo el remix, y elige si Nova pone los suyos. Se guarda con el proyecto. Pídeselo a Nova: «abre el estudio».",
            "**La revisión de Nova:** al acabar un remix, Nova mide su volumen (como las plataformas), los picos y si una canción suena mucho más fuerte que otra, y te lo dice.",
            "**Efectos que se mueven (fase 2):** cualquier mando de un efecto se mueve con el tiempo. En el Estudio, abre un efecto tuyo y toca «Mover con el tiempo»: dibuja su curva con el dedo, usa una rampa hecha (sube, baja, sube y baja o sube al final) o ponle un vaivén al ritmo (ola, triángulo, cuadrada, sierra o al azar; de un cuarto de golpe a 8 compases).",
            "**Nova también los mueve:** la primera canción entra sorda y su filtro se abre; antes de un corte, la música pierde los graves y se llena de sala; en los bucles, la puerta bombea cada vez más deprisa; los ecos se van rebotando y oscureciéndose; y en chill la que se va respira con un filtro que va y viene.",
            "**Cerebros:** en Ajustes › Cerebros salen los tamaños nuevos (grande y muy grande) aunque Android diga algo menos de memoria de la que pone la caja de tu móvil. Si uno va justo para tu móvil, te lo dice.",
            "**Nova entiende tus canciones (fase 3):** al escuchar una canción, Nova encuentra sus partes (intro, estrofa, estribillo, subida, drop, puente y final) y dónde empiezan sus frases. En sus remix elige el trozo de cada una desde el estribillo o el drop y pasa a la siguiente justo donde acaba una parte.",
            "**Las partes, en el Estudio:** toca una canción y, debajo de su onda, salen sus partes en colores. Toca una y su trozo pasa a ser esa parte.",
            "**Más rápido la segunda vez:** lo que Nova aprende al escuchar una canción se guarda, así que no la vuelve a escuchar en el siguiente remix.",
            "**El sintetizador de Nova (fase 4):** Nova toca sus propios sonidos en los momentos fuertes de sus remix, en el tono de cada canción: subidas antes de los cortes y de los drops, redobles, golpes y caídas de graves al entrar, bajadas en los ecos, arpegios en las subidas largas y, en chill, colchones suaves en los fundidos.",
            "**Sus sonidos, en el Estudio:** en «Sonidos de Nova» los enciendes o los apagas y escuchas cada uno: subida, golpe, caída de graves, bajada, redoble, arpegio, colchón, bombo, caja, charles y palmas.",
            "**Las personalidades de Nova (fase 5):** en «Crear un remix» y en el Estudio eliges cómo pincha: Techno, House, EDM, Hip-Hop o Ambient. Cada una con sus pasos, sus efectos, sus sonidos y su caja de ritmos.",
            "**Sus arreglos:** Nova abre el remix con su caja de ritmos mientras la primera canción entra, lo cierra igual con un golpe final, hace un silencio antes de algunos cortes, rompe los trozos largos (se quedan sin graves, suben y vuelven) y añade algún redoble al acabar las frases.",
            "**Pídeselo con tus palabras:** escribe cómo lo quieres («convierte esta pop en techno melódico y mantén la voz») y Nova lo entiende: el estilo, «melódico», con o sin voz, largo o corto. También se lo puedes decir en el chat.",
            "**Las 4 pistas (fase 6):** con el separador de pistas (se descarga una vez, 60 MB, y funciona en tu móvil junto al de voces), Nova separa cada canción en voz, batería, bajo y lo demás. En algunos fundidos mezcla por pistas: la nueva entra solo con su batería, a mitad se cambian los bajos de verdad y la que se va acaba en su batería. Y sus roturas se quedan sin batería ni bajo de verdad.",
            "**Tus pistas, en el Estudio:** toca una canción y, en «Sus pistas», baja o quita su voz, su batería, su bajo o lo demás (por ejemplo, solo su batería y su voz). En «Escúchalas», oye cada pista sola.",
            "**Revisado y masterizado (fase 7):** Nova escucha cada remix entero antes de dártelo: iguala las canciones que se salen de volumen, baja los pasos que se amontonan, quita los graves de sobra, lleva los graves al centro y lo deja a -14 LUFS con los picos por debajo de -1 dB, como piden las plataformas. En el Estudio eliges «Plataformas» o «Fuerte».",
            "**WAV y FLAC:** al acabar el remix, «Guardar en WAV» o «Guardar en FLAC» lo deja sin pérdida en Descargas › Orbita, listo para compartir.",
        ),
        "7.0" to listOf(
            "**Remix 2.0.** El remix dura según las canciones (más o menos un minuto de cada una, o elige «Corta» o «Larga»), admite hasta 15 y Nova ordena las canciones para que sus tonos casen, como un DJ.",
            "**Estilos de remix:** fiesta, chill, reguetón o electrónica, con pasos nuevos (filtro y corte con frenazo de disco). Nova dice el nombre de cada canción antes de que entre, y con «Otra versión» lo rehace en otro orden.",
            "**Cabina de DJ:** en «Crear un remix», «Abrir la Cabina» para hacerlo tú con la ayuda de Nova: el ritmo y el tono de cada canción y si casan (verde, amarilla o roja), la órbita de los tonos, el trozo de cada una, el paso entre dos (con sus curvas de volumen, graves y filtro, que puedes mover) y «Escuchar el paso» antes de hacer el remix. Se guarda como proyecto para volver otro día.",
            "**Voces separadas:** con el separador de voces (se descarga una vez, 30 MB, y funciona en tu móvil), Nova quita la voz de la que se va en algunos pasos y hace mashups: la voz de una canción sobre la música de otra. En la Cabina eliges el paso «Mashup», si la voz de la que se va se queda o se quita, su curva en «Personalizado» y dejar una canción sin su voz.",
            "**Lo que sé de ti:** Nova recuerda tu nombre, lo que le cuentas («recuerda que…», «vivo en…», «trabajo de…») y de qué habéis hablado cada día, durante meses. Lo ves, lo cambias o lo borras todo en «Tú» › «Ver y cambiar todo lo que sé de ti». Todo se queda en tu móvil.",
            "**Cerebros más listos:** el cerebro grande tiene tres tamaños y la app te ofrece los que caben en tu móvil: ligero (1,1 GB), grande (2,5 GB, para 8 GB de memoria) y muy grande (5 GB, para 12 GB). Lee lo que sabe de ti antes de contestar y puede ponerte una canción de tu música, hacerte un remix o apuntarse algo. El cerebro pequeño entiende más formas de pedir, frases largas y dos cosas a la vez («sube el volumen y pasa a la siguiente»).",
            "**Más pulida:** las pantallas entran del lado de su pestaña, las ventanas suben un poco al abrirse, los recuadros y las listas llegan en cascada y los botones responden al tocarlos, todo según «Tu forma de usarla» › Animaciones (suaves, normales o intensas). Los números que cambian (descargas, el remix) ya no bailan, y las ventanas nuevas usan los mismos tamaños de letra que el resto."
        ),
        "6.2" to listOf(
            "**Modo claro.** En Ajustes › Tu Órbita › Modo: «Claro» pone el fondo y los recuadros claros y las letras oscuras, con los colores de tu tema (también con los temas y con el de la portada).",
            "**En tablet y con el móvil en horizontal, dos columnas:** la pantalla a la izquierda y el reproductor a la derecha, siempre a la vista, con las pestañas abajo. En vertical, como siempre.",
            "**Tu forma de usarla**, en Ajustes: el orden de las pestañas y cuáles se ven, qué hacen los gestos (deslizar la canción, los dos toques en la portada, subir la barra y bajar el reproductor), botones normales o grandes, qué información se ve (el tiempo, la calidad, de dónde viene y la siguiente canción) y las animaciones: ninguna, suaves, normales o intensas, con partículas y ondas en el fondo que se mueven con la música.",
            "**Tu Órbita › Diseño.** Elige cómo se ve Inicio (Clásico, Minimal o Portada, con la portada de lo que suena de fondo) y el reproductor (Clásico, Portada a sangre, Vinilo con un disco que gira, o Compacto), y cómo entra la canción nueva: deslizándose, fundiéndose o con un zoom.",
            "**Remix de DJ Nova.** Elige de 3 a 8 canciones (en «Ahora», junto a DJ Nova, o en el menú ⋮ de una canción) y Nova coge lo mejor de cada una, las pone al mismo ritmo sin cambiarles el tono y las mezcla como en una fiesta, con bucles, subidas y su voz de DJ: «DJ Nova presenta…». Se guarda en tu biblioteca como una canción más, con su portada, y se puede compartir.",
            "**La barra de reproducción es el visualizador:** se mueve con lo que suena y lo que ya ha sonado va con tus colores (se elige en el menú ⋮ › Visualizador). Y el reproductor ya se cierra bajándolo con el dedo, también desde la mitad.",
            "**Arreglo:** si Android volvía a abrir la pantalla de Órbita (tras un rato en segundo plano), algunos toques no hacían nada (poner una canción desde «Mi música», escribirle a Nova) y las portadas nuevas no salían.",
            "**Mezclas largas (de prueba).** Si dos canciones van a un ritmo parecido, Nova puede mezclarlas durante 16 o 32 compases y cuadrar el ritmo sin cambiar el tono, como en una sesión de club. Se enciende en Ajustes › Sonido y mezclas › «Mezclas largas».",
            "**Mezclas mejor ordenadas.** Nova ordena cada mezcla como un DJ: la energía sube y al final baja un poco (o solo baja si pides algo tranquilo, o solo sube si pides marcha), y cada canción casa con la siguiente de tono y de ritmo. Ya casi nunca van dos del mismo artista seguidas.",
            "**Vuelven las animaciones de siempre, y algunas nuevas.** El reproductor sale de la barra con la portada volando y se sube o se baja con el dedo; el corazón late al marcar una favorita; los botones rebotan con una vibración corta; la portada late con la música; y, si tu pantalla puede, todo va a 90 o 120 imágenes por segundo.",
            "**Visualizador pequeño** debajo del título, con cuatro estilos (barras, subida, ondas y flujo), y el **menú ⋮** de la canción: añadirla a una lista, compartirla, la velocidad, ponerla de tono de llamada, el temporizador, ocultarla o borrarla.",
            "**Pasos de DJ nuevos:** «A golpes» (las dos canciones se turnan en cada golpe) y «Subida» (la que se va se queda sin graves y la nueva entra de golpe). En «Automática», Nova los usa de vez en cuando; también puedes elegirlos en Ajustes › Sonido y mezclas.",
            "**Tu Órbita: temas enteros, y los tuyos.** En Ajustes eliges un tema (Obsidian, Aurora, Cyberpunk, Minimal, Glass, Crimson, Ocean o Monochrome) que cambia a la vez el color, el fondo, las esquinas, la letra y el brillo, o creas el tuyo y lo guardas con un nombre. Hay modo **Negro puro**, y el tema **Portada** cambia de color con cada canción.",
            "En «Ahora» vuelve a poner **DJ Nova** arriba. Quién habla (Nova, tu voz o las dos) sigue saliendo encima del nombre."
        ),
        "6.1" to listOf(
            "**Órbita 6.1, por dentro más ordenada.** Ya no lleva ninguna página web al arrancar: todo es de Android, también la animación de entrada (el logo con su planeta y «Tu música · tu DJ»). Se ve y se toca igual que siempre.",
            "El despertador, el widget y «Compartir con Órbita» van directos a Android, sin pasar por la parte web de antes."
        ),
        "6.0" to listOf(
            "**Órbita 6.0, la primera versión final desde la 3.9.** Por dentro ya es una app de Android de principio a fin. Se ve y se toca como siempre, y tus canciones, listas, grabaciones, letras, ajustes y escuchas pasan solas: no hay que hacer nada.",
            "**Visualizadores nuevos**, hechos con la gráfica del móvil, y en el reproductor **la letra tipo karaoke y el videoclip**.",
            "**Todas mis canciones**, **mezclas armónicas** (Nova une las que pegan de tono, como un DJ) y **Descubre**: canciones nuevas para ti, con muestras de 30 segundos.",
            "**Nova te escucha sin salir de Órbita**, entiende mejor lo que le dices con tus palabras y puede hablar con **voz propia**.",
            "**La música sigue aunque cierres Órbita** desde las apps recientes, y el «play» de los auriculares la retoma donde se quedó."
        ),
        "5.4" to listOf(
            "**Órbita ya es una app de Android de principio a fin**: tus datos, el reproductor, «Buscar», «Tu voz», la letra, el visualizador, «Tu año», el despertador y todo lo que Nova decide y recuerda los hace Android. La parte web se ha ido.",
            "Se ve y se toca igual que siempre.",
            "Tus canciones, listas, grabaciones, letras, ajustes y escuchas siguen ahí: no hay que hacer nada.",
            "YouTube se sigue viendo con su reproductor oficial (es lo único que va en una página dentro de la app, como pide YouTube)."
        )
    )
    var ver = ""; private set
    var items: List<String> = emptyList(); private set
    /** Al abrir: si esta versión trae novedades y aún no se han visto. */
    fun show() {
        val v = Ajustes.version(); val mm = v.split('.').take(2).joinToString(".")
        var list = NEWS[mm] ?: return
        val seen = Prefs.str("newsSeen", "")
        if (seen == mm) return
        // (quien llega a la 6.1 sin haber pasado por la 6.0 —desde la 3.9, por ejemplo— ve también lo de la 6.0)
        if (mm == "6.1" && seen != "6.0") list = list + NEWS.getValue("6.0")
        // (y quien llega a la 6.2 sin la 6.1 ve también lo de la 6.1, y lo de la 6.0 si tampoco la tuvo)
        if (mm == "6.2" && seen != "6.1") list = list + NEWS.getValue("6.1") + (if (seen != "6.0") NEWS.getValue("6.0") else emptyList())
        // (y quien llega a la 7.0 sin la 6.2 ve también lo de la 6.2)
        if (mm == "7.0" && seen != "6.2") list = list + NEWS.getValue("6.2")
        // (y quien llega a la 8.0 sin la 7.0 ve también lo de la 7.0)
        if (mm == "8.0" && seen != "7.0") list = list + NEWS.getValue("7.0")
        Prefs.set("newsSeen", mm)
        ver = "Versión $v instalada"; items = list
        Ventanas.open("news")
    }
}
