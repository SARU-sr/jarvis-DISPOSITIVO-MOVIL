package com.jarvis.movil

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class JarvisAccesibilidad : AccessibilityService() {
    companion object {
        @Volatile var instancia: JarvisAccesibilidad? = null
    }

    override fun onServiceConnected() {
        instancia = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}

    override fun onInterrupt() {}

    override fun onUnbind(intent: Intent?): Boolean {
        instancia = null
        return super.onUnbind(intent)
    }

    fun tocarTexto(textos: List<String>): Boolean {
        val raiz = rootInActiveWindow ?: return false
        for (t in textos) {
            val nodo = buscar(raiz, t.lowercase()) ?: continue
            var x: AccessibilityNodeInfo? = nodo
            while (x != null) {
                if (x.isClickable) return x.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                x = x.parent
            }
        }
        return false
    }

    private fun buscar(n: AccessibilityNodeInfo, t: String): AccessibilityNodeInfo? {
        val a = n.text?.toString()?.lowercase()
        val d = n.contentDescription?.toString()?.lowercase()
        if ((a != null && a.contains(t)) || (d != null && d.contains(t))) return n
        for (i in 0 until n.childCount) {
            val h = n.getChild(i) ?: continue
            val r = buscar(h, t)
            if (r != null) return r
        }
        return null
    }

    private fun editable(n: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        if (n.isEditable) return n
        for (i in 0 until n.childCount) {
            val h = n.getChild(i) ?: continue
            val r = editable(h)
            if (r != null) return r
        }
        return null
    }

    fun escribir(texto: String): Boolean {
        val raiz = rootInActiveWindow ?: return false
        val campo = raiz.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) ?: editable(raiz) ?: return false
        val args = Bundle()
        args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, texto)
        return campo.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
    }

    fun atras(): Boolean = performGlobalAction(GLOBAL_ACTION_BACK)

    fun inicio(): Boolean = performGlobalAction(GLOBAL_ACTION_HOME)

    fun recientes(): Boolean = performGlobalAction(GLOBAL_ACTION_RECENTS)

    fun abrirNotificaciones(): Boolean = performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS)

    private fun desplazable(n: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        if (n.isScrollable) return n
        for (i in 0 until n.childCount) {
            val h = n.getChild(i) ?: continue
            val r = desplazable(h)
            if (r != null) return r
        }
        return null
    }

    fun desplazar(abajo: Boolean): Boolean {
        val raiz = rootInActiveWindow ?: return false
        val s = desplazable(raiz) ?: return false
        return s.performAction(if (abajo) AccessibilityNodeInfo.ACTION_SCROLL_FORWARD else AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD)
    }

    private fun recoger(n: AccessibilityNodeInfo, sb: StringBuilder) {
        if (sb.length > 3000) return
        if (!n.isPassword) {
            val t = n.text?.toString() ?: n.contentDescription?.toString()
            if (!t.isNullOrBlank()) sb.append(t.trim()).append(" | ")
        }
        for (i in 0 until n.childCount) {
            val h = n.getChild(i) ?: continue
            recoger(h, sb)
        }
    }

    fun leerPantalla(): String {
        val raiz = rootInActiveWindow ?: return ""
        val sb = StringBuilder()
        recoger(raiz, sb)
        return sb.toString().take(3000)
    }
}
