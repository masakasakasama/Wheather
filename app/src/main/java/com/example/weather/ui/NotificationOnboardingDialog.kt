package com.example.weather.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.weather.notification.OnboardingStep

/** Explains the wake-up umbrella alert before asking for the permission it needs. */
@Composable
fun NotificationOnboardingDialog(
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
