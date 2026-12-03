package com.example.santuracademy.app

import android.content.Context
import com.example.santuracademy.assessment.AssessmentEngine
import com.example.santuracademy.assessment.DefaultTuningAssessmentEngine
import com.example.santuracademy.assessment.Phase1AssessmentEngine
import com.example.santuracademy.assessment.TuningAssessmentEngine
import com.example.santuracademy.audio.AndroidAudioRecordBackend
import com.example.santuracademy.audio.AndroidAudioRecordInputSource
import com.example.santuracademy.audio.AndroidAudioTrackMetronomePlayer
import com.example.santuracademy.audio.AudioEngine
import com.example.santuracademy.audio.AudioEventProcessor
import com.example.santuracademy.audio.AudioInputSource
import com.example.santuracademy.audio.FrequencyAnalyzer
import com.example.santuracademy.audio.FrequencyAnalyzerPitchDetector
import com.example.santuracademy.audio.LiveAudioEngine
import com.example.santuracademy.audio.MetronomeEngine
import com.example.santuracademy.audio.MetronomeSoundPlayer
import com.example.santuracademy.audio.YinFrequencyAnalyzer
import com.example.santuracademy.instrument.engine.DataDrivenInstrumentEngine
import com.example.santuracademy.instrument.engine.InstrumentEngine
import com.example.santuracademy.instrument.profile.AssetInstrumentProfileRepository
import com.example.santuracademy.instrument.profile.AssetInstrumentTargetProfileRepository
import com.example.santuracademy.instrument.profile.CompositeInstrumentProfileRepository
import com.example.santuracademy.instrument.profile.InstrumentProfileParser
import com.example.santuracademy.instrument.profile.InstrumentProfileRepository
import com.example.santuracademy.instrument.profile.InstrumentTargetProfileParser
import com.example.santuracademy.instrument.profile.InstrumentTargetProfileRepository
import com.example.santuracademy.instrument.profile.SanturInstrumentProfileRepository
import com.example.santuracademy.learner.LearnerProfileRepository
import com.example.santuracademy.learning.LearningEngine
import com.example.santuracademy.learning.LessonEngine
import com.example.santuracademy.lesson.content.AssetLessonContentRepository
import com.example.santuracademy.lesson.content.LessonContentParser
import com.example.santuracademy.lesson.content.LessonContentRepository
import com.example.santuracademy.localstorage.RoomLearnerProfileRepository
import com.example.santuracademy.localstorage.RoomProgressRepository
import com.example.santuracademy.localstorage.RoomSanturInstrumentProfileRepository
import com.example.santuracademy.localstorage.SanturAcademyDatabase
import com.example.santuracademy.parent.LocalParentDashboardService
import com.example.santuracademy.parent.ParentDashboardService
import com.example.santuracademy.practice.Phase1PracticeEngine
import com.example.santuracademy.practice.PracticeEngine
import com.example.santuracademy.practice.PracticeSessionController
import com.example.santuracademy.progress.ProgressEngine
import com.example.santuracademy.progress.ProgressRepository
import com.example.santuracademy.recognition.SanturAudioRecognitionEngine

/**
 * Manual Constructor Injection container for SANTURA Academy.
 * Wires all independent modules cleanly without circular dependencies.
 */
class AppContainer(
    val database: SanturAcademyDatabase,
    val instrumentProfileRepository: InstrumentProfileRepository,
    val governedInstrumentProfileRepository: SanturInstrumentProfileRepository,
    val instrumentTargetProfileRepository: InstrumentTargetProfileRepository,
    val instrumentEngine: InstrumentEngine,
    val lessonContentRepository: LessonContentRepository,
    val learnerProfileRepository: LearnerProfileRepository,
    val progressRepository: ProgressRepository,
    val progressEngine: ProgressEngine,
    val learningEngine: LearningEngine,
    val lessonEngine: LessonEngine,
    val practiceSessionController: PracticeSessionController,
    val audioInputSource: AudioInputSource,
    val frequencyAnalyzer: FrequencyAnalyzer,
    val audioEventProcessor: AudioEventProcessor,
    val audioEngine: AudioEngine,
    val metronomeEngine: MetronomeEngine,
    val assessmentEngine: AssessmentEngine,
    val tuningAssessmentEngine: TuningAssessmentEngine,
    val practiceEngine: PracticeEngine,
    val parentDashboardService: ParentDashboardService,
    val audioRecognitionEngine: SanturAudioRecognitionEngine = SanturAudioRecognitionEngine(
        frequencyAnalyzer = frequencyAnalyzer
    )
) {
    companion object {
        @Volatile
        private var sharedInstance: AppContainer? = null

        /**
         * Returns a process-scoped [AppContainer] so Activity recreations (e.g., configuration
         * changes) never allocate duplicate [LiveAudioEngine] instances or coroutine scopes.
         */
        fun getOrCreateDefault(context: Context): AppContainer {
            return sharedInstance ?: synchronized(this) {
                sharedInstance ?: createDefault(context.applicationContext).also {
                    sharedInstance = it
                }
            }
        }

        fun createDefault(
            context: Context,
            useInMemoryDatabase: Boolean = false,
            customAudioInputSource: AudioInputSource? = null,
            customFrequencyAnalyzer: FrequencyAnalyzer? = null,
            customAudioEventProcessor: AudioEventProcessor? = null,
            customTargetProfileRepository: InstrumentTargetProfileRepository? = null,
            customTuningAssessmentEngine: TuningAssessmentEngine? = null,
            customLessonContentRepository: LessonContentRepository? = null,
            customMetronomeSoundPlayer: MetronomeSoundPlayer? = null
        ): AppContainer {
            val database = if (useInMemoryDatabase) {
                SanturAcademyDatabase.createInMemory(context)
            } else {
                SanturAcademyDatabase.getInstance(context)
            }

            val assetInstrumentProfileRepo = AssetInstrumentProfileRepository(
                context = context,
                parser = InstrumentProfileParser()
            )
            val governedInstrumentProfileRepo = RoomSanturInstrumentProfileRepository(
                dao = database.instrumentProfileDao()
            )
            val instrumentProfileRepo = CompositeInstrumentProfileRepository(
                assetRepository = assetInstrumentProfileRepo,
                governedRepository = governedInstrumentProfileRepo
            )
            val instrumentTargetProfileRepo = customTargetProfileRepository
                ?: AssetInstrumentTargetProfileRepository(
                    context = context,
                    parser = InstrumentTargetProfileParser()
                )
            val instrumentEngine = DataDrivenInstrumentEngine(instrumentProfileRepo)
            val lessonContentRepo = customLessonContentRepository
                ?: AssetLessonContentRepository(
                    context = context,
                    parser = LessonContentParser(),
                    assetPath = AssetLessonContentRepository.FOUNDATION_COURSE_ASSET_PATH
                )
            val learnerRepo = RoomLearnerProfileRepository(database.learnerProfileDao())
            val progressRepo = RoomProgressRepository(database.progressDao())
            val progressEngine = ProgressEngine(progressRepo)
            val learningEngine = LearningEngine(
                lessonContentRepository = lessonContentRepo,
                progressRepository = progressRepo,
                progressEngine = progressEngine
            )
            val lessonEngine = LessonEngine(
                lessonContentRepository = lessonContentRepo,
                progressRepository = progressRepo,
                progressEngine = progressEngine
            )
            val practiceSessionController = PracticeSessionController()

            val audioInputSource = customAudioInputSource ?: AndroidAudioRecordInputSource(
                backend = AndroidAudioRecordBackend(context.applicationContext)
            )
            val frequencyAnalyzer = customFrequencyAnalyzer ?: YinFrequencyAnalyzer()
            val audioEventProcessor = customAudioEventProcessor ?: AudioEventProcessor()
            val audioEngine = LiveAudioEngine(
                inputSource = audioInputSource,
                frequencyAnalyzer = frequencyAnalyzer,
                eventProcessor = audioEventProcessor,
                pitchDetector = FrequencyAnalyzerPitchDetector(frequencyAnalyzer)
            )
            val metronomeEngine = MetronomeEngine(
                soundPlayer = customMetronomeSoundPlayer ?: AndroidAudioTrackMetronomePlayer()
            )
            val assessmentEngine = Phase1AssessmentEngine()
            val tuningAssessmentEngine = customTuningAssessmentEngine ?: DefaultTuningAssessmentEngine()
            val practiceEngine = Phase1PracticeEngine(
                instrumentEngine = instrumentEngine,
                audioEngine = audioEngine,
                assessmentEngine = assessmentEngine,
                progressEngine = progressEngine
            )
            val parentDashboardService = LocalParentDashboardService(
                learnerRepository = learnerRepo,
                progressEngine = progressEngine
            )
            val audioRecognitionEngine = SanturAudioRecognitionEngine(
                frequencyAnalyzer = frequencyAnalyzer
            )

            return AppContainer(
                database = database,
                instrumentProfileRepository = instrumentProfileRepo,
                governedInstrumentProfileRepository = governedInstrumentProfileRepo,
                instrumentTargetProfileRepository = instrumentTargetProfileRepo,
                instrumentEngine = instrumentEngine,
                lessonContentRepository = lessonContentRepo,
                learnerProfileRepository = learnerRepo,
                progressRepository = progressRepo,
                progressEngine = progressEngine,
                learningEngine = learningEngine,
                lessonEngine = lessonEngine,
                practiceSessionController = practiceSessionController,
                audioInputSource = audioInputSource,
                frequencyAnalyzer = frequencyAnalyzer,
                audioEventProcessor = audioEventProcessor,
                audioEngine = audioEngine,
                metronomeEngine = metronomeEngine,
                assessmentEngine = assessmentEngine,
                tuningAssessmentEngine = tuningAssessmentEngine,
                practiceEngine = practiceEngine,
                parentDashboardService = parentDashboardService,
                audioRecognitionEngine = audioRecognitionEngine
            )
        }
    }
}
