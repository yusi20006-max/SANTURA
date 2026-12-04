package com.example.santuracademy.app.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChildCare
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.School
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.santuracademy.designsystem.PendingExpertValidationChip
import com.example.santuracademy.designsystem.PersianDigits
import com.example.santuracademy.designsystem.SanturColors
import com.example.santuracademy.designsystem.SanturTopBar
import com.example.santuracademy.designsystem.SectionHeader
import com.example.santuracademy.designsystem.StatusChip
import com.example.santuracademy.instrument.profile.InstrumentProfile
import com.example.santuracademy.learner.LearnerProfile
import com.example.santuracademy.learner.LearnerTrack
import com.example.santuracademy.learner.LearningPreferences

/**
 * Screen 1: Welcome Screen (خوش‌آمدگویی)
 */
@Composable
fun WelcomeScreen(
    existingLearners: List<LearnerProfile>,
    onStartNewLearner: () -> Unit,
    onContinueWithLearner: (String) -> Unit
) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 600.dp)
                    .testTag("welcome_list"),
                contentPadding = PaddingValues(20.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                item {
                    Card(
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(220.dp)
                        ) {
                            val appName = stringResource(id = R.string.app_name)
                            val appTagline = stringResource(id = R.string.app_tagline)
                            Image(
                                painter = painterResource(id = R.drawable.img_welcome_santur),
                                contentDescription = "تصویر سنتور ایرانی $appName",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.verticalGradient(
                                            listOf(
                                                Color.Transparent,
                                                Color(0xCC112B30)
                                            )
                                        )
                                    )
                            )
                            Column(
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .padding(18.dp)
                            ) {
                                StatusChip(
                                    text = "SANTURA • آفلاین و مستقل",
                                    containerColor = SanturColors.SoftGoldTint,
                                    contentColor = Color(0xFF533400)
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = appName,
                                    style = MaterialTheme.typography.displaySmall,
                                    color = Color.White
                                )
                                Text(
                                    text = appTagline,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color.White.copy(alpha = 0.92f)
                                )
                                Text(
                                    text = "Learn the Art of Santur",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.78f)
                                )
                            }
                        }
                    }
                }

                item {
                    Card(
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f))
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "ویژگی‌های ${stringResource(id = R.string.app_name)}",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            FeatureBullet("طراحی فارسی راست‌به‌چپ و کاملاً آفلاین روی دستگاه")
                            FeatureBullet("دو تجربه مستقل و قابل پیکربندی برای کودکان و بزرگسالان")
                            FeatureBullet("پروفایل داده‌محور سنتور ۹ خرک (آماده برای ۱۱ و ۱۲ خرک)")
                            FeatureBullet("تنظیم و عیب‌یابی محلی میکروفون همراه با محتوای JSON نسخه‌بندی‌شده")
                        }
                    }
                }

                if (existingLearners.isNotEmpty()) {
                    item {
                        SectionHeader(
                            title = "ادامه با نمایه‌های ذخیره‌شده روی این دستگاه",
                            subtitle = "می‌توانید چند هنرجوی مستقل (کودک و بزرگسال) روی یک گوشی داشته باشید."
                        )
                    }
                    items(existingLearners.size) { index ->
                        val learner = existingLearners[index]
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .minimumInteractiveComponentSize()
                                .testTag("welcome_existing_learner_${learner.learnerId}")
                                .clickable { onContinueWithLearner(learner.learnerId) },
                            shape = MaterialTheme.shapes.medium,
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primaryContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (learner.track == LearnerTrack.CHILD) {
                                            Icons.Rounded.ChildCare
                                        } else {
                                            Icons.Rounded.School
                                        },
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = learner.displayName,
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    Text(
                                        text = if (learner.track == LearnerTrack.CHILD) {
                                            "مسیر کودک • هدف روزانه ${PersianDigits.format(learner.preferences.dailyGoalMinutes)} دقیقه"
                                        } else {
                                            "مسیر بزرگسال • هدف روزانه ${PersianDigits.format(learner.preferences.dailyGoalMinutes)} دقیقه"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                StatusChip(
                                    text = "ورود",
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                    }
                }

                item {
                    Button(
                        onClick = onStartNewLearner,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .testTag("welcome_start_button"),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Icon(imageVector = Icons.Rounded.AutoAwesome, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (existingLearners.isEmpty()) "شروع و ساخت نمایه هنرجو" else "افزودن هنرجوی جدید",
                            style = MaterialTheme.typography.titleSmall
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FeatureBullet(text: String) {
    Row(
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = Icons.Rounded.CheckCircle,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .padding(top = 3.dp)
                .size(16.dp)
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

/**
 * Screen 2: Learner Type Selection (انتخاب مسیر یادگیری)
 */
@Composable
fun LearnerTypeSelectionScreen(
    onNavigateBack: () -> Unit,
    onSelectTrack: (LearnerTrack) -> Unit
) {
    Scaffold(
        topBar = {
            SanturTopBar(
                title = "انتخاب مسیر یادگیری",
                subtitle = "هر مسیر ساختار، زبان و ابزارهای مستقل خود را دارد",
                onNavigateBack = onNavigateBack
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 600.dp)
                    .testTag("learner_type_list"),
                contentPadding = PaddingValues(20.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                item {
                    Text(
                        text = "مسیر کودک و مسیر بزرگسال در ${stringResource(id = R.string.app_name)} به‌صورت مستقل پیکربندی می‌شوند و ساختار پیشخوان، شیوه نمایش درس‌ها و امکانات راهنمای آن‌ها متفاوت است.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                item {
                    TrackChoiceCard(
                        title = "مسیر کودک",
                        badgeText = "ساده، تصویری و هدایت‌شده",
                        imageRes = R.drawable.img_track_child,
                        imageContentDescription = "تصویر مسیر آموزش کودک",
                        highlights = listOf(
                            "زبان ساده و صمیمی با قدم‌های کوتاه و روشن",
                            "نمایش نشان‌های پیشرفت و انگیزشی در پیشخوان",
                            "دسترسی سریع به داشبورد والدین برای پیگیری پیشرفت"
                        ),
                        buttonLabel = "انتخاب مسیر کودک",
                        accentColor = SanturColors.ChildSkyTeal,
                        testTag = "select_track_child_button",
                        onClick = { onSelectTrack(LearnerTrack.CHILD) }
                    )
                }

                item {
                    TrackChoiceCard(
                        title = "مسیر بزرگسال",
                        badgeText = "حرفه‌ای، ساختاری و تحلیلی",
                        imageRes = R.drawable.img_track_adult,
                        imageContentDescription = "تصویر مسیر آموزش بزرگسال",
                        highlights = listOf(
                            "پیشخوان کارگاهی با جزئیات پروفایل ساز و وضعیت اعتبارسنجی",
                            "نمایش کامل پیش‌نیازها، اهداف آموزشی و ساختار فنی درس‌ها",
                            "کنترل‌های دقیق تمرین، کالیبراسیون و تنظیمات مستقل"
                        ),
                        buttonLabel = "انتخاب مسیر بزرگسال",
                        accentColor = SanturColors.DeepTurquoise,
                        testTag = "select_track_adult_button",
                        onClick = { onSelectTrack(LearnerTrack.ADULT) }
                    )
                }
            }
        }
    }
}

@Composable
private fun TrackChoiceCard(
    title: String,
    badgeText: String,
    imageRes: Int,
    imageContentDescription: String,
    highlights: List<String>,
    buttonLabel: String,
    accentColor: Color,
    testTag: String,
    onClick: () -> Unit
) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.35f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column {
            Image(
                painter = painterResource(id = imageRes),
                contentDescription = imageContentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(164.dp)
            )
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.headlineMedium,
                        color = accentColor
                    )
                    StatusChip(
                        text = badgeText,
                        containerColor = accentColor.copy(alpha = 0.14f),
                        contentColor = accentColor
                    )
                }
                highlights.forEach { bullet ->
                    FeatureBullet(bullet)
                }
                Spacer(modifier = Modifier.height(4.dp))
                Button(
                    onClick = onClick,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag(testTag),
                    colors = ButtonDefaults.buttonColors(containerColor = accentColor),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text(text = buttonLabel, style = MaterialTheme.typography.titleSmall)
                }
            }
        }
    }
}

/**
 * Screen 3: Learner Profile Creation (ساخت نمایه هنرجو)
 */
@Composable
fun LearnerProfileCreationScreen(
    selectedTrack: LearnerTrack,
    availableInstruments: List<InstrumentProfile>,
    onNavigateBack: () -> Unit,
    onCreateLearner: (
        displayName: String,
        track: LearnerTrack,
        instrumentProfileId: String,
        preferences: LearningPreferences
    ) -> Unit
) {
    val defaultPrefs = remember(selectedTrack) { LearningPreferences.defaultsFor(selectedTrack) }

    var displayName by remember { mutableStateOf("") }
    var nameError by remember { mutableStateOf<String?>(null) }
    var selectedInstrumentId by remember(availableInstruments) {
        mutableStateOf(availableInstruments.firstOrNull()?.profileId ?: "iranian_santur_9_kharak")
    }
    var dailyGoalMinutes by remember(selectedTrack) { mutableIntStateOf(defaultPrefs.dailyGoalMinutes) }
    var simplifiedLanguage by remember(selectedTrack) { mutableStateOf(defaultPrefs.simplifiedLanguageEnabled) }
    var visualStepGuide by remember(selectedTrack) { mutableStateOf(defaultPrefs.visualStepGuideEnabled) }
    var showTechnicalMetadata by remember(selectedTrack) { mutableStateOf(defaultPrefs.showTechnicalMetadata) }
    var showMetronomeControls by remember(selectedTrack) { mutableStateOf(defaultPrefs.showPracticeMetronomeControls) }
    var parentShortcutEnabled by remember(selectedTrack) { mutableStateOf(defaultPrefs.parentSummaryShortcutEnabled) }

    Scaffold(
        topBar = {
            SanturTopBar(
                title = "ساخت نمایه هنرجو",
                subtitle = if (selectedTrack == LearnerTrack.CHILD) "پیکربندی مسیر کودک" else "پیکربندی مسیر بزرگسال",
                onNavigateBack = onNavigateBack
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 600.dp)
                    .testTag("profile_creation_list"),
                contentPadding = PaddingValues(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                item {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = if (selectedTrack == LearnerTrack.CHILD) {
                                    Icons.Rounded.ChildCare
                                } else {
                                    Icons.Rounded.Person
                                },
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Column {
                                Text(
                                    text = if (selectedTrack == LearnerTrack.CHILD) {
                                        "نمایه جدید در مسیر کودک"
                                    } else {
                                        "نمایه جدید در مسیر بزرگسال"
                                    },
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "اطلاعات این هنرجو به‌صورت محلی و مستقل روی دستگاه ذخیره می‌شود.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                item {
                    OutlinedTextField(
                        value = displayName,
                        onValueChange = {
                            displayName = it
                            nameError = null
                        },
                        label = {
                            Text(
                                if (selectedTrack == LearnerTrack.CHILD) "نام کودک" else "نام نمایشی هنرجو"
                            )
                        },
                        placeholder = {
                            Text(if (selectedTrack == LearnerTrack.CHILD) "مثلاً: آریا" else "مثلاً: سارا محمدی")
                        },
                        isError = nameError != null,
                        supportingText = {
                            if (nameError != null) {
                                Text(nameError!!)
                            }
                        },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("profile_name_input")
                    )
                }

                item {
                    SectionHeader(
                        title = "پروفایل ساز انتخابی (داده‌محور)",
                        subtitle = "فهرست سازها مستقیماً از مخزن پروفایل JSON خوانده می‌شود."
                    )
                }

                items(availableInstruments.size) { idx ->
                    val instrument = availableInstruments[idx]
                    val isSelected = instrument.profileId == selectedInstrumentId
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .minimumInteractiveComponentSize()
                            .testTag("instrument_option_${instrument.profileId}")
                            .clickable { selectedInstrumentId = instrument.profileId },
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.cardColors(
                            containerColor = if (isSelected) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                            } else {
                                MaterialTheme.colorScheme.surface
                            }
                        ),
                        border = BorderStroke(
                            width = if (isSelected) 2.dp else 1.dp,
                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                        )
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        painter = painterResource(id = R.drawable.ic_santur_nav),
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Text(
                                        text = instrument.identity.persianName,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                StatusChip(
                                    text = "${PersianDigits.format(instrument.model.kharakCount)} خرک",
                                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                            Text(
                                text = "نسخه پروفایل: ${instrument.profileVersion} • گروه‌های سیمی: ${PersianDigits.format(instrument.stringGroups.size)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            PendingExpertValidationChip()
                        }
                    }
                }

                item {
                    SectionHeader(
                        title = "تنظیمات اولیه یادگیری (${if (selectedTrack == LearnerTrack.CHILD) "کودک" else "بزرگسال"})",
                        subtitle = "در هر زمان از بخش تنظیمات قابل ویرایش مستقل است."
                    )
                }

                item {
                    Card(
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "هدف تمرین روزانه: ${PersianDigits.format(dailyGoalMinutes)} دقیقه",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(
                                        onClick = { dailyGoalMinutes = (dailyGoalMinutes - 5).coerceAtLeast(5) },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) { Text("−") }
                                    OutlinedButton(
                                        onClick = { dailyGoalMinutes = (dailyGoalMinutes + 5).coerceAtMost(90) },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) { Text("+") }
                                }
                            }

                            if (selectedTrack == LearnerTrack.CHILD) {
                                PreferenceSwitchRow(
                                    title = "زبان ساده و کودکانه",
                                    subtitle = "استفاده از توضیحات کوتاه و دوستانه در درس‌ها",
                                    checked = simplifiedLanguage,
                                    onCheckedChange = { simplifiedLanguage = it }
                                )
                                PreferenceSwitchRow(
                                    title = "راهنمای گام‌به‌گام تصویری",
                                    subtitle = "نمایش کارت‌های مرحله‌ای و نشان‌های انگیزشی",
                                    checked = visualStepGuide,
                                    onCheckedChange = { visualStepGuide = it }
                                )
                                PreferenceSwitchRow(
                                    title = "میانبر داشبورد والدین در پیشخوان",
                                    subtitle = "نمایش کارت دسترسی سریع والدین روی صفحه اصلی",
                                    checked = parentShortcutEnabled,
                                    onCheckedChange = { parentShortcutEnabled = it }
                                )
                            } else {
                                PreferenceSwitchRow(
                                    title = "نمایش جزئیات فنی پروفایل ساز",
                                    subtitle = "نمایش نسخه اسکیما، گروه‌های سیمی و وضعیت کالیبراسیون",
                                    checked = showTechnicalMetadata,
                                    onCheckedChange = { showTechnicalMetadata = it }
                                )
                                PreferenceSwitchRow(
                                    title = "نمایش کنترل‌های تمپو و تمرین ساختاری",
                                    subtitle = "نمایش پارامترهای تمرینی و پیش‌نیازهای درس",
                                    checked = showMetronomeControls,
                                    onCheckedChange = { showMetronomeControls = it }
                                )
                            }
                        }
                    }
                }

                item {
                    Button(
                        onClick = {
                            if (displayName.trim().length < 2) {
                                nameError = "لطفاً نام هنرجو را (حداقل ۲ حرف) وارد کنید."
                            } else {
                                onCreateLearner(
                                    displayName.trim(),
                                    selectedTrack,
                                    selectedInstrumentId,
                                    LearningPreferences(
                                        dailyGoalMinutes = dailyGoalMinutes,
                                        simplifiedLanguageEnabled = simplifiedLanguage,
                                        visualStepGuideEnabled = visualStepGuide,
                                        showTechnicalMetadata = showTechnicalMetadata,
                                        showPracticeMetronomeControls = showMetronomeControls,
                                        parentSummaryShortcutEnabled = parentShortcutEnabled
                                    )
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .testTag("create_profile_submit_button"),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Text(text = "ساخت نمایه و ورود به پیشخوان", style = MaterialTheme.typography.titleSmall)
                    }
                }
            }
        }
    }
}

@Composable
internal fun PreferenceSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(text = title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
