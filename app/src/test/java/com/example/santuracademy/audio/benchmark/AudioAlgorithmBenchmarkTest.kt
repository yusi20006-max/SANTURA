package com.example.santuracademy.audio.benchmark

import com.example.santuracademy.audio.FrequencyAnalysisResult
import com.example.santuracademy.audio.OnsetDetectionResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Phase 2-D: Independent Algorithm Benchmark Preparation Tests.
 *
 * Verifies all 10 synthetic signal categories, records factual benchmark telemetry for SANTURA's
 * current YIN and Hybrid Spectral-Energy implementations, and proves pluggable candidate comparison.
 *
 * Disclaimer: Synthetic results validate controlled math behavior ONLY and do NOT prove real
 * Iranian Santur acoustic performance.
 */
class AudioAlgorithmBenchmarkTest {

    private val runner = AudioAlgorithmBenchmarkRunner()

    @Test
    fun `standard synthetic benchmark suite covers all 10 required signal categories and executes cleanly`() {
        val suite = BenchmarkSignalFactory.buildStandardSuite()
        val coveredTypes = suite.map { it.scenarioType }.toSet()

        assertEquals(
            "Suite must cover every BenchmarkSignalScenarioType",
            BenchmarkSignalScenarioType.entries.toSet(),
            coveredTypes
        )

        val report = runner.runSuite(
            cases = suite,
            frequencyCandidates = listOf(YinFrequencyAnalyzerCandidate()),
            onsetCandidates = listOf(HybridSpectralEnergyOnsetCandidate())
        )

        assertTrue(report.syntheticDisclaimer.contains("DO NOT prove real-world Iranian Santur"))
        assertEquals(suite.size, report.frequencyResults.size)
        assertEquals(suite.size, report.onsetResults.size)

        // Emit factual telemetry to test stdout for evidence-based reporting
        report.frequencyResults.forEach { m ->
            println(
                "BENCHMARK_2D_FREQ case=${m.caseId} voiced=${m.voicedFrames}/${m.totalFrames} " +
                    "maeHz=${m.meanAbsoluteErrorHz?.let { "%.2f".format(it) } ?: "N/A"} " +
                    "maeCents=${m.meanAbsoluteErrorCents?.let { "%.2f".format(it) } ?: "N/A"} " +
                    "meanConf=${"%.3f".format(m.meanConfidence)} " +
                    "avgUs=${"%.1f".format(m.avgProcessingMicros)}"
            )
        }
        report.onsetResults.forEach { m ->
            println(
                "BENCHMARK_2D_ONSET case=${m.caseId} expected=${m.expectedOnsetCount} " +
                    "matched=${m.matchedOnsetCount} missed=${m.missedOnsetCount} fp=${m.falsePositiveCount} " +
                    "latencyMs=${m.meanDetectionLatencyMs?.let { "%.1f".format(it) } ?: "N/A"} " +
                    "avgUs=${"%.1f".format(m.avgProcessingMicros)}"
            )
        }
    }

    @Test
    fun `pure sine and harmonic rich signals achieve tight frequency accuracy and exact onset detection`() {
        val cases = listOf(
            BenchmarkSignalFactory.pureSineCase(440.0),
            BenchmarkSignalFactory.harmonicRichCase(293.66)
        )
        val report = runner.runSuite(
            cases = cases,
            frequencyCandidates = listOf(YinFrequencyAnalyzerCandidate()),
            onsetCandidates = listOf(HybridSpectralEnergyOnsetCandidate())
        )

        report.frequencyResults.forEach { metric ->
            assertTrue("Expected voiced frames for ${metric.caseId}", metric.voicedFrames >= 7)
            assertNotNull(metric.meanAbsoluteErrorHz)
            assertTrue(
                "Expected MAE < 1.5 Hz for ${metric.caseId}, got ${metric.meanAbsoluteErrorHz}",
                metric.meanAbsoluteErrorHz!! < 1.5
            )
            assertTrue(
                "Expected MAE < 6 cents for ${metric.caseId}, got ${metric.meanAbsoluteErrorCents}",
                metric.meanAbsoluteErrorCents!! < 6.0
            )
        }

        report.onsetResults.forEach { metric ->
            assertEquals("Expected exact match for ${metric.caseId}", 1, metric.matchedOnsetCount)
            assertEquals("Expected 0 missed onsets for ${metric.caseId}", 0, metric.missedOnsetCount)
            assertEquals("Expected 0 false positives for ${metric.caseId}", 0, metric.falsePositiveCount)
        }
    }

    @Test
    fun `decaying percussive and variable attack durations are segmented without false positives`() {
        val cases = listOf(
            BenchmarkSignalFactory.decayingPercussiveCase(392.0),
            BenchmarkSignalFactory.variableAttackDurationCase(3.0, "fast_3ms"),
            BenchmarkSignalFactory.variableAttackDurationCase(25.0, "medium_25ms"),
            BenchmarkSignalFactory.variableAttackDurationCase(60.0, "slow_60ms")
        )
        val report = runner.runSuite(
            cases = cases,
            frequencyCandidates = listOf(YinFrequencyAnalyzerCandidate()),
            onsetCandidates = listOf(HybridSpectralEnergyOnsetCandidate())
        )

        report.onsetResults.forEach { metric ->
            assertEquals("Expected 1 matched onset for ${metric.caseId}", 1, metric.matchedOnsetCount)
            assertEquals("Expected 0 missed onsets for ${metric.caseId}", 0, metric.missedOnsetCount)
            assertEquals("Expected 0 false positives for ${metric.caseId}", 0, metric.falsePositiveCount)
        }
    }

    @Test
    fun `silence and background noise only produce zero false positive onsets and zero voiced claims`() {
        val cases = listOf(
            BenchmarkSignalFactory.silenceCase(),
            BenchmarkSignalFactory.backgroundNoiseOnlyCase()
        )
        val report = runner.runSuite(
            cases = cases,
            frequencyCandidates = listOf(YinFrequencyAnalyzerCandidate()),
            onsetCandidates = listOf(HybridSpectralEnergyOnsetCandidate())
        )

        report.frequencyResults.forEach { metric ->
            assertEquals("Expected 0 voiced frames for ${metric.caseId}", 0, metric.voicedFrames)
        }
        report.onsetResults.forEach { metric ->
            assertEquals("Expected 0 false positive onsets for ${metric.caseId}", 0, metric.falsePositiveCount)
        }
    }

    @Test
    fun `tone in background noise and weak plus strong attacks are detected accurately`() {
        val cases = listOf(
            BenchmarkSignalFactory.toneInBackgroundNoiseCase(330.0),
            BenchmarkSignalFactory.weakAndStrongAttacksCase()
        )
        val report = runner.runSuite(
            cases = cases,
            frequencyCandidates = listOf(YinFrequencyAnalyzerCandidate()),
            onsetCandidates = listOf(HybridSpectralEnergyOnsetCandidate())
        )

        val noisyToneFreq = report.frequencyResults.first { it.caseId.startsWith("tone_in_background_noise") }
        assertTrue("Tone in noise should produce voiced frames", noisyToneFreq.voicedFrames >= 6)
        assertTrue("Tone in noise MAE should be < 2.5 Hz", (noisyToneFreq.meanAbsoluteErrorHz ?: 99.0) < 2.5)

        val weakStrongOnset = report.onsetResults.first { it.caseId == "weak_and_strong_attacks" }
        assertEquals("Both weak and strong attacks should be detected", 2, weakStrongOnset.matchedOnsetCount)
        assertEquals(0, weakStrongOnset.missedOnsetCount)
    }

    @Test
    fun `clipping case is flagged unreliable and never produces confident voiced claims`() {
        val cases = listOf(BenchmarkSignalFactory.clippingCase(440.0))
        val report = runner.runSuite(
            cases = cases,
            frequencyCandidates = listOf(YinFrequencyAnalyzerCandidate()),
            onsetCandidates = listOf(HybridSpectralEnergyOnsetCandidate())
        )

        val freqMetric = report.frequencyResults.single()
        assertEquals("Severely clipped frames must not output voiced frequency", 0, freqMetric.voicedFrames)
        assertTrue("Severely clipped frames must increment unreliableFrameCount", freqMetric.unreliableFrameCount >= 8)

        val onsetMetric = report.onsetResults.single()
        assertTrue("Onset detector must flag clipped frames unreliable", onsetMetric.unreliableFrameCount >= 8)
    }

    @Test
    fun `frequency drift and simultaneous multi-tone cases record deterministic metrics`() {
        val cases = listOf(
            BenchmarkSignalFactory.frequencyDriftCase(440.0, 470.0),
            BenchmarkSignalFactory.simultaneousMultiToneCase()
        )
        val report = runner.runSuite(
            cases = cases,
            frequencyCandidates = listOf(YinFrequencyAnalyzerCandidate()),
            onsetCandidates = listOf(HybridSpectralEnergyOnsetCandidate())
        )

        val driftMetric = report.frequencyResults.first { it.scenarioType == BenchmarkSignalScenarioType.FREQUENCY_DRIFT }
        assertTrue("Frequency drift should track voiced frames", driftMetric.voicedFrames >= 6)
        assertTrue(
            "Mean frequency of 440->470Hz chirp should stay inside [435, 475] Hz",
            (driftMetric.meanEstimatedHz ?: 0.0) in 435.0..475.0
        )

        val multiToneMetric = report.frequencyResults.first { it.scenarioType == BenchmarkSignalScenarioType.SIMULTANEOUS_MULTI_TONE }
        assertEquals(cases[1].frames.size, multiToneMetric.totalFrames)
        assertTrue(multiToneMetric.meanConfidence in 0.0..1.0)
    }

    @Test
    fun `pluggable candidate interface supports side-by-side comparison of multiple algorithms`() {
        val silentStubFreqCandidate = object : FrequencyEstimatorCandidate {
            override val candidateId: String = "custom_stub_baseline"
            override val family: FrequencyAlgorithmFamily = FrequencyAlgorithmFamily.CUSTOM
            override val description: String = "Test stub proving pluggable multi-algorithm comparison"
            override fun estimate(samples: ShortArray, sampleRateHz: Int, timestampMs: Long): FrequencyAnalysisResult =
                FrequencyAnalysisResult.inactive(
                    analyzerId = "custom_stub_baseline",
                    messageFa = "آزمون مقایسه‌ای"
                )
        }

        val silentStubOnsetCandidate = object : OnsetDetectorCandidate {
            override val candidateId: String = "custom_onset_stub"
            override val family: OnsetAlgorithmFamily = OnsetAlgorithmFamily.CUSTOM
            override val description: String = "Test stub proving pluggable onset comparison"
            override fun processFrame(samples: ShortArray, sampleRateHz: Int, timestampMs: Long): OnsetDetectionResult =
                OnsetDetectionResult.inactive()
            override fun reset() = Unit
        }

        val cases = listOf(BenchmarkSignalFactory.pureSineCase(440.0))
        val report = runner.runSuite(
            cases = cases,
            frequencyCandidates = listOf(YinFrequencyAnalyzerCandidate(), silentStubFreqCandidate),
            onsetCandidates = listOf(HybridSpectralEnergyOnsetCandidate(), silentStubOnsetCandidate)
        )

        assertEquals(2, report.frequencyResults.size)
        assertEquals(2, report.onsetResults.size)
        assertEquals(FrequencyAlgorithmFamily.YIN_CURRENT, report.frequencyResults[0].family)
        assertEquals(FrequencyAlgorithmFamily.CUSTOM, report.frequencyResults[1].family)
        assertEquals(OnsetAlgorithmFamily.HYBRID_SPECTRAL_ENERGY_CURRENT, report.onsetResults[0].family)
        assertEquals(OnsetAlgorithmFamily.CUSTOM, report.onsetResults[1].family)
    }

    @Test
    fun `phase 2-E multi-sample-rate and multi-frame-size matrices maintain accuracy and report allocation telemetry`() {
        val rateCases = BenchmarkSignalFactory.buildMultiSampleRateMatrix(frameSize = 2048)
        val frameCases = BenchmarkSignalFactory.buildMultiFrameSizeMatrix(sampleRateHz = 44_100)
        val allCases = rateCases + frameCases

        val report = runner.runSuite(
            cases = allCases,
            frequencyCandidates = listOf(YinFrequencyAnalyzerCandidate()),
            onsetCandidates = listOf(HybridSpectralEnergyOnsetCandidate())
        )

        assertEquals(BenchmarkDataDomain.SYNTHETIC_LABORATORY, report.dataDomain)
        assertEquals(allCases.size, report.frequencyResults.size)
        assertEquals(allCases.size, report.onsetResults.size)

        val seenRates = report.frequencyResults.map { it.sampleRateHz }.toSet()
        assertEquals(BenchmarkSignalFactory.SUPPORTED_BENCHMARK_SAMPLE_RATES.toSet(), seenRates)

        val seenFrameSizes = report.frequencyResults.map { it.frameSize }.toSet()
        assertEquals(BenchmarkSignalFactory.SUPPORTED_BENCHMARK_FRAME_SIZES.toSet(), seenFrameSizes)

        report.frequencyResults.forEach { m ->
            println(
                "BENCHMARK_2E_FREQ sr=${m.sampleRateHz} frame=${m.frameSize} case=${m.caseId} " +
                    "voiced=${m.voicedFrames}/${m.totalFrames} " +
                    "maeHz=${m.meanAbsoluteErrorHz?.let { "%.2f".format(it) } ?: "N/A"} " +
                    "maeCents=${m.meanAbsoluteErrorCents?.let { "%.2f".format(it) } ?: "N/A"} " +
                    "avgUs=${"%.1f".format(m.avgProcessingMicros)} " +
                    "allocB=${m.estimatedAllocatedBytesPerFrame ?: -1}"
            )
            assertTrue("Expected voiced frames for ${m.caseId} @ ${m.sampleRateHz}Hz/${m.frameSize}", m.voicedFrames >= 5)
            assertTrue(
                "Expected MAE < 3.0 Hz for ${m.caseId} @ ${m.sampleRateHz}Hz/${m.frameSize}, got ${m.meanAbsoluteErrorHz}",
                (m.meanAbsoluteErrorHz ?: 99.0) < 3.0
            )
        }

        report.onsetResults.forEach { m ->
            println(
                "BENCHMARK_2E_ONSET sr=${m.sampleRateHz} frame=${m.frameSize} case=${m.caseId} " +
                    "matched=${m.matchedOnsetCount}/${m.expectedOnsetCount} fp=${m.falsePositiveCount} " +
                    "latencyMs=${m.meanDetectionLatencyMs?.let { "%.1f".format(it) } ?: "N/A"} " +
                    "avgUs=${"%.1f".format(m.avgProcessingMicros)} " +
                    "allocB=${m.estimatedAllocatedBytesPerFrame ?: -1}"
            )
            assertEquals("Expected exact onset match for ${m.caseId} @ ${m.sampleRateHz}Hz/${m.frameSize}", 1, m.matchedOnsetCount)
            assertEquals("Expected 0 false positives for ${m.caseId}", 0, m.falsePositiveCount)
        }
    }

    @Test
    fun `phase 2-E harmonic interference, amplitude sweep, decay envelopes, and invalid WAV fixtures execute deterministically`() {
        val cases = listOf(
            BenchmarkSignalFactory.harmonicInterferenceCase(261.63),
            BenchmarkSignalFactory.amplitudeVariationCase(440.0, 0.04, "weak_minus28dbfs"),
            BenchmarkSignalFactory.amplitudeVariationCase(440.0, 0.25, "medium_minus12dbfs"),
            BenchmarkSignalFactory.amplitudeVariationCase(440.0, 0.72, "strong_minus3dbfs"),
            BenchmarkSignalFactory.decayingPercussiveCase(392.0, decayTimeSec = 0.06, caseSuffix = "fast_60ms"),
            BenchmarkSignalFactory.decayingPercussiveCase(392.0, decayTimeSec = 0.60, caseSuffix = "long_600ms")
        )
        val validWav = com.example.santuracademy.audio.fixture.WavPcmFixtureLoader.encodePcm16Wav(
            samples = ShortArray(2048) { idx -> (kotlin.math.sin(2.0 * kotlin.math.PI * 440.0 * idx / 44100.0) * 16000).toInt().toShort() },
            sampleRateHz = 44100
        )
        val truncatedWav = validWav.copyOf(validWav.size / 2)
        val fixtureSamples = listOf(
            "valid_pcm16_44100.wav" to validWav,
            "empty.wav" to ByteArray(0),
            "invalid_header.wav" to "NOT_A_WAV_FILE_HEADER_1234".toByteArray(),
            "truncated.wav" to truncatedWav
        )

        val report = runner.runSuite(
            cases = cases,
            frequencyCandidates = listOf(YinFrequencyAnalyzerCandidate()),
            onsetCandidates = listOf(HybridSpectralEnergyOnsetCandidate()),
            fixtureSamples = fixtureSamples
        )

        val harmonicInterference = report.frequencyResults.first { it.scenarioType == BenchmarkSignalScenarioType.HARMONIC_INTERFERENCE }
        assertTrue("Harmonic interference should still detect voiced fundamental", harmonicInterference.voicedFrames >= 6)
        assertTrue(
            "YIN should resist octave error under strong 2nd/3rd harmonics, got MAE=${harmonicInterference.meanAbsoluteErrorHz}",
            (harmonicInterference.meanAbsoluteErrorHz ?: 999.0) < 3.0
        )

        val ampCases = report.frequencyResults.filter { it.scenarioType == BenchmarkSignalScenarioType.AMPLITUDE_VARIATION }
        assertEquals(3, ampCases.size)
        ampCases.forEach { m ->
            assertTrue("Amplitude case ${m.caseId} should be voiced", m.voicedFrames >= 7)
            assertTrue("Amplitude case ${m.caseId} MAE < 2.0 Hz", (m.meanAbsoluteErrorHz ?: 99.0) < 2.0)
        }

        assertEquals(4, report.fixtureValidationResults.size)
        assertTrue(report.fixtureValidationResults[0].accepted)
        assertTrue(!report.fixtureValidationResults[1].accepted)
        assertTrue(!report.fixtureValidationResults[2].accepted)
        assertTrue(!report.fixtureValidationResults[3].accepted)

        report.fixtureValidationResults.forEach { f ->
            println("BENCHMARK_2E_FIXTURE case=${f.fixtureCaseId} accepted=${f.accepted} err=${f.errorCodeName ?: "NONE"} us=${f.elapsedMicros}")
        }
    }
}
