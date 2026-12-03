package com.thomas.jeu2048

import android.content.Context
import com.thomas.jeu2048.engine.Game
import com.thomas.jeu2048.engine.Progress
import java.time.LocalDate

/** Une partie libre du classement. [id] = le numéro de la partie (pour ne pas la compter deux fois). */
data class Entry(val id: Long, val score: Int, val maxTile: Int, val date: LocalDate)

/** Tout ce que l'appli garde en mémoire sur le téléphone. */
class Store(ctx: Context) {
    private val p = ctx.applicationContext.getSharedPreferences("jeu2048", Context.MODE_PRIVATE)

    /** Le calendrier commence au 1er du mois où l'appli a été ouverte pour la première fois. */
    val start: LocalDate
        get() {
            p.getString("start", null)?.let { return LocalDate.parse(it) }
            val first = LocalDate.now().withDayOfMonth(1)
            p.edit().putString("start", first.toString()).apply()
            return first
        }

    val progress: Progress get() = Progress(start) { doneOn(it) }

    // ---------- Défis du jour ----------

    /** Le jour où le défi du jour [day] a été réussi (ou null). */
    fun doneOn(day: LocalDate): LocalDate? = p.getString("done:$day", null)?.let { LocalDate.parse(it) }

    /** Score et coups de la réussite. */
    fun doneScore(day: LocalDate): Int = p.getInt("dscore:$day", 0)
    fun doneMoves(day: LocalDate): Int = p.getInt("dmoves:$day", 0)

    /** Note le défi comme réussi (la première réussite compte). */
    fun markDone(day: LocalDate, on: LocalDate, g: Game) {
        if (doneOn(day) != null) return
        p.edit().putString("done:$day", on.toString())
            .putInt("dscore:$day", g.score)
            .putInt("dmoves:$day", g.moves)
            .putInt("dtotal", challengesDone() + 1)
            .apply()
    }

    fun challengesDone(): Int = p.getInt("dtotal", 0)

    // ---------- Parties gardées ----------

    fun saveGame(g: Game) {
        if (g.key == Game.DEMO) return
        p.edit().putString("game:${g.key}", g.encode()).apply()
    }

    fun loadGame(key: String): Game? = p.getString("game:$key", null)?.let { Game.decode(it) }

    fun clearGame(key: String) {
        p.edit().remove("game:$key").apply()
    }

    // ---------- Classement des parties libres ----------

    /** Les 10 meilleures parties libres, de la meilleure à la moins bonne. */
    fun top(): List<Entry> = (p.getString("top", "") ?: "").split(";").mapNotNull { s ->
        val f = s.split(",")
        if (f.size != 4) null else try {
            Entry(f[0].toLong(), f[1].toInt(), f[2].toInt(), LocalDate.parse(f[3]))
        } catch (e: Exception) {
            null
        }
    }

    /** Le numéro de la dernière partie notée (entourée de doré dans le classement). */
    val lastId: Long get() = p.getLong("last", 0L)

    /** Meilleur score de tous les temps (parties libres). */
    fun best(): Int = maxOf(p.getInt("best", 0), top().maxOfOrNull { it.score } ?: 0)

    /** Plus grosse tuile jamais faite (parties libres et défis). */
    fun biggestTile(): Int = p.getInt("biggest", 0)

    fun noteTile(v: Int) {
        if (v > biggestTile()) p.edit().putInt("biggest", v).apply()
    }

    /**
     * Note une partie libre terminée (ou abandonnée pour une nouvelle).
     * Si elle était déjà notée (par exemple avant un « Annuler »), on garde son meilleur score.
     * Renvoie sa place dans le classement (1 à 10), ou null si elle n'y entre pas.
     */
    fun recordFree(g: Game): Int? {
        if (g.key != Game.FREE || g.score <= 0) return null
        val id = g.seed
        val old = top().firstOrNull { it.id == id }
        val entry = Entry(id, maxOf(g.score, old?.score ?: 0), maxOf(g.maxTile, old?.maxTile ?: 0), LocalDate.now())
        val list = (top().filter { it.id != id } + entry).sortedByDescending { it.score }.take(10)
        p.edit()
            .putString("top", list.joinToString(";") { "${it.id},${it.score},${it.maxTile},${it.date}" })
            .putLong("last", id)
            .putInt("best", maxOf(p.getInt("best", 0), entry.score))
            .apply()
        noteTile(g.maxTile)
        val rank = list.indexOfFirst { it.id == id }
        return if (rank >= 0) rank + 1 else null
    }
}
