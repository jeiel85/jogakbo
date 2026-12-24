package com.jeiel85.jogakbo

import com.jeiel85.jogakbo.core.Cloth
import com.jeiel85.jogakbo.core.Sewing
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.abs
import kotlin.random.Random

class CoreTest {
    private val cloths = (1..150).map { Cloth(it) }
    private fun home(c: Cloth) = c.patches.map { p -> p.cells.map { p.homeX + it % p.bw + (p.homeY + it / p.bw) * c.w } }
    private fun sewnHome(c: Cloth) = Sewing(c, c.patches.joinToString(";") { "${it.homeX},${it.homeY}" })
    private fun near(c: Cloth, a: Int, b: Int) = abs(a % c.w - b % c.w) + abs(a / c.w - b / c.w) == 1

    @Test fun `every cloth is cut into patches that cover it exactly once`() = cloths.forEach { c ->
        val all = home(c)
        assertEquals("cloth ${c.number}", (0 until c.w * c.h).toList(), all.flatten().sorted())
        for ((i, cells) in all.withIndex()) {
            assertTrue("cloth ${c.number} patch $i has ${cells.size}", cells.size in 2..8)
            // Every patch is one piece.
            val seen = hashSetOf(cells[0]); var grew = true
            while (grew) grew = cells.filter { it !in seen && seen.any { s -> near(c, s, it) } }.also { seen += it }.isNotEmpty()
            assertEquals("cloth ${c.number} patch $i", cells.size, seen.size)
            assertTrue(c.patches[i].let { p -> p.cells.any { it % p.bw == 0 } && p.cells.any { it < p.bw } })
        }
        assertTrue("cloth ${c.number}", c.patches.size >= 3)
    }

    @Test fun `a cloth is the same every time and later ones are bigger`() {
        for (n in listOf(1, 8, 30)) assertEquals(home(Cloth(n)), home(Cloth(n)))
        assertEquals(16, cloths[0].w * cloths[0].h); assertEquals(42, cloths.last().w * cloths.last().h)
        assertTrue(cloths.zipWithNext().all { (a, b) -> a.w * a.h <= b.w * b.h })
    }

    @Test fun `patches that touch have different dyes`() = cloths.forEach { c ->
        val all = home(c)
        for (i in all.indices) for (j in 0 until i) if (all[i].any { a -> all[j].any { b -> near(c, a, b) } })
            assertNotEquals("cloth ${c.number} patches $j and $i", c.patches[j].dye, c.patches[i].dye)
        assertTrue(c.patches.all { it.dye in 0 until Cloth.DYES })
    }

    @Test fun `a patch is sewn only where it fits and can be taken back`() {
        val c = cloths[4]; val s = Sewing(c); val p = c.patches[0]; val q = c.patches[1]
        assertTrue(s.place(0, p.homeX, p.homeY)); assertFalse(s.place(0, p.homeX, p.homeY)); assertEquals(1, s.sewn)
        val px = p.homeX + p.cells[0] % p.bw; val py = p.homeY + p.cells[0] / p.bw
        assertEquals(0, s.patchAt(px + py * c.w)); assertEquals(-1, s.patchAt(-1)); assertEquals(-1, s.patchAt(c.w * c.h))
        assertFalse(s.place(1, -1, 0)); assertFalse(s.place(1, c.w - q.bw + 1, 0)); assertFalse(s.place(1, 0, c.h - q.bh + 1)); assertFalse(s.place(9999, 0, 0))
        // On top of the first patch.
        assertFalse(s.place(1, px - q.cells[0] % q.bw, py - q.cells[0] / q.bw))
        assertTrue(s.lift(0)); assertFalse(s.lift(0)); assertFalse(s.lift(-1)); assertEquals(-1, s.patchAt(px + py * c.w))
        assertTrue(s.place(1, q.homeX, q.homeY)); s.clear(); assertNull(s.where(1)); assertEquals(0, s.sewn)
    }

    @Test fun `a cloth is done when every patch is sewn and then stays so`() = cloths.take(40).forEach { c ->
        val s = Sewing(c)
        for ((i, p) in c.patches.withIndex()) { assertFalse(s.done); assertTrue(s.place(i, p.homeX, p.homeY)) }
        assertTrue(s.done); assertFalse(s.lift(0)); assertFalse(s.hint()); assertFalse(s.place(0, 0, 0)); assertTrue(Sewing(c, s.log).done); assertTrue(sewnHome(c).done)
    }

    @Test fun `help finishes any cloth from any mess`() = cloths.take(90).forEach { c ->
        val random = Random(c.number); val s = Sewing(c)
        repeat(40) { s.place(random.nextInt(c.patches.size), random.nextInt(c.w), random.nextInt(c.h)) }
        var asked = 0
        while (!s.done) { assertTrue(s.hint()); asked++; assertTrue("cloth ${c.number}", asked <= c.patches.size) }
        assertEquals(c.patches.size, s.sewn)
    }

    @Test fun `play goes on from the log and a useless log is ignored`() {
        val c = cloths[10]; val s = Sewing(c); val n = c.patches.size
        s.place(0, c.patches[0].homeX, c.patches[0].homeY); s.place(2, c.patches[2].homeX, c.patches[2].homeY)
        val again = Sewing(c, s.log); assertEquals(s.log, again.log); assertEquals(2, again.sewn)
        val rest = List(n - 1) { "-" }.joinToString(";")
        for (bad in listOf("", "x", "0,0", "0,0;$rest;-", "x,y;$rest", "99,0;$rest", "0;$rest", "0,0,0;$rest", "0,0;0,0;" + List(n - 2) { "-" }.joinToString(";")))
            assertEquals(bad, 0, Sewing(c, bad).sewn)
        assertEquals(1, Sewing(c, "0,0;$rest").sewn)
    }
}
