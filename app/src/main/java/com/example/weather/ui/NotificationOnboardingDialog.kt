package com.example.weather.ui

import android.Manifest
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.weather.notification.NotificationOnboarding
import com.example.weather.notification.NotificationRequest
import com.example.weather.notification.OnboardingStep

/** Owns the onboarding steps and shows the next one once [ready]. */
@Composable
internal fun NotificationOnboardingHost(ready: Boolean) {
    val context = LocalContext.current
    val activity = checkNotNull(LocalActivity.current)
    val lifecycleOwner = LocalLifecycleOwner.current
    val onboarding = remember { NotificationOnboarding(context.applicationContext) }
    var onboardingStep by remember { mutableStateOf(onboarding.currentStep()) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            // Back from system settings or the permission prompt: re-read the state.
            if (event == Lifecycle.Event.ON_RESUME) onboardingStep = onboarding.currentStep()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val notificationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { onboardingStep = onboarding.currentStep() }

    val step = onboardingStep
    if (!ready || step == null) return
    NotificationOnboardingDialog(
        step = step,
        onAllow = {
            // One answer per step: if the user then declines, don't ask again.
            onboarding.dismiss(step)
            onboardingStep = onboarding.currentStep()
            when (step) {
                OnboardingStep.NOTIFICATIONS -> when (onboarding.notificationRequest(activity)) {
                    NotificationRequest.SYSTEM_PROMPT -> {
                        onboarding.markNotificationsAsked()
                        notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                    NotificationRequest.APP_SETTINGS ->
                        runCatching { activity.startActivity(onboarding.appNotificationSettingsIntent()) }
                }
                OnboardingStep.EXACT_ALARM ->
                    onboarding.exactAlarmSettingsIntent()?.let { runCatching { activity.startActivity(it) } }
            }
        },
        onLater = {
            onboarding.dismiss(step)
            onboardingStep = onboarding.currentStep()
        },
    )
}

/** Explains the wake-up umbrella alert before asking for the permission it needs. */
@Composable
private fun NotificationOnboardingDialog(
    step: OnboardingStep,
    onAllow: () -> Unit,
    onLater: () -> Unit,
) {
    val (title, body, allow) = when (step) {
        OnboardingStep.NOTIFICATIONS -> Triple(
            "朝の傘通知",
            "アラームが鳴った5分後に、その日が雨・雪・雷雨なら「今日は雨。傘を持っていって」とお知らせします。\n" +
                "晴れ・曇りの日、アラームを設定していない日、予報を取得できなかったときは通知しません。\n" +
                "雨の接近や重要な気象情報の通知にも使います。",
            "通知を許可",
        )
        OnboardingStep.EXACT_ALARM -> Triple(
            "時間どおりに届ける",
            "「アラームとリマインダー」を許可すると、アラームの5分後ちょうどに傘通知が届きます。\n" +
                "許可しない場合も通知はしますが、省電力のため数分〜十数分遅れることがあります。",
            "設定を開く",
        )
    }
    AlertDialog(
        onDismissRequest = onLater,
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(body, fontSize = 14.sp, lineHeight = 21.sp)
                if (step == OnboardingStep.NOTIFICATIONS) {
                    Text("設定の「雨の接近通知」をオフにすると傘通知も止まります。", fontSize = 12.sp)
                }
            }
        },
        confirmButton = { TextButton(onClick = onAllow) { Text(allow) } },
        dismissButton = { TextButton(onClick = onLater) { Text("あとで") } },
    )
}
