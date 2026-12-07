package com.boundlessnote.app.engine

import com.boundlessnote.app.model.WorldRect
import kotlin.math.floor

/**
 * Unbounded two-level spatial hash index supporting arbitrary positive/negative world
 * coordinates on an infinite canvas. Supports O(1) incremental diff sync returning exact
 * dirty WorldRect bounds so tile caches only invalidate touched regions.
 */
class InfiniteSpatialIndex<T>(
    private val fineCellSize: Float = 256f,
    private val coarseCellSize: Float = 2048f,
    private val idSelector: (T) -> String,
    private val boundsSelector: (T) -> WorldRect
) {
    private data class Entry<T>(
        val item: T,
        val id: String,
        val bounds: WorldRect,
        val order: Int,
        val level: Int // 0 = fine, 1 = coarse, 2 = huge
    )

    private val fineGrid = HashMap<Long, MutableList<Entry<T>>>()
    private val coarseGrid = HashMap<Long, MutableList<Entry<T>>>()
    private val hugeEntries = ArrayList<Entry<T>>()
    private val entriesById = HashMap<String, Entry<T>>()
    private var nextOrder = 0

    val size: Int get() = entriesById.size

    fun clear() {
        fineGrid.clear()
        coarseGrid.clear()
        hugeEntries.clear()
        entriesById.clear()
        nextOrder = 0
    }

    fun rebuild(items: List<T>) {
        clear()
        for (item in items) {
            insert(item)
        }
    }

    /**
     * Incrementally syncs the index to match [newItems].
     * Returns the exact WorldRect covering all added, removed, or modified entries
     * so callers can invalidate only touched tiles instead of wiping the entire cache.
     */
    fun syncIncremental(newItems: List<T>): WorldRect {
        if (entriesById.isEmpty()) {
            rebuild(newItems)
            var dirty = WorldRect.EMPTY
            for (item in newItems) dirty = dirty.union(boundsSelector(item))
            return dirty
        }

        // Fast path: single item appended at end (99% case when lifting pen!)
        if (newItems.size == entriesById.size + 1) {
            val candidate = newItems.last()
            val candId = idSelector(candidate)
            if (!entriesById.containsKey(candId)) {
                // Verify previous last element still matches
                val prevMatches = newItems.size == 1 || entriesById[idSelector(newItems[newItems.size - 2])]?.item === newItems[newItems.size - 2]
                if (prevMatches) {
                    insert(candidate)
                    return boundsSelector(candidate)
                }
            }
        }

        val newById = HashMap<String, T>(newItems.size)
        for (item in newItems) {
            newById[idSelector(item)] = item
        }

        var dirty = WorldRect.EMPTY
        val toRemove = ArrayList<String>()
        for ((id, entry) in entriesById) {
            val updated = newById[id]
            if (updated == null) {
                toRemove.add(id)
                dirty = dirty.union(entry.bounds)
            } else if (updated != entry.item) {
                toRemove.add(id)
                dirty = dirty.union(entry.bounds).union(boundsSelector(updated))
            }
        }

        // If >35% of index changed, a fresh rebuild is cleaner & faster
        if (toRemove.size > maxOf(64, entriesById.size / 3)) {
            rebuild(newItems)
            return WorldRect(Float.NEGATIVE_INFINITY, Float.NEGATIVE_INFINITY, Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY)
        }

        for (id in toRemove) {
            remove(id)
        }

        for (item in newItems) {
            val id = idSelector(item)
            if (!entriesById.containsKey(id)) {
                insert(item)
                dirty = dirty.union(boundsSelector(item))
            }
        }

        return dirty
    }

    fun insert(item: T) {
        val id = idSelector(item)
        if (entriesById.containsKey(id)) {
            remove(id)
        }
        val bounds = boundsSelector(item)
        if (bounds.isEmpty) return

        val fineSpanX = cellIndex(bounds.maxX, fineCellSize) - cellIndex(bounds.minX, fineCellSize) + 1
        val fineSpanY = cellIndex(bounds.maxY, fineCellSize) - cellIndex(bounds.minY, fineCellSize) + 1
        val coarseSpanX = cellIndex(bounds.maxX, coarseCellSize) - cellIndex(bounds.minX, coarseCellSize) + 1
        val coarseSpanY = cellIndex(bounds.maxY, coarseCellSize) - cellIndex(bounds.minY, coarseCellSize) + 1

        val level = when {
            fineSpanX * fineSpanY <= 16 -> 0
            coarseSpanX * coarseSpanY <= 16 -> 1
            else -> 2
        }

        val entry = Entry(item, id, bounds, nextOrder++, level)
        entriesById[id] = entry

        when (level) {
            0 -> addToGrid(fineGrid, fineCellSize, entry)
            1 -> addToGrid(coarseGrid, coarseCellSize, entry)
            else -> hugeEntries.add(entry)
        }
    }

    fun remove(id: String) {
        val entry = entriesById.remove(id) ?: return
        when (entry.level) {
            0 -> removeFromGrid(fineGrid, fineCellSize, entry)
            1 -> removeFromGrid(coarseGrid, coarseCellSize, entry)
            else -> hugeEntries.removeAll { it.id == id }
        }
    }

    fun query(rect: WorldRect): List<T> {
        if (rect.isEmpty || entriesById.isEmpty()) return emptyList()
        val seen = HashSet<String>()
        val hits = ArrayList<Entry<T>>()

        collectFromGrid(fineGrid, fineCellSize, rect, seen, hits)
        collectFromGrid(coarseGrid, coarseCellSize, rect, seen, hits)
        for (entry in hugeEntries) {
            if (entry.bounds.intersects(rect) && seen.add(entry.id)) {
                hits.add(entry)
            }
        }

        if (hits.size > 1) {
            hits.sortBy { it.order }
        }
        return hits.map { it.item }
    }

    private fun addToGrid(
        grid: HashMap<Long, MutableList<Entry<T>>>,
        cellSize: Float,
        entry: Entry<T>
    ) {
        val minCx = cellIndex(entry.bounds.minX, cellSize)
        val maxCx = cellIndex(entry.bounds.maxX, cellSize)
        val minCy = cellIndex(entry.bounds.minY, cellSize)
        val maxCy = cellIndex(entry.bounds.maxY, cellSize)
        for (cx in minCx..maxCx) {
            for (cy in minCy..maxCy) {
                grid.getOrPut(packKey(cx, cy)) { ArrayList(4) }.add(entry)
            }
        }
    }

    private fun removeFromGrid(
        grid: HashMap<Long, MutableList<Entry<T>>>,
        cellSize: Float,
        entry: Entry<T>
    ) {
        val minCx = cellIndex(entry.bounds.minX, cellSize)
        val maxCx = cellIndex(entry.bounds.maxX, cellSize)
        val minCy = cellIndex(entry.bounds.minY, cellSize)
        val maxCy = cellIndex(entry.bounds.maxY, cellSize)
        for (cx in minCx..maxCx) {
            for (cy in minCy..maxCy) {
                val key = packKey(cx, cy)
                val bucket = grid[key] ?: continue
                bucket.removeAll { it.id == entry.id }
                if (bucket.isEmpty()) {
                    grid.remove(key)
                }
            }
        }
    }

    private fun collectFromGrid(
        grid: HashMap<Long, MutableList<Entry<T>>>,
        cellSize: Float,
        rect: WorldRect,
        seen: HashSet<String>,
        out: MutableList<Entry<T>>
    ) {
        if (grid.isEmpty()) return
        val minCx = cellIndex(rect.minX, cellSize)
        val maxCx = cellIndex(rect.maxX, cellSize)
        val minCy = cellIndex(rect.minY, cellSize)
        val maxCy = cellIndex(rect.maxY, cellSize)

        val span = (maxCx.toLong() - minCx.toLong() + 1L) * (maxCy.toLong() - minCy.toLong() + 1L)
        if (span > grid.size.toLong() * 2L) {
            for (bucket in grid.values) {
                for (entry in bucket) {
                    if (entry.bounds.intersects(rect) && seen.add(entry.id)) {
                        out.add(entry)
                    }
                }
            }
            return
        }

        for (cx in minCx..maxCx) {
            for (cy in minCy..maxCy) {
                val bucket = grid[packKey(cx, cy)] ?: continue
                for (entry in bucket) {
                    if (entry.bounds.intersects(rect) && seen.add(entry.id)) {
                        out.add(entry)
                    }
                }
            }
        }
    }

    private fun cellIndex(coord: Float, cellSize: Float): Int =
        floor((coord / cellSize).toDouble()).toInt()

    private fun packKey(cx: Int, cy: Int): Long =
        (cx.toLong() shl 32) or (cy.toLong() and 0xFFFFFFFFL)
}
