package com.example.weather.notification

import android.app.Activity
import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat

/** Which explanation the umbrella-alert onboarding shows next, if any. */
enum class OnboardingStep { NOTIFICATIONS, EXACT_ALARM }

/** What tapping "許可" does on the notification step. */
enum class NotificationRequest { SYSTEM_PROMPT, APP_SETTINGS }

internal object NotificationOnboardingRules {
    /**
     * Notifications come first (without them nothing is shown). Exact alarms are only
     * offered once notifications work, so the alert arrives at alarm + 5 min instead of
     * whenever the OS batches an inexact alarm. Each step is skipped once dismissed.
     */
    fun step(
        notificationsEnabled: Boolean,
        exactAlarmAllowed: Boolean,
        notificationsDismissed: Boolean,
        exactAlarmDismissed: Boolean,
    ): OnboardingStep? = when {
        !notificationsEnabled -> if (notificationsDismissed) null else OnboardingStep.NOTIFICATIONS
        !exactAlarmAllowed && !exactAlarmDismissed -> OnboardingStep.EXACT_ALARM
        else -> null
    }

    /**
     * Android 13+ shows the system prompt until the user has denied it twice; after that
     * (asked before and no rationale) only the app's notification settings can turn it on.
     * Older versions have no runtime permission, so notifications were switched off in settings.
     */
    fun notificationRequest(sdk: Int, askedBefore: Boolean, showRationale: Boolean): NotificationRequest = when {
        sdk < Build.VERSION_CODES.TIRAMISU -> NotificationRequest.APP_SETTINGS
        !askedBefore || showRationale -> NotificationRequest.SYSTEM_PROMPT
        else -> NotificationRequest.APP_SETTINGS
    }
}

/** Device state and remembered answers for the onboarding. */
class NotificationOnboarding(private val context: Context) {
    private val prefs = context.getSharedPreferences("notification_onboarding", Context.MODE_PRIVATE)

    fun currentStep(): OnboardingStep? = NotificationOnboardingRules.step(
        notificationsEnabled = NotificationManagerCompat.from(context).areNotificationsEnabled(),
        exactAlarmAllowed = exactAlarmAllowed(),
        notificationsDismissed = prefs.getBoolean(NOTIFICATIONS_DISMISSED, false),
        exactAlarmDismissed = prefs.getBoolean(EXACT_DISMISSED, false),
    )

    fun notificationRequest(activity: Activity): NotificationRequest {
        val showRationale = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            activity.shouldShowRequestPermissionRationale(android.Manifest.permission.POST_NOTIFICATIONS)
        return NotificationOnboardingRules.notificationRequest(
            Build.VERSION.SDK_INT,
            askedBefore = prefs.getBoolean(NOTIFICATIONS_ASKED, false),
            showRationale = showRationale,
        )
    }

    fun markNotificationsAsked() = prefs.edit().putBoolean(NOTIFICATIONS_ASKED, true).apply()

    fun dismiss(step: OnboardingStep) = prefs.edit().putBoolean(
        if (step == OnboardingStep.NOTIFICATIONS) NOTIFICATIONS_DISMISSED else EXACT_DISMISSED,
        true,
    ).apply()

    fun appNotificationSettingsIntent(): Intent =
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)

    fun exactAlarmSettingsIntent(): Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}"))
    } else {
        null
    }

    private fun exactAlarmAllowed(): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
        context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

    private companion object {
        const val NOTIFICATIONS_ASKED = "notifications_asked"
        const val NOTIFICATIONS_DISMISSED = "notifications_dismissed"
        const val EXACT_DISMISSED = "exact_alarm_dismissed"
    }
}
