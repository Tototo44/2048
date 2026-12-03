package com.thomas.jeu2048

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.os.SystemClock
import android.view.View
import kotlin.math.PI
import kotlin.math.sin

/** Une grande tuile (2048 et plus) : sa matière, ses étoiles, sa bordure. */
class Special(
    val name: String,
    val light: Int,
    val dark: Int,
    val fg: Int,
    val stars: Int,
    val goldBorder: Boolean,
    val crown: Boolean = false,
)

/** Les couleurs des tuiles (option B : vert, puis sable et corail, puis l'or). */
object Tiles {
    private val small = mapOf(
        2 to (0xFFF4F6F0 to 0xFF2C3A33),
        4 to (0xFFE2EDE4 to 0xFF2C3A33),
        8 to (0xFFBFE0CD to 0xFF24453A),
        16 to (0xFF8FC7AA to 0xFF24453A),
        32 to (0xFF5F9E80 to 0xFFFFFFFF),
        64 to (0xFF3F7A62 to 0xFFFFFFFF),
        128 to (0xFFEBD7B4 to 0xFF5B4310),
        256 to (0xFFE3B98C to 0xFF5B4310),
        512 to (0xFFDA9671 to 0xFFFFFFFF),
        1024 to (0xFFC4573F to 0xFFFFFFFF),
    ).mapValues { (_, c) -> c.first.toInt() to c.second.toInt() }

    private val specials = linkedMapOf(
        2048 to Special("Or", 0xFFF6E5B0.toInt(), 0xFFE3B23C.toInt(), 0xFF5B4310.toInt(), 0, false),
        4096 to Special("Or foncé", 0xFFE8B84A.toInt(), 0xFFC08A1C.toInt(), Colors.WHITE, 1, false),
        8192 to Special("Or rose", 0xFFF0C2A8.toInt(), 0xFFC9785A.toInt(), Colors.WHITE, 2, false),
        16384 to Special("Platine", 0xFFF2F4F5.toInt(), 0xFFA9B4BC.toInt(), Colors.FG, 3, false),
        32768 to Special("Jade", 0xFF3D8C6E.toInt(), 0xFF163A2E.toInt(), 0xFFF3DFA6.toInt(), 4, true),
        65536 to Special("Nuit étoilée", 0xFF2F3F66.toInt(), 0xFF141B33.toInt(), 0xFFF3DFA6.toInt(), 5, true),
        131072 to Special("Opale", 0xFFF7D9E3.toInt(), 0xFFCDE8F6.toInt(), Colors.FG, 0, true, crown = true),
    )
    private val opal = intArrayOf(
        0xFFF7D9E3.toInt(), 0xFFCDE8F6.toInt(), 0xFFDDF3DA.toInt(), 0xFFF8ECC4.toInt(), 0xFFF7D9E3.toInt(),
    )

    fun special(v: Int): Special? = if (v < 2048) null else specials[minOf(v, 131072)] ?: specials[131072]

    /** Couleur de fond « moyenne » d'une tuile (pour les petites pastilles et les bandes). */
    fun background(v: Int): Int = special(v)?.dark ?: small[v]?.first ?: Colors.DEEP_GREEN

    fun foreground(v: Int): Int = special(v)?.fg ?: small[v]?.second ?: Colors.WHITE

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shine = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val clip = Path()
    private val r = RectF()

    /** Taille du chiffre selon le nombre de chiffres. */
    private fun textRatio(digits: Int) = when (digits) {
        1, 2 -> 0.46f
        3 -> 0.38f
        4 -> 0.30f
        5 -> 0.245f
        else -> 0.205f
    }

    /**
     * Dessine la tuile [v] dans [box]. [label] remplace le nombre (pour le logo).
     * [now] sert au reflet qui passe sur les grandes tuiles, et aux couleurs de l'opale.
     */
    fun draw(canvas: Canvas, box: RectF, v: Int, density: Float, now: Long = SystemClock.uptimeMillis(), label: String? = null) {
        val w = box.width()
        val radius = w * 0.2f
        val sp = special(v)
        if (sp == null) {
            fill.shader = null
            fill.color = small[v]?.first ?: Colors.DEEP_GREEN
            canvas.drawRoundRect(box, radius, radius, fill)
        } else {
            // Halo doré sous la tuile.
            fill.shader = null
            fill.color = 0x40E3B23C
            r.set(box.left - 1.5f * density, box.top, box.right + 1.5f * density, box.bottom + 3f * density)
            canvas.drawRoundRect(r, radius, radius, fill)
            // Couleur opaque : sinon la transparence du halo s'applique aussi au dégradé.
            fill.color = Colors.WHITE
            fill.shader = if (sp.crown) {
                // L'opale : les couleurs ondulent doucement.
                val shift = (sin(now / 6000.0 * 2 * PI).toFloat() + 1f) / 2f * w
                LinearGradient(box.left - shift, box.top - shift, box.left - shift + w * 2f, box.top - shift + w * 2f, opal, null, Shader.TileMode.MIRROR)
            } else {
                LinearGradient(box.left, box.top, box.right, box.bottom, sp.light, sp.dark, Shader.TileMode.CLAMP)
            }
            canvas.drawRoundRect(box, radius, radius, fill)
            fill.shader = null

            // Le reflet qui traverse la tuile toutes les 3,2 secondes.
            val phase = (now % 3200L) / 3200f
            if (phase > 0.55f) {
                val p = (phase - 0.55f) / 0.45f
                val x = box.left - w + p * w * 3f
                canvas.save()
                clip.reset()
                clip.addRoundRect(box, radius, radius, Path.Direction.CW)
                canvas.clipPath(clip)
                shine.shader = LinearGradient(
                    x - w * 0.35f, box.top, x + w * 0.35f, box.bottom,
                    intArrayOf(0x00FFFFFF, 0x8CFFFFFF.toInt(), 0x00FFFFFF), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP,
                )
                canvas.drawRect(box, shine)
                canvas.restore()
            }

            // Bordure : liseré clair, ou bordure dorée pour les plus grandes.
            stroke.strokeWidth = 2f * density
            stroke.color = if (sp.goldBorder) Colors.GOLD else 0xCCF8ECC4.toInt()
            r.set(box.left + density, box.top + density, box.right - density, box.bottom - density)
            canvas.drawRoundRect(r, radius - density, radius - density, stroke)

            // Étoiles (ou couronne) en bas de la tuile.
            fill.color = sp.fg
            if (sp.stars > 0) {
                val sr = w * 0.045f
                val gap = sr * 2.4f
                val y = box.bottom - w * 0.12f
                val x0 = box.centerX() - (sp.stars - 1) * gap / 2f
                for (k in 0 until sp.stars) Shapes.star(canvas, x0 + k * gap, y, sr, fill)
            }
            if (sp.crown) crown(canvas, box.centerX(), box.bottom - w * 0.14f, w * 0.17f)
        }
        val s = label ?: v.toString()
        text.typeface = Fonts.extra
        text.color = sp?.fg ?: small[v]?.second ?: Colors.WHITE
        text.textSize = w * textRatio(s.length)
        val dy = if (sp != null && (sp.stars > 0 || sp.crown) && label == null) -w * 0.05f else 0f
        canvas.drawText(s, box.centerX(), box.centerY() + dy - (text.descent() + text.ascent()) / 2f, text)
    }

    private fun crown(canvas: Canvas, cx: Float, cy: Float, size: Float) {
        clip.reset()
        val h = size * 0.55f
        clip.moveTo(cx - size / 2f, cy + h / 2f)
        clip.lineTo(cx - size / 2f, cy - h / 2f)
        clip.lineTo(cx - size / 4f, cy)
        clip.lineTo(cx, cy - h / 2f - size * 0.08f)
        clip.lineTo(cx + size / 4f, cy)
        clip.lineTo(cx + size / 2f, cy - h / 2f)
        clip.lineTo(cx + size / 2f, cy + h / 2f)
        clip.close()
        fill.color = Colors.GOLD
        canvas.drawPath(clip, fill)
    }
}

/** Une tuile seule (logo, classement, fêtes). Les grandes tuiles brillent. */
@SuppressLint("ViewConstructor")
class TileView(context: Context, private val sizeDp: Int, var value: Int, private val label: String? = null) : View(context) {
    private val box = RectF()
    private var popStart = 0L

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val s = context.dp(sizeDp)
        setMeasuredDimension(s, s)
    }

    /** Petit gonflement, pour une tuile qui vient d'arriver. */
    fun pop() {
        popStart = SystemClock.uptimeMillis()
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val d = resources.displayMetrics.density
        val now = SystemClock.uptimeMillis()
        val pad = 3f * d
        var scale = 1f
        val t = (now - popStart) / 450f
        if (popStart > 0 && t < 1f) scale = 0.6f + 0.4f * Anim.easeOut(t) + 0.12f * sin(t * PI).toFloat()
        val half = (width / 2f - pad) * scale
        box.set(width / 2f - half, height / 2f - half, width / 2f + half, height / 2f + half)
        Tiles.draw(canvas, box, value, d, now, label)
        if (value >= 2048 || (popStart > 0 && t < 1f)) postInvalidateOnAnimation()
    }
}

object Anim {
    fun easeOut(t: Float): Float {
        val x = t.coerceIn(0f, 1f)
        return 1f - (1f - x) * (1f - x) * (1f - x)
    }

    fun easeInOut(t: Float): Float {
        val x = t.coerceIn(0f, 1f)
        return if (x < 0.5f) 4f * x * x * x else 1f - (-2f * x + 2f).let { it * it * it } / 2f
    }
}
