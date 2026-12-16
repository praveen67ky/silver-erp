package com.example.util

import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.FilterOutputStream
import java.io.OutputStream
import java.io.RandomAccessFile
import java.util.Locale

/**
 * Streaming PDF 1.4 merger for chunked [android.graphics.pdf.PdfDocument] outputs.
 *
 * Keeps peak memory O(1) relative to total page count by copying compressed content,
 * font, and image streams byte-for-byte directly from temporary chunk files while
 * remapping indirect object references in object headers using each chunk's xref table.
 */
internal object PdfChunkMerger {

    private const val ROOT_INFO_ID = 1
    private const val ROOT_CATALOG_ID = 2
    private const val ROOT_PAGES_ID = 3

    private val PDF_HEADER_BYTES = byteArrayOf(
        '%'.code.toByte(), 'P'.code.toByte(), 'D'.code.toByte(), 'F'.code.toByte(),
        '-'.code.toByte(), '1'.code.toByte(), '.'.code.toByte(), '4'.code.toByte(),
        '\n'.code.toByte(),
        '%'.code.toByte(), 0xD3.toByte(), 0xEB.toByte(), 0xE9.toByte(), 0xE1.toByte(),
        '\n'.code.toByte()
    )

    private val OBJ_HEADER_REGEX = Regex("""^\s*(\d+)\s+\d+\s+obj\b""")
    private val TRAILER_SIZE_REGEX = Regex("""/Size\s+(\d+)""")
    private val TRAILER_ROOT_REGEX = Regex("""/Root\s+(\d+)\s+0\s+R""")
    private val TRAILER_INFO_REGEX = Regex("""/Info\s+(\d+)\s+0\s+R""")
    private val PAGES_REF_REGEX = Regex("""/Pages\s+(\d+)\s+0\s+R""")
    private val TYPE_PAGES_REGEX = Regex("""/Type\s*/Pages\b""")
    private val KIDS_ARRAY_REGEX = Regex("""/Kids\s*\[([\s\S]*?)]""")
    private val REF_REGEX = Regex("""(\d+)\s+0\s+R""")

    fun merge(chunkFiles: List<File>, outputFile: File) {
        require(chunkFiles.isNotEmpty()) { "chunkFiles must not be empty" }

        if (chunkFiles.size == 1) {
            val single = chunkFiles[0]
            if (single.absolutePath != outputFile.absolutePath) {
                single.copyTo(outputFile, overwrite = true)
            }
            return
        }

        val offsets = mutableListOf(0L, 0L, 0L, 0L) // 0=free, 1=Info, 2=Catalog, 3=Pages
        var nextObjId = 4
        val allPageIds = mutableListOf<Int>()

        CountingOutputStream(BufferedOutputStream(FileOutputStream(outputFile), 64 * 1024)).use { out ->
            out.write(PDF_HEADER_BYTES)

            // Write 1 0 obj (/Info)
            offsets[ROOT_INFO_ID] = out.bytesWritten
            out.writeAscii("$ROOT_INFO_ID 0 obj\n<</Producer (Skia/PDF)>>\nendobj\n")

            for (chunkFile in chunkFiles) {
                RandomAccessFile(chunkFile, "r").use { raf ->
                    val parsed = parseChunk(raf)
                    val skipIds = HashSet<Int>(parsed.pagesNodeIds.size + 2).apply {
                        add(parsed.rootId)
                        addAll(parsed.pagesNodeIds)
                        if (parsed.infoId > 0) add(parsed.infoId)
                    }

                    val idMap = IntArray(parsed.size) { -1 }
                    for (oldId in 1 until parsed.size) {
                        if (parsed.offsets[oldId] >= 0L && oldId !in skipIds) {
                            idMap[oldId] = nextObjId++
                            offsets.add(0L)
                        }
                    }

                    for (oldPageId in parsed.orderedPageIds) {
                        val mapped = idMap[oldPageId]
                        if (mapped > 0) {
                            allPageIds.add(mapped)
                        }
                    }

                    val pageSet = parsed.orderedPageIds.toHashSet()
                    for (oldId in 1 until parsed.size) {
                        val newId = idMap[oldId]
                        if (newId <= 0) continue

                        val start = parsed.offsets[oldId]
                        val end = parsed.endOffsets[oldId]
                        val len = (end - start).toInt()
                        if (len <= 0) continue

                        val rawBytes = ByteArray(len)
                        raf.seek(start)
                        raf.readFully(rawBytes)

                        val dictEnd = findRootDictEnd(rawBytes)
                        val headerText = String(rawBytes, 0, dictEnd, Charsets.ISO_8859_1)
                        val rewrittenHeader = rewriteObjectHeader(
                            headerText = headerText,
                            newObjId = newId,
                            idMap = idMap,
                            isPage = oldId in pageSet
                        )

                        offsets[newId] = out.bytesWritten
                        out.writeAscii(rewrittenHeader)
                        if (dictEnd < rawBytes.size) {
                            out.write(rawBytes, dictEnd, rawBytes.size - dictEnd)
                        }
                        val lastByte = if (dictEnd < rawBytes.size) {
                            rawBytes[rawBytes.size - 1].toInt() and 0xFF
                        } else {
                            rewrittenHeader.lastOrNull()?.code ?: 0
                        }
                        if (lastByte != '\n'.code && lastByte != '\r'.code) {
                            out.write('\n'.code)
                        }
                    }
                }
                chunkFile.delete()
            }

            // Write 3 0 obj (/Pages)
            offsets[ROOT_PAGES_ID] = out.bytesWritten
            val pagesSb = StringBuilder(allPageIds.size * 8 + 64)
            pagesSb.append(ROOT_PAGES_ID).append(" 0 obj\n<</Type /Pages\n/Count ")
                .append(allPageIds.size).append("\n/Kids [")
            allPageIds.forEachIndexed { idx, pageId ->
                if (idx > 0) pagesSb.append(' ')
                pagesSb.append(pageId).append(" 0 R")
            }
            pagesSb.append("]>>\nendobj\n")
            out.writeAscii(pagesSb.toString())

            // Write 2 0 obj (/Catalog)
            offsets[ROOT_CATALOG_ID] = out.bytesWritten
            out.writeAscii("$ROOT_CATALOG_ID 0 obj\n<</Type /Catalog\n/Pages $ROOT_PAGES_ID 0 R>>\nendobj\n")

            // Write xref + trailer
            val xrefOffset = out.bytesWritten
            val totalSize = nextObjId
            out.writeAscii("xref\n0 $totalSize\n")
            out.writeAscii("0000000000 65535 f \n")
            for (id in 1 until totalSize) {
                out.writeAscii(String.format(Locale.US, "%010d 00000 n \n", offsets[id]))
            }
            out.writeAscii(
                "trailer\n<</Size $totalSize\n/Root $ROOT_CATALOG_ID 0 R\n/Info $ROOT_INFO_ID 0 R>>\nstartxref\n$xrefOffset\n%%EOF\n"
            )
            out.flush()
        }
    }

    private class ParsedChunk(
        val size: Int,
        val offsets: LongArray,
        val endOffsets: LongArray,
        val rootId: Int,
        val infoId: Int,
        val orderedPageIds: List<Int>,
        val pagesNodeIds: Set<Int>
    )

    private fun parseChunk(raf: RandomAccessFile): ParsedChunk {
        val fileLen = raf.length()
        val tailLen = minOf(fileLen, 2048L).toInt()
        val tailBytes = ByteArray(tailLen)
        raf.seek(fileLen - tailLen)
        raf.readFully(tailBytes)
        val tailStr = String(tailBytes, Charsets.ISO_8859_1)

        val startXrefIdx = tailStr.lastIndexOf("startxref")
        require(startXrefIdx >= 0) { "Invalid PDF chunk: missing startxref" }
        val afterStartXref = tailStr.substring(startXrefIdx + "startxref".length).trim()
        val xrefPos = afterStartXref.lineSequence().first().trim().toLongOrNull()
            ?: afterStartXref.split(Regex("""\s+""")).first().toLong()

        val xrefTailLen = (fileLen - xrefPos).toInt()
        val xrefBytes = ByteArray(xrefTailLen)
        raf.seek(xrefPos)
        raf.readFully(xrefBytes)
        val xrefText = String(xrefBytes, Charsets.ISO_8859_1)

        val trailerIdx = xrefText.indexOf("trailer")
        require(trailerIdx >= 0) { "Invalid PDF chunk: missing trailer" }
        val xrefBody = xrefText.substring(0, trailerIdx)
        val trailerBody = xrefText.substring(trailerIdx)

        val size = TRAILER_SIZE_REGEX.find(trailerBody)?.groupValues?.get(1)?.toInt()
            ?: error("Invalid PDF chunk: missing trailer /Size")
        val rootId = TRAILER_ROOT_REGEX.find(trailerBody)?.groupValues?.get(1)?.toInt()
            ?: error("Invalid PDF chunk: missing trailer /Root")
        val infoId = TRAILER_INFO_REGEX.find(trailerBody)?.groupValues?.get(1)?.toInt() ?: -1

        val offsets = LongArray(size) { -1L }
        val tokens = xrefBody.trim().split(Regex("""\s+"""))
        var i = 0
        if (i < tokens.size && tokens[i] == "xref") i++
        while (i + 1 < tokens.size) {
            val startId = tokens[i].toIntOrNull() ?: break
            val count = tokens[i + 1].toIntOrNull() ?: break
            i += 2
            for (k in 0 until count) {
                if (i + 2 >= tokens.size) break
                val off = tokens[i].toLong()
                val flag = tokens[i + 2]
                val objId = startId + k
                if (flag == "n" && objId in 1 until size) {
                    offsets[objId] = off
                }
                i += 3
            }
        }

        val sortedByOffset = (1 until size)
            .filter { offsets[it] >= 0L }
            .sortedBy { offsets[it] }
        val endOffsets = LongArray(size)
        for (idx in sortedByOffset.indices) {
            val id = sortedByOffset[idx]
            endOffsets[id] = if (idx + 1 < sortedByOffset.size) {
                offsets[sortedByOffset[idx + 1]]
            } else {
                xrefPos
            }
        }

        val catalogHeader = readHeaderOnly(raf, offsets[rootId], endOffsets[rootId])
        val rootPagesId = PAGES_REF_REGEX.find(catalogHeader)?.groupValues?.get(1)?.toInt()
            ?: error("Invalid PDF chunk: Catalog missing /Pages")

        val orderedPageIds = mutableListOf<Int>()
        val pagesNodeIds = mutableSetOf<Int>()

        fun collectPages(nodeId: Int) {
            if (nodeId !in 1 until size || offsets[nodeId] < 0L) return
            val hdr = readHeaderOnly(raf, offsets[nodeId], endOffsets[nodeId])
            if (TYPE_PAGES_REGEX.containsMatchIn(hdr) || KIDS_ARRAY_REGEX.containsMatchIn(hdr)) {
                pagesNodeIds.add(nodeId)
                val kidsContent = KIDS_ARRAY_REGEX.find(hdr)?.groupValues?.get(1).orEmpty()
                REF_REGEX.findAll(kidsContent).forEach { match ->
                    val childId = match.groupValues[1].toInt()
                    collectPages(childId)
                }
            } else {
                orderedPageIds.add(nodeId)
            }
        }

        collectPages(rootPagesId)

        return ParsedChunk(
            size = size,
            offsets = offsets,
            endOffsets = endOffsets,
            rootId = rootId,
            infoId = infoId,
            orderedPageIds = orderedPageIds,
            pagesNodeIds = pagesNodeIds
        )
    }

    private fun readHeaderOnly(raf: RandomAccessFile, start: Long, end: Long): String {
        val len = (end - start).toInt().coerceIn(0, 256 * 1024)
        val buf = ByteArray(len)
        raf.seek(start)
        raf.readFully(buf)
        val dictEnd = findRootDictEnd(buf)
        return String(buf, 0, dictEnd, Charsets.ISO_8859_1)
    }

    /**
     * Finds the byte index immediately after the root object dictionary `>>`,
     * or `bytes.size` if the object does not start with a dictionary.
     */
    internal fun findRootDictEnd(bytes: ByteArray): Int {
        val objHeaderMatch = OBJ_HEADER_REGEX.find(
            String(bytes, 0, minOf(bytes.size, 64), Charsets.ISO_8859_1)
        ) ?: return bytes.size

        var i = objHeaderMatch.range.last + 1
        while (i < bytes.size) {
            val b = bytes[i].toInt() and 0xFF
            if (b == '%'.code) {
                while (i < bytes.size && bytes[i] != '\n'.code.toByte() && bytes[i] != '\r'.code.toByte()) {
                    i++
                }
                continue
            }
            if (b == ' '.code || b == '\t'.code || b == '\n'.code || b == '\r'.code || b == 0x0C) {
                i++
                continue
            }
            break
        }

        if (i + 1 >= bytes.size || bytes[i] != '<'.code.toByte() || bytes[i + 1] != '<'.code.toByte()) {
            return bytes.size
        }

        var depth = 0
        while (i < bytes.size) {
            when (bytes[i].toInt() and 0xFF) {
                '('.code -> {
                    i++
                    var parenDepth = 1
                    while (i < bytes.size && parenDepth > 0) {
                        val c = bytes[i].toInt() and 0xFF
                        if (c == '\\'.code) {
                            i += 2
                        } else {
                            if (c == '('.code) parenDepth++
                            else if (c == ')'.code) parenDepth--
                            i++
                        }
                    }
                }
                '%'.code -> {
                    while (i < bytes.size && bytes[i] != '\n'.code.toByte() && bytes[i] != '\r'.code.toByte()) {
                        i++
                    }
                }
                '<'.code -> {
                    if (i + 1 < bytes.size && bytes[i + 1] == '<'.code.toByte()) {
                        depth++
                        i += 2
                    } else {
                        i++
                        while (i < bytes.size && bytes[i] != '>'.code.toByte()) {
                            i++
                        }
                        if (i < bytes.size) i++
                    }
                }
                '>'.code -> {
                    if (i + 1 < bytes.size && bytes[i + 1] == '>'.code.toByte()) {
                        depth--
                        i += 2
                        if (depth <= 0) return i
                    } else {
                        i++
                    }
                }
                else -> i++
            }
        }
        return bytes.size
    }

    /**
     * Rewrites the `N 0 obj` header and indirect references `M 0 R` inside the PDF object header
     * without touching literal strings `(...)` or hex strings `<...>`.
     */
    internal fun rewriteObjectHeader(
        headerText: String,
        newObjId: Int,
        idMap: IntArray,
        isPage: Boolean
    ): String {
        val objMatch = OBJ_HEADER_REGEX.find(headerText) ?: return headerText
        val out = StringBuilder(headerText.length + 16)
        out.append(newObjId).append(" 0 obj")

        val s = headerText
        var i = objMatch.range.last + 1
        var lastName = ""

        while (i < s.length) {
            val ch = s[i]
            when {
                ch == '(' -> {
                    val start = i
                    i++
                    var parenDepth = 1
                    while (i < s.length && parenDepth > 0) {
                        val c = s[i]
                        if (c == '\\') {
                            i += 2
                        } else {
                            if (c == '(') parenDepth++
                            else if (c == ')') parenDepth--
                            i++
                        }
                    }
                    out.append(s, start, i.coerceAtMost(s.length))
                }
                ch == '<' -> {
                    if (i + 1 < s.length && s[i + 1] == '<') {
                        out.append("<<")
                        i += 2
                    } else {
                        val start = i
                        i++
                        while (i < s.length && s[i] != '>') i++
                        if (i < s.length) i++
                        out.append(s, start, i)
                    }
                }
                ch == '%' -> {
                    val start = i
                    while (i < s.length && s[i] != '\n' && s[i] != '\r') i++
                    out.append(s, start, i)
                }
                ch == '/' -> {
                    val start = i
                    i++
                    while (i < s.length && !isPdfDelimiterOrSpace(s[i])) i++
                    val name = s.substring(start, i)
                    if (isPage && name == "/StructParents") {
                        // Drop /StructParents N since unified Catalog has no StructTreeRoot
                        while (i < s.length && isPdfWhitespace(s[i])) i++
                        while (i < s.length && s[i].isDigit()) i++
                    } else {
                        lastName = name
                        out.append(name)
                    }
                }
                ch.isDigit() && isTokenBoundaryBefore(s, i) -> {
                    val parsedRef = tryParseIndirectRef(s, i)
                    if (parsedRef != null) {
                        val (oldRef, endIdx) = parsedRef
                        if (isPage && lastName == "/Parent") {
                            out.append(ROOT_PAGES_ID).append(" 0 R")
                        } else {
                            val mapped = if (oldRef in 1 until idMap.size && idMap[oldRef] > 0) {
                                idMap[oldRef]
                            } else {
                                oldRef
                            }
                            out.append(mapped).append(" 0 R")
                        }
                        lastName = ""
                        i = endIdx
                    } else {
                        out.append(ch)
                        i++
                    }
                }
                else -> {
                    if (!isPdfWhitespace(ch)) {
                        if (ch == '>' || ch == ']' || ch == '[') {
                            // Clear lastName only after its value finishes
                            if (ch != '[') lastName = ""
                        }
                    }
                    out.append(ch)
                    i++
                }
            }
        }
        return out.toString()
    }

    private fun tryParseIndirectRef(s: String, start: Int): Pair<Int, Int>? {
        var j = start
        while (j < s.length && s[j].isDigit()) j++
        if (j == start) return null
        val objNum = s.substring(start, j).toIntOrNull() ?: return null

        val ws1 = j
        while (j < s.length && isPdfWhitespace(s[j])) j++
        if (j == ws1 || j >= s.length) return null

        val genStart = j
        while (j < s.length && s[j].isDigit()) j++
        if (j == genStart || s.substring(genStart, j) != "0") return null

        val ws2 = j
        while (j < s.length && isPdfWhitespace(s[j])) j++
        if (j == ws2 || j >= s.length || s[j] != 'R') return null

        val afterR = j + 1
        if (afterR < s.length && !isPdfDelimiterOrSpace(s[afterR])) return null
        return objNum to afterR
    }

    private fun isTokenBoundaryBefore(s: String, idx: Int): Boolean {
        return idx == 0 || isPdfDelimiterOrSpace(s[idx - 1])
    }

    private fun isPdfWhitespace(c: Char): Boolean {
        return c == ' ' || c == '\t' || c == '\n' || c == '\r' || c == '\u000C' || c == '\u0000'
    }

    private fun isPdfDelimiterOrSpace(c: Char): Boolean {
        return isPdfWhitespace(c) || c == '[' || c == ']' || c == '<' || c == '>' ||
            c == '(' || c == ')' || c == '/' || c == '{' || c == '}' || c == '%'
    }

    private class CountingOutputStream(out: OutputStream) : FilterOutputStream(out) {
        var bytesWritten: Long = 0L
            private set

        override fun write(b: Int) {
            out.write(b)
            bytesWritten++
        }

        override fun write(b: ByteArray, off: Int, len: Int) {
            out.write(b, off, len)
            bytesWritten += len
        }

        fun writeAscii(text: String) {
            val bytes = text.toByteArray(Charsets.ISO_8859_1)
            write(bytes, 0, bytes.size)
        }
    }
}
