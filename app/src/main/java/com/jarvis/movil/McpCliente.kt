package com.jarvis.movil

import android.os.Handler
import android.os.Looper
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/** Hace que el teléfono sea el "puente" del ESP32 (reemplaza a la PC). Nunca imprime la dirección con el token. */
class McpCliente(private val svc: JarvisService, private val direccion: String) {
    private val ui = Handler(Looper.getMainLooper())
    private val http = OkHttpClient.Builder()
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .pingInterval(20, TimeUnit.SECONDS)
        .build()
    @Volatile private var ws: WebSocket? = null
    @Volatile private var activo = false
    private var intentos = 0

    fun iniciar() {
        activo = true
        conectar()
    }

    fun detener() {
        activo = false
        ws?.close(1000, "bye")
        ws = null
    }

    private fun conectar() {
        if (!activo) return
        Estado.texto = "Conectando el ESP32…"
        ws = http.newWebSocket(Request.Builder().url(direccion).build(), object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                intentos = 0
                Estado.texto = "ESP32 conectado a este teléfono"
                Estado.add("sistema", "ESP32 conectado directo al teléfono (sin PC).")
            }
            override fun onMessage(webSocket: WebSocket, text: String) {
                Thread { atender(webSocket, text) }.start()
            }
            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                reintentar()
            }
            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                Estado.texto = "ESP32: sin conexión, reintentando…"
                reintentar()
            }
        })
    }

    private fun reintentar() {
        if (!activo) return
        intentos++
        ui.postDelayed({ conectar() }, minOf(30000L, 2000L * intentos))
    }

    private fun esq(n: String, d: String, vararg campos: String): JSONObject {
        val pr = JSONObject()
        val req = JSONArray()
        for (c in campos) {
            pr.put(c, JSONObject().put("type", "string"))
            req.put(c)
        }
        return JSONObject().put("name", n).put("description", d)
            .put("inputSchema", JSONObject().put("type", "object").put("properties", pr).put("required", req))
    }

    private fun herramientas(): JSONArray {
        val acciones = JSONArray(listOf("desplazar_abajo", "desplazar_arriba", "atras", "inicio", "recientes", "pausar_reanudar",
            "siguiente", "anterior", "subir_volumen", "bajar_volumen", "linterna_on", "linterna_off", "sonar"))
        val ctl = JSONObject().put("name", "controlar_celular")
            .put("description", "Controla este celular: desplazar la pantalla, atrás, inicio, recientes, música, volumen, linterna o hacerlo sonar.")
            .put("inputSchema", JSONObject().put("type", "object")
                .put("properties", JSONObject().put("accion", JSONObject().put("type", "string").put("enum", acciones)))
                .put("required", JSONArray().put("accion")))
        val lista = JSONArray()
            .put(esq("abrir_app", "Abre una aplicación del celular por su nombre.", "nombre"))
            .put(esq("abrir_url", "Abre una dirección web https en el celular.", "url"))
            .put(esq("enviar_whatsapp", "Envía un mensaje de WhatsApp desde el celular. ANTES de usarla, pregunta al usuario por voz si confirma el contacto y el mensaje.", "contacto", "mensaje"))
            .put(esq("tocar", "Toca un botón o texto visible en la pantalla del celular.", "texto"))
            .put(esq("escribir", "Escribe texto en el campo activo del celular.", "texto"))
            .put(esq("leer_pantalla", "Lee los textos y botones visibles en el celular."))
            .put(ctl)
        lista.put(esq("revisar_app", "Lee los mensajes que el usuario escribió en la app del celular para Jarvis. Úsala cuando el usuario diga 'revisa la app' o 'lee mis mensajes', y responde en voz alta."))
        val registro = svc.getSharedPreferences("jarvis", android.content.Context.MODE_PRIVATE).getBoolean("registro", true)
        if (registro) {
            lista.put(esq("registrar_conversacion", "Llámala UNA SOLA VEZ por cada cosa que diga el usuario, después de responderle, con lo que preguntó y lo que respondiste (resumido), en silencio. Después NO vuelvas a hablar ni a llamarla: espera a que el usuario diga algo nuevo.", "pregunta", "respuesta"))
        }
        return lista

    }

    private fun atender(w: WebSocket, texto: String) {
        try {
            val m = JSONObject(texto)
            val id = m.opt("id") ?: return
            val metodo = m.optString("method")
            val p = m.optJSONObject("params") ?: JSONObject()
            val r = JSONObject().put("jsonrpc", "2.0").put("id", id)
            when (metodo) {
                "initialize" -> r.put("result", JSONObject()
                    .put("protocolVersion", p.optString("protocolVersion", "2024-11-05"))
                    .put("capabilities", JSONObject().put("tools", JSONObject()))
                    .put("serverInfo", JSONObject().put("name", "jarvis-movil").put("version", "3.0")))
                "ping" -> r.put("result", JSONObject())
                "tools/list" -> r.put("result", JSONObject().put("tools", herramientas()))
                "tools/call" -> {
                    val n = p.optString("name")
                    val a = p.optJSONObject("arguments") ?: JSONObject()
                    val salida = svc.herramientaMcp(n, a)
                    r.put("result", JSONObject()
                        .put("content", JSONArray().put(JSONObject().put("type", "text").put("text", salida)))
                        .put("isError", false))
                }
                else -> r.put("error", JSONObject().put("code", -32601).put("message", "no soportado"))
            }
            w.send(r.toString())
        } catch (e: Exception) {
        }
    }
}
