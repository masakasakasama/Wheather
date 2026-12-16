package com.example.weather.notification

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class NotificationOnboardingRulesTest {
    private fun step(notifications: Boolean, exact: Boolean, notificationsDismissed: Boolean = false, exactDismissed: Boolean = false) =
        NotificationOnboardingRules.step(notifications, exact, notificationsDismissed, exactDismissed)

    @Test
    fun notificationsComeFirstThenExactAlarms() {
        assertEquals(OnboardingStep.NOTIFICATIONS, step(notifications = false, exact = false))
        assertEquals(OnboardingStep.EXACT_ALARM, step(notifications = true, exact = false))
        assertNull(step(notifications = true, exact = true))
    }

    @Test
    fun dismissedStepsAreNotShownAgain() {
        // Declining notifications ends the onboarding: exact alarms are useless without them.
        assertNull(step(notifications = false, exact = false, notificationsDismissed = true))
        assertNull(step(notifications = true, exact = false, exactDismissed = true))
        assertEquals(OnboardingStep.EXACT_ALARM, step(notifications = true, exact = false, notificationsDismissed = true))
    }

    @Test
    fun deniedTwiceGoesToAppSettings() {
        assertEquals(NotificationRequest.SYSTEM_PROMPT, NotificationOnboardingRules.notificationRequest(33, askedBefore = false, showRationale = false))
        assertEquals(NotificationRequest.SYSTEM_PROMPT, NotificationOnboardingRules.notificationRequest(34, askedBefore = true, showRationale = true))
        assertEquals(NotificationRequest.APP_SETTINGS, NotificationOnboardingRules.notificationRequest(34, askedBefore = true, showRationale = false))
        // Android 12 and older: no runtime permission, notifications were turned off in settings.
        assertEquals(NotificationRequest.APP_SETTINGS, NotificationOnboardingRules.notificationRequest(31, askedBefore = false, showRationale = false))
    }
}
