package com.thomas.jeu2048

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import com.thomas.jeu2048.engine.Dir
import com.thomas.jeu2048.engine.Game
import com.thomas.jeu2048.engine.MoveResult
import com.thomas.jeu2048.engine.Slide
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * La grille de 4 × 4, ses tuiles et leurs animations.
 * On glisse le doigt n'importe où sur la grille pour jouer.
 */
@SuppressLint("ViewConstructor")
class BoardView(context: Context) : View(context) {

    companion object {
        const val SLIDE_MS = 120L
        const val POP_MS = 160L
        const val APPEAR_MS = 170L
        const val BURST_MS = 800L
    }

    var game: Game? = null
        set(value) {
            field = value
            reset()
        }
    var onSwipe: ((Dir) -> Unit)? = null

    private class Burst(val cell: Int, val start: Long)

    private var slides: List<Slide> = emptyList()
    private var merged: Set<Int> = emptySet()
    private var spawned = -1
    private var animStart = 0L
    private val bursts = mutableListOf<Burst>()

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val box = RectF()

    // Géométrie, recalculée à chaque dessin.
    private var left = 0f
    private var top = 0f
    private var size = 0f
    private var gap = 0f
    private var cell = 0f

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val h = MeasureSpec.getSize(heightMeasureSpec)
        val mode = MeasureSpec.getMode(heightMeasureSpec)
        val s = if (mode == MeasureSpec.UNSPECIFIED) w else min(w, h)
        setMeasuredDimension(w, if (mode == MeasureSpec.EXACTLY) h else s)
    }

    /** Arrête les animations en cours (après « Annuler » ou une nouvelle partie). */
    fun reset() {
        slides = emptyList()
        merged = emptySet()
        spawned = -1
        bursts.clear()
        invalidate()
    }

    /** Anime un coup qui vient d'être joué. */
    fun play(r: MoveResult) {
        val now = SystemClock.uptimeMillis()
        slides = r.slides
        merged = r.merged.toSet()
        spawned = r.spawned
        animStart = now
        val g = game
        if (g != null) {
            for (c in r.merged) if (g.cells[c] >= 2048) bursts += Burst(c, now + SLIDE_MS)
        }
        invalidate()
    }

    /** Un éclat sur une case (fin de défi réussi). */
    fun flash(cellIndex: Int) {
        bursts += Burst(cellIndex, SystemClock.uptimeMillis())
        invalidate()
    }

    private fun cellX(i: Int) = left + gap + (i % 4) * (cell + gap)
    private fun cellY(i: Int) = top + gap + (i / 4) * (cell + gap)

    override fun onDraw(canvas: Canvas) {
        val g = game ?: return
        val d = resources.displayMetrics.density
        size = min(width, height).toFloat()
        left = (width - size) / 2f
        top = (height - size) / 2f
        gap = size * 0.028f
        cell = (size - gap * 5f) / 4f
        val now = SystemClock.uptimeMillis()
        val t = now - animStart

        // Le plateau et ses cases vides.
        paint.shader = null
        paint.color = 0xFFC9D3C8.toInt()
        box.set(left, top, left + size, top + size)
        canvas.drawRoundRect(box, size * 0.06f, size * 0.06f, paint)
        paint.color = 0xFFDCE3DA.toInt()
        for (i in 0 until 16) {
            box.set(cellX(i), cellY(i), cellX(i) + cell, cellY(i) + cell)
            canvas.drawRoundRect(box, cell * 0.2f, cell * 0.2f, paint)
        }

        var busy = false
        if (slides.isNotEmpty() && t < SLIDE_MS) {
            // 1) Les tuiles glissent (avec leur ancienne valeur).
            val p = Anim.easeOut(t / SLIDE_MS.toFloat())
            for (s in slides) {
                val x = cellX(s.from) + (cellX(s.to) - cellX(s.from)) * p
                val y = cellY(s.from) + (cellY(s.to) - cellY(s.from)) * p
                box.set(x, y, x + cell, y + cell)
                Tiles.draw(canvas, box, s.value, d, now)
            }
            busy = true
        } else {
            // 2) La grille finale : les fusions gonflent un peu, la nouvelle tuile apparaît.
            val after = t - SLIDE_MS
            for (i in 0 until 16) {
                val v = g.cells[i]
                if (v == 0) continue
                var scale = 1f
                if (slides.isNotEmpty() && i in merged && after < POP_MS) {
                    val big = if (v >= 2048) 0.22f else 0.13f
                    scale = 1f + big * sin(after / POP_MS.toFloat() * PI).toFloat()
                    busy = true
                }
                if (slides.isNotEmpty() && i == spawned && after < APPEAR_MS) {
                    scale = 0.25f + 0.75f * Anim.easeOut(after / APPEAR_MS.toFloat())
                    busy = true
                }
                val half = cell / 2f * scale
                val cx = cellX(i) + cell / 2f
                val cy = cellY(i) + cell / 2f
                box.set(cx - half, cy - half, cx + half, cy + half)
                Tiles.draw(canvas, box, v, d, now)
            }
        }

        // 3) Les éclats dorés des grandes tuiles : un anneau qui s'agrandit et des étincelles.
        val it = bursts.iterator()
        while (it.hasNext()) {
            val b = it.next()
            val bt = (now - b.start) / BURST_MS.toFloat()
            if (bt >= 1f) {
                it.remove()
                continue
            }
            busy = true
            if (bt < 0f) continue
            val cx = cellX(b.cell) + cell / 2f
            val cy = cellY(b.cell) + cell / 2f
            val grow = 1f + 0.9f * Anim.easeOut(bt)
            val half = cell / 2f * grow
            ring.color = Colors.GOLD
            ring.alpha = ((1f - bt) * 255).toInt()
            ring.strokeWidth = 3f * d
            box.set(cx - half, cy - half, cx + half, cy + half)
            canvas.drawRoundRect(box, cell * 0.2f * grow, cell * 0.2f * grow, ring)
            paint.color = Colors.GOLD
            paint.alpha = ((1f - bt) * 255).toInt()
            val dist = cell * (0.5f + 0.55f * Anim.easeOut(bt))
            for (k in 0 until 10) {
                val a = k / 10.0 * 2 * PI + 0.3
                canvas.drawCircle(cx + (cos(a) * dist).toFloat(), cy + (sin(a) * dist).toFloat(), 3.5f * d * (1f - bt * 0.5f), paint)
            }
            paint.alpha = 255
        }

        // Les grandes tuiles ont un reflet qui bouge : on continue de redessiner tant qu'il y en a.
        if (busy || g.maxTile >= 2048) postInvalidateOnAnimation()
    }

    // ---------- Le glissement du doigt ----------

    private var downX = 0f
    private var downY = 0f
    private var fired = false

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        val threshold = 22f * resources.displayMetrics.density
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = e.x
                downY = e.y
                fired = false
                parent?.requestDisallowInterceptTouchEvent(true)
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (fired) return true
                val dx = e.x - downX
                val dy = e.y - downY
                if (abs(dx) < threshold && abs(dy) < threshold) return true
                fired = true
                val dir = if (abs(dx) > abs(dy)) (if (dx > 0) Dir.RIGHT else Dir.LEFT) else (if (dy > 0) Dir.DOWN else Dir.UP)
                onSwipe?.invoke(dir)
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> return true
        }
        return super.onTouchEvent(e)
    }
}
