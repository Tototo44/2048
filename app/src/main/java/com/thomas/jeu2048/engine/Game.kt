package com.thomas.jeu2048.engine

import java.util.Random

enum class Dir { LEFT, RIGHT, UP, DOWN }

enum class Status {
    PLAYING,

    /** Plus aucun coup possible (ou plus de coups dans un défi limité). */
    OVER,

    /** Défi du jour réussi. */
    WON,
}

/** Une tuile qui glisse de la case [from] vers la case [to] (cases numérotées de 0 à 15, ligne par ligne). */
data class Slide(val from: Int, val to: Int, val value: Int)

/** Ce qu'un coup a changé, pour les animations. */
data class MoveResult(
    val slides: List<Slide>,
    /** Cases où deux tuiles viennent de fusionner. */
    val merged: List<Int>,
    /** Case de la nouvelle tuile (ou -1). */
    val spawned: Int,
    val gained: Int,
    /** Plus grosse tuile créée par une fusion pendant ce coup (0 si aucune fusion). */
    val bestMerge: Int,
)

/** La partie juste avant le dernier coup, pour « Annuler ». */
data class Snapshot(val cells: IntArray, val score: Int, val moves: Int, val spawns: Int)

/**
 * Une partie de 2048 sur une grille de 4 × 4.
 * [key] = « free » pour la partie libre, ou la date (2026-12-03) pour un défi du jour.
 * Les nouvelles tuiles dépendent de [seed] et du nombre de tuiles déjà posées :
 * après « Annuler », la même tuile revient (on ne peut pas tricher en relançant le hasard).
 */
class Game(
    val key: String,
    val seed: Long,
    val cells: IntArray = IntArray(16),
    var score: Int = 0,
    var moves: Int = 0,
    var spawns: Int = 0,
    var undoLeft: Int = 1,
    var prev: Snapshot? = null,
    /** Plus grosse tuile spéciale (2048 et plus) déjà fêtée dans cette partie. */
    var celebrated: Int = 0,
    var status: Status = Status.PLAYING,
) {
    companion object {
        const val FREE = "free"

        /** Partie de démonstration (captures d'écran) : jamais gardée. */
        const val DEMO = "demo"
        const val SIZE = 4

        fun start(key: String, seed: Long): Game = Game(key, seed).apply {
            spawn()
            spawn()
        }

        fun decode(s: String): Game? = try {
            val p = s.split("|")
            val prev = p[9].takeIf { it.isNotEmpty() }?.split(";")?.let {
                Snapshot(cellsOf(it[0]), it[1].toInt(), it[2].toInt(), it[3].toInt())
            }
            Game(
                key = p[0],
                seed = p[1].toLong(),
                cells = cellsOf(p[2]),
                score = p[3].toInt(),
                moves = p[4].toInt(),
                spawns = p[5].toInt(),
                undoLeft = p[6].toInt(),
                celebrated = p[7].toInt(),
                status = Status.valueOf(p[8]),
                prev = prev,
            )
        } catch (e: Exception) {
            null
        }

        private fun cellsOf(s: String): IntArray {
            val v = s.split(",").map { it.toInt() }
            require(v.size == 16)
            return v.toIntArray()
        }
    }

    val isDaily get() = key != FREE && key != DEMO
    val maxTile get() = cells.max()
    val canUndo get() = undoLeft > 0 && prev != null

    fun encode(): String {
        val pv = prev?.let { "${it.cells.joinToString(",")};${it.score};${it.moves};${it.spawns}" } ?: ""
        return listOf(key, seed, cells.joinToString(","), score, moves, spawns, undoLeft, celebrated, status.name, pv).joinToString("|")
    }

    /** Pose une tuile (2, ou 4 une fois sur dix) dans une case vide. Renvoie la case, ou -1. */
    fun spawn(): Int {
        val free = (0 until 16).filter { cells[it] == 0 }
        if (free.isEmpty()) return -1
        val rnd = Random(seed * 1_000_003L + spawns * 7_919L + 17L)
        // On « chauffe » le générateur : les premiers tirages de java.util.Random se ressemblent trop.
        rnd.nextInt(); rnd.nextInt()
        val i = free[rnd.nextInt(free.size)]
        cells[i] = if (rnd.nextInt(10) == 0) 4 else 2
        spawns++
        return i
    }

    /** Les 4 cases d'une ligne de jeu, dans l'ordre où les tuiles s'empilent (la première est le bord d'arrivée). */
    private fun line(dir: Dir, k: Int): IntArray = IntArray(SIZE) { j ->
        when (dir) {
            Dir.LEFT -> k * SIZE + j
            Dir.RIGHT -> k * SIZE + (SIZE - 1 - j)
            Dir.UP -> j * SIZE + k
            Dir.DOWN -> (SIZE - 1 - j) * SIZE + k
        }
    }

    /** Joue un coup. Renvoie null si rien ne bouge (le coup ne compte pas). */
    fun move(dir: Dir): MoveResult? {
        if (status != Status.PLAYING) return null
        val before = Snapshot(cells.copyOf(), score, moves, spawns)
        val slides = mutableListOf<Slide>()
        val merged = mutableListOf<Int>()
        var gained = 0
        var bestMerge = 0
        var changed = false
        for (k in 0 until SIZE) {
            val idx = line(dir, k)
            val out = IntArray(SIZE)
            var target = 0
            var mergeable = false // la tuile en « target - 1 » peut encore fusionner
            for (j in 0 until SIZE) {
                val v = cells[idx[j]]
                if (v == 0) continue
                if (mergeable && out[target - 1] == v) {
                    out[target - 1] = v * 2
                    gained += v * 2
                    bestMerge = maxOf(bestMerge, v * 2)
                    merged += idx[target - 1]
                    slides += Slide(idx[j], idx[target - 1], v)
                    mergeable = false
                    changed = true
                } else {
                    out[target] = v
                    slides += Slide(idx[j], idx[target], v)
                    if (j != target) changed = true
                    target++
                    mergeable = true
                }
            }
            for (j in 0 until SIZE) cells[idx[j]] = out[j]
        }
        if (!changed) return null
        prev = before
        score += gained
        moves++
        val spawned = spawn()
        return MoveResult(slides, merged, spawned, gained, bestMerge)
    }

    /** Vrai s'il reste au moins un coup possible. */
    fun canMove(): Boolean {
        for (i in 0 until 16) {
            val v = cells[i]
            if (v == 0) return true
            val r = i / SIZE
            val c = i % SIZE
            if (c < SIZE - 1 && cells[i + 1] == v) return true
            if (r < SIZE - 1 && cells[i + SIZE] == v) return true
        }
        return false
    }

    /** Revient juste avant le dernier coup (une seule fois par partie). */
    fun undo(): Boolean {
        val p = prev ?: return false
        if (undoLeft <= 0) return false
        p.cells.copyInto(cells)
        score = p.score
        moves = p.moves
        spawns = p.spawns
        prev = null
        undoLeft--
        status = Status.PLAYING
        return true
    }

    /** La même partie depuis le début (même hasard, l'annulation revient). */
    fun restart(): Game = start(key, seed)
}
