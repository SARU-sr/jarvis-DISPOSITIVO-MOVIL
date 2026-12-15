package com.jarvis.movil

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView

class MainActivity : Activity() {
    private val BG = 0xFF080D18.toInt()
    private val PANEL = 0xFF0E1728.toInt()
    private val PANEL2 = 0xFF142139.toInt()
    private val BORDE = 0xFF203450.toInt()
    private val CYAN = 0xFF38D9F5.toInt()
    private val TEXTO = 0xFFE8F2FF.toInt()
    private val APAGADO = 0xFF8EA5C2.toInt()

    private val ui = Handler(Looper.getMainLooper())
    private lateinit var prefs: SharedPreferences
    private lateinit var chatBox: LinearLayout
    private lateinit var chatScroll: ScrollView
    private lateinit var estadoTxt: TextView
    private lateinit var estadoAjustes: TextView
    private lateinit var paginaChat: View
    private lateinit var paginaAjustes: View
    private var vistos = -1
    private var ultimo = ""

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun fondo(color: Int, radio: Int, borde: Int = 0): GradientDrawable {
        val g = GradientDrawable()
        g.setColor(color)
        g.cornerRadius = dp(radio).toFloat()
        if (borde != 0) g.setStroke(dp(1), borde)
        return g
    }

    private fun boton(texto: String, principal: Boolean, accion: () -> Unit): Button {
        val b = Button(this)
        b.text = texto
        b.isAllCaps = false
        b.setTextColor(if (principal) BG else CYAN)
        b.background = fondo(if (principal) CYAN else PANEL2, 14)
        b.setPadding(dp(14), dp(10), dp(14), dp(10))
        b.setOnClickListener { accion() }
        return b
    }

    private fun margen(v: View, arr: Int, aba: Int): LinearLayout.LayoutParams {
        val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        lp.setMargins(0, dp(arr), 0, dp(aba))
        v.layoutParams = lp
        return lp
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = getSharedPreferences("jarvis", MODE_PRIVATE)
        window.statusBarColor = BG
        window.navigationBarColor = BG
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)

        val raiz = LinearLayout(this)
        raiz.orientation = LinearLayout.VERTICAL
        raiz.setBackgroundColor(BG)

        val contenido = FrameLayout(this)
        paginaChat = construirChat()
        paginaAjustes = construirAjustes()
        paginaAjustes.visibility = View.GONE
        contenido.addView(paginaChat)
        contenido.addView(paginaAjustes)
        raiz.addView(contenido, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))

        val barra = LinearLayout(this)
        barra.orientation = LinearLayout.HORIZONTAL
        barra.setBackgroundColor(PANEL)
        barra.setPadding(dp(8), dp(6), dp(8), dp(6))
        val a = boton("Asistente", true) { paginaChat.visibility = View.VISIBLE; paginaAjustes.visibility = View.GONE }
        val s = boton("Ajustes", false) { paginaChat.visibility = View.GONE; paginaAjustes.visibility = View.VISIBLE }
        val lp1 = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        lp1.setMargins(dp(4), 0, dp(4), 0)
        barra.addView(a, lp1)
        barra.addView(s, lp1)
        raiz.addView(barra, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        setContentView(raiz)

        if (Estado.chat.isEmpty()) Estado.add("jarvis", "Hola, ¿en qué puedo ayudarte?")
        refrescar()
    }

    private fun construirChat(): View {
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(dp(16), dp(20), dp(16), dp(8))

        val titulo = TextView(this)
        titulo.text = "J.A.R.V.I.S."
        titulo.textSize = 22f
        titulo.setTextColor(CYAN)
        titulo.letterSpacing = 0.15f
        titulo.gravity = Gravity.CENTER
        col.addView(titulo)

        val orb = OrbView(this)
        col.addView(orb, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(170)))

        estadoTxt = TextView(this)
        estadoTxt.setTextColor(APAGADO)
        estadoTxt.gravity = Gravity.CENTER
        estadoTxt.textSize = 13f
        col.addView(estadoTxt)

        chatBox = LinearLayout(this)
        chatBox.orientation = LinearLayout.VERTICAL
        chatScroll = ScrollView(this)
        chatScroll.addView(chatBox)
        col.addView(chatScroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))

        val manos = Switch(this)
        manos.text = "Manos libres (di «Jarvis»)"
        manos.setTextColor(TEXTO)
        manos.isChecked = prefs.getBoolean("manos_libres", false)
        manos.setOnCheckedChangeListener { _, v ->
            prefs.edit().putBoolean("manos_libres", v).apply()
            if (v) {
                pedirMicrofono()
                iniciarServicio(null)
            }
            JarvisService.instancia?.alCambiarManos()
        }
        col.addView(manos)

        val fila = LinearLayout(this)
        fila.orientation = LinearLayout.HORIZONTAL
        fila.gravity = Gravity.CENTER_VERTICAL
        val entrada = EditText(this)
        entrada.hint = "Escribe o habla…"
        entrada.setHintTextColor(APAGADO)
        entrada.setTextColor(TEXTO)
        entrada.background = fondo(PANEL, 22, BORDE)
        entrada.setPadding(dp(16), dp(10), dp(16), dp(10))
        entrada.maxLines = 3
        fila.addView(entrada, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        val enviar = boton("➤", false) {
            val t = entrada.text.toString().trim()
            if (t.isNotEmpty()) {
                entrada.setText("")
                enviarTexto(t)
            }
        }
        fila.addView(enviar, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        val mic = boton("🎤", true) { hablar() }
        fila.addView(mic, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        col.addView(fila)
        return col
    }

    private fun construirAjustes(): View {
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(dp(16), dp(20), dp(16), dp(16))

        fun titulo(t: String) {
            val v = TextView(this)
            v.text = t
            v.setTextColor(CYAN)
            v.textSize = 13f
            v.letterSpacing = 0.1f
            v.setPadding(0, dp(18), 0, dp(4))
            col.addView(v)
        }
        fun campo(clave: String, pista: String, def: String, tipo: Int): EditText {
            val e = EditText(this)
            e.hint = pista
            e.setHintTextColor(APAGADO)
            e.setTextColor(TEXTO)
            e.setText(prefs.getString(clave, def))
            e.inputType = tipo
            e.setSingleLine()
            e.background = fondo(PANEL, 12, BORDE)
            e.setPadding(dp(14), dp(10), dp(14), dp(10))
            val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            lp.setMargins(0, dp(4), 0, dp(4))
            col.addView(e, lp)
            return e
        }

        titulo("ASISTENTE (funciona sin computadora)")
        val clave = campo("gemini", "Clave de Gemini (aistudio.google.com/apikey)", "", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD)
        val modelo = campo("modelo", "Modelo (por defecto gemini-flash-latest)", "gemini-flash-latest", InputType.TYPE_CLASS_TEXT)

        titulo("ESP32 DIRECTO AL TELÉFONO (sin PC)")
        val mcp = campo("mcp", "Dirección MCP de xiaozhi.me (empieza con wss://) — no la compartas", "", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD)

        val reg = Switch(this)
        reg.text = "Mostrar aquí lo que Jarvis (ESP32) dice y responde (reinicia el ESP32 al cambiarlo)"
        reg.setTextColor(TEXTO)
        reg.isChecked = prefs.getBoolean("registro", true)
        reg.setOnCheckedChangeListener { _, v -> prefs.edit().putBoolean("registro", v).apply() }
        col.addView(reg)
        margen(reg, 8, 8)

        val habla = Switch(this)
        habla.text = "Que la app hable en voz alta (apagado: la app solo escribe)"
        habla.setTextColor(TEXTO)
        habla.isChecked = prefs.getBoolean("hablar", false)
        habla.setOnCheckedChangeListener { _, v -> prefs.edit().putBoolean("hablar", v).apply() }
        col.addView(habla)
        margen(habla, 8, 8)

        titulo("COMPUTADORA (opcional, para trabajar junto con la PC y el ESP32)")
        val dir = campo("dir", "Dirección de la PC (ejemplo 192.168.1.50:8765)", "", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI)
        val pin = campo("pin", "PIN que muestra Jarvis en la PC", "", InputType.TYPE_CLASS_NUMBER)
        val nombre = campo("nombre", "Nombre de este dispositivo", Build.MODEL ?: "Celular", InputType.TYPE_CLASS_TEXT)

        val guardar = boton("Guardar y conectar", true) {
            prefs.edit()
                .putString("gemini", clave.text.toString().trim())
                .putString("modelo", modelo.text.toString().trim())
                .putString("mcp", mcp.text.toString().trim())
                .putString("dir", dir.text.toString().trim())
                .putString("pin", pin.text.toString().trim())
                .putString("nombre", nombre.text.toString().trim())
                .apply()
            if (Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"), 1)
            iniciarServicio(null)
            Estado.add("sistema", "Guardado.")
        }
        col.addView(guardar)
        margen(guardar, 12, 4)

        titulo("PERMISOS (una sola vez)")
        val permisos = listOf(
            Pair("1) Activar accesibilidad de Jarvis", { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }),
            Pair("2) Permitir abrir apps (sobre otras apps)", { startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))) }),
            Pair("3) Permitir leer contactos", { requestPermissions(arrayOf(Manifest.permission.READ_CONTACTS), 2) }),
            Pair("4) Permitir micrófono", { pedirMicrofono() }),
            Pair("5) Permitir segundo plano (batería)", { pedirBateria() })
        )
        for (p in permisos) {
            val b = boton(p.first, false) { p.second() }
            col.addView(b)
            margen(b, 4, 4)
        }

        titulo("ESTADO")
        estadoAjustes = TextView(this)
        estadoAjustes.setTextColor(TEXTO)
        estadoAjustes.textSize = 14f
        col.addView(estadoAjustes)

        val salir = boton("SALIR (detener Jarvis Móvil)", false) {
            stopService(Intent(this, JarvisService::class.java))
            Estado.texto = "Detenido"
            Estado.fase = "reposo"
            finishAndRemoveTask()
        }
        col.addView(salir)
        margen(salir, 18, 4)

        val sv = ScrollView(this)
        sv.addView(col)
        return sv
    }

    private fun pedirBateria() {
        try {
            val pm = getSystemService(POWER_SERVICE) as PowerManager
            if (!pm.isIgnoringBatteryOptimizations(packageName)) {
                val i = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)
                i.data = Uri.parse("package:$packageName")
                startActivity(i)
            }
        } catch (e: Exception) {
            Estado.add("sistema", "No se pudo abrir el ajuste de batería")
        }
    }

    private fun pedirMicrofono() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 3)
        }
    }

    private fun iniciarServicio(accion: String?) {
        val i = Intent(this, JarvisService::class.java)
        if (accion != null) i.action = accion
        startForegroundService(i)
    }

    private fun hablar() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            pedirMicrofono()
            return
        }
        iniciarServicio(JarvisService.ESCUCHAR)
    }

    private fun enviarTexto(t: String) {
        iniciarServicio(null)
        ui.postDelayed({
            val s = JarvisService.instancia
            if (s != null) s.procesarTexto(t) else Estado.add("sistema", "Jarvis no está iniciado. Ve a Ajustes y toca Guardar y conectar.")
        }, 500)
    }

    private fun refrescar() {
        val f = when (Estado.fase) {
            "escuchando" -> "Escuchando…"
            "pensando" -> "Pensando…"
            "hablando" -> "Hablando…"
            else -> "Listo"
        }
        estadoTxt.text = f
        estadoAjustes.text = "PC: " + Estado.texto +
            "\nAccesibilidad: " + (if (JarvisAccesibilidad.instancia != null) "activa" else "NO activada") +
            "\nSobre otras apps: " + (if (Settings.canDrawOverlays(this)) "permitido" else "NO permitido") +
            "\nMicrófono: " + (if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) "permitido" else "NO permitido") +
            "\nContactos: " + (if (checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED) "permitido" else "NO permitido")
        val ult = Estado.chat.lastOrNull()?.get(1) ?: ""
        if (Estado.chat.size != vistos || ult != ultimo) {
            vistos = Estado.chat.size
            ultimo = ult
            chatBox.removeAllViews()
            for (m in Estado.chat) {
                val usuario = m[0] == "tu"
                val tv = TextView(this)
                tv.text = m[1]
                tv.setTextColor(TEXTO)
                tv.textSize = 15f
                tv.setPadding(dp(14), dp(10), dp(14), dp(10))
                val color = if (usuario) 0xFF14304A.toInt() else if (m[0] == "sistema") 0xFF2A1F1F.toInt() else PANEL
                tv.background = fondo(color, 16, BORDE)
                val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                lp.setMargins(dp(if (usuario) 48 else 0), dp(5), dp(if (usuario) 0 else 48), dp(5))
                lp.gravity = if (usuario) Gravity.END else Gravity.START
                chatBox.addView(tv, lp)
            }
            chatScroll.post { chatScroll.fullScroll(View.FOCUS_DOWN) }
        }
        ui.postDelayed({ refrescar() }, 600)
    }

    override fun onDestroy() {
        ui.removeCallbacksAndMessages(null)
        super.onDestroy()
    }
}
