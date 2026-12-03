package com.grabox.downloader.domain

object FilenameSanitizer {

    private val illegalChars = Regex("""[<>:"/\\|?*\u0000-\u001F]""")
    private val multiWhitespace = Regex("""\s+""")
    private val reservedWindowsNames = setOf(
        "CON", "PRN", "AUX", "NUL",
        "COM1", "COM2", "COM3", "COM4", "COM5", "COM6", "COM7", "COM8", "COM9",
        "LPT1", "LPT2", "LPT3", "LPT4", "LPT5", "LPT6", "LPT7", "LPT8", "LPT9"
    )

    fun sanitizeBaseName(rawTitle: String?, fallback: String = "GrabOx_Media"): String {
        if (rawTitle.isNullOrBlank()) return fallback

        var cleaned = rawTitle
            .replace(Regex("""\.{2,}"""), "_")
            .replace(illegalChars, "_")
            .replace(multiWhitespace, " ")
            .trim(' ', '.', '_')

        if (cleaned.isEmpty()) return fallback

        if (cleaned.uppercase() in reservedWindowsNames) {
            cleaned = "${cleaned}_media"
        }

        if (cleaned.length > 80) {
            cleaned = cleaned.substring(0, 80).trim().trimEnd('.')
        }

        return cleaned.ifEmpty { fallback }
    }

    fun buildDownloadFileName(
        title: String?,
        qualityTag: String,
        extension: String
    ): String {
        val base = sanitizeBaseName(title)
        val safeTag = sanitizeBaseName(qualityTag, fallback = "media")
            .replace(' ', '_')
        val safeExt = extension.lowercase().filter { it.isLetterOrDigit() }.ifEmpty { "bin" }
        return "${base}_$safeTag.$safeExt"
    }

    fun buildTargetFileName(
        customName: String?,
        originalTitle: String?,
        qualityTag: String,
        extension: String
    ): String {
        val defaultBase = sanitizeBaseName(originalTitle)
        val safeExt = extension.lowercase().filter { it.isLetterOrDigit() }.ifEmpty { "bin" }
        val withoutTypedExt = customName
            ?.trim()
            ?.let { raw ->
                if (raw.lowercase().endsWith(".$safeExt")) {
                    raw.dropLast(safeExt.length + 1)
                } else {
                    raw
                }
            }
        val cleanedCustom = sanitizeBaseName(withoutTypedExt, fallback = "")
        return if (cleanedCustom.isNotEmpty() && cleanedCustom != defaultBase) {
            "$cleanedCustom.$safeExt"
        } else {
            buildDownloadFileName(
                title = defaultBase,
                qualityTag = qualityTag,
                extension = safeExt
            )
        }
    }
}
