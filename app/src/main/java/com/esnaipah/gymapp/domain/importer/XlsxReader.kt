package com.esnaipah.gymapp.domain.importer

import org.w3c.dom.Element
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory

/** Full de càlcul en memòria: valors (String o Double) indexats per fila i columna (base 1). */
class Sheet(val name: String, private val cells: Map<Long, Any>) {
    val maxRow: Int = cells.keys.maxOfOrNull { (it shr 16).toInt() } ?: 0
    val maxCol: Int = cells.keys.maxOfOrNull { (it and 0xFFFF).toInt() } ?: 0

    operator fun get(row: Int, col: Int): Any? = cells[key(row, col)]

    fun string(row: Int, col: Int): String? = (get(row, col) as? String)?.trim()?.takeIf { it.isNotEmpty() }
    fun number(row: Int, col: Int): Double? = when (val v = get(row, col)) {
        is Double -> v
        is String -> v.trim().replace(',', '.').toDoubleOrNull()
        else -> null
    }

    companion object {
        fun key(row: Int, col: Int): Long = (row.toLong() shl 16) or col.toLong()

        /** Crea un full a partir d'una graella de text (p. ex. cel·les copiades i enganxades). */
        fun fromGrid(name: String, rows: List<List<String>>): Sheet {
            val map = HashMap<Long, Any>()
            rows.forEachIndexed { r, cols ->
                cols.forEachIndexed { c, raw ->
                    val v = raw.trim()
                    if (v.isNotEmpty()) map[key(r + 1, c + 1)] = v.replace(',', '.').toDoubleOrNull() ?: v
                }
            }
            return Sheet(name, map)
        }
    }
}

/**
 * Lector mínim de fitxers .xlsx (un .xlsx és un zip amb XML a dins).
 * No necessita cap llibreria externa i funciona igual a Android i a les proves.
 */
object XlsxReader {

    fun read(bytes: ByteArray): List<Sheet> = read(ByteArrayInputStream(bytes))

    fun read(input: InputStream): List<Sheet> {
        val files = HashMap<String, ByteArray>()
        ZipInputStream(input).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                val name = entry.name.trimStart('/')
                if (!entry.isDirectory && name.startsWith("xl/") && (name.endsWith(".xml") || name.endsWith(".rels"))) {
                    files[name] = zip.readBytes()
                }
            }
        }
        val workbookXml = files["xl/workbook.xml"] ?: throw ImportException("not_xlsx")
        val shared = files["xl/sharedStrings.xml"]?.let { parseSharedStrings(it) } ?: emptyList()
        val rels = files["xl/_rels/workbook.xml.rels"]?.let { parseRels(it) } ?: emptyMap()

        val wb = parse(workbookXml)
        val sheets = mutableListOf<Sheet>()
        val sheetEls = wb.getElementsByTagNameNS("*", "sheet")
        for (i in 0 until sheetEls.length) {
            val el = sheetEls.item(i) as Element
            val name = el.getAttribute("name")
            val rid = el.getAttributeNS("http://schemas.openxmlformats.org/officeDocument/2006/relationships", "id")
                .ifEmpty { el.getAttribute("r:id") }
            var target = rels[rid] ?: "worksheets/sheet${i + 1}.xml"
            target = target.trimStart('/')
            if (!target.startsWith("xl/")) target = "xl/$target"
            val xml = files[target] ?: continue
            sheets += Sheet(name, parseSheet(xml, shared))
        }
        return sheets
    }

    private fun factory(): DocumentBuilderFactory = DocumentBuilderFactory.newInstance().apply {
        isNamespaceAware = true
        // Protecció davant XML maliciós (entitats externes)
        runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
        runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
        isExpandEntityReferences = false
    }

    private fun parse(bytes: ByteArray) = factory().newDocumentBuilder().parse(ByteArrayInputStream(bytes))

    private fun textOf(el: Element): String {
        val ts = el.getElementsByTagNameNS("*", "t")
        val sb = StringBuilder()
        for (i in 0 until ts.length) {
            val t = ts.item(i) as Element
            // Ignorem la guia fonètica (<rPh>)
            if ((t.parentNode as? Element)?.localName == "rPh") continue
            sb.append(t.textContent)
        }
        return sb.toString()
    }

    private fun parseSharedStrings(bytes: ByteArray): List<String> {
        val doc = parse(bytes)
        val sis = doc.getElementsByTagNameNS("*", "si")
        return List(sis.length) { textOf(sis.item(it) as Element) }
    }

    private fun parseRels(bytes: ByteArray): Map<String, String> {
        val doc = parse(bytes)
        val rs = doc.getElementsByTagNameNS("*", "Relationship")
        val map = HashMap<String, String>()
        for (i in 0 until rs.length) {
            val r = rs.item(i) as Element
            map[r.getAttribute("Id")] = r.getAttribute("Target")
        }
        return map
    }

    private fun parseSheet(bytes: ByteArray, shared: List<String>): Map<Long, Any> {
        val doc = parse(bytes)
        val cs = doc.getElementsByTagNameNS("*", "c")
        val map = HashMap<Long, Any>(cs.length * 2)
        for (i in 0 until cs.length) {
            val c = cs.item(i) as Element
            val ref = c.getAttribute("r")
            if (ref.isEmpty()) continue
            val (row, col) = parseRef(ref) ?: continue
            val type = c.getAttribute("t")
            val vEl = c.getElementsByTagNameNS("*", "v").item(0)
            val value: Any? = when (type) {
                "inlineStr" -> textOf(c)
                "s" -> vEl?.textContent?.trim()?.toIntOrNull()?.let { shared.getOrNull(it) }
                "str", "e" -> vEl?.textContent
                "b" -> vEl?.textContent
                else -> vEl?.textContent?.trim()?.let { it.toDoubleOrNull() ?: it }
            }
            if (value != null && !(value is String && value.isEmpty())) map[Sheet.key(row, col)] = value
        }
        return map
    }

    /** "AB12" -> (12, 28) */
    fun parseRef(ref: String): Pair<Int, Int>? {
        var col = 0
        var i = 0
        while (i < ref.length && ref[i].isLetter()) {
            col = col * 26 + (ref[i].uppercaseChar() - 'A' + 1)
            i++
        }
        val row = ref.substring(i).toIntOrNull() ?: return null
        if (col == 0) return null
        return row to col
    }
}
