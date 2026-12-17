package me.bmax.apatch.util

/**
 * Lightweight INI parser for `kptools -l` output (sections like `[kpimg]`, `[kernel]`, `[extra 0]`).
 */
object SimpleIni {
    fun parse(text: String): Map<String, Map<String, String>> {
        val sections = linkedMapOf<String, MutableMap<String, String>>()
        var currentSection: MutableMap<String, String>? = null

        for (rawLine in text.lineSequence()) {
            val line = rawLine.trim()
            if (line.isEmpty() || line.startsWith("#") || line.startsWith(";")) continue
            if (line.startsWith("[") && line.endsWith("]")) {
                val name = line.substring(1, line.length - 1).trim()
                currentSection = sections.getOrPut(name) { linkedMapOf() }
            } else {
                val eq = line.indexOf('=')
                if (eq > 0 && currentSection != null) {
                    val key = line.substring(0, eq).trim()
                    val value = line.substring(eq + 1).trim()
                    currentSection[key] = value
                }
            }
        }
        return sections
    }
}
