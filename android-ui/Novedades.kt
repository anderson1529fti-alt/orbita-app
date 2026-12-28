package __PACKAGE__

/**
 * Fase 4, parte 2 · «Órbita se ha actualizado»: lo nuevo de la versión que se acaba de instalar, una vez (lo que la web
 * enseñaba con «showNews»). Lo de cada versión, con lo que va en negrita entre asteriscos dobles.
 */
object Novedades {
    /** 9.0 beta 2 · Lo que trae cada beta de la 9.0, la de ahora la primera. Quien ya vio lo de la 9.0 ve solo las betas que le faltan ([faltan]); quien llega de una versión de antes, todo junto. */
    private val BETAS = linkedMapOf(
        5 to listOf(
            "**Buscar, todo de una vez:** escribe y salen juntas tus canciones, las de internet, las radios y los vídeos de YouTube. Te entiende aunque te equivoques al escribir, y encuentra una canción por un trozo de su letra.",
            "**Las letras que faltan, solas:** Órbita las busca por la noche, con el móvil cargando y wifi. ¿Las quieres ya? Busca algo, toca «Letras» y luego «Traerlas ahora». Ahí mismo se puede quitar.",
            "**Música, con tus canciones a la vista** nada más entrar. Con el «+» traes más y con la lupa buscas entre ellas. Los artistas y los discos se abren con todo lo suyo dentro.",
            "**Listas, todas en cuadrícula:** las tuyas y las que te hace Nova. Crea una en tres toques, ordénala con el dedo y ponla desde su portada, sin abrirla.",
            "**Tú, mes a mes:** cuánto has escuchado cada día, a quién y a qué hora. Toca un día y vuelve a poner lo que sonó. También te enseña qué escuchabas tal día como hoy, hace un mes, medio año o un año.",
            "**El reproductor cabe entero,** sin deslizar, y sus botones llevan el nombre debajo. Lo que viene después asoma abajo: tócalo y sale la cola, que se ordena con el dedo y se puede guardar como lista.",
            "**Los tres puntos de una canción, en orden:** primero ponerla o guardarla, después lo que puedes crear con ella y al final sus datos. Desde ahí llegas también a su artista y a su disco.",
            "**Portadas y letra, mejor:** las portadas salen antes, no se aplastan y gastan menos memoria. Y con la letra puesta, el verso que se canta queda en el centro.",
        ),
        4 to listOf(
            "**Remix, hecho de nuevo:** Nova mira toda tu música y te propone las parejas que mejor casan, con su porqué: mismo tono, ritmo parecido, la voz de una sobre la base de otra. Pídele otras, o elígelas tú.",
            "**Las partes, en el orden que quiera:** un remix puede abrir con el estribillo, volver a él y hacer que dos canciones se contesten. Nova distingue mejor la estrofa, la subida y el estribillo, también en el reguetón.",
            "**Sube y baja de verdad:** antes, en un remix el estribillo sonaba casi igual de fuerte que la estrofa. Ahora entra con la fuerza que tiene en tu canción.",
            "**Siete efectos nuevos:** voz troceada, bombeo, sonido que gira alrededor de tu cabeza, nota congelada, voz de robot, a medio tiempo y subidas en el tono de la canción. Cualquiera puede ir solo en la voz o solo en la base.",
            "**Doce combinaciones ya montadas,** para ponerlas de un toque: Club, Bajo el agua, Túnel 8D, Vinilo, Estadio…",
            "**Lo oyes mientras lo hace:** el remix empieza a sonar antes de estar acabado. Al final lo ves por partes: toca una para oírla o cambiarla.",
            "**El Estudio, hecho de nuevo:** el remix entero a la vista, trozo a trozo. Arrastra uno para moverlo, repítelo, cámbiale la parte, o toca lo que hay entre dos para elegir cómo se pasa. Y si te equivocas, se deshace.",
        ),
        3 to listOf(
            "**Nova se acuerda de todo:** antes olvidaba lo de hace meses. Ahora guarda cada canción que escuchas, lo que le cuentas y lo que le pides, sin límite, y Órbita abre igual de rápido.",
            "**Pregúntale:** «¿qué escuchaba en verano?», «¿cuántas veces he escuchado esta?», «¿cuál fue la primera canción que escuché contigo?», «¿cómo han cambiado mis gustos?».",
            "**Y pídeselo:** «pon lo que escuchaba en verano», «pon lo de anoche», «pon lo del coche».",
            "**Sabe con qué escuchas:** auriculares, coche o altavoz. Si no conoce tu Bluetooth, te pregunta qué es una vez.",
            "**Acierta más:** la radio, la mezcla del día y las sesiones cuentan con lo que te gusta a esa hora y donde estás. Te propone lo que sueles pedirle y, con el tiempo, en «Para ti hoy» saldrá lo que no parabas de poner hace medio año o hace uno.",
            "**Tus partes favoritas y tus fechas:** sabe qué trozo repites de una canción y cuál te saltas. Y si le dices «mañana tengo un examen» o cuándo es tu cumpleaños, ese día se acuerda.",
            "**«Lo que sé de ti», de nuevo:** Nova te lo cuenta con sus palabras y debajo está todo, para verlo, cambiarlo o borrarlo. También vale decirle «olvida lo del coche». Se queda en tu móvil y va entero en tu copia de seguridad.",
        ),
        2 to listOf(
            "**Nova oye cuándo canta alguien:** sabe dónde canta cada canción, dónde está su estribillo y dónde acaba de verdad. Al pasar de una a otra, busca que no canten dos a la vez y que nadie se quede a media frase.",
            "**Mezcla de DJ, unión a unión:** para cada cambio prueba todas las salidas, todas las entradas y ocho trucos, y se queda con lo que mejor le va a esa música. En su hoja te dice cómo casan y qué va a hacer en cada unión.",
            "**Trucos nuevos entre canciones:** «A trocitos», «Freno» y «Rebobinar». «Automática» elige el que pega con cada música; si prefieres uno fijo, está en Ajustes › Sonido › Entre canciones.",
            "**Lo que viene casa mejor:** la radio, la ruleta, «Más como esta» y las mezclas eligen la siguiente también por su ritmo, su tono y cómo suena. Tus listas siguen en tu orden.",
            "**Escucha tu música mientras el móvil carga,** también con Órbita cerrada. Con esta versión la vuelve a oír entera: estos días los cambios irán a mejor.",
            "**«Salta al estribillo»:** díselo a Nova, escrito o hablando. También entiende «otra vez el coro» y «ponme el estribillo de…» con el nombre de una canción tuya.",
        ),
    )
    private val BETA = BETAS.keys.max()
    /** Lo que traen las betas que no ha visto quien vio por última vez la [vista], de la más nueva a la más vieja. */
    fun faltan(vista: Int): List<String> = BETAS.filterKeys { it > vista }.values.flatten()
    /** Lo de esta versión ya está visto (o no hace falta: acaba de instalarla). */
    fun vistas(mm: String) { Prefs.set("newsSeen", mm); Prefs.set("newsBeta", BETA) }

    val NEWS = mapOf(
        "9.0" to listOf(
            "**Inicio, hecha de nuevo:** más limpia y con el alma de siempre. Nova baila encima de su tocadiscos; debajo, una sola barra para pedirle lo que quieras y cuatro botones: Ruleta, Radio, Mezcla DJ y Remix. «Para ti hoy» son ahora las fundas de tus discos: toca una y su disco vuela al plato.",
            "**El disco se toca:** gíralo con el dedo y es la ruleta. Deja el dedo puesto y eliges qué hay debajo de Nova: el vinilo, la portada, Galaxia, Órbita o Partículas. ¿La quieres aún más sencilla? En Ajustes › Inicio, elige «Más limpia».",
            "**Ocho maneras de abrirse:** gota, luz, funda, letras, planeta, onda, barras y amanecer. Cada vez sale una, sin repetir hasta que han salido todas, y se abre encima de tu Inicio. En Ajustes › Aspecto puedes quedarte con la que más te guste.",
            "**El fundido, hecho de nuevo:** a veces se comía el final de la canción o dejaba un hueco. Ahora cada canción acaba donde tiene que acabar, la siguiente entra a su ritmo y no hay silencios en medio. Si lo tenías quitado, vuelve a ponerlo en Ajustes › Sonido. Y al pausar y seguir, la música baja y sube suave.",
            "**El karaoke tiene su propia pestaña:** un escenario con focos y Nova, tu cancionero, tus mejores notas y tus grabaciones. Con «Empezar la fiesta» apuntas quién canta y vais por turnos.",
            "**Mezcla de DJ, a un toque:** Nova propone hasta cinco canciones tuyas que casan y te dice cómo une cada una. Toca una para cambiarla, «Otras» para otra sesión o «Elegir yo». Suena mientras la termina y se queda guardada en tu música.",
            "**Las mezclas se piden con palabras:** «una hora de fiesta», «20 canciones tranquilas», «algo para correr». Ya no hay que escoger ánimo y número de canciones.",
            "**Ajustes, en su sitio:** siete tarjetas que te dicen cómo lo tienes todo (Aspecto, Nova, Sonido, Despertador, Inicio, Copia y Permisos) y una lupa que te entiende: escribe «voz más lenta», «que no hable» o «letra grande» y te lleva.",
            "**Todo se mueve:** al cambiar de tema, los colores nuevos entran como una ola de luz. Las ventanas y las pestañas se van deslizándose. Y en el reproductor, la canción de antes sale por un lado mientras entra la nueva.",
            "**Y va más suelta:** en los móviles rápidos, Órbita repinta la pantalla la mitad de veces que antes con el reproductor abierto, y muchas menos con la música en pausa. Se ve igual y gasta menos.",
            "**Aleatorio y repetir,** a la vista en el reproductor.",
        ),
        "8.4" to listOf(
            "**Nova, la mascota, hecha de nuevo:** ahora es un modelo 3D de verdad: más nítida, con más brillo y mucho más fluida. Su cuerpo es agua: tócala y verás correr la ola, agítala y soltará gotas que vuelven con ella. Los bracitos pesan, y alrededor lleva un aro de luz, burbujas y un cometa. Tiene 25 caras y baila distinto según el género: perreo en el reguetón, su paso de salsa y de bachata, cabezazos en el metal, palmas en el flamenco… siempre en el golpe. Reacciona a tus «me gusta», al saltar de canción, al volumen, a la ruleta y a lo que le dices. Mueve la boca con su voz, sus ojos siguen tu dedo y, si la tocas o la acaricias, le gusta. Está también en la conversación. ¿Prefieres el círculo de siempre? Ajustes › Nova › Cómo es.",
            "**Más fluida y más ligera:** lo que queda tapado del todo (Inicio debajo del reproductor, del karaoke o del Estudio) ya no se dibuja ni se mueve, así que lo de encima va más suelto y gasta menos batería. El fondo de aurora ya no obliga a repintar toda la pantalla a cada instante (y ya no da un saltito al cambiar de canción) y el disco de Inicio se pinta en capas. Y la app se descarga en mucho menos: de 66 a unos 18 MB.",
            "**Karaoke 3.0:** la letra manda. El verso de ahora va grande en medio y se llena de color palabra a palabra, con chispitas; con nota, la afinación va en una franja fina arriba que ya no tapa la letra. Nova baila abajo, sale en los ratos sin voz y cuenta 3-2-1 antes de que entres, y al acabar te da la nota con estrellas y tu mejor momento. Lo demás está en «Opciones», también «A lo ancho», con la letra gigante.",
            "**Practicar y letra a tiempo:** en el karaoke, «Practicar» repite un verso una y otra vez, con su nota en cada vuelta, y puedes ponerla más lenta sin que cambie el tono. Y la letra va más a tiempo: Nova cuadra cada verso con la voz de la canción.",
            "**Conversación con Nova:** en Inicio, «Conversación» abre el chat con Nova: escríbele o háblale con el micrófono y te contesta ahí mismo. Debajo, ideas de cosas que le puedes pedir. Se acuerda de lo que os habéis dicho («Borrar» lo borra).",
            "**Mascota del color de la portada:** en Ajustes › Nova › Cómo es, si la enciendes, Nova se pone del color de la portada de lo que suena. Viene apagada: Nova es azul, como siempre.",
            "**Letra sacada escuchando:** en el karaoke, si una canción no tiene letra, toca «Sacar la letra escuchando». Nova escucha su voz y escribe la letra con sus tiempos (en español, inglés y muchos idiomas más). La primera vez descarga su oído (215 MB, mejor con wifi); luego funciona sin internet. Puede tener fallos: «Corregir» abre la letra para que cambies lo que esté mal.",
            "**Grábate cantando:** en el karaoke, «Grabarme». Al acabar la canción, tu voz con la música, tal cual (sin eco ni efectos): la escuchas y, si te gusta, «Guardar en mi música» la deja en el álbum «Mis actuaciones».",
            "**Karaoke 2.0:** con nota, Nova te oye aunque la música suene por el altavoz (quita lo que se cuela de la canción y, si el micrófono llega flojo, prueba otro). Mientras cantas, cada nota suya te dice «¡Perfecto!», «¡Bien!» o «Casi», con tu racha, y te avisa con «Sube un poco» o «Baja un poco». Hay niveles Fácil, Normal y Difícil (con su récord cada uno), y las notas largas y el vibrato suman. La letra se cuadra sola con la canción y se ilumina palabra a palabra.",
            "**Copia de seguridad completa:** en Ajustes › Copia, «Hacer copia» guarda ahora también tus remixes, mezclas y mashups (con su sonido, su portada y su proyecto, para retocarlos) y tus proyectos del Estudio. La copia es un archivo .zip en Descargas › Orbita. Al restaurarla en otro móvil vuelven con las canciones de ese móvil; las copias de antes se siguen restaurando igual.",
            "**Karaoke con nota:** en el karaoke, toca «Con nota» y canta. Nova te escucha por el micrófono y compara tu voz con la del cantante (en cualquier octava: vale cantarla más grave o más aguda). Mientras cantas ves sus notas y las tuyas, y al acabar te da tu nota de 0 a 100, con tu afinación, tu ritmo y tu mejor nota en cada canción.",
            "**Mashup:** en «Crear un remix», arriba, elige «Mashup». La voz de una de tus canciones suena encima de la música de otra: Nova separa las dos en tu móvil, pone la voz a su ritmo y en su tono (si hace falta) y la hace entrar en el mismo compás en que empezaba a cantar la otra. «Cambiar» les da la vuelta, y al elegir ves qué parejas encajan.",
            "**Remixes con respiros:** en el reguetón y el hip hop, el remix ya no suena todo igual de lleno. Antes de los cortes, un parón de dos compases sin graves y la nueva entra de golpe; y a mitad de cada trozo, un respiro corto que vuelve con un golpe.",
            "**La Mezcla de DJ suena antes:** ya no hace falta esperar a que esté entera. En cuanto va lo bastante por delante, empieza a sonar sola (o con «Escuchar ya», si escuchabas otra cosa) mientras Nova hace el resto, y al acabar sigue la buena, ya guardada, desde donde ibas.",
            "**Tu lista, mezclada como una DJ:** al pasar de una canción a la siguiente, Nova cuadra el ritmo (hasta un 10 %, sin cambiar el tono) y no espera al final: la que suena se va al acabar una frase fuerte y lo fuerte de la nueva llega justo entonces. Si el ritmo cambia mucho, un eco y la nueva entra con su intro.",
            "**Nova entiende mejor el reguetón:** su ritmo (antes leía muchas a 4/3: 117 en vez de 88), los parones entre partes y dónde canta, si ya la has cantado en karaoke.",
            "**Mezclas más suaves:** casi todos los pasos son fundidos; si el ritmo cambia mucho, la que se va se pierde en un eco y la nueva entra con su intro. Y con hasta un 20 % de diferencia de ritmo, las dos van cambiando de velocidad juntas durante el paso.",
            "**Más canciones que encajan:** si los tonos chocan, Nova sube o baja la nueva medio tono; y con las 4 pistas, el paso empieza solo con la batería de la nueva para que las melodías no se pisen.",
            "**Mezcla de DJ:** en «Crear un remix», arriba, elige «Mezcla de DJ». Une de 2 a 5 de tus canciones casi enteras, como una DJ: Nova busca el mejor orden y une cada paso en su frase, con el ritmo cuadrado y sin dos voces a la vez. Sin banda ni efectos de Nova: suenan tus canciones.",
            "**Tres trucos para cada paso:** fundido cambiando los graves, cortes alternos (medio compás cada una) y cambio en el drop (para saltos de ritmo grandes). Nova elige el que mejor va y no repite siempre el mismo.",
            "**¿Qué canciones encajan?** Al elegir, cada canción te dice si encaja con la anterior («Encaja muy bien», «Encaja» o «Paso difícil») y por qué, y «Nova te recomienda» las que mejor van.",
        ),
        "8.3" to listOf(
            "**Modo karaoke:** en el reproductor («Karaoke») o en el menú «⋮» de una canción («Cantar en karaoke»). Nova le quita la voz a la canción en tu móvil (la primera vez tarda un poco; luego, al momento) y la letra sale en grande, iluminándose según se canta. Con voz guía (sin voz, un poco o toda) y el tono para tu voz.",
            "**Menos es más: tu canción manda.** La banda de Nova ya no le quita a tu canción su batería ni su bajo: toca sola al empezar y, encima de la canción, solo acompaña (su batería en las subidas y en el final). Y suena bastante más baja que tu música.",
            "**Efectos más suaves:** los ecos, reverbs y efectos de mesa de Nova suenan con menos fuerza, hay menos roturas con efecto y sus subidas y golpes también suenan más bajos. Nunca por encima de tu canción.",
            "**Todo a tiempo:** si Nova no puede poner una canción al ritmo del remix, su banda no toca encima (se descuadraría).",
            "**Nova te recomienda:** al elegir tus canciones, en el paso 2 Nova te dice qué género y qué estilo les va mejor y por qué. Toca «Usar» o elige tú.",
            "**Tus remix de antes, igual:** los que hiciste antes se retocan como sonaban. Y al convertir una canción a otro género con las 4 pistas, la banda sigue tocando entera, como antes.",
            "**Más fluida:** Nova, el disco y las barritas que bailan se mueven más suaves y gastan menos batería (se pintan una vez y solo giran). Y se ha quitado mucho código viejo que ya no se usaba.",
        ),
        "8.2" to listOf(
            "**Una voz más natural para Nova:** si aún no tiene su voz HD, en «Crear un remix» puedes bajar su voz natural (HD) con un toque; funciona sin internet. Y hay tres voces HD nuevas, Luna, Vera y Mateo, además de Dora, Álex y Santa (Ajustes › Nova › Su voz).",
            "**Efectos de mesa de DJ:** nueve nuevos en el Estudio (familia «Mesa de DJ»): filtro de un solo mando, flanger, phaser, espiral, hélice, barrido de ruido, tono, rebobinado y scratch. Nova los usa sola en sus remix, cada uno donde casa: el soplido de ruido en las subidas, el scratch o el rebobinado antes de un corte, la espiral en los ecos…",
            "**Géneros latinos, con su banda:** Cumbia, Salsa, Merengue, Vallenato, Bachata y Dembow. Nova toca encima su percusión de verdad (güira, guacharaca, congas, tambora, bongó, clave, campana), su bajo (el tumbao de la salsa), su piano, acordeón o guitarra y su melodía, siguiendo los acordes de tus canciones. Antes de cada subida, el cierre de la orquesta.",
            "**Nova también los elige sola:** si tus canciones son latinas (por su etiqueta de género), «Que lo haga Nova» elige entre los latinos. Y se piden con tus palabras: «hazla salsa», «conviértela en bachata», «algo de cumbia».",
            "**Adiós al «tum tum tum tum»:** los remix ya no empiezan siempre con el bombo solo. Nova elige la entrada según el género y la canción (un colchón que respira, un filtro que se abre, solo percusión, un golpe o la intro de tu canción tal cual) y no repite la de tus últimos remix.",
            "**Efectos que no se repiten:** en cada paso de una canción a otra, Nova elige entre muchos efectos (eco dub, barrido metálico, beat repeat, slicer, frenazo de vinilo…) el que mejor casa, sin repetir el mismo en el mismo remix. Y sus frases al empezar cambian según el estilo.",
            "**Que lo haga Nova, del todo sola:** sin elegir canciones, las elige ella. Y el Estudio se abre con cualquier canción («⋮ › Abrir en el Estudio»): basta una, y dentro añades más.",
            "**Que lo haga Nova:** elige una canción (o varias), dile qué quieres («para correr», «algo melódico»…) o nada, y Nova lo hace todo sola: entiende la canción, elige el género, diseña tres versiones y se queda con la mejor. En «Crear un remix» y en el menú «⋮» de cada canción.",
            "**Crear un remix, en tres pasos:** tus canciones (tus favoritas arriba y las que te propone Nova), cómo lo quieres (tarjetas con su dibujo, lo que dura, cuánto habla Nova y con qué voz) y crear. Lo demás, en «Más opciones».",
            "**La línea del remix y el retoque por secciones:** ves sus partes (intro, subidas, drops, respiros) y su ficha. Toca una parte para cambiarla («Otro drop», «Subida más larga», «Sin mi voz aquí»…) y Nova la rehace sin tocar lo demás. También desde el menú «⋮» del remix: «Retocar por secciones».",
            "**Nova Remix Studio: Nova entiende tus canciones.** Escucha dónde canta la voz de cada una, sus acordes y su gancho (dónde entra el estribillo o el drop). La primera vez vuelve a escuchar las que ya conocía, así que tarda un poco más.",
            "**Tres versiones, y se queda con la mejor:** Nova diseña tres versiones de cada remix, las puntúa como un productor, prueba en corto la entrada, un drop y un paso de las dos mejores y se queda con la que mejor suena. Te dice cuál y por qué. «Otra versión» te da la segunda, al momento.",
            "**Arregla ella sola lo que falla:** un drop que entra sin avisar (pone a su banda a subir), uno que no se nota (vacía los compases de antes), 8 compases que suenan igual por tercera vez (cambia su banda), un colchón fuera de tono… Al acabar, te cuenta lo que ha corregido.",
            "**Drops con más pegada:** el bombo y el bajo de su banda callan justo antes de cada drop, que entra de golpe; en Festival EDM, su redoble pierde los graves al final. Y Nova recuerda tus últimos 20 remix para no repetirse.",
            "**La banda de Nova:** elige un género y Nova toca encima su batería, su bajo, sus acordes y su melodía, siguiendo los acordes de tu canción y con unos dados distintos para cada una: no hay dos iguales. Con las 4 pistas, quita la batería y el bajo de tu canción y pone los suyos.",
            "**Cuatro géneros nuevos:** Melodic Techno, Industrial Techno, Deep House y Festival EDM, junto a los de antes. «Personalidad» ahora se llama «Género».",
            "**Convierte esta canción en…:** con un género, basta una canción: toca «Convertir a…» y Nova la pasa entera a ese género, con su intro y a su ritmo. También con palabras: «conviértela en deep house».",
            "**Los efectos, solo en su sitio:** los redobles, los bucles cortos y las roturas ya no caen encima de una voz, y al pasar de una canción a otra no cantan las dos a la vez.",
            "**La voz de Nova, limpia y en su hueco:** sin el efecto que la deformaba, con tu estilo de voz, y nunca encima de quien canta: si no hay hueco, mueve su frase o se la calla.",
            "**Tú eliges lo que dura:** 5, 8, 12 o 20 minutos. Si las canciones no dan para tanto, Nova vuelve a alguna en otra de sus partes. También con tus palabras: «un remix de 12 minutos».",
            "**Nova QC:** al acabar, Nova mide su remix y te dice lo que dura, si su voz ha pisado a alguien y si algún efecto cae sobre una voz.",
        ),
        "8.1" to listOf(
            "**NOVA Voice Studio: la voz de Nova, más viva.** Nova ya no lo dice todo de un tirón: hace sus pausas (más largas al acabar una frase, una corta antes del nombre de la canción), dice los títulos con énfasis, sube el tono en las preguntas y lo baja al acabar, y va más deprisa en las frases de paso («ahora suena», «te dejo con»…).",
            "**Cinco estilos de voz** (Ajustes › Nova › Su voz), cada uno con su cadena de estudio: Radio (cálida, de locutora), DJ (con energía, presencia y eco al compás), Cinematic (profunda, lenta y con sala), Studio (cercana y limpia) y Signature (sintética, con su armonía y su vocoder). Con «Automático», Nova elige según el momento; con «Sin efectos», suena como antes.",
            "**Las palabras en inglés, mejor dichas:** «DJ», «remix», «feat.», «night», «house»… con la misma voz española.",
            "**En los remix,** la voz de Nova hace su pausa antes del nombre de cada canción y ya no le pitan las «s».",
            "**La firma de Nova:** su sintonía, hecha con su propio sintetizador, con «NOVA» al empezar los remix y el modo radio, «Remixed by NOVA» al acabar los remix y una cortinilla cada 4 canciones en la radio. Se quita en Ajustes › Nova › Su voz.",
            "**La voz HD de Nova:** tres voces nuevas (Dora, Álex y Santa), de Kokoro: más naturales y se entienden mejor. Pesan más (unos 196 MB) y van mejor en móviles potentes. En Ajustes › Nova › Su voz.",
            "**Cada estilo, con su expresividad:** con la voz propia de siempre, DJ suena más viva, Cinematic más pausada y Signature más sintética.",
            "**«Para ti hoy», por tu gusto:** la mezcla y la canción del día miran los estilos que más escuchas, tus artistas y cómo suenan tus canciones; las que casi no has escuchado salen si se parecen a lo tuyo.",
            "**El Estudio de DJ Nova, a la vista:** una tarjeta grande en Inicio para crear tu remix.",
            "**Arreglos:** la cinta de titulares vuelve a moverse y llega de borde a borde (también en la tablet); «Cinta de titulares», «Para ti hoy» y «Mezcla a medida» de Ajustes ya se quitan al apagarlas; y un título largo pasa de lado a lado en la barra de la canción.",
            "**La entrada, sin saltos:** la animación de entrada se dibuja en su propio hilo, empieza desde el fondo de la pantalla de arranque (sin el planeta quieto de antes) y sale cada vez que abres Órbita desde su icono después de cerrarla, también con la música sonando (si solo sales al inicio del móvil, vuelve tal cual).",
            "**Botones más redondos:** los de Ajustes, como sus interruptores; y las opciones pegadas de toda la app, con la marcada que se desliza. Al tocarlos, los botones, la portada de Inicio y lo que dice Nova se hunden y rebotan.",
            "**¿No se mueve nada?** Si tu móvil tiene quitadas sus animaciones, Órbita las respeta. En Ajustes › Aspecto › Movimiento puedes pedir «Animar Órbita aunque el móvil no anime».",
        ),
        "8.0" to listOf(
            "**Órbita 8.0: Nova DJ Studio.** Nova ya no solo mezcla: produce. Tiene su propio motor de efectos (30: filtros, ecos, reverbs, distorsión, dinámica y creativos), su sintetizador y su caja de ritmos, y los usa en sus remix al ritmo y en el tono de cada canción.",
            "**El Estudio:** la Cabina de DJ crece y pasa a ser el Estudio. Toca una canción para ponerle tus efectos y moverlos con el tiempo (con una curva que dibujas o un vaivén al ritmo), elegir su trozo tocando una de sus partes o bajar sus pistas. Se guarda con el proyecto. Pídeselo a Nova: «abre el estudio».",
            "**Nova entiende tus canciones:** encuentra sus partes (intro, estrofa, estribillo, drop, final…) y sus frases, elige el trozo de cada una desde el estribillo y pasa a la siguiente justo donde acaba una parte. Lo que aprende se guarda: la segunda vez empieza antes.",
            "**Las personalidades de Nova:** Techno, House, EDM, Hip-Hop o Ambient, cada una con sus pasos, sus efectos, sus sonidos y sus arreglos: intro y final con su caja de ritmos, silencios antes de los cortes, roturas y redobles.",
            "**Pídeselo con tus palabras:** «convierte esta pop en techno melódico y mantén la voz», «para el club», «sin mastering»… en «Crear un remix» o en el chat.",
            "**Las 4 pistas:** con el separador de pistas (se descarga una vez, 60 MB, y funciona en tu móvil junto al de voces), Nova separa cada canción en voz, batería, bajo y lo demás: la nueva entra con su batería y los bajos se cambian de verdad. En el Estudio bajas o quitas cada pista y la escuchas sola.",
            "**Revisado y masterizado:** Nova escucha cada remix entero antes de dártelo, iguala las canciones que se salen de volumen, quita los graves de sobra y lo masteriza a -14 LUFS, como Spotify o YouTube (o «Fuerte», de club, en el Estudio). Y te cuenta qué ha corregido.",
            "**WAV y FLAC:** al acabar el remix, guárdalo sin pérdida en Descargas › Orbita y compártelo.",
            "**Cerebros:** en Ajustes › Cerebros salen el grande y el muy grande aunque Android diga algo menos de memoria de la que pone la caja de tu móvil.",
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
    var titulo = ""; private set
    /** Al abrir: si esta versión trae novedades y aún no se han visto. */
    fun show() {
        val v = Ajustes.version(); val mm = v.split('.').take(2).joinToString(".")
        var list = NEWS[mm] ?: return
        val seen = Prefs.str("newsSeen", "")
        if (seen == mm) {
            // (9.0 beta 2 · ya vio lo de la 9.0: solo lo que traen las betas que le faltan)
            val nuevo = if (mm == "9.0") faltan(Prefs.num("newsBeta", 1.0).toInt()) else emptyList()
            if (nuevo.isNotEmpty()) { vistas(mm); ver = "Versión $v instalada"; items = nuevo; titulo = "Órbita se ha actualizado"; Ventanas.open("news") }
            return
        }
        if (mm == "9.0") list = faltan(1) + list
        // (quien llega a la 6.1 sin haber pasado por la 6.0 —desde la 3.9, por ejemplo— ve también lo de la 6.0)
        if (mm == "6.1" && seen != "6.0") list = list + NEWS.getValue("6.0")
        // (y quien llega a la 6.2 sin la 6.1 ve también lo de la 6.1, y lo de la 6.0 si tampoco la tuvo)
        if (mm == "6.2" && seen != "6.1") list = list + NEWS.getValue("6.1") + (if (seen != "6.0") NEWS.getValue("6.0") else emptyList())
        // (y quien llega a la 7.0 sin la 6.2 ve también lo de la 6.2)
        if (mm == "7.0" && seen != "6.2") list = list + NEWS.getValue("6.2")
        // (y quien llega a la 8.0 sin la 7.0 ve también lo de la 7.0, y lo de la 6.2 si tampoco la tuvo: la 8.0 es la primera
        // versión final desde la 6.1)
        if (mm == "8.0" && seen != "7.0") list = list + NEWS.getValue("7.0") + (if (seen != "6.2") NEWS.getValue("6.2") else emptyList())
        // (y quien llega a la 8.1 sin la 8.0 final ve también lo de la 8.0, y lo de antes si tampoco lo tuvo)
        if (mm == "8.1" && seen != "8.0") list = list + NEWS.getValue("8.0") + (if (seen != "7.0") NEWS.getValue("7.0") + (if (seen != "6.2") NEWS.getValue("6.2") else emptyList()) else emptyList())
        // (y quien llega a la 8.2 sin la 8.1 ve también lo de la 8.1, y lo de la 8.0 si tampoco la tuvo)
        if (mm == "8.2" && seen != "8.1") list = list + NEWS.getValue("8.1") + (if (seen != "8.0") NEWS.getValue("8.0") else emptyList())
        // (y quien llega a la 8.3 sin la 8.2 ve también lo de la 8.2)
        if (mm == "8.3" && seen != "8.2") list = list + NEWS.getValue("8.2")
        // (y quien llega a la 8.4 sin la 8.3 ve también lo de la 8.3)
        if (mm == "8.4" && seen != "8.3") list = list + NEWS.getValue("8.3")
        // (y quien llega a la 9.0 sin la 8.4 ve también lo de la 8.4, y lo de la 8.3 si tampoco la tuvo)
        if (mm == "9.0" && seen != "8.4") list = list + NEWS.getValue("8.4") + (if (seen != "8.3") NEWS.getValue("8.3") else emptyList())
        vistas(mm)
        ver = "Versión $v instalada"; items = list; titulo = "Órbita se ha actualizado"
        Ventanas.open("news")
    }
    /** 9.0 · En Ajustes › Permisos: lo nuevo de esta versión, otra vez. */
    fun otraVez() {
        val v = Ajustes.version(); val mm = v.split('.').take(2).joinToString("."); val list = (if (mm == "9.0") faltan(1) else emptyList()) + (NEWS[mm] ?: NEWS.values.first())
        ver = "Versión $v"; items = list; titulo = "Qué hay de nuevo"; Ventanas.open("news")
    }
}
