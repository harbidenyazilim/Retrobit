package com.retrobit.app.data.external

import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** Only the catalog's public, unsigned ZIP member paths have a known parent URL.
 * The public ZIP can serve validated byte ranges directly. Keep the signed
 * member endpoint as fallback for unavailable or incompatible containers.
 */
internal class ArchiveBundle private constructor(val url: String, private val name: ByteArray) {
    companion object {
        const val TAIL_BYTES = 32 * 1024
        const val MIN_MEMBER_BYTES = 8L * 1024 * 1024
        private const val UINT_MAX = 0xffffffffL

        fun from(url: String): ArchiveBundle? {
            val proxy = url.toHttpUrlOrNull() ?: return null
            if (!proxy.isHttps || proxy.host != "retrobit-rom.pages.dev" || proxy.port != 443 ||
                proxy.encodedPath != "/api/rom" || proxy.querySize != 1 || proxy.fragment != null ||
                proxy.encodedUsername.isNotEmpty() || proxy.encodedPassword.isNotEmpty()) return null
            val target = proxy.queryParameter("url")?.toHttpUrlOrNull() ?: return null
            if (!target.isHttps || target.host != "archive.org" || target.port != 443 ||
                target.query != null || target.fragment != null ||
                target.encodedUsername.isNotEmpty() || target.encodedPassword.isNotEmpty()) return null
            val path = target.pathSegments
            if (path.size < 4 || path[0] != "download" || !path[1].startsWith("retrobit-") ||
                !path[2].endsWith(".zip", true) ||
                path.any { it.isEmpty() || '/' in it || '\\' in it || '\u0000' in it }) return null
            val member = path.drop(3).joinToString("/").toByteArray()
            if (member.size > 4096) return null
            val parent = target.newBuilder().apply {
                repeat(path.size - 3) { removePathSegment(3) }
            }.build()
            return ArchiveBundle(parent.toString(), member)
        }
    }

    // Deliberately support only the simple, single-volume ZIP32 layout produced by
    // bundle_build.py. Never allocate from untrusted counts or unpack a filesystem path.
    fun locate(tail: ByteArray, total: Long, expected: Long): StoredMember? {
        if (tail.size !in 22..TAIL_BYTES || total !in tail.size.toLong() until UINT_MAX) return null
        val b = ByteBuffer.wrap(tail).order(ByteOrder.LITTLE_ENDIAN)
        val end = tail.size - 22
        if (b.getInt(end) != 0x06054b50 || b.getInt(end + 4) != 0 || b.u16(end + 20) != 0) return null
        val count = b.u16(end + 10)
        val central = b.u32(end + 16)
        val length = b.u32(end + 12)
        if (count != b.u16(end + 8) || length > end || central + length != total - 22) return null
        var p = end - length.toInt()
        var found: StoredMember? = null
        repeat(count) {
            if (p + 46 > end || b.getInt(p) != 0x02014b50) return null
            val n = b.u16(p + 28)
            val next = p + 46 + n + b.u16(p + 30) + b.u16(p + 32)
            if (next > end) return null
            if (n == name.size && name.indices.all { b[p + 46 + it] == name[it] }) {
                val flags = b.u16(p + 8)
                val offset = b.u32(p + 42)
                if (found != null || (flags != 0 && flags != 0x800) || b.u16(p + 10) != 0 ||
                    b.u16(p + 34) != 0 || b.u32(p + 20) != expected || b.u32(p + 24) != expected ||
                    offset + 30 + n + expected > central) return null
                found = StoredMember(offset, name, flags, b.u32(p + 16), expected, total)
            }
            p = next
        }
        return found.takeIf { p == end }
    }
}

private fun ByteBuffer.u16(at: Int) = getShort(at).toInt() and 0xffff
private fun ByteBuffer.u32(at: Int) = getInt(at).toLong() and 0xffffffffL

internal class StoredMember(
    val headerOffset: Long, private val name: ByteArray, private val flags: Int,
    val crc: Long, private val size: Long, val containerSize: Long
) {
    val dataOffset = headerOffset + 30 + name.size

    // Fetch the local header with the first slice. An unexpected extra field, name or
    // length invalidates the predicted data offset and forces the normal member GET.
    fun consumeHeader(input: InputStream): Boolean {
        val bytes = ByteArray(30 + name.size)
        var pos = 0
        while (pos < bytes.size) {
            val n = input.read(bytes, pos, bytes.size - pos)
            if (n <= 0) return false
            pos += n
        }
        val b = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        return b.getInt(0) == 0x04034b50 && b.u16(6) == flags && b.u16(8) == 0 &&
            b.u32(14) == crc && b.u32(18) == size && b.u32(22) == size &&
            b.u16(26) == name.size && b.u16(28) == 0 && name.indices.all { bytes[30 + it] == name[it] }
    }
}
