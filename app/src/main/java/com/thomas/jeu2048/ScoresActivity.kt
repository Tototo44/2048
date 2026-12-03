package com.thomas.jeu2048

import android.app.Activity
import android.os.Bundle
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.ScrollView
import com.thomas.jeu2048.engine.Num

/** Les 10 meilleures parties libres. */
class ScoresActivity : Activity() {

    private lateinit var store: Store
    private lateinit var list: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Fonts.init(this)
        store = Store(this)
        val scroll = ScrollView(this).apply { setBackgroundColor(Colors.BG) }
        val column = vbox(14).apply { setPadding(dp(16), 0, dp(16), 0) }
        scroll.addView(column)
        column.addView(link("‹ Retour") { finish() }, wrap())
        column.addView(text("Mes 10 meilleures parties", 24f, Colors.FG, Fonts.extra), wrap())
        list = vbox(8)
        column.addView(list, matchWrap())
        column.addView(text("Seules les parties libres comptent ici. La dernière partie notée est entourée de doré.", 13f, Colors.MUTED, Fonts.medium), matchWrap())
        setContentView(scroll)
        edgeToEdge(column)
    }

    override fun onResume() {
        super.onResume()
        render()
    }

    private fun render() {
        list.removeAllViews()
        val top = store.top()
        if (top.isEmpty()) {
            list.addView(card().apply {
                addView(text("Pas encore de partie terminée. Joue une partie libre : son score viendra se ranger ici.", 15f, Colors.MUTED, Fonts.medium), matchWrap())
            }, matchWrap())
            return
        }
        val last = store.lastId
        top.forEachIndexed { k, e ->
            val row = hbox(12).apply {
                background = if (e.id == last) roundRect(Colors.CARD, dpf(14), Colors.GOLD, dp(2)) else roundRect(Colors.CARD, dpf(14))
                setPadding(dp(14), dp(8), dp(10), dp(8))
            }
            row.addView(text("${k + 1}", 15f, Colors.MUTED, Fonts.extra).apply {
                minWidth = dp(22)
                fontFeatureSettings = "tnum"
            }, wrap())
            row.addView(text(Num.fr(e.score), 18f, Colors.FG, Fonts.extra).apply { fontFeatureSettings = "tnum" }, weight1())
            row.addView(text(Fr.shortDate(e.date), 13f, Colors.MUTED, Fonts.medium).apply { gravity = Gravity.END }, wrap())
            row.addView(TileView(this, 40, e.maxTile), wrap())
            list.addView(row, matchWrap())
        }
    }
}
