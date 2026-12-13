package com.example.core

object RajasthanContext {
    data class ContextBadge(val text: String, val category: String)

    fun detectContextBadges(text: String): List<ContextBadge> {
        val badges = mutableListOf<ContextBadge>()
        val lower = text.lowercase()
        if (lower.contains("जिला") || lower.contains("मंडल") || lower.contains("संभाग") || lower.contains("सीमा") || lower.contains("गठन")) {
            badges.add(ContextBadge("नए 50/53 जिले व 10 संभाग संदर्भ", "admin"))
        }
        if (lower.contains("इतिहास") || lower.contains("मेवाड़") || lower.contains("मारवाड़") || lower.contains("कच्छावा") || lower.contains("चौहान") || lower.contains("1857")) {
            badges.add(ContextBadge("RPSC प्रामाणिक इतिहास संदर्भ", "history"))
        }
        if (lower.contains("नदी") || lower.contains("पर्वत") || lower.contains("अरावली") || lower.contains("थार") || lower.contains("अभयारण्य") || lower.contains("खनिज")) {
            badges.add(ContextBadge("नवीनतम भूगोल व खनिज आंकड़े", "geo"))
        }
        if (lower.contains("कला") || lower.contains("संस्कृति") || lower.contains("त्यौहार") || lower.contains("मेला") || lower.contains("चित्रकला") || lower.contains("लोक") || lower.contains("संत")) {
            badges.add(ContextBadge("RSSB कला एवं संस्कृति मानक", "culture"))
        }
        if (lower.contains("संविधान") || lower.contains("अनुच्छेद") || lower.contains("राज्यपाल") || lower.contains("मुख्यमंत्री") || lower.contains("पंचायती") || lower.contains("आयोग")) {
            badges.add(ContextBadge("राजस्थान राजव्यवस्था एवं विधि", "polity"))
        }
        if (badges.isEmpty()) {
            badges.add(ContextBadge("RPSC/RSSB मानक परीक्षा तथ्य", "standard"))
        }
        return badges
    }
}
