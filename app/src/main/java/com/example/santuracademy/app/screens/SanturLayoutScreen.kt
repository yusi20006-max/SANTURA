package com.example.santuracademy.app.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.santuracademy.designsystem.PendingExpertValidationChip
import com.example.santuracademy.designsystem.PersianDigits
import com.example.santuracademy.designsystem.SanturColors
import com.example.santuracademy.designsystem.SectionHeader
import com.example.santuracademy.designsystem.StatusChip
import com.example.santuracademy.instrument.profile.InstrumentProfile
import com.example.santuracademy.instrument.profile.InstrumentSide
import com.example.santuracademy.instrument.profile.StringGroupDefinition

/**
 * Screen 8: Santur Instrument Layout (چیدمان ساز سنتور)
 * Rendered 100% dynamically from the active InstrumentProfile JSON.
 * Supports 9-Kharak, 11-Kharak, 12-Kharak, or any future profile without code changes.
 */
@Composable
fun SanturInstrumentLayoutScreen(
    activeInstrument: InstrumentProfile?,
    onOpenTuningFoundation: () -> Unit = {},
    onOpenInstrumentProfiles: () -> Unit = {}
) {
    var selectedSideFilter by remember { mutableStateOf<InstrumentSide?>(null) }
    var selectedGroupId by remember(activeInstrument?.profileId) {
        mutableStateOf(activeInstrument?.stringGroups?.firstOrNull()?.groupId)
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        if (activeInstrument == null) {
            Text(
                text = "در حال بارگذاری پروفایل ساز...",
                modifier = Modifier.padding(24.dp),
                style = MaterialTheme.typography.bodyLarge
            )
        } else {
            val filteredGroups = remember(activeInstrument, selectedSideFilter) {
                activeInstrument.stringGroups.filter {
                    selectedSideFilter == null || it.side == selectedSideFilter
                }
            }
            val selectedGroup = activeInstrument.stringGroups.firstOrNull { it.groupId == selectedGroupId }
                ?: filteredGroups.firstOrNull()

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 640.dp)
                    .testTag("santur_layout_screen"),
                contentPadding = PaddingValues(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item {
                    SectionHeader(
                        title = activeInstrument.identity.persianName,
                        subtitle = "رندر کاملاً داده‌محور از پروفایل ${activeInstrument.profileId} (نسخه ${activeInstrument.profileVersion})"
                    )
                }

                item {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StatusChip(
                            text = "${PersianDigits.format(activeInstrument.model.kharakCount)} خرک",
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        StatusChip(
                            text = "${PersianDigits.format(activeInstrument.stringGroups.size)} گروه سیمی",
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        StatusChip(
                            text = "${PersianDigits.format(activeInstrument.model.stringsPerGroup)} سیم در هر خرک",
                            containerColor = SanturColors.SoftGoldTint,
                            contentColor = Color(0xFF4A3104)
                        )
                    }
                }

                item {
                    PendingExpertValidationChip()
                }

                item {
                    OutlinedButton(
                        onClick = onOpenInstrumentProfiles,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("santur_layout_open_instrument_profiles"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.VerifiedUser,
                            contentDescription = null
                        )
                        Spacer(modifier = Modifier.padding(horizontal = 4.dp))
                        Text("مدیریت پروفایل‌های ساز و اعتبارسنجی")
                    }
                }

                item {
                    Button(
                        onClick = onOpenTuningFoundation,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("santur_layout_open_tuning_foundation"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = null
                        )
                        Spacer(modifier = Modifier.padding(horizontal = 4.dp))
                        Text("ورود به پایه کوک‌سنجی و پروفایل هدف ساز")
                    }
                }

                // Dynamic Data-Driven Santur Trapezoid Canvas
                item {
                    Card(
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "نمای شماتیک داده‌محور سنتور (${PersianDigits.format(activeInstrument.model.kharakCount)} خرک)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            SanturProfileCanvas(
                                groups = activeInstrument.stringGroups,
                                selectedGroupId = selectedGroup?.groupId,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(250.dp)
                                    .testTag("santur_layout_canvas")
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "● خرک‌های سمت راست (سیم زرد)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SanturColors.BurnishedGold
                                )
                                Text(
                                    text = "● خرک‌های سمت چپ (سفید و پشت‌خرک)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SanturColors.DeepTurquoise
                                )
                            }
                        }
                    }
                }

                // Side filter chips + interactive string group selector
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = selectedSideFilter == null,
                            onClick = { selectedSideFilter = null },
                            label = { Text("همه (${PersianDigits.format(activeInstrument.stringGroups.size)})") }
                        )
                        FilterChip(
                            selected = selectedSideFilter == InstrumentSide.RIGHT_ZARD,
                            onClick = { selectedSideFilter = InstrumentSide.RIGHT_ZARD },
                            label = { Text("سمت راست (زرد)") }
                        )
                        FilterChip(
                            selected = selectedSideFilter == InstrumentSide.LEFT_SEFID,
                            onClick = { selectedSideFilter = InstrumentSide.LEFT_SEFID },
                            label = { Text("سمت چپ (سفید)") }
                        )
                    }
                }

                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(filteredGroups, key = { it.groupId }) { group ->
                            val isSelected = group.groupId == selectedGroup?.groupId
                            Surface(
                                modifier = Modifier
                                    .widthIn(min = 48.dp)
                                    .heightIn(min = 48.dp)
                                    .minimumInteractiveComponentSize()
                                    .testTag("kharak_chip_${group.groupId}")
                                    .clickable { selectedGroupId = group.groupId },
                                shape = RoundedCornerShape(12.dp),
                                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                                border = BorderStroke(
                                    1.dp,
                                    if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                                )
                            ) {
                                Text(
                                    text = "${group.groupId} • خرک ${PersianDigits.format(group.kharakIndex)}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                )
                            }
                        }
                    }
                }

                // Selected String Group Inspector
                if (selectedGroup != null) {
                    item {
                        StringGroupInspectorCard(
                            group = selectedGroup,
                            profile = activeInstrument
                        )
                    }
                }

                // Register, Tuning & Calibration Metadata Panel
                item {
                    Card(
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f))
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "بازه نواختن، پیکربندی کوک و کالیبراسیون",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "توزیع خرک‌ها: ${activeInstrument.model.bridgeArrangementFa}",
                                style = MaterialTheme.typography.bodySmall
                            )
                            Text(
                                text = "وضعیت کوک: ${activeInstrument.tuningConfiguration.tuningModeLabelFa}",
                                style = MaterialTheme.typography.bodySmall,
                                color = SanturColors.PendingValidationText
                            )
                            Text(
                                text = activeInstrument.tuningConfiguration.notesFa,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "پروفایل‌های کوک جایگزین آماده در اسکیما: ${PersianDigits.format(activeInstrument.alternativeTuningProfiles.size)} قالب",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "فاصله پیشنهادی میکروفون (کالیبراسیون فاز ۲): ${PersianDigits.format(activeInstrument.calibrationMetadata.recommendedMicDistanceCm)} سانتی‌متر",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StringGroupInspectorCard(
    group: StringGroupDefinition,
    profile: InstrumentProfile
) {
    Card(
        modifier = Modifier.testTag("string_group_inspector_card"),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = group.labelFa,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                StatusChip(
                    text = group.groupId,
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
            Text(
                text = "شماره خرک: ${PersianDigits.format(group.kharakIndex)} • تعداد سیم در گروه: ${PersianDigits.format(group.stringsPerGroup)} • موقعیت نسبی خرک: (${group.bridgePosition.normalizedX}, ${group.bridgePosition.normalizedY})",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            group.playableZones.forEach { zone ->
                val noteMapping = profile.findNoteMapping(zone.slotId)
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "${zone.labelFa} (${zone.slotId})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "رجیستر: ${zone.registerId} • نگاشت نت: ${noteMapping?.pitchLabelFa ?: "در انتظار تأیید کارشناسی موسیقی"}",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            text = noteMapping?.expertReviewNoteFa
                                ?: "فرکانس مرجع و نام دقیق نت تا پیش از تأیید استاد سنتور تولید نمی‌شود.",
                            style = MaterialTheme.typography.labelSmall,
                            color = SanturColors.PendingValidationText
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SanturProfileCanvas(
    groups: List<StringGroupDefinition>,
    selectedGroupId: String?,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val topInset = w * 0.16f
        val pad = 12.dp.toPx()

        // Trapezoidal Walnut Santur Body
        val bodyPath = Path().apply {
            moveTo(topInset, pad)
            lineTo(w - topInset, pad)
            lineTo(w - pad, h - pad)
            lineTo(pad, h - pad)
            close()
        }

        drawPath(
            path = bodyPath,
            brush = Brush.verticalGradient(
                listOf(Color(0xFF5D3418), Color(0xFF7B4721), Color(0xFF4F2B13))
            )
        )
        drawPath(
            path = bodyPath,
            color = Color(0xFFC58A2B),
            style = Stroke(width = 3.dp.toPx())
        )

        // Two decorative acoustic rosettes
        drawCircle(
            color = Color(0xFF2B1609).copy(alpha = 0.45f),
            radius = h * 0.09f,
            center = Offset(w * 0.50f, h * 0.36f)
        )
        drawCircle(
            color = Color(0xFF2B1609).copy(alpha = 0.45f),
            radius = h * 0.09f,
            center = Offset(w * 0.50f, h * 0.68f)
        )

        // Render EVERY string group & bridge dynamically from profile JSON coordinates
        groups.forEach { group ->
            val isSelected = group.groupId == selectedGroupId
            val y = pad + group.stringSpan.y * (h - 2 * pad)
            val startX = pad + group.stringSpan.startX * (w - 2 * pad)
            val endX = pad + group.stringSpan.endX * (w - 2 * pad)

            val stringColor = when {
                isSelected -> Color(0xFFFFE066)
                group.side == InstrumentSide.RIGHT_ZARD -> Color(0xFFE7BA55).copy(alpha = 0.82f)
                else -> Color(0xFFE6EDF0).copy(alpha = 0.85f)
            }

            drawLine(
                color = stringColor,
                start = Offset(startX, y),
                end = Offset(endX, y),
                strokeWidth = if (isSelected) 3.dp.toPx() else 1.4.dp.toPx()
            )

            // Draw Bridge (Kharak) marker at normalizedX / normalizedY
            val bx = pad + group.bridgePosition.normalizedX * (w - 2 * pad)
            val by = pad + group.bridgePosition.normalizedY * (h - 2 * pad)
            val bridgeColor = when {
                isSelected -> Color(0xFFFFD54F)
                group.side == InstrumentSide.RIGHT_ZARD -> Color(0xFFD99A36)
                else -> Color(0xFF39A7B0)
            }

            drawCircle(
                color = bridgeColor,
                radius = if (isSelected) 7.dp.toPx() else 4.5.dp.toPx(),
                center = Offset(bx, by)
            )
            if (isSelected) {
                drawCircle(
                    color = Color.White,
                    radius = 9.dp.toPx(),
                    center = Offset(bx, by),
                    style = Stroke(width = 1.5.dp.toPx())
                )
            }
        }
    }
}
