package com.example.weather.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import com.example.weather.data.model.AppUpdateInfo

@Composable
internal fun UpdateDialog(
    updateInfo: AppUpdateInfo,
    isDownloading: Boolean,
    onInstall: () -> Unit,
    onOpenInBrowser: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("アップデートがあります") },
        text = {
            Text(
                if (isDownloading) {
                    "version ${updateInfo.versionName} をダウンロードしています。"
                } else {
                    "新しい version ${updateInfo.versionName} をインストールできます。初回だけ「この提供元のアプリを許可」が必要な場合があります。"
                },
            )
        },
        confirmButton = {
            Row {
                TextButton(onClick = onOpenInBrowser, enabled = !isDownloading) {
                    Text("ブラウザで開く")
                }
                TextButton(onClick = onInstall, enabled = !isDownloading) {
                    Text(if (isDownloading) "準備中" else "更新する")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isDownloading) {
                Text("あとで")
            }
        },
    )
}
