package __PACKAGE__

import java.text.Normalizer

/**
 * 9.0 · Lo que Nova entiende sin su cerebro descargado: las órdenes de todos los días, dichas como las dice cualquiera («pásala», «¿puedes
 * parar la música?», «súbele un poco», «ponla otra vez», «adelanta 30 segundos», «apágate en hora y media»), y, en «pon X», qué es lo
 * nombrado entre lo que tienes: una canción, un artista, un disco o una lista. Lo que no es nada de esto sigue su camino (una mezcla, la
 * memoria, la charla). Sin nada de Android: se prueba en el ordenador (pruebas/ordenes).
 */
internal object Entiende {
    enum class Que {
        PAUSA, SIGUE, MUSICA, SIGUIENTE, NO_GUSTA, ANTERIOR, PRINCIPIO, EN_BUCLE, TODO_EN_BUCLE, SIN_BUCLE, AL_AZAR, SIN_AZAR,
        SUBE, BAJA, VOLUMEN, GUSTA, YA_NO_GUSTA, NUNCA, SALTA, MINUTO, DUERME, DUERME_A, DUERME_FIN, NO_DUERME, CUANTO_DUERME,
        ABRE, SIN_LETRA, MODO, RADIO, SIN_RADIO, EMISORA, GUARDA, BUSCA, YOUTUBE,
        TODAS, SORPRESA, QUE_SUENA, DISCO, CUANTAS, CUANTAS_DE, QUE_VIENE, CUANTO_FALTA, DIA, HORA, ANIO, AYUDA
    }
    /**
     * Lo pedido. [n]: el volumen (0 a 100), los segundos (SALTA, con su signo; MINUTO, desde el principio), los minutos (DUERME) o la hora, en
     * minutos desde la medianoche (DUERME_A; [texto] «clara» si dijo de la mañana o de la noche). [texto]: el sitio, el nombre o lo buscado (BUSCA,
     * con [n] = 1: por la letra).
     */
    class Dicho(val que: Que, val n: Int = 0, val texto: String = "")

    /** Sin mayúsculas, acentos ni signos (como Biblio.norm). */
    private fun llano(s: String): String = Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(MARCAS, "").replace(SIGNOS, " ").replace(HUECOS, " ").trim()
    private val MARCAS = Regex("[\\u0300-\\u036f]"); private val SIGNOS = Regex("[^a-z0-9 ]"); private val HUECOS = Regex("\\s+")

    // ================================================================ lo que se dice alrededor
    private const val INFINITIVOS = "cambiar(?:la)?|pasar(?:la)?|saltar(?:la|me)?|subir(?:le|lo|la)?|bajar(?:le|lo|la)?|pausar(?:la)?|parar(?:la)?|repetir(?:la)?|guardar(?:la)?|ver|abrir|buscar|ir|poner(?:la|le|me)?|activar|desactivar|quitar(?:la)?|volver|reanudar|seguir|apagar(?:la)?|anadir(?:la)?|leer|quitarle"
    private val ANTES = Regex("^(?:oye|hey|ey|eh|hola|venga|anda|a ver(?: si)?|bueno|pues|vale|ok|porfa|porfi|por favor|nova|dj|mira|y|ahora|entonces|dime|sabes|ya puedes|(?:me |nos |te )?(?:puedes|podrias|podras|puede|podria)|" +
        "(?:quiero|quisiera|necesito|me gustaria) que(?: me| nos)?|haz que|haz(?:me)? el favor de|que(?= (?:pares?|sigas?|suene|se (?:pare|apague|repita|oiga)|no|deje|vuelva|pase|suba|baje|despues|luego|la musica)(?: |$))|(?:quiero|quisiera|necesito|me gustaria)(?= (?:$INFINITIVOS)(?: |$))) ")
    private val DESPUES = Regex(" (?:por favor|porfa|porfi|porfis|please|gracias|nova|ya|ahora(?: mismo)?|anda|venga|tia|tio|amiga|guapa|crack|cuando puedas|si puedes|vale|ok|eh|de una vez|un (?:momento|momentito|segundo|segundito|rato|ratito|instante))$")
    private val CORTESIA = Regex(" (?:por favor|porfa|porfi|porfis|please|nova|anda|venga|cuando puedas|si puedes)$")
    /** La frase sin «oye», «¿puedes…?», «por favor», «ahora»… */
    private fun pela(q: String, fin: Regex = DESPUES): String { var x = q; while (true) { val y = fin.replace(ANTES.replace(x, ""), ""); if (y == x || y.isEmpty()) return x; x = y } }

    // ================================================================ las piezas
    private const val C = "(?:cancion|tema|pista|rola|temazo|track|musica)"
    private const val C2 = "(?:cancion|tema|pista|rola|temazo|track)"
    private const val QUE_SUENA = "(?: que (?:suena|esta sonando|esta puesta|estoy (?:oyendo|escuchando)))?"
    /** La que suena, nombrada: «esta», «esa canción», «la canción que suena», «canción». */
    private const val ESTA = "(?:(?:esta|esa|este|ese|la|el)(?: misma| mismo)?(?: $C)?$QUE_SUENA|esto|eso|$C)"
    /** … sin confundirla con la música en general ni con un género («me gusta la música», «odio el rock»). */
    private const val E2 = "(?:(?:esta|esa|este|ese|esto|eso)(?: $C2| musica)?|(?:la|el) $C2)$QUE_SUENA"
    private const val M = "(?:(?:la |el |esta |esa |mi |toda la )?(?:musica|sonido|reproduccion|reproductor|cancion|audio|tema|app|aplicacion|orbita)|eso|esto|todo)"
    private const val POCO = "(?:un poco|un poquito|poquito|un pelin|tantito|tantico|mas|mucho|bastante|algo)"
    private const val PON = "(?:pon|ponme|ponnos|poner|ponerme|ponernos|(?:me |nos )?(?:pones|pongas))"
    private const val OTRA_VEZ = "(?:otra vez|de nuevo|una vez mas|nuevamente)"
    private const val DE_CERO = "(?:desde|al|por)(?: el)? (?:principio|inicio|comienzo|cero)"
    private const val SIN_PARAR = "(?:todo el (?:rato|tiempo|dia)|sin parar|siempre|una y otra vez|infinitamente|sin fin|hasta que (?:te diga|me canse|yo diga))"
    private const val BUCLE = "(?:bucle|repeticion|repetir|loop)"
    private const val AZAR = "(?:aleatorio|aleatoria|shuffle|azar|random|reproduccion aleatoria|orden aleatorio)"
    private const val MEZCLADAS = "(?: sin repetir(?:las)?(?: ninguna)?| (?:en |al )?(?:modo )?$AZAR| mezcladas| barajadas| revueltas| desordenadas)*"
    private const val FAV = "favorit[oa]s?"
    private const val GUSTA = "(?:gusta|encanta|flipa|mola|chifla|fascina|gusto|encanto)"
    /** «Apágate», «para la música», «se apague»… cuando lleva detrás (o delante) cuándo. */
    private const val PARA = "(?:(?:(?:te |la musica )?(?:se )?(?:apagues?|pares?|duermas?|pauses?)(?: sol[oa])?|apaga(?:te|la|lo|r|rte)?|duermete|para(?:te|la|lo|r|rte)?|pausa(?:la|lo|r)?|deten(?:te|la|lo)?|quita(?:la)?|corta(?:la)?|calla(?:te)?|silencio|stop)(?: $M)?|deja de sonar)"
    private const val VIDEO = "(?:video|videoclip|video clip|clip)(?: oficial| musical)?"

    private class Regla(val que: Que, p: String, val n: Int = 0, val texto: String = "") { val re = Regex("^(?:$p)$") }
    private fun r(que: Que, vararg p: String, n: Int = 0, texto: String = "") = p.map { Regla(que, it, n, texto) }
    private fun sitio(a: String, vararg p: String) = r(Que.ABRE, *p, texto = a)

    /** «abre…», «ve a…», «enséñame…», delante de un sitio de la app. */
    private const val IR = "(?:(?:abre|abreme|abrir|ve|vete|ir|vamos|llevame|entra|entrar|ensename|ensena|muestrame|muestra|mostrar|ver|leer|mira|mirar|vuelve|volver|me ensenas|me muestras|me abres|dejame ver)(?: a| al| en)?(?: (?:la pantalla(?: de| del)?|el apartado(?: de| del)?|pantalla(?: de| del)?|apartado(?: de| del)?|la|el|los|las|mi|mis|toda mi))* )"

    private const val COLOR = "(?:(?:pon|ponme|poner|activa|activar|cambia|cambiar|quiero|usa)(?: la app| orbita)?(?: el| al| a| en)? )?"
    private const val EN_COLOR = "(?:pon|ponlo|ponla|ponte|poner|cambia|cambiar|cambialo)(?: la app| orbita| la pantalla)? (?:en|a)(?: modo| tema)? "
    private const val SIN_COLOR = "(?:quita|quitar|desactiva|desactivar|apaga)(?: el)? (?:modo|tema) "

    // ================================================================ las órdenes, en el orden en que se miran
    private val REGLAS: List<Regla> by lazy(LazyThreadSafetyMode.NONE) { listOf(
        r(Que.NO_DUERME, "(?:quita|quitar|cancela|cancelar|desactiva|apaga|anula|borra|para|sin)(?:me)?(?: el| mi)? (?:temporizador|apagado(?: automatico)?)", "(?:ya )?no te (?:apagues|pares|duermas)", "no (?:apagues|pares|pauses)(?: la musica)?"),
        r(Que.CUANTO_DUERME, "cuanto (?:queda|falta)(?: de temporizador| para que (?:te apagues|te pares|se apague|se pare)(?: la musica)?)", "cuanto (?:le )?queda al temporizador", "(?:cuando|en cuanto|a que hora) (?:te|se) (?:apagas|paras|apaga|para)(?: la musica)?"),
        r(Que.DUERME_FIN, "(?:$PARA )?(?:al (?:acabar|terminar)|cuando (?:se )?(?:acabe|termine))(?: $ESTA)?", "(?:al (?:acabar|terminar)|cuando (?:se )?(?:acabe|termine))(?: $ESTA)? $PARA",
            "$PARA (?:despues de|al final de|tras) $ESTA", "(?:despues de|al final de|tras) $ESTA $PARA"),
        // (todo lo suyo, sin repetir; y «lo que quieras», que elija ella)
        r(Que.TODAS, "(?:(?:$PON|reproduce|quiero(?: oir| escuchar)?|escuchar) )?(?:todas (?:mis|las) canciones|toda (?:mi|la) (?:musica|biblioteca)|todo (?:(?:mi )?orbita|lo que tengo))$MEZCLADAS", "(?:$PON|reproduce) (?:todas|todo)$MEZCLADAS", "(?:ponlas|ponmelas|reproducelas) todas$MEZCLADAS"),
        r(Que.SORPRESA, "sorprende(?:me|nos)", "(?:(?:$PON|dame|quiero) )?(?:una )?sorpresa", "(?:$PON )?(?:(?:lo|la|el) que (?:(?:tu )?(?:quieras|prefieras|veas|elijas)(?: tu)?|sea|te (?:apetezca|parezca|guste|de la gana|venga en gana))|cualquier cosa)",
            "(?:elige|eligela|eligelo|escoge|escogela|escogelo|decide|decidelo) tu(?: misma)?", "tu (?:eliges|escoges|decides|mandas|misma)", "$PON algo", "(?:(?:$PON|quiero(?: oir| escuchar)?|dame) )?algo (?:diferente|distinto)", "cambia(?:me)? de (?:estilo|rollo|onda|genero|tercio)"),
        // la música y el volumen
        r(Que.PAUSA, "(?:pausa|pausala|pausalo|pausar|pausarla|pauses?|para|parala|paralo|parar|pararla|pares?|cierra|deten|detenla|detenlo|detente|detener|detengas|frena|frenala|corta|cortala|calla|callate|callala|calles|se calle|stop|silencio|silencia|silenciala|mute|apaga|apagala|apagalo|apagate|apagues|apagar|apagarla|espera|esperate|basta)(?: $M)?",
            "(?:para|pausa|deten) (?:esta|esa|este|ese)(?: $C)?", "(?:dale|pon|ponle|prende|activa)(?: a| al| el| la)? (?:pausa|stop)(?: a $M)?", "(?:quita|quitame|quitar|quitale) (?:la musica|el sonido|el audio|el volumen)",
            "(?:(?:pon|ponla|ponle|ponlo|ponme|poner|dale|darle|dar|haz)(?: $M)?(?: a| al| en| una| la)* )?pausa", "(?:deja|deje|dejes|para|pares) de (?:sonar|reproducir|tocar)", "no (?:quiero|pongas) mas musica"),
        r(Que.SIGUE, "(?:sigue|sigas|siga|seguir|continua|continues|continuar|reanuda|reanudala|reanudar|retoma|retomala|reproduce|play|dale|arranca|despausa|despausala|prosigue)(?: con| a)?(?: $M)?(?: sonando| tocando| reproduciendo)?(?: por)?(?: donde (?:iba|ibamos|estaba|la deje|lo deje|nos quedamos|me quede))?",
            "(?:dale|darle|dar|pon|ponle|ponla|pulsa|aprieta)(?: a| al| el)? (?:play|reproducir)", "ponl[ao]", "(?:quita|quitale|quitar|saca|sacala)(?: la| el| de| de la)? pausa", "(?:vuelve|volver) a (?:poner (?:la )?musica|sonar)", "pon otra vez (?:la )?musica", "pon (?:la )?musica otra vez"),
        r(Que.MUSICA, "(?:$PON|enciende|prende|activa|quiero(?: oir| escuchar)?|dame|me apetece(?: oir| escuchar)?|echa|echame|suene)(?: un poco de| algo de| la| mi)? musica", "musica"),
        r(Que.NUNCA, "no (?:me |nos )?(?:la |lo )?pongas(?: mas| nunca| nunca mas| jamas)", "no (?:me |nos )?pongas(?: mas| nunca| nunca mas| jamas) $E2", "no (?:me |nos )?pongas $E2(?: mas| nunca| nunca mas| jamas)", "nunca mas (?:me )?pongas $E2", "no (?:me |nos )?(?:la |lo )?vuelvas a poner(?:la|lo|mela)?(?: $E2)?(?: mas| nunca)?",
            "no quiero volver a (?:oir|escuchar)(?:la|lo)?(?: $E2)?(?: mas| nunca| nunca mas)?", "no (?:la |lo )?quiero (?:oir|escuchar)(?:la|lo)?(?: mas| nunca mas)(?: $E2)?", "no quiero (?:oir|escuchar) $E2(?: mas| nunca| nunca mas| jamas)",
            "(?:odio|detesto|aborrezco|no soporto|no aguanto) $E2", "(?:quita|quitala|quitamela|borra|borrala|elimina|eliminala)(?: $E2)? para siempre", "(?:esta|esa)(?: $C2)? (?:nunca mas|jamas)", "no vuelva a sonar(?: $E2)?"),
        r(Que.YA_NO_GUSTA, "ya no me $GUSTA(?: $E2)?", "(?:esta|esa)(?: $C2)? ya no me $GUSTA", "(?:quita|quitala|quitalo|quitar|quitarla|saca|sacala|borra|borrala|elimina|eliminala)(?: $E2)? de (?:mis |las |los )?$FAV", "(?:quita|quitale)(?: el)? (?:me gusta|like|corazon)"),
        r(Que.NO_GUSTA, "no me (?:$GUSTA|convence|apetece|agrada)(?: nada| mucho)?(?: $E2)?(?: nada)?", "(?:esta|esa)(?: $C2)? no me (?:$GUSTA|convence|apetece|agrada)(?: nada| mucho)?", "que (?:$C2 (?:mas |tan )?)?(?:fea|mala|horrible|aburrida|pesada)(?: $C2)?(?: es)?(?: $E2)?"),
        r(Que.GUSTA, "me $GUSTA(?: mucho| muchisimo| un monton| bastante)?(?: $E2)?(?: mucho| muchisimo| un monton)?", "(?:amo|adoro) $E2", "(?:esta|esa)(?: $C2)? me $GUSTA(?: mucho| muchisimo| un monton)?",
            "(?:guarda|guardala|guardalo|guardame|guardamela|guardar|anade|anadela|anadelo|anadir|anadirla|agrega|agregala|agregalo|mete|metela|meteme|pon|ponla|ponlo|ponme|poner|apunta|apuntala|marca|marcala|suma|sumala)(?: $E2)? (?:a|en|como|entre)(?: mis| las| los| la| mi| una)? $FAV",
            "(?:guarda|guardala|guardamela|guardame|guardar)(?: $E2)?", "favorit[oa]", "a (?:mis |las |los )?$FAV", "(?:(?:dale|darle|dar|ponle|pon)(?: a| al| un)? )?(?:me gusta|like|corazon)(?: a $E2)?", "(?:es un |que |menudo |vaya )?temazo(?: es)?(?: este| esta)?", "que (?:$C2 (?:mas |tan )?)?(?:buena|bonita|chula|guapa|linda|bella)(?: $C2)?(?: es)?(?: $E2)?"),
        // cuál suena
        r(Que.SIGUIENTE, "(?:(?:$PON|pasa|pasar|pasame|salta|saltar|saltate|cambia|cambiar|ve|vete|ir|vamos|dale|darle|quiero(?: oir| escuchar)?|escuchar|avanza|reproduce|tira|toca)(?: a| con| de)?(?: la| el| al)? )?(?:(?:la |el |al |a la )?(?:siguiente|proxima|proximo)(?: $C)?|(?:la )?$C (?:siguiente|proxima)|(?:la |a la )(?:$C )?que (?:sigue|viene)(?: ahora| despues| luego)?)",
            "(?:(?:$PON|quiero(?: oir| escuchar)?|escuchar|dame|busca|buscame|cambia a|pasa a|dale a) )?(?:otra|otro)(?: $C| cosa| distinta| diferente)?",
            "(?:pasa|pasar|pasala|pasalo|pasamela|pasarla|pases|salta|saltar|saltala|saltalo|saltate|saltatela|saltarla|saltes|cambia|cambiar|cambiala|cambialo|cambiame|cambiamela|cambiarla|cambies|pasame|adelanta|adelantala|adelantar|brinca|brincala|brincatela|skip|next)(?: de| a)?(?: $ESTA)?",
            "(?:quita|quitala|quitalo|quitame|quitamela|quitar|quitarla|quites|saca|sacala)(?: $ESTA)?", "(?:esta|esa)(?: $C)? no", "no (?:la |lo )?quiero(?: oir| escuchar)?(?:la)?(?: (?:esta|esa)(?: $C)?)?(?<!^no quiero)"),
        r(Que.ANTERIOR, "(?:(?:$PON|vuelve|volver|regresa|regresar|ve|vete|ir|retrocede|dale|pasa|quiero(?: oir| escuchar)?|escuchar|repite|reproduce|cambia|toca)(?: a poner| a oir| a escuchar)?(?: a| con| de)?(?: la| el| al)? )?(?:la |el |al |a la )?(?:$C )?(?:anterior|previa|de antes|que (?:sonaba|estaba|has puesto|pusiste|ha sonado|sono|habia)(?: sonando| puesta)? antes)(?: $C)?", "(?:$PON |vuelve a )?(?:la |el )(?:$C )?que (?:sonaba|estaba)(?: sonando| puesta)?",
            "(?:(?:vuelve|volver|ve|ir|pasa|echa|echala|tira|regresa)(?: para| hacia| una)? |una |para |hacia )?atras", "(?:retrocede|regresa|devuelve)(?: una| la)?(?: $C)", "(?:regresa|devuelve|retrocede)(?:la|te)"),
        r(Que.PRINCIPIO, "$OTRA_VEZ(?: $ESTA)?", "(?:esta|esa)(?: $C)? $OTRA_VEZ", "(?:pon|ponla|ponlo|ponme|ponmela|poner|ponerla|toca|tocala|reproduce|reproducela|escuchar|escucharla|oir|oirla|quiero (?:oir|escuchar)(?:la|lo)?|dale|suene)(?: $ESTA)? (?:$OTRA_VEZ|$DE_CERO)", "(?:pon|ponme|poner|toca|reproduce|quiero (?:oir|escuchar)|dale) $OTRA_VEZ $ESTA",
            "(?:la |lo )?(?:repite|repitela|repitelo|repitemela|repetir|repetirla|repitas)(?: $ESTA)?(?: $OTRA_VEZ| $DE_CERO)?", "(?:vuelve|volver) a (?:empezar|empezarla|poner|ponerla|ponerlo|ponermela|oirla|escucharla|oir|escuchar|reproducir|reproducirla|tocarla)(?: $ESTA)?(?: $DE_CERO)?", "(?:vuelve|volver) $DE_CERO(?: de $ESTA)?",
            DE_CERO, "(?:empieza|empiezala|empezar|empezarla|comienza|reinicia|reiniciala|reiniciar)(?: $ESTA)?(?: $OTRA_VEZ| $DE_CERO)?"),
        r(Que.SIN_BUCLE, "(?:quita|quitale|quitar|desactiva|desactivar|apaga|para|cancela|sin|no quiero)(?: el| la)?(?: modo)? $BUCLE", "(?:deja|dejes) de repetir(?:la|lo)?(?: $ESTA)?", "no (?:la |lo )?repitas(?: mas)?(?: $ESTA)?(?: mas)?"),
        r(Que.TODO_EN_BUCLE, "(?:repite|repetir)(?: toda| todas)?(?: la| las) (?:lista|cola|mezcla|playlist|canciones)(?: entera| completa)?(?: en $BUCLE| $SIN_PARAR)?", "(?:repite|repetir) todo", "(?:pon|poner|deja)(?: toda)? la (?:lista|cola|mezcla|playlist)(?: entera)? en $BUCLE"),
        r(Que.EN_BUCLE, "(?:(?:pon|ponla|ponlo|ponme|poner|ponerla|deja|dejala|dejalo|repite|repitela|reproduce|reproducela)(?: $ESTA)? )?en (?:modo )?$BUCLE", "(?:(?:activa|activar|activame|enciende|pon|quiero) )?(?:el |la )?(?:modo )?$BUCLE", "(?:repite|repitela|repitelo|repetir|ponla)(?: $ESTA)? $SIN_PARAR", "repite siempre(?: $ESTA)?", "se repita(?: $ESTA)?(?: $SIN_PARAR)?", "repetir una $C2"),
        r(Que.SIN_AZAR, "(?:quita|quitar|desactiva|desactivar|apaga|para|cancela|sin|no quiero)(?: el| la)?(?: modo)? $AZAR", "(?:(?:pon|ponlas|ponlo|ponla|ponme|reproduce)(?: la cola| la lista| las canciones)? )?en(?: su)? orden(?: normal)?"),
        r(Que.AL_AZAR, "(?:(?:pon|ponlas|ponlo|ponla|ponme|poner|ponerlas|activa|activar|activame|enciende|quiero|dale|reproduce|cambia)(?: a| al)? )?(?:(?:las canciones|la cola|la lista|la musica|mi musica|esta lista) )?(?:en |al |el |la )?(?:modo )?$AZAR", "(?:baraja|barajar|barajala|barajalas|desordena|desordenala|revuelve)(?: la cola| las canciones| la lista| la musica| mi musica)?"),
        r(Que.SUBE, "(?:sube|subir|subele|subelo|subela|subeme|subirle|subirlo|subirla|subas|suba|aumenta|aumentar)(?: $POCO)*(?: a| al)?(?: (?:(?:el |la )?(?:volumen|musica|sonido|audio|cancion)|eso|esto|ahi))?(?: $POCO)*", "(?:(?:pon|ponla|ponlo|ponle|ponme|poner|ponerlo|dale)(?: la musica| el volumen| la cancion)? )?(?:un poco |un poquito |bastante |mucho )?mas (?:alto|alta|fuerte|dur[oa]|volumen)(?: el volumen| la musica| de volumen)?", "(?:echa|mete|da)le(?: mas)? volumen",
            "no se (?:oye|escucha)(?: nada| bien| casi| casi nada| la musica)?", "no (?:la |lo )?(?:oigo|escucho)(?: nada| bien| casi nada| la musica)?", "(?:la musica |el volumen )?(?:esta|se oye|se escucha|suena) (?:muy|demasiado) (?:baj[oa]|bajit[oa]|floj[oa])"),
        r(Que.BAJA, "(?:baja|bajar|bajale|bajalo|bajala|bajame|bajarle|bajarlo|bajarla|bajes|baje|reduce|reducir)(?: $POCO)*(?: a| al)?(?: (?:(?:el |la )?(?:volumen|musica|sonido|audio|cancion)|eso|esto|ahi))?(?: $POCO)*", "(?:(?:pon|ponla|ponlo|ponle|ponme|poner|ponerlo|dale)(?: la musica| el volumen| la cancion)? )?(?:un poco |un poquito |bastante |mucho )?(?:mas (?:baj[oa]|bajit[oa]|floj[oa]|flojit[oa])|menos (?:volumen|alto|alta|fuerte))(?: el volumen| la musica)?",
            "(?:la musica |el volumen )?(?:esta|se oye|se escucha|suena) (?:muy|demasiado) (?:alt[oa]|fuerte)", "que (?:alt[oa]|fuerte) (?:esta|suena|se oye)(?: la musica)?", "demasiado (?:alt[oa]|fuerte)"),
        // la app
        r(Que.MODO, "$COLOR(?:modo|tema) (?:oscuro|noche|de noche|nocturno)", "$EN_COLOR(?:oscuro|noche)", "$SIN_COLOR(?:claro|dia|de dia)", texto = "oscuro"),
        r(Que.MODO, "$COLOR(?:modo|tema) (?:claro|dia|de dia|diurno)", "$EN_COLOR(?:claro|dia)", "$SIN_COLOR(?:oscuro|noche|de noche|nocturno|negro)", texto = "claro"),
        r(Que.MODO, "$COLOR(?:modo |tema )?negro puro", "$COLOR(?:modo|tema) negro", "${EN_COLOR}negro(?: puro)?", texto = "negro"),
        r(Que.SIN_RADIO, "(?:quita|quitame|quitar|apaga|apagar|para|desactiva|cierra|termina|sal|salir)(?: el| la| del| de la)?(?: modo)? radio"),
        r(Que.RADIO, "(?:(?:pon|ponme|poner|activa|activar|enciende|quiero|empieza)(?: el| la)? )?(?:el |la )?(?:modo )?radio"),
        sitio("letra", "(?:$IR|(?:pon|ponme|poner|quiero|dame)(?: la)? |la )?letras?(?: de $ESTA)?"),
        r(Que.SIN_LETRA, "(?:quita|quitar|quitame|cierra|cerrar|oculta|esconde|no quiero(?: ver)?|ya no quiero(?: ver)?)(?: la)? letra"),
        sitio("dormir", "(?:$IR|(?:pon|ponme|poner|activa|programa|quiero)(?: el| un| mi)? |el )?temporizador"),
        sitio("ecualizador", "(?:$IR|(?:pon|ponme|cambia|cambiar|quiero cambiar)(?: el)? |el )?ecualizador", "(?:(?:pon|ponme|ponle|dale|quiero) )?(?:mas|menos) (?:graves|bajos|agudos|medios)", "(?:sube|subele|subir|baja|bajale|bajar|aumenta|refuerza|reduce)(?: a)?(?: los| el)? (?:graves|bajos|agudos|medios)"),
        sitio("aspecto", "(?:cambia|cambiar|quiero cambiar|elige)(?: el| los| la)? (?:tema|color|colores|aspecto|fondo) de (?:la app|orbita|la aplicacion)", "(?:cambia|cambiar|quiero cambiar)(?: el| los)? (?:colores|aspecto|color)", "${IR}?aspecto"),
        sitio("ajustes", "${IR}?(?:ajustes|configuracion|opciones|preferencias)"),
        sitio("favoritas", "$IR(?:canciones )?$FAV"),
        sitio("listas", "${IR}?(?:mis )?(?:listas|playlists|listas de reproduccion)"),
        sitio("musica", "$IR(?:musica|biblioteca|canciones)"),
        sitio("buscar", "${IR}?(?:buscar|buscador|busqueda)(?: una cancion| canciones| musica| algo)?"),
        sitio("inicio", "$IR(?:inicio|principal)", "pantalla (?:de inicio|principal)"),
        sitio("cola", "${IR}?(?:la )?cola(?: de reproduccion)?", "que hay en la cola"),
        sitio("reproductor", "$IR(?:reproductor|pantalla completa|cancion$QUE_SUENA)", "pantalla completa"),
        sitio("despertador", "$IR(?:despertador|alarmas?)"),
        sitio("tu", "$IR(?:tu|perfil|estadisticas)", "(?:mis )?estadisticas", "mi perfil"),
        // lo que se pregunta
        r(Que.QUE_SUENA, "(?:que|cual)(?: es)?(?: esta| la| lo que)?(?: $C)? (?:es|suena|esta sonando|esta puesta|estoy (?:oyendo|escuchando)|esta|(?:me )?has puesto)(?: (?:esta|este|esto|esa|eso))?(?: $C)?(?: que suena)?", "(?:que|cual) es (?:esta|este|esto)(?: $C)?(?: que suena)?", "como se (?:llama|titula)(?: $ESTA)?", "quien (?:la )?(?:canta|toca)(?: $ESTA)?", "quien es (?:(?:el|la) que canta|este|esta|(?:el|la) (?:cantante|artista|grupo|banda))", "que (?:artista|grupo|cantante|banda) (?:es|canta|suena)(?: este| $ESTA)?", "de quien es(?: $ESTA)?", "(?:el )?(?:nombre|titulo) de $ESTA"),
        r(Que.DISCO, "(?:de|en)? ?que (?:disco|album)(?: es| esta| sale)?(?: $ESTA)?", "como se llama (?:el|este) (?:disco|album)"),
        r(Que.QUE_VIENE, "(?:que|cual)(?: es)?(?: la)?(?: $C)? (?:viene|sigue|va|toca|suena|la siguiente|siguiente|proxima|la proxima|sera la siguiente)(?: ahora| despues| luego| a continuacion)?(?: $C)?"),
        r(Que.CUANTO_FALTA, "cuanto (?:le )?(?:falta|queda|dura)(?: (?:a|de|por)(?: la)?)?(?: $ESTA)?", "cuanto (?:falta|queda) para que (?:acabe|termine|se acabe)(?: $ESTA)?"),
        r(Que.DIA, "que dia (?:es|estamos)(?: hoy)?", "a (?:que(?: dia)?|cuantos) estamos(?: hoy)?", "que fecha es(?: hoy)?"),
        r(Que.HORA, "que hora(?:s)? (?:es|son|tenemos|tienes)", "(?:me dices |dame )?la hora", "tienes hora"),
        r(Que.ANIO, "$IR?(?:el |mi )?(?:resumen|repaso) (?:del|de mi|de este|de todo el) ano", "$IR(?:mi )?ano(?: en orbita| en musica)?", "mi ano(?: en orbita| en musica)?", "como ha sido mi ano", "que he escuchado este ano"),
        r(Que.AYUDA, "ayuda(?:me)?", "que (?:mas |otras |cosas )?(?:cosas )?(?:puedes|sabes) hacer(?: por mi)?", "que (?:te )?puedo (?:pedir|pedirte|decir|decirte|preguntarte)", "(?:para que sirves|como funcionas|instrucciones)")
    ).flatten() }

    // ================================================================ la orden
    /** [q], ya sin mayúsculas, acentos ni signos (Biblio.norm). null: no es una orden de estas. */
    fun lee(q: String): Dicho? {
        val x = pela(q); if (x.isEmpty()) return null
        return dormir(x) ?: emisora(x) ?: guarda(x) ?: youtube(x) ?: minuto(x) ?: volumen(x) ?: cuantas(x) ?: REGLAS.firstOrNull { it.re.matches(x) }?.let { Dicho(it.que, it.n, it.texto) } ?: busca(x)
    }

    // ---------------------------------------------------------------- apagarse
    private const val CUANDO = "(?:en|dentro de|de aqui a|a|sobre|hacia)"
    private val APAGA = listOf("(?:(?:me voy|voy) a dormir |a dormir |buenas noches )?$PARA ($CUANDO .+)", "($CUANDO .+) $PARA", "(?:(?:pon|ponme|poner|activa|activame|programa|quiero|haz)(?: un| el| mi| otro)? )?temporizador ((?:de |a |para |en |dentro de )?.+)").map { Regex("^$it$") }
    private val CLARA = Regex(" (?:de|por|en) la (?:manana|tarde|noche|madrugada)(?: |$)| del mediodia(?: |$)| [ap] ?m(?: |$)")
    private fun dormir(x: String): Dicho? {
        val t = APAGA.firstNotNullOfOrNull { it.find(x) }?.groupValues?.get(1) ?: return null
        (Pedido.minutos(t) ?: Regex("^(?:en|dentro de) (.+)$").find(t)?.let { Pedido.numero(it.groupValues[1]) }?.takeIf { it > 0 })?.let { return Dicho(Que.DUERME, it) }
        val h = Pedido.hora(t) ?: return null; return if (h < 0) null else Dicho(Que.DUERME_A, h, if (h >= 780 || CLARA.containsMatchIn(t)) "clara" else "")
    }

    // ---------------------------------------------------------------- por dónde va
    private val MAS = Regex("^(?:adelanta|adelantala|adelantalo|adelantar|avanza|avanzar|avanzala|salta|saltar|saltate|pasa)(?: $ESTA)? (?:unos )?(.+) (segundos?|seg|s|minutos?|min)(?: mas| adelante| hacia delante| hacia adelante)?$")
    private val MENOS = Regex("^(?:(?:retrocede|atrasa|atrasala|rebobina|rebobinala|vuelve|regresa|echa|tira)(?: $ESTA)?(?: atras| para atras| hacia atras)? )?(?:unos )?(.+) (segundos?|seg|s|minutos?|min)(?: atras| para atras| hacia atras)?$")
    private val UN_POCO = Regex("^(?:adelanta|adelantala|adelantalo|avanza|avanzala)(?: $ESTA)? un (?:poco|poquito|pelin)(?: $ESTA)?$"); private val ATRAS_POCO = Regex("^(?:(?:retrocede|rebobina|atrasa|vuelve|regresa|echa)(?: $ESTA)? un (?:poco|poquito|pelin)(?: atras| para atras| hacia atras)?(?: $ESTA)?|rebobina(?:la)?(?: $ESTA)?)$")
    private const val VE = "(?:(?:ve|vete|ir|salta|saltar|pasa|pon|ponla|ponlo|ponme|poner|llevame|empieza|vamos|vuelve)(?: $ESTA)?(?: a| al| en el| en| hasta el| desde el| por el)? )?(?:al |en el |el |desde el )?"
    private val AL_MINUTO = Regex("^${VE}minuto (.+)$"); private val AL_SEGUNDO = Regex("^${VE}segundo (.+)$"); private val AL_RELOJ = Regex("^(?:ve|vete|ir|salta|pon|ponla|ponlo)(?: $ESTA)?(?: a| al| en el| en) (\\d{1,2}) (\\d{2})$")
    private fun minuto(x: String): Dicho? {
        fun rato(n: String, de: String): Int? = if (n == "medio" && de.startsWith("m")) 30 else Pedido.numero(n)?.let { if (de.startsWith("m")) it * 60 else it }?.takeIf { it in 1..3600 }
        if (UN_POCO.matches(x)) return Dicho(Que.SALTA, 15); if (ATRAS_POCO.matches(x)) return Dicho(Que.SALTA, -15)
        MAS.find(x)?.let { m -> rato(m.groupValues[1], m.groupValues[2])?.let { return Dicho(Que.SALTA, it) } }
        MENOS.find(x)?.let { m -> if ("atras" in x || Regex("^(?:retrocede|atrasa|rebobina|echa|tira|regresa)").containsMatchIn(x)) rato(m.groupValues[1], m.groupValues[2])?.let { return Dicho(Que.SALTA, -it) } }
        AL_RELOJ.find(x)?.let { m -> val s = m.groupValues[2].toInt(); if (s < 60) return Dicho(Que.MINUTO, m.groupValues[1].toInt() * 60 + s) }
        AL_SEGUNDO.find(x)?.let { m -> Pedido.numero(m.groupValues[1])?.let { return Dicho(Que.MINUTO, it) } }
        val p = AL_MINUTO.find(x)?.groupValues?.get(1)?.split(' ') ?: return null
        val (m, k) = Pedido.numero(p, 0) ?: return null; var i = k; var s = 0
        if (p.getOrNull(i) in listOf("y", "con")) i++
        if (i < p.size) { if (p[i] == "medio" || p[i] == "media") { s = 30; i++ } else { val (n, j) = Pedido.numero(p, i) ?: return null; s = n; i += j }; if (p.getOrNull(i)?.startsWith("seg") == true) i++ }
        return if (i == p.size && s < 60) Dicho(Que.MINUTO, m * 60 + s) else null
    }

    // ---------------------------------------------------------------- el volumen, en un punto
    private val VOLUMEN = Regex("^(?:(?:pon|ponme|poner|sube|subir|baja|bajar|deja|cambia|ajusta|subas|bajes) )?(?:el |la )?(?:volumen(?: al?| en(?: el)?| hasta(?: el| la)?)?|(?:musica|sonido)(?: al?| hasta(?: el| la)?)) (.+)$"); private val PONLO = Regex("^(?:ponlo|ponla|subelo|subela|subele|bajalo|bajala|bajale|dejalo) (?:al?|hasta(?: el| la)?) (.+)$")
    private val PASO = Regex("^(sube|subir|subas|baja|bajar|bajes) (?:el )?volumen (?:(?:un|dos|tres|cuatro|cinco|diez|veinte|treinta|\\d+)(?: puntos?| rayas?| por ciento)?)$")
    private fun volumen(x: String): Dicho? {
        if (Regex("^(?:(?:pon|ponla|ponlo|ponme|sube|subelo)(?: la musica| el volumen)? )?a todo volumen$").matches(x)) return Dicho(Que.VOLUMEN, 100)
        // («sube el volumen 10» es subirlo, no dejarlo en 10)
        PASO.find(x)?.let { return Dicho(if (it.groupValues[1].startsWith("s")) Que.SUBE else Que.BAJA) }
        val v = (VOLUMEN.find(x) ?: PONLO.find(x))?.groupValues?.get(1)?.replace(Regex("( por ciento| de volumen)$"), "") ?: return null
        val n = when (v) { "maximo", "tope", "a tope" -> 100; "alto", "fuerte" -> 80; "mitad", "la mitad", "medio", "normal" -> 50; "bajo", "bajito", "flojo" -> 25; "minimo" -> 10; "cero" -> 0; else -> Pedido.numero(v)?.coerceIn(0, 100) ?: return null }
        return Dicho(Que.VOLUMEN, n)
    }

    // ---------------------------------------------------------------- radios, guardar, vídeos, buscar, contar
    private val EMISORAS = Regex("^(?:(?:pon|ponme|poner|busca|buscame|buscar|quiero(?: oir| escuchar)?|escuchar|abre|ensename|sintoniza|ver)(?: (?:una|unas|la|las|alguna|algunas|otra))? )?(?:emisoras?|radios|radio)(?: de radios?)?(?: de internet| online| en directo| por internet)?(?: de(?: musica(?: de)?)? (.+))?$")
    private val EMISORA = Regex("^(?:pon|ponme|poner|sintoniza|busca|quiero (?:oir|escuchar)|escuchar)(?: la| el)? ((?:los (?:40|cuarenta)(?: [a-z]+)?|cadena (?:ser|dial|cope|100|cien|elite)|cope|onda cero|radiole|rne|rac ?1|radio (?:3|tres|5|nacional(?: de espana)?|clasica|marca|maria)|(?:[a-z0-9]+ ){1,3}fm))$")
    private fun emisora(x: String): Dicho? {
        EMISORA.find(x)?.let { return Dicho(Que.EMISORA, texto = it.groupValues[1].replace("cuarenta", "40")) }
        val m = EMISORAS.find(x) ?: return null; val de = m.groupValues[1]
        // («pon la radio» y «modo radio» son la de Nova, que no se acaba; «una radio», «radios de rock» y «emisoras» son de las de verdad)
        return if (de.isEmpty() && !Regex("emisora|radios|una radio|radio (?:de|online|en|por)").containsMatchIn(x)) null else Dicho(Que.EMISORA, texto = de)
    }
    private val GUARDA = Regex("^(?:guarda|guardame|guardar|guardala|guardalas|guardalo|guardamela)(?: (?:esta|la|esa|esto|estas|las|mi))?(?: (?:mezcla|lista|sesion|seleccion|cola|playlist|canciones))?(?: (?:como|en)(?: una| mi)? (?:lista|playlist))?(?: (?:como|con el nombre(?: de)?|y llamala|llamada|que se llame) (?!lista|playlist|una |mi )(.+))?$")
    private val HAZ_LISTA = Regex("^(?:hazme|haz|crea|creame|prepara|monta)(?: una)? (?:lista|playlist) (?:con|de) (?:estas canciones|esto|estas|esta mezcla|la cola|lo que (?:suena|esta sonando))$")
    private fun guarda(x: String): Dicho? {
        if (HAZ_LISTA.matches(x)) return Dicho(Que.GUARDA)
        val m = GUARDA.find(x) ?: return null; return if (Regex("(?:^| )(?:mezcla|lista|sesion|seleccion|cola|playlist)(?: |$)").containsMatchIn(x) && !Regex(FAV).containsMatchIn(x)) Dicho(Que.GUARDA, texto = m.groupValues[1]) else null
    }
    private val EN_YOUTUBE = Regex("^(?:(?:$PON|busca|buscame|buscar|reproduce|quiero (?:ver|oir|escuchar)|ver|mira|abre) )?(?:(?:el |un |la )?(?:$VIDEO)(?: de| del)? )?(?:la cancion |el tema )?(.+?) en (?:youtube|you tube)$"); private val EL_VIDEO = Regex("^(?:$PON|busca|buscame|buscar|reproduce|quiero ver|ver|mira|ensename|abre)(?: el| un)? $VIDEO(?:(?: de| del)(?: la cancion| el tema)? (.+))?$")
    private fun youtube(x: String): Dicho? {
        if (Regex("^(?:(?:abre|ve a|ir a|vamos a|pon|ver|quiero ver|entra en|abrir) )?(?:youtube|you tube)$").matches(x)) return Dicho(Que.YOUTUBE)
        val m = EN_YOUTUBE.find(x) ?: EL_VIDEO.find(x) ?: return null; val de = m.groupValues[1]
        return Dicho(Que.YOUTUBE, texto = if (de.isEmpty() || Regex(E2).matches(de) || Regex("^(?:$VIDEO)$").matches(de)) "@" else de)
    }
    private val QUE_DICE = Regex("^(?:(?:$PONV|busca|buscame|buscar|encuentra|como se (?:llama|titula)|cual es|que cancion es|que cancion) )?(?:(?:la|una|esa|esta)(?: cancion)?|cancion|aquella) (?:que|donde) (?:dice|dicen|decia|canta|hace)(?: algo)?(?: asi)?(?: como)? (.+)$")
    private val LETRA_DE = Regex("^(?:$IR|(?:pon|ponme|poner|quiero|dame|busca|buscame|buscar)(?: la)? |la )?letra de(?: la cancion)? (.+)$")
    private val BUSCA = Regex("^(?:busca|buscame|buscar|encuentra|encuentrame|encontrar)((?: (?:la cancion|el tema|al artista|el artista|al grupo|el grupo|el disco|el album|canciones de|musica de|temas de|algo de|cosas de|a))*) (.+?)(?: (?:en|por) (?:internet|la red|google|la web|el buscador))?$")
    private fun busca(x: String): Dicho? {
        (QUE_DICE.find(x) ?: LETRA_DE.find(x))?.let { return Dicho(Que.BUSCA, 1, it.groupValues[1]) }
        val m = BUSCA.find(x) ?: return null; val de = m.groupValues[2]; return if (Regex("^(?:algo|musica|canciones|temas|unas?|otras?|mas)(?: |$)").containsMatchIn(de)) null else Dicho(Que.BUSCA, texto = de)
    }
    private const val EN_TOTAL = "(?: en (?:total|(?:el|mi) (?:movil|telefono)|(?:la |mi )?(?:biblioteca|musica|app|orbita)))*"
    private val CUANTAS = Regex("^(?:cuant[oa]s?|numero de) (canciones favoritas|favorit[oa]s|canciones|musica|temas|artistas|grupos|cantantes|discos|albumes|listas|playlists)(?: (?:tengo|hay|tienes|tenemos)$EN_TOTAL)?$")
    private val CUANTAS_DE = Regex("^cuantas (?:canciones|temas) (?:(?:tengo|hay|tienes|tenemos) )?del? (.+?)(?: (?:tengo|hay|tienes|tenemos))?$EN_TOTAL$")
    private fun cuantas(x: String): Dicho? {
        CUANTAS_DE.find(x)?.let { return Dicho(Que.CUANTAS_DE, texto = it.groupValues[1]) }
        return Dicho(Que.CUANTAS, texto = when (val k = CUANTAS.find(x)?.groupValues?.get(1) ?: return null) { "musica", "temas" -> "canciones"; "grupos", "cantantes" -> "artistas"; "albumes" -> "discos"; "playlists" -> "listas"; else -> if (Regex(FAV).containsMatchIn(k)) "favoritas" else k })
    }

    // ================================================================ «pon X»: qué se nombra
    /**
     * [nombre], sin mayúsculas, acentos ni signos; [tipo]: lo que ha dicho que es («cancion», «artista», «disco», «lista») o nada; [luego]: para
     * después de la que suena; [como]: «azar», «bucle» o como esté.
     */
    class Pide(val nombre: String, val tipo: String, val luego: Boolean, val como: String = "")
    private const val PONV = "(?:$PON|ponga|echame|(?:vuelve|vuelveme) a poner(?:me)?|repite|repiteme|reproduce|reproduceme|reproducir|toca|tocame|tocar|coloca|colocame|escuchar|oir|suene|(?:quiero|quisiera|me gustaria|me apetece|tengo ganas de) (?:oir|escuchar)|dale a|play)"
    private const val DESPUES_DE = "(?:despues|luego|a continuacion|de siguiente)(?: de (?:esta|esa)(?: cancion)?)?"; private const val AL_ACABAR = "(?:cuando (?:acabe|termine)|al (?:acabar|terminar))(?: (?:esta|la)(?: cancion)?)?"
    private val LUEGO = listOf("(?:$DESPUES_DE|$AL_ACABAR)(?: $PONV)? (.+)", "$PONV $DESPUES_DE (.+)", "$PONV (.+) (?:$DESPUES_DE|$AL_ACABAR|(?:en|a) la cola)", "(?:anade|anademe|anadir|agrega|agregar|agregame|mete|meteme|suma) (.+) (?:a|en|al final de)(?: la)? cola", "encola(?:me)? (.+)").map { Regex("^$it$") }
    private val AHORA = Regex("^$PONV(?: $OTRA_VEZ| ahora)? (.+)$"); private val AL_FINAL = Regex(" (?:ya|ahora(?: mismo)?|$OTRA_VEZ|enter[oa]|complet[oa])$")
    private val COMO = listOf("azar" to Regex(" (?:en (?:modo )?$AZAR|al azar|(?:bien )?(?:mezclad|barajad|desordenad)[oa]s?)$"), "bucle" to Regex(" (?:en (?:modo )?$BUCLE|$SIN_PARAR)$"))
    private val ES_CANCION = Regex("^(?:(?:la|una|el|un|esa|ese) )?(?:cancion|tema|rola|temazo)(?: que se (?:llama|titula)| llamad[ao]| titulad[ao])? (?!de )(.+)$"); private val ES_DISCO = Regex("^(?:(?:el|un|su|ese) )?(?:disco|album|cd)(?: que se llama| llamado| de)? (.+)$"); private val ES_LISTA = Regex("^(?:(?:la|mi|una|esa) )?(?:lista(?: de reproduccion)?|playlist)(?: que se llama| llamada)? (.+)$")
    private val ES_ARTISTA = Regex("^(?:(?:algo|un poco|cosas|canciones|temas|musica|rolas|exitos|lo (?:mejor|ultimo|nuevo|mas nuevo)|(?:una|alguna|otra|un|algun|otro|la ultima|la nueva|el ultimo|el nuevo)(?: cancion| tema| disco| album)?|unas(?: cuantas)?(?: canciones)?|unos(?: cuantos)?(?: temas)?|mas(?: cosas| canciones)?|todo(?: lo)?|todas las(?: canciones)?|las(?: canciones)?|los(?: temas)?) (?:de|del)|a|al) (.+)$")
    /** «Las canciones Gasolina y Levels». */
    private val LAS_DOS = Regex("^l[ao]s (?:canciones|temas) (?!de |del |que |mas )(.+ y .+)$")
    private val LA_DE = Regex("^(?:la|esa|el|ese)(?: cancion| tema)? de (.+)$")
    /** null: no pide que suene nada. */
    fun pide(q: String): Pide? {
        val x = pela(q, CORTESIA); var luego = true
        val m = LUEGO.firstNotNullOfOrNull { it.find(x) } ?: AHORA.find(x)?.also { luego = false } ?: return null
        var n = m.groupValues[1]; var tipo = ""; var como = ""
        for ((k, re) in COMO) re.find(n)?.let { if (it.range.first > 0) { n = n.substring(0, it.range.first); como = k } }
        // (un título puede empezar como una petición: «Algo de mí», «A Dios le pido»; [halla] lo mira primero entero)
        ES_CANCION.find(n)?.let { n = it.groupValues[1]; tipo = "cancion" } ?: ES_DISCO.find(n)?.let { n = it.groupValues[1]; tipo = "disco" } ?: ES_LISTA.find(n)?.let { n = it.groupValues[1]; tipo = "lista" } ?: run { while (true) { val a = ES_ARTISTA.find(n) ?: break; n = a.groupValues[1]; tipo = "artista" } }
        if (tipo.isEmpty()) (LA_DE.find(n) ?: LAS_DOS.find(n))?.let { n = it.groupValues[1] }
        return Pide(n, tipo, luego, como)
    }
    /** Ese nombre tal como se escribió («Don't Stop Me Now»), para enseñarlo y para buscarlo. */
    fun comoLoDijo(raw: String, nombre: String): String {
        val p = raw.trim().split(HUECOS)
        for (i in p.indices) for (j in p.size downTo i + 1) { val s = p.subList(i, j).joinToString(" "); if (llano(s) == nombre) return s.trim { !it.isLetterOrDigit() } }
        return nombre
    }

    // ================================================================ … y qué es, de lo que tienes
    /** Lo que tienes: canciones, y tus artistas, discos y listas (cada uno, con las suyas). */
    class Catalogo(canciones: List<Buscada>, val artistas: List<Monton>, val discos: List<Monton>, listas: List<Monton>) {
        internal val canciones = canciones.sortedByDescending { it.peso }.map { Una(it) }; val listas = listas.filter { it.ids.isNotEmpty() }
    }
    /** Una canción con los nombres por los que se la conoce: sin «(feat. …)» ni «Remastered», y sin su artista si va delante («Zoé - Luna»). */
    internal class Una(val b: Buscada) {
        val nombres: List<String>; val quien: String
        init {
            val t = b.titulo; val p = t.split(" - ", limit = 2); val l = LinkedHashSet<String>(); l.add(Hallar.llana(Rebusca.limpia(t))); l.add(Hallar.llana(t))
            if (p.size == 2) { l.add(Hallar.llana(Rebusca.limpia(p[1]))) }; l.remove(""); nombres = l.toList()
            quien = Hallar.llana(b.artista) + if (p.size == 2) " " + Hallar.llana(p[0]) else ""
        }
    }
    /** Lo encontrado: [tipo] «cancion», «artista», «disco» o «lista» (y [m], ese montón); vacío si no hay nada con ese nombre ([nombre], lo que se buscaba). */
    class Hallado(val tipo: String, val ids: List<String>, val nombre: String, val quien: String = "", val m: Monton? = null)
    private fun una(u: Una) = Hallado("cancion", listOf(u.b.id), u.b.titulo, u.b.artista)
    private fun de(tipo: String, m: Monton) = Hallado(tipo, m.ids, m.nombre, if (tipo == "disco") m.sub else "", m)

    private val ARTICULO = Regex("^(?:el|la|los|las|un|una|the|a) ")
    private fun sinArt(s: String): String = ARTICULO.replace(s, "").ifEmpty { s }
    private fun igual(a: String, b: String) = a == b || a.length > 2 && sinArt(a) == sinArt(b)
    /** ¿Está [x], palabra por palabra, dentro de [n]? 2, al principio; 1, más adentro; 0, no. */
    private fun dentro(n: String, x: String): Int = if (x.isEmpty()) 0 else if (sinArt(n).let { it == x || it.startsWith("$x ") } || n.startsWith("$x ")) 2 else if (" $n ".contains(" $x ")) 1 else 0
    /** Cuánto se parece lo dicho a un nombre, de 0 a 1. */
    private fun nota(n: String, x: String): Double {
        if (n.isEmpty() || x.isEmpty()) return 0.0; if (igual(n, x)) return 1.0
        var s = 0.0
        if (x.length >= 4) when (dentro(n, sinArt(x))) { 2 -> s = .8 + .18 * x.length / max(n, x); 1 -> if (' ' in x || x.length >= .3 * n.length) s = .6 + .3 * x.length / max(n, x) }
        if (n.length >= 4 && n.length >= .6 * x.length && dentro(x, sinArt(n)) > 0) s = maxOf(s, .5 + .4 * n.length / max(n, x))
        val a = suena(n); val b = suena(x); val tope = if (b.length < 4) 0 else if (b.length < 8) 1 else if (b.length < 14) 2 else 3
        val d = Hallar.lejos(a, b, tope); if (d <= tope && (d == 0 || a[0] == b[0])) s = maxOf(s, if (d == 0) .97 else .82 - .07 * d)
        return s
    }
    private fun max(a: String, b: String) = maxOf(a.length, b.length).toDouble()
    private fun suena(s: String): String = sinArt(s).split(' ').joinToString("") { Hallar.suena(it) }
    private val VACIAS = setOf("de", "del", "la", "el", "los", "las", "y", "un", "una", "por", "con")

    /** El nombre dicho tal cual: una lista, un artista, una canción (también «Rosas de La Oreja de Van Gogh») o un disco. */
    fun tal(dicho: String, c: Catalogo, tipo: String = ""): Hallado? {
        val x = Hallar.llana(dicho); if (x.isEmpty()) return null
        if (tipo == "" || tipo == "lista") c.listas.firstOrNull { igual(Hallar.llana(it.nombre), x) }?.let { return de("lista", it) }
        if (tipo == "" || tipo == "artista") c.artistas.firstOrNull { it.clave.isNotEmpty() && igual(Hallar.llana(it.nombre), x) }?.let { return de("artista", it) }
        if (tipo == "" || tipo == "cancion") { (c.canciones.firstOrNull { x in it.nombres } ?: c.canciones.firstOrNull { u -> u.nombres.any { igual(it, x) } } ?: suya(x, c, .8))?.let { return una(it) } }
        if (tipo == "" || tipo == "disco") c.discos.firstOrNull { m -> igual(Hallar.llana(Rebusca.limpia(m.nombre)), x) || partes(x).any { (t, a) -> igual(Hallar.llana(Rebusca.limpia(m.nombre)), t) && nota(Hallar.llana(m.sub), a) >= .8 } }?.let { return de("disco", it) }
        return null
    }
    /** «Rosas de La Oreja de Van Gogh»: por cada «de», lo de antes y lo de después. */
    private fun partes(x: String): List<Pair<String, String>> { val o = ArrayList<Pair<String, String>>(); for (s in listOf(" de ", " del ", " by ")) { var i = x.indexOf(s); while (i > 0) { o.add(x.substring(0, i) to x.substring(i + s.length)); i = x.indexOf(s, i + 1) } }; return o }
    /** La canción que se llama así y es de quien se dice. [min]: cuánto tiene que parecerse el artista. */
    private fun suya(x: String, c: Catalogo, min: Double): Una? {
        for ((t, a) in partes(x)) c.canciones.filter { u -> u.nombres.any { igual(it, t) } }.maxByOrNull { nota(it.quien, a) }?.let { if (it.quien.split(' ').let { q -> a.split(' ').filter { w -> w !in VACIAS }.let { l -> l.isNotEmpty() && l.all { w -> w in q } } } || nota(it.quien, a) >= min) return it }
        return null
    }

    // (lo que se pide sin nombrar nada: «algo tranquilo», «lo que más escucho», «20 canciones», «para la cena»)
    private val SIN_NOMBRE = Regex("^(?:algo|algun(?:a|as|os)?|cualquier[a-z]*|musica|canciones|temas|temazos|cosas|rolas|exitos|hits|novedades|unas? (?:canciones|cuantas|cancion|mezcla|sesion|playlist|lista|hora|cosa|cualquiera|buena)|unos (?:temas|cuantos)|un (?:poco|rato|tema|temazo|mix|par)|media hora|hora y media|" +
        "(?:\\d+|dos|tres|cuatro|cinco|seis|ocho|diez|quince|veinte|treinta|cuarenta|cincuenta) (?:canciones|temas|horas?|minutos)|lo (?:que|mas|de|mejor|ultimo|nuevo|mio|tuyo)|las? (?:que|mas|ultimas?|nuevas?|mejores|de siempre|mias|canciones|primera)|los? (?:que|mas|ultimos?|nuevos?|mejores|mios|temas|de siempre)|" +
        "mis? (?:favorit[oa]s?|canciones|musica|temas|temazos|preferid[oa]s|gustos|cosas|listas?|mas|mejores|ultimas)|tus (?:favorit[oa]s|canciones|temas)|mas|menos|todo(?: lo| el| mi)?$|todo (?:lo|el|mi)|toda (?:la|mi)|todas?(?: mis| las)|todas?$|nuevas?|favorit[oa]s|para (?:[a-z]+[aei]r(?:me|nos|se)?|el|la|los|las|mi|un|una|cuando)|por (?:la|el) (?:manana|tarde|noche|dia)|de (?:todo|noche|dia|fondo)|otras?|eso|esto|esta|esa|esas|estas|ultimas?|los (?:\\d0|ochenta|noventa|setenta|sesenta|dosmil))(?: |$)")
    /** Palabras de un ánimo que también son de cualquier título («Solo tú», «La casa por el tejado»): solas, un ánimo; con otras, un nombre. */
    private val DUDOSAS = setOf("solo", "sola", "casa", "duro", "fuerte", "paz", "gris", "grises", "verano", "viernes", "subir", "viaje", "coche", "ritmo", "animo", "amor", "playa", "noche")
    private val RELLENO = VACIAS + setOf("para", "en", "mi", "mis", "a", "al", "o", "muy", "mas", "algo", "musica", "canciones", "temas", "lo", "que", "me", "hoy", "buen", "buena", "este", "esta")
    private fun esEstilo(x: String, estilo: (String) -> Boolean): Boolean { val w = x.split(' '); return estilo(w.filter { it !in DUDOSAS }.joinToString(" ")) || estilo(x) && w.all { it in DUDOSAS || it in RELLENO } }

    /**
     * Qué es lo nombrado: primero, lo que se llame así tal cual; luego, si es un estilo o un ánimo ([estilo]) o no se ha nombrado nada, null (una
     * mezcla); y si no, lo que más se le parezca. Sin nada parecido, uno vacío: no lo tienes. [dicho]: el nombre como se escribió.
     */
    fun halla(p: Pide, dicho: String, c: Catalogo, estilo: (String) -> Boolean): Hallado? {
        val nada = Hallado("", emptyList(), dicho); var x = Hallar.llana(dicho)
        // («pon Gasolina ya», «… otra vez»: si no hay ninguna que acabe así, es la de antes de eso)
        AL_FINAL.find(p.nombre)?.takeIf { it.range.first > 0 && tal(x, c, p.tipo) == null }?.let { val n = p.nombre.substring(0, it.range.first); return halla(Pide(n, p.tipo, p.luego, p.como), comoLoDijo(dicho, n), c, estilo) }
        if (p.tipo == "lista") {
            fun lista(n: String) = c.listas.maxByOrNull { nota(Hallar.llana(it.nombre), n) }?.takeIf { nota(Hallar.llana(it.nombre), n) >= MIN }
            tal(x, c, "lista")?.let { return it }; while (true) { lista(x)?.let { return de("lista", it) }; val y = x.replaceFirst(Regex("^(?:de|del|para|la|el|mi) "), ""); if (y == x) return nada; x = y }
        }
        tal(x, c, p.tipo)?.let { return it }
        if (p.tipo != "disco" && (SIN_NOMBRE.containsMatchIn(p.nombre) || SIN_NOMBRE.containsMatchIn(x) || p.tipo != "cancion" && esEstilo(x, estilo))) return null
        var mejor: Hallado? = null; var va = MIN
        fun mira(n: Double, h: () -> Hallado) { if (n > va + 1e-6) { va = n; mejor = h() } }
        if (p.tipo == "" || p.tipo == "artista") for (m in c.artistas) if (m.clave.isNotEmpty()) mira(nota(Hallar.llana(m.nombre), x).let { if (it >= MIN) it + .01 else it }) { de("artista", m) }
        if (p.tipo == "" || p.tipo == "cancion") {
            suya(x, c, .0)?.let { mira(.9) { una(it) } }
            val w = x.split(' ').filter { it !in VACIAS }.distinct()
            for (u in c.canciones) {
                mira(u.nombres.maxOf { nota(it, x) }) { una(u) }
                // («Gasolina Daddy Yankee», «el carnaval de Celia Cruz»: palabras de su título y de quien la canta)
                if (w.size > 1) { val t = u.nombres[0].split(' '); val q = u.quien.split(' '); if (w.any { it.length > 3 && it in t } && w.any { it in q && it !in t } && w.all { it in t || it in q }) mira(.88) { una(u) } }
            }
        }
        if (p.tipo == "" || p.tipo == "disco" || p.tipo == "artista") for (m in c.discos) if (p.tipo != "" || m.ids.size > 1) mira(nota(Hallar.llana(Rebusca.limpia(m.nombre)), x).let { if (p.tipo == "artista" && it < .8) 0.0 else it - .01 }) { de("disco", m) }
        if (p.tipo == "disco" && mejor == null) c.artistas.firstOrNull { it.clave.isNotEmpty() && nota(Hallar.llana(it.nombre), x) >= .8 }?.let { a -> val suyas = a.ids.toSet(); c.discos.filter { d -> d.ids.any { it in suyas } }.maxByOrNull { it.seg }?.let { return de("disco", it) } }
        if (p.tipo == "") for (m in c.listas) mira(nota(Hallar.llana(m.nombre), x) - .01) { de("lista", m) }
        return mejor ?: nada
    }
    private const val MIN = .6

    private const val DAME = "(?:hazme|hazmela|haz|preparame|prepara|creame|crea|montame|monta|dame|damela|echame|busca|buscame|quiero|quisiera|necesito|queremos|me apetecen?|nos apetecen?|me gustaria(?: oir| escuchar)?|tengo ganas de|tienes|hay|tocas?)"
    private val ALGO = Regex("^(?:$DAME )?(?:(?:una?|otr[oa]|alguna?|unos|unas|mas|buena|un poco de|algo de) )*(?:algo(?! (?:pasa|va|suena|falla|se|no|anda|ha|esta|huele|le|me|te|ocurre) ?)|musica|canciones|temas|temazos?|exitos|mezcla|lista|playlist|sesion|seleccion|hits|novedades)(?: |$)")
    private val SITUACION = Regex("^(?:hoy |ahora )?(?:me |nos )?(?:voy|vamos|estoy|estamos|toca|hay que|es hora de|hora de|es momento de|momento de|tengo que|tenemos que|quiero|queremos|apetece|necesito|necesitamos|tengo ganas de|tenemos ganas de|tenemos|dame|danos|salgo|salimos|empiezo|empezamos|echo de menos|tienes)(?: |$)")
    private val OTRO_DIA = Regex("(?:^| )(?:ayer|anoche|anteayer|manana|cuando|no|ya|porque|aunque|si|hambre|sed|frio|calor)(?: |$)"); private val SORPRESA = Regex("^(?:sorprendeme|sorpresa|lo que (?:quieras|sea)|cualquier cosa|lo de siempre)$")
    private val SIN = Regex("^(?:(?:no quiero |sin )?nada (?:mas )?de|sin|(?:que )?no sean?|menos|quita(?:me)?(?: el| la)?) (.+)$")
    private val COMO_SI = Regex("^como (?:si (?:fuera|fuese|estuviera|estuviese|estuvieramos)|en|para|de|cuando) ")
    private val IDIOMA = Regex("(?:^| )en (ingles|espanol|castellano|frances|italiano|portugues|aleman|catalan|gallego|euskera|vasco|japones|coreano)(?: |$)")
    /** El idioma que se pide («canciones en inglés»), bien escrito; vacío, ninguno. En cuál está cada canción no se sabe. */
    fun idioma(q: String): String = when (val x = IDIOMA.find(q)?.groupValues?.get(1) ?: "") { "ingles" -> "inglés"; "espanol" -> "español"; "frances" -> "francés"; "portugues" -> "portugués"; "aleman" -> "alemán"; "catalan" -> "catalán"; "japones" -> "japonés"; else -> x }
    /**
     * Sin «pon» ni nada nombrado: ¿pide música? «Algo tranquilo», «rock y pop», «una hora de fiesta», «hazme una lista para correr», «voy a
     * cocinar». Si no lo parece («esta canción es muy larga», «ayer fui a una fiesta»), no. [estilo], como en [halla].
     */
    fun musica(q: String, estilo: (String) -> Boolean): Boolean {
        val x = pela(q, CORTESIA); val w = x.split(' '); if (x.isEmpty()) return false
        SIN.find(x)?.let { m -> val y = m.groupValues[1]; return estilo(y) && y.split(' ').all { it == "ni" || it in RELLENO || estilo(it) } }   // («sin reguetón ni trap»)
        if (ALGO.containsMatchIn(x) || SORPRESA.matches(x)) return true
        if (COMO_SI.containsMatchIn(x) && estilo(x)) return true   // («como si fuera viernes»)
        if (OTRO_DIA.containsMatchIn(x)) return false
        if (SITUACION.containsMatchIn(x)) return estilo(x)
        if (SIN_NOMBRE.containsMatchIn(x) && w[0] !in listOf("algo", "eso", "esto", "esta", "esa")) return true
        // (solo palabras de un estilo o de un ánimo: «salsa y bachata», «fiesta en casa»; con una más si es corta: «rock español»)
        val otras = w.indices.count { i -> w[i] !in RELLENO && !estilo(w[i]) && estilo((w.take(i) + w.drop(i + 1)).joinToString(" ")) }
        return estilo(x) && (otras == 0 || otras == 1 && w.size <= 3 && estilo(w[0]))
    }

    // ================================================================ una mezcla: cómo, de cuáles y sin qué
    private class Animo(p: String, val energia: Double, val brillo: Double?, val nombre: String) { val re = Regex(p) }
    /** El ánimo o el momento que se nombra (el primero de estos que se diga manda). */
    private val ANIMOS = listOf(
        Animo("d(?:o|ue)rm|\\bsueno\\b|siesta|relaj|calm|tranquil|suav|chill|lluvia|\\bleer\\b|lectura|medita|\\bpaz\\b|\\blent[oa]s?\\b|despacio|\\bbalad|\\byoga\\b|masaje|\\bspa\\b|\\bbebe\\b|\\bnana\\b|descans|desconect|\\bsofa\\b", .18, null, "Para bajar revoluciones"),
        Animo("estudi|concentr|trabaj|\\bfoco\\b|\\bprogram(?:ar|ando)|oficina|deberes|\\bexamen|centrarme|distrai", .35, null, "Para concentrarte"),
        Animo("trist|\\bllor|melanc|\\bbajon|desamor|nostalg|\\bgris(?:es)?\\b|\\b(?:estoy|siento|sentirme|encuentro|tan|muy) sol[oa]\\b|soledad|despecho|\\bruptura", .3, .35, "Para los días grises"),
        Animo("romant|enamor|en pareja|\\bmi (?:pareja|novi[oa]|mujer|marido|espos[oa])\\b|con velas|san valentin|\\bamor\\b|\\bcita\\b", .4, .6, "Para dos"),
        Animo("feli[zc]|alegr|\\banim(?!al|es?\\b)|buen (?:rollo|humor)|positiv|\\bcontent[oa]s?\\b|\\bverano|sonre|happy|\\bplaya|piscina|barbacoa|terraza|optimis", .7, .7, "Para venirse arriba"),
        Animo("fiesta|\\bbail|perre|\\bviernes\\b|discotec|\\bparty\\b|\\bfinde|de marcha\\b|botellon", .85, null, "Modo fiesta"),
        Animo("\\bgym|gimnas|entren|\\bcorrer\\b|\\bcorriendo\\b|cardio|\\bpesas\\b|\\bmotiv|deport|running|\\bbici|ejercicio|crossfit|zumba|spinning", .92, null, "Para entrenar"),
        Animo("movid|\\britmo|energ|\\bsubir|\\bcan(?:a|er[oa]s?)\\b|potent|fuerte|\\bdur[oa]s?\\b|a tope|\\brapid|acelerad", .8, null, "Con energía"),
        Animo("\\bcoche|\\bcarro\\b|conduc|\\bviaj|carretera|\\bmanejar\\b", .6, null, "Para la carretera"),
        Animo("\\bcocin|limpi|\\bcasa\\b|\\bducha|\\bfregar\\b|planchar|\\borden(?:ar|ando)\\b", .6, null, "Para casa"),
        Animo("\\bcen(?:a|as|ar|ando|amos)\\b|velada|sobremesa", .4, null, "Para la cena"), Animo("desayun|\\bdespertar|empezar el dia|madrug", .5, .6, "Para empezar el día"),
        Animo("\\bpase(?:o|ar|ando)\\b|caminar|caminata", .5, null, "Para pasear"), Animo("\\bjug(?:ar|ando)\\b|videojueg|\\bpartida\\b", .7, null, "Para jugar"))
    private val FAVORITAS = Regex("favorit|preferid|que (?:mas )?me (?:gust|encant|mol)"); private val OLVIDADAS = Regex("olvid|antigu|hace (?:mucho|tiempo|siglos|meses|anos)|\\bviej[oa]s?\\b|clasicos mios|redescubr")
    private val NUEVAS = Regex("\\bnuev[oa]s?\\b|\\b(?:no|nunca|sin|apenas) (?:la |las |lo |los )?(?:he |haya )?(?:escuch|oid|oir|conoc|conozc)|descubr|\\brecien|\\bultim[oa]s? que|sin estrenar")
    /** Lo que se quita: «sin…», «nada de…», «que no sea…», «menos…», «no me pongas…», justo delante de lo nombrado. */
    private val NIEGA = Regex("(?:^| )(?:sin|nada|menos|excepto|salvo|quitando|quita|quitame|aparte|fuera|no|ni|tampoco|odio|en vez|en lugar)(?: (?:del?|el|la|los|las|mas|muy|tan|tant[oa]s?|demasiad[oa]s?|much[oa]s?|nada|algo|a|al|me|nos|que|en plan|estilo|rollo|sean?|suenen?|tengan?|haya|lleven?|pongas|metas|quiero|queremos|oir|escuchar|gustan?|apetecen?|musica|canciones|temas|cosas|para))* $")
    /** … salvo que sea otra forma de pedirlo («no quiero más que rock», «¿no hay nada de rock?»). */
    private val NO_NIEGA = Regex("(?: (?:mas|otra cosa) que| (?:hay|tienes|tengo|tenemos) (?:algo|nada) del?| mas o menos)(?: (?:el|la|los|las))? $")
    private val SIGUE_NEGANDO = Regex("(?:y|e|o|u|ni)?(?: ?(?:del?|el|la|los|las|a|tampoco))*")
    private fun niega(antes: String): Boolean = NIEGA.containsMatchIn(antes) && !NO_NIEGA.containsMatchIn(antes)

    /**
     * Cómo se pide una mezcla: con qué [energia] y [brillo] (de 0 a 1; null, da igual) y su [nombre]; y si solo de tus favoritas, de las que casi no
     * has oído o de las que tenías olvidadas. De un ánimo que no se quiere («que no sea triste»), lo contrario, sin nombre.
     */
    class Peticion(val energia: Double?, val brillo: Double?, val nombre: String, val favoritas: Boolean, val nuevas: Boolean, val olvidadas: Boolean)
    /** [q], como la deja [Hallar.llana]. */
    fun peticion(q: String): Peticion {
        val x = " $q "; var si: Animo? = null; var no: Animo? = null; val viejas = OLVIDADAS.containsMatchIn(x)
        for (a in ANIMOS) { val m = a.re.findAll(x).toList(); if (m.isEmpty()) continue; if (m.none { niega(x.substring(0, it.range.first)) }) { si = a; break } else if (no == null) no = a }
        val n = if (si == null) no else null
        return Peticion(si?.energia ?: n?.let { (1 - it.energia).coerceIn(.3, .7) }, if (si != null) si.brillo else n?.brillo?.let { 1 - it }, si?.nombre ?: "", FAVORITAS.containsMatchIn(x), !viejas && NUEVAS.containsMatchIn(x), viejas)
    }
    private val COMUNES = "cancion hora horas media noche noches dia dias tarde tardes manana todo todos todas nada hoy ayer lunes martes miercoles jueves viernes sabado domingo mejor nuevo nueva viejo vieja rato minutos solo sola siempre gente ahora luego sol luz mar cielo".split(' ').toSet()
    /** Una palabra de todos los días, aunque sea también el nombre de un artista («Noche», «Calma»): sola en mitad de una frase, no es de quien se habla. */
    fun corriente(nombre: String): Boolean = ' ' !in nombre && (nombre in RELLENO || nombre in DUDOSAS || nombre in COMUNES || esAnimo(nombre))
    /** Si nombra un ánimo o un momento de los que saben hacer las mezclas. */
    fun esAnimo(q: String): Boolean { val x = " $q "; return ANIMOS.any { it.re.containsMatchIn(x) } }

    /** Algo nombrado en una frase (un artista, un género): dónde empieza y dónde acaba. */
    class Mencion(val que: String, val de: Int, val a: Int)
    /** De lo nombrado en [q], lo que se quiere y lo que no («rock pero sin pop ni trap»). Un nombre dentro de otro más largo no cuenta. */
    fun quiere(q: String, m: List<Mencion>): Pair<List<String>, List<String>> {
        val si = LinkedHashSet<String>(); val no = LinkedHashSet<String>(); var fin = -1
        for (x in m.filter { x -> m.none { it !== x && it.de <= x.de && it.a >= x.a && it.a - it.de > x.a - x.de } }.sortedBy { it.de }) {
            val sigue = fin in 0..x.de && SIGUE_NEGANDO.matches(q.substring(fin, x.de).trim())
            if (sigue || niega(q.substring(0, x.de).trimEnd() + " ")) { no.add(x.que); fin = x.a } else { si.add(x.que); fin = -1 }
        }
        return si.toList() to no.filter { it !in si }
    }

    private val JUNTA = Regex("\\s*,\\s*(?:y\\s+)?(?:luego\\s+|despu[eé]s\\s+)?|\\s+y\\s+(?:luego\\s+|despu[eé]s\\s+)?|\\s+(?:luego|despu[eé]s)\\s+", RegexOption.IGNORE_CASE)
    /** «Gasolina y luego Levels», «Karol G y Bad Bunny»: cada una, si todas son tuyas, con ese nombre y de la misma clase. Si ha dicho que son artistas («pon a…»), basta con que tengas alguno: los demás van sin [Hallado.tipo]. Vacío: es una sola cosa. */
    fun varias(dicho: String, c: Catalogo, tipo: String = ""): List<Hallado> {
        if (tipo == "disco" || tipo == "lista") return emptyList()
        val p = dicho.split(JUNTA).map { A_QUIEN.replace(it, "").trim() }.filter { it.isNotEmpty() }; if (p.size < 2 || tal(dicho, c, tipo) != null) return emptyList()
        for (t in if (tipo.isEmpty()) listOf("cancion", "artista") else listOf(tipo)) {
            val l = p.map { tal(it, c, t) }; if (l.all { it != null } || tipo == "artista" && l.any { it != null }) return l.mapIndexed { i, h -> h ?: Hallado("", emptyList(), p[i]) }
        }
        return emptyList()
    }
    private val A_QUIEN = Regex("^\\s*(?:a|al|de|del)\\s+", RegexOption.IGNORE_CASE)

    // ---------------------------------------------------------------- parecidas a una
    /** A qué se tienen que parecer ([a]; vacío, a la que suena). [mezcla]: una mezcla que empiece por ella. */
    class Parecido(val a: String, val mezcla: Boolean)
    private const val COSAS = "(?:algo|canciones|cancion|musica|temas?|cosas|mezclas?|lista|sesion)"; private const val UNAS = "(?:una?|unas|unos|otr[oa]s?|mas|algun[oa]?s?)"
    private const val A_ESTA = "(?:(?:de )?est[aeo]s?|(?:de )?es[aeo]s?|la que (?:suena|esta sonando)|lo que (?:suena|esta sonando))(?: cancion(?:es)?| temas?| musica)?"
    private const val COMO_A = "(?:muy |bien |asi )?(?:(?:que )?(?:se parezcan?|suenen?) (?:mucho )?a|(?:(?:que )?(?:suenen?|sean?) )?(?:parecid[oa]s? a|similar(?:es)? a|como|al estilo de|del (?:estilo|rollo|palo|tipo) de|en la (?:onda|linea) de|con el (?:estilo|rollo) de|tipo))"
    private val COMO_X = Regex("^(?:(?:$PONV|$DAME) )?(?:(?:$UNAS )*$COSAS|$UNAS) $COMO_A(?: (?:la|las|lo|los|el) del?)?(?: la cancion| el tema)? (.+)$")
    private val COMO_ESTA = Regex("^(?:(?:$PONV|$DAME) )?(?:(?:(?:$UNAS )*$COSAS|$UNAS) $COMO_A $A_ESTA|(?:(?:$UNAS )*$COSAS|mas) (?:(?:de )?(?:est[ea]|es[ea]) (?:mismo )?(?:estilo|rollo|tipo|palo|genero)|del mismo (?:estilo|rollo|tipo|palo|genero)|asi)|$COSAS parecid[oa]s?|mas de (?:esto|lo mismo))$")
    private val DESDE = Regex("^$HAZ(?:una |la |otra )?(?:mezcla|mezclame|sesion)(?: (?:de|con|a partir de|desde|que empiece (?:por|con)|empezando (?:por|con)))?(?: la cancion| el tema)? (.+)$")
    /** «Canciones como Gasolina», «algo parecido a esto», «una mezcla con Gasolina». null: no lo pide. */
    fun parecido(q: String): Parecido? {
        val x = pela(q, CORTESIA); if (COMO_ESTA.matches(x)) return Parecido("", false)
        COMO_X.find(x)?.let { return Parecido(it.groupValues[1], false) }
        return DESDE.find(x)?.let { Parecido(it.groupValues[1], true) }
    }

    // ---------------------------------------------------------------- juntar canciones
    /** Lo que se quiere hacer con unas canciones ([modo]: «remix», «mashup» o «mezcla»), cuáles se nombran (vacío: ninguna, o solo la que suena) y, si se ha dicho antes, [como] («un remix techno de…»). */
    class Junta(val modo: String, val nombres: String, val como: String = "")
    private const val HAZ = "(?:(?:$DAME|hacer|hacerme|hazle|hacerle|haznos|quiero hacer|quiero que hagas) )?"
    private val REMIX_DE = Regex("^$HAZ(?:un |una |otro |otra |el |la )?(remix|remezcla|mashup)(?: (?:de|con|a|entre) (.+))?$"); private val REMIX_ASI = Regex("^$HAZ(?:un |una |otro |otra )?(remix|remezcla|mashup) ((?!(?:de|con|a|entre|y|o) )[a-z0-9]+(?: [a-z0-9]+){0,2}?) (?:de|con) (.+)$")
    private val MEZCLA_DE = Regex("^$HAZ(?:una |la )?(?:mezcla|mezclame|mezclar|une|uneme|unir|juntame|combina)(?: de dj)?(?: de| con| entre)? (.+ (?:con|y|e) .+)$")
    private val LA_CANCION = Regex("^(?:la|las|el|los) (?:cancion|canciones|tema|temas)(?: de)? (?=.)"); private val LA_QUE_SUENA = Regex("^(?:(?:esta|esa|este|ese|la)(?: cancion| tema)?(?: que (?:suena|esta sonando|tengo puesta))?|esto)$")
    /** «Haz un remix de Gasolina», «un mashup de X y Y», «mezcla X con Y». */
    fun junta(q: String): Junta? {
        val x = pela(q, CORTESIA)
        REMIX_DE.find(x)?.let { m -> val n = LA_CANCION.replace(m.groupValues[2], ""); return Junta(if (m.groupValues[1] == "mashup") "mashup" else "remix", if (LA_QUE_SUENA.matches(n)) "" else n) }
        REMIX_ASI.find(x)?.let { m -> return Junta(if (m.groupValues[1] == "mashup") "mashup" else "remix", LA_CANCION.replace(m.groupValues[3], ""), m.groupValues[2]) }
        return MEZCLA_DE.find(x)?.let { Junta("mezcla", LA_CANCION.replace(it.groupValues[1], "")) }
    }
    private val CON = Regex("\\s+con\\s+", RegexOption.IGNORE_CASE)
    /** Lo que se nombra para juntarlo: las que tienes ([las], en ese orden; de un artista, él), los nombres que no ([faltan]) y lo que no es ningún nombre, sino cómo se quiere ([como]: «más ritmo», «otra»). */
    class Juntas(val las: List<Hallado>, val faltan: List<String> = emptyList(), val como: List<String> = emptyList())
    private val MANERA = Regex("^(?:(?:mas|menos|much[oa]s?|un poco|poc[oa]s?|algo|algun[oa]?s?|cualquier|cualquiera|un toque|toques|sin|buen[oa]?s?|un buen|una buena|otr[oa]s?|(?:la|las|el|los|lo|una|unas|uno|unos|un tema|una cancion) que|canciones|temas|musica|varias|dos|tres|cuatro|cinco)(?: .*)?|(?:el |la |los |las |un |una |unos |unas |tu |mi )?(?:voz|voces|bajos?|bombos?|eco|ecos|efectos?|drops?|entradas?|intro|final|subidas?|cortes?|estribillos?|melodias?|bateria|banda|percusion|sintes?|fuerza|marcha|ganas|estilo|rollo)(?: .*)?)$")
    private val ASI = Regex("\\s(?=(?:en|estilo|al|a lo|versi[oó]n|tipo|m[aá]s|muy|que|sin|para) \\S)", RegexOption.IGNORE_CASE)
    private val SU_VOZ = Regex("^(?:la )?(?:voz|letra) (?:del? )?(?=.)", RegexOption.IGNORE_CASE); private val SU_MUSICA = Regex("^(?:la |el )?(?:m[uú]sica|base|instrumental|ritmo|melod[ií]a) (?:del? )?(?=.)", RegexOption.IGNORE_CASE)
    /** Las canciones que se nombran para juntarlas («Gasolina con Levels», «esta y Rosas»); si solo se tiene alguna, también cuáles faltan. De ninguna, vacío. [esta]: la que suena. [estilo], como en [halla]. */
    fun canciones(dicho: String, c: Catalogo, esta: Hallado?, estilo: (String) -> Boolean = { false }): Juntas {
        fun tal1(x: String): Hallado? = if (LA_QUE_SUENA.matches(Hallar.llana(x))) esta else tal(x, c, "cancion") ?: tal(x, c, "artista")
        fun casi(x: String): Hallado? = tal1(x) ?: Hallar.llana(x).let { n -> if (n.isEmpty() || esEstilo(n, estilo)) null else halla(Pide(n, "cancion", false), x, c, estilo)?.takeIf { it.ids.isNotEmpty() } }
        tal(dicho, c, "cancion")?.let { return Juntas(listOf(it)) }
        // (el nombre de una canción también puede llevar «y» o «con»: primero, como cuadren todas tal cual)
        val con = dicho.split(CON); val y = dicho.split(JUNTA); val las = con.flatMap { it.split(JUNTA) }
        for (p in listOf(con, y, las)) if (p.size > 1) { val l = p.map { tal1(it) }; if (l.all { it != null }) return Juntas(l.filterNotNull()) }
        // («Gasolina en techno», «Levels más larga»: ella, y cómo se quiere)
        fun asi(x: String): Pair<Hallado, String>? { if (!MANERA.matches(Hallar.llana(x))) for (m in ASI.findAll(x).toList().asReversed()) if (m.range.first > 0) tal1(x.substring(0, m.range.first))?.let { return it to x.substring(m.range.first).trim() }; return null }
        val asi = las.map { asi(it) }; if (asi.any { it != null } && las.indices.all { asi[it] != null || tal1(las[it]) != null }) return Juntas(las.indices.map { asi[it]?.first ?: tal1(las[it])!! }, como = asi.mapNotNull { it?.second })
        if (las.size == 1) return Juntas(listOfNotNull(casi(dicho)))
        // («la voz de Gasolina con la música de Levels»: la de la voz, primero)
        val suya = las.map { x -> val v = SU_VOZ.replace(x, ""); val m = SU_MUSICA.replace(x, ""); if (v != x) v to 0 else if (m != x) m to 1 else x to 0 }
        suya.map { casi(it.first) }.let { l -> if (suya.any { it.second == 1 } && l.all { it != null }) return Juntas(suya.indices.sortedBy { suya[it].second }.map { l[it]!! }) }
        val l = las.map { casi(it) }; if (l.all { it == null }) return Juntas(emptyList())
        val no = las.indices.filter { l[it] == null }.map { las[it].trim() }.partition { x -> val n = Hallar.llana(x); MANERA.matches(n) || LA_QUE_SUENA.matches(n) || esEstilo(n, estilo) || esAnimo(n) }
        return Juntas(l.filterNotNull(), no.second, no.first)
    }
}
