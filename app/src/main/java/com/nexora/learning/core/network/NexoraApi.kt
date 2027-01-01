package com.nexora.learning.core.network

import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST

interface NexoraApi {
    @GET("api/health")
    suspend fun health(): HealthResponse

    @POST("api/gemini/test")
    suspend fun testGemini(): GeminiTestResponse

    @POST("api/gemini/discover")
    suspend fun discoverGeminiModels(): GeminiDiscoverResponse

    @POST("api/courses/discover")
    suspend fun discoverCourses(@Body request: CourseDiscoverRequest): CourseDiscoverResponse

    @POST("api/courses/generate")
    suspend fun generateCourse(@Body request: CourseGenerateRequest): CourseGenerateResponse

    @POST("api/courses/lesson/generate")
    suspend fun generateFullLesson(@Body request: FullLessonGenerateRequest): FullLessonGenerateResponse

    @POST("api/lesson/explain")
    suspend fun explainLesson(@Body request: LessonExplainRequest): LessonExplainResponse

    @POST("api/lesson/questions")
    suspend fun generateLessonQuestions(@Body request: LessonQuestionsRequest): LessonQuestionsResponse

    @POST("api/tutor/chat")
    suspend fun tutorChat(@Body request: TutorChatRequest): TutorChatResponse

    @POST("api/lesson/generate")
    suspend fun generateLesson(@Body request: LessonGenerateRequest): GeneratedLessonWrapper

    @POST("api/practice/generate")
    suspend fun generatePractice(@Body request: PracticeGenerateRequest): PracticeGenerateResponse

    @POST("api/practice/evaluate")
    suspend fun evaluateAnswer(@Body request: EvaluateAnswerRequest): EvaluateAnswerResponse

    @POST("api/code/run")
    suspend fun runCode(@Body request: CodeRunRequest): CodeRunResponse

    @POST("api/documents/analyze")
    suspend fun analyzeDocument(@Body request: DocumentAnalyzeRequest): DocumentAnalyzeResponse

    @POST("api/sync/push")
    suspend fun syncPush(@Body request: SyncPushRequest): SyncPushResponse

    @retrofit2.http.GET("api/sync/pull")
    suspend fun syncPull(@retrofit2.http.Query("installationId") installationId: String): SyncPullResponse
}
