package com.gymtracker.data.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.gymtracker.data.dao.*
import com.gymtracker.data.model.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Bump this together with a new Migration whenever the schema changes. */
const val DATABASE_VERSION = 5
const val DATABASE_FILE_NAME = "gymtracker.db"

@Database(
    entities = [
        Equipment::class, Exercise::class, WorkoutPlan::class, PlanExercise::class,
        WorkoutSession::class, SessionSet::class, WeightEntry::class, UserProfile::class
    ],
    version = DATABASE_VERSION,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun equipmentDao(): EquipmentDao
    abstract fun exerciseDao(): ExerciseDao
    abstract fun workoutPlanDao(): WorkoutPlanDao
    abstract fun sessionDao(): SessionDao
    abstract fun weightDao(): WeightDao
    abstract fun userProfileDao(): UserProfileDao

    companion object {
        @Volatile private var INSTANCE: AppDatabase? = null

        // Removes the nutrition feature: drops its tables and rebuilds user_profile without nutrition columns.
        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                listOf("food_items", "recipes", "recipe_ingredients", "calorie_entries",
                    "meal_plans", "meal_plan_entries").forEach { db.execSQL("DROP TABLE IF EXISTS $it") }
                db.execSQL("""CREATE TABLE user_profile_new (
                    id INTEGER PRIMARY KEY NOT NULL, name TEXT NOT NULL, weightUnit TEXT NOT NULL,
                    weightGoal REAL NOT NULL, heightFeet INTEGER NOT NULL, heightInches INTEGER NOT NULL,
                    preferredRestSeconds INTEGER NOT NULL, preferenceNotes TEXT NOT NULL)""")
                db.execSQL("""INSERT INTO user_profile_new
                    SELECT id, name, weightUnit, weightGoal, heightFeet, heightInches,
                    preferredRestSeconds, preferenceNotes FROM user_profile""")
                db.execSQL("DROP TABLE user_profile")
                db.execSQL("ALTER TABLE user_profile_new RENAME TO user_profile")
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE user_profile ADD COLUMN proteinGoalG INTEGER NOT NULL DEFAULT 150")
                db.execSQL("ALTER TABLE user_profile ADD COLUMN carbsGoalG INTEGER NOT NULL DEFAULT 200")
                db.execSQL("ALTER TABLE user_profile ADD COLUMN fatGoalG INTEGER NOT NULL DEFAULT 65")
                db.execSQL("ALTER TABLE user_profile ADD COLUMN nutritionTabOrder TEXT NOT NULL DEFAULT '0,1,2'")
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE user_profile ADD COLUMN dailyCalorieGoal INTEGER NOT NULL DEFAULT 2000")
                db.execSQL("""CREATE TABLE IF NOT EXISTS food_items (
                    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    name TEXT NOT NULL, calories REAL NOT NULL,
                    protein REAL NOT NULL DEFAULT 0, carbs REAL NOT NULL DEFAULT 0,
                    fat REAL NOT NULL DEFAULT 0, servingSize REAL NOT NULL DEFAULT 1,
                    servingUnit TEXT NOT NULL DEFAULT 'serving', isCustom INTEGER NOT NULL DEFAULT 1)""")
                db.execSQL("""CREATE TABLE IF NOT EXISTS recipes (
                    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    name TEXT NOT NULL, description TEXT NOT NULL DEFAULT '',
                    servings INTEGER NOT NULL DEFAULT 1,
                    caloriesPerServing REAL NOT NULL DEFAULT 0, proteinPerServing REAL NOT NULL DEFAULT 0,
                    carbsPerServing REAL NOT NULL DEFAULT 0, fatPerServing REAL NOT NULL DEFAULT 0)""")
                db.execSQL("""CREATE TABLE IF NOT EXISTS recipe_ingredients (
                    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    recipeId INTEGER NOT NULL, foodItemId INTEGER NOT NULL DEFAULT 0,
                    foodItemName TEXT NOT NULL, quantity REAL NOT NULL DEFAULT 1,
                    unit TEXT NOT NULL DEFAULT 'serving', calories REAL NOT NULL,
                    protein REAL NOT NULL DEFAULT 0, carbs REAL NOT NULL DEFAULT 0,
                    fat REAL NOT NULL DEFAULT 0)""")
                db.execSQL("""CREATE TABLE IF NOT EXISTS calorie_entries (
                    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    date INTEGER NOT NULL, mealType TEXT NOT NULL, name TEXT NOT NULL,
                    calories REAL NOT NULL, protein REAL NOT NULL DEFAULT 0,
                    carbs REAL NOT NULL DEFAULT 0, fat REAL NOT NULL DEFAULT 0,
                    servings REAL NOT NULL DEFAULT 1, recipeId INTEGER, foodItemId INTEGER)""")
                db.execSQL("""CREATE TABLE IF NOT EXISTS meal_plans (
                    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    name TEXT NOT NULL, createdAt INTEGER NOT NULL)""")
                db.execSQL("""CREATE TABLE IF NOT EXISTS meal_plan_entries (
                    id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    mealPlanId INTEGER NOT NULL, dayOfWeek INTEGER NOT NULL,
                    mealType TEXT NOT NULL, recipeId INTEGER, name TEXT NOT NULL,
                    calories REAL NOT NULL, servings REAL NOT NULL DEFAULT 1)""")
            }
        }

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE exercises ADD COLUMN movementPattern TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE exercises ADD COLUMN movementCategory TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE user_profile ADD COLUMN heightFeet INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE user_profile ADD COLUMN heightInches INTEGER NOT NULL DEFAULT 0")
            }
        }

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                Room.databaseBuilder(context, AppDatabase::class.java, DATABASE_FILE_NAME)
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
                    .addCallback(object : Callback() {
                        override fun onCreate(db: SupportSQLiteDatabase) {
                            super.onCreate(db)
                            CoroutineScope(Dispatchers.IO).launch {
                                INSTANCE?.let { database ->
                                    database.userProfileDao().insert(UserProfile())
                                    database.exerciseDao().insertAll(defaultExercises())
                                }
                            }
                        }
                    })
                    .build()
                    .also { INSTANCE = it }
            }
        }

        private fun ex(
            name: String, category: String, equipment: String, muscles: String,
            pattern: String, mvCat: String
        ) = Exercise(
            name = name, category = category, equipmentType = equipment,
            muscleGroups = muscles, movementPattern = pattern, movementCategory = mvCat
        )

        private val BW = EquipmentType.BODYWEIGHT
        private val BB = EquipmentType.BARBELL
        private val DB = EquipmentType.DUMBBELL
        private val KB = EquipmentType.KETTLEBELL
        private val MA = EquipmentType.MACHINE
        private val CA = EquipmentType.CABLE
        private val BA = EquipmentType.BAND
        private val STR = ExerciseCategory.STRENGTH
        private val CAL = ExerciseCategory.CALISTHENICS
        private val PH = MovementPattern.PUSH
        private val PL = MovementPattern.PULL
        private val SQ = MovementPattern.SQUAT
        private val HI = MovementPattern.HINGE
        private val CO = MovementPattern.CORE
        private val FB = MovementPattern.FULL_BODY
        private val CMP = MovementCategory.COMPOUND
        private val ISO = MovementCategory.ISOLATED

        fun defaultExercises(): List<Exercise> = listOf(
            // ── Calisthenics ──────────────────────────────────────────────────────────
            ex("Push-Up", CAL, BW, "Chest, Triceps, Shoulders", PH, CMP),
            ex("Wide Push-Up", CAL, BW, "Chest, Shoulders", PH, CMP),
            ex("Diamond Push-Up", CAL, BW, "Triceps, Chest", PH, CMP),
            ex("Pike Push-Up", CAL, BW, "Shoulders, Triceps", PH, CMP),
            ex("Archer Push-Up", CAL, BW, "Chest, Triceps, Shoulders", PH, CMP),
            ex("Pull-Up", CAL, BW, "Back, Biceps", PL, CMP),
            ex("Chin-Up", CAL, BW, "Biceps, Back", PL, CMP),
            ex("Wide-Grip Pull-Up", CAL, BW, "Back, Biceps", PL, CMP),
            ex("Neutral-Grip Pull-Up", CAL, BW, "Back, Biceps", PL, CMP),
            ex("Dip", CAL, BW, "Triceps, Chest, Shoulders", PH, CMP),
            ex("Bodyweight Squat", CAL, BW, "Quads, Glutes, Legs", SQ, CMP),
            ex("Jump Squat", CAL, BW, "Quads, Glutes, Legs", SQ, CMP),
            ex("Lunge", CAL, BW, "Quads, Glutes, Legs", SQ, CMP),
            ex("Reverse Lunge", CAL, BW, "Quads, Glutes, Legs", SQ, CMP),
            ex("Bulgarian Split Squat", CAL, BW, "Quads, Glutes, Legs", SQ, CMP),
            ex("Pistol Squat", CAL, BW, "Quads, Glutes, Legs", SQ, CMP),
            ex("Step-Up", CAL, BW, "Quads, Glutes, Legs", SQ, CMP),
            ex("Glute Bridge", CAL, BW, "Glutes, Hamstrings", HI, ISO),
            ex("Hip Thrust (Bodyweight)", CAL, BW, "Glutes, Hamstrings", HI, ISO),
            ex("Burpee", CAL, BW, "Full Body", FB, CMP),
            ex("Mountain Climber", CAL, BW, "Core, Legs", CO, CMP),
            ex("Plank", CAL, BW, "Core", CO, ISO),
            ex("Side Plank", CAL, BW, "Core", CO, ISO),
            ex("Hollow Body Hold", CAL, BW, "Core", CO, ISO),
            ex("L-Sit", CAL, BW, "Core, Triceps", CO, ISO),
            ex("Leg Raise", CAL, BW, "Core", CO, ISO),
            ex("Hanging Leg Raise", CAL, BW, "Core", CO, ISO),
            ex("Crunch", CAL, BW, "Core", CO, ISO),
            ex("Bicycle Crunch", CAL, BW, "Core", CO, ISO),
            ex("Sit-Up", CAL, BW, "Core", CO, ISO),
            ex("V-Up", CAL, BW, "Core", CO, ISO),
            ex("Handstand Push-Up", CAL, BW, "Shoulders, Triceps", PH, CMP),
            ex("Wall Handstand Push-Up", CAL, BW, "Shoulders, Triceps", PH, CMP),
            ex("Muscle-Up", CAL, BW, "Back, Chest, Triceps", PL, CMP),
            ex("Inverted Row", CAL, BW, "Back, Biceps", PL, CMP),
            ex("Nordic Curl", CAL, BW, "Hamstrings", HI, ISO),
            ex("Bear Crawl", CAL, BW, "Full Body, Core", FB, CMP),
            ex("Box Jump", CAL, BW, "Quads, Glutes, Legs", SQ, CMP),
            ex("Calf Raise (Bodyweight)", CAL, BW, "Calves", SQ, ISO),
            // ── Barbell ───────────────────────────────────────────────────────────────
            ex("Barbell Back Squat", STR, BB, "Quads, Glutes, Legs", SQ, CMP),
            ex("Barbell Front Squat", STR, BB, "Quads, Glutes, Legs", SQ, CMP),
            ex("Barbell Deadlift", STR, BB, "Back, Hamstrings, Glutes", HI, CMP),
            ex("Romanian Deadlift (Barbell)", STR, BB, "Hamstrings, Glutes", HI, CMP),
            ex("Sumo Deadlift", STR, BB, "Legs, Glutes, Back", HI, CMP),
            ex("Barbell Bench Press", STR, BB, "Chest, Triceps, Shoulders", PH, CMP),
            ex("Incline Barbell Bench Press", STR, BB, "Chest, Shoulders, Triceps", PH, CMP),
            ex("Decline Barbell Bench Press", STR, BB, "Chest, Triceps", PH, CMP),
            ex("Barbell Overhead Press", STR, BB, "Shoulders, Triceps", PH, CMP),
            ex("Barbell Bent-Over Row", STR, BB, "Back, Biceps", PL, CMP),
            ex("Pendlay Row", STR, BB, "Back, Biceps", PL, CMP),
            ex("Barbell Hip Thrust", STR, BB, "Glutes, Hamstrings", HI, CMP),
            ex("Barbell Curl", STR, BB, "Biceps", PL, ISO),
            ex("Skull Crusher", STR, BB, "Triceps", PH, ISO),
            ex("Barbell Good Morning", STR, BB, "Hamstrings, Back, Glutes", HI, CMP),
            ex("Barbell Shrug", STR, BB, "Traps", PL, ISO),
            // ── Dumbbell ──────────────────────────────────────────────────────────────
            ex("Dumbbell Bench Press", STR, DB, "Chest, Triceps", PH, CMP),
            ex("Incline Dumbbell Press", STR, DB, "Chest, Shoulders, Triceps", PH, CMP),
            ex("Decline Dumbbell Press", STR, DB, "Chest, Triceps", PH, CMP),
            ex("Dumbbell Chest Fly", STR, DB, "Chest", PH, ISO),
            ex("Dumbbell Shoulder Press", STR, DB, "Shoulders, Triceps", PH, CMP),
            ex("Dumbbell Lateral Raise", STR, DB, "Shoulders", PH, ISO),
            ex("Dumbbell Front Raise", STR, DB, "Shoulders", PH, ISO),
            ex("Dumbbell Row (Single-Arm)", STR, DB, "Back, Biceps", PL, CMP),
            ex("Dumbbell Romanian Deadlift", STR, DB, "Hamstrings, Glutes", HI, CMP),
            ex("Dumbbell Goblet Squat", STR, DB, "Quads, Glutes, Legs", SQ, CMP),
            ex("Dumbbell Lunges", STR, DB, "Quads, Glutes, Legs", SQ, CMP),
            ex("Dumbbell Step-Up", STR, DB, "Quads, Glutes, Legs", SQ, CMP),
            ex("Dumbbell Curl", STR, DB, "Biceps", PL, ISO),
            ex("Hammer Curl", STR, DB, "Biceps, Forearms", PL, ISO),
            ex("Concentration Curl", STR, DB, "Biceps", PL, ISO),
            ex("Dumbbell Tricep Kickback", STR, DB, "Triceps", PH, ISO),
            ex("Dumbbell Overhead Extension", STR, DB, "Triceps", PH, ISO),
            ex("Dumbbell Shrug", STR, DB, "Traps", PL, ISO),
            ex("Dumbbell Hip Thrust", STR, DB, "Glutes, Hamstrings", HI, CMP),
            ex("Dumbbell Calf Raise", STR, DB, "Calves", SQ, ISO),
            // ── Machine / Cable ───────────────────────────────────────────────────────
            ex("Lat Pulldown", STR, MA, "Back, Biceps", PL, CMP),
            ex("Seated Cable Row", STR, CA, "Back, Biceps", PL, CMP),
            ex("Cable Chest Fly", STR, CA, "Chest", PH, ISO),
            ex("Cable Lateral Raise", STR, CA, "Shoulders", PH, ISO),
            ex("Cable Bicep Curl", STR, CA, "Biceps", PL, ISO),
            ex("Cable Tricep Pushdown", STR, CA, "Triceps", PH, ISO),
            ex("Cable Overhead Tricep Extension", STR, CA, "Triceps", PH, ISO),
            ex("Cable Crunch", STR, CA, "Core", CO, ISO),
            ex("Leg Press", STR, MA, "Quads, Glutes, Legs", SQ, CMP),
            ex("Leg Extension", STR, MA, "Quads", SQ, ISO),
            ex("Leg Curl", STR, MA, "Hamstrings", HI, ISO),
            ex("Chest Press Machine", STR, MA, "Chest, Triceps", PH, CMP),
            ex("Shoulder Press Machine", STR, MA, "Shoulders", PH, CMP),
            ex("Pec Deck / Machine Fly", STR, MA, "Chest", PH, ISO),
            // ── Kettlebell ────────────────────────────────────────────────────────────
            ex("Kettlebell Swing", STR, KB, "Glutes, Hamstrings, Back", HI, CMP),
            ex("Kettlebell Goblet Squat", STR, KB, "Quads, Glutes, Legs", SQ, CMP),
            ex("Turkish Get-Up", STR, KB, "Full Body", FB, CMP),
            ex("Kettlebell Clean and Press", STR, KB, "Shoulders, Legs, Back", FB, CMP),
            ex("Kettlebell Snatch", STR, KB, "Full Body", FB, CMP),
            ex("Kettlebell Row", STR, KB, "Back, Biceps", PL, CMP),
            // ── Resistance Band ───────────────────────────────────────────────────────
            ex("Band Pull-Apart", STR, BA, "Back, Shoulders", PL, ISO),
            ex("Banded Squat", STR, BA, "Quads, Glutes, Legs", SQ, CMP),
            ex("Banded Hip Thrust", STR, BA, "Glutes", HI, CMP),
            ex("Banded Lateral Walk", STR, BA, "Glutes, Legs", SQ, ISO),
            ex("Band Curl", STR, BA, "Biceps", PL, ISO),
            ex("Band Tricep Pushdown", STR, BA, "Triceps", PH, ISO),
            ex("Band Face Pull", STR, BA, "Shoulders, Back", PL, CMP)
        )
    }
}
