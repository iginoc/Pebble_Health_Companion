package com.igino.pebblehealthcompanion

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

class HealthChartView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null, defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private var data: List<Int> = emptyList()
    private var deepData: List<Int> = emptyList()
    private var dates: List<String> = emptyList()
    private var chartTitle: String = ""
    private var barColor: Int = Color.parseColor("#4CAF50")
    private var deepBarColor: Int = Color.parseColor("#1A237E") // Deep Blue
    private var yAxisLabel: String = ""
    private var isSleepChart: Boolean = false

    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val deepBarPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = deepBarColor
    }
    private val axisPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        strokeWidth = 3f
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 30f
    }
    private val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 36f
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }
    private val dayPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 24f
        textAlign = Paint.Align.CENTER
    }

    fun setup(title: String, colorStr: String, yLabel: String, isSleep: Boolean = false) {
        this.chartTitle = title
        this.barColor = Color.parseColor(colorStr)
        this.yAxisLabel = yLabel
        this.isSleepChart = isSleep
        barPaint.color = barColor
        invalidate()
    }

    fun setData(newData: List<Int>, newDates: List<String> = emptyList(), newDeepData: List<Int> = emptyList()) {
        this.data = newData.takeLast(7)
        this.dates = newDates.takeLast(7)
        this.deepData = newDeepData.takeLast(7)
        invalidate()
    }

    private fun formatValue(value: Int): String {
        if (isSleepChart) {
            val h = value / 60
            val m = value % 60
            return if (h > 0) "${h}h ${m}m" else "${m}m"
        }
        return value.toString()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        
        val marginStart = 110f // Leggermente più largo per label ore/min
        val marginEnd = 30f
        val marginTop = 80f
        val marginBottom = 100f
        
        val chartWidth = width - marginStart - marginEnd
        val chartHeight = height - marginTop - marginBottom

        // Titolo
        canvas.drawText(chartTitle, width / 2f, 45f, titlePaint)

        if (data.isEmpty()) {
            canvas.drawText("Nessun dato disponibile", width / 2f, height / 2f, titlePaint)
            return
        }

        val maxVal = (data.maxOrNull() ?: 1).coerceAtLeast(1)
        val barWidth = chartWidth / 8f
        val spacing = (chartWidth - (barWidth * data.size)) / (data.size + 1)

        // Assi
        canvas.drawLine(marginStart, marginTop, marginStart, height - marginBottom, axisPaint)
        canvas.drawLine(marginStart, height - marginBottom, width - marginEnd, height - marginBottom, axisPaint)

        // Label asse Y (Max e 0)
        textPaint.textAlign = Paint.Align.RIGHT
        canvas.drawText(formatValue(maxVal), marginStart - 10f, marginTop + 10f, textPaint)
        canvas.drawText("0", marginStart - 10f, height - marginBottom, textPaint)
        
        // Descrizione Y
        canvas.save()
        canvas.rotate(-90f, 35f, height / 2f)
        textPaint.textAlign = Paint.Align.CENTER
        canvas.drawText(yAxisLabel, 35f, height / 2f, textPaint)
        canvas.restore()

        data.forEachIndexed { index, value ->
            val left = marginStart + spacing + index * (barWidth + spacing)
            val barH = (value.toFloat() / maxVal) * (chartHeight - 30f)
            val top = height - marginBottom - barH
            val right = left + barWidth
            val bottom = height - marginBottom

            // Disegna barra principale (Sonno totale o Passi)
            canvas.drawRect(left, top, right, bottom, barPaint)

            // Disegna parte sonno profondo se disponibile
            if (isSleepChart && index < deepData.size) {
                val deepValue = deepData[index]
                val deepH = (deepValue.toFloat() / maxVal) * (chartHeight - 30f)
                val deepTop = height - marginBottom - deepH
                canvas.drawRect(left, deepTop, right, bottom, deepBarPaint)
            }
            
            // Valore sopra la barra
            textPaint.textAlign = Paint.Align.CENTER
            canvas.drawText(formatValue(value), left + barWidth / 2, top - 10, textPaint)

            // Giorno della settimana
            if (index < dates.size) {
                val dayLabel = getDayName(dates[index])
                canvas.drawText(dayLabel, left + barWidth / 2, height - marginBottom + 40f, dayPaint)
            }
        }

        dayPaint.textSize = 20f
        canvas.drawText("Ultimi 7 giorni", width / 2f, height - 10f, dayPaint)
    }

    private fun getDayName(dateStr: String): String {
        return try {
            if (dateStr == "unknown") return "?"
            val date = LocalDate.parse(dateStr)
            date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.ITALIAN).uppercase()
        } catch (e: Exception) {
            "?"
        }
    }
}
