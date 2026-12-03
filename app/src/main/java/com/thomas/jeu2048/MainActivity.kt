package com.thomas.jeu2048

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import com.thomas.jeu2048.engine.DayState
import com.thomas.jeu2048.engine.Daily
import com.thomas.jeu2048.engine.Game
import com.thomas.jeu2048.engine.Num
import com.thomas.jeu2048.engine.Status
import java.time.LocalDate
import java.time.YearMonth

/** L'accueil : le défi du jour, la partie libre, et les raccourcis. */
class MainActivity : Activity() {

    private lateinit var store: Store
    private lateinit var column: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Fonts.init(this)
        store = Store(this)
        val scroll = ScrollView(this).apply { setBackgroundColor(Colors.BG) }
        column = vbox(16).apply { setPadding(dp(16), 0, dp(16), 0) }
        scroll.addView(column)
        setContentView(scroll)
        edgeToEdge(column, extraTop = 24)
        openFromShortcut()
    }

    /** Pour les captures d'écran : « --es open game|calendar|trophies|scores » ouvre directement un écran. */
    private fun openFromShortcut() {
        val target = when (intent.getStringExtra("open")) {
            "game" -> GameActivity::class.java
            "calendar" -> CalendarActivity::class.java
            "trophies" -> TrophiesActivity::class.java
            "scores" -> ScoresActivity::class.java
            else -> return
        }
        val extras = intent.extras ?: Bundle()
        extras.remove("open")
        intent.removeExtra("open")
        startActivity(Intent(this, target).putExtras(extras))
    }

    override fun onResume() {
        super.onResume()
        render()
    }

    private fun render() {
        column.removeAllViews()
        val today = LocalDate.now()
        val pr = store.progress

        // Le logo : quatre tuiles 2, 0, 4, 8 (la dernière en or).
        val logo = hbox(6).apply { gravity = Gravity.CENTER }
        listOf(2 to "2", 4 to "0", 8 to "4", 2048 to "8").forEach { (v, l) -> logo.addView(TileView(this, 58, v, l), wrap()) }
        column.addView(logo, matchWrap().apply { topMargin = dp(4) })
        column.addView(text("Glisse, fusionne, monte jusqu'à l'or", 15f, Colors.MUTED, Fonts.bold).apply { gravity = Gravity.CENTER }, matchWrap())

        // Le défi du jour, sur une carte verte.
        val c = Daily.challenge(today)
        val daily = vbox(10).apply {
            background = roundRect(Colors.SAGE, dpf(20))
            setPadding(dp(18), dp(16), dp(18), dp(16))
        }
        daily.addView(label("DÉFI DU JOUR · ${Fr.longDay(today).uppercase()}", 0xE6FFFFFF.toInt()), wrap())
        daily.addView(text(c.title, 22f, Colors.WHITE, Fonts.extra), matchWrap())
        val state = pr.state(today)
        val saved = store.loadGame(today.toString())
        val sub = 0xD9FFFFFF.toInt()
        when {
            state != DayState.TODO -> {
                daily.addView(text("Réussi en ${store.doneMoves(today)} coups. La pastille du jour a son étoile.", 15f, sub, Fonts.medium), matchWrap())
                daily.addView(whiteButton("Voir le calendrier") { startActivity(CalendarActivity.open(this)) }, matchWrap())
            }
            saved != null && saved.moves > 0 && saved.status == Status.PLAYING -> {
                daily.addView(text("Partie en cours : ${Num.fr(saved.score)} points, ${saved.moves} coups.", 15f, sub, Fonts.medium), matchWrap())
                daily.addView(whiteButton("Reprendre") { startActivity(GameActivity.daily(this, today)) }, matchWrap())
            }
            else -> {
                val msg = if (saved != null && saved.status == Status.OVER) "Raté pour l'instant : tu peux le recommencer autant que tu veux."
                else "Réussis-le aujourd'hui pour gagner l'étoile."
                daily.addView(text(msg, 15f, sub, Fonts.medium), matchWrap())
                daily.addView(whiteButton("Jouer") {
                    if (saved != null && saved.status == Status.OVER) store.clearGame(today.toString())
                    startActivity(GameActivity.daily(this, today))
                }, matchWrap())
            }
        }
        // Le mois en cours, en une ligne.
        val month = YearMonth.from(today)
        val monthLine = hbox(12).apply {
            isClickable = true
            isFocusable = true
            setOnClickListener { startActivity(CalendarActivity.open(this@MainActivity)) }
        }
        val won = pr.monthTrophy(month)
        val best = won ?: pr.bestPossible(month, today)
        monthLine.addView(CupView(this, 30).apply { color = if (won != null) won.color() else 0x80FFFFFF.toInt() }, wrap())
        val monthText = if (won != null) "${Fr.month(month)} : trophée ${won.label} gagné !"
        else "${Fr.month(month)} : ${pr.doneCount(month)} / ${month.lengthOfMonth()}, trophée visé ${best?.label ?: "—"}"
        monthLine.addView(text(monthText, 14f, sub, Fonts.bold), weight1())
        daily.addView(monthLine, matchWrap())
        column.addView(daily, matchWrap())

        // La partie libre.
        val free = card()
        free.addView(label("PARTIE LIBRE"), wrap())
        val freeSaved = store.loadGame(Game.FREE)?.takeIf { it.status == Status.PLAYING && it.moves > 0 }
        val bestScore = store.best()
        if (freeSaved != null) {
            free.addView(text("Score ${Num.fr(freeSaved.score)} · meilleur ${Num.fr(maxOf(bestScore, freeSaved.score))}", 15f, Colors.MUTED, Fonts.bold), matchWrap())
            free.addView(button("Continuer la partie") { startActivity(GameActivity.resumeFree(this)) }, matchWrap())
            free.addView(button("Nouvelle partie", primary = false) { confirmNew() }, matchWrap())
        } else {
            free.addView(text(if (bestScore > 0) "Meilleur score : ${Num.fr(bestScore)}" else "Une partie sans limite, pour viser le meilleur score.", 15f, Colors.MUTED, Fonts.bold), matchWrap())
            free.addView(button("Nouvelle partie") { startActivity(GameActivity.newFree(this)) }, matchWrap())
        }
        column.addView(free, matchWrap())

        // Les raccourcis.
        val row = hbox(10)
        row.addView(shortcut(ImageView(this).apply { setImageResource(R.drawable.ic_calendar) }, "Calendrier") {
            startActivity(CalendarActivity.open(this))
        }, weight1())
        row.addView(shortcut(CupView(this, 28).apply { color = Colors.SAGE }, "Trophées") {
            startActivity(Intent(this, TrophiesActivity::class.java))
        }, weight1())
        row.addView(shortcut(ImageView(this).apply { setImageResource(R.drawable.ic_scores) }, "Scores") {
            startActivity(Intent(this, ScoresActivity::class.java))
        }, weight1())
        column.addView(row, matchWrap())
    }

    private fun shortcut(icon: View, name: String, onClick: () -> Unit): LinearLayout = vbox(6).apply {
        gravity = Gravity.CENTER_HORIZONTAL
        background = roundRect(Colors.CARD, dpf(16))
        setPadding(dp(6), dp(14), dp(6), dp(12))
        isClickable = true
        isFocusable = true
        setOnClickListener { onClick() }
        addView(icon, LinearLayout.LayoutParams(dp(28), dp(28)))
        addView(text(name, 14f, Colors.SAGE, Fonts.extra).apply { gravity = Gravity.CENTER }, wrap())
    }

    private fun confirmNew() {
        AlertDialog.Builder(this, android.R.style.Theme_Material_Light_Dialog_Alert)
            .setTitle("Nouvelle partie ?")
            .setMessage("La partie en cours s'arrête. Son score compte dans tes meilleures parties.")
            .setPositiveButton("Oui") { _, _ -> startActivity(GameActivity.newFree(this)) }
            .setNegativeButton("Non", null)
            .show()
    }
}
