package com.example.santuracademy

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Automated Architecture Dependency Boundary Verification.
 * Enforces acyclic, decoupled module boundaries mandated in Phase 1:
 * - Learning Engine must NOT depend on instrument profile or instrument engine.
 * - Audio Engine must NOT depend on instrument profiles, layouts, or lesson content.
 * - Assessment Engine must NOT depend on concrete instrument profiles or lesson content.
 * - Progress Engine must NOT depend on instrument model/profile.
 * - Shared Design System must NOT depend on engines or Room local storage.
 * - Zero dependency or reference to Pianova anywhere in main source code.
 */
class ArchitectureBoundaryTest {

    private fun resolveMainSourceRoot(): File {
        val candidates = listOf(
            File("src/main/java/com/example/santuracademy"),
            File("app/src/main/java/com/example/santuracademy")
        )
        return candidates.firstOrNull { it.exists() && it.isDirectory }
            ?: error("Could not locate santuracademy main source directory from ${File(".").absolutePath}")
    }

    private fun readPackageFiles(relativePackageDir: String): List<File> {
        val dir = File(resolveMainSourceRoot(), relativePackageDir)
        assertTrue("Expected package directory to exist: ${dir.path}", dir.exists() && dir.isDirectory)
        return dir.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
    }

    private fun extractImports(file: File): List<String> =
        file.readLines()
            .map { it.trim() }
            .filter { it.startsWith("import ") }
            .map { it.removePrefix("import ").trim() }

    @Test
    fun `learning engine does not depend on specific instrument layout or profile`() {
        val files = readPackageFiles("learning")
        assertTrue(files.isNotEmpty())
        files.forEach { file ->
            val imports = extractImports(file)
            assertTrue(
                "Learning Engine (${file.name}) must not import instrument.profile or instrument.engine",
                imports.none { it.contains(".instrument.") }
            )
        }
    }

    @Test
    fun `audio engine does not contain instrument-specific imports or note mappings`() {
        val files = readPackageFiles("audio")
        assertTrue(files.isNotEmpty())
        files.forEach { file ->
            val imports = extractImports(file)
            assertTrue(
                "Audio Engine (${file.name}) must not import instrument, lesson, learning, assessment, localstorage, Room, or cloud/network SDKs",
                imports.none {
                    it.contains(".instrument.") ||
                        it.contains(".lesson.") ||
                        it.contains(".learning.") ||
                        it.contains(".assessment.") ||
                        it.contains(".localstorage.") ||
                        it.startsWith("androidx.room") ||
                        it.contains("firebase") ||
                        it.contains("retrofit") ||
                        it.contains("okhttp")
                }
            )
            val source = file.readText()
            assertTrue(
                "Audio Engine (${file.name}) must not hardcode 9-kharak identifiers",
                !source.contains("iranian_santur_9_kharak") && !source.contains("SANTUR_9K")
            )
        }
    }

    @Test
    fun `assessment engine receives instrument and lesson only via its own interfaces`() {
        val files = readPackageFiles("assessment")
        assertTrue(files.isNotEmpty())
        files.forEach { file ->
            val imports = extractImports(file)
            assertTrue(
                "Assessment Engine (${file.name}) must not directly import instrument or lesson packages",
                imports.none {
                    it.contains(".instrument.") ||
                        it.contains(".lesson.") ||
                        it.contains(".localstorage.")
                }
            )
        }
    }

    @Test
    fun `progress engine is independent of instrument model`() {
        val files = readPackageFiles("progress")
        assertTrue(files.isNotEmpty())
        files.forEach { file ->
            val imports = extractImports(file)
            assertTrue(
                "Progress Engine (${file.name}) must not import instrument packages",
                imports.none { it.contains(".instrument.") }
            )
        }
    }

    @Test
    fun `instrument engine does not hardcode 9-kharak profile or layout constants`() {
        val files = readPackageFiles("instrument/engine")
        assertTrue(files.isNotEmpty())
        files.forEach { file ->
            val source = file.readText()
            assertTrue(
                "Instrument Engine (${file.name}) must not hardcode 9-kharak profile ID",
                !source.contains("iranian_santur_9_kharak") && !source.contains("SANTUR_9K")
            )
        }
    }

    @Test
    fun `shared design system does not depend on localstorage or engines`() {
        val files = readPackageFiles("designsystem")
        assertTrue(files.isNotEmpty())
        files.forEach { file ->
            val imports = extractImports(file)
            assertTrue(
                "Design System (${file.name}) must remain independent of storage and engines",
                imports.none {
                    it.contains(".localstorage.") ||
                        it.contains(".instrument.") ||
                        it.contains(".learning.") ||
                        it.contains(".audio.") ||
                        it.contains(".assessment.") ||
                        it.contains(".progress.")
                }
            )
        }
    }

    @Test
    fun `project has zero dependency or references to Pianova`() {
        val root = resolveMainSourceRoot()
        val allKotlinFiles = root.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
        assertTrue(allKotlinFiles.isNotEmpty())
        allKotlinFiles.forEach { file ->
            val contentLower = file.readText().lowercase()
            assertTrue(
                "File ${file.name} must not reference Pianova",
                !contentLower.contains("pianova")
            )
        }
    }

    @Test
    fun `audio capture remains strictly offline and never persists raw samples to Room`() {
        val root = resolveMainSourceRoot()
        val allKotlinFiles = root.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
        allKotlinFiles.forEach { file ->
            val imports = extractImports(file)
            assertTrue(
                "File ${file.name} must remain offline-first with no cloud or network SDK imports",
                imports.none {
                    it.contains("com.google.firebase") ||
                        it.contains("retrofit2") ||
                        it.contains("okhttp3") ||
                        it.contains("io.ktor")
                }
            )
        }
        val localStorageFiles = readPackageFiles("localstorage")
        localStorageFiles.forEach { file ->
            val imports = extractImports(file)
            assertTrue(
                "LocalStorage (${file.name}) must not import audio frames or persist raw microphone samples",
                imports.none { it.contains(".audio.") }
            )
        }
    }

    @Test
    fun `frequency analyzer is pure Kotlin, UI-independent, instrument-independent, and decoupled from progress`() {
        val audioDir = File(resolveMainSourceRoot(), "audio")
        val pureFrequencyFiles = listOf(
            File(audioDir, "FrequencyAnalysisContracts.kt"),
            File(audioDir, "Radix2Fft.kt"),
            File(audioDir, "YinFrequencyAnalyzer.kt")
        )
        pureFrequencyFiles.forEach { file ->
            assertTrue("Expected Phase 2-B file to exist: ${file.name}", file.exists())
            val imports = extractImports(file)
            assertTrue(
                "Frequency analyzer (${file.name}) must not depend on Android framework, Compose UI, Room, instrument, lesson, learning, or progress",
                imports.none {
                    it.startsWith("android.") ||
                        it.startsWith("androidx.") ||
                        it.contains(".instrument.") ||
                        it.contains(".lesson.") ||
                        it.contains(".learning.") ||
                        it.contains(".progress.") ||
                        it.contains(".localstorage.") ||
                        it.contains(".app.")
                }
            )
            val codeWithoutComments = file.readLines()
                .filterNot { it.trim().startsWith("*") || it.trim().startsWith("//") || it.trim().startsWith("/*") }
                .joinToString("\n")
                .lowercase()
            assertTrue(
                "Frequency analyzer (${file.name}) must not hardcode Santur Dastgah or note tables in code",
                !codeWithoutComments.contains("shur") &&
                    !codeWithoutComments.contains("mahur") &&
                    !codeWithoutComments.contains("koron") &&
                    !codeWithoutComments.contains("sori")
            )
        }

        val progressFiles = readPackageFiles("progress")
        progressFiles.forEach { file ->
            val imports = extractImports(file)
            assertTrue(
                "Progress Engine (${file.name}) must remain independent of audio/frequency estimation",
                imports.none { it.contains(".audio.") }
            )
        }
    }

    @Test
    fun `phase 2-C onset, event segmentation, and temporal tracker are pure Kotlin, acyclic, UI-independent, and instrument-independent`() {
        val audioDir = File(resolveMainSourceRoot(), "audio")
        val phase2CFiles = listOf(
            File(audioDir, "AudioEventContracts.kt"),
            File(audioDir, "HybridSpectralEnergyOnsetDetector.kt"),
            File(audioDir, "AdaptiveTemporalFrequencyTracker.kt"),
            File(audioDir, "EnvelopeAudioEventSegmenter.kt")
        )
        phase2CFiles.forEach { file ->
            assertTrue("Expected Phase 2-C file to exist: ${file.name}", file.exists())
            val imports = extractImports(file)
            assertTrue(
                "Phase 2-C (${file.name}) must be pure Kotlin without Android, Compose, Room, instrument, lesson, learning, progress, or cloud imports",
                imports.none {
                    it.startsWith("android.") ||
                        it.startsWith("androidx.") ||
                        it.contains(".instrument.") ||
                        it.contains(".lesson.") ||
                        it.contains(".learning.") ||
                        it.contains(".progress.") ||
                        it.contains(".localstorage.") ||
                        it.contains(".app.") ||
                        it.contains("firebase") ||
                        it.contains("retrofit") ||
                        it.contains("okhttp")
                }
            )
            val codeWithoutComments = file.readLines()
                .filterNot { it.trim().startsWith("*") || it.trim().startsWith("//") || it.trim().startsWith("/*") }
                .joinToString("\n")
                .lowercase()
            assertTrue(
                "Phase 2-C (${file.name}) must not hardcode Santur Dastgah, Mizrab, or note mapping assumptions",
                !codeWithoutComments.contains("shur") &&
                    !codeWithoutComments.contains("mahur") &&
                    !codeWithoutComments.contains("koron") &&
                    !codeWithoutComments.contains("sori") &&
                    !codeWithoutComments.contains("mizrab") &&
                    !codeWithoutComments.contains("kharak")
            )
        }

        // Acyclic dependency check: Phase 2-B FrequencyAnalyzer must NOT depend on Phase 2-C classes
        val phase2BFiles = listOf(
            File(audioDir, "FrequencyAnalysisContracts.kt"),
            File(audioDir, "Radix2Fft.kt"),
            File(audioDir, "YinFrequencyAnalyzer.kt")
        )
        val phase2CSymbols = listOf(
            "OnsetDetector",
            "HybridSpectralEnergyOnsetDetector",
            "AudioEventSegmenter",
            "EnvelopeAudioEventSegmenter",
            "TemporalFrequencyTracker",
            "AdaptiveTemporalFrequencyTracker",
            "AudioEventProcessor",
            "AudioEventEngineState"
        )
        phase2BFiles.forEach { file ->
            val src = file.readText()
            phase2CSymbols.forEach { symbol ->
                assertTrue(
                    "Phase 2-B (${file.name}) must NOT depend on Phase 2-C symbol $symbol (acyclic boundary)",
                    !src.contains(symbol)
                )
            }
        }
    }

    @Test
    fun `phase 2-D tuning assessment engine is pure Kotlin and strictly decoupled from UI, Room, AudioRecord, and instrument profiles`() {
        val assessmentDir = File(resolveMainSourceRoot(), "assessment")
        val phase2DAssessmentFiles = listOf(
            File(assessmentDir, "TuningAssessmentContracts.kt"),
            File(assessmentDir, "DefaultTuningAssessmentEngine.kt")
        )
        phase2DAssessmentFiles.forEach { file ->
            assertTrue("Expected Phase 2-D file to exist: ${file.name}", file.exists())
            val imports = extractImports(file)
            assertTrue(
                "Phase 2-D Tuning Assessment (${file.name}) must have ZERO Android, Compose, Room, audio, instrument, or app imports",
                imports.none {
                    it.startsWith("android.") ||
                        it.startsWith("androidx.") ||
                        it.contains(".instrument.") ||
                        it.contains(".audio.") ||
                        it.contains(".lesson.") ||
                        it.contains(".learning.") ||
                        it.contains(".progress.") ||
                        it.contains(".localstorage.") ||
                        it.contains(".app.")
                }
            )
        }

        // AudioEngine must remain independent of InstrumentTargetProfile
        val audioFiles = readPackageFiles("audio")
        audioFiles.forEach { file ->
            val src = file.readText()
            assertTrue(
                "AudioEngine (${file.name}) must NOT reference InstrumentTargetProfile or tuning assessment",
                !src.contains("InstrumentTargetProfile") && !src.contains("TuningAssessmentEngine")
            )
        }

        // LearningEngine and ProgressEngine must remain independent of target profiles
        (readPackageFiles("learning") + readPackageFiles("progress")).forEach { file ->
            val src = file.readText()
            assertTrue(
                "${file.name} must remain independent of InstrumentTargetProfile",
                !src.contains("InstrumentTargetProfile")
            )
        }
    }

    @Test
    fun `project contains zero GPL or AGPL third-party DSP libraries or copied KookYar code`() {
        val root = resolveMainSourceRoot()
        val allKotlinFiles = root.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
        val forbiddenTokens = listOf("tarsosdsp", "be.tarsos", "aubio", "essentia", "kookyar")
        allKotlinFiles.forEach { file ->
            val codeWithoutComments = file.readLines()
                .filterNot { it.trim().startsWith("*") || it.trim().startsWith("//") || it.trim().startsWith("/*") }
                .joinToString("\n")
                .lowercase()
            forbiddenTokens.forEach { token ->
                assertTrue(
                    "Main source file ${file.name} must not depend on or copy forbidden external library '$token'",
                    !codeWithoutComments.contains(token)
                )
            }
        }
    }

    @Test
    fun `phase 2-E audio fixture infrastructure is pure Kotlin and strictly isolated from Android, Room, cloud, and instruments`() {
        val fixtureFiles = readPackageFiles("audio/fixture")
        assertTrue("Expected Phase 2-E audio/fixture files to exist", fixtureFiles.size >= 3)
        fixtureFiles.forEach { file ->
            val imports = extractImports(file)
            assertTrue(
                "Audio fixture (${file.name}) must be pure Kotlin without Android, Compose, Room, instrument, lesson, learning, progress, localstorage, app, or cloud imports",
                imports.none {
                    it.startsWith("android.") ||
                        it.startsWith("androidx.") ||
                        it.contains(".instrument.") ||
                        it.contains(".lesson.") ||
                        it.contains(".learning.") ||
                        it.contains(".assessment.") ||
                        it.contains(".progress.") ||
                        it.contains(".localstorage.") ||
                        it.contains(".app.") ||
                        it.contains("firebase") ||
                        it.contains("retrofit") ||
                        it.contains("okhttp")
                }
            )
        }
    }

    @Test
    fun `phase 3-A lesson engine is pure Kotlin and strictly independent of audio engine, instrument profiles, Android UI, and cloud`() {
        val learningFiles = readPackageFiles("learning")
        val lessonEngineFile = learningFiles.firstOrNull { it.name == "LessonEngine.kt" }
        assertTrue("Expected Phase 3-A LessonEngine.kt to exist", lessonEngineFile != null)
        learningFiles.forEach { file ->
            val imports = extractImports(file)
            assertTrue(
                "Learning module (${file.name}) must not import audio, instrument, localstorage, Android, Compose, or cloud packages",
                imports.none {
                    it.contains(".audio.") ||
                        it.contains(".instrument.") ||
                        it.contains(".localstorage.") ||
                        it.startsWith("android.") ||
                        it.startsWith("androidx.") ||
                        it.contains("firebase") ||
                        it.contains("retrofit") ||
                        it.contains("okhttp")
                }
            )
        }
    }
}
