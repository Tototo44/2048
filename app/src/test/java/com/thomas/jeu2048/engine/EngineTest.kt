package com.thomas.jeu2048.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class EngineTest {

    private fun game(vararg v: Int) = Game("free", 42L, v.copyOf())

    /** Joue un coup puis retire la nouvelle tuile, pour vérifier seulement le glissement. */
    private fun mv(g: Game, d: Dir): MoveResult? = g.move(d)?.also { if (it.spawned >= 0) g.cells[it.spawned] = 0 }

    private fun row(g: Game, r: Int) = (0 until 4).map { g.cells[r * 4 + it] }

    @Test
    fun slidesAndMergesOncePerTile() {
        val g = game(
            2, 2, 2, 2,
            4, 4, 8, 0,
            2, 0, 0, 2,
            0, 0, 0, 0,
        )
        val m = mv(g, Dir.LEFT)!!
        assertEquals(listOf(4, 4, 0, 0), row(g, 0))
        assertEquals(listOf(8, 8, 0, 0), row(g, 1))
        assertEquals(listOf(4, 0, 0, 0), row(g, 2))
        assertEquals(4 + 4 + 8 + 4, m.gained)
        assertEquals(20, g.score)
        assertEquals(1, g.moves)
        assertEquals(4, m.merged.size)
        assertTrue(m.spawned >= 0)
    }

    @Test
    fun rightUpDown() {
        val g = game(
            2, 0, 2, 4,
            0, 0, 0, 0,
            0, 0, 0, 0,
            2, 0, 0, 0,
        )
        mv(g, Dir.RIGHT)
        assertEquals(4, g.cells[2])
        assertEquals(4, g.cells[3])
        val h = game(
            2, 0, 0, 0,
            0, 0, 0, 0,
            2, 0, 0, 0,
            4, 0, 0, 0,
        )
        mv(h, Dir.DOWN)
        assertEquals(4, h.cells[12])
        assertEquals(4, h.cells[8])
        val u = game(
            0, 0, 0, 0,
            0, 0, 0, 8,
            0, 0, 0, 0,
            0, 0, 0, 8,
        )
        mv(u, Dir.UP)
        assertEquals(16, u.cells[3])
    }

    @Test
    fun aMoveThatChangesNothingDoesNotCount() {
        val g = game(
            2, 4, 2, 4,
            0, 0, 0, 0,
            0, 0, 0, 0,
            0, 0, 0, 0,
        )
        assertNull(g.move(Dir.LEFT))
        assertNull(g.move(Dir.UP))
        assertEquals(0, g.moves)
        assertNotNull(g.move(Dir.DOWN))
    }

    @Test
    fun slidesDescribeEveryTile() {
        val g = game(
            0, 2, 0, 2,
            0, 0, 0, 0,
            0, 0, 0, 0,
            0, 0, 0, 0,
        )
        val m = mv(g, Dir.LEFT)!!
        assertEquals(setOf(Slide(1, 0, 2), Slide(3, 0, 2)), m.slides.toSet())
        assertEquals(listOf(0), m.merged)
    }

    @Test
    fun undoOnceAndSameTileComesBack() {
        val g = Game.start("free", 7L)
        var first: MoveResult? = null
        for (d in Dir.values()) {
            first = g.move(d)
            if (first != null) break
        }
        val after = g.cells.copyOf()
        assertTrue(g.canUndo)
        assertTrue(g.undo())
        assertEquals(0, g.moves)
        assertFalse(g.canUndo)
        assertEquals(0, g.undoLeft)
        // Le même coup redonne exactement la même grille (même nouvelle tuile).
        for (d in Dir.values()) if (g.move(d) != null) break
        assertTrue(after.contentEquals(g.cells))
        assertFalse(g.undo())
    }

    @Test
    fun gameOverDetection() {
        val g = game(
            2, 4, 2, 4,
            4, 2, 4, 2,
            2, 4, 2, 4,
            4, 2, 4, 2,
        )
        assertFalse(g.canMove())
        g.cells[15] = 4
        assertTrue(g.canMove())
    }

    @Test
    fun saveAndLoad() {
        val g = Game.start("2026-12-03", 99L)
        for (d in listOf(Dir.LEFT, Dir.UP, Dir.RIGHT, Dir.DOWN)) g.move(d)
        g.celebrated = 2048
        val back = Game.decode(g.encode())!!
        assertEquals(g.encode(), back.encode())
        assertTrue(back.isDaily)
        assertNull(Game.decode("n'importe quoi"))
    }

    @Test
    fun dailyIsTheSameForEveryoneAndChanges() {
        val day = LocalDate.of(2026, 12, 3)
        assertTrue(Daily.newGame(day).cells.contentEquals(Daily.newGame(day).cells))
        var d = LocalDate.of(2026, 1, 1)
        repeat(400) {
            assertNotEquals(Daily.challenge(d), Daily.challenge(d.plusDays(1)))
            d = d.plusDays(1)
        }
    }

    @Test
    fun challengeJudge() {
        val c = Challenge(Kind.TILE_IN_MOVES, tile = 128, maxMoves = 3)
        val g = game(
            64, 64, 0, 0,
            0, 0, 0, 0,
            0, 0, 0, 0,
            0, 0, 0, 0,
        )
        assertEquals(Status.PLAYING, c.judge(g))
        g.move(Dir.LEFT)
        assertEquals(Status.WON, c.judge(g))
        val h = game(2, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0)
        h.moves = 3
        assertEquals(Status.OVER, c.judge(h))
        assertEquals("5 000", Num.fr(5000))
        assertEquals("131 072", Num.fr(131072))
        assertEquals("512", Num.fr(512))
    }

    @Test
    fun calendarStatesAndTrophies() {
        val start = LocalDate.of(2026, 12, 1)
        val done = mutableMapOf<LocalDate, LocalDate>()
        val pr = Progress(start) { done[it] }
        val dec = YearMonth.of(2026, 12)
        for (k in 1..31) done[dec.atDay(k)] = dec.atDay(k)
        assertEquals(Trophy.OR, pr.monthTrophy(dec))
        done[dec.atDay(5)] = dec.atDay(9)
        assertEquals(DayState.IN_MONTH, pr.state(dec.atDay(5)))
        assertEquals(Trophy.ARGENT, pr.monthTrophy(dec))
        done[dec.atDay(6)] = LocalDate.of(2027, 1, 2)
        assertEquals(Trophy.BRONZE, pr.monthTrophy(dec))
        done.remove(dec.atDay(7))
        assertNull(pr.monthTrophy(dec))
    }
}
