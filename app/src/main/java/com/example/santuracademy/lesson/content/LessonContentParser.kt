package com.example.santuracademy.lesson.content

import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory

class LessonContentParser(
    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()
) {
    private val adapter = moshi.adapter(LessonCatalogDocument::class.java)

    fun parse(json: String): LessonContentParseResult {
        val doc = try {
            adapter.fromJson(json)
        } catch (e: Exception) {
            return LessonContentParseResult.Failure(
                reason = LessonParseFailureReason.MALFORMED_JSON,
                message = "خطا در خواندن JSON محتوای آموزشی: ${e.message}"
            )
        } ?: return LessonContentParseResult.Failure(
            reason = LessonParseFailureReason.MALFORMED_JSON,
            message = "سند محتوای آموزشی خالی است."
        )

        val versionParts = doc.schemaVersion.split('.')
        val majorVersion = versionParts.firstOrNull()?.toIntOrNull()
        val minorVersion = versionParts.getOrNull(1)?.toIntOrNull()
        val patchVersion = versionParts.getOrNull(2)?.toIntOrNull()
        val hasValidPatch = versionParts.size == 2 || (versionParts.size == 3 && patchVersion != null && patchVersion >= 0)
        if (
            versionParts.size !in 2..3 ||
            majorVersion != SUPPORTED_SCHEMA_MAJOR ||
            minorVersion == null ||
            minorVersion < 0 ||
            !hasValidPatch
        ) {
            return LessonContentParseResult.Failure(
                reason = LessonParseFailureReason.UNSUPPORTED_SCHEMA_VERSION,
                message = "نسخه اسکیما محتوای آموزشی (${doc.schemaVersion}) پشتیبانی نمی‌شود."
            )
        }

        if (doc.contentVersion.isBlank()) {
            return LessonContentParseResult.Failure(
                reason = LessonParseFailureReason.INVALID_CONTENT_STRUCTURE,
                message = "نسخه محتوا (contentVersion) نباید خالی باشد."
            )
        }

        if (doc.courses.isEmpty()) {
            return LessonContentParseResult.Failure(
                reason = LessonParseFailureReason.INVALID_CONTENT_STRUCTURE,
                message = "حداقل یک دوره آموزشی باید تعریف شده باشد."
            )
        }

        val duplicateCourseIds = doc.courses.groupBy { it.courseId }.filterValues { it.size > 1 }.keys
        if (duplicateCourseIds.isNotEmpty()) {
            return LessonContentParseResult.Failure(
                reason = LessonParseFailureReason.INVALID_CONTENT_STRUCTURE,
                message = "شناسه دوره تکراری یافت شد: ${duplicateCourseIds.joinToString()}"
            )
        }

        doc.courses.forEach { course ->
            if (course.courseId.isBlank() || course.titleFa.isBlank()) {
                return LessonContentParseResult.Failure(
                    reason = LessonParseFailureReason.INVALID_CONTENT_STRUCTURE,
                    message = "شناسه یا عنوان دوره نباید خالی باشد."
                )
            }
            if (course.levels.isEmpty()) {
                return LessonContentParseResult.Failure(
                    reason = LessonParseFailureReason.INVALID_CONTENT_STRUCTURE,
                    message = "دوره ${course.courseId} باید حداقل یک فصل/سطح داشته باشد."
                )
            }
            val duplicateLevels = course.levels.groupBy { it.levelId }.filterValues { it.size > 1 }.keys
            if (duplicateLevels.isNotEmpty()) {
                return LessonContentParseResult.Failure(
                    reason = LessonParseFailureReason.INVALID_CONTENT_STRUCTURE,
                    message = "شناسه فصل تکراری در دوره ${course.courseId}: ${duplicateLevels.joinToString()}"
                )
            }
            course.levels.forEach { level ->
                if (level.levelId.isBlank() || level.titleFa.isBlank()) {
                    return LessonContentParseResult.Failure(
                        reason = LessonParseFailureReason.INVALID_CONTENT_STRUCTURE,
                        message = "شناسه یا عنوان فصل نباید خالی باشد."
                    )
                }
                if (level.lessons.isEmpty()) {
                    return LessonContentParseResult.Failure(
                        reason = LessonParseFailureReason.INVALID_CONTENT_STRUCTURE,
                        message = "فصل ${level.levelId} باید حداقل یک درس داشته باشد."
                    )
                }
            }
        }

        val allLessons = doc.courses.flatMap { it.levels }.flatMap { it.lessons }
        if (allLessons.isEmpty()) {
            return LessonContentParseResult.Failure(
                reason = LessonParseFailureReason.INVALID_CONTENT_STRUCTURE,
                message = "حداقل یک درس باید در کاتالوگ وجود داشته باشد."
            )
        }

        val duplicateIds = allLessons.groupBy { it.lessonId }.filterValues { it.size > 1 }.keys
        if (duplicateIds.isNotEmpty()) {
            return LessonContentParseResult.Failure(
                reason = LessonParseFailureReason.INVALID_CONTENT_STRUCTURE,
                message = "شناسه درس تکراری یافت شد: ${duplicateIds.joinToString()}"
            )
        }

        val lessonById = allLessons.associateBy { it.lessonId }
        val allLessonIds = lessonById.keys

        allLessons.forEach { lesson ->
            if (lesson.lessonId.isBlank() || lesson.titleFa.isBlank() || lesson.summaryFa.isBlank()) {
                return LessonContentParseResult.Failure(
                    reason = LessonParseFailureReason.INVALID_CONTENT_STRUCTURE,
                    message = "شناسه، عنوان یا خلاصه درس نباید خالی باشد."
                )
            }
            if (lesson.estimatedMinutes <= 0) {
                return LessonContentParseResult.Failure(
                    reason = LessonParseFailureReason.INVALID_CONTENT_STRUCTURE,
                    message = "مدت تخمینی درس ${lesson.lessonId} باید بزرگ‌تر از صفر باشد."
                )
            }
            if (lesson.learningObjectives.isEmpty() || lesson.learningObjectives.any { it.isBlank() }) {
                return LessonContentParseResult.Failure(
                    reason = LessonParseFailureReason.INVALID_CONTENT_STRUCTURE,
                    message = "درس ${lesson.lessonId} باید حداقل یک هدف آموزشی معتبر داشته باشد."
                )
            }
            if (lesson.explanation.summaryFa.isBlank()) {
                return LessonContentParseResult.Failure(
                    reason = LessonParseFailureReason.INVALID_CONTENT_STRUCTURE,
                    message = "توضیح درس ${lesson.lessonId} نباید خالی باشد."
                )
            }
            if (lesson.lessonId in lesson.prerequisites) {
                return LessonContentParseResult.Failure(
                    reason = LessonParseFailureReason.INVALID_CONTENT_STRUCTURE,
                    message = "درس ${lesson.lessonId} نمی‌تواند پیش‌نیاز خودش باشد."
                )
            }
            val missingPrereqs = lesson.prerequisites.filterNot { it in allLessonIds }
            if (missingPrereqs.isNotEmpty()) {
                return LessonContentParseResult.Failure(
                    reason = LessonParseFailureReason.INVALID_CONTENT_STRUCTURE,
                    message = "پیش‌نیاز نامعتبر در درس ${lesson.lessonId}: ${missingPrereqs.joinToString()}"
                )
            }

            if (lesson.activities.isNotEmpty()) {
                val duplicateActivityIds = lesson.activities
                    .groupBy { it.activityId }
                    .filterValues { it.size > 1 }
                    .keys
                if (duplicateActivityIds.isNotEmpty()) {
                    return LessonContentParseResult.Failure(
                        reason = LessonParseFailureReason.INVALID_CONTENT_STRUCTURE,
                        message = "شناسه فعالیت تکراری در درس ${lesson.lessonId}: ${duplicateActivityIds.joinToString()}"
                    )
                }
                lesson.activities.forEach { activity ->
                    if (activity.activityId.isBlank() || activity.titleFa.isBlank() || activity.instructionFa.isBlank()) {
                        return LessonContentParseResult.Failure(
                            reason = LessonParseFailureReason.INVALID_CONTENT_STRUCTURE,
                            message = "فیلدهای الزامی فعالیت در درس ${lesson.lessonId} نباید خالی باشند."
                        )
                    }
                    if (activity.targetRepetitions < 0 || activity.recommendedDurationSeconds < 0) {
                        return LessonContentParseResult.Failure(
                            reason = LessonParseFailureReason.INVALID_CONTENT_STRUCTURE,
                            message = "تعداد تکرار یا زمان پیشنهادی فعالیت ${activity.activityId} نمی‌تواند منفی باشد."
                        )
                    }
                    if (activity.type == LearningActivityType.REPETITION && activity.targetRepetitions <= 0) {
                        return LessonContentParseResult.Failure(
                            reason = LessonParseFailureReason.INVALID_CONTENT_STRUCTURE,
                            message = "فعالیت تکرار ${activity.activityId} باید حداقل ۱ تکرار هدف داشته باشد."
                        )
                    }
                    if (activity.type == LearningActivityType.REFLECTION) {
                        if (activity.reflectionOptions.isEmpty() || activity.reflectionOptions.any { it.labelFa.isBlank() }) {
                            return LessonContentParseResult.Failure(
                                reason = LessonParseFailureReason.INVALID_CONTENT_STRUCTURE,
                                message = "فعالیت بازخورد ${activity.activityId} باید گزینه‌های انتخابی معتبر داشته باشد."
                            )
                        }
                        val duplicateOptionTypes = activity.reflectionOptions
                            .groupBy { it.optionType }
                            .filterValues { it.size > 1 }
                            .keys
                        if (duplicateOptionTypes.isNotEmpty()) {
                            return LessonContentParseResult.Failure(
                                reason = LessonParseFailureReason.INVALID_CONTENT_STRUCTURE,
                                message = "گزینه بازخورد تکراری در فعالیت ${activity.activityId}: ${duplicateOptionTypes.joinToString()}"
                            )
                        }
                    }
                }
            }
        }

        // Detect circular prerequisites (e.g., A -> B -> A or A -> B -> C -> A)
        val visitState = mutableMapOf<String, Int>() // 1 = visiting, 2 = visited
        fun hasCycle(lessonId: String): Boolean {
            when (visitState[lessonId]) {
                1 -> return true
                2 -> return false
            }
            visitState[lessonId] = 1
            val prereqs = lessonById[lessonId]?.prerequisites.orEmpty()
            for (prereq in prereqs) {
                if (hasCycle(prereq)) return true
            }
            visitState[lessonId] = 2
            return false
        }
        for (lesson in allLessons) {
            if (hasCycle(lesson.lessonId)) {
                return LessonContentParseResult.Failure(
                    reason = LessonParseFailureReason.INVALID_CONTENT_STRUCTURE,
                    message = "چرخه پیش‌نیاز در درس‌ها یافت شد (شروع از ${lesson.lessonId})."
                )
            }
        }

        return LessonContentParseResult.Success(doc)
    }

    companion object {
        const val SUPPORTED_SCHEMA_MAJOR = 1
    }
}
