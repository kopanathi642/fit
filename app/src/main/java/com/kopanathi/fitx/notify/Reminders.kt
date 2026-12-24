package com.kopanathi.fitx.notify

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.kopanathi.fitx.FitxApp
import com.kopanathi.fitx.MainActivity
import com.kopanathi.fitx.R
import com.kopanathi.fitx.core.Planner
import com.kopanathi.fitx.core.Profile
import com.kopanathi.fitx.core.Streaks
import com.kopanathi.fitx.data.Settings
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.concurrent.TimeUnit

/** Reminders on training days only, and only while the workout is still open. */
object Reminders {
    const val CHANNEL = "training"
    private const val WORK = "training_reminder"

    fun allowed(c: Context) = Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(
            c,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED

    fun channel(c: Context) {
        if (Build.VERSION.SDK_INT >= 26) c.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, "Training reminders", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "One reminder on your training days"
            }
        )
    }

    fun nextTime(p: Profile, minuteOfDay: Int, now: LocalDateTime): LocalDateTime {
        val at = LocalTime.of((minuteOfDay / 60).coerceIn(0, 23), minuteOfDay % 60)
        var d: LocalDate = now.toLocalDate()
        while (!(Planner.isTraining(p, d) && d.atTime(at).isAfter(now))) d = d.plusDays(1)
        return d.atTime(at)
    }

    fun plan(c: Context, p: Profile?, s: Settings) {
        val wm = WorkManager.getInstance(c)
        if (!s.remind || p == null) {
            wm.cancelUniqueWork(WORK)
            return
        }
        val wait = Duration.between(LocalDateTime.now(), nextTime(p, s.remindAt, LocalDateTime.now()))
        wm.enqueueUniqueWork(
            WORK,
            ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<ReminderWork>().setInitialDelay(wait.toMillis(), TimeUnit.MILLISECONDS).build()
        )
    }
}

class ReminderWork(c: Context, w: WorkerParameters) : CoroutineWorker(c, w) {
    override suspend fun doWork(): Result {
        val app = applicationContext as FitxApp
        val st = app.loaded()
        val p = st.profile ?: return Result.success()
        val today = LocalDate.now()
        val streak = Streaks.of(st.sessions, st.schedule, today, LocalTime.now().hour)
        if (st.settings.remind &&
            Planner.isTraining(
                p,
                today
            ) &&
            !streak.doneToday &&
            Reminders.allowed(applicationContext)
        ) {
            val open = PendingIntent.getActivity(
                applicationContext,
                0,
                Intent(applicationContext, MainActivity::class.java).setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            val text = if (streak.current >
                0
            ) "Your streak is at ${streak.current}. Today's workout keeps it going." else "Your workout for today is ready."
            val n = NotificationCompat.Builder(
                applicationContext,
                Reminders.CHANNEL
            ).setSmallIcon(
                R.drawable.ic_notify
            ).setContentTitle(
                "${Planner.splitFor(p, today).title.substringBefore(":")}, about ${p.minutes} minutes"
            ).setContentText(text).setContentIntent(open).setAutoCancel(true).setColor(0xFFB4F656.toInt()).build()
            try {
                NotificationManagerCompat.from(applicationContext).notify(7, n)
            } catch (_: SecurityException) { }
        }
        Reminders.plan(applicationContext, p, st.settings)
        return Result.success()
    }
}
