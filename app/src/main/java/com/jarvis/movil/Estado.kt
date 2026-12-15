package com.jarvis.movil

import java.util.concurrent.CopyOnWriteArrayList

object Estado {
    @Volatile var texto: String = "Detenido"      // estado de la conexión con la PC
    @Volatile var fase: String = "reposo"         // reposo, escuchando, pensando, hablando
    val chat = CopyOnWriteArrayList<Array<String>>()  // [rol, texto]; rol: tu, jarvis, sistema

    fun add(rol: String, t: String) {
        chat.add(arrayOf(rol, t))
        while (chat.size > 60) chat.removeAt(0)
    }
}
