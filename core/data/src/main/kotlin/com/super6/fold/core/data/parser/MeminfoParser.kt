package com.super6.fold.core.data.parser

data class ProcessMemoryEntry(
    val packageName: String,
    val pssMb: Double,
)

data class MemoryOverview(
    val totalRamMb: Int?,
    val usedRamMb: Int?,
    val freeRamMb: Int?,
    val zramUsedMb: Int?,
    val perPackagePssMb: Map<String, Double>,
) {
    val topConsumers: List<ProcessMemoryEntry>
        get() = perPackagePssMb.entries
            .sortedByDescending { it.value }
            .map { ProcessMemoryEntry(it.key, it.value) }
}

object MeminfoParser {

    // Matches lines like: "    428,120K: com.android.systemui (pid 2345 / activities)"
    private val processPssRegex = Regex("""^\s*([\d,]+)K:\s+([a-zA-Z0-9._]+)(?::[^\s(]+)?\s+\(pid\b""")
    private val totalRamRegex = Regex("""^\s*Total RAM:\s*([\d,]+)K""")
    private val freeRamRegex = Regex("""^\s*Free RAM:\s*([\d,]+)K""")
    private val usedRamRegex = Regex("""^\s*Used RAM:\s*([\d,]+)K""")
    private val zramRegex = Regex("""^\s*ZRAM:\s*([\d,]+)K""")

    fun parse(rawOutput: String): MemoryOverview {
        var inPssByProcess = false
        val pssByPkgKb = mutableMapOf<String, Long>()
        var totalRamKb: Long? = null
        var freeRamKb: Long? = null
        var usedRamKb: Long? = null
        var zramKb: Long? = null

        for (line in rawOutput.lineSequence()) {
            val trimmed = line.trim()
            if (trimmed.startsWith("Total PSS by process:")) {
                inPssByProcess = true
                continue
            }
            if (inPssByProcess && (trimmed.isEmpty() || trimmed.startsWith("Total PSS by "))) {
                inPssByProcess = false
            }

            if (inPssByProcess) {
                val match = processPssRegex.find(line)
                if (match != null) {
                    val kb = match.groupValues[1].replace(",", "").toLongOrNull() ?: continue
                    val pkg = match.groupValues[2]
                    if (pkg.contains('.')) {
                        pssByPkgKb[pkg] = (pssByPkgKb[pkg] ?: 0L) + kb
                    }
                }
                continue
            }

            if (totalRamKb == null) totalRamRegex.find(line)?.let { totalRamKb = parseKb(it.groupValues[1]) }
            if (freeRamKb == null) freeRamRegex.find(line)?.let { freeRamKb = parseKb(it.groupValues[1]) }
            if (usedRamKb == null) usedRamRegex.find(line)?.let { usedRamKb = parseKb(it.groupValues[1]) }
            if (zramKb == null) zramRegex.find(line)?.let { zramKb = parseKb(it.groupValues[1]) }
        }

        val perPackageMb = pssByPkgKb.mapValues { (_, kb) -> kb / 1024.0 }
        return MemoryOverview(
            totalRamMb = totalRamKb?.let { (it / 1024L).toInt() },
            usedRamMb = usedRamKb?.let { (it / 1024L).toInt() },
            freeRamMb = freeRamKb?.let { (it / 1024L).toInt() },
            zramUsedMb = zramKb?.let { (it / 1024L).toInt() },
            perPackagePssMb = perPackageMb,
        )
    }

    private fun parseKb(raw: String): Long? = raw.replace(",", "").toLongOrNull()
}
