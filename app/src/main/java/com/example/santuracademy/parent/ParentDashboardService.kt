package com.example.santuracademy.parent

import com.example.santuracademy.learner.LearnerProfile
import com.example.santuracademy.learner.LearnerProfileRepository
import com.example.santuracademy.learner.LearnerTrack
import com.example.santuracademy.progress.ProgressEngine
import com.example.santuracademy.progress.ProgressSummary
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.ExperimentalCoroutinesApi

/**
 * Parent Dashboard domain contract & Phase 1 local aggregator.
 * Advanced controls (PIN lock, weekly time schedules, guided alerts) are explicitly
 * marked as Phase 2 placeholders.
 */

data class ChildLearnerSnapshot(
    val profile: LearnerProfile,
    val progressSummary: ProgressSummary
)

data class ParentDashboardState(
    val childSnapshots: List<ChildLearnerSnapshot>,
    val isAdvancedControlsImplemented: Boolean = false,
    val phaseNoticeFa: String = "امکانات پیشرفته داشبورد والدین (قفل والدین، گزارش هفتگی تفصیلی و زمان‌بندی تمرین) در فاز ۲ پیاده‌سازی می‌شود."
)

interface ParentDashboardService {
    fun observeParentDashboard(): Flow<ParentDashboardState>
}

class LocalParentDashboardService(
    private val learnerRepository: LearnerProfileRepository,
    private val progressEngine: ProgressEngine
) : ParentDashboardService {

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun observeParentDashboard(): Flow<ParentDashboardState> {
        return learnerRepository.allLearners.flatMapLatest { learners ->
            val children = learners.filter { it.track == LearnerTrack.CHILD }
            if (children.isEmpty()) {
                flowOf(ParentDashboardState(childSnapshots = emptyList()))
            } else {
                val flows = children.map { child ->
                    progressEngine.observeProgressSummary(child.learnerId)
                }
                combine(flows) { summaries ->
                    ParentDashboardState(
                        childSnapshots = children.zip(summaries.toList()) { profile, summary ->
                            ChildLearnerSnapshot(profile = profile, progressSummary = summary)
                        }
                    )
                }
            }
        }
    }
}
