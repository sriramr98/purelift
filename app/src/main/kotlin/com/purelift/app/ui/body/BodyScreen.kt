package com.purelift.app.ui.body

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import coil3.compose.AsyncImage
import com.purelift.app.AppContainer
import com.purelift.app.ui.theme.PureLiftColors
import com.purelift.core.domain.UnitConverter
import com.purelift.core.model.*
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

@Composable
fun BodyScreen(container: AppContainer, activity: FragmentActivity) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val measurements by container.bodyRepo.observeMeasurements().collectAsState(initial = emptyList())
    val photos by container.bodyRepo.observePhotos().collectAsState(initial = emptyList())
    val prefs by container.prefsRepo.preferences.collectAsState(initial = UserPreferences())

    var selectedTab by remember { mutableIntStateOf(0) }
    var showLogDialog by remember { mutableStateOf(false) }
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

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Spacer(Modifier.height(12.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Body", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = {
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
                }) {
                    Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("HC Sync")
                }
                FilledTonalButton(onClick = { showLogDialog = true }) { Text("+ Log") }
            }
        }

        statusMsg?.let { msg ->
            Text(msg, style = MaterialTheme.typography.labelSmall, color = PureLiftColors.Emerald, modifier = Modifier.padding(vertical = 4.dp))
        }

        TabRow(selectedTabIndex = selectedTab, containerColor = MaterialTheme.colorScheme.background) {
            Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Measurements") })
            Tab(selected = selectedTab == 1, onClick = {
                selectedTab = 1
                if (prefs.biometricLockPhotos && !photosUnlocked) requestBiometricUnlock()
            }, text = { Text("Photos") })
        }

        Spacer(Modifier.height(12.dp))

        if (selectedTab == 0) {
            val latestWeight = measurements.firstOrNull { it.weightKg != null }
            val latestFat = measurements.firstOrNull { it.bodyFatPercent != null }
            val weightSeries = measurements.filter { it.weightKg != null }.sortedBy { it.recordedAtEpochMs }
            val dateFmt = remember { SimpleDateFormat("MMM d, yyyy", Locale.getDefault()) }

            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 110.dp),
            ) {
                item {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Column(
                            modifier = Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surfaceContainer).padding(14.dp),
                        ) {
                            Text("Bodyweight", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                latestWeight?.weightKg?.let { UnitConverter.formatWeight(it, prefs.defaultWeightUnit, true) } ?: "—",
                                style = MaterialTheme.typography.headlineSmall,
                                color = PureLiftColors.ElectricBlue,
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surfaceContainer).padding(14.dp),
                        ) {
                            Text("Body Fat", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                        Column(
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surfaceContainer).padding(14.dp),
                        ) {
                            Text("Weight Trend", style = MaterialTheme.typography.titleSmall)
                            Spacer(Modifier.height(8.dp))
                            Canvas(modifier = Modifier.fillMaxWidth().height(120.dp)) {
                                val vals = weightSeries.map { UnitConverter.weightFromKg(it.weightKg!!, prefs.defaultWeightUnit).toFloat() }
                                val minV = (vals.minOrNull() ?: 0f) - 1f
                                val maxV = maxOf((vals.maxOrNull() ?: 1f) + 1f, minV + 1f)
                                val path = Path()
                                vals.forEachIndexed { idx, v ->
                                    val x = idx * (size.width / (vals.size - 1).coerceAtLeast(1))
                                    val y = size.height - ((v - minV) / (maxV - minV)) * size.height
                                    if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                                    drawCircle(PureLiftColors.ElectricBlue, 4f, Offset(x, y))
                                }
                                drawPath(path, PureLiftColors.ElectricBlue, style = Stroke(3.5f))
                            }
                        }
                    }
                }

                items(measurements, key = { it.id }) { m ->
                    Column(
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceContainer).padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(dateFmt.format(Date(m.recordedAtEpochMs)), fontWeight = FontWeight.SemiBold)
                            m.sourcePackage?.let { Text("Health Connect", style = MaterialTheme.typography.labelSmall, color = PureLiftColors.Emerald) }
                        }
                        val parts = buildList {
                            m.weightKg?.let { add(UnitConverter.formatWeight(it, prefs.defaultWeightUnit, true)) }
                            m.bodyFatPercent?.let { add(String.format("%.1f%% BF", it)) }
                            m.waistCm?.let { add("Waist ${UnitConverter.formatMeasurement(it, prefs.defaultMeasurementUnit)}") }
                            m.chestCm?.let { add("Chest ${UnitConverter.formatMeasurement(it, prefs.defaultMeasurementUnit)}") }
                            m.leftBicepCm?.let { add("L Arm ${UnitConverter.formatMeasurement(it, prefs.defaultMeasurementUnit)}") }
                            m.rightBicepCm?.let { add("R Arm ${UnitConverter.formatMeasurement(it, prefs.defaultMeasurementUnit)}") }
                        }
                        if (parts.isNotEmpty()) Text(parts.joinToString(" · "), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        } else {
            if (prefs.biometricLockPhotos && !photosUnlocked) {
                Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(48.dp), tint = PureLiftColors.ElectricBlue)
                        Text("Progress Photos Locked", style = MaterialTheme.typography.titleMedium)
                        Button(onClick = { requestBiometricUnlock() }) { Text("Unlock with Biometrics") }
                    }
                }
            } else {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        PoseTag.entries.forEach { tag ->
                            FilterChip(selected = pendingPose == tag, onClick = { pendingPose = tag }, label = { Text(tag.label) })
                        }
                        Spacer(Modifier.weight(1f))
                        Button(onClick = {
                            photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        }) { Text("+ Add") }
                    }

                    comparePair?.let { (a, b) ->
                        if (a != null && b != null) {
                            Row(
                                modifier = Modifier.fillMaxWidth().height(180.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceContainer).padding(6.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                AsyncImage(
                                    model = container.bodyRepo.photoStorage.resolveFile(a.relativeFilePath),
                                    contentDescription = "Before",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(8.dp)),
                                )
                                AsyncImage(
                                    model = container.bodyRepo.photoStorage.resolveFile(b.relativeFilePath),
                                    contentDescription = "After",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(8.dp)),
                                )
                            }
                        }
                    }

                    LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 110.dp)) {
                        items(photos.chunked(2)) { row ->
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                row.forEach { photo ->
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .aspectRatio(0.75f)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(MaterialTheme.colorScheme.surfaceContainer)
                                            .clickable {
                                                val cur = comparePair
                                                comparePair = when {
                                                    cur?.first == null -> photo to null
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
                                            "${photo.poseTag.label} • ${SimpleDateFormat("MMM d", Locale.getDefault()).format(Date(photo.recordedAtEpochMs))}",
                                            style = MaterialTheme.typography.labelSmall,
                                            modifier = Modifier.align(Alignment.BottomStart).padding(6.dp).clip(RoundedCornerShape(4.dp)).background(PureLiftColors.AmoledBlack.copy(alpha = 0.7f)).padding(horizontal = 6.dp, vertical = 2.dp),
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

    if (showLogDialog) {
        var weightTxt by remember { mutableStateOf("") }
        var bfTxt by remember { mutableStateOf("") }
        var waistTxt by remember { mutableStateOf("") }
        var chestTxt by remember { mutableStateOf("") }
        var lBicepTxt by remember { mutableStateOf("") }
        var rBicepTxt by remember { mutableStateOf("") }
        var lThighTxt by remember { mutableStateOf("") }
        var rThighTxt by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showLogDialog = false },
            title = { Text("Log Body Metrics") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = weightTxt, onValueChange = { weightTxt = it }, label = { Text("Weight (${prefs.defaultWeightUnit.symbol})") }, singleLine = true)
                    OutlinedTextField(value = bfTxt, onValueChange = { bfTxt = it }, label = { Text("Body Fat %") }, singleLine = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(value = waistTxt, onValueChange = { waistTxt = it }, label = { Text("Waist (${prefs.defaultMeasurementUnit.symbol})") }, modifier = Modifier.weight(1f), singleLine = true)
                        OutlinedTextField(value = chestTxt, onValueChange = { chestTxt = it }, label = { Text("Chest (${prefs.defaultMeasurementUnit.symbol})") }, modifier = Modifier.weight(1f), singleLine = true)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(value = lBicepTxt, onValueChange = { lBicepTxt = it }, label = { Text("L Bicep") }, modifier = Modifier.weight(1f), singleLine = true)
                        OutlinedTextField(value = rBicepTxt, onValueChange = { rBicepTxt = it }, label = { Text("R Bicep") }, modifier = Modifier.weight(1f), singleLine = true)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(value = lThighTxt, onValueChange = { lThighTxt = it }, label = { Text("L Thigh") }, modifier = Modifier.weight(1f), singleLine = true)
                        OutlinedTextField(value = rThighTxt, onValueChange = { rThighTxt = it }, label = { Text("R Thigh") }, modifier = Modifier.weight(1f), singleLine = true)
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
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
                        showLogDialog = false
                    }
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showLogDialog = false }) { Text("Cancel") } },
        )
    }
}
