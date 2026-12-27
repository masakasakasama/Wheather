package com.example.weather.ui

import com.example.weather.data.model.PresetLocations
import com.example.weather.data.model.WeatherLocation
import kotlin.test.Test
import kotlin.test.assertEquals

class ViewModelMessagesTest {
    private val device = WeatherLocation("現在地", 35.69, 139.69, "JP")
    private val pinned = WeatherLocation("大阪", 34.69, 135.50, "JP")
    private val permission = "位置情報の許可が必要です。"
    private val noFix = "現在地を取得できませんでした。位置情報の設定を確認して再試行してください。"

    @Test
    fun locationUnavailableSaysWhatStaysOnScreen() {
        val initial = "初期地点の${PresetLocations.first().name}を表示します。"
        for ((needsPermission, reason) in listOf(true to permission, false to noFix)) {
            assertEquals(reason + initial, locationUnavailableMessage(needsPermission, null))
            assertEquals(reason, locationUnavailableMessage(needsPermission, device))
            assertEquals(reason + "大阪のまま表示します。", locationUnavailableMessage(needsPermission, pinned))
        }
    }

    @Test
    fun searchResultCountsOrExplains() {
        assertEquals("「ベルリ」は見つかりません。綴りや言語を変えてください", locationSearchResultMessage("ベルリ", 0, false))
        assertEquals("「ベルリ」は見つかりません。綴りや言語を変えてください", locationSearchResultMessage("ベルリ", 0, true))
        assertEquals("「ベルリ」に一致する地名がないため、近い綴りの候補を表示しています", locationSearchResultMessage("ベルリ", 2, true))
        assertEquals("3件見つかりました", locationSearchResultMessage("ベルリン", 3, false))
    }

    @Test
    fun refreshFailureKeepsTheErrorText() {
        assertEquals(
            "更新できませんでした。最後に成功したこの地点のデータを表示します。timeout",
            refreshFailureMessage(hasSnapshot = true, error = "timeout"),
        )
        assertEquals("この地点の天気を取得できませんでした。", refreshFailureMessage(hasSnapshot = false, error = null))
    }
}
