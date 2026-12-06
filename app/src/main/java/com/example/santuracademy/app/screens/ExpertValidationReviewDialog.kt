package com.example.santuracademy.app.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.santuracademy.designsystem.SanturColors
import com.example.santuracademy.instrument.profile.ExpertValidationStatus
import com.example.santuracademy.instrument.profile.SanturInstrumentProfile
import com.example.santuracademy.instrument.profile.ValidationScope

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExpertValidationReviewDialog(
    profile: SanturInstrumentProfile,
    onDismiss: () -> Unit,
    onApprove: (
        scope: ValidationScope,
        expertName: String,
        expertRole: String,
        sourceTitle: String,
        sourceReference: String,
        notesFa: String,
        targetSectionId: String?
    ) -> Unit,
    onReject: (
        scope: ValidationScope,
        expertName: String,
        reasonFa: String,
        targetSectionId: String?
    ) -> Unit
) {
    var selectedScope by remember(profile.profileId, profile.version) {
        mutableStateOf(ValidationScope.STRUCTURAL_SPEC)
    }
    var selectedSectionId by remember(profile.profileId, profile.version) {
        mutableStateOf(profile.musicalMapping?.sections?.firstOrNull()?.sectionId.orEmpty())
    }
    var expertName by remember(profile.profileId, profile.version) { mutableStateOf("") }
    var expertRole by remember(profile.profileId, profile.version) { mutableStateOf("") }
    var sourceTitle by remember(profile.profileId, profile.version) { mutableStateOf("") }
    var sourceReference by remember(profile.profileId, profile.version) { mutableStateOf("") }
    var notesFa by remember(profile.profileId, profile.version) { mutableStateOf("") }
    var rejectionReason by remember(profile.profileId, profile.version) { mutableStateOf("") }
    var errorText by remember(profile.profileId, profile.version) { mutableStateOf<String?>(null) }

    val sections = profile.musicalMapping?.sections.orEmpty()
    val mappingScopes = if (sections.isEmpty()) {
        emptyList()
    } else {
        listOf(ValidationScope.MUSICAL_MAPPING_PARTIAL, ValidationScope.MUSICAL_MAPPING_FULL)
    }
    val availableScopes = listOf(
        ValidationScope.STRUCTURAL_SPEC,
        ValidationScope.STRING_GROUP_SPEC,
        ValidationScope.INDIVIDUAL_STRING_SPEC
    ) + mappingScopes
    val isPartialMapping = selectedScope == ValidationScope.MUSICAL_MAPPING_PARTIAL
    val targetSectionId = selectedSectionId.takeIf { isPartialMapping }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("expert_validation_review_dialog"),
        containerColor = SanturColors.StudioSurfaceElevated,
        titleContentColor = SanturColors.StudioTextPrimary,
        textContentColor = SanturColors.StudioTextMuted,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "ثبت نتیجه بررسی متخصص",
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${profile.nameFa} • نسخه ${profile.version}",
                    color = SanturColors.StudioTextMuted
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 560.dp)
                    .verticalScroll(rememberScrollState())
                    .imePadding(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "این فرم فقط برای ثبت نتیجه بررسی مستند است. برنامه هویت یا صلاحیت متخصص را مستقلاً احراز نمی‌کند؛ اطلاعات واردشده باید با مدرک واقعی تطبیق داده شوند.",
                    color = SanturColors.StudioAmberWarning
                )
                Text("دامنه بررسی", fontWeight = FontWeight.SemiBold, color = SanturColors.StudioTextPrimary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    availableScopes.forEach { scope ->
                        FilterChip(
                            selected = selectedScope == scope,
                            onClick = {
                                selectedScope = scope
                                errorText = null
                            },
                            label = { Text(scope.labelFa) },
                            modifier = Modifier.testTag("expert_scope_${scope.name.lowercase()}")
                        )
                    }
                }
                if (isPartialMapping) {
                    Text("بخش مورد بررسی", fontWeight = FontWeight.SemiBold, color = SanturColors.StudioTextPrimary)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        sections.forEach { section ->
                            FilterChip(
                                selected = selectedSectionId == section.sectionId,
                                onClick = {
                                    selectedSectionId = section.sectionId
                                    errorText = null
                                },
                                label = { Text(section.titleFa) },
                                modifier = Modifier.testTag("expert_section_${section.sectionId}")
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = expertName,
                    onValueChange = { expertName = it; errorText = null },
                    label = { Text("نام متخصص") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("expert_name_input")
                )
                OutlinedTextField(
                    value = expertRole,
                    onValueChange = { expertRole = it; errorText = null },
                    label = { Text("سمت یا صلاحیت تخصصی") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("expert_role_input")
                )
                OutlinedTextField(
                    value = sourceTitle,
                    onValueChange = { sourceTitle = it; errorText = null },
                    label = { Text("عنوان مدرک یا جلسه بررسی") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("expert_source_title_input")
                )
                OutlinedTextField(
                    value = sourceReference,
                    onValueChange = { sourceReference = it; errorText = null },
                    label = { Text("ارجاع مدرک / شناسه سند") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("expert_source_reference_input")
                )
                OutlinedTextField(
                    value = notesFa,
                    onValueChange = { notesFa = it },
                    label = { Text("محدودیت‌ها و توضیحات تأیید (اختیاری)") },
                    modifier = Modifier.fillMaxWidth().testTag("expert_validation_notes_input")
                )
                OutlinedTextField(
                    value = rejectionReason,
                    onValueChange = { rejectionReason = it; errorText = null },
                    label = { Text("علت رد (برای ثبت رد الزامی)") },
                    modifier = Modifier.fillMaxWidth().testTag("expert_rejection_reason_input")
                )
                errorText?.let {
                    Text(it, color = Color(0xFFFF8A80), modifier = Modifier.testTag("expert_validation_error"))
                }
                Text(
                    text = "زمان ثبت به‌صورت خودکار ثبت می‌شود. تأیید ساختار ساز، تأیید نگاشت نت و فرکانس را به‌دنبال ندارد.",
                    color = SanturColors.StudioTextMuted
                )
            }
        },
        confirmButton = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Button(
                    onClick = {
                        when {
                            expertName.isBlank() || expertRole.isBlank() ||
                                sourceTitle.isBlank() || sourceReference.isBlank() ->
                                errorText = "برای تأیید، نام و صلاحیت متخصص و منبع مستند الزامی است."
                            isPartialMapping && selectedSectionId.isBlank() ->
                                errorText = "برای تأیید جزئی، یک بخش مشخص انتخاب کنید."
                            else -> onApprove(
                                selectedScope,
                                expertName.trim(),
                                expertRole.trim(),
                                sourceTitle.trim(),
                                sourceReference.trim(),
                                notesFa.trim(),
                                targetSectionId
                            )
                        }
                    },
                    modifier = Modifier.testTag("record_expert_approval_button"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SanturColors.StudioDeepTeal,
                        contentColor = SanturColors.StudioTextPrimary
                    )
                ) {
                    Text("ثبت تأیید این دامنه")
                }
                Button(
                    onClick = {
                        when {
                            expertName.isBlank() -> errorText = "نام متخصص برای ثبت رد الزامی است."
                            rejectionReason.isBlank() -> errorText = "علت رد را وارد کنید."
                            isPartialMapping && selectedSectionId.isBlank() ->
                                errorText = "برای رد جزئی، یک بخش مشخص انتخاب کنید."
                            else -> onReject(
                                selectedScope,
                                expertName.trim(),
                                rejectionReason.trim(),
                                targetSectionId
                            )
                        }
                    },
                    modifier = Modifier.testTag("record_expert_rejection_button"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF7A2925),
                        contentColor = Color.White
                    )
                ) {
                    Text("ثبت رد این دامنه")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.testTag("cancel_expert_review_button")) {
                Text("انصراف", color = SanturColors.StudioTextPrimary)
            }
        }
    )
}
