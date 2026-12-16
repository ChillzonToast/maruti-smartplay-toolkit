package com.car.dlt

// Minimal, defensive parser for the DLT *network* stream (no storage headers).
// Frames are located by the 16-bit big-endian length in the standard header, so
// framing never depends on successfully decoding the payload. For each verbose
// message it reconstructs the text (like `dlt-receive -a`) and hands back
// (apid, ctid, text) to a callback. Anything it can't decode is skipped safely.
class DltParser(private val onMsg: (String, String, String) -> Unit) {

    private var buf = ByteArray(0)

    fun feed(chunk: ByteArray, len: Int) {
        buf = if (buf.isEmpty()) chunk.copyOf(len) else buf + chunk.copyOf(len)
        var o = 0
        val n = buf.size
        while (o + 4 <= n) {
            val htyp = buf[o].toInt() and 0xFF
            val msgLen = ((buf[o + 2].toInt() and 0xFF) shl 8) or (buf[o + 3].toInt() and 0xFF)
            if (msgLen < 4) { o++; continue }          // resync
            if (o + msgLen > n) break                  // need more bytes
            try { parse(o, msgLen, htyp) } catch (_: Exception) {}
            o += msgLen
        }
        buf = if (o >= n) ByteArray(0) else buf.copyOfRange(o, n)
        if (buf.size > 1_000_000) buf = ByteArray(0)   // corruption guard
    }

    private fun parse(off: Int, msgLen: Int, htyp: Int) {
        val ueh = htyp and 0x01 != 0
        val msbf = htyp and 0x02 != 0
        val weid = htyp and 0x04 != 0
        val wsid = htyp and 0x08 != 0
        val wtms = htyp and 0x10 != 0
        var p = off + 4
        if (weid) p += 4
        if (wsid) p += 4
        if (wtms) p += 4
        if (!ueh) return
        val msin = buf[p].toInt() and 0xFF
        val noar = buf[p + 1].toInt() and 0xFF
        val apid = ascii(p + 2, 4)
        val ctid = ascii(p + 6, 4)
        p += 10
        val verbose = msin and 0x01 != 0
        if (!verbose) return
        val end = off + msgLen
        val sb = StringBuilder()
        var args = 0
        while (args < noar && p + 4 <= end) {
            val tinfo = if (msbf)
                ((buf[p].toInt() and 0xFF) shl 24) or ((buf[p+1].toInt() and 0xFF) shl 16) or
                ((buf[p+2].toInt() and 0xFF) shl 8) or (buf[p+3].toInt() and 0xFF)
            else
                ((buf[p+3].toInt() and 0xFF) shl 24) or ((buf[p+2].toInt() and 0xFF) shl 16) or
                ((buf[p+1].toInt() and 0xFF) shl 8) or (buf[p].toInt() and 0xFF)
            p += 4
            val tyle = tinfo and 0x0F
            if (tinfo and 0x800 != 0) return           // VARI (named) — bail safely
            when {
                tinfo and 0x200 != 0 || tinfo and 0x400 != 0 -> {   // STRG or RAWD
                    if (p + 2 > end) return
                    val l = if (msbf) ((buf[p].toInt() and 0xFF) shl 8) or (buf[p+1].toInt() and 0xFF)
                            else ((buf[p+1].toInt() and 0xFF) shl 8) or (buf[p].toInt() and 0xFF)
                    p += 2
                    if (p + l > end) return
                    if (tinfo and 0x200 != 0) {
                        var e = p + l
                        while (e > p && buf[e - 1].toInt() == 0) e--   // strip nulls
                        sb.append(String(buf, p, e - p, Charsets.UTF_8))
                    }
                    p += l
                }
                tinfo and 0x10 != 0 -> { p += if (tyle == 0) 1 else sz(tyle) } // BOOL
                tinfo and 0x40 != 0 || tinfo and 0x20 != 0 -> {     // UINT / SINT
                    val s = sz(tyle); if (p + s > end) return
                    sb.append(readInt(p, s, msbf, tinfo and 0x20 != 0).toString())
                    p += s
                }
                tinfo and 0x80 != 0 -> { p += sz(tyle) }            // FLOA (skip value)
                else -> return                                       // unknown — bail
            }
            if (sb.isNotEmpty()) sb.append(' ')
            args++
        }
        onMsg(apid, ctid, sb.toString().trim())
    }

    private fun sz(tyle: Int) = when (tyle) { 1 -> 1; 2 -> 2; 3 -> 4; 4 -> 8; 5 -> 16; else -> 4 }

    private fun readInt(pos: Int, size: Int, msbf: Boolean, signed: Boolean): Long {
        var v = 0L
        if (msbf) for (i in 0 until size) v = (v shl 8) or (buf[pos + i].toLong() and 0xFF)
        else for (i in size - 1 downTo 0) v = (v shl 8) or (buf[pos + i].toLong() and 0xFF)
        if (signed && size < 8) {
            val bits = size * 8
            val signBit = 1L shl (bits - 1)
            if (v and signBit != 0L) v -= (1L shl bits)
        }
        return v
    }

    private fun ascii(pos: Int, len: Int): String {
        val sb = StringBuilder()
        for (i in 0 until len) { val c = buf[pos + i].toInt() and 0xFF; if (c in 33..126) sb.append(c.toChar()) }
        return sb.toString()
    }
}
