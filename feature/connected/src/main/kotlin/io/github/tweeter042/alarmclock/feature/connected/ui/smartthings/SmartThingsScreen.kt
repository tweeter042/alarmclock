package io.github.tweeter042.alarmclock.feature.connected.ui.smartthings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButton
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonSize
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButtonVariant
import io.github.tweeter042.alarmclock.core.designsystem.component.AppCardVariant
import io.github.tweeter042.alarmclock.core.designsystem.component.AppConfirmDialog
import io.github.tweeter042.alarmclock.core.designsystem.component.AppFilterChip
import io.github.tweeter042.alarmclock.core.designsystem.component.AppIconButton
import io.github.tweeter042.alarmclock.core.designsystem.component.AppListItem
import io.github.tweeter042.alarmclock.core.designsystem.component.AppSegmentedButtons
import io.github.tweeter042.alarmclock.core.designsystem.component.AppTextField
import io.github.tweeter042.alarmclock.core.designsystem.component.SettingsSwitchRow
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.model.service.SmartDevice
import io.github.tweeter042.alarmclock.core.model.service.SmartScene
import io.github.tweeter042.alarmclock.core.model.settings.SmartThingsAuthMode
import io.github.tweeter042.alarmclock.core.model.util.LocalizedError
import io.github.tweeter042.alarmclock.core.ui.component.LoadingState
import io.github.tweeter042.alarmclock.core.ui.format.rememberUiFormatters
import io.github.tweeter042.alarmclock.core.ui.time.rememberNow
import io.github.tweeter042.alarmclock.core.ui.time.rememberZone
import io.github.tweeter042.alarmclock.feature.connected.R
import io.github.tweeter042.alarmclock.feature.connected.smartthings.SmartThingsException
import io.github.tweeter042.alarmclock.feature.connected.smartthings.SmartThingsStatus
import io.github.tweeter042.alarmclock.feature.connected.smartthings.api.SmartThingsCommands
import io.github.tweeter042.alarmclock.feature.connected.smartthings.api.SmartThingsOAuth
import io.github.tweeter042.alarmclock.feature.connected.ui.common.BodyText
import io.github.tweeter042.alarmclock.feature.connected.ui.common.ButtonRow
import io.github.tweeter042.alarmclock.feature.connected.ui.common.ConnectedScaffold
import io.github.tweeter042.alarmclock.feature.connected.ui.common.CopyButton
import io.github.tweeter042.alarmclock.feature.connected.ui.common.CopyLine
import io.github.tweeter042.alarmclock.feature.connected.ui.common.Group
import io.github.tweeter042.alarmclock.feature.connected.ui.common.GroupDivider
import io.github.tweeter042.alarmclock.feature.connected.ui.common.HelpText
import io.github.tweeter042.alarmclock.feature.connected.ui.common.InfoCard
import io.github.tweeter042.alarmclock.feature.connected.ui.common.Load
import io.github.tweeter042.alarmclock.feature.connected.ui.common.StatusHeader
import io.github.tweeter042.alarmclock.feature.connected.ui.common.RowButtons
import io.github.tweeter042.alarmclock.feature.connected.ui.common.isLargeFont
import io.github.tweeter042.alarmclock.feature.connected.ui.common.StatusTone
import io.github.tweeter042.alarmclock.feature.connected.ui.common.Steps
import io.github.tweeter042.alarmclock.feature.connected.ui.common.toneColor

/** Everything the SmartThings screen can do. */
internal class SmartThingsActions(
    val onShowMode: (SmartThingsAuthMode) -> Unit = {},
    val onSaveToken: (String) -> Unit = {},
    val onOpenTokensPage: () -> Unit = {},
    val onSaveClient: (clientId: String, clientSecret: String?, redirectUri: String) -> Unit = { _, _, _ -> },
    val onSignIn: (clientId: String, clientSecret: String?, redirectUri: String) -> Unit = { _, _, _ -> },
    val onCompleteSignIn: (String) -> Unit = {},
    val onCheck: () -> Unit = {},
    val onSetEnabled: (Boolean) -> Unit = {},
    val onRefreshLists: () -> Unit = {},
    val onTestDevice: (SmartDevice, Boolean) -> Unit = { _, _ -> },
    val onRunScene: (SmartScene) -> Unit = {},
    val onDisconnect: () -> Unit = {},
)

internal object SmartThingsTags {
    const val LIST = "conn_smartthings_list"
}

/** A personal access token saved this long ago may have expired (new tokens last 24 hours). */
internal const val PAT_LIFETIME_MILLIS: Long = 24 * 60 * 60 * 1000L

@Composable
internal fun SmartThingsScreen(
    state: SmartThingsUiState,
    actions: SmartThingsActions,
    onBack: () -> Unit,
    snackbarHostState: SnackbarHostState? = null,
) {
    var confirmDisconnect by remember { mutableStateOf(false) }
    val status = state.status
    ConnectedScaffold(
        title = stringResource(R.string.conn_st_title),
        onBack = onBack,
        snackbarHostState = snackbarHostState,
        testTag = SmartThingsTags.LIST,
    ) {
        item(key = "intro") {
            InfoCard(
                title = stringResource(R.string.conn_st_intro_title),
                body = stringResource(R.string.conn_st_intro_body),
                icon = AppIcons.Lightbulb,
            )
        }
        if (!state.loaded) {
            item(key = "loading") { LoadingState() }
            return@ConnectedScaffold
        }
        item(key = "status") { ConnectionGroup(state, actions) }
        if (state.mode == SmartThingsAuthMode.PERSONAL_TOKEN && status.mode == SmartThingsAuthMode.PERSONAL_TOKEN) {
            item(key = "pat_warning") { PersonalTokenWarning(status) }
        }
        item(key = "connect") { ConnectGroup(state, actions) }
        if (status.connected) {
            item(key = "devices") { DevicesGroup(state, actions) }
            item(key = "scenes") { ScenesGroup(state, actions) }
            item(key = "disconnect") {
                ButtonRow {
                    AppButton(
                        text = stringResource(R.string.conn_st_disconnect),
                        onClick = { confirmDisconnect = true },
                        variant = AppButtonVariant.Danger,
                        enabled = state.busy == null,
                        leadingIcon = AppIcons.Delete,
                    )
                }
            }
        }
    }
    if (confirmDisconnect) {
        AppConfirmDialog(
            title = stringResource(R.string.conn_st_disconnect_title),
            message = stringResource(R.string.conn_st_disconnect_message),
            confirmLabel = stringResource(R.string.conn_st_disconnect_confirm),
            onConfirm = {
                confirmDisconnect = false
                actions.onDisconnect()
            },
            onDismiss = { confirmDisconnect = false },
            destructive = true,
            icon = AppIcons.Warning,
        )
    }
}

// --- connection status ---------------------------------------------------------------------------

@Composable
private fun ConnectionGroup(state: SmartThingsUiState, actions: SmartThingsActions) {
    val status = state.status
    val f = rememberUiFormatters()
    val now = rememberNow(60_000L)
    val zone = rememberZone()
    val (pill, tone) = when {
        status.connected && status.credentialsRejected && status.lastFailureKind == SmartThingsException.Kind.AUTH_EXPIRED ->
            stringResource(R.string.conn_st_status_expired) to StatusTone.ERROR
        status.connected && status.credentialsRejected -> stringResource(R.string.conn_st_status_rejected) to StatusTone.ERROR
        status.connected -> stringResource(R.string.conn_st_status_connected) to StatusTone.GOOD
        status.hasToken && !status.enabled -> stringResource(R.string.conn_st_status_paused) to StatusTone.WARNING
        else -> stringResource(R.string.conn_st_status_not_connected) to StatusTone.NEUTRAL
    }
    val details = buildList {
        if (status.hasToken) {
            val method = stringResource(
                if (status.mode == SmartThingsAuthMode.OAUTH) R.string.conn_st_method_oauth else R.string.conn_st_method_token,
            )
            add(status.tokenSavedAt?.let { stringResource(R.string.conn_st_method_saved, method, f.duration.since(now - it)) } ?: method)
            if (status.mode == SmartThingsAuthMode.OAUTH && status.accessTokenExpiresAt != null && !status.credentialsRejected) {
                add(stringResource(R.string.conn_st_oauth_renews, f.time.dayAndTime(status.accessTokenExpiresAt, zone, now)))
            }
            status.lastSuccessAt?.let { add(stringResource(R.string.conn_st_last_ok, f.duration.since(now - it))) }
            val failureAt = status.lastFailureAt
            val failure = status.lastFailureKind
            if (failure != null && failureAt != null && (status.lastSuccessAt ?: 0L) <= failureAt) {
                add(stringResource(R.string.conn_st_last_problem, stringResource(SmartThingsException(failure).messageRes), f.duration.since(now - failureAt)))
            }
        } else {
            add(stringResource(R.string.conn_st_not_connected_detail))
        }
    }
    Group(title = stringResource(R.string.conn_st_section_connection)) {
        StatusHeader(title = stringResource(R.string.conn_st_title), pill = pill, tone = tone, details = details, icon = AppIcons.Home)
        if (status.hasToken) {
            GroupDivider()
            SettingsSwitchRow(
                title = stringResource(R.string.conn_st_use_with_alarms),
                summary = stringResource(R.string.conn_st_use_with_alarms_summary),
                checked = status.enabled,
                onCheckedChange = actions.onSetEnabled,
            )
            GroupDivider()
            CheckResult(state.check)
            ButtonRow {
                // An expired OAuth sign-in: sign in again right here (the client is already saved).
                val canSignInAgain = status.credentialsRejected && status.mode == SmartThingsAuthMode.OAUTH &&
                    status.clientId.isNotBlank() && status.redirectUri.isNotBlank() && status.hasClientSecret
                if (canSignInAgain) {
                    AppButton(
                        text = stringResource(R.string.conn_st_sign_in_again),
                        onClick = { actions.onSignIn(status.clientId, null, status.redirectUri) },
                        enabled = state.busy == null,
                        leadingIcon = AppIcons.Lock,
                    )
                }
                AppButton(
                    text = stringResource(if (state.busy == SmartThingsBusy.CHECKING) R.string.conn_st_checking else R.string.conn_st_test_connection),
                    onClick = actions.onCheck,
                    variant = AppButtonVariant.Tonal,
                    enabled = state.busy == null,
                    leadingIcon = AppIcons.Refresh,
                )
            }
        }
    }
}

/** The result of the last check when it worked (failures are in the status lines above). */
@Composable
private fun CheckResult(check: Load<List<String>>) {
    when (check) {
        is Load.Ready -> {
            val names = check.value
            val text = if (names.isEmpty()) {
                stringResource(R.string.conn_st_check_ok)
            } else {
                stringResource(R.string.conn_st_check_ok_locations, names.joinToString(stringResource(R.string.conn_list_separator)))
            }
            HelpText(text, color = toneColor(StatusTone.GOOD, 4.5f), modifier = Modifier.padding(top = AppTheme.spacing.xs))
        }
        else -> Unit
    }
}

/** The localized explanation of [error]. */
@Composable
internal fun errorText(error: Throwable): String =
    (error as? LocalizedError)?.let { stringResource(it.messageRes) } ?: stringResource(R.string.conn_st_error_network)

@Composable
private fun PersonalTokenWarning(status: SmartThingsStatus) {
    val f = rememberUiFormatters()
    val now = rememberNow(60_000L)
    val zone = rememberZone()
    val savedAt = status.tokenSavedAt
    val expiresAround = savedAt?.plus(PAT_LIFETIME_MILLIS)
    // Still working after a day: an older, long-lived token. No need to worry the user.
    val provedLongLived = expiresAround != null && (status.lastSuccessAt ?: 0L) > expiresAround
    if (provedLongLived) return
    val body = buildString {
        append(stringResource(R.string.conn_st_pat_warning_body))
        if (status.hasToken && expiresAround != null && expiresAround > now) {
            append(' ')
            append(stringResource(R.string.conn_st_pat_warning_until, f.time.dayAndTime(expiresAround, zone, now)))
        }
    }
    InfoCard(
        title = stringResource(R.string.conn_st_pat_warning_title),
        body = body,
        icon = AppIcons.Schedule,
        variant = AppCardVariant.Outlined,
    )
}

// --- connecting ----------------------------------------------------------------------------------

@Composable
private fun ConnectGroup(state: SmartThingsUiState, actions: SmartThingsActions) {
    val modes = listOf(SmartThingsAuthMode.PERSONAL_TOKEN, SmartThingsAuthMode.OAUTH)
    Group(
        title = stringResource(if (state.status.hasToken) R.string.conn_st_section_change else R.string.conn_st_section_connect),
    ) {
        AppSegmentedButtons(
            options = listOf(stringResource(R.string.conn_st_mode_token), stringResource(R.string.conn_st_mode_oauth)),
            selectedIndex = modes.indexOf(state.mode).coerceAtLeast(0),
            onSelect = { actions.onShowMode(modes[it]) },
            modifier = Modifier.padding(horizontal = AppTheme.spacing.lg, vertical = AppTheme.spacing.sm),
        )
        when (state.mode) {
            SmartThingsAuthMode.PERSONAL_TOKEN -> PersonalTokenForm(state, actions)
            SmartThingsAuthMode.OAUTH -> OAuthForm(state, actions)
        }
    }
}

@Composable
private fun PersonalTokenForm(state: SmartThingsUiState, actions: SmartThingsActions) {
    var token by rememberSaveable { mutableStateOf("") }
    var visible by rememberSaveable { mutableStateOf(false) }
    val saving = state.busy == SmartThingsBusy.SAVING_TOKEN
    Steps(
        listOf(
            stringResource(R.string.conn_st_token_step_open),
            stringResource(R.string.conn_st_token_step_scopes),
            stringResource(R.string.conn_st_token_step_paste),
        ),
    )
    ButtonRow {
        AppButton(
            text = stringResource(R.string.conn_st_open_token_page),
            onClick = actions.onOpenTokensPage,
            variant = AppButtonVariant.Secondary,
            size = AppButtonSize.Small,
            leadingIcon = AppIcons.Link,
        )
    }
    SecretField(
        value = token,
        onValueChange = { token = it },
        label = stringResource(R.string.conn_st_token_label),
        placeholder = stringResource(if (state.status.hasToken && state.status.mode == SmartThingsAuthMode.PERSONAL_TOKEN) R.string.conn_st_token_placeholder_replace else R.string.conn_st_token_placeholder),
        visible = visible,
        onToggleVisible = { visible = !visible },
        onDone = { if (token.isNotBlank()) actions.onSaveToken(token) },
    )
    ButtonRow {
        AppButton(
            text = stringResource(if (saving) R.string.conn_st_saving else R.string.conn_st_save_token),
            onClick = {
                actions.onSaveToken(token)
                token = ""
            },
            enabled = token.isNotBlank() && state.busy == null,
            leadingIcon = AppIcons.Check,
        )
    }
}

@Composable
private fun OAuthForm(state: SmartThingsUiState, actions: SmartThingsActions) {
    val status = state.status
    var clientId by rememberSaveable(status.clientId) { mutableStateOf(status.clientId) }
    var secret by rememberSaveable { mutableStateOf("") }
    var secretVisible by rememberSaveable { mutableStateOf(false) }
    var redirect by rememberSaveable(status.redirectUri) { mutableStateOf(status.redirectUri.ifBlank { SmartThingsOAuth.APP_REDIRECT_URI }) }
    var code by rememberSaveable { mutableStateOf("") }
    val secretInput = secret.takeIf { it.isNotBlank() }
    val canSignIn = clientId.isNotBlank() && redirect.isNotBlank() && (secretInput != null || status.hasClientSecret) && state.busy == null

    BodyText(stringResource(R.string.conn_st_oauth_intro))
    Steps(
        listOf(
            stringResource(R.string.conn_st_oauth_step_cli),
            stringResource(R.string.conn_st_oauth_step_scopes),
            stringResource(R.string.conn_st_oauth_step_redirect),
            stringResource(R.string.conn_st_oauth_step_sign_in),
        ),
    )
    CopyLine("smartthings apps:create")
    CopyLine(SmartThingsOAuth.SCOPES.joinToString(" "))
    val spacing = AppTheme.spacing
    Column(Modifier.fillMaxWidth().padding(horizontal = spacing.lg, vertical = spacing.sm), verticalArrangement = Arrangement.spacedBy(spacing.md)) {
        AppTextField(
            value = clientId,
            onValueChange = { clientId = it.trim() },
            label = stringResource(R.string.conn_st_client_id),
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Ascii, imeAction = ImeAction.Next),
        )
    }
    SecretField(
        value = secret,
        onValueChange = { secret = it },
        label = stringResource(R.string.conn_st_client_secret),
        placeholder = stringResource(if (status.hasClientSecret) R.string.conn_st_client_secret_saved else R.string.conn_st_client_secret_placeholder),
        visible = secretVisible,
        onToggleVisible = { secretVisible = !secretVisible },
        onDone = {},
    )
    Column(Modifier.fillMaxWidth().padding(horizontal = spacing.lg, vertical = spacing.sm), verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
        AppTextField(
            value = redirect,
            onValueChange = { redirect = it.trim() },
            label = stringResource(R.string.conn_st_redirect_uri),
            supportingText = stringResource(
                if (redirect == SmartThingsOAuth.APP_REDIRECT_URI) R.string.conn_st_redirect_app_hint else R.string.conn_st_redirect_manual_hint,
            ),
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
            trailing = { CopyButton(redirect) },
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.sm), verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
            AppFilterChip(
                text = stringResource(R.string.conn_st_redirect_app),
                selected = redirect == SmartThingsOAuth.APP_REDIRECT_URI,
                onClick = { redirect = SmartThingsOAuth.APP_REDIRECT_URI },
            )
            AppFilterChip(
                text = stringResource(R.string.conn_st_redirect_manual),
                selected = redirect == SmartThingsOAuth.MANUAL_REDIRECT_URI,
                onClick = { redirect = SmartThingsOAuth.MANUAL_REDIRECT_URI },
            )
        }
    }
    ButtonRow {
        AppButton(
            text = stringResource(if (state.busy == SmartThingsBusy.SIGNING_IN) R.string.conn_st_opening else R.string.conn_st_sign_in),
            onClick = { actions.onSignIn(clientId, secretInput, redirect) },
            enabled = canSignIn,
            leadingIcon = AppIcons.Lock,
        )
        AppButton(
            text = stringResource(R.string.conn_st_save_client),
            onClick = {
                actions.onSaveClient(clientId, secretInput, redirect)
                secret = ""
            },
            variant = AppButtonVariant.Secondary,
            enabled = canSignIn,
        )
    }
    GroupDivider()
    HelpText(stringResource(if (status.signInPending) R.string.conn_st_code_pending else R.string.conn_st_code_hint))
    Column(Modifier.fillMaxWidth().padding(horizontal = spacing.lg, vertical = spacing.sm)) {
        AppTextField(
            value = code,
            onValueChange = { code = it },
            label = stringResource(R.string.conn_st_code_label),
            placeholder = stringResource(R.string.conn_st_code_placeholder),
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { if (code.isNotBlank()) actions.onCompleteSignIn(code) }),
        )
    }
    ButtonRow {
        AppButton(
            text = stringResource(if (state.busy == SmartThingsBusy.CONNECTING) R.string.conn_st_connecting else R.string.conn_st_connect_code),
            onClick = {
                actions.onCompleteSignIn(code)
                code = ""
            },
            variant = AppButtonVariant.Tonal,
            enabled = code.isNotBlank() && state.busy == null,
        )
    }
}

@Composable
private fun SecretField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    placeholder: String,
    visible: Boolean,
    onToggleVisible: () -> Unit,
    onDone: () -> Unit,
) {
    val spacing = AppTheme.spacing
    Column(Modifier.fillMaxWidth().padding(horizontal = spacing.lg, vertical = spacing.sm)) {
        AppTextField(
            value = value,
            onValueChange = onValueChange,
            label = label,
            placeholder = placeholder,
            visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { onDone() }),
            trailing = {
                AppIconButton(
                    icon = if (visible) AppIcons.VisibilityOff else AppIcons.Visibility,
                    contentDescription = stringResource(if (visible) R.string.conn_hide_secret else R.string.conn_show_secret),
                    onClick = onToggleVisible,
                )
            },
        )
    }
}

// --- devices and scenes --------------------------------------------------------------------------

@Composable
private fun DevicesGroup(state: SmartThingsUiState, actions: SmartThingsActions) {
    val f = rememberUiFormatters()
    val devices = state.devices
    Group(
        title = stringResource(R.string.conn_st_section_devices),
        footer = stringResource(R.string.conn_st_devices_footer),
        action = {
            AppIconButton(AppIcons.Refresh, stringResource(R.string.conn_st_refresh_lists), onClick = actions.onRefreshLists)
        },
    ) {
        when (devices) {
            Load.Idle, Load.Loading -> LoadingState(message = stringResource(R.string.conn_st_loading_devices))
            is Load.Failed -> ListError(devices.error, actions.onRefreshLists)
            is Load.Ready -> {
                if (devices.value.isEmpty()) {
                    BodyText(stringResource(R.string.conn_st_no_devices))
                } else {
                    HelpText(pluralStringResource(R.plurals.conn_st_device_count, devices.value.size, f.time.number(devices.value.size)))
                    devices.value.forEachIndexed { index, device ->
                        if (index > 0) GroupDivider()
                        DeviceRow(device, running = device.id in state.running, actions)
                    }
                }
            }
        }
    }
}

@Composable
private fun DeviceRow(device: SmartDevice, running: Boolean, actions: SmartThingsActions) {
    val supporting = listOfNotNull(device.roomName, capabilitySummary(device.capabilities))
        .filter { it.isNotBlank() }
        .joinToString(stringResource(R.string.conn_dot_separator))
        .ifBlank { null }
    val switchable = SmartThingsCommands.SWITCH in device.capabilities
    val buttons: @Composable () -> Unit = {
        AppButton(
            text = stringResource(R.string.conn_st_device_on),
            onClick = { actions.onTestDevice(device, true) },
            variant = AppButtonVariant.Text,
            size = AppButtonSize.Small,
            enabled = !running,
        )
        AppButton(
            text = stringResource(R.string.conn_st_device_off),
            onClick = { actions.onTestDevice(device, false) },
            variant = AppButtonVariant.Text,
            size = AppButtonSize.Small,
            enabled = !running,
        )
    }
    val large = isLargeFont()
    AppListItem(
        headline = device.name,
        supporting = supporting,
        leadingIcon = if (SmartThingsCommands.SWITCH_LEVEL in device.capabilities) AppIcons.Lightbulb else AppIcons.Devices,
        trailing = if (switchable && !large) ({ Row(verticalAlignment = Alignment.CenterVertically) { buttons() } }) else null,
    )
    if (switchable && large) RowButtons { buttons() }
}

/** "Dimmable · Colour temperature" for the capabilities the app uses. */
@Composable
internal fun capabilitySummary(capabilities: Set<String>): String {
    val parts = buildList {
        if (SmartThingsCommands.SWITCH_LEVEL in capabilities) add(stringResource(R.string.conn_cap_dimmable))
        else if (SmartThingsCommands.SWITCH in capabilities) add(stringResource(R.string.conn_cap_switch))
        if (SmartThingsCommands.COLOR_TEMPERATURE in capabilities) add(stringResource(R.string.conn_cap_color_temperature))
        if ("colorControl" in capabilities) add(stringResource(R.string.conn_cap_color))
    }
    return parts.joinToString(stringResource(R.string.conn_dot_separator))
}

@Composable
private fun ScenesGroup(state: SmartThingsUiState, actions: SmartThingsActions) {
    val scenes = state.scenes
    Group(title = stringResource(R.string.conn_st_section_scenes), footer = stringResource(R.string.conn_st_scenes_footer)) {
        when (scenes) {
            Load.Idle, Load.Loading -> LoadingState(message = stringResource(R.string.conn_st_loading_scenes))
            is Load.Failed -> ListError(scenes.error, actions.onRefreshLists)
            is Load.Ready -> {
                if (scenes.value.isEmpty()) {
                    BodyText(stringResource(R.string.conn_st_no_scenes))
                } else {
                    val large = isLargeFont()
                    scenes.value.forEachIndexed { index, scene ->
                        if (index > 0) GroupDivider()
                        val run: @Composable () -> Unit = {
                            AppButton(
                                text = stringResource(R.string.conn_st_scene_run),
                                onClick = { actions.onRunScene(scene) },
                                variant = AppButtonVariant.Tonal,
                                size = AppButtonSize.Small,
                                enabled = scene.id !in state.running,
                                leadingIcon = AppIcons.Play,
                            )
                        }
                        AppListItem(headline = scene.name, leadingIcon = AppIcons.Sparkle, trailing = if (large) null else run)
                        if (large) RowButtons { run() }
                    }
                }
            }
        }
    }
}

@Composable
private fun ListError(error: Throwable, onRetry: () -> Unit) {
    BodyText(errorText(error))
    ButtonRow {
        AppButton(text = stringResource(R.string.conn_retry), onClick = onRetry, variant = AppButtonVariant.Tonal, size = AppButtonSize.Small, leadingIcon = AppIcons.Refresh)
    }
}
