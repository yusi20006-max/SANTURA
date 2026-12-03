package com.example.santuracademy.designsystem

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Structural UX configuration differentiating Child and Adult experiences.
 * Goes far beyond color/font changes: governs dashboard architecture,
 * information density, guidance framing, parent-access visibility, and copy style.
 */
enum class ExperienceMode {
    CHILD_GUIDED_ADVENTURE,
    ADULT_CONSERVATORY_STUDIO
}

data class TrackExperienceConfig(
    val mode: ExperienceMode,
    val trackTitleFa: String,
    val greetingPrefixFa: String,
    val dashboardSubtitleFa: String,
    val primaryActionLabelFa: String,
    val learningPathHeaderFa: String,
    val practiceCardTitleFa: String,
    val showParentShortcutOnDashboard: Boolean,
    val showTechnicalProfileMetadata: Boolean,
    val showDetailedPrerequisites: Boolean,
    val showStarRibbon: Boolean,
    val cardSpacing: Dp,
    val primaryButtonMinHeight: Dp
) {
    companion object {
        fun forChild(): TrackExperienceConfig = TrackExperienceConfig(
            mode = ExperienceMode.CHILD_GUIDED_ADVENTURE,
            trackTitleFa = "مسیر کودک",
            greetingPrefixFa = "سلام دوست عزیز،",
            dashboardSubtitleFa = "بیا قدم‌به‌قدم با سنتور آشنا بشیم و تمرین کنیم!",
            primaryActionLabelFa = "شروع یادگیری",
            learningPathHeaderFa = "مسیر یادگیری سنتور من",
            practiceCardTitleFa = "اتاق تمرین سنتور",
            showParentShortcutOnDashboard = true,
            showTechnicalProfileMetadata = false,
            showDetailedPrerequisites = false,
            showStarRibbon = true,
            cardSpacing = 18.dp,
            primaryButtonMinHeight = 56.dp
        )

        fun forAdult(): TrackExperienceConfig = TrackExperienceConfig(
            mode = ExperienceMode.ADULT_CONSERVATORY_STUDIO,
            trackTitleFa = "مسیر بزرگسال",
            greetingPrefixFa = "خوش آمدید،",
            dashboardSubtitleFa = "میز کار آموزشی و تمرین ساختارمند سنتور ایرانی",
            primaryActionLabelFa = "شروع یادگیری",
            learningPathHeaderFa = "ساختار و مسیر یادگیری سنتور",
            practiceCardTitleFa = "صفحه تمرین هدایت‌شده سنتور",
            showParentShortcutOnDashboard = false,
            showTechnicalProfileMetadata = true,
            showDetailedPrerequisites = true,
            showStarRibbon = false,
            cardSpacing = 14.dp,
            primaryButtonMinHeight = 50.dp
        )
    }
}
