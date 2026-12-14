package com.jarvis.movil

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.text.InputType
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

object Estado {
    @Volatile var texto: String = "Detenido"
}

class MainActivity : Activity() {
    private val ui = Handler(Looper.getMainLooper())
    private lateinit var estado: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("jarvis", MODE_PRIVATE)
        val pad = (16 * resources.displayMetrics.density).toInt()
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(pad, pad, pad, pad)

        fun etiqueta(t: String) {
            val v = TextView(this)
            v.text = t
            v.setPadding(0, pad / 2, 0, 0)
            col.addView(v)
        }
        fun campo(clave: String, def: String, tipo: Int): EditText {
            val e = EditText(this)
            e.setText(prefs.getString(clave, def))
            e.inputType = tipo
            e.setSingleLine()
            col.addView(e)
            return e
        }

        val titulo = TextView(this)
        titulo.text = "J.A.R.V.I.S. Móvil"
        titulo.textSize = 24f
        col.addView(titulo)

        etiqueta("Dirección de la PC (ejemplo 192.168.1.50:8765)")
        val dir = campo("dir", "", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI)
        etiqueta("PIN (aparece en la ventana de Jarvis en la PC)")
        val pin = campo("pin", "", InputType.TYPE_CLASS_NUMBER)
        etiqueta("Nombre de este dispositivo (ejemplo: Celular de Kevin)")
        val nombre = campo("nombre", Build.MODEL ?: "Celular", InputType.TYPE_CLASS_TEXT)

        val conectar = Button(this)
        conectar.text = "Guardar y conectar"
        conectar.setOnClickListener {
            prefs.edit()
                .putString("dir", dir.text.toString().trim())
                .putString("pin", pin.text.toString().trim())
                .putString("nombre", nombre.text.toString().trim())
                .apply()
            if (Build.VERSION.SDK_INT >= 33) {
                requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"), 1)
            }
            val i = Intent(this, JarvisService::class.java)
            startForegroundService(i)
        }
        col.addView(conectar)

        val bateria = Button(this)
        bateria.text = "Permitir segundo plano (batería)"
        bateria.setOnClickListener {
            try {
                val pm = getSystemService(POWER_SERVICE) as PowerManager
                if (!pm.isIgnoringBatteryOptimizations(packageName)) {
                    val i = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)
                    i.data = Uri.parse("package:$packageName")
                    startActivity(i)
                }
            } catch (e: Exception) {
                estado.text = "No se pudo abrir el ajuste de batería"
            }
        }
        col.addView(bateria)

        val acc = Button(this)
        acc.text = "1) Activar accesibilidad de Jarvis"
        acc.setOnClickListener { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        col.addView(acc)

        val sobre = Button(this)
        sobre.text = "2) Permitir abrir apps (sobre otras apps)"
        sobre.setOnClickListener {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        }
        col.addView(sobre)

        val cont = Button(this)
        cont.text = "3) Permitir leer contactos"
        cont.setOnClickListener { requestPermissions(arrayOf("android.permission.READ_CONTACTS"), 2) }
        col.addView(cont)

        val salir = Button(this)
        salir.text = "SALIR (detener Jarvis Móvil)"
        salir.setOnClickListener {
            stopService(Intent(this, JarvisService::class.java))
            Estado.texto = "Detenido"
            finishAndRemoveTask()
        }
        col.addView(salir)

        estado = TextView(this)
        estado.setPadding(0, pad, 0, 0)
        col.addView(estado)

        val sv = ScrollView(this)
        sv.addView(col)
        setContentView(sv)
        refrescar()
    }

    private fun refrescar() {
        estado.text = "Estado: " + Estado.texto +
            "\nAccesibilidad: " + (if (JarvisAccesibilidad.instancia != null) "activa" else "NO activada") +
            "\nSobre otras apps: " + (if (Settings.canDrawOverlays(this)) "permitido" else "NO permitido")
        ui.postDelayed({ refrescar() }, 1000)
    }

    override fun onDestroy() {
        ui.removeCallbacksAndMessages(null)
        super.onDestroy()
    }
}
