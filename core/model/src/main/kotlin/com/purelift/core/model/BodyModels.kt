package com.purelift.core.model

import kotlinx.serialization.Serializable

@Serializable
data class BodyMeasurement(
    val id: String,
    val recordedAtEpochMs: Long,
    val weightKg: Double? = null,
    val bodyFatPercent: Double? = null,
    val leanMassKg: Double? = null,
    val neckCm: Double? = null,
    val shouldersCm: Double? = null,
    val chestCm: Double? = null,
    val waistCm: Double? = null,
    val hipsCm: Double? = null,
    val leftBicepCm: Double? = null,
    val rightBicepCm: Double? = null,
    val leftForearmCm: Double? = null,
    val rightForearmCm: Double? = null,
    val leftThighCm: Double? = null,
    val rightThighCm: Double? = null,
    val leftCalfCm: Double? = null,
    val rightCalfCm: Double? = null,
    val notes: String = "",
    val healthConnectWeightRecordId: String? = null,
    val healthConnectBodyFatRecordId: String? = null,
    val sourcePackage: String? = null,
)

@Serializable
data class ProgressPhoto(
    val id: String,
    val recordedAtEpochMs: Long,
    val relativeFilePath: String,
    val poseTag: PoseTag = PoseTag.FRONT,
    val weightKgSnapshot: Double? = null,
    val notes: String = "",
)
