package com.jeiel85.jogakbo.core

/** One cloth being sewn: which patches lie on it and where. [log] is an earlier [Sewing.log]. */
class Sewing(val cloth: Cloth, log: String = "") {
    /** For each patch the cell of its box's top-left corner, or null while it is in the basket. */
    private val at = arrayOfNulls<Int>(cloth.patches.size)
    private val owner = IntArray(cloth.w * cloth.h) { -1 }

    init {
        val old = log.split(';')
        // A log is used only when every patch in it lies where it can lie.
        if (old.size == at.size && !old.withIndex().all { (i, s) -> s == "-" || s.split(',').map { it.toIntOrNull() }.let { it.size == 2 && it[0] != null && it[1] != null && place(i, it[0]!!, it[1]!!) } }) clear()
    }

    fun where(i: Int) = at.getOrNull(i)
    fun patchAt(cell: Int) = owner.getOrElse(cell) { -1 }
    val sewn get() = at.count { it != null }
    val done get() = at.all { it != null }
    val log get() = at.joinToString(";") { it?.let { c -> "${c % cloth.w},${c / cloth.w}" } ?: "-" }

    private fun cells(i: Int, x: Int, y: Int) = cloth.patches[i].let { p -> p.cells.map { x + it % p.bw + (y + it / p.bw) * cloth.w } }

    /** Whether patch [i] from the basket can lie with its box's corner on ([x], [y]). */
    fun fits(i: Int, x: Int, y: Int): Boolean {
        val p = cloth.patches.getOrNull(i) ?: return false
        return at[i] == null && x >= 0 && y >= 0 && x + p.bw <= cloth.w && y + p.bh <= cloth.h && cells(i, x, y).all { owner[it] < 0 }
    }

    fun place(i: Int, x: Int, y: Int): Boolean {
        if (done || !fits(i, x, y)) return false
        for (c in cells(i, x, y)) owner[c] = i
        at[i] = x + y * cloth.w
        return true
    }

    /** Takes patch [i] back to the basket; false when it is not on the cloth, or the cloth is finished. */
    fun lift(i: Int): Boolean {
        val from = at.getOrNull(i) ?: return false
        if (done) return false
        for (c in cells(i, from % cloth.w, from / cloth.w)) owner[c] = -1
        at[i] = null
        return true
    }

    fun clear() { at.fill(null); owner.fill(-1) }

    /** Sews one more patch where it was cut from, first taking away whatever lies there. False when done. */
    fun hint(): Boolean {
        if (done) return false
        val i = at.indices.first { at[it] != cloth.patches[it].let { p -> p.homeX + p.homeY * cloth.w } }
        val p = cloth.patches[i]
        lift(i)
        for (c in cells(i, p.homeX, p.homeY)) if (owner[c] >= 0) lift(owner[c])
        return place(i, p.homeX, p.homeY)
    }
}
