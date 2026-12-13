package com.example.core

import java.security.MessageDigest

data class SubjectInfo(
    val id: String,
    val titleHi: String,
    val shortTitleHi: String,
    val subtitleHi: String,
    val order: Int,
)

object Taxonomy {
    val SUBJECTS: List<SubjectInfo> = listOf(
        SubjectInfo(
            id = "itihas",
            titleHi = "राजस्थान का इतिहास",
            shortTitleHi = "इतिहास",
            subtitleHi = "सभ्यताएँ, राजवंश, 1857 एवं एकीकरण",
            order = 1
        ),
        SubjectInfo(
            id = "bhugol",
            titleHi = "राजस्थान का भूगोल",
            shortTitleHi = "भूगोल",
            subtitleHi = "संभाग, भौतिक प्रदेश, नदियाँ एवं खनिज",
            order = 2
        ),
        SubjectInfo(
            id = "kala_sanskriti",
            titleHi = "राजस्थान की कला, संस्कृति एवं साहित्य",
            shortTitleHi = "कला एवं संस्कृति",
            subtitleHi = "दुर्ग, चित्रकला, लोक देवता एवं साहित्य",
            order = 3
        ),
        SubjectInfo(
            id = "rajvyavastha",
            titleHi = "राजस्थान की राजव्यवस्था",
            shortTitleHi = "राजव्यवस्था",
            subtitleHi = "राज्यपाल, विधानसभा, आयोग एवं पंचायती राज",
            order = 4
        ),
        SubjectInfo(
            id = "arthvyavastha",
            titleHi = "राजस्थान की अर्थव्यवस्था",
            shortTitleHi = "अर्थव्यवस्था",
            subtitleHi = "उद्योग, ऊर्जा, योजनाएँ एवं जनगणना",
            order = 5
        ),
        SubjectInfo(
            id = "samanya_gyan",
            titleHi = "राजस्थान का सामान्य ज्ञान",
            shortTitleHi = "सामान्य ज्ञान",
            subtitleHi = "प्रमुख व्यक्तित्व, संस्थान एवं विविध तथ्य",
            order = 6
        )
    )

    private val SUBJECT_MAP: Map<String, SubjectInfo> = SUBJECTS.associateBy { it.id }

    private val ALIASES: Map<String, String> = mapOf(
        "polity" to "rajvyavastha",
        "economy" to "arthvyavastha",
        "general_knowledge" to "samanya_gyan",
        "gk" to "samanya_gyan",
        "history" to "itihas",
        "geography" to "bhugol",
        "art_culture" to "kala_sanskriti"
    )

    fun normalizeSubjectId(raw: String?): String? {
        val cleaned = raw?.trim()?.lowercase()?.replace('-', '_') ?: return null
        val mapped = ALIASES[cleaned] ?: cleaned
        return if (SUBJECT_MAP.containsKey(mapped)) mapped else null
    }

    fun getSubject(id: String): SubjectInfo? = SUBJECT_MAP[normalizeSubjectId(id) ?: id]

    fun getSubjectTitleHi(id: String): String = getSubject(id)?.titleHi ?: id

    fun getSubjectShortTitleHi(id: String): String = getSubject(id)?.shortTitleHi ?: id

    fun resolveHindiText(hi: String?, en: String?, fallback: String = ""): String {
        val cleanHi = hi?.trim().orEmpty()
        if (cleanHi.isNotEmpty()) return cleanHi
        val cleanEn = en?.trim().orEmpty()
        if (cleanEn.isNotEmpty()) return cleanEn
        return fallback
    }

    fun normalizeStemForDedup(text: String): String {
        return text
            .lowercase()
            .replace(Regex("[\\s\\p{Punct}।,?!:;\"'()\\[\\]{}\\-–—]+"), " ")
            .trim()
    }

    fun sha256Hex(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    fun encodeTopicParam(topicHi: String): String {
        return java.net.URLEncoder.encode(topicHi, Charsets.UTF_8.name())
    }

    fun decodeTopicParam(encoded: String): String {
        return runCatching {
            java.net.URLDecoder.decode(encoded, Charsets.UTF_8.name())
        }.getOrElse { encoded }
    }

    private val CROSS_REFERENCE_MARKERS = listOf(
        "उपर्युक्त प्रश्न",
        "ऊपर देखें",
        "ऊपर देखिये",
        "इसी पुस्तक",
        "अग्रलिखित सारणी",
        "उपर्युक्त सारणी",
        "सारणी में देखें",
        "पृष्ठ ",
        "पृष्ठ-",
        "पृ. ",
        "नीचे देखें",
        "पिछले प्रश्न",
        "पूर्व प्रश्न",
        "उत्तर कुंजी के अनुसार सही विकल्प"
    )

    fun needsExplanationEnrichment(explanation: String?): Boolean {
        val clean = explanation?.trim().orEmpty()
        if (clean.length < 20) return true
        val lower = clean.lowercase()
        if (CROSS_REFERENCE_MARKERS.any { lower.contains(it.lowercase()) }) return true
        if (clean.endsWith("देखें।") && clean.length < 65) return true
        return false
    }

    private val HINDI_STOPWORDS = setOf(
        "राजस्थान", "निम्नलिखित", "निम्न", "में", "से", "का", "की", "के", "को", "है", "हैं", "था", "थे",
        "कौन", "कौनसा", "कौनसी", "कौनसे", "क्या", "कब", "कहाँ", "किस", "किसने", "किसे", "किसको",
        "और", "तथा", "एवं", "या", "पर", "एक", "दो", "तीन", "चार", "सही", "गलत", "नहीं", "स्थित",
        "जिला", "जिले", "राज्य", "नाम", "प्रमुख", "संबंधित", "अनुसार", "दिए", "गए", "युग्म", "सुमेलित",
        "कथन", "कारण", "कीजिए", "बताइए", "वर्ष", "ई.", "नहीं", "वाला", "वाली", "वाले", "हुआ", "हुई"
    )

    fun extractSearchKeywords(vararg texts: String, maxKeywords: Int = 5): List<String> {
        return texts
            .flatMap { it.split(Regex("[\\s\\p{Punct}।,?!:;\"'()\\[\\]{}\\-–—/]+")) }
            .map { it.trim() }
            .filter { it.length >= 3 && it.lowercase() !in HINDI_STOPWORDS }
            .distinct()
            .take(maxKeywords)
    }

    fun formatMarksValue(marks: Double): String {
        val absVal = kotlin.math.abs(marks)
        return when {
            absVal < 0.005 -> "0"
            kotlin.math.abs(absVal - (2.0 / 3.0)) < 0.02 -> "2/3"
            kotlin.math.abs(absVal - (1.0 / 3.0)) < 0.02 -> "1/3"
            kotlin.math.abs(absVal - kotlin.math.round(absVal)) < 0.01 -> kotlin.math.round(absVal).toInt().toString()
            else -> "%.2f".format(absVal).trimEnd('0').trimEnd('.')
        }
    }
}
