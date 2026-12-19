package com.gymtracker.backup

import android.content.Context
import android.content.Intent
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import com.gymtracker.data.database.AppDatabase
import com.gymtracker.data.database.DATABASE_FILE_NAME
import com.gymtracker.data.database.DATABASE_VERSION
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Saves and restores the whole app database (workouts, plans, weight, profile, equipment) as one file. */
object BackupManager {

    fun suggestedFileName(): String =
        "GymTracker-backup-${SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())}.db"

    suspend fun export(context: Context, destination: Uri): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            // Flush any write-ahead-log data into the main file so the copy is complete.
            AppDatabase.getDatabase(context).openHelper.writableDatabase
                .query("PRAGMA wal_checkpoint(FULL)").use { it.moveToFirst() }
            val source = context.getDatabasePath(DATABASE_FILE_NAME)
            val out = context.contentResolver.openOutputStream(destination, "w")
                ?: error("Could not open the destination file.")
            out.use { stream -> source.inputStream().use { it.copyTo(stream) } }
            Unit
        }
    }

    /**
     * Checks the chosen file is a GymTracker backup this version can read, then replaces the
     * current database with it and restarts the app. Your current data is kept as a safety copy
     * inside the app until the next restore.
     */
    suspend fun restore(context: Context, source: Uri): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val temp = File(context.cacheDir, "restore-candidate.db")
            context.contentResolver.openInputStream(source)?.use { input ->
                temp.outputStream().use { input.copyTo(it) }
            } ?: error("Could not read the selected file.")

            validate(temp)

            val dbFile = context.getDatabasePath(DATABASE_FILE_NAME)
            val safety = File(context.filesDir, "pre-restore-backup.db")
            AppDatabase.getDatabase(context).openHelper.writableDatabase
                .query("PRAGMA wal_checkpoint(FULL)").use { it.moveToFirst() }
            dbFile.copyTo(safety, overwrite = true)

            AppDatabase.getDatabase(context).close()
            File(dbFile.path + "-wal").delete()
            File(dbFile.path + "-shm").delete()
            temp.copyTo(dbFile, overwrite = true)
            temp.delete()
            Unit
        }.also { result ->
            if (result.isSuccess) restartApp(context)
        }
    }

    private fun validate(file: File) {
        val db = try {
            SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY)
        } catch (e: Exception) {
            error("That file isn't a valid GymTracker backup.")
        }
        db.use {
            val tables = mutableSetOf<String>()
            it.rawQuery("SELECT name FROM sqlite_master WHERE type='table'", null).use { c ->
                while (c.moveToNext()) tables += c.getString(0)
            }
            val required = setOf("workout_sessions", "session_sets", "workout_plans", "user_profile")
            if (!tables.containsAll(required)) error("That file isn't a GymTracker backup.")
            if (it.version > DATABASE_VERSION) {
                error("That backup is from a newer version of GymTracker. Update the app first.")
            }
        }
    }

    private fun restartApp(context: Context) {
        val intent = context.packageManager.getLaunchIntentForPackage(context.packageName)
            ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        if (intent != null) context.startActivity(intent)
        android.os.Process.killProcess(android.os.Process.myPid())
    }
}
