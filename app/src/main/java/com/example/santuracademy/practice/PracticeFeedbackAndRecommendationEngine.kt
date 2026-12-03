package com.example.santuracademy.practice

import com.example.santuracademy.audio.AudioUnreliabilityReason
import com.example.santuracademy.audio.MetronomeConfig

/**
 * Pure deterministic input snapshot from Phase 3-E audio analysis used by [PracticeFeedbackEvaluator].
 * Keeps practice feedback decoupled from UI classes and 100% unit-testable on JVM.
 */
data class PracticeAudioFeedbackInput(
    val isCapturing: Boolean = false,
    val isHardwareAvailable: Boolean = true,
    val silenceDetected: Boolean = false,
    val tooQuietDetected: Boolean = false,
    val excessiveNoiseDetected: Boolean = false,
    val clippingDetected: Boolean = false,
    val nearClippingDetected: Boolean = false,
    val isFrequencyReliable: Boolean = false,
    val fundamentalFrequencyHz: Double? = null,
    val unreliabilityReason: AudioUnreliabilityReason = AudioUnreliabilityReason.INACTIVE,
    val experimentalEventCount: Int = 0
)

/**
 * Section 8: Truthful Practice Feedback Evaluator.
 *
 * Produces concise, verifiable feedback messages strictly grounded in actual engine state
 * and user-confirmed actions. Never fabricates musical accuracy, note names, kharak matches,
 * Mizrab technique scores, or performance grades.
 */
object PracticeFeedbackEvaluator {

    fun evaluate(
        practiceState: PracticeSessionUiState,
        audioInput: PracticeAudioFeedbackInput = PracticeAudioFeedbackInput()
    ): List<PracticeFeedbackMessage> {
        val isChild = practiceState.isChildMode
        val messages = mutableListOf<PracticeFeedbackMessage>()

        // 1. Session completion / lifecycle state
        when (practiceState.status) {
            PracticeSessionStatus.COMPLETED -> {
                messages.add(
                    PracticeFeedbackMessage(
                        code = PracticeFeedbackCode.SESSION_COMPLETED,
                        severity = PracticeFeedbackSeverity.POSITIVE,
                        source = PracticeGoalCriterionSource.LEARNER_CONFIRMED,
                        messageFa = if (isChild) {
                            "نشست تمرین با موفقیت ثبت شد."
                        } else {
                            "نشست تمرین با داده‌های واقعی در حافظه محلی ثبت شد."
                        }
                    )
                )
            }

            PracticeSessionStatus.NOT_STARTED -> {
                messages.add(
                    PracticeFeedbackMessage(
                        code = PracticeFeedbackCode.PRACTICE_READY,
                        severity = PracticeFeedbackSeverity.INFO,
                        source = PracticeGoalCriterionSource.LEARNER_CONFIRMED,
                        messageFa = if (isChild) {
                            "آماده‌ای؟ هر وقت خواستی تمرین را شروع کن یا تکرار بزن."
                        } else {
                            "آماده شروع تمرین هستید؛ می‌توانید زمان‌سنج، مترونوم یا تحلیل اختیاری صدا را آغاز کنید."
                        }
                    )
                )
            }

            PracticeSessionStatus.RUNNING -> {
                messages.add(
                    PracticeFeedbackMessage(
                        code = PracticeFeedbackCode.PRACTICE_STARTED,
                        severity = PracticeFeedbackSeverity.INFO,
                        source = PracticeGoalCriterionSource.MEASURED_TIMER,
                        messageFa = if (isChild) {
                            "تمرین در حال انجام است؛ با آرامش ادامه بده."
                        } else {
                            "نشست تمرین فعال است."
                        }
                    )
                )
            }

            PracticeSessionStatus.PAUSED -> Unit
        }

        // 2. Goal, repetition target, and duration target checks (strictly verifiable)
        val goalReached = practiceState.isGoalReached
        val targetDuration = practiceState.activeGoal.targetDurationSeconds
            ?: practiceState.recommendedDurationSeconds

        if (goalReached && practiceState.status != PracticeSessionStatus.COMPLETED) {
            messages.add(
                PracticeFeedbackMessage(
                    code = PracticeFeedbackCode.GOAL_COMPLETED,
                    severity = PracticeFeedbackSeverity.POSITIVE,
                    source = PracticeGoalCriterionSource.LEARNER_CONFIRMED,
                    messageFa = if (isChild) {
                        "آفرین! به هدف این تمرین رسیدی."
                    } else {
                        "هدف تمرینی انتخاب‌شده تکمیل شد."
                    }
                )
            )
        }

        if (practiceState.targetReached) {
            messages.add(
                PracticeFeedbackMessage(
                    code = PracticeFeedbackCode.REPETITION_TARGET_REACHED,
                    severity = PracticeFeedbackSeverity.POSITIVE,
                    source = PracticeGoalCriterionSource.LEARNER_CONFIRMED,
                    messageFa = if (isChild) {
                        "تعداد تکرارهای هدف کامل شد!"
                    } else {
                        "تعداد تکرارهای تأییدشده به هدف تعیین‌شده رسید."
                    }
                )
            )
        }

        if (practiceState.elapsedSeconds >= targetDuration && targetDuration > 0) {
            messages.add(
                PracticeFeedbackMessage(
                    code = PracticeFeedbackCode.TARGET_DURATION_REACHED,
                    severity = PracticeFeedbackSeverity.POSITIVE,
                    source = PracticeGoalCriterionSource.MEASURED_TIMER,
                    messageFa = if (isChild) {
                        "مدت زمان هدف تمرین کامل شد."
                    } else {
                        "مدت زمان هدف نشست تمرین تکمیل شد."
                    }
                )
            )
        }

        if ((goalReached || practiceState.targetReached) &&
            practiceState.selectedSelfAssessment == null &&
            practiceState.status != PracticeSessionStatus.COMPLETED
        ) {
            messages.add(
                PracticeFeedbackMessage(
                    code = PracticeFeedbackCode.SELF_ASSESSMENT_REQUIRED,
                    severity = PracticeFeedbackSeverity.INFO,
                    source = PracticeGoalCriterionSource.LEARNER_CONFIRMED,
                    messageFa = if (isChild) {
                        "پیش از ثبت نهایی، نظرت را درباره تمرین انتخاب کن."
                    } else {
                        "برای دریافت پیشنهاد دقیق‌تر و ثبت کامل نشست، خودارزیابی را انتخاب کنید."
                    }
                )
            )
        }

        // 3. Measured audio diagnostics & experimental candidate audio events (only when capturing)
        if (audioInput.isCapturing) {
            when {
                audioInput.clippingDetected -> {
                    messages.add(
                        PracticeFeedbackMessage(
                            code = PracticeFeedbackCode.CLIPPING_DETECTED,
                            severity = PracticeFeedbackSeverity.WARNING,
                            source = PracticeGoalCriterionSource.MEASURED_AUDIO_ACTIVITY,
                            messageFa = if (isChild) {
                                "صدا خیلی بلند است؛ گوشی را کمی دورتر بگذار."
                            } else {
                                "کلیپینگ و اعوجاج ورودی تشخیص داده شد؛ فاصله گوشی تا ساز را افزایش دهید."
                            }
                        )
                    )
                }

                audioInput.excessiveNoiseDetected -> {
                    messages.add(
                        PracticeFeedbackMessage(
                            code = PracticeFeedbackCode.EXCESSIVE_NOISE,
                            severity = PracticeFeedbackSeverity.WARNING,
                            source = PracticeGoalCriterionSource.MEASURED_AUDIO_ACTIVITY,
                            messageFa = if (isChild) {
                                "صدای اطراف کمی زیاد است."
                            } else {
                                "نویز محیط بیش از حد است و کیفیت تحلیل سیگنال را کاهش می‌دهد."
                            }
                        )
                    )
                }

                audioInput.silenceDetected -> {
                    messages.add(
                        PracticeFeedbackMessage(
                            code = PracticeFeedbackCode.SILENCE_DETECTED,
                            severity = PracticeFeedbackSeverity.INFO,
                            source = PracticeGoalCriterionSource.MEASURED_AUDIO_ACTIVITY,
                            messageFa = if (isChild) {
                                "فعلاً سکوت است؛ هر وقت آماده بودی بنواز."
                            } else {
                                "سکوت تشخیص داده شد؛ ورودی صوتی فعالی دریافت نمی‌شود."
                            }
                        )
                    )
                }

                audioInput.tooQuietDetected -> {
                    messages.add(
                        PracticeFeedbackMessage(
                            code = PracticeFeedbackCode.INPUT_TOO_QUIET,
                            severity = PracticeFeedbackSeverity.WARNING,
                            source = PracticeGoalCriterionSource.MEASURED_AUDIO_ACTIVITY,
                            messageFa = if (isChild) {
                                "صدا خیلی آرام به گوشی می‌رسد."
                            } else {
                                "سطح سیگنال ورودی بسیار ضعیف است؛ گوشی را کمی نزدیک‌تر قرار دهید."
                            }
                        )
                    )
                }

                audioInput.isFrequencyReliable && audioInput.fundamentalFrequencyHz != null -> {
                    messages.add(
                        PracticeFeedbackMessage(
                            code = PracticeFeedbackCode.AUDIO_USABLE,
                            severity = PracticeFeedbackSeverity.POSITIVE,
                            source = PracticeGoalCriterionSource.MEASURED_AUDIO_ACTIVITY,
                            messageFa = if (isChild) {
                                "صدای ورودی شفاف و قابل دریافت است."
                            } else {
                                "سیگنال صوتی قابل استفاده است (اندازه‌گیری خام بر حسب هرتز، بدون تشخیص نت سنتور)."
                            }
                        )
                    )
                }

                audioInput.unreliabilityReason != AudioUnreliabilityReason.NONE &&
                    audioInput.unreliabilityReason != AudioUnreliabilityReason.INACTIVE -> {
                    messages.add(
                        PracticeFeedbackMessage(
                            code = PracticeFeedbackCode.UNRELIABLE_FREQUENCY,
                            severity = PracticeFeedbackSeverity.INFO,
                            source = PracticeGoalCriterionSource.MEASURED_AUDIO_ACTIVITY,
                            messageFa = if (isChild) {
                                "تشخیص فرکانس الان مطمئن نیست؛ مشکلی ندارد و می‌توانی ادامه دهی."
                            } else {
                                "تخمین فرکانس در این لحظه نامطمئن است (${audioInput.unreliabilityReason.labelFa})."
                            }
                        )
                    )
                }

                else -> {
                    messages.add(
                        PracticeFeedbackMessage(
                            code = PracticeFeedbackCode.MICROPHONE_RECEIVING,
                            severity = PracticeFeedbackSeverity.INFO,
                            source = PracticeGoalCriterionSource.MEASURED_AUDIO_ACTIVITY,
                            messageFa = if (isChild) {
                                "میکروفون روشن است و صدای محیط را می‌شنود."
                            } else {
                                "میکروفون در حال دریافت محلی سیگنال صوتی است."
                            }
                        )
                    )
                }
            }

            if (audioInput.experimentalEventCount > 0) {
                messages.add(
                    PracticeFeedbackMessage(
                        code = PracticeFeedbackCode.POSSIBLE_AUDIO_EVENT,
                        severity = PracticeFeedbackSeverity.INFO,
                        source = PracticeGoalCriterionSource.EXPERIMENTAL_AUDIO_ESTIMATE,
                        messageFa = if (isChild) {
                            "رویداد صوتی احتمالی (آزمایشی) مشاهده شد؛ شمارش اصلی همان تکرارهای خودت است."
                        } else {
                            "رویداد گذرای صوتی احتمالی شناسایی شد (تخمین آزمایشی؛ معادل تشخیص ضربه سنتور یا نت نیست)."
                        },
                        isExperimentalEstimate = true
                    )
                )
            }
        }

        return messages
    }
}

/**
 * Section 12: Conservative, Deterministic Adaptive Practice Recommendation Engine.
 *
 * Rules are strictly verifiable and transparent:
 * - Never increases difficulty based solely on audio/frequency confidence.
 * - Never judges musical ability or claims unverified performance accuracy.
 * - Learner always stays in control of applying any recommendation.
 */
data class AdaptiveRecommendationInput(
    val goalReached: Boolean,
    val confirmedRepetitions: Int,
    val targetRepetitions: Int,
    val durationSeconds: Int,
    val metronomeUsed: Boolean,
    val metronomeBpm: Int?,
    val selfAssessment: PracticeSelfAssessment?,
    val retryCount: Int,
    val hasNextUnlockedLesson: Boolean,
    val isChildMode: Boolean
)

object AdaptivePracticeRecommendationEngine {

    private const val CHILD_BREAK_DURATION_SECONDS = 300
    private const val ADULT_BREAK_DURATION_SECONDS = 600
    private const val MIN_BPM_FOR_REDUCTION = 50
    private const val TEMPO_REDUCTION_STEP_BPM = 10

    fun recommend(input: AdaptiveRecommendationInput): AdaptivePracticeRecommendation {
        val isChild = input.isChildMode
        val safeTargetReps = input.targetRepetitions.coerceAtLeast(1)
        val breakThresholdSec = if (isChild) CHILD_BREAK_DURATION_SECONDS else ADULT_BREAK_DURATION_SECONDS

        // 1. Explicit learner request to practice again always wins
        if (input.selfAssessment == PracticeSelfAssessment.WANT_TO_PRACTICE_AGAIN) {
            return AdaptivePracticeRecommendation(
                action = AdaptiveRecommendationAction.REPEAT_SAME_GOAL,
                titleFa = if (isChild) "دوباره همین تمرین را انجام بده" else "تکرار همین هدف تمرینی",
                explanationFa = "بر اساس انتخاب خودتان، می‌توانید همین هدف را با آرامش دوباره از ابتدا تمرین کنید.",
                suggestedRepetitions = safeTargetReps
            )
        }

        // 2. Long continuous session or many consecutive retries -> suggest a short rest
        if (input.retryCount >= 3 || input.durationSeconds >= breakThresholdSec) {
            if (input.selfAssessment != PracticeSelfAssessment.TOO_EASY) {
                return AdaptivePracticeRecommendation(
                    action = AdaptiveRecommendationAction.TAKE_SHORT_BREAK,
                    titleFa = if (isChild) "یک استراحت کوتاه بگیر" else "استراحت کوتاه پیش از ادامه",
                    explanationFa = if (isChild) {
                        "مدت خوبی تمرین کردی! چند دقیقه به دست‌ها و ذهنت استراحت بده و بعد دوباره برگرد."
                    } else {
                        "برای جلوگیری از خستگی مچ و تمرکز بهتر، پیش از دور بعدی چند دقیقه استراحت کوتاه پیشنهاد می‌شود."
                    }
                )
            }
        }

        // 3. Learner reports difficulty (TOO_HARD) -> reduce tempo, shorten reps, or return to guided step
        if (input.selfAssessment == PracticeSelfAssessment.TOO_HARD) {
            val currentBpm = input.metronomeBpm
            if (input.metronomeUsed && currentBpm != null && currentBpm >= MIN_BPM_FOR_REDUCTION) {
                val slowerBpm = (currentBpm - TEMPO_REDUCTION_STEP_BPM)
                    .coerceAtLeast(MetronomeConfig.MIN_BPM)
                return AdaptivePracticeRecommendation(
                    action = AdaptiveRecommendationAction.REDUCE_TEMPO,
                    titleFa = if (isChild) "با سرعت آرام‌تر تمرین کن" else "کاهش تندای مترونوم به $slowerBpm ضرب",
                    explanationFa = "چون تمرین دشوار احساس شده است، کاهش تندا به $slowerBpm ضرب در دقیقه به کنترل آرام‌تر حرکت کمک می‌کند.",
                    suggestedTempoBpm = slowerBpm
                )
            }
            if (safeTargetReps >= 4) {
                val shorterReps = (safeTargetReps - 1).coerceAtLeast(2)
                return AdaptivePracticeRecommendation(
                    action = AdaptiveRecommendationAction.SHORTEN_EXERCISE,
                    titleFa = if (isChild) "تمرین را کوتاه‌تر کنیم" else "کوتاه‌تر کردن تمرین ($shorterReps تکرار)",
                    explanationFa = "کاهش تعداد تکرار هدف به $shorterReps بار به شما کمک می‌کند هر دور را با آرامش بیشتر انجام دهید.",
                    suggestedRepetitions = shorterReps
                )
            }
            return AdaptivePracticeRecommendation(
                action = AdaptiveRecommendationAction.RETURN_TO_GUIDED_STEP,
                titleFa = if (isChild) "برگرد به گام اول راهنما" else "بازگشت به گام اول تمرین هدایت‌شده",
                explanationFa = "مرور آرام گام اول (جهت‌یابی روی خرک و وضعیت دست) پیش از تکرار دوباره کمک‌کننده است."
            )
        }

        // 4. Learner explicitly needs more practice -> guided step if reps low, otherwise continue at same tempo
        if (input.selfAssessment == PracticeSelfAssessment.NEED_MORE_PRACTICE) {
            return if (input.confirmedRepetitions < safeTargetReps) {
                AdaptivePracticeRecommendation(
                    action = AdaptiveRecommendationAction.RETURN_TO_GUIDED_STEP,
                    titleFa = if (isChild) "با گام راهنما آرام ادامه بده" else "بازگشت به گام تمرین هدایت‌شده",
                    explanationFa = "تکرارهای تأییدشده هنوز به هدف نرسیده‌اند و خودتان نیاز به تمرین بیشتر را ثبت کرده‌اید؛ مرور گام‌به‌گام پیشنهاد می‌شود."
                )
            } else {
                AdaptivePracticeRecommendation(
                    action = AdaptiveRecommendationAction.CONTINUE_SAME_TEMPO,
                    titleFa = if (isChild) "همین سرعت را آرام ادامه بده" else "ادامه تمرین با همین تندا",
                    explanationFa = "نیازی به افزایش سرعت نیست؛ تکرار بیشتر با همین سرعت به تثبیت حرکت کمک می‌کند.",
                    suggestedTempoBpm = input.metronomeBpm
                )
            }
        }

        // 5. Goal not yet reached (e.g., low repetition count) -> conservative repeat; NEVER auto-advance
        if (!input.goalReached) {
            val remaining = (safeTargetReps - input.confirmedRepetitions).coerceAtLeast(0)
            return AdaptivePracticeRecommendation(
                action = AdaptiveRecommendationAction.REPEAT_SAME_GOAL,
                titleFa = if (isChild) "همین هدف را کامل کن" else "تکمیل همین هدف تمرینی",
                explanationFa = if (remaining > 0) {
                    "هنوز $remaining تکرار تأییدشده تا رسیدن به هدف باقی مانده است؛ تکرار آرام همین تمرین پیشنهاد می‌شود."
                } else {
                    "معیارهای هدف این نشست هنوز کامل نشده‌اند؛ می‌توانید دوباره همین تمرین را انجام دهید."
                },
                suggestedRepetitions = safeTargetReps
            )
        }

        // 6. Goal reached + learner explicitly marked TOO_EASY -> optional repetition increase (learner chooses)
        if (input.selfAssessment == PracticeSelfAssessment.TOO_EASY) {
            val optionalNextReps = (safeTargetReps + 1).coerceAtMost(12)
            return AdaptivePracticeRecommendation(
                action = AdaptiveRecommendationAction.OPTIONAL_INCREASE_REPETITIONS,
                titleFa = if (isChild) "اگر دوست داشتی ۱ تکرار اضافه کن" else "افزایش اختیاری تکرار هدف به $optionalNextReps",
                explanationFa = "هدف تکمیل شده و خودتان تمرین را آسان ارزیابی کرده‌اید؛ تنها در صورت تمایل می‌توانید تکرار هدف را افزایش دهید یا به درس بعدی بروید.",
                suggestedRepetitions = optionalNextReps
            )
        }

        // 7. Goal reached + learner confirmed COMPLETED + next lesson unlocked -> offer next lesson
        if (input.selfAssessment == PracticeSelfAssessment.COMPLETED && input.hasNextUnlockedLesson) {
            return AdaptivePracticeRecommendation(
                action = AdaptiveRecommendationAction.CONTINUE_NEXT_LESSON,
                titleFa = if (isChild) "آماده‌ای برای درس بعدی!" else "ادامه به درس بعدی بازشده",
                explanationFa = "هدف تمرینی تکمیل شده و خودارزیابی شما انجام تمرین را تأیید کرده است؛ در صورت تمایل می‌توانید وارد درس بعدی شوید."
            )
        }

        // 8. Default when goal reached without next lesson or without self-assessment -> continue calmly at same tempo
        return AdaptivePracticeRecommendation(
            action = AdaptiveRecommendationAction.CONTINUE_SAME_TEMPO,
            titleFa = if (isChild) "تمرین خوب بود؛ با همین آرامش ادامه بده" else "ادامه با همین تندا یا ثبت تمرین",
            explanationFa = "هدف این نشست تکمیل شده است. می‌توانید نشست را ببندید یا با همین سرعت یک دور دیگر تمرین کنید.",
            suggestedTempoBpm = input.metronomeBpm
        )
    }
}
