package com.example.nanolink.ui

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.nanolink.R
import com.example.nanolink.domain.CanvasFailure
import com.example.nanolink.domain.DashboardActions
import com.example.nanolink.domain.DashboardModel
import com.example.nanolink.domain.DashboardState
import com.example.nanolink.domain.DeliveryStatus
import com.example.nanolink.domain.PlanStatus
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@Composable
fun NanoLinkScreen(model: DashboardModel, modifier: Modifier = Modifier) {
    val state by model.state.collectAsStateWithLifecycle()
    NanoLinkScreen(state, model, modifier)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NanoLinkScreen(
    state: DashboardState,
    actions: DashboardActions,
    modifier: Modifier = Modifier,
) {
    var setupOpen by rememberSaveable { mutableStateOf(false) }
    val sections = rememberSaveableStateHolder()
    BackHandler(enabled = setupOpen) { setupOpen = false }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            Column {
                TopAppBar(title = {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Image(
                            painterResource(R.drawable.ic_sunrise), contentDescription = null,
                            modifier = Modifier.size(36.dp).background(Color(0xFF493147), CircleShape).padding(5.dp),
                        )
                        Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineMedium)
                    }
                })
                Row(
                    Modifier.align(Alignment.CenterHorizontally).widthIn(max = 680.dp).fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .selectableGroup().padding(4.dp),
                ) {
                    SectionTab(R.string.ui_daily, !setupOpen, { setupOpen = false }, Modifier.weight(1f))
                    SectionTab(R.string.ui_setup, setupOpen, { setupOpen = true }, Modifier.weight(1.35f))
                }
            }
        },
    ) { padding ->
        Box(
            Modifier.fillMaxSize().padding(padding).imePadding(),
            contentAlignment = Alignment.TopCenter,
        ) {
            sections.SaveableStateProvider(if (setupOpen) "setup" else "daily") {
                Column(
                    Modifier
                        .widthIn(max = 680.dp)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    if (setupOpen) {
                        var recoveryRequested by remember { mutableIntStateOf(0) }
                        AccessCards(state, actions)
                        CanvasCard(state, actions, recoveryRequested)
                        DeliveryCard(state, actions) { recoveryRequested++ }
                    } else {
                        AlarmCard(state, actions)
                        if (state.controller == null || !state.exactAlarmAccess || !state.localNetworkAccess) {
                            OutlinedButton(onClick = { setupOpen = true }, modifier = Modifier.fillMaxWidth()) {
                                Text(stringResource(R.string.ui_finish_setup))
                            }
                        }
                        LightSettingsCard(state.settings, actions)
                        LightPreviewCard(state.settings.startBrightness, state.settings.targetBrightness)
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionTab(@StringRes label: Int, selected: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    Tab(
        selected = selected, onClick = onClick,
        modifier = modifier.clip(RoundedCornerShape(15.dp))
            .background(if (selected) colors.onSurface else Color.Transparent),
        selectedContentColor = colors.surface,
        unselectedContentColor = colors.onSurfaceVariant,
    ) {
        Box(Modifier.heightIn(min = 48.dp).padding(horizontal = 6.dp), contentAlignment = Alignment.Center) {
            Text(stringResource(label), style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun AlarmCard(state: DashboardState, actions: DashboardActions) {
    val alarm = state.nextAlarm?.atZone(state.zone)
    val locale = LocalConfiguration.current.locales[0]
    val lightStart = state.plan.start?.startAt?.let { formatTime(it, state.zone) }

    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Box(Modifier.fillMaxWidth()) {
            SunriseArtwork(Modifier.matchParentSize())
            Column(
                Modifier.fillMaxWidth(.65f).heightIn(min = 170.dp).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
            ) {
                Text(stringResource(R.string.ui_next_alarm), color = Color(0xFFFFD6B0), style = MaterialTheme.typography.labelLarge)
                Text(
                    alarm?.format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale))
                        ?: stringResource(R.string.ui_no_alarm),
                    color = Color.White,
                    style = if (alarm == null) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.displayMedium,
                )
                Text(
                    alarm?.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(locale))
                        ?: stringResource(R.string.ui_set_alarm_hint),
                    color = Color(0xFFFFEAE3), style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
        Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.ui_light_start), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
            Text(lightStart ?: stringResource(R.string.ui_no_start), style = MaterialTheme.typography.titleMedium)
            when (state.plan.status) {
                PlanStatus.FILTERED -> Hint(R.string.ui_filtered_alarm)
                PlanStatus.EXPIRED -> Hint(R.string.ui_elapsed_alarm)
                else -> Unit
            }
            HorizontalDivider()
            SettingSwitch(
                label = R.string.ui_sync,
                description = R.string.ui_sync_hint,
                checked = state.settings.enabled,
                tag = "sync",
            ) { enabled -> actions.updateSettings { it.copy(enabled = enabled) } }
        }
    }
}

@Composable
private fun AccessCards(state: DashboardState, actions: DashboardActions) {
    if (!state.exactAlarmAccess) {
        StatusCard {
            Text(stringResource(R.string.ui_exact_needed))
            TextButton(onClick = actions::openExactAlarmAccess) {
                Text(stringResource(R.string.ui_exact_action))
            }
        }
    }
    if (!state.localNetworkAccess) {
        StatusCard {
            Text(stringResource(R.string.ui_lan_needed))
            TextButton(onClick = actions::requestLocalNetworkAccess) {
                Text(stringResource(R.string.ui_lan_action))
            }
        }
    }
}

@Composable
private fun CanvasCard(state: DashboardState, actions: DashboardActions, recoveryRequested: Int) {
    var ip by rememberSaveable { mutableStateOf("") }
    var pairingOpen by rememberSaveable { mutableStateOf(false) }
    var searchRequested by rememberSaveable { mutableStateOf(false) }
    val canvas = state.controller
    val focus = LocalFocusManager.current
    val pairingForm = remember { BringIntoViewRequester() }
    val canOperate = state.localNetworkAccess && !state.busy
    val canDiscover = canOperate && !state.discovering
    val showPairing = pairingOpen || canvas == null || state.canvasFailure == CanvasFailure.INVALID_TOKEN
    LaunchedEffect(recoveryRequested) {
        if (recoveryRequested > 0) {
            ip = canvas?.host.orEmpty()
            pairingOpen = true
        }
    }
    LaunchedEffect(showPairing, recoveryRequested) {
        if (showPairing && recoveryRequested > 0) pairingForm.bringIntoView()
    }

    DashboardCard(R.string.ui_device) {
        if (canvas == null) {
            Text(stringResource(R.string.ui_not_paired), style = MaterialTheme.typography.titleMedium)
        } else {
            Text(canvas.identity.name, style = MaterialTheme.typography.titleMedium)
            Text(canvas.identity.model)
            Text(stringResource(R.string.ui_firmware, canvas.identity.firmware))
            Text(canvas.host, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Hint(R.string.ui_hardware_limits)
            Hint(R.string.ui_hardware_test_hint)
            Button(
                onClick = actions::testLight,
                enabled = canOperate && state.canvasFailure != CanvasFailure.INVALID_TOKEN,
                modifier = Modifier.fillMaxWidth().testTag("hardware-test"),
            ) { Text(stringResource(R.string.ui_hardware_test)) }
            if (!showPairing) {
                TextButton(onClick = {
                    ip = canvas.host
                    pairingOpen = true
                }) {
                    Text(stringResource(R.string.ui_repair))
                }
            }
        }

        if (state.busy || state.discovering) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
            Hint(R.string.ui_busy)
        }
        state.canvasFailure?.let {
            Text(
                stringResource(it.message()),
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                color = MaterialTheme.colorScheme.error,
            )
        }
        OutlinedButton(
            onClick = {
                searchRequested = true
                actions.discover()
            },
            enabled = canDiscover,
            modifier = Modifier.fillMaxWidth(),
        ) {
            val label = if (searchRequested || state.canvasFailure == CanvasFailure.UNREACHABLE) {
                R.string.ui_rediscover
            } else {
                R.string.ui_discover
            }
            Text(stringResource(label))
        }
        if (searchRequested && canDiscover && state.discoveredControllers.isEmpty() && state.canvasFailure == null) {
            Hint(R.string.ui_discover_not_found)
        }
        if (!showPairing && state.discoveredControllers.isNotEmpty()) {
            Hint(R.string.ui_discovery_reconnect)
        }
        state.discoveredControllers.forEach { found ->
            TextButton(
                onClick = {
                    ip = found.host
                    if (canvas == null || state.canvasFailure == CanvasFailure.INVALID_TOKEN) {
                        pairingOpen = true
                    } else {
                        actions.selectDiscovered(found)
                    }
                },
                enabled = canOperate,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.ui_device_found, found.name, found.host))
            }
        }
        if (showPairing) {
            Column(
                modifier = Modifier.fillMaxWidth().bringIntoViewRequester(pairingForm),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Hint(R.string.ui_pair_hint)
                OutlinedTextField(
                    value = ip,
                    onValueChange = { ip = it },
                    modifier = Modifier.fillMaxWidth().testTag("canvas-ip"),
                    label = { Text(stringResource(R.string.ui_ip_label)) },
                    placeholder = { Text(stringResource(R.string.ui_ip_example)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.None,
                        autoCorrectEnabled = false,
                    ),
                )
                Button(
                    onClick = {
                        focus.clearFocus()
                        actions.pair(ip.trim())
                    },
                    enabled = ip.isNotBlank() && canOperate,
                    modifier = Modifier.fillMaxWidth().testTag("pair"),
                ) { Text(stringResource(R.string.ui_pair)) }
            }
        }
    }
}

@Composable
private fun DeliveryCard(state: DashboardState, actions: DashboardActions, onRepair: () -> Unit) {
    DashboardCard(R.string.ui_last_result) {
        val delivery = state.lastDelivery
        if (delivery == null) {
            Hint(R.string.ui_no_result)
        } else {
            Text(stringResource(delivery.status.message()))
            Text(formatTime(delivery.recordedAt, state.zone), style = MaterialTheme.typography.bodySmall)
            when (delivery.status) {
                DeliveryStatus.UNREACHABLE -> TextButton(
                    onClick = actions::discover,
                    enabled = state.localNetworkAccess && !state.busy && !state.discovering,
                ) { Text(stringResource(R.string.ui_rediscover)) }
                DeliveryStatus.INVALID_TOKEN -> TextButton(
                    onClick = onRepair,
                    enabled = state.localNetworkAccess && !state.busy,
                    modifier = Modifier.testTag("delivery-repair"),
                ) { Text(stringResource(R.string.ui_repair)) }
                DeliveryStatus.LAN_PERMISSION_REQUIRED -> if (!state.localNetworkAccess) {
                    TextButton(onClick = actions::requestLocalNetworkAccess) {
                        Text(stringResource(R.string.ui_lan_action))
                    }
                }
                else -> Unit
            }
        }
    }
}

@Composable
internal fun DashboardCard(
    @StringRes title: Int,
    content: @Composable () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(title), style = MaterialTheme.typography.titleLarge)
            content()
        }
    }
}

@Composable
private fun StatusCard(content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp)) { content() }
    }
}

@Composable
internal fun Hint(@StringRes text: Int) {
    Text(stringResource(text), style = MaterialTheme.typography.bodyMedium)
}

@Composable
private fun formatTime(instant: Instant, zone: ZoneId): String {
    val locale = LocalConfiguration.current.locales[0]
    return DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
        .withLocale(locale)
        .format(instant.atZone(zone))
}

@StringRes
private fun CanvasFailure.message() = when (this) {
    CanvasFailure.LAN_PERMISSION_REQUIRED -> R.string.ui_lan_needed
    CanvasFailure.UNREACHABLE -> R.string.ui_error_unreachable
    CanvasFailure.INVALID_TOKEN -> R.string.ui_error_token
    CanvasFailure.PAIRING_REJECTED -> R.string.ui_error_pairing
    CanvasFailure.INVALID_ADDRESS -> R.string.ui_error_address
    CanvasFailure.IDENTITY_MISMATCH -> R.string.ui_error_identity
    CanvasFailure.UNSUPPORTED -> R.string.ui_error_response
    CanvasFailure.UNKNOWN -> R.string.ui_error_other
}

@StringRes
private fun DeliveryStatus.message() = when (this) {
    DeliveryStatus.IN_PROGRESS -> R.string.ui_outcome_in_progress
    DeliveryStatus.OUTCOME_UNKNOWN -> R.string.ui_outcome_unknown
    DeliveryStatus.SUCCEEDED -> R.string.ui_outcome_started
    DeliveryStatus.FAILED -> R.string.ui_outcome_failed
    DeliveryStatus.LAN_PERMISSION_REQUIRED -> R.string.ui_outcome_lan
    DeliveryStatus.UNREACHABLE -> R.string.ui_error_unreachable
    DeliveryStatus.INVALID_TOKEN -> R.string.ui_error_token
    DeliveryStatus.NO_CONTROLLER -> R.string.ui_not_paired
}
