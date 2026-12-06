package com.example.santuracademy.app.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.santuracademy.designsystem.PersianDigits
import com.example.santuracademy.designsystem.SanturColors
import com.example.santuracademy.designsystem.StatusChip
import com.example.santuracademy.instrument.profile.ExpertValidationStatus
import com.example.santuracademy.instrument.profile.InstrumentProfileCategory
import com.example.santuracademy.instrument.profile.InstrumentProfileValidationService
import com.example.santuracademy.instrument.profile.ProfileValidationReport
import com.example.santuracademy.instrument.profile.SanturInstrumentProfile
import com.example.santuracademy.instrument.profile.ValidationScope

/**
 * Phase 3-G: Instrument Profile & Expert Validation Management Screen.
 *
 * Dark studio RTL interface allowing learners and reviewers to:
 * - View & select active Santur instrument profiles
 * - Inspect structural specifications, versions, validation states, provenance, and mapping status
 * - Create, edit (version-incrementing), and delete (with confirmation) personal custom profiles
 * - Manage optional draft musical mapping entries while strictly blocking unvalidated recognition
 * - Protect system profiles from deletion
 */
@Composable
fun InstrumentProfileManagementScreen(
    profiles: List<SanturInstrumentProfile>,
    activeProfile: SanturInstrumentProfile?,
    defaultCreatorNameFa: String,
    onSelectProfile: (String) -> Unit,
    onCreateCustomProfile: (
        nameFa: String,
        creatorNameFa: String,
        kharakCount: Int,
        stringsPerGroup: Int,
        notesFa: String
    ) -> Unit,
    onEditUserProfile: (
        profileId: String,
        newNameFa: String,
        newCreatorNameFa: String,
        newKharakCount: Int,
        newStringsPerGroup: Int,
        newNotesFa: String
    ) -> Unit,
    onDeleteUserProfile: (String) -> Unit,
    onAddDraftMappingEntry: (
        profileId: String,
        groupId: String,
        musicalLabelFa: String,
        expectedFrequencyHz: Double?
    ) -> Unit,
    onSubmitForExpertValidation: (String) -> Unit,
    onApproveExpertValidation: (String, ValidationScope, String, String, String, String, String, String?) -> Unit = { _, _, _, _, _, _, _, _ -> },
    onRejectExpertValidation: (String, ValidationScope, String, String, String?) -> Unit = { _, _, _, _, _ -> },
    onNavigateBack: () -> Unit
) {
    var inspectedProfileId by remember(activeProfile?.profileId) {
        mutableStateOf(activeProfile?.profileId ?: profiles.firstOrNull()?.profileId)
    }
    var showCreateDialog by remember { mutableStateOf(false) }
    var editingProfile by remember { mutableStateOf<SanturInstrumentProfile?>(null) }
    var deletingProfile by remember { mutableStateOf<SanturInstrumentProfile?>(null) }
    var mappingTargetProfile by remember { mutableStateOf<SanturInstrumentProfile?>(null) }
    var reviewingProfile by remember { mutableStateOf<SanturInstrumentProfile?>(null) }

    val inspectedProfile = profiles.firstOrNull { it.profileId == inspectedProfileId }
        ?: activeProfile
        ?: profiles.firstOrNull()
    val inspectedReport = remember(inspectedProfile) {
        inspectedProfile?.let { InstrumentProfileValidationService.evaluateProfile(it) }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(SanturColors.StudioDeepBlack),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp)
                .testTag("instrument_profiles_screen_list"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Top Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("instrument_profiles_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "بازگشت",
                            tint = SanturColors.StudioTextPrimary
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "پروفایل‌های ساز سنتور و اعتبارسنجی",
                            style = MaterialTheme.typography.titleLarge,
                            color = SanturColors.StudioTextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "جداسازی ساختار ساز از نگاشت موسیقایی • آفلاین و محلی",
                            style = MaterialTheme.typography.bodySmall,
                            color = SanturColors.StudioTextMuted
                        )
                    }
                }
            }

            // Active Instrument Summary Card
            if (activeProfile != null) {
                item {
                    val activeReport = InstrumentProfileValidationService.evaluateProfile(activeProfile)
                    ActiveProfileSummaryCard(
                        profile = activeProfile,
                        report = activeReport
                    )
                }
            }

            // Create Custom Profile Primary Button
            item {
                Button(
                    onClick = { showCreateDialog = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("create_custom_profile_button"),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SanturColors.StudioDeepTeal,
                        contentColor = SanturColors.StudioTextPrimary
                    )
                ) {
                    Icon(imageVector = Icons.Rounded.Add, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("ساخت پروفایل شخصی جدید")
                }
            }

            // Profiles List Section Header
            item {
                Text(
                    text = "فهرست پروفایل‌های ساز (${PersianDigits.format(profiles.size)})",
                    style = MaterialTheme.typography.titleMedium,
                    color = SanturColors.StudioTextPrimary,
                    fontWeight = FontWeight.Bold
                )
            }

            // Profile Cards
            items(profiles, key = { it.profileId }) { profile ->
                val isSelected = profile.profileId == activeProfile?.profileId
                val isInspected = profile.profileId == inspectedProfile?.profileId
                val report = InstrumentProfileValidationService.evaluateProfile(profile)
                InstrumentProfileRowCard(
                    profile = profile,
                    report = report,
                    isActive = isSelected,
                    isInspected = isInspected,
                    onSelect = { onSelectProfile(profile.profileId) },
                    onInspect = { inspectedProfileId = profile.profileId },
                    onEdit = { editingProfile = profile },
                    onDeleteRequest = { deletingProfile = profile }
                )
            }

            // Detailed Profile Inspector (split into compact LazyColumn items for smooth small-screen scrolling)
            if (inspectedProfile != null && inspectedReport != null) {
                item {
                    ProfileDetailsHeaderCard(
                        profile = inspectedProfile,
                        report = inspectedReport
                    )
                }

                item {
                    ProfileStructuralAndProvenanceCard(
                        profile = inspectedProfile,
                        report = inspectedReport
                    )
                }

                item {
                    ProfileMappingStatusCard(
                        profile = inspectedProfile,
                        report = inspectedReport,
                        onAddDraftMapping = { mappingTargetProfile = inspectedProfile },
                        onSubmitForValidation = { onSubmitForExpertValidation(inspectedProfile.profileId) },
                        onOpenExpertReview = { reviewingProfile = inspectedProfile }
                    )
                }

                item {
                    ProfileAuditHistoryCard(profile = inspectedProfile)
                }
            }
        }
    }

    if (showCreateDialog) {
        CreateOrEditInstrumentProfileDialog(
            titleFa = "ساخت پروفایل شخصی ساز",
            initialNameFa = "",
            initialCreatorFa = defaultCreatorNameFa.ifBlank { "هنرجو" },
            initialKharakCount = 9,
            initialStringsPerGroup = 4,
            initialNotesFa = "",
            isEditMode = false,
            onDismiss = { showCreateDialog = false },
            onConfirm = { name, creator, kharaks, strings, notes ->
                onCreateCustomProfile(name, creator, kharaks, strings, notes)
                showCreateDialog = false
            }
        )
    }

    editingProfile?.let { target ->
        CreateOrEditInstrumentProfileDialog(
            titleFa = "ویرایش پروفایل شخصی (ایجاد نسخه ${PersianDigits.format(target.version + 1)})",
            initialNameFa = target.nameFa,
            initialCreatorFa = target.creatorNameFa,
            initialKharakCount = target.structuralSpec.kharakCount,
            initialStringsPerGroup = target.structuralSpec.defaultStringsPerGroup,
            initialNotesFa = target.structuralSpec.structuralSettings.additionalNotesFa,
            isEditMode = true,
            onDismiss = { editingProfile = null },
            onConfirm = { name, creator, kharaks, strings, notes ->
                onEditUserProfile(target.profileId, name, creator, kharaks, strings, notes)
                editingProfile = null
            }
        )
    }

    deletingProfile?.let { target ->
        AlertDialog(
            onDismissRequest = { deletingProfile = null },
            modifier = Modifier.testTag("delete_profile_confirm_dialog"),
            containerColor = SanturColors.StudioSurfaceElevated,
            titleContentColor = SanturColors.StudioTextPrimary,
            textContentColor = SanturColors.StudioTextMuted,
            title = {
                Text(
                    text = "تأیید حذف پروفایل شخصی",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = "آیا از حذف پروفایل «${target.nameFa}» مطمئن هستید؟ این عملیات فقط همین پروفایل شخصی را حذف می‌کند و به پیشرفت آموزشی شما آسیبی نمی‌زند.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteUserProfile(target.profileId)
                        deletingProfile = null
                    },
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("confirm_delete_profile_button"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFFB3261E),
                        contentColor = Color.White
                    )
                ) {
                    Text("حذف پروفایل")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { deletingProfile = null },
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("cancel_delete_profile_button")
                ) {
                    Text("انصراف", color = SanturColors.StudioTextPrimary)
                }
            }
        )
    }

    mappingTargetProfile?.let { target ->
        DraftMappingEntryDialog(
            profile = target,
            onDismiss = { mappingTargetProfile = null },
            onSave = { groupId, labelFa, freqHz ->
                onAddDraftMappingEntry(target.profileId, groupId, labelFa, freqHz)
                mappingTargetProfile = null
            }
        )
    }

    reviewingProfile?.let { target ->
        ExpertValidationReviewDialog(
            profile = target,
            onDismiss = { reviewingProfile = null },
            onApprove = { scope, expertName, expertRole, sourceTitle, sourceReference, notesFa, sectionId ->
                onApproveExpertValidation(
                    target.profileId, scope, expertName, expertRole, sourceTitle,
                    sourceReference, notesFa, sectionId
                )
                reviewingProfile = null
            },
            onReject = { scope, expertName, reasonFa, sectionId ->
                onRejectExpertValidation(target.profileId, scope, expertName, reasonFa, sectionId)
                reviewingProfile = null
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ActiveProfileSummaryCard(
    profile: SanturInstrumentProfile,
    report: ProfileValidationReport
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("active_instrument_profile_card"),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = SanturColors.StudioSurfaceElevated),
        border = BorderStroke(1.5.dp, SanturColors.StudioBrightTeal.copy(alpha = 0.65f))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "پروفایل ساز فعال فعلی",
                style = MaterialTheme.typography.labelMedium,
                color = SanturColors.StudioBrightTeal
            )
            Text(
                text = profile.nameFa,
                style = MaterialTheme.typography.titleMedium,
                color = SanturColors.StudioTextPrimary,
                fontWeight = FontWeight.Bold
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                CategoryBadgeChip(profile.category)
                ValidationStatusChip(profile.overallValidationStatus)
                StatusChip(
                    text = "نسخه ${PersianDigits.format(profile.version)}",
                    containerColor = SanturColors.StudioSurfaceDark,
                    contentColor = SanturColors.StudioTextPrimary
                )
                StatusChip(
                    text = "${PersianDigits.format(profile.structuralSpec.kharakCount)} خرک",
                    containerColor = SanturColors.StudioDeepBlue.copy(alpha = 0.55f),
                    contentColor = SanturColors.StudioTextPrimary
                )
            }
            if (!report.isMusicalMappingUsable) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = SanturColors.StudioWarningSurface,
                    border = BorderStroke(1.dp, SanturColors.StudioAmberWarning.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WarningAmber,
                            contentDescription = "هشدار وضعیت نگاشت",
                            tint = SanturColors.StudioAmberWarning,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "نگاشت موسیقایی نامعتبر • اطلاعات موسیقایی تأیید نشده",
                            style = MaterialTheme.typography.labelSmall,
                            color = SanturColors.StudioAmberWarning
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InstrumentProfileRowCard(
    profile: SanturInstrumentProfile,
    report: ProfileValidationReport,
    isActive: Boolean,
    isInspected: Boolean,
    onSelect: () -> Unit,
    onInspect: () -> Unit,
    onEdit: () -> Unit,
    onDeleteRequest: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("instrument_profile_card_${profile.profileId}"),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isActive) {
                SanturColors.StudioSurfaceElevated
            } else {
                SanturColors.StudioSurfaceDark
            }
        ),
        border = BorderStroke(
            width = if (isActive) 1.5.dp else 1.dp,
            color = if (isActive) SanturColors.StudioBrightTeal else SanturColors.StudioBorderSubtle
        )
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = profile.nameFa,
                        style = MaterialTheme.typography.titleSmall,
                        color = SanturColors.StudioTextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "سازنده: ${profile.creatorNameFa} • ${PersianDigits.format(profile.structuralSpec.kharakCount)} خرک • نسخه ${PersianDigits.format(profile.version)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = SanturColors.StudioTextMuted
                    )
                }
                if (isActive) {
                    StatusChip(
                        text = "فعال",
                        containerColor = SanturColors.StudioDeepTeal,
                        contentColor = SanturColors.StudioTextPrimary,
                        icon = Icons.Rounded.CheckCircle
                    )
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                CategoryBadgeChip(profile.category)
                ValidationStatusChip(profile.overallValidationStatus)
                if (profile.isSystemProfile) {
                    StatusChip(
                        text = "پروفایل سیستمی (غیرقابل حذف)",
                        containerColor = SanturColors.StudioSurfaceElevated,
                        contentColor = SanturColors.StudioTextMuted,
                        icon = Icons.Rounded.Lock
                    )
                }
            }

            Text(
                text = report.mappingStatusLabelFa,
                style = MaterialTheme.typography.labelSmall,
                color = if (report.isMusicalMappingUsable) {
                    SanturColors.StudioBrightTeal
                } else {
                    SanturColors.StudioAmberWarning
                }
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onSelect,
                    enabled = !isActive,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("instrument_profile_select_${profile.profileId}"),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SanturColors.StudioDeepTeal,
                        contentColor = SanturColors.StudioTextPrimary,
                        disabledContainerColor = SanturColors.StudioBorderSubtle,
                        disabledContentColor = SanturColors.StudioTextMuted
                    )
                ) {
                    Text(if (isActive) "انتخاب‌شده" else "انتخاب")
                }

                OutlinedButton(
                    onClick = onInspect,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("instrument_profile_inspect_${profile.profileId}"),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(
                        1.dp,
                        if (isInspected) SanturColors.StudioBrightTeal else SanturColors.StudioBorderSubtle
                    )
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Info,
                        contentDescription = "مشاهده جزئیات ${profile.nameFa}",
                        tint = SanturColors.StudioTextPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("جزئیات", color = SanturColors.StudioTextPrimary)
                }

                if (!profile.isSystemProfile) {
                    IconButton(
                        onClick = onEdit,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("instrument_profile_edit_${profile.profileId}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = "ویرایش ${profile.nameFa}",
                            tint = SanturColors.StudioAccentBlue
                        )
                    }
                    IconButton(
                        onClick = onDeleteRequest,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("instrument_profile_delete_${profile.profileId}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "حذف ${profile.nameFa}",
                            tint = Color(0xFFFF8A80)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfileDetailsHeaderCard(
    profile: SanturInstrumentProfile,
    report: ProfileValidationReport
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("instrument_profile_details_card"),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = SanturColors.StudioSurfaceDark),
        border = BorderStroke(1.dp, SanturColors.StudioBorderSubtle)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "جزئیات پروفایل انتخابی: ${profile.nameFa}",
                style = MaterialTheme.typography.titleMedium,
                color = SanturColors.StudioTextPrimary,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "شناسه پایدار: ${profile.profileId} • نسخه: ${PersianDigits.format(profile.version)} • نوع: ${profile.category.labelFa}",
                style = MaterialTheme.typography.bodySmall,
                color = SanturColors.StudioTextMuted
            )
            Text(
                text = "وضعیت اعتبارسنجی کلی: ${profile.overallValidationStatus.labelFa}",
                style = MaterialTheme.typography.bodySmall,
                color = SanturColors.StudioBrightTeal
            )
            Text(
                text = "وضعیت نگاشت موسیقایی: ${report.mappingStatusLabelFa}",
                style = MaterialTheme.typography.bodySmall,
                color = if (report.isMusicalMappingUsable) SanturColors.StudioBrightTeal else SanturColors.StudioAmberWarning
            )
        }
    }
}

@Composable
private fun ProfileStructuralAndProvenanceCard(
    profile: SanturInstrumentProfile,
    report: ProfileValidationReport
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("instrument_profile_structural_card"),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = SanturColors.StudioSurfaceDark),
        border = BorderStroke(1.dp, SanturColors.StudioBorderSubtle)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "داده‌های ساختاری ساز (مستقل از نگاشت نت)",
                style = MaterialTheme.typography.titleSmall,
                color = SanturColors.StudioTextPrimary,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "تعداد خرک: ${PersianDigits.format(profile.structuralSpec.kharakCount)} • گروه‌های سیمی: ${PersianDigits.format(profile.structuralSpec.stringGroups.size)} • سیم در هر گروه: ${PersianDigits.format(profile.structuralSpec.defaultStringsPerGroup)} • کل سیم‌های تخمینی: ${PersianDigits.format(profile.structuralSpec.estimatedTotalStrings)}",
                style = MaterialTheme.typography.bodySmall,
                color = SanturColors.StudioTextMuted
            )
            Text(
                text = "اعتبارسنجی ساختاری: ${profile.structuralValidationStatus.labelFa} (${if (report.isStructuralValidated) "تأییدشده" else "تأییدنشده"})",
                style = MaterialTheme.typography.bodySmall,
                color = SanturColors.StudioTextPrimary
            )
            if (profile.structuralSpec.structuralSettings.additionalNotesFa.isNotBlank()) {
                Text(
                    text = "توضیحات ساختاری: ${profile.structuralSpec.structuralSettings.additionalNotesFa}",
                    style = MaterialTheme.typography.bodySmall,
                    color = SanturColors.StudioTextMuted
                )
            }

            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "منبع و شناسنامه اعتبارسنجی تخصصی",
                style = MaterialTheme.typography.titleSmall,
                color = SanturColors.StudioTextPrimary,
                fontWeight = FontWeight.Bold
            )
            val provenance = profile.overallProvenance ?: profile.structuralProvenance
            if (provenance != null) {
                Text(
                    text = "متخصص: ${provenance.expertName} (${provenance.expertRoleFa}) • منبع: ${provenance.sourceTitleFa} (${provenance.sourceReference}) • نسخه تأییدشده: ${PersianDigits.format(provenance.validatedProfileVersion)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = SanturColors.StudioBrightTeal
                )
            } else {
                Text(
                    text = "منبع و تأییدیه تخصصی برای این نسخه ثبت نشده است.",
                    style = MaterialTheme.typography.bodySmall,
                    color = SanturColors.StudioAmberWarning
                )
            }
        }
    }
}

@Composable
private fun ProfileMappingStatusCard(
    profile: SanturInstrumentProfile,
    report: ProfileValidationReport,
    onAddDraftMapping: () -> Unit,
    onSubmitForValidation: () -> Unit,
    onOpenExpertReview: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("instrument_profile_mapping_card"),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = SanturColors.StudioSurfaceDark),
        border = BorderStroke(1.dp, SanturColors.StudioBorderSubtle)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.MusicNote,
                    contentDescription = null,
                    tint = SanturColors.StudioBrightTeal,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "وضعیت نگاشت موسیقایی (اختیاری)",
                    style = MaterialTheme.typography.titleSmall,
                    color = SanturColors.StudioTextPrimary,
                    fontWeight = FontWeight.Bold
                )
            }

            val mapping = profile.musicalMapping
            if (mapping == null || mapping.sections.isEmpty()) {
                Text(
                    text = "نگاشت موسیقایی نامعتبر — هیچ نگاشت موسیقایی ثبت نشده است و اطلاعات موسیقایی تأیید نشده باقی می‌ماند.",
                    style = MaterialTheme.typography.bodySmall,
                    color = SanturColors.StudioAmberWarning
                )
            } else {
                Text(
                    text = "سامانه کوک: ${mapping.tuningSystemLabelFa} • ورودی‌های تأییدشده: ${PersianDigits.format(report.validatedEntryIds.size)} از ${PersianDigits.format(report.totalMappingEntries)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = SanturColors.StudioTextMuted
                )
                mapping.sections.forEach { section ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = SanturColors.StudioSurfaceElevated,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "${section.titleFa} — ${section.validationStatus.labelFa}",
                                style = MaterialTheme.typography.labelMedium,
                                color = SanturColors.StudioTextPrimary,
                                fontWeight = FontWeight.SemiBold
                            )
                            section.entries.take(5).forEach { entry ->
                                val isValidEntry = entry.entryId in report.validatedEntryIds
                                val freqText = entry.expectedFrequencyHz?.let { "%.1f Hz".format(it) } ?: "بدون فرکانس"
                                Text(
                                    text = "• ${entry.groupId}: ${entry.musicalLabelFa ?: "بدون برچسب"} ($freqText) — ${if (isValidEntry) "تأییدشده توسط متخصص" else "تأییدنشده"}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isValidEntry) SanturColors.StudioBrightTeal else SanturColors.StudioAmberWarning
                                )
                            }
                        }
                    }
                }
            }

            if (!profile.isSystemProfile && profile.category != InstrumentProfileCategory.DEMONSTRATION) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onAddDraftMapping,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("add_draft_mapping_button"),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, SanturColors.StudioBrightTeal)
                    ) {
                        Text("ثبت پیش‌نویس نگاشت", color = SanturColors.StudioTextPrimary)
                    }

                    if (profile.overallValidationStatus == ExpertValidationStatus.DRAFT) {
                        Button(
                            onClick = onSubmitForValidation,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("submit_expert_validation_button"),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = SanturColors.StudioDeepBlue,
                                contentColor = SanturColors.StudioTextPrimary
                            )
                        ) {
                            Text("ارسال برای بررسی")
                        }
                    }
                }
            }

            val hasPendingReview =
                profile.overallValidationStatus == ExpertValidationStatus.PENDING_EXPERT_VALIDATION ||
                    profile.structuralValidationStatus == ExpertValidationStatus.PENDING_EXPERT_VALIDATION ||
                    profile.musicalMapping?.sections?.any {
                        it.validationStatus == ExpertValidationStatus.PENDING_EXPERT_VALIDATION
                    } == true
            if (!profile.isSystemProfile && hasPendingReview) {
                OutlinedButton(
                    onClick = onOpenExpertReview,
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                        .testTag("open_expert_review_button"),
                    border = BorderStroke(1.dp, SanturColors.StudioBrightTeal)
                ) {
                    Text("ثبت نتیجه بررسی متخصص", color = SanturColors.StudioTextPrimary)
                }
            }
        }
    }
}

@Composable
private fun ProfileAuditHistoryCard(profile: SanturInstrumentProfile) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("instrument_profile_audit_card"),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = SanturColors.StudioSurfaceDark),
        border = BorderStroke(1.dp, SanturColors.StudioBorderSubtle)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "سابقه اعتبارسنجی و تغییرات (${PersianDigits.format(profile.validationHistory.size)})",
                style = MaterialTheme.typography.titleSmall,
                color = SanturColors.StudioTextPrimary,
                fontWeight = FontWeight.Bold
            )
            if (profile.validationHistory.isEmpty()) {
                Text(
                    text = "سابقه‌ای ثبت نشده است.",
                    style = MaterialTheme.typography.bodySmall,
                    color = SanturColors.StudioTextMuted
                )
            } else {
                profile.validationHistory.takeLast(6).reversed().forEach { record ->
                    Text(
                        text = "• نسخه ${PersianDigits.format(record.profileVersion)} | ${record.newStatus.labelFa} (${record.scope.labelFa}): ${record.reasonFa}",
                        style = MaterialTheme.typography.labelSmall,
                        color = SanturColors.StudioTextMuted
                    )
                }
            }
        }
    }
}

@Composable
private fun CategoryBadgeChip(category: InstrumentProfileCategory) {
    val (bg, fg) = when (category) {
        InstrumentProfileCategory.GENERIC -> SanturColors.StudioDeepBlue to SanturColors.StudioTextPrimary
        InstrumentProfileCategory.USER_CUSTOM -> SanturColors.StudioDeepTeal to SanturColors.StudioTextPrimary
        InstrumentProfileCategory.EXPERT_VALIDATED -> Color(0xFF145C39) to Color(0xFFDCF3E7)
        InstrumentProfileCategory.DEMONSTRATION -> SanturColors.StudioWarningSurface to SanturColors.StudioAmberWarning
    }
    StatusChip(
        text = category.labelFa,
        containerColor = bg,
        contentColor = fg
    )
}

@Composable
private fun ValidationStatusChip(status: ExpertValidationStatus) {
    val (bg, fg) = when (status) {
        ExpertValidationStatus.DRAFT -> SanturColors.StudioWarningSurface to SanturColors.StudioAmberWarning
        ExpertValidationStatus.PENDING_EXPERT_VALIDATION -> Color(0xFF282046) to Color(0xFFD5C7FF)
        ExpertValidationStatus.VALIDATED -> Color(0xFF145C39) to Color(0xFFDCF3E7)
        ExpertValidationStatus.REJECTED -> Color(0xFF4A1816) to Color(0xFFFFB4AB)
        ExpertValidationStatus.SUPERSEDED -> Color(0xFF2C343A) to SanturColors.StudioTextMuted
    }
    StatusChip(
        text = status.labelFa,
        containerColor = bg,
        contentColor = fg,
        icon = if (status == ExpertValidationStatus.VALIDATED) Icons.Rounded.VerifiedUser else null
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CreateOrEditInstrumentProfileDialog(
    titleFa: String,
    initialNameFa: String,
    initialCreatorFa: String,
    initialKharakCount: Int,
    initialStringsPerGroup: Int,
    initialNotesFa: String,
    isEditMode: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (String, String, Int, Int, String) -> Unit
) {
    var name by remember { mutableStateOf(initialNameFa) }
    var creator by remember { mutableStateOf(initialCreatorFa) }
    var kharakCount by remember { mutableIntStateOf(initialKharakCount) }
    var stringsPerGroup by remember { mutableIntStateOf(initialStringsPerGroup) }
    var notes by remember { mutableStateOf(initialNotesFa) }
    var errorText by remember { mutableStateOf<String?>(null) }

    val textFieldColors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = SanturColors.StudioTextPrimary,
        unfocusedTextColor = SanturColors.StudioTextPrimary,
        focusedBorderColor = SanturColors.StudioBrightTeal,
        unfocusedBorderColor = SanturColors.StudioBorderSubtle,
        focusedLabelColor = SanturColors.StudioBrightTeal,
        unfocusedLabelColor = SanturColors.StudioTextMuted
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag(if (isEditMode) "edit_profile_dialog" else "create_profile_dialog"),
        containerColor = SanturColors.StudioSurfaceElevated,
        titleContentColor = SanturColors.StudioTextPrimary,
        textContentColor = SanturColors.StudioTextPrimary,
        title = {
            Text(
                text = titleFa,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier.imePadding().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (isEditMode) {
                    Text(
                        text = "توجه: ویرایش پروفایل نسخه جدید می‌سازد و هر تأییدیه قبلی را باطل می‌کند.",
                        style = MaterialTheme.typography.labelSmall,
                        color = SanturColors.StudioAmberWarning
                    )
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        errorText = null
                    },
                    label = { Text("نام پروفایل ساز") },
                    singleLine = true,
                    colors = textFieldColors,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag(if (isEditMode) "edit_profile_name_input" else "profile_name_input")
                )
                OutlinedTextField(
                    value = creator,
                    onValueChange = {
                        creator = it
                        errorText = null
                    },
                    label = { Text("نام سازنده") },
                    singleLine = true,
                    colors = textFieldColors,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag(if (isEditMode) "edit_profile_creator_input" else "profile_creator_input")
                )
                Text(
                    text = "تعداد خرک در هر سمت:",
                    style = MaterialTheme.typography.labelMedium,
                    color = SanturColors.StudioTextMuted
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(9, 10, 11, 12).forEach { count ->
                        FilterChip(
                            selected = kharakCount == count,
                            onClick = { kharakCount = count },
                            label = { Text("${PersianDigits.format(count)} خرک") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = SanturColors.StudioDeepTeal,
                                selectedLabelColor = SanturColors.StudioTextPrimary,
                                labelColor = SanturColors.StudioTextMuted
                            ),
                            modifier = Modifier.testTag("kharak_option_$count")
                        )
                    }
                }
                Text(
                    text = "تعداد سیم در هر گروه:",
                    style = MaterialTheme.typography.labelMedium,
                    color = SanturColors.StudioTextMuted
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(3, 4).forEach { count ->
                        FilterChip(
                            selected = stringsPerGroup == count,
                            onClick = { stringsPerGroup = count },
                            label = { Text("${PersianDigits.format(count)} سیم") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = SanturColors.StudioDeepTeal,
                                selectedLabelColor = SanturColors.StudioTextPrimary,
                                labelColor = SanturColors.StudioTextMuted
                            )
                        )
                    }
                }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("یادداشت ساختاری (اختیاری)") },
                    singleLine = true,
                    colors = textFieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
                errorText?.let { err ->
                    Text(
                        text = err,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFFFF8A80)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isBlank()) {
                        errorText = "لطفاً نام پروفایل ساز را وارد کنید."
                    } else if (creator.isBlank()) {
                        errorText = "لطفاً نام سازنده را وارد کنید."
                    } else {
                        onConfirm(name.trim(), creator.trim(), kharakCount, stringsPerGroup, notes.trim())
                    }
                },
                modifier = Modifier
                    .height(48.dp)
                    .testTag(if (isEditMode) "save_edit_profile_button" else "save_custom_profile_button"),
                colors = ButtonDefaults.buttonColors(
                    containerColor = SanturColors.StudioDeepTeal,
                    contentColor = SanturColors.StudioTextPrimary
                )
            ) {
                Text(if (isEditMode) "ذخیره نسخه جدید" else "ساخت پروفایل")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.height(48.dp)
            ) {
                Text("انصراف", color = SanturColors.StudioTextMuted)
            }
        }
    )
}

@Composable
private fun DraftMappingEntryDialog(
    profile: SanturInstrumentProfile,
    onDismiss: () -> Unit,
    onSave: (groupId: String, labelFa: String, freqHz: Double?) -> Unit
) {
    val firstGroupId = profile.structuralSpec.stringGroups.firstOrNull()?.groupId ?: "R1"
    var selectedGroupId by remember { mutableStateOf(firstGroupId) }
    var labelFa by remember { mutableStateOf("") }
    var frequencyText by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }

    val textFieldColors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = SanturColors.StudioTextPrimary,
        unfocusedTextColor = SanturColors.StudioTextPrimary,
        focusedBorderColor = SanturColors.StudioBrightTeal,
        unfocusedBorderColor = SanturColors.StudioBorderSubtle,
        focusedLabelColor = SanturColors.StudioBrightTeal,
        unfocusedLabelColor = SanturColors.StudioTextMuted
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("draft_mapping_dialog"),
        containerColor = SanturColors.StudioSurfaceElevated,
        titleContentColor = SanturColors.StudioTextPrimary,
        textContentColor = SanturColors.StudioTextPrimary,
        title = {
            Text(
                text = "ثبت پیش‌نویس نگاشت (تأییدنشده)",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier.imePadding().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "این ورودی صرفاً به‌عنوان پیش‌نویس (تأییدنشده) ذخیره می‌شود و تا پیش از تأیید متخصص در تشخیص نت استفاده نخواهد شد.",
                    style = MaterialTheme.typography.labelSmall,
                    color = SanturColors.StudioAmberWarning
                )
                OutlinedTextField(
                    value = selectedGroupId,
                    onValueChange = { selectedGroupId = it.trim().uppercase() },
                    label = { Text("شناسه گروه سیمی (مثلاً R1 یا L1)") },
                    singleLine = true,
                    colors = textFieldColors,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("draft_mapping_group_input")
                )
                OutlinedTextField(
                    value = labelFa,
                    onValueChange = { labelFa = it },
                    label = { Text("برچسب پیشنهادی (اختیاری)") },
                    singleLine = true,
                    colors = textFieldColors,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("draft_mapping_label_input")
                )
                OutlinedTextField(
                    value = frequencyText,
                    onValueChange = {
                        frequencyText = it
                        errorText = null
                    },
                    label = { Text("فرکانس پیشنهادی بر حسب Hz (اختیاری)") },
                    singleLine = true,
                    colors = textFieldColors,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("draft_mapping_freq_input")
                )
                errorText?.let {
                    Text(text = it, style = MaterialTheme.typography.labelSmall, color = Color(0xFFFF8A80))
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val parsedFreq = if (frequencyText.isBlank()) {
                        null
                    } else {
                        frequencyText.trim().toDoubleOrNull()?.takeIf { it.isFinite() && it > 0.0 && it <= 20_000.0 }
                    }
                    if (frequencyText.isNotBlank() && parsedFreq == null) {
                        errorText = "فرکانس واردشده نامعتبر است."
                    } else if (selectedGroupId.isBlank()) {
                        errorText = "شناسه گروه سیمی را وارد کنید."
                    } else {
                        onSave(selectedGroupId, labelFa.trim(), parsedFreq)
                    }
                },
                modifier = Modifier
                    .height(48.dp)
                    .testTag("save_draft_mapping_button"),
                colors = ButtonDefaults.buttonColors(
                    containerColor = SanturColors.StudioDeepTeal,
                    contentColor = SanturColors.StudioTextPrimary
                )
            ) {
                Text("ثبت پیش‌نویس")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.height(48.dp)) {
                Text("انصراف", color = SanturColors.StudioTextMuted)
            }
        }
    )
}
