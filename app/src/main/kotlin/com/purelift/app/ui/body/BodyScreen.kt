package com.purelift.app.ui.body

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import coil3.compose.AsyncImage
import com.purelift.app.AppContainer
import com.purelift.app.ui.components.*
import com.purelift.app.ui.theme.PureLiftColors
import com.purelift.app.ui.theme.SpaceGroteskFamily
import com.purelift.core.domain.UnitConverter
import com.purelift.core.model.*
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BodyScreen(container: AppContainer, activity: FragmentActivity) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val measurements by container.bodyRepo.observeMeasurements().collectAsState(initial = emptyList())
    val photos by container.bodyRepo.observePhotos().collectAsState(initial = emptyList())
    val prefs by container.prefsRepo.preferences.collectAsState(initial = UserPreferences())

    var selectedTab by remember { mutableIntStateOf(0) }
    var showLogSheet by remember { mutableStateOf(false) }
    var statusMsg by remember { mutableStateOf<String?>(null) }

    var photosUnlocked by remember { mutableStateOf(!prefs.biometricLockPhotos) }
    var pendingPose by remember { mutableStateOf(PoseTag.FRONT) }
    var comparePair by remember { mutableStateOf<Pair<ProgressPhoto?, ProgressPhoto?>>(null to null) }

    LaunchedEffect(prefs.biometricLockPhotos) {
        if (!prefs.biometricLockPhotos) photosUnlocked = true
    }

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        val relPath = container.bodyRepo.photoStorage.saveFromStream(stream, "jpg")
                        val latestWeight = measurements.firstOrNull { it.weightKg != null }?.weightKg
                        container.bodyRepo.upsertPhoto(
                            ProgressPhoto(UUID.randomUUID().toString(), System.currentTimeMillis(), relPath, pendingPose, latestWeight),
                        )
                    }
                    statusMsg = "Photo saved privately (hidden from Gallery)"
                }
            }
        }
    }

    fun requestBiometricUnlock() {
        val canAuth = BiometricManager.from(context)
            .canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL)
        if (canAuth != BiometricManager.BIOMETRIC_SUCCESS) {
            photosUnlocked = true
            return
        }
        val executor = ContextCompat.getMainExecutor(context)
        BiometricPrompt(
            activity,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    photosUnlocked = true
                }
            },
        ).authenticate(
            BiometricPrompt.PromptInfo.Builder()
                .setTitle("Unlock Progress Photos")
                .setSubtitle("Authenticate to view app-private photos")
                .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL)
                .build(),
        )
    }

    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        PureLiftEditorialHeader(
            kicker = "04 · METRICS & PHOTOS",
            title = "Body",
            actions = {
                PureLiftIconCircleButton(
                    icon = Icons.Default.Sync,
                    contentDescription = "Sync Health Connect",
                    onClick = {
                        scope.launch {
                            val since = System.currentTimeMillis() - 90L * 24 * 60 * 60 * 1000
                            container.healthConnect.readExternalBodyMetrics(since)
                                .onSuccess { list ->
                                    var added = 0
                                    for (m in list) if (container.bodyRepo.upsertExternalHealthConnectMeasurement(m)) added++
                                    statusMsg = "Synced $added new Health Connect records"
                                }
                                .onFailure { statusMsg = "Health Connect unavailable or permission required" }
                        }
                    },
                )
            },
        )

        Column(
            modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Spacer(Modifier.height(4.dp))
            statusMsg?.let { msg ->
                PureLiftCard(containerColor = PureLiftColors.emeraldTint(), borderColor = PureLiftColors.Emerald.copy(alpha = 0.35f), cornerRadius = 12.dp, contentPadding = PaddingValues(10.dp)) {
                    Text(msg, style = MaterialTheme.typography.labelSmall, color = PureLiftColors.Emerald)
                }
            }

            PureLiftSegmentedControl(
                options = listOf(0, 1),
                selected = selectedTab,
                label = { if (it == 0) "Measurements" else "Photos" },
                onSelect = { tab ->
                    selectedTab = tab
                    if (tab == 1 && prefs.biometricLockPhotos && !photosUnlocked) requestBiometricUnlock()
                },
                modifier = Modifier.fillMaxWidth(),
            )

            if (selectedTab == 0) {
                val latestWeight = measurements.firstOrNull { it.weightKg != null }
                val latestFat = measurements.firstOrNull { it.bodyFatPercent != null }
                val weightSeries = measurements.filter { it.weightKg != null }.sortedBy { it.recordedAtEpochMs }
                val dateFmt = remember { SimpleDateFormat("MMM d, yyyy", Locale.getDefault()) }
                val shortFmt = remember { SimpleDateFormat("MMM d", Locale.getDefault()) }

                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    contentPadding = PaddingValues(bottom = 140.dp),
                ) {
                    // Jet-Black Monolith Hero Metric Card matching Board 3
                    item {
                        MonolithHeroCard(cornerRadius = 22.dp, contentPadding = PaddingValues(20.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Column {
                                        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Text(
                                                latestWeight?.weightKg?.let { UnitConverter.formatWeight(it, prefs.defaultWeightUnit) } ?: "—",
                                                fontFamily = SpaceGroteskFamily,
                                                fontSize = 32.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = PureLiftColors.MonolithText,
                                            )
                                            Text(
                                                prefs.defaultWeightUnit.symbol.uppercase(),
                                                style = MaterialTheme.typography.labelMedium,
                                                color = PureLiftColors.MonolithMuted,
                                                modifier = Modifier.padding(bottom = 5.dp),
                                            )
                                        }
                                        Text("BODYWEIGHT", style = MaterialTheme.typography.labelSmall, color = PureLiftColors.MonolithMuted)
                                    }
                                    Column {
                                        Text(
                                            latestFat?.bodyFatPercent?.let { String.format("%.1f%%", it) } ?: "—",
                                            fontFamily = SpaceGroteskFamily,
                                            fontSize = 22.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = PureLiftColors.MonolithText,
                                        )
                                        Text("BODY FAT", style = MaterialTheme.typography.labelSmall, color = PureLiftColors.MonolithMuted)
                                    }
                                }
                                Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                                    if (weightSeries.size >= 2) {
                                        val vals = weightSeries.takeLast(10).map { UnitConverter.weightFromKg(it.weightKg!!, prefs.defaultWeightUnit).toFloat() }
                                        VermilionSparkline(vals, Modifier.fillMaxWidth().height(56.dp))
                                    } else {
                                        Spacer(Modifier.height(56.dp))
                                    }
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(999.dp))
                                            .border(1.dp, PureLiftColors.MonolithBorder, RoundedCornerShape(999.dp))
                                            .background(PureLiftColors.MonolithSurface)
                                            .clickable { showLogSheet = true }
                                            .padding(horizontal = 14.dp, vertical = 8.dp),
                                    ) {
                                        Text("+ LOG WEIGHT", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = PureLiftColors.MonolithText)
                                    }
                                }
                            }
                        }
                    }

                    if (weightSeries.size >= 2) {
                        item {
                            PureLiftCard {
                                Text("WEIGHT TREND (${prefs.defaultWeightUnit.symbol.uppercase()})", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Bold)
                                Spacer(Modifier.height(10.dp))
                                InteractiveTrendChart(
                                    points = weightSeries.map { ChartPoint(UnitConverter.weightFromKg(it.weightKg!!, prefs.defaultWeightUnit).toFloat(), shortFmt.format(Date(it.recordedAtEpochMs))) },
                                    unitSuffix = prefs.defaultWeightUnit.symbol,
                                    accentColor = PureLiftColors.Vermilion,
                                    showFill = true,
                                )
                            }
                        }
                    }

                    if (measurements.isEmpty()) {
                        item {
                            PureLiftEmptyState(
                                icon = Icons.Default.MonitorWeight,
                                title = "No measurements yet",
                                subtitle = "Log bodyweight, body fat, and tape measurements, or sync from Health Connect.",
                                primaryActionLabel = "Log First Entry",
                                onPrimaryAction = { showLogSheet = true },
                            )
                        }
                    } else {
                        item { PureLiftSectionHeader(title = "Log") }
                        items(measurements, key = { it.id }) { m ->
                            val parts = buildList {
                                m.weightKg?.let { add(UnitConverter.formatWeight(it, prefs.defaultWeightUnit, true)) }
                                m.bodyFatPercent?.let { add(String.format("%.1f%% BF", it)) }
                                m.waistCm?.let { add("Waist ${UnitConverter.formatMeasurement(it, prefs.defaultMeasurementUnit)}") }
                                m.chestCm?.let { add("Chest ${UnitConverter.formatMeasurement(it, prefs.defaultMeasurementUnit)}") }
                                m.leftBicepCm?.let { add("L Arm ${UnitConverter.formatMeasurement(it, prefs.defaultMeasurementUnit)}") }
                                m.rightBicepCm?.let { add("R Arm ${UnitConverter.formatMeasurement(it, prefs.defaultMeasurementUnit)}") }
                            }
                            Column {
                                Row(modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(dateFmt.format(Date(m.recordedAtEpochMs)), style = MaterialTheme.typography.titleSmall)
                                        if (parts.isNotEmpty()) Text(parts.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    m.sourcePackage?.let { PureLiftPillBadge("HC", PureLiftColors.Emerald, PureLiftColors.emeraldTint()) }
                                }
                                HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                            }
                        }
                    }
                }
            } else {
                if (prefs.biometricLockPhotos && !photosUnlocked) {
                    Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        PureLiftEmptyState(
                            icon = Icons.Default.Lock,
                            title = "Progress Photos Locked",
                            subtitle = "Authenticate with biometrics or your device PIN to view private photos.",
                            primaryActionLabel = "Unlock Photos",
                            onPrimaryAction = { requestBiometricUnlock() },
                        )
                    }
                } else {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            PoseTag.entries.forEach { tag -> SelectableChipPill(tag.label, pendingPose == tag, { pendingPose = tag }) }
                            Spacer(Modifier.weight(1f))
                            Button(
                                onClick = { photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                                shape = RoundedCornerShape(999.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = PureLiftColors.Vermilion, contentColor = Color.White),
                                modifier = Modifier.height(34.dp),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                            ) { Text("+ Photo", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold) }
                        }

                        val (compA, compB) = comparePair
                        if (compA != null && compB != null) {
                            val fmt = remember { SimpleDateFormat("MMM d", Locale.getDefault()) }
                            PureLiftCard(cornerRadius = 16.dp, contentPadding = PaddingValues(12.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text("COMPARE", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                    TextButton(onClick = { comparePair = null to null }, modifier = Modifier.height(26.dp), contentPadding = PaddingValues(0.dp)) { Text("Clear", color = PureLiftColors.Vermilion) }
                                }
                                Spacer(Modifier.height(6.dp))
                                Row(modifier = Modifier.fillMaxWidth().height(190.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    listOf(compA to "BEFORE", compB to "AFTER").forEach { (p, tag) ->
                                        Box(modifier = Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(10.dp))) {
                                            AsyncImage(model = container.bodyRepo.photoStorage.resolveFile(p.relativeFilePath), contentDescription = tag, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                                            Text("$tag · ${fmt.format(Date(p.recordedAtEpochMs))}", style = MaterialTheme.typography.labelSmall, color = Color.White, modifier = Modifier.align(Alignment.BottomStart).padding(6.dp).clip(RoundedCornerShape(6.dp)).background(Color.Black.copy(alpha = 0.72f)).padding(horizontal = 6.dp, vertical = 2.dp))
                                        }
                                    }
                                }
                            }
                        }

                        if (photos.isEmpty()) {
                            Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                                PureLiftEmptyState(
                                    icon = Icons.Default.PhotoCamera,
                                    title = "No progress photos yet",
                                    subtitle = "Saved privately inside PureLift (hidden from Gallery). Tap two photos to compare.",
                                    primaryActionLabel = "Add First Photo",
                                    onPrimaryAction = { photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                                )
                            }
                        } else {
                            LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 140.dp)) {
                                items(photos.chunked(2)) { row ->
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        row.forEach { photo ->
                                            val isSelected = comparePair.first?.id == photo.id || comparePair.second?.id == photo.id
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .aspectRatio(0.75f)
                                                    .clip(RoundedCornerShape(14.dp))
                                                    .border(if (isSelected) 2.dp else 1.dp, if (isSelected) PureLiftColors.Vermilion else MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
                                                    .clickable {
                                                        val cur = comparePair
                                                        comparePair = when {
                                                            cur.first == null -> photo to null
                                                            cur.second == null && cur.first!!.id != photo.id -> cur.first to photo
                                                            else -> photo to null
                                                        }
                                                    },
                                            ) {
                                                AsyncImage(model = container.bodyRepo.photoStorage.resolveFile(photo.relativeFilePath), contentDescription = photo.poseTag.label, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                                                Text("${photo.poseTag.label.uppercase()} · ${SimpleDateFormat("MMM d", Locale.getDefault()).format(Date(photo.recordedAtEpochMs))}", style = MaterialTheme.typography.labelSmall, color = Color.White, modifier = Modifier.align(Alignment.BottomStart).padding(6.dp).clip(RoundedCornerShape(6.dp)).background(Color.Black.copy(alpha = 0.72f)).padding(horizontal = 6.dp, vertical = 2.dp))
                                            }
                                        }
                                        if (row.size == 1) Spacer(Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showLogSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        var weightTxt by remember { mutableStateOf("") }
        var bfTxt by remember { mutableStateOf("") }
        var waistTxt by remember { mutableStateOf("") }
        var chestTxt by remember { mutableStateOf("") }
        var lBicepTxt by remember { mutableStateOf("") }
        var rBicepTxt by remember { mutableStateOf("") }
        var lThighTxt by remember { mutableStateOf("") }
        var rThighTxt by remember { mutableStateOf("") }

        ModalBottomSheet(onDismissRequest = { showLogSheet = false }, sheetState = sheetState, containerColor = MaterialTheme.colorScheme.background) {
            Column(modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Log Body Metrics", style = MaterialTheme.typography.headlineSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    DecimalField(weightTxt, { weightTxt = it }, "Weight (${prefs.defaultWeightUnit.symbol})", Modifier.weight(1f))
                    DecimalField(bfTxt, { bfTxt = it }, "Body Fat %", Modifier.weight(1f))
                }
                Text("TAPE MEASUREMENTS (${prefs.defaultMeasurementUnit.symbol.uppercase()})", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    DecimalField(waistTxt, { waistTxt = it }, "Waist", Modifier.weight(1f))
                    DecimalField(chestTxt, { chestTxt = it }, "Chest", Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    DecimalField(lBicepTxt, { lBicepTxt = it }, "L Bicep", Modifier.weight(1f))
                    DecimalField(rBicepTxt, { rBicepTxt = it }, "R Bicep", Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    DecimalField(lThighTxt, { lThighTxt = it }, "L Thigh", Modifier.weight(1f))
                    DecimalField(rThighTxt, { rThighTxt = it }, "R Thigh", Modifier.weight(1f))
                }
                Button(
                    onClick = {
                        scope.launch {
                            val wKg = weightTxt.toDoubleOrNull()?.let { UnitConverter.weightToKg(it, prefs.defaultWeightUnit) }
                            fun mCm(txt: String) = txt.toDoubleOrNull()?.let { UnitConverter.measurementToCm(it, prefs.defaultMeasurementUnit) }
                            val entry = BodyMeasurement(UUID.randomUUID().toString(), System.currentTimeMillis(), wKg, bfTxt.toDoubleOrNull(), mCm(waistTxt), mCm(chestTxt), mCm(lBicepTxt), mCm(rBicepTxt), mCm(lThighTxt), mCm(rThighTxt))
                            container.bodyRepo.upsertMeasurement(entry)
                            if (wKg != null && prefs.healthConnectAutoSync) container.healthConnect.writeBodyWeight(entry)
                            showLogSheet = false
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    shape = RoundedCornerShape(999.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = PureLiftColors.Vermilion, contentColor = Color.White),
                ) { Text("Save Measurements", fontWeight = FontWeight.Bold) }
            }
        }
    }
}

@Composable
private fun VermilionSparkline(values: List<Float>, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        if (values.size < 2) return@Canvas
        val minV = values.minOrNull() ?: 0f
        val maxV = values.maxOrNull() ?: 1f
        val span = (maxV - minV).coerceAtLeast(0.5f)
        val path = Path()
        values.forEachIndexed { idx, v ->
            val x = (idx.toFloat() / (values.size - 1)) * size.width
            val y = size.height - ((v - minV) / span) * (size.height - 8.dp.toPx()) - 4.dp.toPx()
            if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        val fill = Path().apply {
            addPath(path)
            lineTo(size.width, size.height)
            lineTo(0f, size.height)
            close()
        }
        drawPath(fill, Brush.verticalGradient(listOf(PureLiftColors.Vermilion.copy(alpha = 0.25f), Color.Transparent)))
        drawPath(path, PureLiftColors.Vermilion, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable
private fun DecimalField(value: String, onValueChange: (String) -> Unit, label: String, modifier: Modifier = Modifier) {
    OutlinedTextField(
        value = value,
        onValueChange = { onValueChange(it.filter { c -> c.isDigit() || c == '.' }) },
        label = { Text(label) },
        singleLine = true,
        shape = RoundedCornerShape(12.dp),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = modifier,
    )
}
