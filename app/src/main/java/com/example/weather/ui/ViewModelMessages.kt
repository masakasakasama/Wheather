package com.example.weather.ui

import com.example.weather.data.model.PresetLocations
import com.example.weather.data.model.WeatherLocation
import com.example.weather.data.model.isDeviceLocation

/** [previous] is the place that stays on screen; null when nothing has been stored yet. */
internal fun locationUnavailableMessage(needsPermission: Boolean, previous: WeatherLocation?): String {
    val reason = if (needsPermission) {
        "位置情報の許可が必要です。"
    } else {
        "現在地を取得できませんでした。位置情報の設定を確認して再試行してください。"
    }
    return when {
        previous == null -> reason + "初期地点の${PresetLocations.first().name}を表示します。"
        previous.isDeviceLocation() -> reason
        else -> reason + "${previous.name}のまま表示します。"
    }
}

internal fun locationSearchResultMessage(query: String, count: Int, isSuggestion: Boolean): String = when {
    count == 0 -> "「$query」は見つかりません。綴りや言語を変えてください"
    isSuggestion -> "「$query」に一致する地名がないため、近い綴りの候補を表示しています"
    else -> "${count}件見つかりました"
}

internal fun refreshFailureMessage(hasSnapshot: Boolean, error: String?): String {
    val message = if (hasSnapshot) {
        "更新できませんでした。最後に成功したこの地点のデータを表示します。"
    } else {
        "この地点の天気を取得できませんでした。"
    }
    return message + error.orEmpty()
}
