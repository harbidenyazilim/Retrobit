package com.retrobit.app.ui.player

import kotlin.math.abs

/** All dimensions and positions are in viewport dp. */
data class SkinBox(val id: String, val cx: Float, val cy: Float, val w: Float, val h: Float, val groupId: String)

object SkinSpread {
    const val SPREAD_GAP_DP = 3f

    /** Returns null when even shrinking the controls cannot satisfy the viewport constraints. */
    fun fit(boxes: List<SkinBox>, width: Float, height: Float, scale: Float): List<SkinBox>? {
        if (width <= 0f || height <= 0f || scale <= 0f) return null
        if (boxes.isEmpty()) return emptyList()
        val groups = boxes.indices.groupBy { boxes[it].groupId }.values.toList()
        fun attempt(factor: Float): List<SkinBox>? {
            val placed = boxes.toMutableList()
            for (members in groups) {
                val cx = members.sumOf { boxes[it].cx.toDouble() }.toFloat() / members.size
                val cy = members.sumOf { boxes[it].cy.toDouble() }.toFloat() / members.size
                var stretch = factor
                // Custom offsets and per-button sizes can bring stock neighbours closer together.
                for (i in members.indices) for (j in i + 1 until members.size) {
                    val a = boxes[members[i]]
                    val b = boxes[members[j]]
                    val dx = abs(a.cx - b.cx)
                    val dy = abs(a.cy - b.cy)
                    if (dx == 0f && dy == 0f) return null
                    stretch = maxOf(stretch, minOf((a.w + b.w) * factor / (2f * dx),
                        (a.h + b.h) * factor / (2f * dy)))
                }
                for (i in members) {
                    val b = boxes[i]
                    placed[i] = b.copy(cx = cx + (b.cx - cx) * stretch, cy = cy + (b.cy - cy) * stretch,
                        w = b.w * factor, h = b.h * factor)
                }
            }
            val bounds = groups.map { members ->
                floatArrayOf(members.minOf { placed[it].cx - placed[it].w / 2 },
                    members.minOf { placed[it].cy - placed[it].h / 2 },
                    members.maxOf { placed[it].cx + placed[it].w / 2 },
                    members.maxOf { placed[it].cy + placed[it].h / 2 })
            }
            val offsets = Array(groups.size) { FloatArray(2) }
            for (g in groups.indices) for (axis in 0..1) {
                val low = -bounds[g][axis]
                val high = (if (axis == 0) width else height) - bounds[g][axis + 2]
                if (low > high) return null
                offsets[g][axis] = 0f.coerceIn(low, high)
            }
            fun room(g: Int, axis: Int, sign: Int): Float = if (sign < 0) {
                bounds[g][axis] + offsets[g][axis]
            } else {
                (if (axis == 0) width else height) - bounds[g][axis + 2] - offsets[g][axis]
            }
            repeat(60) {
                var collided = false
                for (g in groups.indices) for (k in g + 1 until groups.size) {
                    for (i in groups[g]) for (j in groups[k]) {
                        val a = placed[i]
                        val b = placed[j]
                        val dx = b.cx + offsets[k][0] - a.cx - offsets[g][0]
                        val dy = b.cy + offsets[k][1] - a.cy - offsets[g][1]
                        val px = (a.w + b.w) / 2 + SPREAD_GAP_DP - abs(dx)
                        val py = (a.h + b.h) / 2 + SPREAD_GAP_DP - abs(dy)
                        if (px <= 0.001f || py <= 0.001f) continue
                        collided = true
                        val sx = if (dx < 0f) -1 else 1
                        val sy = if (dy < 0f) -1 else 1
                        val canX = room(g, 0, -sx) + room(k, 0, sx) >= px
                        val canY = room(g, 1, -sy) + room(k, 1, sy) >= py
                        val axis = if (canX && (!canY || px <= py)) 0 else 1
                        val sign = if (axis == 0) sx else sy
                        val distance = if (axis == 0) px else py
                        val first = minOf(room(g, axis, -sign), distance / 2)
                        val second = minOf(room(k, axis, sign), distance - first)
                        offsets[g][axis] -= sign * minOf(room(g, axis, -sign), distance - second)
                        offsets[k][axis] += sign * second
                    }
                }
                if (!collided) {
                    for (g in groups.indices) for (i in groups[g]) {
                        val b = placed[i]
                        placed[i] = b.copy(cx = b.cx + offsets[g][0], cy = b.cy + offsets[g][1])
                    }
                    return placed
                }
            }
            return null
        }
        attempt(scale)?.let { return it }
        var low = 0f
        var high = scale
        var best: List<SkinBox>? = null
        repeat(18) {
            val mid = (low + high) / 2
            val candidate = attempt(mid)
            if (candidate == null) high = mid else {
                low = mid
                best = candidate
            }
        }
        return best
    }
}
