package com.jeiel85.jogakbo.core

import kotlin.random.Random

/** One patch: its cells as x + y * [bw] inside the box around it, and where that box lies in the finished cloth. */
class Patch(val cells: List<Int>, val bw: Int, val bh: Int, val homeX: Int, val homeY: Int, val dye: Int) {
    fun has(x: Int, y: Int) = x in 0 until bw && y in 0 until bh && (x + y * bw) in cells
}

/** Cloth [number], cut into patches to be sewn back together. The number seeds it, so it is the same for everyone. */
class Cloth(val number: Int) {
    val w: Int
    val h: Int
    val patches: List<Patch>

    init {
        val size = SIZES[((number - 1) / 3).coerceAtMost(SIZES.lastIndex)]
        w = size.first; h = size.second
        val random = Random(number * 7919L + 11)
        val owner = IntArray(w * h) { -1 }; val groups = ArrayList<MutableList<Int>>()
        for (start in (0 until w * h).shuffled(random)) {
            if (owner[start] >= 0) continue
            val group = arrayListOf(start); owner[start] = groups.size
            val want = random.nextInt(3, 6)
            while (group.size < want) {
                val next = group.flatMap { around(it) }.filter { owner[it] < 0 }.randomOrNull(random) ?: break
                owner[next] = groups.size; group += next
            }
            groups += group
        }
        // A patch of one cell is no fun to place: it is sewn onto the smallest patch beside it.
        for (group in groups) if (group.size == 1) {
            val to = around(group[0]).map { owner[it] }.minBy { groups[it].size }
            groups[to] += group[0]; owner[group[0]] = to; group.clear()
        }
        val cut = groups.filter { it.isNotEmpty() }.sortedBy { it.min() }
        val dyes = IntArray(cut.size)
        patches = cut.mapIndexed { i, cells ->
            val x0 = cells.minOf { it % w }; val y0 = cells.minOf { it / w }
            val bw = cells.maxOf { it % w } - x0 + 1; val bh = cells.maxOf { it / w } - y0 + 1
            // Patches that touch get different dyes, so that the seams between them show.
            val beside = cells.flatMap { around(it) }.toSet()
            val taken = (0 until i).filter { j -> cut[j].any { it in beside } }.map { dyes[it] }
            dyes[i] = (0 until DYES).map { (it + i + number) % DYES }.let { all -> all.firstOrNull { it !in taken } ?: all[0] }
            Patch(cells.map { it % w - x0 + (it / w - y0) * bw }.sorted(), bw, bh, x0, y0, dyes[i])
        }
    }

    private fun around(i: Int) = buildList { if (i % w > 0) add(i - 1); if (i % w < w - 1) add(i + 1); if (i >= w) add(i - w); if (i < w * (h - 1)) add(i + w) }

    companion object { const val DYES = 8; private val SIZES = listOf(4 to 4, 4 to 5, 5 to 5, 5 to 6, 6 to 6, 6 to 7) }
}
