package com.purelift.core.database

import androidx.room.TypeConverter
import com.purelift.core.model.EquipmentType
import com.purelift.core.model.ExerciseCategory
import com.purelift.core.model.MuscleGroup
import com.purelift.core.model.OriginDevice
import com.purelift.core.model.PoseTag
import com.purelift.core.model.PrType
import com.purelift.core.model.SetType
import com.purelift.core.model.SideMode
import com.purelift.core.model.WeightUnit
import com.purelift.core.model.WorkoutPhase
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class PureLiftTypeConverters {
    private val json = Json { ignoreUnknownKeys = true }

    @TypeConverter fun fromStringList(v: List<String>): String = json.encodeToString(v)
    @TypeConverter fun toStringList(v: String): List<String> =
        if (v.isBlank()) emptyList() else runCatching { json.decodeFromString<List<String>>(v) }.getOrDefault(emptyList())

    @TypeConverter fun fromMuscleList(v: List<MuscleGroup>): String = json.encodeToString(v)
    @TypeConverter fun toMuscleList(v: String): List<MuscleGroup> =
        if (v.isBlank()) emptyList() else runCatching { json.decodeFromString<List<MuscleGroup>>(v) }.getOrDefault(emptyList())

    @TypeConverter fun fromMuscle(v: MuscleGroup): String = v.name
    @TypeConverter fun toMuscle(v: String): MuscleGroup = MuscleGroup.valueOf(v)

    @TypeConverter fun fromEquipment(v: EquipmentType): String = v.name
    @TypeConverter fun toEquipment(v: String): EquipmentType = EquipmentType.valueOf(v)

    @TypeConverter fun fromCategory(v: ExerciseCategory): String = v.name
    @TypeConverter fun toCategory(v: String): ExerciseCategory = ExerciseCategory.valueOf(v)

    @TypeConverter fun fromPhase(v: WorkoutPhase): String = v.name
    @TypeConverter fun toPhase(v: String): WorkoutPhase = WorkoutPhase.valueOf(v)

    @TypeConverter fun fromSetType(v: SetType): String = v.name
    @TypeConverter fun toSetType(v: String): SetType = SetType.valueOf(v)

    @TypeConverter fun fromSideMode(v: SideMode): String = v.name
    @TypeConverter fun toSideMode(v: String): SideMode = SideMode.valueOf(v)

    @TypeConverter fun fromWeightUnit(v: WeightUnit?): String? = v?.name
    @TypeConverter fun toWeightUnit(v: String?): WeightUnit? = v?.let { WeightUnit.valueOf(it) }

    @TypeConverter fun fromPrType(v: PrType): String = v.name
    @TypeConverter fun toPrType(v: String): PrType = PrType.valueOf(v)

    @TypeConverter fun fromOriginDevice(v: OriginDevice): String = v.name
    @TypeConverter fun toOriginDevice(v: String): OriginDevice = OriginDevice.valueOf(v)

    @TypeConverter fun fromPoseTag(v: PoseTag): String = v.name
    @TypeConverter fun toPoseTag(v: String): PoseTag = PoseTag.valueOf(v)
}
