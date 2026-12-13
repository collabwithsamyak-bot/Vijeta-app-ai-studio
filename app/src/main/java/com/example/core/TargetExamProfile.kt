package com.example.core

enum class TargetExamProfile(
    val id: String,
    val labelHi: String,
    val subtitleHi: String,
    val shortBadgeHi: String,
    val defaultMockQuestions: Int,
    val subjectWeights: Map<String, Float>
) {
    BALANCED_RAS_RSSB(
        id = "balanced_ras_rssb",
        labelHi = "संतुलित RPSC RAS व RSSB CET/Patwar",
        subtitleHi = "सभी 6 प्रमुख GK विषयों पर समान व संतुलित भारांक",
        shortBadgeHi = "RAS / RSSB",
        defaultMockQuestions = 150,
        subjectWeights = mapOf(
            "itihas" to 0.18f,
            "bhugol" to 0.18f,
            "kala_sanskriti" to 0.20f,
            "rajvyavastha" to 0.16f,
            "arthvyavastha" to 0.14f,
            "samanya_gyan" to 0.14f
        )
    ),
    RAS_PRELIMS(
        id = "ras_prelims",
        labelHi = "RPSC RAS प्रारंभिक परीक्षा",
        subtitleHi = "इतिहास, राजव्यवस्था एवं भूगोल पर विशेष जोर",
        shortBadgeHi = "RPSC RAS",
        defaultMockQuestions = 150,
        subjectWeights = mapOf(
            "itihas" to 0.22f,
            "rajvyavastha" to 0.22f,
            "bhugol" to 0.20f,
            "kala_sanskriti" to 0.16f,
            "arthvyavastha" to 0.10f,
            "samanya_gyan" to 0.10f
        )
    ),
    RSSB_CET_PATWAR(
        id = "rssb_cet_patwar",
        labelHi = "RSSB CET, Patwar एवं REET",
        subtitleHi = "कला-संस्कृति, भूगोल एवं राजस्थान सामान्य ज्ञान",
        shortBadgeHi = "RSSB CET",
        defaultMockQuestions = 100,
        subjectWeights = mapOf(
            "kala_sanskriti" to 0.25f,
            "bhugol" to 0.22f,
            "itihas" to 0.18f,
            "samanya_gyan" to 0.15f,
            "rajvyavastha" to 0.10f,
            "arthvyavastha" to 0.10f
        )
    );

    companion object {
        val RPSC_RAS get() = RAS_PRELIMS
    }
}
