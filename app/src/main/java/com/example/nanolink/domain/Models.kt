package com.example.nanolink.domain

import java.time.Duration
import java.time.Instant

data class SyncSettings(
    val enabled: Boolean = false,
    val morningOnly: Boolean = false,
    val leadMinutes: Int = 30,
    val startBrightness: Int = 1,
    val targetBrightness: Int = 60,
    val revision: Long = 0,
)

data class ControllerIdentity(
    val id: String,
    val name: String,
    val model: String,
    val firmware: String,
)

data class PairedController(
    val host: String,
    val identity: ControllerIdentity,
    val port: Int = 16021,
)

data class ControllerCredentials(val controller: PairedController, val token: String) {
    override fun toString(): String = "ControllerCredentials(controller=$controller)"
}

data class DiscoveredController(val host: String, val name: String, val port: Int = 16021)

data class Occurrence(val alarmAt: Instant, val revision: Long)

data class PlannedStart(
    val occurrence: Occurrence,
    val startAt: Instant,
    val duration: Duration,
    val startBrightness: Int,
    val targetBrightness: Int,
)

enum class PlanStatus { DISABLED, NO_ALARM, FILTERED, EXPIRED, READY }

data class PlanResult(val status: PlanStatus, val start: PlannedStart? = null)

enum class DeliveryStatus {
    IN_PROGRESS, OUTCOME_UNKNOWN, SUCCEEDED, FAILED, LAN_PERMISSION_REQUIRED, UNREACHABLE, INVALID_TOKEN,
    NO_CONTROLLER,
}

data class DeliveryResult(
    val occurrence: Occurrence,
    val status: DeliveryStatus,
    val recordedAt: Instant,
    val attemptedAt: Instant = recordedAt,
)

enum class CanvasFailure {
    LAN_PERMISSION_REQUIRED, UNREACHABLE, INVALID_TOKEN, PAIRING_REJECTED,
    INVALID_ADDRESS, IDENTITY_MISMATCH, UNSUPPORTED, UNKNOWN,
}

sealed interface CanvasResult<out T> {
    data class Success<T>(val value: T) : CanvasResult<T>
    data class Failure(val reason: CanvasFailure) : CanvasResult<Nothing>
}
