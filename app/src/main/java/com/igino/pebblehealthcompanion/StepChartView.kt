package com.igino.pebblehealthcompanion

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View

class StepChartView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null, defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private var data: List<Int> = emptyList()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#4CAF50")
        style = Paint.Style.FILL
    }
    private val axisPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.LTGRAY
        strokeWidth = 2f
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.DKGRAY
        textSize = 24f
        textAlign = Paint.Align.CENTER
    }

    fun setData(steps: List<Int>) {
        this.data = steps.takeLast(7) // Solo ultima settimana
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (data.isEmpty()) {
            canvas.drawText("Nessun dato passi disponibile", width / 2f, height / 2f, textPaint)
            return
        }

        val maxSteps = (data.maxOrNull() ?: 1).coerceAtLeast(1000)
        val barWidth = width / 8f
        val spacing = (width - (barWidth * data.size)) / (data.size + 1)
        val chartHeight = height - 60f

        data.forEachIndexed { index, steps ->
            val left = spacing + index * (barWidth + spacing)
            val barHeight = (steps.toFloat() / maxSteps) * (chartHeight - 40f)
            val top = chartHeight - barHeight
            val right = left + barWidth
            val bottom = chartHeight

            canvas.drawRect(left, top, right, bottom, paint)
            canvas.drawText(steps.toString(), left + barWidth / 2, top - 10, textPaint)
        }

        // Linea base
        canvas.drawLine(20f, chartHeight, width - 20f, chartHeight, axisPaint)
        canvas.drawText("Ultimi 7 giorni", width / 2f, height - 10f, textPaint)
    }
}
