package com.thomas.jeu2048

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.thomas.jeu2048.engine.Challenge
import com.thomas.jeu2048.engine.DayState
import com.thomas.jeu2048.engine.Daily
import com.thomas.jeu2048.engine.Dir
import com.thomas.jeu2048.engine.Game
import com.thomas.jeu2048.engine.Kind
import com.thomas.jeu2048.engine.Num
import com.thomas.jeu2048.engine.Status
import com.thomas.jeu2048.engine.Trophy
import java.time.LocalDate
import java.time.YearMonth

/** L'écran de jeu : partie libre ou défi du jour. */
class GameActivity : Activity() {

    companion object {
        private const val EXTRA_DAY = "day"
        private const val EXTRA_NEW = "new"
        private const val EXTRA_FROM_CALENDAR = "from_calendar"
        private const val EXTRA_DEMO = "demo"

        /** Grilles de démonstration pour les captures d'écran (adb shell am start … --es demo big). */
        private val demos = mapOf(
            "merge" to intArrayOf(2, 8, 16, 4, 32, 64, 128, 2, 256, 512, 8, 4, 1024, 1024, 4, 2),
            "big" to intArrayOf(2048, 4096, 8192, 16384, 131072, 65536, 32768, 2, 4, 8, 16, 32, 512, 256, 128, 64),
            "up" to intArrayOf(4096, 4096, 2, 0, 64, 8, 0, 0, 4, 2, 0, 0, 2, 0, 0, 0),
        )

        /** Défi du jour (reprend la partie en cours s'il y en a une). */
        fun daily(ctx: Context, day: LocalDate, fromCalendar: Boolean = false): Intent =
            Intent(ctx, GameActivity::class.java)
                .putExtra(EXTRA_DAY, day.toString())
                .putExtra(EXTRA_FROM_CALENDAR, fromCalendar)

        /** Nouvelle partie libre. */
        fun newFree(ctx: Context): Intent = Intent(ctx, GameActivity::class.java).putExtra(EXTRA_NEW, true)

        /** Reprendre la partie libre en cours (ou en commencer une). */
        fun resumeFree(ctx: Context): Intent = Intent(ctx, GameActivity::class.java)

        fun newSeed(): Long = System.nanoTime() xor (System.currentTimeMillis() shl 20)
    }

    private lateinit var store: Store
    private lateinit var game: Game
    private var challenge: Challenge? = null
    private var day: LocalDate? = null

    private lateinit var screen: FrameLayout
    private lateinit var board: BoardView
    private lateinit var scoreText: TextView
    private lateinit var bestText: TextView
    private lateinit var goalTitle: TextView
    private lateinit var goalBar: ProgressBarView
    private lateinit var goalLeft: TextView
    private lateinit var goalRight: TextView
    private lateinit var undoButton: TextView
    private lateinit var banner: TextView
    private var overlay: View? = null

    private val handler = Handler(Looper.getMainLooper())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Fonts.init(this)
        store = Store(this)
        day = intent.getStringExtra(EXTRA_DAY)?.let { LocalDate.parse(it) }
        challenge = day?.let { Daily.challenge(it) }
        game = loadOrCreate()
        // Une fois ouverte, la partie libre se reprend (et ne recommence pas si l'écran est recréé).
        intent.removeExtra(EXTRA_NEW)
        build()
        board.game = game
        refresh()
        if (game.status != Status.PLAYING) handler.post { showEnd(fresh = false) }
    }

    private fun loadOrCreate(): Game {
        intent.getStringExtra(EXTRA_DEMO)?.let { name ->
            demos[name]?.let { return Game(Game.DEMO, 1L, it.copyOf(), score = 20_480, moves = 312) }
        }
        val d = day
        if (d != null) return store.loadGame(d.toString()) ?: Daily.newGame(d).also { store.saveGame(it) }
        if (!intent.getBooleanExtra(EXTRA_NEW, false)) {
            store.loadGame(Game.FREE)?.let { return it }
        } else {
            store.loadGame(Game.FREE)?.let { store.recordFree(it) }
        }
        return Game.start(Game.FREE, newSeed()).also { store.saveGame(it) }
    }

    // ---------- Construction de l'écran ----------

    private fun build() {
        screen = FrameLayout(this).apply { setBackgroundColor(Colors.BG) }
        val column = vbox().apply { setPadding(dp(16), 0, dp(16), 0) }
        screen.addView(column, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        // Barre du haut.
        val top = FrameLayout(this)
        top.addView(link("‹ Retour") { finish() }, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.START or Gravity.CENTER_VERTICAL))
        val heading = vbox(2).apply { gravity = Gravity.CENTER_HORIZONTAL }
        heading.addView(text(if (day != null) "Défi du jour" else "Partie libre", 17f, Colors.SAGE, Fonts.extra).apply { gravity = Gravity.CENTER }, wrap())
        day?.let { d ->
            heading.addView(text(Fr.longDay(d).replaceFirstChar { it.uppercase() }, 13f, Colors.MUTED, Fonts.medium).apply { gravity = Gravity.CENTER }, wrap())
        }
        top.addView(heading, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER))
        column.addView(top, matchWrap())

        // Les scores (partie libre) ou l'objectif (défi).
        val c = challenge
        if (c == null) {
            val boxes = hbox(10)
            val s = scoreBox("SCORE")
            val b = scoreBox("MEILLEUR")
            scoreText = s.second
            bestText = b.second
            boxes.addView(s.first, weight1())
            boxes.addView(b.first, weight1())
            column.addView(boxes, matchWrap().apply { topMargin = dp(10) })
        } else {
            val goal = vbox(8).apply {
                background = roundRect(Colors.CARD, dpf(18))
                setPadding(dp(16), dp(12), dp(16), dp(12))
            }
            goalTitle = text(c.title, 19f, Colors.FG, Fonts.extra)
            goal.addView(goalTitle, matchWrap())
            goalBar = ProgressBarView(this)
            goal.addView(goalBar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(9)))
            val line = hbox()
            goalLeft = text("", 14f, Colors.MUTED, Fonts.bold).apply { fontFeatureSettings = "tnum" }
            goalRight = text("", 14f, Colors.MUTED, Fonts.bold).apply {
                fontFeatureSettings = "tnum"
                gravity = Gravity.END
            }
            line.addView(goalLeft, weight1())
            line.addView(goalRight, weight1())
            goal.addView(line, matchWrap())
            column.addView(goal, matchWrap().apply { topMargin = dp(10) })
            scoreText = goalLeft
            bestText = goalRight
        }

        // La grille prend toute la place qui reste, toujours carrée.
        board = BoardView(this).apply { onSwipe = { d -> this@GameActivity.onSwipe(d) } }
        val boardBox = FrameLayout(this)
        boardBox.addView(board, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        column.addView(boardBox, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f).apply {
            topMargin = dp(14)
            bottomMargin = dp(14)
        })

        // Boutons du bas.
        val actions = hbox(10)
        undoButton = button("↶ Annuler (1)", primary = false) { onUndo() }
        actions.addView(undoButton, weight1())
        actions.addView(button(if (day != null) "Recommencer" else "Nouvelle partie") { askRestart() }, weight1())
        column.addView(actions, matchWrap())

        // Bandeau doré pour 4096, 8192… (apparaît au milieu de la grille).
        banner = text("", 16f, Colors.GOLD_DEEP, Fonts.extra).apply {
            gravity = Gravity.CENTER
            background = roundRect(Colors.GOLD_SOFT, dpf(99), Colors.GOLD, dp(2))
            setPadding(dp(18), dp(10), dp(18), dp(10))
            alpha = 0f
            visibility = View.GONE
        }
        boardBox.addView(banner, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER))

        setContentView(screen)
        edgeToEdge(column)
    }

    private fun scoreBox(title: String): Pair<LinearLayout, TextView> {
        val b = vbox(2).apply {
            gravity = Gravity.CENTER_HORIZONTAL
            background = roundRect(Colors.CARD, dpf(16))
            setPadding(dp(10), dp(8), dp(10), dp(8))
        }
        b.addView(label(title, Colors.MUTED), wrap())
        val v = text("0", 22f, Colors.FG, Fonts.extra).apply { fontFeatureSettings = "tnum" }
        b.addView(v, wrap())
        return b to v
    }

    // ---------- Jouer ----------

    private fun onSwipe(dir: Dir) {
        if (overlay != null || game.status != Status.PLAYING) return
        val r = game.move(dir) ?: return
        board.play(r)

        // Les tuiles de 2048 et plus : éclat (dans la grille) et vibration.
        if (r.bestMerge >= 2048) {
            Buzz.big(this)
            store.noteTile(r.bestMerge)
            if (r.bestMerge > game.celebrated) {
                game.celebrated = r.bestMerge
                if (r.bestMerge == 2048 && challenge == null) {
                    handler.postDelayed({ showBravo2048() }, 700L)
                } else if (r.bestMerge > 2048) {
                    showBanner("${Num.fr(r.bestMerge)} : ${Tiles.special(r.bestMerge)?.name ?: ""} !")
                }
            }
        }

        val c = challenge
        game.status = c?.judge(game) ?: if (game.canMove()) Status.PLAYING else Status.OVER
        refresh()
        if (game.status != Status.PLAYING) {
            handler.postDelayed({ showEnd(fresh = true) }, if (game.status == Status.WON) 900L else 600L)
        }
    }

    private fun onUndo() {
        if (!game.canUndo) return
        hideOverlay()
        game.undo()
        board.reset()
        refresh()
    }

    private fun askRestart() {
        if (game.moves == 0 && game.status == Status.PLAYING) return
        if (game.status != Status.PLAYING || overlay != null) {
            restartNow()
            return
        }
        val msg = if (day != null) "Le défi recommence depuis le début, avec les mêmes tuiles."
        else "La partie en cours s'arrête. Son score compte dans tes meilleures parties."
        AlertDialog.Builder(this, android.R.style.Theme_Material_Light_Dialog_Alert)
            .setTitle(if (day != null) "Recommencer le défi ?" else "Nouvelle partie ?")
            .setMessage(msg)
            .setPositiveButton("Oui") { _, _ -> restartNow() }
            .setNegativeButton("Non", null)
            .show()
    }

    private fun restartNow() {
        hideOverlay()
        game = if (day != null) game.restart() else {
            store.recordFree(game)
            Game.start(Game.FREE, newSeed())
        }
        board.game = game
        refresh()
    }

    private fun refresh() {
        val c = challenge
        if (c == null) {
            scoreText.text = Num.fr(game.score)
            bestText.text = Num.fr(maxOf(store.best(), game.score))
        } else {
            goalBar.progress = c.progress(game)
            goalLeft.text = when (c.kind) {
                Kind.SCORE -> "${Num.fr(game.score)} / ${Num.fr(c.score)}"
                else -> "Plus grosse tuile : ${game.maxTile}"
            }
            goalRight.text = if (c.kind == Kind.TILE_IN_MOVES) "Coups : ${game.moves} / ${c.maxMoves}" else "Coups : ${game.moves}"
            goalRight.setTextColor(if (c.kind == Kind.TILE_IN_MOVES && c.maxMoves - game.moves <= 10) Colors.ERROR else Colors.MUTED)
        }
        undoButton.text = "↶ Annuler (${game.undoLeft})"
        undoButton.alpha = if (game.canUndo) 1f else 0.45f
        if (game.status == Status.WON) store.clearGame(game.key) else store.saveGame(game)
    }

    // ---------- Fêtes ----------

    private fun showBanner(message: String) {
        banner.text = message
        banner.visibility = View.VISIBLE
        banner.animate().cancel()
        banner.alpha = 0f
        banner.translationY = -dpf(10)
        banner.animate().alpha(1f).translationY(0f).setDuration(260L).start()
        handler.removeCallbacks(hideBanner)
        handler.postDelayed(hideBanner, 2200L)
    }

    private val hideBanner = Runnable {
        banner.animate().alpha(0f).setDuration(400L).withEndAction { banner.visibility = View.GONE }.start()
    }

    private fun showBravo2048() {
        if (overlay != null || game.status != Status.PLAYING) return
        val tile = TileView(this, 110, 2048)
        showOverlay(
            hero = tile,
            title = "Bravo !",
            lines = listOf("Tu as fait 2048.", "Tu peux continuer vers 4096, 8192…"),
            primary = "Continuer" to { hideOverlay() },
            secondary = null,
            gold = true,
        )
        tile.pop()
    }

    /** Fin de partie : défi réussi, défi raté, ou partie libre bloquée. [fresh] = vrai juste après le dernier coup. */
    private fun showEnd(fresh: Boolean) {
        if (overlay != null) return
        val d = day
        val c = challenge
        when {
            d != null && c != null && game.status == Status.WON -> challengeWon(d, fresh)
            d != null -> {
                val why = if (c?.kind == Kind.TILE_IN_MOVES && game.moves >= c.maxMoves) "Tu as utilisé tes ${c.maxMoves} coups." else "Plus aucun coup possible."
                val lines = mutableListOf(why, "Tu peux recommencer le défi autant de fois que tu veux.")
                if (game.canUndo) lines += "Ou annule le dernier coup pour tenter autre chose."
                showOverlay(
                    hero = null,
                    title = "Défi raté",
                    lines = lines,
                    primary = "Recommencer" to { restartNow() },
                    secondary = if (game.canUndo) "↶ Annuler le dernier coup" to { onUndo() } else "Retour" to { finish() },
                )
            }
            else -> {
                val rank = store.recordFree(game)
                val lines = mutableListOf("Score ${Num.fr(game.score)} · plus grosse tuile ${Num.fr(game.maxTile)}")
                if (rank != null && fresh) lines += if (rank == 1) "Nouveau meilleur score !" else "${rank}e meilleure partie !"
                if (game.canUndo) lines += "Tu peux encore annuler le dernier coup."
                showOverlay(
                    hero = null,
                    title = "Plus de coup possible",
                    lines = lines,
                    primary = "Rejouer" to { restartNow() },
                    secondary = if (game.canUndo) "↶ Annuler le dernier coup" to { onUndo() } else "Voir le classement" to {
                        startActivity(Intent(this, ScoresActivity::class.java))
                    },
                )
            }
        }
    }

    private fun challengeWon(d: LocalDate, fresh: Boolean) {
        val month = YearMonth.from(d)
        val before = store.progress
        val monthBefore = before.monthTrophy(month)
        val yearBefore = before.yearTrophy(d.year)
        store.markDone(d, LocalDate.now(), game)
        store.noteTile(game.maxTile)
        store.clearGame(game.key)
        val after = store.progress
        val lines = mutableListOf("Défi réussi en ${game.moves} coups.")
        lines += when (after.state(d)) {
            DayState.SAME_DAY -> "Réussi le jour même : la pastille a son étoile."
            DayState.IN_MONTH -> "Rattrapé dans le mois."
            else -> "Rattrapé après la fin du mois."
        }
        var cup: Trophy? = null
        var yearCup = false
        val monthNow = after.monthTrophy(month)
        if (monthBefore == null && monthNow != null) {
            cup = monthNow
            lines += "Tu gagnes le trophée ${monthNow.label} ${Fr.ofMonth(month)} ${month.year} !"
        }
        val yearNow = after.yearTrophy(d.year)
        if (yearBefore == null && yearNow != null) {
            cup = yearNow
            yearCup = true
            lines += "Et le grand trophée ${yearNow.label} de l'année ${d.year} !"
        }
        if (fresh) {
            Buzz.win(this)
            val best = (0 until 16).maxByOrNull { game.cells[it] } ?: 0
            board.flash(best)
        }
        val hero: View = if (cup != null) CupView(this, 72).apply { color = cup.color(); star = yearCup }
        else TileView(this, 84, game.maxTile).also { it.pop() }
        val fromCalendar = intent.getBooleanExtra(EXTRA_FROM_CALENDAR, false)
        showOverlay(
            hero = hero,
            title = "Bravo !",
            lines = lines,
            primary = "Voir le calendrier" to {
                if (!fromCalendar) startActivity(CalendarActivity.open(this, month))
                finish()
            },
            secondary = "Accueil" to { finish() },
            gold = true,
        )
    }

    private fun showOverlay(
        hero: View?,
        title: String,
        lines: List<String>,
        primary: Pair<String, () -> Unit>,
        secondary: Pair<String, () -> Unit>?,
        gold: Boolean = false,
    ) {
        hideOverlay()
        val dim = FrameLayout(this).apply {
            setBackgroundColor(0x992C3A33.toInt())
            isClickable = true
        }
        val box = card().apply { gravity = Gravity.CENTER_HORIZONTAL }
        if (hero != null) box.addView(hero, wrap())
        box.addView(text(title, 26f, Colors.FG, Fonts.extra).apply { gravity = Gravity.CENTER }, matchWrap())
        lines.forEach { line ->
            box.addView(text(line, 16f, Colors.MUTED, Fonts.medium).apply { gravity = Gravity.CENTER }, matchWrap())
        }
        val main = button(primary.first) { primary.second() }
        if (gold) {
            main.background = roundRect(Colors.GOLD, dpf(16))
            main.setTextColor(Colors.GOLD_DEEP)
        }
        box.addView(main, matchWrap().apply { topMargin = dp(8) })
        if (secondary != null) box.addView(button(secondary.first, primary = false) { secondary.second() }, matchWrap())
        dim.addView(box, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER).apply {
            leftMargin = dp(24)
            rightMargin = dp(24)
        })
        screen.addView(dim, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        dim.alpha = 0f
        dim.animate().alpha(1f).setDuration(220L).start()
        overlay = dim
    }

    private fun hideOverlay() {
        overlay?.let { screen.removeView(it) }
        overlay = null
    }

    // Les flèches d'un clavier (ou d'une manette) marchent aussi.
    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        val dir = when (keyCode) {
            KeyEvent.KEYCODE_DPAD_LEFT -> Dir.LEFT
            KeyEvent.KEYCODE_DPAD_RIGHT -> Dir.RIGHT
            KeyEvent.KEYCODE_DPAD_UP -> Dir.UP
            KeyEvent.KEYCODE_DPAD_DOWN -> Dir.DOWN
            else -> return super.onKeyDown(keyCode, event)
        }
        onSwipe(dir)
        return true
    }

    override fun onPause() {
        super.onPause()
        if (game.status != Status.WON) store.saveGame(game)
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }
}

/** Barre de progression arrondie (objectif du défi). */
class ProgressBarView(context: Context) : View(context) {
    var progress = 0f
        set(value) {
            field = value
            invalidate()
        }
    private val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
    private val r = android.graphics.RectF()

    override fun onDraw(canvas: android.graphics.Canvas) {
        val h = height.toFloat()
        paint.color = Colors.STRIPE
        r.set(0f, 0f, width.toFloat(), h)
        canvas.drawRoundRect(r, h / 2f, h / 2f, paint)
        if (progress > 0f) {
            paint.color = if (progress >= 1f) Colors.GOLD else Colors.SAGE
            r.set(0f, 0f, maxOf(h, width * progress.coerceIn(0f, 1f)), h)
            canvas.drawRoundRect(r, h / 2f, h / 2f, paint)
        }
    }
}
