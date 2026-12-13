package com.minhnguyentube.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import kotlin.random.Random

class SnowfallView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private data class SnowFlake(
        var x: Float,
        var y: Float,
        val radius: Float,
        val speedY: Float,
        val driftX: Float,
        val alpha: Int
    )

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.FILL
    }
    private val flakes = mutableListOf<SnowFlake>()
    var isSnowEnabled: Boolean = true
        set(value) {
            field = value
            visibility = if (value) VISIBLE else GONE
            if (value) invalidate()
        }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        flakes.clear()
        if (w <= 0 || h <= 0) return
        repeat(45) {
            flakes.add(
                SnowFlake(
                    x = Random.nextFloat() * w,
                    y = Random.nextFloat() * h,
                    radius = Random.nextFloat() * 4f + 2f,
                    speedY = Random.nextFloat() * 2.2f + 1.0f,
                    driftX = Random.nextFloat() * 1.2f - 0.6f,
                    alpha = Random.nextInt(110, 230)
                )
            )
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (!isSnowEnabled || flakes.isEmpty()) return

        for (flake in flakes) {
            paint.alpha = flake.alpha
            canvas.drawCircle(flake.x, flake.y, flake.radius, paint)

            flake.y += flake.speedY
            flake.x += flake.driftX

            if (flake.y > height) {
                flake.y = -10f
                flake.x = Random.nextFloat() * width
            }
            if (flake.x < 0) flake.x = width.toFloat()
            if (flake.x > width) flake.x = 0f
        }
        postInvalidateOnAnimation()
    }
}
