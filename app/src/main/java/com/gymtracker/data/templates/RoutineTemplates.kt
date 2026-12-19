package com.gymtracker.data.templates

data class TemplateExercise(
    val name: String,            // must match a seeded exercise name exactly
    val sets: Int,
    val reps: String,
    val restSeconds: Int = 90,
    val note: String = ""
)

data class TemplateWorkout(val name: String, val exercises: List<TemplateExercise>)

data class RoutineTemplate(
    val id: String,
    val title: String,
    val level: String,
    val equipment: String,
    val daysPerWeek: Int,
    val summary: String,
    val source: String,
    val workouts: List<TemplateWorkout>
)

/** Popular community routines, expressed with this app's exercise library. Fully editable once added. */
object RoutineTemplates {

    private val basicBeginner = RoutineTemplate(
        id = "basic_beginner",
        title = "Basic Beginner (r/Fitness)",
        level = "Beginner",
        equipment = "Barbell, rack, bench, pull-up bar",
        daysPerWeek = 3,
        summary = "Alternate Workout A and B three days a week. Last set of each lift is AMRAP (5+); add weight when you hit your reps.",
        source = "r/Fitness wiki - Basic Beginner Routine (thefitness.wiki)",
        workouts = listOf(
            TemplateWorkout("Workout A", listOf(
                TemplateExercise("Barbell Bent-Over Row", 3, "5+", 120, "Last set AMRAP"),
                TemplateExercise("Barbell Bench Press", 3, "5+", 120, "Last set AMRAP"),
                TemplateExercise("Barbell Back Squat", 3, "5+", 150, "Last set AMRAP")
            )),
            TemplateWorkout("Workout B", listOf(
                TemplateExercise("Chin-Up", 3, "5+", 120, "Last set AMRAP"),
                TemplateExercise("Barbell Overhead Press", 3, "5+", 120, "Last set AMRAP"),
                TemplateExercise("Barbell Deadlift", 3, "5+", 180, "Last set AMRAP")
            ))
        )
    )

    private val metallicadpaPpl = RoutineTemplate(
        id = "metallicadpa_ppl",
        title = "Push/Pull/Legs 6-Day (r/Fitness)",
        level = "Late beginner / intermediate",
        equipment = "Barbell, dumbbells, cables, leg machines",
        daysPerWeek = 6,
        summary = "Push, Pull, Legs, then repeat, with one rest day. Heavy 5-rep main lift first, then 8-12 rep accessories.",
        source = "r/Fitness wiki - Metallicadpa PPL (thefitness.wiki)",
        workouts = listOf(
            TemplateWorkout("Push", listOf(
                TemplateExercise("Barbell Bench Press", 5, "5", 150, "4x5 + 1 AMRAP set. Alternate with Overhead Press as the main lift each Push day"),
                TemplateExercise("Barbell Overhead Press", 3, "8-12", 90, "Swap with the main lift on alternate Push days"),
                TemplateExercise("Incline Dumbbell Press", 3, "8-12"),
                TemplateExercise("Cable Tricep Pushdown", 3, "8-12", 60, "Superset with Lateral Raise"),
                TemplateExercise("Dumbbell Lateral Raise", 3, "15-20", 60),
                TemplateExercise("Dumbbell Overhead Extension", 3, "8-12", 60)
            )),
            TemplateWorkout("Pull", listOf(
                TemplateExercise("Barbell Deadlift", 1, "5+", 180, "1 AMRAP set. Alternate with Bent-Over Row as the main lift each Pull day"),
                TemplateExercise("Barbell Bent-Over Row", 4, "5", 120, "Use as the main lift on alternate Pull days"),
                TemplateExercise("Lat Pulldown", 3, "8-12", 90, "Pull-ups or chin-ups also work"),
                TemplateExercise("Seated Cable Row", 3, "8-12"),
                TemplateExercise("Band Face Pull", 5, "15-20", 45),
                TemplateExercise("Hammer Curl", 4, "8-12", 60),
                TemplateExercise("Dumbbell Curl", 4, "8-12", 60)
            )),
            TemplateWorkout("Legs", listOf(
                TemplateExercise("Barbell Back Squat", 3, "5", 180, "2x5 + 1 AMRAP set"),
                TemplateExercise("Romanian Deadlift (Barbell)", 3, "8-12", 120),
                TemplateExercise("Leg Press", 3, "8-12", 90),
                TemplateExercise("Leg Curl", 3, "8-12", 60),
                TemplateExercise("Dumbbell Calf Raise", 5, "8-12", 45)
            ))
        )
    )

    private val dumbbellStopgap = RoutineTemplate(
        id = "dumbbell_stopgap",
        title = "Dumbbell Stopgap (r/Fitness)",
        level = "Beginner",
        equipment = "Dumbbells only",
        daysPerWeek = 3,
        summary = "Alternate A and B three days a week. Each set: as many reps as you can, up to 10. When you reach 10 on every set, go heavier.",
        source = "r/Fitness wiki - Dumbbell Stopgap (thefitness.wiki)",
        workouts = listOf(
            TemplateWorkout("Workout A", listOf(
                TemplateExercise("Bulgarian Split Squat", 3, "max 10", 90, "Reverse lunge also works"),
                TemplateExercise("Dumbbell Bench Press", 3, "max 10", 90, "Done as a floor press if you have no bench"),
                TemplateExercise("Dumbbell Romanian Deadlift", 3, "max 10", 90, "Straight-leg style"),
                TemplateExercise("Plank", 3, "max hold", 60)
            )),
            TemplateWorkout("Workout B", listOf(
                TemplateExercise("Bulgarian Split Squat", 3, "max 10", 90),
                TemplateExercise("Dumbbell Shoulder Press", 3, "max 10", 90, "Seated"),
                TemplateExercise("Dumbbell Row (Single-Arm)", 3, "max 10", 90, "Original is a two-dumbbell bent-over row"),
                TemplateExercise("Plank", 3, "max hold", 60)
            ))
        )
    )

    private val dumbbellPpl = RoutineTemplate(
        id = "dumbbell_ppl",
        title = "Dumbbell Push/Pull/Legs (r/Fitness)",
        level = "Beginner / intermediate",
        equipment = "Dumbbells, pull-up bar, bands",
        daysPerWeek = 3,
        summary = "Push, Pull, Legs. 3 sets per exercise to max reps (no more than 12) with 90s rest. Can run 3 or 6 days a week.",
        source = "r/Fitness wiki - Dumbbell Stopgap PPL (thefitness.wiki)",
        workouts = listOf(
            TemplateWorkout("Push", listOf(
                TemplateExercise("Dumbbell Bench Press", 3, "max 12"),
                TemplateExercise("Dumbbell Chest Fly", 3, "max 12", 90, "Original is an incline fly"),
                TemplateExercise("Dumbbell Shoulder Press", 3, "max 12", 90, "Original is an Arnold press"),
                TemplateExercise("Dumbbell Overhead Extension", 3, "max 12")
            )),
            TemplateWorkout("Pull", listOf(
                TemplateExercise("Pull-Up", 3, "max 12"),
                TemplateExercise("Dumbbell Row (Single-Arm)", 3, "max 12", 90, "Original is a bent-over row"),
                TemplateExercise("Band Pull-Apart", 3, "max 12", 90, "Stands in for the reverse fly"),
                TemplateExercise("Dumbbell Shrug", 3, "max 12"),
                TemplateExercise("Dumbbell Curl", 3, "max 12")
            )),
            TemplateWorkout("Legs", listOf(
                TemplateExercise("Dumbbell Goblet Squat", 3, "max 12"),
                TemplateExercise("Dumbbell Lunges", 3, "max 12"),
                TemplateExercise("Dumbbell Romanian Deadlift", 3, "max 12", 90, "Original is a single-leg deadlift"),
                TemplateExercise("Dumbbell Calf Raise", 3, "max 12"),
                TemplateExercise("Hanging Leg Raise", 3, "max 12", 60, "The wiki does these every other workout")
            ))
        )
    )

    private val bodyweightRr = RoutineTemplate(
        id = "bwf_recommended_routine",
        title = "Bodyweight Recommended Routine (r/bodyweightfitness)",
        level = "Beginner",
        equipment = "Bodyweight, pull-up bar, dip bars or rings",
        daysPerWeek = 3,
        summary = "Full body, three times a week with a rest day between. Pick the hardest variation you can do for 3x5-8, and move to a harder one once you hit the top of the range.",
        source = "r/bodyweightfitness wiki - Recommended Routine (redditbwf.github.io mirror)",
        workouts = listOf(
            TemplateWorkout("Full Body", listOf(
                TemplateExercise("Pull-Up", 3, "5-8", 90, "Start with negatives or a band if needed. Pair with squats"),
                TemplateExercise("Bulgarian Split Squat", 3, "5-8", 90, "Squat progression. Use a harder or easier variation as needed"),
                TemplateExercise("Dip", 3, "5-8", 90, "Pair with the hinge move. Use bench dips if needed"),
                TemplateExercise("Glute Bridge", 3, "5-8", 90, "Hinge progression"),
                TemplateExercise("Inverted Row", 3, "5-8", 90, "Pair with push-ups"),
                TemplateExercise("Push-Up", 3, "5-8", 90, "Use the hardest variation you can do for 5-8"),
                TemplateExercise("Plank", 3, "8-12", 60, "Anti-extension. Holds of 10-30s. Progress when you hit 30s on all sets"),
                TemplateExercise("Side Plank", 3, "8-12", 60, "Anti-rotation"),
                TemplateExercise("Hollow Body Hold", 3, "8-12", 60, "Extension work")
            ))
        )
    )

    private val dumbbellStarter = RoutineTemplate(
        id = "total_body_dumbbell_starter",
        title = "Total-Body Dumbbell Starter",
        level = "Beginner",
        equipment = "Dumbbells",
        daysPerWeek = 3,
        summary = "Simple three-lift total-body session for weight loss and getting started. Add weight or reps each week.",
        source = "Modeled on MyFitnessPal's beginner weight-loss plan (squats, dumbbell bench, dumbbell rows). Their pages blocked me, so sets and reps are standard beginner defaults, not copied.",
        workouts = listOf(
            TemplateWorkout("Total Body", listOf(
                TemplateExercise("Bodyweight Squat", 3, "12-15", 60),
                TemplateExercise("Dumbbell Bench Press", 3, "10-12", 75),
                TemplateExercise("Dumbbell Row (Single-Arm)", 3, "10-12", 75)
            ))
        )
    )

    val all: List<RoutineTemplate> = listOf(
        basicBeginner, dumbbellStopgap, bodyweightRr, dumbbellStarter, dumbbellPpl, metallicadpaPpl
    )
}
