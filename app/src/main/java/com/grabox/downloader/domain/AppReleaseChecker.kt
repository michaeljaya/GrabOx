package com.grabox.downloader.domain

import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

data class AppUpdateInfo(
    val latestVersion: String,
    val tagName: String,
    val releaseUrl: String,
    val hasApkAsset: Boolean,
    val releaseNotes: String = "",
    val publishedAt: String? = null
)

data class LatestReleaseInfo(
    val version: String,
    val tagName: String,
    val releaseUrl: String,
    val releaseNotes: String,
    val publishedAt: String?,
    val hasApkAsset: Boolean,
    val isNewerThanCurrent: Boolean
)

sealed interface ReleaseNoteBlock {
    data class Heading(val text: String) : ReleaseNoteBlock
    data class Bullet(val text: String) : ReleaseNoteBlock
    data class Paragraph(val text: String) : ReleaseNoteBlock
}

data class EngineComponentVersion(
    val id: String,
    val displayName: String,
    val version: String,
    val isOtaUpdatable: Boolean
)

data class EngineStatusInfo(
    val ytDlpVersion: String? = null,
    val ffmpegVersion: String? = null,
    val pythonVersion: String? = null,
    val quickJsVersion: String? = null,
    val media3Version: String? = null,
    val upstreamEngineBundleVersion: String? = null,
    val upstreamMedia3Version: String? = null,
    val hasNewerUpstreamBundle: Boolean = false,
    val hasNewerUpstreamMedia3: Boolean = false,
    val updatedComponents: List<EngineComponentVersion> = emptyList()
) {
    fun allActiveComponents(): List<EngineComponentVersion> = buildList {
        ytDlpVersion?.takeIf { it.isNotBlank() }?.let {
            add(EngineComponentVersion("yt-dlp", "yt-dlp", it, isOtaUpdatable = true))
        }
        ffmpegVersion?.takeIf { it.isNotBlank() }?.let {
            add(EngineComponentVersion("ffmpeg", "FFmpeg", it, isOtaUpdatable = false))
        }
        media3Version?.takeIf { it.isNotBlank() }?.let {
            add(EngineComponentVersion("media3", "Media3 Player", it, isOtaUpdatable = false))
        }
        pythonVersion?.takeIf { it.isNotBlank() }?.let {
            add(EngineComponentVersion("python", "Python", it, isOtaUpdatable = false))
        }
        quickJsVersion?.takeIf { it.isNotBlank() }?.let {
            add(EngineComponentVersion("quickjs", "QuickJS", it, isOtaUpdatable = false))
        }
    }

    fun compactSummaryLabel(): String {
        val count = allActiveComponents().size.coerceAtLeast(1)
        return "$count komponen"
    }
}

object AppReleaseChecker {

    const val RELEASES_PAGE_URL = "https://github.com/michaeljaya/GrabOx/releases"
    const val LATEST_RELEASE_API_URL = "https://api.github.com/repos/michaeljaya/GrabOx/releases/latest"

    private val allowedGitHubHosts = setOf("api.github.com", "github.com")
    private val releasePagePrefix = "https://github.com/michaeljaya/GrabOx/releases"
    private const val MAX_RESPONSE_BYTES = 256 * 1024

    fun fetchLatestApkUpdate(currentVersion: String): Result<AppUpdateInfo?> = runCatching {
        val info = fetchLatestReleaseInfo(currentVersion).getOrThrow() ?: return@runCatching null
        if (!info.isNewerThanCurrent || !info.hasApkAsset) return@runCatching null
        AppUpdateInfo(
            latestVersion = info.version,
            tagName = info.tagName,
            releaseUrl = info.releaseUrl,
            hasApkAsset = true,
            releaseNotes = info.releaseNotes,
            publishedAt = info.publishedAt
        )
    }

    fun fetchLatestReleaseInfo(currentVersion: String): Result<LatestReleaseInfo?> = runCatching {
        val jsonText = executeHttpsGet(
            initialUrl = LATEST_RELEASE_API_URL,
            allowedHosts = allowedGitHubHosts,
            acceptHeader = "application/vnd.github+json"
        ) ?: return@runCatching null
        parseLatestReleaseJson(jsonText, currentVersion)
    }

    fun fetchLatestStableMavenVersion(metadataUrl: String): String? {
        val xmlText = executeHttpsGet(
            initialUrl = metadataUrl,
            allowedHosts = setOf("repo1.maven.org", "dl.google.com"),
            acceptHeader = "application/xml, text/xml"
        ) ?: return null
        return parseMavenStableReleaseVersion(xmlText)
    }

    internal fun parseLatestApkReleaseJson(
        jsonText: String,
        currentVersion: String
    ): AppUpdateInfo? {
        val info = parseLatestReleaseJson(jsonText, currentVersion) ?: return null
        if (!info.isNewerThanCurrent || !info.hasApkAsset) {
            return null
        }
        return AppUpdateInfo(
            latestVersion = info.version,
            tagName = info.tagName,
            releaseUrl = info.releaseUrl,
            hasApkAsset = true,
            releaseNotes = info.releaseNotes,
            publishedAt = info.publishedAt
        )
    }

    internal fun parseLatestReleaseJson(
        jsonText: String,
        currentVersion: String
    ): LatestReleaseInfo? {
        if (jsonText.isBlank()) return null
        val root = MiniJsonParser.parseObject(jsonText) ?: return null
        val isDraft = root["draft"] as? Boolean ?: false
        val isPrerelease = root["prerelease"] as? Boolean ?: false
        if (isDraft || isPrerelease) {
            return null
        }
        val tagName = (root["tag_name"] as? String)?.trim().orEmpty()
        if (tagName.isEmpty()) {
            return null
        }

        val assets = root["assets"] as? List<*>
        val hasApk = assets?.any { entry ->
            val map = entry as? Map<*, *> ?: return@any false
            val assetName = (map["name"] as? String)?.trim().orEmpty()
            assetName.endsWith(".apk", ignoreCase = true)
        } == true

        val safeReleaseUrl = sanitizeReleasePageUrl(root["html_url"] as? String)
        val normalizedVersion = tagName.removePrefix("v").removePrefix("V").trim()
        val rawBody = (root["body"] as? String).orEmpty()
            .replace("\r\n", "\n")
            .replace("\r", "\n")
            .trim()
            .take(MAX_RELEASE_NOTES_CHARS)
        val publishedAt = (root["published_at"] as? String)?.trim()?.takeIf { it.isNotEmpty() }

        return LatestReleaseInfo(
            version = normalizedVersion,
            tagName = tagName,
            releaseUrl = safeReleaseUrl,
            releaseNotes = rawBody,
            publishedAt = publishedAt,
            hasApkAsset = hasApk,
            isNewerThanCurrent = isVersionNewer(tagName, currentVersion)
        )
    }

    internal fun parseReleaseNotes(rawBody: String?): List<ReleaseNoteBlock> {
        val cleaned = rawBody.orEmpty()
            .replace("\r\n", "\n")
            .replace("\r", "\n")
            .trim()
            .take(MAX_RELEASE_NOTES_CHARS)
        if (cleaned.isEmpty()) return emptyList()

        return buildList {
            val paragraphBuf = StringBuilder()
            fun flushParagraph() {
                val text = stripSimpleMarkdown(paragraphBuf.toString().trim())
                paragraphBuf.setLength(0)
                if (text.isNotEmpty()) add(ReleaseNoteBlock.Paragraph(text))
            }

            for (rawLine in cleaned.lineSequence()) {
                val line = rawLine.trim()
                if (line.isEmpty()) {
                    flushParagraph()
                    continue
                }
                when {
                    line.startsWith("#") -> {
                        flushParagraph()
                        val headingText = stripSimpleMarkdown(line.trimStart('#').trim())
                        if (headingText.isNotEmpty()) add(ReleaseNoteBlock.Heading(headingText))
                    }
                    line.startsWith("- ") || line.startsWith("* ") || line.startsWith("• ") -> {
                        flushParagraph()
                        val bulletText = stripSimpleMarkdown(line.drop(2).trim())
                        if (bulletText.isNotEmpty()) add(ReleaseNoteBlock.Bullet(bulletText))
                    }
                    Regex("""^\d+\.\s+""").containsMatchIn(line) -> {
                        flushParagraph()
                        val bulletText = stripSimpleMarkdown(line.replaceFirst(Regex("""^\d+\.\s+"""), "").trim())
                        if (bulletText.isNotEmpty()) add(ReleaseNoteBlock.Bullet(bulletText))
                    }
                    else -> {
                        if (paragraphBuf.isNotEmpty()) paragraphBuf.append(' ')
                        paragraphBuf.append(line)
                    }
                }
            }
            flushParagraph()
        }
    }

    internal fun formatReleaseDate(publishedAt: String?, language: AppLanguage): String? {
        val raw = publishedAt?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return runCatching {
            val parser = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
            val date = parser.parse(raw) ?: return@runCatching null
            val outPattern = if (language == AppLanguage.ENG) "MMM d, yyyy" else "d MMM yyyy"
            val outLocale = if (language == AppLanguage.ENG) Locale.US else Locale.forLanguageTag("id-ID")
            SimpleDateFormat(outPattern, outLocale).format(date)
        }.getOrNull()
    }

    private fun stripSimpleMarkdown(input: String): String {
        return input
            .replace(Regex("""\[([^\]]+)\]\([^)]+\)"""), "$1")
            .replace(Regex("""\*\*([^*]+)\*\*"""), "$1")
            .replace(Regex("""__([^_]+)__"""), "$1")
            .replace("`", "")
            .replace(Regex("""\s+"""), " ")
            .trim()
    }

    private const val MAX_RELEASE_NOTES_CHARS = 6_000

    private class MiniJsonParser(private val text: String) {
        private var pos = 0

        private fun skipWs() {
            while (pos < text.length && text[pos].isWhitespace()) pos++
        }

        fun readValue(): Any? {
            skipWs()
            if (pos >= text.length) error("Unexpected EOF")
            return when (val ch = text[pos]) {
                '{' -> readObject()
                '[' -> readArray()
                '"' -> readString()
                't', 'f' -> readBoolean()
                'n' -> readNull()
                else -> if (ch == '-' || ch.isDigit()) readNumber() else error("Unexpected char $ch")
            }
        }

        private fun readObject(): Map<String, Any?> {
            pos++ // '{'
            skipWs()
            val map = LinkedHashMap<String, Any?>()
            if (pos < text.length && text[pos] == '}') {
                pos++
                return map
            }
            while (pos < text.length) {
                skipWs()
                val key = readString()
                skipWs()
                if (pos >= text.length || text[pos] != ':') error("Expected ':'")
                pos++
                map[key] = readValue()
                skipWs()
                if (pos < text.length && text[pos] == ',') {
                    pos++
                    continue
                }
                if (pos < text.length && text[pos] == '}') {
                    pos++
                    return map
                }
                error("Malformed JSON object")
            }
            return map
        }

        private fun readArray(): List<Any?> {
            pos++ // '['
            skipWs()
            val list = ArrayList<Any?>()
            if (pos < text.length && text[pos] == ']') {
                pos++
                return list
            }
            while (pos < text.length) {
                list.add(readValue())
                skipWs()
                if (pos < text.length && text[pos] == ',') {
                    pos++
                    continue
                }
                if (pos < text.length && text[pos] == ']') {
                    pos++
                    return list
                }
                error("Malformed JSON array")
            }
            return list
        }

        private fun readString(): String {
            if (pos >= text.length || text[pos] != '"') error("Expected '\"'")
            pos++
            val sb = StringBuilder()
            while (pos < text.length) {
                val ch = text[pos++]
                if (ch == '"') return sb.toString()
                if (ch == '\\') {
                    if (pos >= text.length) break
                    when (val esc = text[pos++]) {
                        '"', '\\', '/' -> sb.append(esc)
                        'b' -> sb.append('\b')
                        'f' -> sb.append('\u000C')
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        'u' -> {
                            if (pos + 4 <= text.length) {
                                val hex = text.substring(pos, pos + 4)
                                sb.append(hex.toInt(16).toChar())
                                pos += 4
                            }
                        }
                        else -> sb.append(esc)
                    }
                } else {
                    sb.append(ch)
                }
            }
            error("Unterminated string")
        }

        private fun readBoolean(): Boolean {
            return if (text.startsWith("true", pos)) {
                pos += 4
                true
            } else if (text.startsWith("false", pos)) {
                pos += 5
                false
            } else {
                error("Invalid boolean")
            }
        }

        private fun readNull(): Any? {
            if (text.startsWith("null", pos)) {
                pos += 4
                return null
            }
            error("Invalid null")
        }

        private fun readNumber(): Number {
            val start = pos
            while (pos < text.length && (text[pos].isDigit() || text[pos] in "-+.eE")) {
                pos++
            }
            val raw = text.substring(start, pos)
            return if ('.' in raw || 'e' in raw || 'E' in raw) raw.toDouble() else raw.toLong()
        }

        companion object {
            fun parseObject(json: String): Map<String, Any?>? {
                return runCatching {
                    @Suppress("UNCHECKED_CAST")
                    MiniJsonParser(json).readValue() as? Map<String, Any?>
                }.getOrNull()
            }
        }
    }

    internal fun sanitizeReleasePageUrl(rawUrl: String?): String {
        val candidate = rawUrl?.trim().orEmpty()
        if (!candidate.startsWith(releasePagePrefix, ignoreCase = false)) {
            return RELEASES_PAGE_URL
        }
        val parsed = runCatching { URI(candidate) }.getOrNull() ?: return RELEASES_PAGE_URL
        return if (parsed.scheme == "https" &&
            parsed.host.equals("github.com", ignoreCase = true) &&
            parsed.userInfo.isNullOrEmpty()
        ) {
            candidate
        } else {
            RELEASES_PAGE_URL
        }
    }

    internal fun parseSemanticVersionParts(rawVersion: String?): List<Int>? {
        val trimmed = rawVersion?.trim()?.removePrefix("v")?.removePrefix("V")?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        // Reject pre-release/dev tags so only stable releases ever qualify
        val lower = trimmed.lowercase()
        if ("-" in lower && (
                "alpha" in lower || "beta" in lower || "rc" in lower ||
                    "dev" in lower || "snapshot" in lower || "pre" in lower
                )
        ) {
            return null
        }
        val numericPrefix = trimmed.takeWhile { it.isDigit() || it == '.' }
        if (numericPrefix.isEmpty()) return null
        val segments = numericPrefix.split('.').filter { it.isNotEmpty() }
        if (segments.isEmpty()) return null
        return segments.map { part -> part.toIntOrNull() ?: return null }
    }

    internal fun isVersionNewer(candidateVersion: String?, currentVersion: String?): Boolean {
        val cand = parseSemanticVersionParts(candidateVersion) ?: return false
        val curr = parseSemanticVersionParts(currentVersion) ?: return false
        val count = maxOf(cand.size, curr.size)
        for (i in 0 until count) {
            val a = cand.getOrElse(i) { 0 }
            val b = curr.getOrElse(i) { 0 }
            if (a != b) return a > b
        }
        return false
    }

    internal fun parseMavenStableReleaseVersion(xmlText: String): String? {
        val releaseMatch = Regex("""<release>\s*([^<\s]+)\s*</release>""").find(xmlText)?.groupValues?.getOrNull(1)
        if (parseSemanticVersionParts(releaseMatch) != null) {
            return releaseMatch
        }
        val versions = Regex("""<version>\s*([^<\s]+)\s*</version>""")
            .findAll(xmlText)
            .mapNotNull { m ->
                val ver = m.groupValues.getOrNull(1)
                if (parseSemanticVersionParts(ver) != null) ver else null
            }
            .toList()
        if (versions.isEmpty()) return null
        var best = versions.first()
        for (candidate in versions.drop(1)) {
            if (isVersionNewer(candidate, best)) {
                best = candidate
            }
        }
        return best
    }

    private fun executeHttpsGet(
        initialUrl: String,
        allowedHosts: Set<String>,
        acceptHeader: String
    ): String? {
        var currentUrl = initialUrl
        repeat(4) { hop ->
            val uri = runCatching { URI(currentUrl) }.getOrNull() ?: return null
            val host = uri.host?.lowercase().orEmpty()
            if (!uri.scheme.equals("https", ignoreCase = true) ||
                !uri.userInfo.isNullOrEmpty() ||
                host !in allowedHosts
            ) {
                return null
            }
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 6_000
                readTimeout = 6_000
                setRequestProperty("Accept", acceptHeader)
                setRequestProperty("User-Agent", "GrabOx-Android")
            }
            try {
                val code = conn.responseCode
                if (code in 300..399 && hop < 3) {
                    val loc = conn.getHeaderField("Location").orEmpty()
                    if (loc.isBlank()) return null
                    currentUrl = uri.resolve(loc).toString()
                } else if (code in 200..299) {
                    return readBoundedText(conn)
                } else {
                    return null
                }
            } finally {
                conn.disconnect()
            }
        }
        return null
    }

    private fun readBoundedText(conn: HttpURLConnection): String {
        val sb = StringBuilder()
        BufferedReader(InputStreamReader(conn.inputStream, StandardCharsets.UTF_8)).use { reader ->
            val buf = CharArray(4096)
            var total = 0
            while (true) {
                val r = reader.read(buf)
                if (r <= 0) break
                total += r
                if (total > MAX_RESPONSE_BYTES) break
                sb.append(buf, 0, r)
            }
        }
        return sb.toString()
    }
}
