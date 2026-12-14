package com.jarvis.movil

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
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
            "abrir_url" -> {
                if (valor.startsWith("http://") || valor.startsWith("https://")) {
                    val i = Intent(Intent.ACTION_VIEW, Uri.parse(valor)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    val pi = PendingIntent.getActivity(this, idAviso, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
                    aviso("Toca para abrir: $valor", pi)
                }
            }
            "abrir_app" -> {
                val pm = packageManager
                val principal = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                val hallada = pm.queryIntentActivities(principal, 0)
                    .firstOrNull { it.loadLabel(pm).toString().contains(valor, ignoreCase = true) }
                if (hallada != null) {
                    val i = pm.getLaunchIntentForPackage(hallada.activityInfo.packageName)
                    if (i != null) {
                        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        val pi = PendingIntent.getActivity(this, idAviso, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
                        aviso("Toca para abrir " + hallada.loadLabel(pm), pi)
                    }
                }
            }
        }
    }
}
