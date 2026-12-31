package com.purelift.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class WeightUnit(val symbol: String) {
    KG("kg"),
    LB("lb"),
}

@Serializable
enum class MeasurementUnit(val symbol: String) {
    CM("cm"),
    IN("in"),
}

@Serializable
enum class EffortMetric(val label: String) {
    NONE("Off"),
    RPE("RPE"),
    RIR("RIR"),
}

@Serializable
enum class ThemeMode(val label: String) {
    AMOLED_DARK("Monolith Dark"),
    LIGHT("Swiss Light"),
    SYSTEM("System"),
}

@Serializable
enum class WorkoutPhase(val label: String, val shortLabel: String) {
    WARMUP("Warm-up", "WU"),
    MAIN("Main", "Main"),
    COOLDOWN("Cool-down", "CD"),
}

@Serializable
enum class SetType(val badge: String, val label: String) {
    NORMAL("N", "Normal"),
    WARMUP("W", "Warm-up"),
    DROP("D", "Drop"),
    FAILURE("F", "Failure"),
}

@Serializable
enum class ExerciseCategory(val label: String) {
    WEIGHT_REPS("Weight & Reps"),
    BODYWEIGHT_REPS("Bodyweight Reps"),
    WEIGHTED_BODYWEIGHT("Weighted Bodyweight"),
    ASSISTED_BODYWEIGHT("Assisted Bodyweight"),
    DURATION("Duration"),
    DISTANCE_DURATION("Distance & Duration"),
    REPS_ONLY("Reps Only"),
}

@Serializable
enum class EquipmentType(val label: String) {
    BARBELL("Barbell"),
    DUMBBELL("Dumbbell"),
    MACHINE("Machine"),
    CABLE("Cable"),
    BODYWEIGHT("Bodyweight"),
    KETTLEBELL("Kettlebell"),
    RESISTANCE_BAND("Resistance Band"),
    SMITH_MACHINE("Smith Machine"),
    EZ_BAR("EZ Bar"),
    TRAP_BAR("Trap Bar"),
    PLATE("Plate"),
    CARDIO("Cardio"),
    FOAM_ROLLER("Foam Roller"),
    MAT("Mat"),
    OTHER("Other"),
}

@Serializable
enum class MuscleGroup(val label: String, val isFront: Boolean, val isBack: Boolean) {
    CHEST("Chest", true, false),
    UPPER_BACK("Upper Back", false, true),
    LATS("Lats", false, true),
    LOWER_BACK("Lower Back", false, true),
    TRAPS("Traps", true, true),
    FRONT_DELTS("Front Delts", true, false),
    SIDE_DELTS("Side Delts", true, true),
    REAR_DELTS("Rear Delts", false, true),
    BICEPS("Biceps", true, false),
    TRICEPS("Triceps", false, true),
    FOREARMS("Forearms", true, true),
    QUADS("Quads", true, false),
    HAMSTRINGS("Hamstrings", false, true),
    GLUTES("Glutes", false, true),
    ADDUCTORS("Adductors", true, false),
    ABDUCTORS("Abductors", false, true),
    CALVES("Calves", true, true),
    ABS("Abs", true, false),
    OBLIQUES("Obliques", true, false),
    HIP_FLEXORS("Hip Flexors", true, false),
    FULL_BODY("Full Body", true, true),
    CARDIO("Cardio", true, true),
}

@Serializable
enum class PrType(val label: String) {
    HEAVIEST_WEIGHT("Heaviest"),
    ESTIMATED_1RM("Est. 1RM"),
    BEST_SET_VOLUME("Best Set Vol"),
    BEST_SESSION_VOLUME("Session Vol"),
}

@Serializable
enum class SideMode(val label: String) {
    BILATERAL("Both Sides"),
    PER_SIDE("Per Side (L/R)"),
}

@Serializable
enum class OriginDevice {
    PHONE,
    WATCH,
}

@Serializable
enum class PoseTag(val label: String) {
    FRONT("Front"),
    SIDE("Side"),
    BACK("Back"),
}
