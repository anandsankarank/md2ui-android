package com.amdui.entity

enum class MarkdownMediaKind {
    Video,
    Audio,
    Embed
}

data class MarkdownMedia(
    val id: String = java.util.UUID.randomUUID().toString(),
    val kind: MarkdownMediaKind,
    val url: String,
    val title: String? = null,
    val artist: String? = null,
    val posterUrl: String? = null,
    val aspectRatio: Double? = null,
    val width: Double? = null,
    val height: Double? = null,
    val autoplay: Boolean = false,
    val loop: Boolean = false,
    val muted: Boolean = false,
    val controls: Boolean = true,
    val style: String? = null
) {
    val resolvedEmbedUrl: String?
        get() {
            val raw = url.trim()
            if (raw.isEmpty()) return null
            if (raw.contains("youtube.com/watch")) {
                val videoId = Regex("""[?&]v=([^&]+)""").find(raw)?.groupValues?.get(1)
                if (videoId != null) {
                    return "https://www.youtube-nocookie.com/embed/$videoId?playsinline=1&enablejsapi=1"
                }
            } else if (raw.contains("youtu.be/")) {
                val videoId = raw.substringAfter("youtu.be/").substringBefore("?").substringBefore("/")
                if (videoId.isNotEmpty()) {
                    return "https://www.youtube-nocookie.com/embed/$videoId?playsinline=1&enablejsapi=1"
                }
            } else if (raw.contains("youtube.com/shorts/")) {
                val videoId = raw.substringAfter("youtube.com/shorts/").substringBefore("?").substringBefore("/")
                if (videoId.isNotEmpty()) {
                    return "https://www.youtube-nocookie.com/embed/$videoId?playsinline=1&enablejsapi=1"
                }
            } else if (raw.contains("youtube.com/embed/")) {
                val nocookie = raw.replace("youtube.com/embed/", "youtube-nocookie.com/embed/")
                return if (!nocookie.contains("playsinline=1")) {
                    val sep = if (nocookie.contains("?")) "&" else "?"
                    "$nocookie${sep}playsinline=1&enablejsapi=1"
                } else nocookie
            } else if (raw.contains("vimeo.com/") && !raw.contains("player.vimeo.com")) {
                val videoId = raw.substringAfter("vimeo.com/").substringBefore("?").substringBefore("/")
                if (videoId.isNotEmpty()) {
                    return "https://player.vimeo.com/video/$videoId"
                }
            }
            return raw
        }
}

object MarkdownMediaParser {
    fun detectKind(alt: String, url: String): MarkdownMediaKind? {
        val lowerAlt = alt.trim().lowercase()
        val lowerUrl = url.trim().lowercase()
        if (lowerAlt.startsWith("video:") || lowerAlt == "video") return MarkdownMediaKind.Video
        if (lowerAlt.startsWith("audio:") || lowerAlt == "audio") return MarkdownMediaKind.Audio
        if (lowerAlt.startsWith("embed:") || lowerAlt == "embed" || lowerAlt.startsWith("youtube") || lowerAlt.startsWith("vimeo")) return MarkdownMediaKind.Embed

        if (lowerUrl.endsWith(".mp4") || lowerUrl.endsWith(".mov") || lowerUrl.endsWith(".m3u8") || lowerUrl.endsWith(".webm")) {
            return MarkdownMediaKind.Video
        }
        if (lowerUrl.endsWith(".mp3") || lowerUrl.endsWith(".m4a") || lowerUrl.endsWith(".wav") || lowerUrl.endsWith(".aac")) {
            return MarkdownMediaKind.Audio
        }
        if (lowerUrl.contains("youtube.com/") || lowerUrl.contains("youtu.be/") || lowerUrl.contains("vimeo.com/")) {
            return MarkdownMediaKind.Embed
        }
        return null
    }

    fun extractTitle(alt: String): String? {
        val trimmed = alt.trim()
        val colonIdx = trimmed.indexOf(':')
        if (colonIdx != -1) {
            val after = trimmed.substring(colonIdx + 1).trim()
            return cleanQuotes(after)
        }
        val lower = trimmed.lowercase()
        if (lower == "video" || lower == "audio" || lower == "embed" || lower == "youtube" || lower == "vimeo") {
            return null
        }
        return trimmed.ifEmpty { null }
    }

    fun parseAspectRatio(string: String): Double? {
        val cleaned = string.trim()
        if (cleaned.contains('/')) {
            val parts = cleaned.split('/')
            if (parts.size == 2) {
                val w = parts[0].toDoubleOrNull()
                val h = parts[1].toDoubleOrNull()
                if (w != null && h != null && h > 0) return w / h
            }
        } else if (cleaned.contains(':')) {
            val parts = cleaned.split(':')
            if (parts.size == 2) {
                val w = parts[0].toDoubleOrNull()
                val h = parts[1].toDoubleOrNull()
                if (w != null && h != null && h > 0) return w / h
            }
        }
        return cleaned.toDoubleOrNull()
    }

    fun cleanQuotes(s: String): String {
        var str = s.trim()
        if ((str.startsWith("\"") && str.endsWith("\"")) || (str.startsWith("'") && str.endsWith("'"))) {
            if (str.length >= 2) {
                str = str.substring(1, str.length - 1)
            }
        }
        return str
    }

    fun parseAttributes(text: String): Map<String, String> {
        var cleanText = text.trim()
        if ((cleanText.startsWith("(") && cleanText.endsWith(")")) || (cleanText.startsWith("{") && cleanText.endsWith("}"))) {
            cleanText = cleanText.substring(1, cleanText.length - 1).trim()
        }
        val result = mutableMapOf<String, String>()

        // 1. Match key: "value", key: 'value', or key: value
        val attrRegex = Regex("""([\w-]+)\s*:\s*(?:"([^"]*)"|'([^']*)'|([^\s"'()]+))""")
        for (match in attrRegex.findAll(cleanText)) {
            val key = match.groupValues[1].lowercase()
            val v1 = match.groupValues[2]
            val v2 = match.groupValues[3]
            val v3 = match.groupValues[4]
            val value = when {
                match.value.contains("\"") -> v1
                match.value.contains("'") -> v2
                else -> v3
            }
            result[key] = value.trim()
        }

        // 2. Also match standalone URLs or boolean flags
        val stripped = attrRegex.replace(cleanText, " ").trim()
        if (stripped.isNotEmpty()) {
            val tokens = stripped.split(Regex("""\s+""")).filter { it.isNotEmpty() }
            for (rawToken in tokens) {
                val token = cleanQuotes(rawToken.trim().trim('(', ')', '{', '}'))
                if (token.isEmpty()) continue
                if (token.startsWith("http://") || token.startsWith("https://") || token.startsWith("/")) {
                    if (!result.containsKey("src") && !result.containsKey("url")) {
                        result["src"] = token
                    }
                } else if (token.lowercase() in setOf("autoplay", "loop", "muted", "controls")) {
                    result[token.lowercase()] = "true"
                }
            }
        }
        return result
    }

    fun buildMedia(
        kind: MarkdownMediaKind,
        url: String,
        defaultTitle: String? = null,
        attributes: Map<String, String>
    ): MarkdownMedia {
        val poster = attributes["poster"] ?: attributes["posterurl"] ?: attributes["thumb"] ?: attributes["thumbnail"]
        val width = attributes["width"]?.toDoubleOrNull()
        val height = attributes["height"]?.toDoubleOrNull()
        val ratioStr = attributes["ratio"] ?: attributes["aspectratio"] ?: attributes["aspect-ratio"]
        val ratio: Double? = if (ratioStr != null) {
            parseAspectRatio(ratioStr)
        } else if (width != null && height != null && width > 0 && height > 0) {
            width / height
        } else if (kind == MarkdownMediaKind.Video || kind == MarkdownMediaKind.Embed) {
            16.0 / 9.0
        } else null

        val autoplay = attributes["autoplay"] == "true" || attributes["autoplay"] == "1"
        val loop = attributes["loop"] == "true" || attributes["loop"] == "1"
        val muted = attributes["muted"] == "true" || attributes["muted"] == "1" || autoplay
        val controls = attributes["controls"] != "false" && attributes["controls"] != "0"
        val artist = attributes["artist"] ?: attributes["author"]
        val title = attributes["title"] ?: defaultTitle
        val style = attributes["style"]

        return MarkdownMedia(
            kind = kind,
            url = url,
            title = title,
            artist = artist,
            posterUrl = poster,
            aspectRatio = ratio,
            width = width,
            height = height,
            autoplay = autoplay,
            loop = loop,
            muted = muted,
            controls = controls,
            style = style
        )
    }
}
