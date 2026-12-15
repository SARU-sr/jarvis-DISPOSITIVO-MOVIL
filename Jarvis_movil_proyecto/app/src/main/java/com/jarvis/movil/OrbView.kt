package com.jarvis.movil

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.view.View
import kotlin.math.min
import kotlin.math.sin

class OrbView(ctx: Context) : View(ctx) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private var t = 0f

    override fun onDraw(c: Canvas) {
        val cx = width / 2f
        val cy = height / 2f
        val base = min(width, height) * 0.22f
        val color = when (Estado.fase) {
            "escuchando" -> 0xFF38D9F5.toInt()
            "pensando" -> 0xFFE9B96E.toInt()
            "hablando" -> 0xFF51E0AE.toInt()
            else -> 0xFF4C8DFF.toInt()
        }
        val k = if (Estado.fase == "reposo") 0.04f else 0.14f
        t += 0.08f
        p.style = Paint.Style.FILL
        for (i in 3 downTo 1) {
            p.color = color
            p.alpha = 34 / i + 8
            c.drawCircle(cx, cy, base * (1f + i * 0.32f + k * sin(t + i)), p)
        }
        p.alpha = 255
        p.color = color
        c.drawCircle(cx, cy, base * (0.9f + k * sin(t * 1.5f)), p)
        p.color = 0xFF080D18.toInt()
        p.alpha = 120
        c.drawCircle(cx, cy, base * 0.45f, p)
        postInvalidateOnAnimation()
    }
}
