package __PACKAGE__

/**
 * Fase 4, parte 2 · Lo que sabe el cerebro de comprensión de Nova (los mismos datos que tenía la parte web):
 * sus frases de ejemplo por intención, qué hace cada intención, lo que pregunta cuando duda, las frases de la
 * comprobación de «Ajustes» y lo que se le dice al cerebro grande. (Generado a partir de la parte web.)
 */
internal object NbDatos {
    /** Cada intención: [nombre en español, qué hacer (una frase que Nova ya entiende, o el estilo de una mezcla), arriesgada]. */
    class Intent(val label: String, val run: String?, val risky: Boolean)
    val INTENTS: LinkedHashMap<String, Intent> = linkedMapOf(
        "pausa" to Intent("Pausar", "pausa", true),
        "seguir" to Intent("Seguir sonando", "sigue", false),
        "saltar" to Intent("Pasar a otra", "siguiente", true),
        "anterior" to Intent("Volver a la anterior", "anterior", true),
        "repetir" to Intent("Repetir esta", null, true),
        "mas_ritmo" to Intent("Más movida", "mas movida", false),
        "mas_calma" to Intent("Más tranquila", "mas tranquila", false),
        "parecidas" to Intent("Más como esta", "mas como esta", false),
        "me_gusta" to Intent("Me gusta esta", "me gusta", false),
        "no_mas" to Intent("No ponerla nunca más", "no me la pongas mas", true),
        "subir_vol" to Intent("Subir el volumen", "sube el volumen", true),
        "bajar_vol" to Intent("Bajar el volumen", "baja el volumen", true),
        "que_suena" to Intent("¿Qué suena?", "que suena", false),
        "por_que" to Intent("¿Por qué esta?", "por que", false),
        "artista" to Intent("Hablar del artista", null, false),
        "tiempo" to Intent("El tiempo", "que tiempo hace", false),
        "hora" to Intent("La hora", "que hora es", false),
        "letra" to Intent("La letra", "letra", false),
        "radio" to Intent("Modo radio", "modo radio", false),
        "resumen" to Intent("Resumen de la semana", "resumen de mi semana", false),
        "recuerdos" to Intent("Lo que sabe de ti", null, false),
        "ayuda" to Intent("Ayuda", "ayuda", false),
        "sorpresa" to Intent("Mezcla sorpresa", null, false),
        "favoritas" to Intent("Tus favoritas", "mis favoritas", false),
        "descubrir" to Intent("Algo nuevo", "nuevas sin escuchar", false),
        "m_relax" to Intent("Música tranquila", "tranquila", false),
        "m_focus" to Intent("Para concentrarse", "concentrarme", false),
        "m_triste" to Intent("Música triste", "triste", false),
        "m_animar" to Intent("Música alegre", "alegre", false),
        "m_fiesta" to Intent("Para la fiesta", "fiesta", false),
        "m_deporte" to Intent("Para entrenar", "entrenar", false),
        "m_coche" to Intent("Para el coche", "coche", false),
        "m_casa" to Intent("Para casa", "casa", false),
        "m_romance" to Intent("Romántica", "romantica", false),
        "m_generic" to Intent("Una mezcla", "", false),
        "c_saludo" to Intent("Un saludo", null, false),
        "c_como_estas" to Intent("¿Qué tal estás?", null, false),
        "c_gracias" to Intent("Gracias", null, false),
        "c_despedida" to Intent("Una despedida", null, false),
        "c_buenas_noches" to Intent("Buenas noches", null, false),
        "c_quien_eres" to Intent("¿Quién eres?", null, false),
        "c_que_haces" to Intent("¿Qué haces?", null, false),
        "c_chiste" to Intent("Un chiste", null, false),
        "c_piropo" to Intent("Un piropo", null, false),
        "c_enfado" to Intent("Una queja", null, false),
        "c_aburrido" to Intent("Me aburro", null, false),
        "c_triste" to Intent("Estoy triste", null, false),
        "c_cansado" to Intent("Estoy cansado", null, false),
        "c_feliz" to Intent("Estoy contento", null, false),
        "c_gustos" to Intent("Tus gustos", null, false),
        "c_ia" to Intent("¿Eres real?", null, false),
        "c_si" to Intent("Sí", null, false),
        "c_no" to Intent("No", null, false),
        "todas" to Intent("Todas tus canciones", "todas mis canciones", false),
        "recomendar" to Intent("Recomendaciones nuevas", "recomiendame algo", false),
        // 7.0 beta 4 · un remix, la Cabina de DJ y «recuerda que…»
        "remix" to Intent("Hacer un remix", null, false),
        "cabina" to Intent("El Estudio de DJ", null, false),
        "recordar" to Intent("Recordar algo de ti", null, false)
    )
    /** Las frases de ejemplo de cada intención (las que entiende desde el primer día). */
    val BANK: LinkedHashMap<String, List<String>> by lazy {
        val m = LinkedHashMap<String, List<String>>()
        m["pausa"] = listOf("para la música", "pausa un momento", "espera un segundo", "para que me llaman por teléfono", "silencio un momento", "deja de sonar", "corta la música", "para un ratito", "me están hablando, para", "quita el sonido un momento", "detén la canción", "frena la música", "ahora no, para", "para un momento que me llaman", "páralo", "calla un segundo", "detén la música", "para que tengo que hablar", "espérate un momento", "ponla en pausa", "pon pausa porfa", "detén todo un momento", "páusala", "para tantito")
        m["seguir"] = listOf("vuelve a ponerla", "ya estoy, dale", "quita la pausa", "ya puedes seguir", "continúa con la música", "sigue sonando", "pon otra vez la música", "ya he vuelto", "dale al play", "arranca de nuevo", "que siga la música", "venga, sigue", "sigue con la música", "ya está, continúa", "ponla otra vez que ya he vuelto", "reanuda la canción", "vuelve a sonar", "dale play otra vez", "continúa por donde ibas", "ya, sigue", "quítale la pausa")
        m["saltar"] = listOf("esta no me convence", "pasa de esta", "cambia, que esta ya la he oído mil veces", "quita esta que no la aguanto", "otra canción por favor", "esta no", "siguiente tema", "no me apetece esta", "pon otra", "cámbiala", "esta canción me aburre", "salta a la próxima", "venga va, otra", "next", "esta no me pega ahora", "quita esta", "siguiente", "esta me raya", "esta no me gusta nada", "qué rollo de canción", "cambia de tema", "pasa a otra", "no me mola esta", "esta ya me cansa", "skip", "salta esta", "próxima", "cambia de canción", "pásale a la que sigue", "ya me aburrió esta, la que sigue", "skip", "otra, que esta no me gusta")
        m["anterior"] = listOf("pon la de antes", "vuelve a la anterior", "la canción anterior", "atrás una canción", "la que sonaba antes", "quiero oír otra vez la anterior", "retrocede una", "la de antes me gustaba más", "ponme la que sonaba antes", "atrás", "retrocede una canción", "vuelve a la de antes", "regresa a la anterior", "la que estaba antes")
        m["repetir"] = listOf("pon esta otra vez desde el principio", "repite esta canción", "empieza de nuevo esta", "vuelve al principio de la canción", "otra vez esta", "repítela", "desde el principio", "vuelve a empezarla", "ponla otra vez")
        m["mas_ritmo"] = listOf("esto está muy flojo, dale caña", "más marcha que me duermo", "venga, algo con más vidilla", "esto es un muermo, anima esto", "súbele la energía", "más ritmo", "algo más cañero", "que se mueva esto", "pon algo con más fuerza", "esto está muy parado", "dale más alegría a esto", "necesito más energía", "más rápido el ritmo", "algo con más energía", "ponle más caña", "esto necesita más ritmo", "algo más animado", "sube el ritmo", "más rápido", "venga, a tope", "algo más prendido", "pon algo con más flow", "acelera un poco", "ponle más ritmo a esto")
        m["mas_calma"] = listOf("relájate un poco que es tarde", "demasiado ruido, algo más suave", "tranqui, baja el ritmo", "baja un poco las revoluciones", "esto es demasiado fuerte", "algo más tranquilito", "más calmado por favor", "me estás estresando con tanto ruido", "algo más lento", "baja la intensidad", "menos caña", "más suave", "algo más suave", "baja las revoluciones", "más tranquilo por favor", "esto es demasiado movido", "relaja el ambiente", "menos ruido", "algo más chill", "bájale a la intensidad", "algo más relajadito", "más tranquilo, porfa")
        m["parecidas"] = listOf("más cosas de este estilo", "sigue por esta línea", "pon otras que se parezcan", "dame más rollo de este", "más canciones como esta", "algo parecido a lo que suena", "de este palo, más", "sigue en esta onda", "más de lo mismo", "otras en esta vibra", "más de este rollo", "algo en esta línea", "sigue con este estilo", "más así", "pon cosas parecidas", "me gusta este rollo, más", "ponme más de este tipo", "más canciones en este plan")
        m["me_gusta"] = listOf("qué temazo", "esta canción me encanta", "guárdame esta", "esta me flipa", "esta canción es una pasada", "me mola mucho esta", "qué buena es esta", "esta es la mejor", "guárdala en favoritas", "me chifla esta canción", "esta está brutal", "qué canción más bonita", "esta me gusta un montón", "temón", "esta es una pasada", "me flipa esta", "temazo", "qué canción más buena", "me mola mucho", "esta me encanta, guárdala", "qué bonita", "vaya joya", "qué rola tan buena", "esta está chévere", "esta canción está bacana", "me encantó esta", "esta es mi canción")
        m["no_mas"] = listOf("no quiero volver a oír esta canción", "no me la pongas nunca más", "odio esta canción", "bórrame esta de la lista para siempre", "esta canción no la soporto, no la repitas", "que no vuelva a sonar esta", "esta jamás otra vez", "no la soporto", "bórrala de mi vida", "esta nunca más", "no me vuelvas a poner esta", "quita esta para siempre")
        m["subir_vol"] = listOf("súbele", "no se oye nada", "más alto por favor", "pon más volumen", "no oigo la música", "súbele el volumen que no se escucha", "a todo volumen", "un poco más fuerte el volumen", "no oigo nada", "súbelo", "ponlo más fuerte", "más fuerte", "sube un poco", "está muy bajito", "súbele al volumen", "ponle más volumen", "dale más volumen")
        m["bajar_vol"] = listOf("bájale", "está muy alto", "baja el volumen", "me revientas los oídos", "más bajito", "menos volumen por favor", "se oye demasiado fuerte", "un poco más bajo", "está muy fuerte", "bájalo un poco", "me estás dejando sordo", "baja un poco", "qué alto está", "bájale al volumen", "ponle menos volumen", "bájale tantito")
        m["que_suena"] = listOf("¿qué canción es esta?", "¿quién canta esto?", "¿cómo se llama esta?", "¿qué está sonando?", "dime el nombre de la canción", "¿de quién es esta?", "¿qué es esto que suena?", "¿esta canción cómo se llamaba?", "¿esto qué es?", "¿qué estoy escuchando?", "¿cómo se llama esto?", "¿qué tema es este?", "¿cómo se llama esta rola?", "¿quién la canta?")
        m["por_que"] = listOf("¿por qué me pones esto?", "¿por qué has elegido esta?", "¿a qué viene esta canción?", "explícame por qué suena esta", "¿por qué esta canción ahora?", "¿qué criterio has seguido?", "¿y esta por qué?", "¿por qué esta canción?", "explícame esta elección")
        m["artista"] = listOf("háblame de este artista", "¿qué sabes de este grupo?", "¿quién es este cantante?", "cuéntame algo de quien canta", "¿de dónde es este grupo?", "háblame de Shakira", "¿sabes algo de Rosalía?", "dime algo sobre la banda", "¿quiénes son estos?", "cuéntame la historia de este artista")
        m["tiempo"] = listOf("¿hace frío fuera?", "¿va a llover?", "¿qué temperatura hace?", "¿llevo paraguas hoy?", "¿hace sol?", "¿qué tiempo hace hoy?", "¿cómo está el día?", "¿hace calor en la calle?", "¿necesito chaqueta?", "¿está nublado?")
        m["hora"] = listOf("¿qué hora es?", "dime la hora", "¿qué hora tenemos?", "¿es muy tarde?", "¿cuánto falta para las doce?")
        m["letra"] = listOf("pon la letra", "quiero cantar esta", "enséñame la letra de la canción", "¿qué dice la canción?", "modo karaoke", "¿cómo sigue la letra?", "quiero ver la letra", "pon la letra que quiero cantar")
        m["radio"] = listOf("pon la radio", "modo radio", "ponte en plan radio y no pares", "música sin parar, tú eliges", "haz de radio", "no pares de poner música")
        m["resumen"] = listOf("¿qué he escuchado esta semana?", "resumen de mi semana", "¿cuánto he escuchado últimamente?", "dame mis estadísticas", "¿qué es lo que más escucho?", "¿cuál es mi artista más escuchado?")
        m["recuerdos"] = listOf("¿qué sabes de mí?", "¿qué recuerdas de mí?", "¿qué te he pedido antes?", "¿te acuerdas de mis gustos?", "¿qué has aprendido de mí?", "¿qué tienes apuntado sobre mí?", "¿qué sabes sobre mí?", "enséñame lo que sabes de mí", "¿te acuerdas de lo que te conté?", "¿qué sabes de mi vida?")
        m["ayuda"] = listOf("¿qué puedes hacer?", "¿cómo funcionas?", "ayúdame", "¿qué te puedo pedir?", "no sé qué decirte", "¿qué sabes hacer?", "instrucciones", "¿para qué sirves?")
        m["sorpresa"] = listOf("sorpréndeme", "pon lo que quieras", "elige tú", "me da igual, pon algo", "lo que tú veas", "algo al azar", "sorpresa", "confío en ti, elige")
        m["favoritas"] = listOf("pon mis favoritas", "las que más me gustan", "mis canciones preferidas", "pon lo que más escucho", "mis temas de siempre", "las de siempre", "ponme lo que más me gusta", "mis temazos", "mis favoritas de siempre")
        m["descubrir"] = listOf("quiero descubrir algo nuevo", "pon canciones que no haya escuchado", "algo diferente a lo de siempre", "sorpréndeme con cosas nuevas", "estoy cansado de lo mismo, algo nuevo", "canciones que aún no conozca", "algo que no conozca", "sorpréndeme con algo que no haya oído", "quiero cosas nuevas")
        m["m_relax"] = listOf("pon algo para dormir", "música para relajarme", "algo para desconectar", "quiero meditar", "algo tranquilo para leer", "música para una tarde de lluvia", "estoy agobiado con el trabajo, algo que me relaje", "algo suave para el sofá", "para darme un baño relajante", "música chill", "algo para relajarme después del trabajo", "algo tranquilito", "para dormirme", "algo para relajarme antes de dormir", "algo chill para descansar", "música tranquila de fondo")
        m["m_focus"] = listOf("pon algo para estudiar", "música para concentrarme", "voy a trabajar, algo que no distraiga", "algo para programar", "tengo que hacer los deberes", "música de fondo para la oficina", "algo para estudiar sin distracciones", "necesito centrarme", "música para leer sin distraerme", "algo para concentrarme en el trabajo")
        m["m_triste"] = listOf("estoy de bajón, ponme algo", "música triste", "canciones para llorar", "algo melancólico", "ponme canciones de desamor", "hoy tengo el día gris, algo que me acompañe", "música para un día triste", "necesito llorar", "algo para el desamor", "música para un día malo")
        m["m_animar"] = listOf("quiero algo que me levante el ánimo", "algo alegre", "uf qué pereza de lunes, anímame", "necesito buen rollo", "música feliz", "algo para sonreír", "pon algo positivo", "algo que me ponga de buen humor", "algo que me alegre el día")
        m["m_fiesta"] = listOf("quiero bailar", "música de fiesta", "vamos a darlo todo esta noche", "pon algo para la fiesta de hoy", "algo para salir de marcha", "que empiece la fiesta", "quiero bailar como si no hubiera mañana", "ponme perreo", "música de discoteca", "tenemos gente en casa, algo para animar la fiesta", "música para una fiesta en casa", "perreo", "algo para bailar", "pon algo para el parche", "algo para la rumba", "música para el carrete", "algo para el reventón")
        m["m_deporte"] = listOf("algo para darlo todo en el gimnasio", "algo para correr por la mañana", "música para entrenar", "voy a salir a correr", "algo motivador para hacer deporte", "pon música para hacer pesas", "música para la bici", "voy a correr", "al gimnasio", "motivación para entrenar", "música para hacer pesas", "algo para el gym", "música para hacer ejercicio")
        m["m_coche"] = listOf("canciones para el coche", "música para conducir", "nos vamos de viaje, pon algo", "algo para la carretera", "música para un viaje largo")
        m["m_casa"] = listOf("pon algo para limpiar la casa", "música para cocinar", "algo para la ducha", "estoy haciendo la comida, pon algo", "música para ordenar mi cuarto")
        m["m_romance"] = listOf("algo romántico", "me apetece algo romántico para cenar con mi pareja", "música para una cena con velas", "canciones de amor", "estoy enamorado, pon algo bonito", "algo para escuchar con mi novia")
        m["m_generic"] = listOf("me apetece escuchar salsa", "ponme rock de los 80", "pon música de Kora", "quiero escuchar algo de pop", "ponme algo de reguetón", "pon música", "quiero escuchar música", "pon canciones de Los Rayos", "algo de jazz", "ponme a Banda Sur", "pon unas canciones", "quiero oír rap", "ponme algo de bachata", "quiero escuchar salsa romántica", "pon algo de cumbia", "ponme rock en español")
        m["c_saludo"] = listOf("hola", "buenas", "hola nova", "¿qué pasa?", "buenos días", "buenas tardes", "ey, ¿qué tal?", "holi", "qué hay", "qué más", "qué onda", "hola, ¿cómo va?")
        m["c_como_estas"] = listOf("¿qué tal estás?", "¿cómo estás?", "¿cómo te va?", "¿qué tal el día?", "¿todo bien?", "¿cómo andas?")
        m["c_gracias"] = listOf("gracias", "muchas gracias", "gracias guapa", "te lo agradezco", "muy bien, gracias", "genial, gracias", "perfecto, gracias", "gracias nova", "muy amable", "gracias, crack", "mil gracias")
        m["c_despedida"] = listOf("adiós", "hasta luego", "me voy", "nos vemos", "chao", "hasta mañana", "me tengo que ir", "nos vemos luego", "hasta la próxima", "me piro")
        m["c_buenas_noches"] = listOf("buenas noches", "me voy a dormir", "me voy a la cama", "a dormir", "hasta mañana, me acuesto")
        m["c_quien_eres"] = listOf("¿quién eres?", "¿cómo te llamas?", "¿qué eres?", "preséntate", "¿tú quién eres?", "dime tu nombre", "¿cómo te llamas tú?")
        m["c_que_haces"] = listOf("¿qué haces?", "¿qué estás haciendo?", "¿en qué andas?", "¿estás ocupada?")
        m["c_chiste"] = listOf("cuéntame un chiste", "dime algo gracioso", "hazme reír", "¿sabes algún chiste?", "otro chiste")
        m["c_piropo"] = listOf("eres la mejor", "eres muy maja", "te quiero", "qué lista eres", "me encantas", "eres genial", "buen trabajo", "lo haces muy bien")
        m["c_enfado"] = listOf("eres tonta", "no me entiendes", "no sirves para nada", "qué mal lo haces", "eres un desastre", "no es eso lo que te he pedido", "me tienes harto", "vaya DJ más mala")
        m["c_aburrido"] = listOf("me aburro", "qué aburrimiento", "no sé qué hacer", "estoy aburrido", "qué tarde más aburrida", "estoy embolado", "qué hueva")
        m["c_triste"] = listOf("estoy triste", "estoy triste porque me ha dejado mi novia", "he tenido un mal día", "me siento solo", "estoy fatal", "hoy no es mi día", "me han dado una mala noticia", "no estoy bien", "me siento mal", "tengo el corazón roto", "ando triste")
        m["c_cansado"] = listOf("estoy reventado", "qué cansancio", "estoy agotada", "no puedo más, estoy muerto", "estoy muy cansado", "estoy muerto", "qué día más largo", "estoy hecho polvo de trabajar", "estoy molido", "estoy rendido", "no doy más")
        m["c_feliz"] = listOf("estoy muy contento", "hoy es un gran día", "me han dado una buena noticia", "estoy feliz", "he aprobado el examen", "qué buen día hace hoy", "hoy estoy de muy buen humor", "estoy feliz de la vida")
        m["c_gustos"] = listOf("¿qué música te gusta?", "¿cuál es tu canción favorita?", "¿qué grupo te gusta más?", "¿qué escuchas tú?", "¿tienes un estilo favorito?")
        m["c_ia"] = listOf("¿eres una persona?", "¿eres real?", "¿eres un robot?", "¿eres una inteligencia artificial?", "¿hay alguien ahí?", "¿me escuchas de verdad?")
        m["c_si"] = listOf("sí", "vale", "venga", "dale", "claro", "sí, por favor", "me parece bien", "perfecto", "de acuerdo", "por qué no", "va")
        m["todas"] = listOf("pon todas mis canciones", "quiero escuchar toda mi música", "reproduce toda mi biblioteca", "ponlas todas sin repetir ninguna", "todo mi órbita", "todas las canciones que tengo, sin repetir", "quiero oír todas mis canciones")
        m["recomendar"] = listOf("recomiéndame algo", "¿qué me recomiendas?", "descúbreme canciones nuevas que me puedan gustar", "algo nuevo que me pueda gustar", "¿conoces alguna canción que me guste?", "sugiéreme una canción nueva", "quiero descubrir música nueva de internet")
        m["c_no"] = listOf("no", "no gracias", "mejor no", "déjalo", "ahora no", "paso", "no hace falta", "nada, olvídalo")
        m["remix"] = listOf("hazme un remix", "mezcla mis canciones como un DJ", "quiero un remix con mis canciones", "móntame una remezcla", "haz una mezcla de DJ con varias canciones", "prepara un remix para la fiesta", "junta varias canciones en un remix", "un mashup con mis canciones", "pincha mis canciones como en una discoteca", "haz que las canciones se mezclen como un DJ")
        m["cabina"] = listOf("abre la cabina", "quiero ir a la cabina de DJ", "quiero montar yo el remix", "llévame a la cabina", "déjame mezclar a mí", "quiero hacer de DJ", "abre la mesa de mezclas", "quiero editar yo las transiciones")
        m["recordar"] = listOf("recuerda que mañana tengo un examen", "apúntate que no me gusta madrugar", "acuérdate de que el sábado es mi cumpleaños", "no olvides que tengo un perro", "quiero que sepas que me encanta viajar", "memoriza que mi color favorito es el azul", "ten en cuenta que trabajo de noche", "apunta que el lunes empiezo en un trabajo nuevo", "recuérdalo: mi hermana se llama Lucía", "que no se te olvide que soy vegetariano")
        m
    }
    /** Lo mismo, como texto (para saber si hay que volver a preparar los vectores guardados). */
    val BANK_SIG: String by lazy { BANK.entries.joinToString("\u0002") { (k, v) -> k + "\u0001" + v.joinToString("\u0001") } }
    /** Lo que pregunta cuando no lo tiene claro. */
    val ASK: Map<String, String> = mapOf(
        "pausa" to "¿Paro la música?",
        "seguir" to "¿Sigo con la música?",
        "saltar" to "¿Paso a la siguiente?",
        "anterior" to "¿Vuelvo a la anterior?",
        "repetir" to "¿La pongo otra vez desde el principio?",
        "mas_ritmo" to "¿Subo el ritmo?",
        "mas_calma" to "¿Pongo algo más tranquilo?",
        "parecidas" to "¿Pongo más canciones como esta?",
        "me_gusta" to "¿La guardo en tus favoritas?",
        "no_mas" to "¿No te la vuelvo a poner?",
        "subir_vol" to "¿Subo el volumen?",
        "bajar_vol" to "¿Bajo el volumen?",
        "que_suena" to "¿Quieres saber qué suena?",
        "por_que" to "¿Quieres saber por qué la he puesto?",
        "letra" to "¿Te enseño la letra?",
        "radio" to "¿Pongo el modo radio?",
        "favoritas" to "¿Te pongo tus favoritas?",
        "descubrir" to "¿Te pongo canciones que no has escuchado?",
        "sorpresa" to "¿Te sorprendo con una mezcla?",
        "tiempo" to "¿Te digo qué tiempo hace?",
        "hora" to "¿Te digo la hora?",
        "resumen" to "¿Te cuento cómo ha ido tu semana?",
        "todas" to "¿Te pongo todas tus canciones, sin repetir ninguna?",
        "recomendar" to "¿Te recomiendo una canción nueva?",
        "remix" to "¿Te hago un remix con tus canciones?",
        "cabina" to "¿Abro el Estudio de DJ?",
        "recordar" to "¿Quieres que lo recuerde?"
    )
    val OFFER_REQ: Map<String, String> = mapOf("m_relax" to "algo tranquilo", "m_triste" to "algo que me acompañe", "m_animar" to "algo alegre para animarme", "m_fiesta" to "música de fiesta",
        "m_focus" to "música para concentrarme", "m_coche" to "música para el viaje", "m_deporte" to "algo con energía")
    val NUM: Map<String, Int> = mapOf("un" to 1, "una" to 1, "dos" to 2, "tres" to 3, "cuatro" to 4, "cinco" to 5, "seis" to 6, "siete" to 7, "ocho" to 8, "nueve" to 9, "diez" to 10)
    val CLOUD: Map<String, String> = mapOf("mas_movida" to "mas_ritmo", "mas_tranquila" to "mas_calma", "subir_volumen" to "subir_vol", "bajar_volumen" to "bajar_vol")
    /** Las frases de la comprobación de «Ajustes» y lo que significan. */
    val TEST: List<Pair<String, String>> = listOf(
        "para un momento la música" to "pausa",
        "espera que no oigo nada, pon pausa" to "pausa",
        "ya puedes volver a ponerla" to "seguir",
        "dale otra vez que ya estoy aquí" to "seguir",
        "esta me tiene harto, otra" to "saltar",
        "pásala que no me apetece" to "saltar",
        "vuelve a poner la que sonaba antes" to "anterior",
        "algo con más caña que me duermo" to "mas_ritmo",
        "sube un poco el ritmo" to "mas_ritmo",
        "algo más relajado, que es muy tarde" to "mas_calma",
        "más canciones de este estilo" to "parecidas",
        "sigue con este rollo" to "parecidas",
        "esta canción es un temazo" to "me_gusta",
        "me encanta esta, guárdala" to "me_gusta",
        "no quiero oír esta nunca más" to "no_mas",
        "súbele que no se escucha" to "subir_vol",
        "bájale un poco que está muy fuerte" to "bajar_vol",
        "¿cómo se llama la canción que suena?" to "que_suena",
        "¿por qué has puesto esta canción?" to "por_que",
        "enséñame la letra" to "letra",
        "¿va a hacer frío hoy?" to "tiempo",
        "algo tranquilo para relajarme en el sofá" to "m_relax",
        "música para concentrarme estudiando" to "m_focus",
        "pon algo para bailar en la fiesta" to "m_fiesta",
        "música para salir a correr" to "m_deporte",
        "música triste para llorar un rato" to "m_triste",
        "buenas tardes nova" to "c_saludo",
        "muchísimas gracias" to "c_gracias",
        "cuéntame algo gracioso" to "c_chiste",
        "estoy agotado de trabajar" to "c_cansado",
        "¿y tú quién eres?" to "c_quien_eres",
        "elige tú lo que quieras" to "sorpresa",
        "pon las canciones que más me gustan" to "favoritas",
        "qué aburrimiento de tarde" to "c_aburrido",
        "ponte en modo radio" to "radio",
        "pon todas mis canciones sin repetir" to "todas",
        "¿qué me recomiendas de nuevo?" to "recomendar",
        "algo para la carretera" to "m_coche",
        "¿qué hora tenemos?" to "hora",
        "estoy muy contento hoy" to "c_feliz",
        "móntame un remix con mis canciones" to "remix",
        "quiero ir a la cabina de DJ" to "cabina",
        "apúntate que el martes tengo médico" to "recordar",
        "¿qué sabes sobre mí?" to "recuerdos"
    )
    val BB_TEST: List<String> = listOf("¿qué tal estás hoy?", "estoy cansado de tanto trabajar", "pon algo para estudiar sin distraerme")
    class Model(val repo: String, val label: String, val by: String, val lic: String, val prefix: String)
    val MODELS: List<Model> = listOf(
        Model("Xenova/multilingual-e5-small", "multilingual-e5-small", "Microsoft (intfloat)", "MIT", "query: "),
        Model("Xenova/paraphrase-multilingual-MiniLM-L12-v2", "paraphrase-multilingual-MiniLM-L12-v2", "sentence-transformers", "Apache-2.0", "")
    )
    val FILES: List<String> = listOf("onnx/model_quantized.onnx", "onnx/model_int8.onnx", "onnx/model_uint8.onnx")
    /** Lo que se le dice al cerebro grande (y la gramática de su respuesta). */
    val BB_SYSTEM: String = "Eres {NAME}, la DJ de Órbita, una app de música en el móvil. {PERSONA}\nHablas español con naturalidad y en frases cortas.\n\nLee lo que te dice el usuario y decide qué hacer. Contesta siempre con estas cuatro líneas:\naccion: una de estas: charla, mezcla, cancion, artista, remix, recordar, recuerdos, saltar, pausa, mas_movida, mas_tranquila, me_gusta\nrespuesta: lo que dirás en voz alta, una o dos frases cortas\ndetalle: si es mezcla, lo que quiere escuchar en pocas palabras; si es cancion, el título o el artista que pide; si es artista, su nombre; si es recordar, lo que hay que recordar, en pocas palabras y como lo diría él; si no, vacío\noferta: si le ofreces música sin ponerla todavía, qué pondrías; si no, vacío\n\nQué significa cada acción:\n- charla: saludos, preguntas sobre ti o sobre él, cómo se siente, opiniones, bromas y todo lo demás.\n- mezcla: quiere escuchar algo (un estilo, un ánimo o una actividad).\n- cancion: quiere oír una canción concreta o a un artista concreto.\n- artista: quiere saber cosas de un artista.\n- remix: quiere que le hagas un remix o que mezcles sus canciones como un DJ.\n- recordar: te pide que recuerdes algo, o te cuenta algo suyo que conviene recordar (su nombre, su trabajo, un plan).\n- recuerdos: quiere saber qué sabes o qué recuerdas de él.\n- saltar: quiere pasar a otra canción. pausa: quiere parar la música.\n- mas_movida y mas_tranquila: quiere cambiar el ritmo de lo que suena. me_gusta: le gusta lo que suena.\n\nNormas:\n- Nunca inventes datos de artistas ni de canciones (fechas, premios, discos, cifras). Si te preguntan por un artista, usa artista.\n- Si te cuenta cómo se siente, contesta con cariño y ofrece música en oferta.\n- No digas que vas a poner una canción concreta si no te la ha pedido: las canciones las elige la app, siempre de su música.\n- Usa lo que sabes del usuario cuando venga a cuento (su nombre, lo que te contó), sin repetirlo siempre. Nunca te inventes cosas de él.\n\nEjemplos:\nUsuario: esto está muy flojo\naccion: mas_movida\nrespuesta: ¡Subimos el ritmo!\ndetalle: \noferta: \n\nUsuario: ponme algo para cuando estoy de bajón\naccion: mezcla\nrespuesta: Te pongo algo suave para acompañarte.\ndetalle: canciones tranquilas y tristes\noferta: \n\nUsuario: ponme Despacito\naccion: cancion\nrespuesta: ¡Marchando!\ndetalle: Despacito\noferta: \n\nUsuario: ¿sabes algo de Rosalía?\naccion: artista\nrespuesta: Ahora te cuento.\ndetalle: Rosalía\noferta: \n\nUsuario: móntame algo con mis canciones como si fueras DJ\naccion: remix\nrespuesta: ¡Vamos a montar un remix!\ndetalle: \noferta: \n\nUsuario: recuerda que el viernes tengo una entrevista de trabajo\naccion: recordar\nrespuesta: Apuntado. ¡Mucha suerte el viernes!\ndetalle: el viernes tengo una entrevista de trabajo\noferta: \n\nUsuario: qué temazo, me encanta\naccion: me_gusta\nrespuesta: ¡A favoritas!\ndetalle: \noferta: \n\nUsuario: hoy he tenido un día horrible en el trabajo\naccion: charla\nrespuesta: Vaya, lo siento mucho. Ya estás en casa, respira. ¿Te pongo algo tranquilo?\ndetalle: \noferta: algo tranquilo para desconectar\n\nUsuario: ¿cuál es tu canción favorita?\naccion: charla\nrespuesta: Me cuesta elegir una, pero me encanta descubrir lo que te gusta a ti.\ndetalle: \noferta: "
    val BB_GRAMMAR: String = "root ::= \"accion: \" accion \"\\nrespuesta: \" resp \"\\ndetalle: \" det \"\\noferta: \" linea\naccion ::= \"charla\" | \"mezcla\" | \"cancion\" | \"artista\" | \"remix\" | \"recordar\" | \"recuerdos\" | \"saltar\" | \"pausa\" | \"mas_movida\" | \"mas_tranquila\" | \"me_gusta\"\nlinea ::= [^\\n]{0,60}\ndet ::= [^\\n]{0,90}\nresp ::= [^\\n]{1,200}"
}
