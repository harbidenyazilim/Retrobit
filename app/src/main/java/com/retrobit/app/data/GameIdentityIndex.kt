package com.retrobit.app.data

/** Owned by one import or guarded by LibraryRepository's mutation lock. */
internal class GameIdentityIndex(games: List<LibraryGame> = emptyList()) {
    private data class Bucket(val console: String, val part: String, val sequel: String, val length: Int)
    private val exact = HashSet<String>()
    val size: Int get() = exact.size

    // A read-only library needs no fuzzy buckets until a new title is added.
    private var buckets: HashMap<Bucket, MutableList<String>>? = null

    init {
        for (game in games) addAll(ImportTitle.gameIdentities(game))
    }

    fun clear() {
        exact.clear()
        buckets = null
    }

    fun addAll(keys: Set<String>) = keys.forEach(::add)

    fun add(key: String) {
        if (exact.add(key)) buckets?.let { index(it, key) }
    }

    private inline fun parse(key: String, block: (Bucket, String) -> Unit) {
        val first = key.indexOf('|')
        val last = key.lastIndexOf('|')
        if (first <= 0 || last - first <= 8) return
        val name = key.substring(first + 1, last)
        block(Bucket(key.substring(0, first), key.substring(last), CoverRepository.trailingDigits(name), name.length), name)
    }

    private fun index(map: HashMap<Bucket, MutableList<String>>, key: String) {
        parse(key) { bucket, name -> map.getOrPut(bucket) { ArrayList(1) }.add(name) }
    }

    fun matches(key: String): Boolean {
        if (key in exact) return true
        parse(key) { bucket, name ->
            val map = buckets ?: HashMap<Bucket, MutableList<String>>().also { fresh ->
                exact.forEach { index(fresh, it) }
                buckets = fresh
            }
            val limit = if (name.length >= 14) 2 else 1
            for (length in name.length - limit..name.length + limit) {
                val candidates = map[bucket.copy(length = length)] ?: continue
                for (other in candidates) {
                    val distance = CoverRepository.damerauLevenshteinBounded(name, other, limit)
                    if (distance in 1..limit && distance * 100 <= maxOf(name.length, length) * 12) return true
                }
            }
        }
        return false
    }
}
