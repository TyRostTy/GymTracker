package com.gymtracker.ui.navigation

sealed class Screen(val route: String) {
    object Home : Screen("home")
    object Plans : Screen("plans")
    object PlanDetail : Screen("plans/{planId}") {
        fun createRoute(planId: Long) = "plans/$planId"
    }
    object AddPlan : Screen("plans/new")
    object Templates : Screen("plans/templates")
    object EditPlan : Screen("plans/{planId}/edit") {
        fun createRoute(planId: Long) = "plans/$planId/edit"
    }
    object ExercisePicker : Screen("exercise_picker/{planId}") {
        fun createRoute(planId: Long) = "exercise_picker/$planId"
    }
    object Sessions : Screen("sessions")
    object ActiveSession : Screen("session/active/{sessionId}") {
        fun createRoute(sessionId: Long) = "session/active/$sessionId"
    }
    object QuickSession : Screen("session/quick")
    object SessionDetail : Screen("session/{sessionId}") {
        fun createRoute(sessionId: Long) = "session/$sessionId"
    }
    object Weight : Screen("weight")
    object Timer : Screen("timer")
    object Analytics : Screen("analytics")
    object Settings : Screen("settings")
    object Equipment : Screen("settings/equipment")
    object Preferences : Screen("settings/preferences")
    object Progress : Screen("progress/{exerciseId}") {
        fun createRoute(exerciseId: Long) = "progress/$exerciseId"
    }
    object ProgressList : Screen("progress")
}
