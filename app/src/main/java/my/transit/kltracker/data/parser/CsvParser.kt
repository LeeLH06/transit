package my.transit.kltracker.data.parser

/**
 * RFC-4180 aware CSV line parser that handles quoted fields, escaped quotes (""),
 * and UTF-8 BOM stripping on header rows.
 */
object CsvParser {

    fun parseHeader(rawLine: String): Map<String, Int> {
        val cleaned = rawLine.removePrefix("\uFEFF")
        val cols = parseLine(cleaned)
        val map = HashMap<String, Int>(cols.size * 2)
        cols.forEachIndexed { index, name ->
            map[name.trim()] = index
        }
        return map
    }

    fun parseLine(line: String): List<String> {
        val result = ArrayList<String>(12)
        val current = StringBuilder()
        var inQuotes = false
        var i = 0
        val len = line.length

        while (i < len) {
            val ch = line[i]
            when {
                inQuotes -> {
                    if (ch == '"') {
                        if (i + 1 < len && line[i + 1] == '"') {
                            current.append('"')
                            i++
                        } else {
                            inQuotes = false
                        }
                    } else {
                        current.append(ch)
                    }
                }
                ch == '"' -> inQuotes = true
                ch == ',' -> {
                    result.add(current.toString())
                    current.setLength(0)
                }
                ch != '\r' -> current.append(ch)
            }
            i++
        }
        result.add(current.toString())
        return result
    }

    fun get(cols: List<String>, header: Map<String, Int>, name: String): String {
        val idx = header[name] ?: return ""
        return if (idx in cols.indices) cols[idx].trim() else ""
    }
}
