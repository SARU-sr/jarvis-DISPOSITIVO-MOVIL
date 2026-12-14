package com.jarvis.movil

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.ContactsContract
import android.provider.Settings
import android.speech.tts.TextToSpeech
import android.view.KeyEvent
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

class JarvisService : Service() {
    companion object {
        const val STOP = "com.jarvis.movil.STOP"
    }

    @Volatile private var activo = false
    private var hilo: Thread? = null
    private var tts: TextToSpeech? = null
    private var ttsListo = false
    private val ui = Handler(Looper.getMainLooper())
    private var idAviso = 100

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == STOP) {
            detener()
            return START_NOT_STICKY
        }
        crearCanales()
        val n = notificacionPrincipal()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(1, n)
        }
        if (!activo) {
            activo = true
            tts = TextToSpeech(this) { estado ->
                if (estado == TextToSpeech.SUCCESS) {
                    tts?.language = Locale("es", "MX")
                    ttsListo = true
                }
            }
            hilo = Thread { bucle() }
            hilo?.start()
        }
        return START_STICKY
    }

    private fun detener() {
        activo = false
        hilo?.interrupt()
        tts?.shutdown()
        Estado.texto = "Detenido"
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        activo = false
        hilo?.interrupt()
        tts?.shutdown()
        super.onDestroy()
    }

    private fun crearCanales() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("jarvis", "Jarvis en segundo plano", NotificationManager.IMPORTANCE_LOW))
        nm.createNotificationChannel(NotificationChannel("avisos", "Avisos de Jarvis", NotificationManager.IMPORTANCE_HIGH))
    }

    private fun notificacionPrincipal(): Notification {
        val salir = PendingIntent.getService(
            this, 0, Intent(this, JarvisService::class.java).setAction(STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val abrir = PendingIntent.getActivity(
            this, 1, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return Notification.Builder(this, "jarvis")
            .setContentTitle("Jarvis Móvil activo")
            .setContentText("Conectado a tu computadora")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentIntent(abrir)
            .setOngoing(true)
            .addAction(Notification.Action.Builder(android.R.drawable.ic_menu_close_clear_cancel, "Salir", salir).build())
            .build()
    }

    private fun bucle() {
        val prefs = getSharedPreferences("jarvis", Context.MODE_PRIVATE)
        while (activo) {
            val dir = (prefs.getString("dir", "") ?: "").trim()
            val pin = (prefs.getString("pin", "") ?: "").trim()
            val nombre = (prefs.getString("nombre", "") ?: "").trim()
            try {
                if (dir.isEmpty() || nombre.isEmpty()) {
                    Estado.texto = "Falta configurar la dirección y el nombre"
                } else {
                    val url = URL(
                        "http://" + dir + "/api/poll?device=" + URLEncoder.encode(nombre, "UTF-8") +
                            "&pin=" + URLEncoder.encode(pin, "UTF-8")
                    )
                    val c = url.openConnection() as HttpURLConnection
                    c.connectTimeout = 4000
                    c.readTimeout = 4000
                    if (c.responseCode == 200) {
                        val txt = c.inputStream.bufferedReader().readText()
                        Estado.texto = "Conectado a $dir como $nombre"
                        val arr = JSONObject(txt).optJSONArray("comandos")
                        if (arr != null) {
                            for (k in 0 until arr.length()) {
                                try {
                                    ejecutar(arr.getJSONObject(k))
                                } catch (e: Exception) {
                                    Estado.texto = "Error en un comando: " + e.message
                                }
                            }
                        }
                    } else {
                        Estado.texto = "La PC respondió " + c.responseCode + " (revisa el PIN)"
                    }
                    c.disconnect()
                }
            } catch (e: InterruptedException) {
                break
            } catch (e: Exception) {
                Estado.texto = "Sin conexión con la PC (¿misma red Wi-Fi?)"
            }
            try {
                Thread.sleep(3000)
            } catch (e: InterruptedException) {
                break
            }
        }
    }

    private fun tecla(k: Int) {
        val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, k))
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, k))
    }

    private fun volumen(dir: Int) {
        val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        for (i in 0 until 3) {
            am.adjustStreamVolume(AudioManager.STREAM_MUSIC, dir, if (i == 0) AudioManager.FLAG_SHOW_UI else 0)
        }
    }

    private fun linterna(on: Boolean) {
        val cm = getSystemService(Context.CAMERA_SERVICE) as CameraManager
        for (id in cm.cameraIdList) {
            val tiene = cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE)
            if (tiene == true) {
                cm.setTorchMode(id, on)
                return
            }
        }
    }

    private fun sonar() {
        val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        am.setStreamVolume(AudioManager.STREAM_ALARM, am.getStreamMaxVolume(AudioManager.STREAM_ALARM), 0)
        val r = RingtoneManager.getRingtone(this, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM))
        r.audioAttributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build()
        r.play()
        ui.postDelayed({ r.stop() }, 15000)
    }

    private fun aviso(texto: String, toque: PendingIntent?) {
        val b = Notification.Builder(this, "avisos")
            .setContentTitle("Jarvis")
            .setContentText(texto)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setAutoCancel(true)
        if (toque != null) b.setContentIntent(toque)
        idAviso += 1
        getSystemService(NotificationManager::class.java).notify(idAviso, b.build())
    }

    private fun ejecutar(c: JSONObject) {
        val accion = c.optString("accion")
        val valor = c.optString("valor")
        val extra = c.optString("extra")
        when (accion) {
            "pausar_reanudar" -> tecla(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
            "siguiente" -> tecla(KeyEvent.KEYCODE_MEDIA_NEXT)
            "anterior" -> tecla(KeyEvent.KEYCODE_MEDIA_PREVIOUS)
            "subir_volumen" -> volumen(AudioManager.ADJUST_RAISE)
            "bajar_volumen" -> volumen(AudioManager.ADJUST_LOWER)
            "sonar" -> sonar()
            "linterna_on" -> linterna(true)
            "linterna_off" -> linterna(false)
            "decir" -> if (ttsListo && valor.isNotEmpty()) {
                tts?.speak(valor.take(300), TextToSpeech.QUEUE_ADD, null, "jarvis")
            }
            "notificar" -> aviso(valor.take(200), null)
            "abrir_url" -> if (valor.startsWith("http://") || valor.startsWith("https://")) {
                lanzar(Intent(Intent.ACTION_VIEW, Uri.parse(valor)), "Toca para abrir: $valor")
            }
            "abrir_app" -> abrirApp(valor)
            "enviar_whatsapp" -> enviarWhatsapp(valor, extra)
            "tocar" -> if (JarvisAccesibilidad.instancia?.tocarTexto(listOf(valor)) != true) {
                aviso("No pude tocar \"$valor\" (¿está activada la accesibilidad?)", null)
            }
            "escribir" -> if (JarvisAccesibilidad.instancia?.escribir(valor) != true) {
                aviso("No pude escribir el texto (¿está activada la accesibilidad?)", null)
            }
            "atras" -> JarvisAccesibilidad.instancia?.atras()
            "inicio" -> JarvisAccesibilidad.instancia?.inicio()
            "recientes" -> JarvisAccesibilidad.instancia?.recientes()
            "desplazar" -> JarvisAccesibilidad.instancia?.desplazar(!valor.contains("arriba"))
            "leer_pantalla" -> enviarResultado(JarvisAccesibilidad.instancia?.leerPantalla() ?: "(accesibilidad no activada)")
        }
    }

    private fun lanzar(i: Intent, textoAviso: String) {
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Settings.canDrawOverlays(this)) {
            try {
                startActivity(i)
                return
            } catch (e: Exception) {
            }
        }
        val pi = PendingIntent.getActivity(this, idAviso, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        aviso(textoAviso, pi)
        // Sin permiso para abrir desde el fondo: la accesibilidad toca el aviso por ti.
        val acc = JarvisAccesibilidad.instancia ?: return
        try {
            Thread.sleep(900)
            acc.abrirNotificaciones()
            Thread.sleep(1000)
            if (!acc.tocarTexto(listOf(textoAviso))) acc.atras()
        } catch (e: InterruptedException) {
        }
    }

    private fun enviarResultado(texto: String) {
        val p = getSharedPreferences("jarvis", Context.MODE_PRIVATE)
        val dir = (p.getString("dir", "") ?: "").trim()
        val pin = (p.getString("pin", "") ?: "").trim()
        val nombre = (p.getString("nombre", "") ?: "").trim()
        val url = URL("http://" + dir + "/api/resultado?device=" + URLEncoder.encode(nombre, "UTF-8") + "&pin=" + URLEncoder.encode(pin, "UTF-8"))
        val c = url.openConnection() as HttpURLConnection
        c.requestMethod = "POST"
        c.doOutput = true
        c.connectTimeout = 4000
        c.readTimeout = 4000
        c.outputStream.use { it.write(JSONObject().put("texto", texto).toString().toByteArray(Charsets.UTF_8)) }
        c.responseCode
        c.disconnect()
    }

    private fun abrirApp(nombre: String) {
        val pm = packageManager
        val principal = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val hallada = pm.queryIntentActivities(principal, 0)
            .firstOrNull { it.loadLabel(pm).toString().contains(nombre, ignoreCase = true) }
        if (hallada == null) {
            aviso("No encontré la app: $nombre", null)
            return
        }
        val i = pm.getLaunchIntentForPackage(hallada.activityInfo.packageName)
        if (i != null) lanzar(i, "Toca para abrir " + hallada.loadLabel(pm))
    }

    // Devuelve un número solo si el contacto es único; si hay dudas NO se envía (evita mandarlo a otra persona).
    private fun numeroDe(contacto: String): String? {
        val digitos = contacto.filter { it.isDigit() }
        if (digitos.length >= 10 && contacto.none { it.isLetter() }) {
            return if (digitos.length == 10) "52$digitos" else digitos
        }
        if (checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) return null
        val numeros = HashSet<String>()
        val cur = contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER),
            null, null, null
        ) ?: return null
        cur.use {
            while (it.moveToNext()) {
                val nombre = it.getString(0) ?: continue
                if (nombre.lowercase().contains(contacto.lowercase())) {
                    val d = (it.getString(1) ?: "").filter { ch -> ch.isDigit() }
                    if (d.length >= 10) numeros.add(if (d.length == 10) "52$d" else d)
                }
            }
        }
        return if (numeros.size == 1) numeros.first() else null
    }

    private fun enviarWhatsapp(contacto: String, mensaje: String) {
        if (mensaje.isEmpty()) return
        val num = numeroDe(contacto)
        if (num == null) {
            aviso("No encontré un contacto único para: $contacto", null)
            return
        }
        val texto = URLEncoder.encode(mensaje.take(1000), "UTF-8").replace("+", "%20")
        val i = Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$num?text=$texto"))
        i.setPackage("com.whatsapp")
        lanzar(i, "Toca para abrir el chat de $contacto")
        val acc = JarvisAccesibilidad.instancia
        if (acc == null) {
            aviso("Activa la accesibilidad de Jarvis para enviar solo", null)
            return
        }
        for (k in 0 until 12) {
            try {
                Thread.sleep(1000)
            } catch (e: InterruptedException) {
                return
            }
            if (acc.tocarTexto(listOf("enviar", "send"))) {
                Estado.texto = "Mensaje enviado a $contacto"
                return
            }
        }
        aviso("No pude pulsar Enviar en WhatsApp", null)
    }
}
