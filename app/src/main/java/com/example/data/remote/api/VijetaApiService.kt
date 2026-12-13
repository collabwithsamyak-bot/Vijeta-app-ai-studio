package com.example.data.remote.api

import androidx.annotation.Keep
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

@Keep
data class PackManifestDto(
    val manifestVersion: Long = 1L,
    val updatedAt: String = "",
    val packs: Map<String, PackEntryDto> = emptyMap()
)

@Keep
data class PackEntryDto(
    val version: Long = 0L,
    val mcqsCount: Int = 0,
    val notesCount: Int = 0,
    val flashcardsCount: Int = 0,
    val url: String = "",
    val sha256: String = "",
    val sizeBytes: Long = 0L
)

@Keep
data class AdminImportRequestDto(
    val subjectId: String,
    val items: List<Map<String, @JvmSuppressWildcards Any?>>,
    val confirm: Boolean = false
)

@Keep
data class AdminImportResponseDto(
    val status: String = "",
    val subjectId: String = "",
    val newCount: Int = 0,
    val updatedCount: Int = 0,
    val duplicateCount: Int = 0,
    val invalidCount: Int = 0,
    val publishedCount: Int = 0,
    val pack: PackEntryDto? = null
)

@Keep
data class ContentEditRequestDto(
    val questionHi: String? = null,
    val questionEn: String? = null,
    val optionsHi: List<String>? = null,
    val optionsEn: List<String>? = null,
    val correctIndex: Int? = null,
    val explanationHi: String? = null,
    val explanationEn: String? = null,
    val topicHi: String? = null
)

@Keep
data class AdminActionResponseDto(
    val status: String = "",
    val updatedId: String? = null,
    val deletedId: String? = null,
    val resolvedId: String? = null,
    val pack: PackEntryDto? = null
)

@Keep
data class AdminReportDto(
    val id: String = "",
    val userId: String = "",
    val mcqId: String = "",
    val subjectId: String = "",
    val topicHi: String = "",
    val reason: String = "",
    val details: String = "",
    val status: String = "OPEN"
)

@Keep
data class AdminReportsResponseDto(
    val reports: List<AdminReportDto> = emptyList()
)

@Keep
data class ResolveReportRequestDto(
    val mcqUpdates: Map<String, @JvmSuppressWildcards Any?> = emptyMap(),
    val resolutionNote: String = ""
)

@Keep
data class QuizSubmitRequestDto(
    val attemptId: String,
    val subjectId: String,
    val topicHi: String,
    val correctCount: Int,
    val incorrectCount: Int,
    val skippedCount: Int,
    val timeConsumedSeconds: Int,
    val answers: Map<String, Int>,
    val mistakes: List<Map<String, @JvmSuppressWildcards Any?>> = emptyList()
)

@Keep
data class QuizSubmitResponseDto(
    val status: String = "",
    val attemptId: String = "",
    val netScore: Double = 0.0,
    val percentile: Double? = null,
    val syncedAt: String = ""
)

@Keep
data class GroundingCitationDto(
    val title: String = "",
    val url: String = ""
)

@Keep
data class GroundedGenerateRequestDto(
    val subjectId: String,
    val topicHi: String,
    val count: Int = 5,
    val useWebSearch: Boolean = true
)

@Keep
data class GroundedGenerateResponseDto(
    val status: String = "",
    val generatedCount: Int = 0,
    val items: List<Map<String, @JvmSuppressWildcards Any?>> = emptyList(),
    val citations: List<GroundingCitationDto> = emptyList()
)

interface VijetaApiService {
    @GET("v1/manifest")
    suspend fun getManifest(): PackManifestDto

    @POST("v1/admin/import")
    suspend fun adminImport(@Body payload: AdminImportRequestDto): AdminImportResponseDto

    @PATCH("v1/admin/content/{subjectId}/{itemId}")
    suspend fun adminEditContent(
        @Path("subjectId") subjectId: String,
        @Path("itemId") itemId: String,
        @Body payload: ContentEditRequestDto
    ): AdminActionResponseDto

    @DELETE("v1/admin/content/{subjectId}/{itemId}")
    suspend fun adminDeleteContent(
        @Path("subjectId") subjectId: String,
        @Path("itemId") itemId: String
    ): AdminActionResponseDto

    @POST("v1/admin/packs/rebuild")
    suspend fun rebuildPack(@Query("subject_id") subjectId: String): AdminActionResponseDto

    @GET("v1/admin/reports")
    suspend fun getAdminReports(@Query("status") status: String = "OPEN"): AdminReportsResponseDto

    @POST("v1/admin/reports/{reportId}/resolve")
    suspend fun resolveReport(
        @Path("reportId") reportId: String,
        @Body payload: ResolveReportRequestDto
    ): AdminActionResponseDto

    @POST("v1/admin/ai/current-affairs-ground")
    suspend fun generateGroundedContent(
        @Body payload: GroundedGenerateRequestDto
    ): GroundedGenerateResponseDto

    @POST("v1/quiz/submit")
    suspend fun submitQuiz(@Body payload: QuizSubmitRequestDto): QuizSubmitResponseDto
}
