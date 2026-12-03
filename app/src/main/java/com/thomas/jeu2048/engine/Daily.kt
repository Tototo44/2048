package com.thomas.jeu2048.engine

import java.time.LocalDate
import java.time.YearMonth

/** État d'une pastille du calendrier. */
enum class DayState {
    /** Pas encore réussie. */
    TODO,

    /** Réussie le jour même. */
    SAME_DAY,

    /** Rattrapée plus tard, mais dans le même mois. */
    IN_MONTH,

    /** Rattrapée après la fin du mois. */
    LATE,
}

/** Les trois trophées, du meilleur au moins bon. */
enum class Trophy(val label: String) {
    OR("Or"), ARGENT("Argent"), BRONZE("Bronze");
}

/** Les trois sortes de défi. */
enum class Kind { TILE, SCORE, TILE_IN_MOVES }

/** Le défi d'un jour : atteindre une tuile, faire un score, ou atteindre une tuile en un nombre de coups limité. */
data class Challenge(val kind: Kind, val tile: Int = 0, val score: Int = 0, val maxMoves: Int = 0) {

    /** « Atteins la tuile 512 » */
    val title: String
        get() = when (kind) {
            Kind.TILE -> "Atteins la tuile $tile"
            Kind.SCORE -> "Fais ${Num.fr(score)} points"
            Kind.TILE_IN_MOVES -> "Atteins $tile en $maxMoves coups"
        }

    fun reached(g: Game): Boolean = when (kind) {
        Kind.TILE, Kind.TILE_IN_MOVES -> g.maxTile >= tile
        Kind.SCORE -> g.score >= score
    }

    /** Où en est la partie, de 0 à 1 (pour la barre de progression). */
    fun progress(g: Game): Float = when (kind) {
        Kind.TILE, Kind.TILE_IN_MOVES -> {
            // On compte en « paliers » : 2, 4, 8… jusqu'à la tuile visée.
            val steps = Integer.numberOfTrailingZeros(tile).toFloat()
            (Integer.numberOfTrailingZeros(g.maxTile.coerceAtLeast(1)) / steps).coerceIn(0f, 1f)
        }
        Kind.SCORE -> (g.score.toFloat() / score).coerceIn(0f, 1f)
    }

    /** Après un coup : la partie est-elle gagnée, perdue, ou continue-t-elle ? */
    fun judge(g: Game): Status = when {
        reached(g) -> Status.WON
        !g.canMove() -> Status.OVER
        kind == Kind.TILE_IN_MOVES && g.moves >= maxMoves -> Status.OVER
        else -> Status.PLAYING
    }
}

/** Le défi du jour : même date = même défi et mêmes tuiles. */
object Daily {
    private val variants = listOf(
        Challenge(Kind.TILE, tile = 512),
        Challenge(Kind.SCORE, score = 5000),
        Challenge(Kind.TILE_IN_MOVES, tile = 256, maxMoves = 170),
        Challenge(Kind.SCORE, score = 4000),
        Challenge(Kind.TILE_IN_MOVES, tile = 128, maxMoves = 85),
    )

    fun seed(day: LocalDate): Long =
        (day.year * 10_000L + day.monthValue * 100L + day.dayOfMonth) * 1_000_003L + 7_919L

    /** Le défi change chaque jour, sans jamais revenir deux jours de suite. */
    fun challenge(day: LocalDate): Challenge {
        val n = day.toEpochDay()
        // Ordre mélangé sur 5 jours, puis décalé chaque semaine de 5 jours.
        val order = intArrayOf(0, 2, 1, 4, 3)
        return variants[order[Math.floorMod(n + Math.floorDiv(n, 5L) * 2, 5L).toInt()]]
    }

    fun newGame(day: LocalDate): Game = Game.start(day.toString(), seed(day))
}

/** Les nombres à la française : 21 560. */
object Num {
    fun fr(n: Int): String {
        val s = n.toString()
        val sb = StringBuilder()
        s.forEachIndexed { k, c ->
            if (k > 0 && (s.length - k) % 3 == 0) sb.append('\u202F')
            sb.append(c)
        }
        return sb.toString()
    }
}

/**
 * Le calendrier et les trophées.
 * [start] = premier jour jouable (le 1er du mois où l'appli a été installée).
 * [doneOn] = pour une date de grille, le jour où elle a été réussie (ou null).
 */
class Progress(
    val start: LocalDate,
    private val doneOn: (LocalDate) -> LocalDate?,
) {
    fun isPlayable(day: LocalDate, today: LocalDate) = !day.isBefore(start) && !day.isAfter(today)

    fun state(day: LocalDate): DayState {
        val done = doneOn(day) ?: return DayState.TODO
        return when {
            !done.isAfter(day) -> DayState.SAME_DAY
            YearMonth.from(done) == YearMonth.from(day) -> DayState.IN_MONTH
            else -> DayState.LATE
        }
    }

    private fun days(month: YearMonth): List<LocalDate> = (1..month.lengthOfMonth()).map { month.atDay(it) }

    /** Le trophée gagné pour ce mois, ou null si le mois n'est pas complet. */
    fun monthTrophy(month: YearMonth): Trophy? {
        if (month.atEndOfMonth().isBefore(start)) return null
        val states = days(month).map { state(it) }
        return when {
            states.any { it == DayState.TODO } -> null
            states.all { it == DayState.SAME_DAY } -> Trophy.OR
            states.none { it == DayState.LATE } -> Trophy.ARGENT
            else -> Trophy.BRONZE
        }
    }

    /** Le meilleur trophée encore possible pour ce mois (null si plus aucun n'est possible). */
    fun bestPossible(month: YearMonth, today: LocalDate): Trophy? {
        monthTrophy(month)?.let { return it }
        if (month.atEndOfMonth().isBefore(start)) return null
        val past = days(month).filter { it.isBefore(today) }
        return when {
            YearMonth.from(today).isAfter(month) -> Trophy.BRONZE
            past.all { state(it) == DayState.SAME_DAY } -> Trophy.OR
            else -> Trophy.ARGENT
        }
    }

    /** Nombre de défis réussis dans le mois. */
    fun doneCount(month: YearMonth): Int = days(month).count { state(it) != DayState.TODO }

    /** Le grand trophée de l'année : il faut les 12 mois, et il prend le niveau du moins bon. */
    fun yearTrophy(year: Int): Trophy? {
        val months = (1..12).map { monthTrophy(YearMonth.of(year, it)) ?: return null }
        return months.maxByOrNull { it.ordinal }
    }

    fun monthsDone(year: Int): Int = (1..12).count { monthTrophy(YearMonth.of(year, it)) != null }
}
