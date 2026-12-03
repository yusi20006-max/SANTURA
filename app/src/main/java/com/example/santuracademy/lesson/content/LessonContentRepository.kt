package com.example.santuracademy.lesson.content

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

interface LessonContentRepository {
    suspend fun loadCatalog(): LessonCatalogDocument?
    suspend fun getCoursesForTrack(track: LessonTrackFilter): List<CourseDefinition>
    suspend fun getLessonById(lessonId: String): LessonDefinition?
}

class AssetLessonContentRepository(
    private val context: Context,
    private val parser: LessonContentParser = LessonContentParser(),
    private val assetPath: String = DEFAULT_ASSET_PATH
) : LessonContentRepository {

    @Volatile
    private var cachedCatalog: LessonCatalogDocument? = null

    @Volatile
    private var lastLoadFailure: LessonContentParseResult.Failure? = null

    suspend fun loadCatalogResult(): LessonContentParseResult {
        cachedCatalog?.let { return LessonContentParseResult.Success(it) }
        return withContext(Dispatchers.IO) {
            cachedCatalog?.let { return@withContext LessonContentParseResult.Success(it) }
            val json = try {
                context.assets.open(assetPath).bufferedReader().use { it.readText() }
            } catch (e: Exception) {
                val failure = LessonContentParseResult.Failure(
                    reason = LessonParseFailureReason.INVALID_CONTENT_STRUCTURE,
                    message = "فایل محتوای آموزشی ($assetPath) یافت نشد یا قابل خواندن نیست: ${e.message}"
                )
                lastLoadFailure = failure
                return@withContext failure
            }
            when (val result = parser.parse(json)) {
                is LessonContentParseResult.Success -> {
                    cachedCatalog = result.catalog
                    lastLoadFailure = null
                    result
                }
                is LessonContentParseResult.Failure -> {
                    lastLoadFailure = result
                    result
                }
            }
        }
    }

    override suspend fun loadCatalog(): LessonCatalogDocument? {
        return when (val result = loadCatalogResult()) {
            is LessonContentParseResult.Success -> result.catalog
            is LessonContentParseResult.Failure -> null
        }
    }

    override suspend fun getCoursesForTrack(track: LessonTrackFilter): List<CourseDefinition> {
        val catalog = loadCatalog() ?: return emptyList()
        return catalog.courses.filter { course ->
            track == LessonTrackFilter.BOTH ||
                course.supportedTracks.contains(track) ||
                course.supportedTracks.contains(LessonTrackFilter.BOTH)
        }.map { course ->
            course.copy(
                levels = course.levels.filter { level ->
                    track == LessonTrackFilter.BOTH ||
                        level.track == track ||
                        level.track == LessonTrackFilter.BOTH
                }.map { level ->
                    level.copy(
                        lessons = level.lessons.filter { lesson ->
                            track == LessonTrackFilter.BOTH ||
                                lesson.track == track ||
                                lesson.track == LessonTrackFilter.BOTH
                        }.sortedBy { it.orderIndex }
                    )
                }.filter { it.lessons.isNotEmpty() }.sortedBy { it.orderIndex }
            )
        }.filter { it.levels.isNotEmpty() }
    }

    override suspend fun getLessonById(lessonId: String): LessonDefinition? {
        val catalog = loadCatalog() ?: return null
        return catalog.courses
            .asSequence()
            .flatMap { it.levels.asSequence() }
            .flatMap { it.lessons.asSequence() }
            .firstOrNull { it.lessonId == lessonId }
    }

    companion object {
        /** Retained for backward compatibility with Phase 1 schema v1.0.0 tests. */
        const val DEFAULT_ASSET_PATH = "lessons/sample_course_v1.json"

        /** Phase 3-A offline educational curriculum (Chapter 1 — 5 complete lessons). */
        const val FOUNDATION_COURSE_ASSET_PATH = "lessons/santur_foundation_course_v1.json"
    }
}

class InMemoryLessonContentRepository(
    private val catalog: LessonCatalogDocument
) : LessonContentRepository {
    override suspend fun loadCatalog(): LessonCatalogDocument = catalog

    override suspend fun getCoursesForTrack(track: LessonTrackFilter): List<CourseDefinition> {
        return catalog.courses.filter { course ->
            track == LessonTrackFilter.BOTH ||
                course.supportedTracks.contains(track) ||
                course.supportedTracks.contains(LessonTrackFilter.BOTH)
        }.map { course ->
            course.copy(
                levels = course.levels.filter {
                    track == LessonTrackFilter.BOTH || it.track == track || it.track == LessonTrackFilter.BOTH
                }.map { level ->
                    level.copy(
                        lessons = level.lessons.filter { lesson ->
                            track == LessonTrackFilter.BOTH ||
                                lesson.track == track ||
                                lesson.track == LessonTrackFilter.BOTH
                        }.sortedBy { it.orderIndex }
                    )
                }.filter { it.lessons.isNotEmpty() }.sortedBy { it.orderIndex }
            )
        }.filter { it.levels.isNotEmpty() }
    }

    override suspend fun getLessonById(lessonId: String): LessonDefinition? =
        catalog.courses.flatMap { it.levels }.flatMap { it.lessons }.firstOrNull { it.lessonId == lessonId }
}
