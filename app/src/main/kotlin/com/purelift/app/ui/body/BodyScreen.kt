package com.purelift.app.ui.body

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import coil3.compose.AsyncImage
import com.purelift.app.AppContainer
import com.purelift.app.ui.components.*
import com.purelift.app.ui.theme.PureLiftColors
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
                            ProgressPhoto(
                                id = UUID.randomUUID().toString(),
                                recordedAtEpochMs = System.currentTimeMillis(),
                                relativeFilePath = relPath,
                                poseTag = pendingPose,
                                weightKgSnapshot = latestWeight,
                            ),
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
        val prompt = BiometricPrompt(
            activity,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    photosUnlocked = true
                }
            },
        )
        prompt.authenticate(
            BiometricPrompt.PromptInfo.Builder()
                .setTitle("Unlock Progress Photos")
                .setSubtitle("Authenticate to view app-private photos")
                .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL)
                .build(),
        )
    }

    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        PureLiftScreenHeader(
            title = "Body",
            subtitle = "Metrics & private progress photos",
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
                                    for (m in list) {
                                        if (container.bodyRepo.upsertExternalHealthConnectMeasurement(m)) added++
                                    }
                                    statusMsg = "Synced $added new Health Connect records"
                                }
                                .onFailure { statusMsg = "Health Connect unavailable or permission required" }
                        }
                    },
                )
                FilledTonalButton(
                    onClick = { showLogSheet = true },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.height(40.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Log", style = MaterialTheme.typography.labelLarge)
                }
            },
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Spacer(Modifier.height(2.dp))

            statusMsg?.let { msg ->
                PureLiftCard(
                    containerColor = PureLiftColors.EmeraldDim.copy(alpha = 0.7f),
                    borderColor = PureLiftColors.Emerald.copy(alpha = 0.4f),
                    cornerRadius = 12.dp,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    Text(msg, style = MaterialTheme.typography.labelSmall, color = PureLiftColors.Emerald)
                }
            }

            PureLiftSegmentedControl(
                options = listOf(0, 1),
                selected = selectedTab,
                label = { if (it == 0) "Measurements" else "Photos" },
                onSelect = { tab ->
                    selectedTab = tab
                    if (tab == 1 && prefs.biometricLockPhotos && !photosUnlocked) {
                        requestBiometricUnlock()
                    }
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
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 120.dp),
                ) {
                    item {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            PureLiftCard(modifier = Modifier.weight(1f), contentPadding = PaddingValues(14.dp)) {
                                Text("Bodyweight", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    latestWeight?.weightKg?.let { UnitConverter.formatWeight(it, prefs.defaultWeightUnit, true) } ?: "—",
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            PureLiftCard(modifier = Modifier.weight(1f), contentPadding = PaddingValues(14.dp)) {
                                Text("Body Fat", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    latestFat?.bodyFatPercent?.let { String.format("%.1f%%", it) } ?: "—",
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = PureLiftColors.Amber,
                                )
                            }
                        }
                    }

                    if (weightSeries.size >= 2) {
                        item {
                            PureLiftCard {
                                Text("Weight Trend (${prefs.defaultWeightUnit.symbol})", style = MaterialTheme.typography.titleMedium)
                                Spacer(Modifier.height(8.dp))
                                InteractiveTrendChart(
                                    points = weightSeries.map {
                                        ChartPoint(
                                            value = UnitConverter.weightFromKg(it.weightKg!!, prefs.defaultWeightUnit).toFloat(),
                                            label = shortFmt.format(Date(it.recordedAtEpochMs)),
                                        )
                                    },
                                    unitSuffix = prefs.defaultWeightUnit.symbol,
                                    accentColor = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }

                    if (measurements.isEmpty()) {
                        item {
                            PureLiftEmptyState(
                                icon = Icons.Default.MonitorWeight,
                                title = "No measurements yet",
                                subtitle = "Log bodyweight, body fat, and tape measurements, or tap the Sync icon to import from Health Connect.",
                                primaryActionLabel = "Log First Entry",
                                onPrimaryAction = { showLogSheet = true },
                            )
                        }
                    } else {
                        items(measurements, key = { it.id }) { m ->
                            PureLiftCard(cornerRadius = 12.dp, contentPadding = PaddingValues(14.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text(dateFmt.format(Date(m.recordedAtEpochMs)), style = MaterialTheme.typography.titleSmall)
                                    m.sourcePackage?.let {
                                        PureLiftPillBadge("Health Connect", PureLiftColors.Emerald, PureLiftColors.EmeraldDim)
                                    }
                                }
                                val parts = buildList {
                                    m.weightKg?.let { add(UnitConverter.formatWeight(it, prefs.defaultWeightUnit, true)) }
                                    m.bodyFatPercent?.let { add(String.format("%.1f%% BF", it)) }
                                    m.waistCm?.let { add("Waist ${UnitConverter.formatMeasurement(it, prefs.defaultMeasurementUnit)}") }
                                    m.chestCm?.let { add("Chest ${UnitConverter.formatMeasurement(it, prefs.defaultMeasurementUnit)}") }
                                    m.leftBicepCm?.let { add("L Arm ${UnitConverter.formatMeasurement(it, prefs.defaultMeasurementUnit)}") }
                                    m.rightBicepCm?.let { add("R Arm ${UnitConverter.formatMeasurement(it, prefs.defaultMeasurementUnit)}") }
                                }
                                if (parts.isNotEmpty()) {
                                    Spacer(Modifier.height(4.dp))
                                    Text(parts.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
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
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            PoseTag.entries.forEach { tag ->
                                SelectableChipPill(tag.label, pendingPose == tag, { pendingPose = tag })
                            }
                            Spacer(Modifier.weight(1f))
                            Button(
                                onClick = {
                                    photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.height(36.dp),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                            ) {
                                Icon(Icons.Default.AddAPhoto, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Add", style = MaterialTheme.typography.labelLarge)
                            }
                        }

                        val (compA, compB) = comparePair
                        if (compA != null && compB != null) {
                            val fmt = remember { SimpleDateFormat("MMM d", Locale.getDefault()) }
                            PureLiftCard(cornerRadius = 14.dp, contentPadding = PaddingValues(10.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text("Compare", style = MaterialTheme.typography.titleSmall)
                                    TextButton(
                                        onClick = { comparePair = null to null },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                        modifier = Modifier.height(28.dp),
                                    ) { Text("Clear") }
                                }
                                Spacer(Modifier.height(6.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth().height(190.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    listOf(compA to "Before", compB to "After").forEach { (p, tag) ->
                                        Box(modifier = Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(10.dp))) {
                                            AsyncImage(
                                                model = container.bodyRepo.photoStorage.resolveFile(p.relativeFilePath),
                                                contentDescription = tag,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize(),
                                            )
                                            Text(
                                                "$tag · ${fmt.format(Date(p.recordedAtEpochMs))}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color.White,
                                                modifier = Modifier
                                                    .align(Alignment.BottomStart)
                                                    .padding(6.dp)
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(Color.Black.copy(alpha = 0.72f))
                                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                                            )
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
                                    subtitle = "Photos are saved privately inside the app (hidden from your Gallery). Tap two photos to compare side by side.",
                                    primaryActionLabel = "Add First Photo",
                                    onPrimaryAction = {
                                        photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                    },
                                )
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                contentPadding = PaddingValues(bottom = 120.dp),
                            ) {
                                items(photos.chunked(2)) { row ->
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        row.forEach { photo ->
                                            val isSelected = comparePair.first?.id == photo.id || comparePair.second?.id == photo.id
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .aspectRatio(0.75f)
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .background(MaterialTheme.colorScheme.surfaceContainer)
                                                    .border(
                                                        if (isSelected) 2.dp else 1.dp,
                                                        if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                                        RoundedCornerShape(12.dp),
                                                    )
                                                    .clickable {
                                                        val cur = comparePair
                                                        comparePair = when {
                                                            cur.first == null -> photo to null
                                                            cur.second == null && cur.first!!.id != photo.id -> cur.first to photo
                                                            else -> photo to null
                                                        }
                                                    },
                                            ) {
                                                AsyncImage(
                                                    model = container.bodyRepo.photoStorage.resolveFile(photo.relativeFilePath),
                                                    contentDescription = photo.poseTag.label,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize(),
                                                )
                                                Text(
                                                    "${photo.poseTag.label} · ${SimpleDateFormat("MMM d", Locale.getDefault()).format(Date(photo.recordedAtEpochMs))}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = Color.White,
                                                    modifier = Modifier
                                                        .align(Alignment.BottomStart)
                                                        .padding(6.dp)
                                                        .clip(RoundedCornerShape(6.dp))
                                                        .background(Color.Black.copy(alpha = 0.72f))
                                                        .padding(horizontal = 6.dp, vertical = 3.dp),
                                                )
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

        ModalBottomSheet(
            onDismissRequest = { showLogSheet = false },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Log Body Metrics", style = MaterialTheme.typography.titleLarge)

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    DecimalField(weightTxt, { weightTxt = it }, "Weight (${prefs.defaultWeightUnit.symbol})", Modifier.weight(1f))
                    DecimalField(bfTxt, { bfTxt = it }, "Body Fat %", Modifier.weight(1f))
                }

                Text(
                    "Tape Measurements (${prefs.defaultMeasurementUnit.symbol})",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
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

                Spacer(Modifier.height(4.dp))
                Button(
                    onClick = {
                        scope.launch {
                            val wKg = weightTxt.toDoubleOrNull()?.let { UnitConverter.weightToKg(it, prefs.defaultWeightUnit) }
                            fun mCm(txt: String) = txt.toDoubleOrNull()?.let { UnitConverter.measurementToCm(it, prefs.defaultMeasurementUnit) }
                            val entry = BodyMeasurement(
                                id = UUID.randomUUID().toString(),
                                recordedAtEpochMs = System.currentTimeMillis(),
                                weightKg = wKg,
                                bodyFatPercent = bfTxt.toDoubleOrNull(),
                                waistCm = mCm(waistTxt),
                                chestCm = mCm(chestTxt),
                                leftBicepCm = mCm(lBicepTxt),
                                rightBicepCm = mCm(rBicepTxt),
                                leftThighCm = mCm(lThighTxt),
                                rightThighCm = mCm(rThighTxt),
                            )
                            container.bodyRepo.upsertMeasurement(entry)
                            if (wKg != null && prefs.healthConnectAutoSync) {
                                container.healthConnect.writeBodyWeight(entry)
                            }
                            showLogSheet = false
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    shape = RoundedCornerShape(12.dp),
                ) { Text("Save Measurements", fontWeight = FontWeight.Bold) }
            }
        }
    }
}

@Composable
private fun DecimalField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
) {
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
