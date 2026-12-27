package com.example.weather.data.model

import kotlinx.serialization.Serializable

@Serializable
data class NotificationSettings(
    val rainNotificationsEnabled: Boolean = true,
    val disasterNotificationsEnabled: Boolean = true,
    val rainLookAheadHours: Int = 3,
    val rainProbabilityThreshold: Int = 60,
    val rainAmountThresholdMm: Double = 0.2,
)
