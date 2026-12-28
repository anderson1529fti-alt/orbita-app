// 9.0 · Prueba en el ordenador de lo que Nova entiende sin su cerebro descargado (Entiende.kt): las órdenes de todos los días dichas de muchas
// maneras, lo que NO es una orden, y qué es lo nombrado en «pon X» entre lo que tienes. Uso: pruebas/ordenes/ordenes.sh
import java.text.Normalizer
import kotlin.system.exitProcess
import Entiende.Que
var fallos = 0; var van = 0
fun mira(que: String, ok: Boolean, dato: Any? = "") { van++; if (!ok) fallos++; println((if (ok) "BIEN  " else "MAL   ") + que + (if (ok) "" else "  → $dato")) }
fun <T> es(que: String, sale: T, esperado: T) = mira(que, sale == esperado, "$sale (tenía que ser $esperado)")

/** Como llega a las órdenes: sin mayúsculas, acentos ni signos (lo de Biblio.norm). */
fun norm(s: String) = Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(Regex("[\\u0300-\\u036f]"), "").replace(Regex("[^a-z0-9 ]"), " ").replace(Regex("\\s+"), " ").trim()
private fun dicho(d: Entiende.Dicho?) = if (d == null) "nada" else "${d.que}" + (if (d.n != 0) " ${d.n}" else "") + (if (d.texto.isNotEmpty()) " «${d.texto}»" else "")
/** Cada frase tiene que ser esa orden. */
private fun son(que: Que, frases: String, n: Int = 0, texto: String = "") { for (f in frases.trim().lines().map { it.trim() }.filter { it.isNotEmpty() }) es(f, dicho(Entiende.lee(norm(f))), dicho(Entiende.Dicho(que, n, texto))) }
/** … y estas no son una orden de estas: van a otro sitio (una mezcla, la memoria, la charla). */
fun no(frases: String) { for (f in frases.trim().lines().map { it.trim() }.filter { it.isNotEmpty() }) es("no es una orden: $f", dicho(Entiende.lee(norm(f))), "nada") }

fun suena() {
    son(Que.PAUSA, """pausa
        pausa la música
        páusala
        pon pausa
        ponle pausa
        ponla en pausa
        pon la música en pausa
        dale a pausa
        dale pausa
        dale al pausa
        para
        para la música
        para la canción
        para esta canción
        párala
        páralo
        para ya
        para un momento
        para un momento, por favor
        puedes parar la música
        ¿puedes pausar la música?
        quiero que pares la música
        quiero que pares
        detén la música
        detenla
        detente
        quita la música
        quita el sonido
        quita el sonido un momento
        corta la música
        apaga la música
        apágala
        apágate
        apaga
        silencio
        silencia la música
        silencio, por favor
        cállate
        calla
        calla un momento
        stop
        espera un momento
        espera un segundo
        deja de sonar
        que pare la música
        Oye Nova, para la música
        haz una pausa
        nova, pausa""")
    son(Que.SIGUE, """sigue
        sigue con la música
        sigue sonando
        continúa
        continúa con la música
        continúa la canción
        continúa por donde iba
        reanuda
        reanuda la música
        reanúdala
        play
        dale play
        dale al play
        dale a play
        ponle play
        dale
        reproduce
        reproduce la música
        quita la pausa
        quítale la pausa
        ya puedes seguir
        puedes seguir
        que siga la música
        que siga sonando
        vuelve a poner la música
        pon otra vez la música
        arranca""")
    son(Que.MUSICA, """pon música
        pon la música
        ponme música
        ponme la música
        pon algo de música
        pon un poco de música
        quiero escuchar música
        quiero oír música
        quiero música
        enciende la música
        ¿me pones música?
        ¿puedes poner música?
        pon mi música""")
}
fun cambia() {
    son(Que.SIGUIENTE, """siguiente
        la siguiente
        siguiente canción
        la siguiente canción
        canción siguiente
        siguiente tema
        la próxima
        la próxima canción
        próxima canción
        pon la siguiente
        pon la siguiente canción
        pon la próxima canción
        ponme la siguiente canción
        pasa a la siguiente
        pasa a la siguiente canción
        pasa al siguiente tema
        pasa a la próxima
        cambia a la siguiente
        ve a la siguiente canción
        dale a la siguiente
        salta a la siguiente
        quiero la siguiente
        siguiente, por favor
        pasa
        pásala
        pasa esta
        pasa esta canción
        pasa de esta
        pasa de canción
        pasa la canción
        salta
        sáltala
        sáltate esta
        sáltate esta canción
        salta esta
        salta esta canción
        salta la canción
        sáltatela
        cambia
        cámbiala
        cambia de canción
        cambia la canción
        cambia esta canción
        cambia de tema
        cambia de música
        cambia la música
        cámbiame la canción
        ¿puedes cambiar de canción?
        ¿puedes pasar la canción?
        puedes saltar esta canción
        quiero cambiar de canción
        quita esta
        quita esta canción
        quítala
        quítame esta canción
        adelanta la canción
        adelántala
        otra
        otra canción
        otra cosa
        pon otra
        pon otra canción
        pon otra cosa
        ponme otra canción
        quiero otra canción
        quiero escuchar otra canción
        otro tema
        next
        esta no
        esta canción no
        nova, siguiente
        venga, otra""")
    son(Que.NO_GUSTA, """no me gusta
        no me gusta esta
        no me gusta esta canción
        no me gusta nada
        no me gusta nada esta canción
        esta no me gusta
        esta canción no me gusta
        esta no me gusta nada
        no me mola esta
        no me convence
        no me apetece esta""")
    son(Que.ANTERIOR, """anterior
        la anterior
        canción anterior
        la canción anterior
        pon la anterior
        pon la canción anterior
        ponme la anterior
        vuelve a la anterior
        vuelve a la canción anterior
        vuelve a poner la anterior
        regresa a la anterior
        regresa a la canción anterior
        ve a la anterior
        la de antes
        pon la de antes
        pon la canción de antes
        ponme la que sonaba antes
        la que sonaba antes
        vuelve a la de antes
        atrás
        vuelve atrás
        una atrás
        retrocede una canción
        repite la anterior
        quiero escuchar la anterior
        la canción que sonaba antes""")
    son(Que.PRINCIPIO, """otra vez
        otra vez esta
        esta otra vez
        ponla otra vez
        ponla de nuevo
        pon esta otra vez
        pon la canción otra vez
        pon esta canción otra vez
        pon otra vez esta canción
        ponme esta canción de nuevo
        repite
        repítela
        repite la canción
        repite esta canción
        repite esta
        repítela otra vez
        vuelve a empezar
        vuelve a empezarla
        vuelve al principio
        vuelve al principio de la canción
        vuelve a ponerla
        vuelve a poner esta canción
        vuelve a poner la canción
        desde el principio
        ponla desde el principio
        pon la canción desde el principio
        pon esta desde el principio
        empieza de nuevo
        empieza otra vez
        empieza la canción de nuevo
        empieza desde el principio
        reinicia la canción
        quiero escucharla otra vez
        quiero oír esta canción otra vez
        ¿puedes repetir la canción?
        quiero que la repitas
        una vez más""")
    son(Que.EN_BUCLE, """ponla en bucle
        pon esta canción en bucle
        pon la canción en bucle
        pon esta en bucle
        ponla en repetición
        repite esta canción todo el rato
        repite esta todo el rato
        repítela todo el rato
        repítela sin parar
        repite la canción sin parar
        repite esta canción en bucle
        en bucle
        activa el bucle
        activa la repetición
        activa repetir
        que se repita
        que se repita esta canción
        déjala en bucle
        modo bucle
        pon la canción en modo repetición
        repite siempre esta canción
        repetir una canción""")
    son(Que.TODO_EN_BUCLE, """repite la lista
        repite toda la lista
        repite la cola
        repite todo
        pon la lista en bucle
        repite la lista entera
        repetir todo""")
    son(Que.SIN_BUCLE, """quita el bucle
        quita la repetición
        quita el repetir
        desactiva el bucle
        desactiva la repetición
        deja de repetir
        deja de repetir esta canción
        deja de repetirla
        no repitas
        sin repetir
        no la repitas más
        no repitas más esta canción""")
    son(Que.AL_AZAR, """modo aleatorio
        aleatorio
        activa el aleatorio
        activa el modo aleatorio
        pon el aleatorio
        pon el modo aleatorio
        pon las canciones en aleatorio
        pon la cola en aleatorio
        ponlas en aleatorio
        ponlo en aleatorio
        pon aleatorio
        en aleatorio
        reproducción aleatoria
        pon la música en aleatorio
        pon la lista en aleatorio
        al azar
        ponlas al azar
        baraja la cola
        baraja las canciones
        desordena la lista
        activa el shuffle""")
    son(Que.SIN_AZAR, """quita el aleatorio
        quita el modo aleatorio
        desactiva el aleatorio
        apaga el aleatorio
        sin aleatorio
        ponlas en orden
        en orden
        quita el shuffle
        no quiero aleatorio""")
}
fun volumen() {
    son(Que.SUBE, """sube el volumen
        sube volumen
        sube la música
        sube
        súbele
        súbelo
        súbele el volumen
        súbele a la música
        súbele al volumen
        súbele un poco
        súbelo un poco
        sube un poco
        sube un poco el volumen
        sube un poco la música
        sube el volumen un poco
        sube más
        súbele más
        sube mucho el volumen
        más volumen
        más alto
        un poco más alto
        ponlo más alto
        ponla más alta
        pon la música más alta
        pon la música más alto
        más fuerte
        ponlo más fuerte
        un poco más fuerte el volumen
        pon más volumen
        dale más volumen
        ponle más volumen
        aumenta el volumen
        ¿puedes subir el volumen?
        ¿puedes subir un poco el volumen?
        quiero que subas el volumen
        no se oye
        no se oye nada
        no se escucha
        no oigo nada
        no oigo la música
        está muy bajo
        está muy bajito
        se oye muy bajo""")
    son(Que.BAJA, """baja el volumen
        baja volumen
        baja la música
        baja
        bájale
        bájalo
        bájale a la música
        bájale el volumen
        bájale un poco
        bájalo un poco
        baja un poco
        baja un poco la música
        baja un poco el volumen
        baja más
        más bajo
        más bajito
        más flojo
        un poco más bajo
        ponlo más bajo
        ponla más baja
        pon la música más baja
        menos volumen
        ponle menos volumen
        reduce el volumen
        ¿puedes bajar la música?
        ¿puedes bajar el volumen un poco?
        está muy alto
        está muy alta
        la música está muy alta
        está demasiado alto
        está muy fuerte
        se oye demasiado fuerte
        qué alto está""")
    son(Que.VOLUMEN, """volumen al 50
        volumen 50
        pon el volumen al 50
        sube el volumen al 50
        baja el volumen al 50 %
        baja el volumen al 50 por ciento
        ponlo al 50
        súbelo al 50
        volumen al cincuenta
        pon el volumen al cincuenta por ciento
        volumen a la mitad
        pon el volumen a la mitad
        baja el volumen hasta el 50""", 50)
    son(Que.VOLUMEN, """volumen al máximo
        sube el volumen al máximo
        pon el volumen a tope
        volumen a tope
        ponlo a tope
        súbelo a tope
        súbelo al máximo
        a todo volumen
        pon la música a todo volumen
        volumen al 100
        volumen al cien
        volumen al 250""", 100)
    son(Que.VOLUMEN, "volumen al mínimo\nbaja el volumen al mínimo\npon el volumen al mínimo\nbájalo al mínimo", 10)
    son(Que.VOLUMEN, "volumen al 35\npon el volumen al treinta y cinco", 35)
}
fun gustos() {
    son(Que.GUSTA, """me gusta
        me gusta mucho
        me gusta esta
        me gusta esta canción
        me gusta mucho esta canción
        me gusta la canción
        me encanta
        me encanta esta
        me encanta esta canción
        me encanta este tema
        esta me gusta
        esta me encanta
        esta canción me gusta
        esta canción me encanta
        esta canción me gusta mucho
        me flipa esta canción
        amo esta canción
        adoro esta canción
        guárdala
        guárdala en favoritas
        guárdala en favoritos
        guárdala en mis favoritas
        guarda esta canción
        guarda esta canción en favoritas
        añádela a favoritos
        añádela a favoritas
        añádela a mis favoritos
        añade esta canción a favoritos
        añade esta canción a mis favoritas
        agrégala a favoritos
        agrega esta canción a favoritos
        ponla en favoritas
        ponla en favoritos
        ponla en mis favoritas
        méteme esta en favoritas
        mete esta canción en favoritos
        márcala como favorita
        marca esta canción como favorita
        a favoritas
        favorita
        dale me gusta
        dale like
        dale a me gusta
        dale un corazón
        like
        temazo
        qué temazo""")
    son(Que.YA_NO_GUSTA, """ya no me gusta
        ya no me gusta esta canción
        esta ya no me gusta
        quítala de favoritos
        quítala de favoritas
        quítala de mis favoritas
        quita esta canción de favoritos
        quita esta canción de mis favoritas
        sácala de favoritos
        borra esta canción de favoritos
        elimínala de favoritas
        quítale el me gusta
        quita el me gusta""")
    son(Que.NUNCA, """no me la pongas más
        no la pongas más
        no me pongas más esta canción
        no pongas más esta canción
        no vuelvas a poner esta canción
        no me vuelvas a poner esta
        no la vuelvas a poner
        no quiero oírla más
        no quiero volver a oírla
        no quiero volver a escuchar esta canción
        no quiero escuchar más esta canción
        no quiero oír más esta canción
        no quiero escuchar esta canción nunca más
        no quiero volver a oír esta canción
        nunca más pongas esta canción
        no pongas nunca más esta canción
        odio esta canción
        odio esta
        no soporto esta canción
        no aguanto esta canción
        quítala para siempre
        quita esta para siempre
        quita esta canción para siempre
        esta nunca más
        que no vuelva a sonar esta
        que no vuelva a sonar esta canción""")
}
/** Dichas como se habla en la calle, a los dos lados del océano. */
fun deCalle() {
    son(Que.SIGUIENTE, """quita eso
        quítame eso
        cambia eso
        pasa esto
        pásame la canción
        esa no
        esa canción no
        no quiero esta
        la que sigue
        pon la que sigue
        ponme la que viene
        dale siguiente
        dale a siguiente
        ponme otra cosa, por favor
        otra, por favor
        sáltate esto""")
    son(Que.ANTERIOR, """pon la que estaba
        pon la canción que estaba sonando antes
        la que estaba sonando antes
        échala para atrás
        regresa la canción
        regrésala
        devuélvela
        devuélvete""")
    son(Que.PAUSA, """para eso
        para todo
        apaga eso
        apaga todo
        apaga Órbita
        dale stop
        ponle pausa a la música
        pausa esto
        para de sonar
        cierra la música
        prende la pausa""")
    son(Que.SIGUE, """ponla
        sigue tocando
        sigue reproduciendo
        dale a reproducir
        dale a la música
        que siga""")
    son(Que.MUSICA, "prende la música\néchame música\ndame música\n¿me pones algo de música?")
    son(Que.SUBE, """échale volumen
        métele volumen
        sube eso
        más duro
        ponlo más duro
        ponle más duro
        dale más duro
        sube el volumen 10
        sube el volumen 10 puntos
        súbele un poquito más""")
    son(Que.BAJA, "baja eso\nbájale tantito\nbaja el volumen 10\nbájale un poquito más\nbájalo un poquito, por favor")
    son(Que.VOLUMEN, "pon el volumen bajo\npon el volumen bajito", 25); son(Que.VOLUMEN, "pon el volumen medio\nvolumen normal\nvolumen medio", 50); son(Que.VOLUMEN, "pon el volumen alto", 80)
    son(Que.GUSTA, """me gustó
        me encantó
        me gustó esta canción
        esta me gustó
        esa me gusta
        qué buena
        qué buena canción
        qué canción más buena
        qué temazo es este
        es un temazo
        guárdamela""")
    son(Que.NO_GUSTA, "no me gustó\nesa no me gusta\nesa no me gustó\nqué fea\nqué mala es esta canción\nqué canción más mala")
    son(Que.NUNCA, "no me la vuelvas a poner\nno me la pongas nunca más\nno quiero volver a escucharla\nno me vuelvas a poner esa canción")
    son(Que.QUE_SUENA, """qué es lo que suena
        qué es lo que está sonando
        qué has puesto
        qué me has puesto
        qué canción has puesto
        qué grupo es este
        qué artista es
        ¿qué cantante es?
        ¿quién es este?
        ¿quién es el cantante?
        ¿quién es el artista?
        ¿qué canción es esa?
        ¿cómo se llama eso?""")
    son(Que.DUERME, "apágate en 20\npara en veinte\nque se apague sola en 20 minutos\napágate en 20 minutos, que me voy a dormir", 20)
    son(Que.SIN_LETRA, "quita la letra\ncierra la letra\noculta la letra\nya no quiero ver la letra\nesconde la letra")
    son(Que.ABRE, "pon el temporizador\ntemporizador\nabre el temporizador\npon un temporizador", texto = "dormir")
    // buscarla por lo que dice, por su letra, o las que hay de alguien
    son(Que.BUSCA, """pon la canción que dice y se marchó
        pon la que dice y se marchó
        busca la canción que dice y se marchó
        ¿cómo se llama la canción que dice y se marchó?
        ¿cómo se llama la que dice y se marchó?
        ¿qué canción es la que dice y se marchó?
        busca una canción que dice y se marchó
        ponme esa que dice algo así como y se marchó""", 1, "y se marcho")
    son(Que.BUSCA, "pon la letra de Yellow\nbusca la letra de Yellow\nenséñame la letra de Yellow\nletra de Yellow", 1, "yellow")
    son(Que.CUANTAS_DE, "¿cuántas canciones tengo de Shakira?\n¿cuántas canciones de Shakira tengo?\ncuántas canciones hay de Shakira\n¿cuántas canciones de Shakira tengo en el móvil?", texto = "shakira")
}
fun minutos() {
    son(Que.SALTA, "adelanta 30 segundos\navanza 30 segundos\nadelanta la canción 30 segundos\nadelántala 30 segundos\nsalta 30 segundos\nadelanta treinta segundos\nadelanta medio minuto", 30)
    son(Que.SALTA, "adelanta un minuto\navanza un minuto\nsalta un minuto\nadelanta 1 minuto", 60)
    son(Que.SALTA, "adelanta un poco\nadelanta un poco la canción\nadelántala un poco\navanza un poco", 15)
    son(Que.SALTA, "retrocede 10 segundos\nvuelve 10 segundos atrás\nvuelve atrás 10 segundos\nrebobina 10 segundos\natrasa 10 segundos\nretrocede diez segundos\n10 segundos atrás", -10)
    son(Que.SALTA, "retrocede un poco\nrebobina un poco\nvuelve un poco atrás\nrebobina", -15)
    son(Que.MINUTO, "ve al minuto 2\nsalta al minuto 2\npon la canción en el minuto 2\nponla en el minuto 2\nvete al minuto dos\nminuto 2\nal minuto 2", 120)
    son(Que.MINUTO, "ve al minuto 1:30\nsalta al minuto 1:30\nponla en el minuto 1 30\nve al minuto 1 y 30 segundos\nve al minuto uno y medio\nponla en el 1:30", 90)
    son(Que.MINUTO, "ve al segundo 45\nsalta al segundo 45", 45)
}
fun duerme() {
    son(Que.DUERME, """apágate en treinta minutos
        apágate en 30 minutos
        apágate en media hora
        apágate dentro de media hora
        apaga la música en media hora
        apaga la música en 30 minutos
        apaga la música dentro de 30 minutos
        apágala en media hora
        para la música en media hora
        para en media hora
        páralo en 30 minutos
        párate en media hora
        pausa la música en media hora
        en media hora apágate
        en media hora para la música
        dentro de media hora apaga la música
        quiero que te pares dentro de treinta minutos
        quiero que te apagues en media hora
        quiero que la música se apague en media hora
        que se apague en media hora
        que se pare en media hora
        duérmete en media hora
        temporizador de 30 minutos
        temporizador de media hora
        pon un temporizador de media hora
        pon el temporizador a 30 minutos
        ponme un temporizador de 30 minutos
        temporizador 30 minutos
        me voy a dormir, apágate en 30 minutos
        me voy a dormir, apaga la música en media hora
        quita la música en media hora
        detén la música en media hora
        deja de sonar en media hora""", 30)
    son(Que.DUERME, "apaga la música en un cuarto de hora\napágate en 15 minutos\napágate en quince minutos", 15)
    son(Que.DUERME, "apágate en una hora\ntemporizador de una hora\napágate en 60 minutos\napágate en 1 hora", 60)
    son(Que.DUERME, "apágate en una hora y media\napágate en hora y media\napágate en 90 minutos", 90)
    son(Que.DUERME, "apágate en dos horas\napágate en 2 horas", 120)
    son(Que.DUERME, "apágate en 1 hora y 40 minutos\napágate en 100 minutos\napágate en cien minutos", 100)
    son(Que.DUERME, "apágate en tres cuartos de hora\napágate en cuarenta y cinco minutos", 45)
    son(Que.DUERME_A, "apágate a las doce\napaga la música a las doce\npara la música a las 12\nque se apague a las doce\nquiero que te pares a las doce", 720)
    son(Que.DUERME_A, "apágate a las doce de la noche\napágate a las 12 de la noche", 0, "clara")
    son(Que.DUERME_A, "apágate a las once y media de la noche\napaga la música a las 11 y media de la noche", 1410, "clara")
    son(Que.DUERME_A, "apágate a la una y cuarto", 75)
    son(Que.DUERME_A, "apágate a las 23:30\napágate a las 23 y 30", 1410, "clara")
    son(Que.DUERME_FIN, """apágate cuando acabe esta canción
        apágate cuando acabe esta
        apágate cuando acabe la canción
        apágate cuando termine esta canción
        apágate cuando termine
        apágate al acabar esta
        apágate al terminar esta canción
        apágate al terminar la canción
        para cuando acabe esta canción
        para la música cuando acabe esta canción
        para al acabar esta
        cuando acabe esta canción, para
        cuando termine la canción apágate
        cuando acabe esta canción apaga la música
        al acabar esta canción
        al terminar esta
        párate al acabar esta canción
        después de esta canción, apágate
        apágate después de esta canción
        apágate al final de esta canción""")
    son(Que.NO_DUERME, """quita el temporizador
        cancela el temporizador
        desactiva el temporizador
        apaga el temporizador
        anula el temporizador
        quita temporizador
        sin temporizador
        no te apagues
        ya no te apagues
        no te pares
        no apagues la música""")
    son(Que.CUANTO_DUERME, """cuánto queda para que te apagues
        cuánto falta para que te apagues
        cuándo te apagas
        en cuánto te apagas
        cuánto queda de temporizador
        cuánto le queda al temporizador
        a qué hora te apagas""")
}
fun sitios() {
    fun va(a: String, frases: String) = son(Que.ABRE, frases, texto = a)
    va("ajustes", """abre ajustes
        abre los ajustes
        abre la configuración
        ve a ajustes
        ve a los ajustes
        ir a ajustes
        llévame a ajustes
        quiero ir a ajustes
        entra en ajustes
        enséñame los ajustes
        ajustes
        ¿puedes abrir los ajustes?""")
    va("musica", """abre mi música
        ve a mi música
        ve a música
        abre música
        enséñame mi música
        muéstrame mis canciones
        ver mis canciones
        enséñame mis canciones
        abre la biblioteca""")
    va("listas", """abre mis listas
        abre las listas
        ve a mis listas
        enséñame mis listas
        muéstrame mis listas
        ver mis listas
        quiero ver mis listas
        listas""")
    va("buscar", "abre el buscador\nabre buscar\nve a buscar\nbuscar\nquiero buscar una canción\nquiero buscar")
    va("inicio", "ve a inicio\nve al inicio\nabre inicio\nvuelve a inicio\npantalla de inicio\nve a la pantalla de inicio")
    va("tu", "abre mi perfil\nve a tú\nenséñame mis estadísticas\nmis estadísticas\nve a mi perfil")
    va("cola", "abre la cola\nenséñame la cola\nmuéstrame la cola\nqué hay en la cola\nver la cola\nquiero ver la cola")
    va("reproductor", "abre el reproductor\nenséñame el reproductor\nabre la canción\npantalla completa")
    va("letra", """letra
        la letra
        pon la letra
        ponme la letra
        abre la letra
        enséñame la letra
        muéstrame la letra
        quiero ver la letra
        quiero leer la letra
        ver la letra
        pon la letra de esta canción
        enséñame la letra de la canción
        ¿me enseñas la letra?""")
    va("ecualizador", """abre el ecualizador
        ecualizador
        pon el ecualizador
        quiero cambiar el ecualizador
        más graves
        más bajos
        sube los graves
        sube los bajos
        ponle más graves
        pon más graves
        menos graves
        baja los graves
        más agudos
        baja los agudos""")
    va("despertador", "abre el despertador\nenséñame el despertador\nve al despertador\nabre las alarmas")
    va("aspecto", "cambia el tema de la app\ncambia el color de la app\ncambia los colores\nabre aspecto\nquiero cambiar el tema de la app")
    va("favoritas", "abre mis favoritas\nenséñame mis favoritas\nmuéstrame mis favoritos\nver mis favoritas\nve a mis favoritas")
    son(Que.MODO, "modo oscuro\npon el modo oscuro\nactiva el modo oscuro\nponlo en oscuro\ntema oscuro\ncambia a modo oscuro\nponme el modo oscuro\nmodo noche\nquita el modo claro", texto = "oscuro")
    son(Que.MODO, "modo claro\npon el modo claro\nactiva el modo claro\ntema claro\npon el tema claro\ncambia al modo claro\nquita el modo oscuro\nmodo día", texto = "claro")
    son(Que.MODO, "modo negro\npon el modo negro\nnegro puro", texto = "negro")
    son(Que.SIN_RADIO, """quita la radio
        apaga la radio
        para la radio
        quita el modo radio
        desactiva el modo radio
        apaga el modo radio
        sal del modo radio""")
    son(Que.RADIO, "modo radio\npon el modo radio\nactiva el modo radio\npon la radio\nradio\nla radio\nquiero el modo radio\npon radio\nponme la radio\nenciende la radio")
    son(Que.EMISORA, "pon una emisora\nemisoras\nbusca emisoras\nabre las emisoras\npon una emisora de radio\nquiero escuchar una emisora\nemisoras de radio\nradios de internet")
    son(Que.EMISORA, "pon una emisora de rock\nponme una emisora de rock\nemisoras de rock\npon una radio de rock\nradios de rock\nbusca radios de rock", texto = "rock")
    son(Que.EMISORA, "pon los 40\nponme los 40\npon los cuarenta", texto = "los 40"); son(Que.EMISORA, "pon los 40 principales", texto = "los 40 principales")
    son(Que.EMISORA, "pon cadena ser\nponme cadena ser\nsintoniza cadena ser\npon la cadena ser", texto = "cadena ser")
    son(Que.EMISORA, "pon kiss fm\nsintoniza kiss fm", texto = "kiss fm")
    son(Que.GUARDA, """guarda esta mezcla
        guarda la mezcla
        guarda esta lista
        guárdala como lista
        guárdalas en una lista
        guarda esto como lista
        guárdame esta mezcla
        quiero guardar esta mezcla
        guarda la mezcla como lista
        guarda estas canciones en una lista
        hazme una lista con estas canciones
        crea una lista con estas canciones""")
    son(Que.GUARDA, "guarda esta mezcla como Verano\nguarda esta mezcla con el nombre Verano\nguárdala como lista con el nombre de Verano\nguarda esta mezcla y llámala Verano", texto = "verano")
}
fun busca() {
    fun b(x: String, frases: String) = son(Que.BUSCA, frases, texto = x)
    b("shakira", """busca Shakira
        busca a Shakira
        búscame a Shakira
        busca Shakira en internet
        busca a Shakira en internet
        busca canciones de Shakira
        busca música de Shakira
        busca algo de Shakira
        búscame canciones de Shakira
        quiero buscar a Shakira
        ¿puedes buscar a Shakira?""")
    b("yellow", "busca Yellow\nbusca la canción Yellow\nbúscame la canción Yellow\nbusca el tema Yellow\nencuentra la canción Yellow\nencuéntrame Yellow")
    b("yellow de coldplay", "busca Yellow de Coldplay\nbusca la canción Yellow de Coldplay\nbúscame Yellow de Coldplay en internet")
    son(Que.YOUTUBE, "pon Despacito en YouTube\nbusca Despacito en YouTube\nponme Despacito en youtube\nreproduce Despacito en YouTube\npon el vídeo de Despacito\nponme el videoclip de Despacito\nquiero ver el vídeo de Despacito\nbusca el vídeo de Despacito\npon la canción Despacito en YouTube\nbusca el vídeo de Despacito en YouTube", texto = "despacito")
    son(Que.YOUTUBE, "abre YouTube\nYouTube\nve a YouTube\nquiero ver YouTube")
    son(Que.YOUTUBE, "pon el vídeo de esta canción\npon el vídeo\npon esta canción en YouTube\nquiero ver el vídeo de esta canción\nponme el videoclip", texto = "@")
}
fun preguntas() {
    son(Que.QUE_SUENA, """qué suena
        ¿qué está sonando?
        qué canción es esta
        qué canción es
        qué canción suena
        qué canción está sonando
        ¿qué canción estoy escuchando?
        cómo se llama esta canción
        cómo se llama esta
        cómo se llama la canción
        ¿cómo se llama?
        ¿cómo se titula esta canción?
        quién canta
        quién canta esta canción
        quién canta esto
        ¿quién es el que canta?
        ¿quién la canta?
        de quién es esta canción
        ¿de quién es?
        ¿de quién es esto?
        qué es esto
        ¿qué es esto que suena?
        qué tema es este
        ¿cuál es esta canción?
        dime el nombre de la canción
        dime qué canción es
        dime qué suena
        ¿sabes qué canción es esta?
        el nombre de la canción
        ¿qué estoy escuchando?
        ¿qué suena ahora?""")
    son(Que.DISCO, "¿de qué disco es?\n¿de qué disco es esta canción?\n¿de qué álbum es esta?\n¿en qué disco está esta canción?\nqué disco es este\n¿cómo se llama el disco?")
    fun c(de: String, frases: String) = son(Que.CUANTAS, frases, texto = de)
    c("canciones", """cuántas canciones tengo
        cuántas canciones hay
        ¿cuántas canciones tengo en el móvil?
        ¿cuántas canciones tienes?
        cuánta música tengo
        ¿cuántas canciones hay en mi biblioteca?
        dime cuántas canciones tengo
        número de canciones""")
    c("artistas", "cuántos artistas tengo\ncuántos artistas hay"); c("discos", "cuántos discos tengo\ncuántos álbumes tengo"); c("listas", "cuántas listas tengo\ncuántas playlists tengo")
    c("favoritas", "cuántas favoritas tengo\ncuántas canciones favoritas tengo")
    son(Que.QUE_VIENE, """qué viene después
        qué viene ahora
        qué viene
        qué canción viene ahora
        qué canción viene después
        qué canción viene
        ¿cuál es la siguiente?
        ¿cuál es la siguiente canción?
        cuál es la próxima canción
        qué suena después
        qué va después
        ¿qué sigue?
        ¿qué canción sigue?
        ¿qué toca ahora?
        ¿qué viene luego?
        ¿qué suena luego?""")
    son(Que.CUANTO_FALTA, """cuánto falta
        cuánto queda
        ¿cuánto le queda?
        ¿cuánto le queda a la canción?
        ¿cuánto queda de canción?
        cuánto falta para que acabe
        ¿cuánto falta para que termine esta canción?
        ¿cuánto dura?
        ¿cuánto dura esta canción?
        ¿cuánto dura la canción?""")
    son(Que.DIA, """qué día es hoy
        qué día es
        ¿a qué día estamos?
        ¿a qué estamos hoy?
        ¿qué fecha es hoy?
        ¿a cuántos estamos?
        dime qué día es hoy""")
    son(Que.HORA, "qué hora es\ndime la hora\n¿me dices la hora?\n¿qué hora tenemos?\n¿tienes hora?\n¿sabes qué hora es?\nla hora")
    son(Que.ANIO, "mi año\nenséñame mi año\nresumen del año\nresumen de mi año\nmi año en Órbita\nver mi año\ncómo ha sido mi año\nqué he escuchado este año\nel resumen de este año")
    son(Que.AYUDA, "ayuda\nayúdame\nqué puedes hacer\n¿qué sabes hacer?\n¿qué te puedo pedir?\n¿qué cosas puedes hacer?\n¿qué puedo decirte?\n¿qué puedo pedirte?\n¿cómo funcionas?\n¿para qué sirves?\n¿qué más puedes hacer?")
}
fun otras() {
    // lo que ya entendía antes, dicho igual, sigue siendo lo mismo (también lo que manda su cerebro: «mas movida»…)
    no("""mas movida
        más tranquila
        algo más movido
        más como esta
        algo parecido
        por qué
        por qué has puesto esta
        qué tiempo hace
        resumen de mi semana
        todas mis canciones
        recomiéndame algo
        nuevas sin escuchar
        mis favoritas
        pon mis favoritas
        sorpréndeme
        sube el ritmo
        baja el ritmo
        salta al estribillo
        otra vez el coro
        repite el estribillo
        hazme un remix
        hazme otra mezcla
        otra mezcla
        salta tres canciones
        ponme una sesión de dj
        abre el estudio
        karaoke
        quiero cantar esta
        pon el visualizador""")
    // música que se pide: no es una orden
    no("""pon algo tranquilo
        pon Gasolina
        pon la canción Gasolina
        pon a Bad Bunny
        pon rock
        pon algo para la fiesta
        para la fiesta
        para dormir
        para estudiar
        para la ducha
        para el coche
        música para dormir
        música para entrenar
        pon música tranquila
        pon música para dormir
        pon música de Queen
        pon un poco de rock
        quiero escuchar a Shakira
        quiero escuchar algo alegre
        algo para bailar
        una hora de fiesta
        20 canciones tranquilas
        pon algo para dormir media hora
        pon media hora de salsa
        pon lo de ayer
        pon lo que escuchaba en verano
        hazme una lista de rock
        crea una lista de reguetón
        busca algo tranquilo
        busca música para dormir
        pon otra de Shakira
        pon la última de Shakira
        pon la lista Fiesta
        pon mi lista de verano
        pon el disco El mal querer
        pon canciones que nunca he escuchado
        pon la playlist del gimnasio""")
    // lo que se le cuenta, sus gustos y la charla
    no("""me gusta el rap
        me gusta Shakira
        me encanta el rock
        no me gusta el reguetón
        no me pongas reguetón
        no me pongas reguetón por la mañana
        odio la salsa
        me gusta la música
        no me gusta madrugar
        me voy a dormir
        buenas noches
        hola
        gracias
        sí
        no
        vale
        hoy es mi cumpleaños
        tengo sueño
        estoy cansado
        me aburro
        cuéntame un chiste
        la canción se oye con ruido
        esta canción es muy larga
        cierra la puerta
        apaga la luz
        abre la ventana
        baja la persiana
        sube al coche
        mi hermana se llama Lucía
        para mí
        recuerda que mañana tengo un examen
        despiértame a las siete
        quita la alarma
        apaga la alarma
        qué sabes de mí
        quién eres
        cómo te llamas
        cómo me llamo
        qué fuerte
        eso es todo
        sigue lloviendo
        dale las gracias
        para qué sirve esto
        para eso no
        la mejor canción del mundo
        qué canción me recomiendas
        cuántas canciones he escuchado hoy
        cuánto he escuchado hoy
        cuánto queda para las vacaciones
        pon un ejemplo
        pon la mesa
        quita la mesa
        baja a la calle
        sube la foto
        me gusta cuando llueve
        no me gusta el café
        apunta que me gusta el café
        esta semana no
        otra semana igual
        la siguiente semana
        mi canción favorita
        qué me recomiendas
        qué día tan bonito
        qué hora tan mala
        volumen de trabajo
        cuéntame algo de esta canción""")
}

// ================================================================ «pon X»: qué es lo nombrado
private val LO_TUYO = """Bad Bunny|Tití Me Preguntó|Un verano sin ti
Bad Bunny|Me Porto Bonito (feat. Chencho Corleone)|Un verano sin ti
Karol G|Provenza|Mañana será bonito
Karol G, Shakira|TQG|Mañana será bonito
Quevedo|Columbia|Donde quiero estar
Daddy Yankee|Gasolina|Barrio fino
Rosalía|Despechá|Motomami
Rosalía|Malamente|El mal querer
Rosalía|Pienso en tu mirá|El mal querer
Estopa|Como Camarón|Estopa
Estopa|Tu calorro|Estopa
Queen|Don't Stop Me Now|Jazz
Queen|Bohemian Rhapsody - Remastered 2011|A Night at the Opera
Coldplay|Yellow|Parachutes
Coldplay|Viva la Vida|Viva la Vida or Death
Marc Anthony|Vivir mi vida|3.0
Celia Cruz|La vida es un carnaval|Mi vida es cantar
Avicii|Levels|Stories
La Oreja de Van Gogh|La playa|El viaje de Copperpot
La Oreja de Van Gogh|Rosas|Lo que te conté
Pablo Alborán|Solamente tú|Pablo Alborán
Rocío Jurado|Como una ola|Como una ola
Camarón de la Isla|La leyenda del tiempo|La leyenda del tiempo
Vetusta Morla|Copenhague|Un día en el mundo
Metallica|Nothing Else Matters|Metallica
Billie Eilish|bad guy|When we all fall asleep
The Weeknd|Blinding Lights|After Hours
Bob Marley|Three Little Birds|Exodus
Raffaella Carrà|Fiesta|Fiesta
Black Sabbath|Black Sabbath|Black Sabbath
Bizarrap, Quevedo|Quevedo: Bzrp Music Sessions, Vol. 52|
Artista desconocido|Zoé - Luna (Video Oficial)|
Kora|El amor|
Kora|Rosas y espinas|"""
private val TEMAS = LO_TUYO.lines().mapIndexed { i, x -> val (a, t, d) = x.split('|'); Tema("s$i", t, a, d, dur = 200.0, veces = 40 - i, seg = (40 - i) * 100.0) }
private fun lista(id: String, nombre: String, ids: List<String>) = Monton("lista", id, nombre, "", ids, 0.0, 0.0, emptyList())
private val TUYO = Entiende.Catalogo(TEMAS.map { Buscada(it.id, it.titulo, it.artista, it.disco, it.veces.toFloat()) }, Discoteca.artistas(TEMAS), Discoteca.discos(TEMAS),
    listOf(lista("l1", "Gimnasio", listOf("s0", "s1")), lista("l2", "Verano 2025", listOf("s2", "s3")), lista("l3", "Rock", listOf("s11", "s12")), lista("l4", "Para dormir", listOf("s17")), lista("l5", "Vacía", emptyList())))
/** Lo que sería un estilo o un ánimo (en la app lo dice Cerebro). */
private val ESTILO = Regex("reguet|\\brock\\b|\\bpop\\b|salsa|fiesta|tranquil|alegr|dormir|bailar|triste|flamenc|gimnas|cena con velas")
fun hallado(f: String): String {
    val p = Entiende.pide(norm(f)) ?: return "no pide nada"
    val h = Entiende.halla(p, Entiende.comoLoDijo(f, p.nombre), TUYO) { ESTILO.containsMatchIn(it) }
    return (if (p.luego) "luego, " else "") + (when (p.como) { "azar" -> "al azar, "; "bucle" -> "en bucle, "; else -> "" }) + (if (h == null) "mezcla" else if (h.ids.isEmpty() && h.tipo.isEmpty()) "no tengo «${h.nombre}»" else "${h.tipo} ${h.nombre}" + (if (h.tipo == "cancion") " (${h.quien})" else ""))
}
fun pon(esperado: String, frases: String) { for (f in frases.trim().lines().map { it.trim() }.filter { it.isNotEmpty() }) es(f, hallado(f), esperado) }

fun nombradas() {
    pon("cancion Gasolina (Daddy Yankee)", """pon Gasolina
        ponme Gasolina
        pon la canción Gasolina
        ponme la canción Gasolina
        pon la canción «Gasolina»
        pon el tema Gasolina
        pon la de Gasolina
        pon la gasolina
        reproduce Gasolina
        toca Gasolina
        quiero escuchar Gasolina
        quiero oír Gasolina
        quiero que pongas Gasolina
        ¿puedes poner Gasolina?
        ¿me pones Gasolina?
        pon Gasolina, por favor
        Nova, pon Gasolina
        oye Nova, ponme Gasolina de Daddy Yankee
        pon Gasolina de Daddy Yankee
        pon la canción Gasolina de Daddy Yankee
        pon Gasolina de Dadi Yanki
        pon Daddy Yankee Gasolina
        pon Gasolina Daddy Yankee
        pon una canción que se llama Gasolina
        pon gasolna
        me apetece escuchar Gasolina
        pon esa de Gasolina
        dale a Gasolina""")
    pon("cancion Don't Stop Me Now (Queen)", "pon Don't Stop Me Now\npon dont stop me now\npon don't stop me now de Queen\npon Don’t Stop Me Now")
    pon("cancion Bohemian Rhapsody - Remastered 2011 (Queen)", "pon Bohemian Rhapsody\npon Bohemian Rhapsody de Queen\npon bohemian\npon bohemian rapsody")
    pon("cancion Me Porto Bonito (feat. Chencho Corleone) (Bad Bunny)", "pon Me Porto Bonito\npon Me porto bonito de Bad Bunny")
    pon("cancion La playa (La Oreja de Van Gogh)", "pon La playa\npon la canción La playa\npon La playa de La Oreja de Van Gogh")
    pon("cancion Rosas (La Oreja de Van Gogh)", "pon Rosas\nquiero escuchar Rosas\npon Rosas de La Oreja de Van Gogh\npon Rosas de la Oreja")
    pon("cancion Viva la Vida (Coldplay)", "pon Viva la Vida\npon Viva la vida de Coldplay")
    pon("cancion Titi Me Preguntó (Bad Bunny)".replace("Titi", "Tití"), "pon Tití me preguntó\npon titi me pregunto\npon tití")
    pon("cancion Despechá (Rosalía)", "pon Despechá\npon despecha\npon despechá de Rosalía")
    pon("cancion La vida es un carnaval (Celia Cruz)", "pon La vida es un carnaval\npon la vida es un carnaval de Celia Cruz\npon el carnaval de Celia Cruz")
    pon("cancion Zoé - Luna (Video Oficial) (Artista desconocido)", "pon Luna\npon Luna de Zoé")
    pon("cancion Quevedo: Bzrp Music Sessions, Vol. 52 (Bizarrap, Quevedo)", "pon Quevedo: Bzrp Music Sessions, Vol. 52\npon Bzrp Music Sessions")
    pon("cancion TQG (Karol G, Shakira)", "pon TQG\npon TQG de Shakira\npon TQG de Karol G")
    pon("cancion El amor (Kora)", "pon El amor\npon El amor de Kora")
    pon("cancion bad guy (Billie Eilish)", "pon bad guy\npon Bad Guy de Billie Eilish")
    pon("artista Bad Bunny", """pon a Bad Bunny
        pon Bad Bunny
        ponme a Bad Bunny
        pon algo de Bad Bunny
        pon canciones de Bad Bunny
        pon música de Bad Bunny
        quiero escuchar a Bad Bunny
        quiero escuchar Bad Bunny
        pon temas de Bad Bunny
        pon algo de música de Bad Bunny
        ponme cosas de Bad Bunny
        pon lo mejor de Bad Bunny
        pon a bad buny
        pon badbunny
        pon una canción de Bad Bunny
        pon otra de Bad Bunny""")
    pon("artista Shakira", "pon a Shakira\npon Shakira\npon algo de Shakira")
    pon("artista Bizarrap", "pon a Bizarrap\npon Bizarrap\npon a Vizarrap")
    pon("artista Camarón de la Isla", "pon a Camarón\nquiero escuchar a Camarón\npon algo de Camarón\npon Camarón")
    pon("artista La Oreja de Van Gogh", "pon La Oreja de Van Gogh\npon algo de La Oreja de Van Gogh\npon Oreja de Van Gogh\npon a La Oreja\npon a Van Gogh")
    pon("artista Bob Marley", "pon a Marley\npon a Bob Marley\npon Marley")
    pon("artista The Weeknd", "pon a The Weeknd\npon The Weeknd\npon a Weeknd\npon a The Weekend")
    pon("artista Black Sabbath", "pon Black Sabbath\npon a Black Sabbath"); pon("cancion Black Sabbath (Black Sabbath)", "pon la canción Black Sabbath")
    pon("disco El mal querer", "pon el disco El mal querer\npon El mal querer\npon el álbum El mal querer de Rosalía\nponme el disco de El mal querer\npon el disco mal querer")
    pon("disco Motomami", "pon el disco Motomami"); pon("disco Un verano sin ti", "pon Un verano sin ti\nquiero escuchar el disco Un verano sin ti")
    pon("disco Fiesta", "pon el disco Fiesta")
    pon("lista Gimnasio", "pon la lista Gimnasio\npon mi lista Gimnasio\npon la playlist Gimnasio\npon la lista del gimnasio\npon mi lista de gimnasio\npon Gimnasio\nreproduce la lista Gimnasio")
    pon("lista Verano 2025", "pon Verano 2025\npon la lista Verano 2025\npon mi lista de verano\npon la lista de verano")
    pon("lista Rock", "pon la lista Rock\npon mi lista de rock\npon rock"); pon("lista Para dormir", "pon la lista para dormir\npon mi lista de dormir")
    pon("luego, cancion Yellow (Coldplay)", """añade Yellow a la cola
        añade la canción Yellow a la cola
        pon Yellow después
        pon Yellow luego
        después pon Yellow
        luego pon Yellow
        a continuación pon Yellow
        a continuación Yellow
        pon Yellow a continuación
        pon Yellow en la cola
        mete Yellow en la cola
        agrega Yellow a la cola
        pon después Yellow
        pon luego Yellow de Coldplay
        que después suene Yellow
        encola Yellow""")
    // cómo se quiere, además de cuál
    pon("al azar, lista Rock", "pon la lista Rock en aleatorio\npon la lista Rock al azar\npon mi lista de rock en modo aleatorio\npon la lista Rock mezclada"); pon("al azar, mezcla", "pon mis favoritas en aleatorio\npon mis favoritas al azar")
    pon("al azar, disco El mal querer", "pon El mal querer en aleatorio"); pon("al azar, artista Bad Bunny", "pon a Bad Bunny en aleatorio")
    pon("en bucle, cancion Gasolina (Daddy Yankee)", "pon Gasolina en bucle\npon Gasolina en repetición\npon Gasolina todo el rato\nrepite Gasolina todo el rato")
    pon("cancion Gasolina (Daddy Yankee)", "pon Gasolina otra vez\nvuelve a poner Gasolina\npon otra vez Gasolina\nrepite Gasolina\npon Gasolina ahora\npon Gasolina ya\nponme Gasolina de nuevo\npon ahora Gasolina\néchame Gasolina")
    // lo que no tienes: se dice, no se pone otra cosa
    pon("no tengo «Despacito»", "pon Despacito\npon la canción Despacito\nquiero escuchar Despacito\nreproduce Despacito, por favor")
    pon("no tengo «Taylor Swift»", "pon a Taylor Swift\npon Taylor Swift\npon algo de Taylor Swift\npon canciones de Taylor Swift")
    pon("no tengo «Waka Waka de Shakira»", "pon Waka Waka de Shakira")
    pon("no tengo «El último tour del mundo»", "pon el disco El último tour del mundo")
    pon("luego, no tengo «Despacito»", "añade Despacito a la cola\ndespués pon Despacito")
    // lo que se pide sin nombre: una mezcla, como siempre
    pon("mezcla", """pon algo
        pon algo tranquilo
        pon algo de fiesta
        pon fiesta en casa
        pon música tranquila
        pon música para dormir
        pon algo para bailar
        pon canciones alegres
        pon canciones para bailar
        pon algo de reguetón
        pon reguetón
        pon salsa
        pon lo que quieras
        pon lo que más escucho
        pon lo más escuchado
        pon mis favoritas
        pon mis canciones favoritas
        pon algo que no conozca
        pon canciones que nunca he escuchado
        pon algo bonito
        pon algo diferente
        pon una hora de rock
        pon 20 canciones
        pon unas canciones
        pon media hora de música
        pon una mezcla
        pon una mezcla de rock
        pon para la cena con velas
        pon las últimas canciones
        pon las más nuevas
        pon todas mis canciones
        pon temazos""")
    // «Fiesta» es una canción y también un ánimo: si se dice tal cual, es la canción
    pon("cancion Fiesta (Raffaella Carrà)", "pon Fiesta\npon la canción Fiesta\npon Fiesta de Raffaella Carrà")
    pon("no pide nada", "hola\nme aburro\nqué tiempo hace\nGasolina\npara la música\nsube el volumen")
}
fun sinVerbo() {
    // sin «pon» delante, solo si se dice el nombre tal cual
    fun h(x: String) = Entiende.tal(x, TUYO)?.let { "${it.tipo} ${it.nombre}" } ?: "nada"
    es("Gasolina", h("Gasolina"), "cancion Gasolina"); es("gasolina de daddy yankee", h("gasolina de daddy yankee"), "cancion Gasolina"); es("Bad Bunny", h("Bad Bunny"), "artista Bad Bunny"); es("El mal querer", h("El mal querer"), "disco El mal querer")
    es("Verano 2025", h("Verano 2025"), "lista Verano 2025"); es("una lista vacía no se pone", h("Vacía"), "nada"); es("Bohemian Rhapsody", h("Bohemian Rhapsody"), "cancion Bohemian Rhapsody - Remastered 2011")
    es("un trozo no basta", h("bohemian"), "nada"); es("ni algo que se le parece", h("gasolna"), "nada"); es("ni otra cosa", h("me duele la cabeza"), "nada"); es("ni nada", h(""), "nada")
}
fun comoSeDijo() {
    es("el nombre, como se escribió", Entiende.comoLoDijo("¿Me pones «Don't Stop Me Now», por favor?", "don t stop me now"), "Don't Stop Me Now")
    es("con sus acentos", Entiende.comoLoDijo("Pon la canción Tití Me Preguntó", "titi me pregunto"), "Tití Me Preguntó"); es("dentro de la frase", Entiende.comoLoDijo("añade Yellow a la cola", "yellow"), "Yellow")
    es("si no se encuentra, como llega", Entiende.comoLoDijo("otra cosa", "yellow"), "yellow"); es("con signos dentro", Entiende.comoLoDijo("pon Quevedo: Bzrp Music Sessions, Vol. 52", "quevedo bzrp music sessions vol 52"), "Quevedo: Bzrp Music Sessions, Vol. 52")
}
fun varias() {
    fun v(f: String): String { val p = Entiende.pide(norm(f)) ?: return "no"; return Entiende.varias(Entiende.comoLoDijo(f, p.nombre), TUYO).joinToString(" + ") { it.nombre }.ifEmpty { "una" } }
    es("una y luego otra", v("pon Gasolina y luego Levels"), "Gasolina + Levels"); es("una y otra", v("pon Gasolina y Levels"), "Gasolina + Levels"); es("tres", v("pon Gasolina, Levels y Yellow"), "Gasolina + Levels + Yellow")
    es("una que lleva «y» no son dos", v("pon Rosas y espinas"), "una"); es("si una de las dos no la tienes, no", v("pon Gasolina y Despacito"), "una"); es("dos estilos no son dos canciones", v("pon rock y pop"), "una")
    es("dos artistas", v("pon a Karol G y Bad Bunny"), "Karol G + Bad Bunny")
}
/** Lo que no es una orden ni un nombre: ¿pide música (una mezcla) o es otra cosa? Si no lo parece, no se cambia lo que suena. */
fun pideMusica() {
    val estilo = Regex("reguet|\\brock\\b|\\bpop\\b|salsa|bachata|fiesta|tranquil|alegr|dormir|bailar|triste|flamenc|gimnas|entren|estudi|trabaj|cocinar|ducha|limpiar|viaje|coche|cena con velas|cana\\b|movid|romant|\\bsolo\\b|\\bcasa\\b")
    fun va(si: Boolean, frases: String) { for (f in frases.trim().lines().map { it.trim() }.filter { it.isNotEmpty() }) es((if (si) "pide música: " else "no pide música: ") + f, Entiende.musica(norm(f)) { estilo.containsMatchIn(it) }, si) }
    va(true, """algo tranquilo
        algo para dormir
        algo bonito
        algo
        música
        música para estudiar
        música triste
        canciones tristes
        canciones para cenar
        rock
        rock y pop
        salsa y bachata
        reguetón
        reguetón viejo
        rock español
        fiesta en casa
        cena con velas
        para la fiesta
        para dormir
        para la cena
        para entrenar
        una hora de fiesta
        20 canciones tranquilas
        veinte temas movidos
        media hora de salsa
        mis favoritas
        mis canciones favoritas
        lo que más escucho
        lo de siempre
        temazos
        una mezcla
        una mezcla de rock
        mezcla de rock
        hazme una mezcla para correr
        hazme una lista de rock
        hazme una playlist para el coche
        prepárame algo para la cena
        prepara una mezcla para la cena
        quiero algo de energía
        necesito música para concentrarme
        me apetece algo alegre
        me apetece salsa
        quiero bailar
        quiero reguetón
        tengo ganas de fiesta
        dame caña
        dame algo movido
        voy a cocinar
        vamos a bailar
        me voy a la ducha
        nos vamos de viaje
        estoy estudiando
        estamos de fiesta
        toca limpiar la casa
        hoy toca entrenar
        sorpréndeme
        ¿algo tranquilo?
        ¿tienes algo de salsa?
        ¿tienes música tranquila?""")
    va(false, """esta canción es muy larga
        la música está rara
        la canción se oye con ruido
        algo pasa con la música
        algo suena mal
        tengo un examen mañana
        mi hermana se llama Lucía
        qué calor hace
        he quedado con mi novia
        me duele la cabeza
        ayer fui a una fiesta
        mañana hay una fiesta en casa de mi hermano
        el perro ladra
        cierra la puerta
        no quiero bailar
        no me apetece salsa
        ya no estoy triste
        cuando estoy triste
        mi prima trabaja en una tienda
        ¿tienes hambre?
        eso es mentira
        qué bien
        jajaja
        el rock ha muerto
        me llamo Lucas
        no
        """)
}
fun main() {
    suena(); cambia(); volumen(); gustos(); deCalle(); minutos(); duerme(); sitios(); busca(); preguntas(); otras(); nombradas(); sinVerbo(); comoSeDijo(); varias(); pideMusica()
    println("\n${van - fallos} de $van bien"); if (fallos > 0) { println("FALLAN $fallos"); exitProcess(1) }
}
