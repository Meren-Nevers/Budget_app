package com.merennevers.budget.data.exporter

import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory

object XlsxReader {

    fun read(bytes: ByteArray): List<Pair<String, List<List<String>>>> {
        val entries = mutableMapOf<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            var e = zip.nextEntry
            while (e != null) {
                if (!e.isDirectory) entries[e.name] = zip.readBytes()
                e = zip.nextEntry
            }
        }
        if (entries.isEmpty()) return emptyList()
        val shared = entries["xl/sharedStrings.xml"]?.let { parseSharedStrings(it) } ?: emptyList()
        val workbookXml = entries["xl/workbook.xml"]?.toString(Charsets.UTF_8) ?: return emptyList()
        val rels = parseRels(entries["xl/_rels/workbook.xml.rels"]?.toString(Charsets.UTF_8) ?: "")
        val sheets = parseWorkbookSheets(workbookXml)
        return sheets.mapIndexedNotNull { index, (name, rId) ->
            var target = rels[rId]
            if (target == null && rId.isNotBlank()) {
                target = rels.entries.firstOrNull { it.key.endsWith(rId) }?.value
            }
            val path = if (target != null) {
                when {
                    target.startsWith("/") -> target.removePrefix("/")
                    target.startsWith("xl/") -> target
                    else -> "xl/$target"
                }
            } else {
                "xl/worksheets/sheet${index + 1}.xml"
            }
            val xml = entries[path]?.toString(Charsets.UTF_8) ?: return@mapIndexedNotNull null
            name to parseSheet(xml, shared)
        }
    }

    private fun newParser(xml: String): XmlPullParser =
        XmlPullParserFactory.newInstance().newPullParser().apply {
            setInput(ByteArrayInputStream(xml.toByteArray(Charsets.UTF_8)), "UTF-8")
        }

    private fun parseWorkbookSheets(xml: String): List<Pair<String, String>> {
        val out = mutableListOf<Pair<String, String>>()
        val p = newParser(xml)
        var event = p.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG && p.name == "sheet") {
                val name = p.getAttributeValue(null, "name") ?: ""
                val rid = p.getAttributeValue(
                    "http://schemas.openxmlformats.org/officeDocument/2006/relationships", "id"
                ) ?: p.getAttributeValue(null, "r:id") ?: ""
                out += name to rid
            }
            event = p.next()
        }
        return out
    }

    private fun parseRels(xml: String): Map<String, String> {
        val out = mutableMapOf<String, String>()
        if (xml.isBlank()) return out
        val p = newParser(xml)
        var event = p.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG && p.name == "Relationship") {
                out[p.getAttributeValue(null, "Id") ?: ""] = p.getAttributeValue(null, "Target") ?: ""
            }
            event = p.next()
        }
        return out
    }

    private fun parseSharedStrings(xml: ByteArray): List<String> {
        val out = mutableListOf<String>()
        val p = newParser(xml.toString(Charsets.UTF_8))
        var event = p.eventType
        var inSi = false
        val current = StringBuilder()
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> if (p.name == "si") { inSi = true; current.setLength(0) }
                XmlPullParser.TEXT -> if (inSi) current.append(p.text ?: "")
                XmlPullParser.END_TAG -> if (p.name == "si") { out += current.toString(); inSi = false }
            }
            event = p.next()
        }
        return out
    }

    private fun colIndexFromRef(ref: String): Int {
        var idx = 0
        for (ch in ref) {
            if (ch.isLetter()) idx = idx * 26 + (ch.uppercaseChar() - 'A' + 1)
            else break
        }
        return (idx - 1).coerceAtLeast(0)
    }

    private fun parseSheet(xml: String, shared: List<String>): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        val p = newParser(xml)
        var row: MutableList<String>? = null
        var cellType: String? = null
        var colIndex = 0
        val text = StringBuilder()
        var inCell = false
        var event = p.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> when (p.name) {
                    "row" -> row = mutableListOf()
                    "c" -> {
                        inCell = true
                        cellType = p.getAttributeValue(null, "t")
                        colIndex = p.getAttributeValue(null, "r")?.let { colIndexFromRef(it) } ?: (row?.size ?: 0)
                        text.setLength(0)
                    }
                }
                XmlPullParser.TEXT -> if (inCell) text.append(p.text ?: "")
                XmlPullParser.END_TAG -> when (p.name) {
                    "c" -> {
                        val r = row
                        if (inCell && r != null) {
                            val raw = text.toString().trim()
                            val value = if (cellType == "s") shared.getOrNull(raw.toIntOrNull() ?: -1) ?: "" else raw
                            while (r.size <= colIndex) r.add("")
                            r[colIndex] = value
                        }
                        inCell = false
                    }
                    "row" -> {
                        val r = row
                        if (r != null) rows += r
                        row = null
                    }
                }
            }
            event = p.next()
        }
        return rows
    }
}
