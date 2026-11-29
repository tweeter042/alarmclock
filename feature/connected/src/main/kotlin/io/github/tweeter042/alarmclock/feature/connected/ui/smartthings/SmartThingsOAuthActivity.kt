package io.github.tweeter042.alarmclock.feature.connected.ui.smartthings

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import io.github.tweeter042.alarmclock.core.designsystem.component.AppButton
import io.github.tweeter042.alarmclock.core.designsystem.component.EmptyState
import io.github.tweeter042.alarmclock.core.designsystem.icon.AppIcons
import io.github.tweeter042.alarmclock.core.designsystem.theme.AppTheme
import io.github.tweeter042.alarmclock.core.ui.AlarmClockAppRoot
import io.github.tweeter042.alarmclock.core.ui.appGraph
import io.github.tweeter042.alarmclock.core.ui.appViewModel
import io.github.tweeter042.alarmclock.core.ui.component.LoadingState
import io.github.tweeter042.alarmclock.core.ui.navigation.MainIntents
import io.github.tweeter042.alarmclock.feature.connected.R
import io.github.tweeter042.alarmclock.feature.connected.smartthings.SmartThingsAccount
import io.github.tweeter042.alarmclock.feature.connected.smartthings.SmartThingsException
import io.github.tweeter042.alarmclock.feature.connected.ui.common.ConnectedScaffold
import io.github.tweeter042.alarmclock.feature.connected.ui.common.Load
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Receives the SmartThings OAuth redirect (`io.github.tweeter042.alarmclock://smartthings-oauth?code=…&state=…`),
 * exchanges the code (only for the sign-in this app started: the `state` must match) and shows
 * the result. "Continue" returns to the app, on the SmartThings screen that started the sign-in.
 */
class SmartThingsOAuthActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val redirect = intent?.dataString
        setContent {
            AlarmClockAppRoot(appGraph()) {
                val vm = appViewModel(key = redirect ?: "none") { g -> OAuthRedirectViewModel(g.smartHome as? SmartThingsAccount, redirect) }
                val state by vm.state.collectAsStateWithLifecycle()
                OAuthRedirectScreen(state, onContinue = ::backToApp)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // A second redirect while this screen is open: handle it in a fresh screen.
        setIntent(intent)
        recreate()
    }

    private fun backToApp() {
        runCatching { startActivity(MainIntents.main(this)) }
        finish()
    }
}

internal class OAuthRedirectViewModel(account: SmartThingsAccount?, redirect: String?) : ViewModel() {
    private val mutableState = MutableStateFlow<Load<List<String>>>(Load.Loading)
    val state: StateFlow<Load<List<String>>> = mutableState.asStateFlow()

    init {
        viewModelScope.launch {
            mutableState.value = when {
                account == null -> Load.Failed(SmartThingsException(SmartThingsException.Kind.NOT_CONFIGURED))
                redirect.isNullOrBlank() -> Load.Failed(SmartThingsException(SmartThingsException.Kind.INVALID_INPUT))
                else -> account.completeAuthorization(redirect, fromRedirect = true).fold({ Load.Ready(it) }, { Load.Failed(it) })
            }
        }
    }
}

@Composable
internal fun OAuthRedirectScreen(state: Load<List<String>>, onContinue: () -> Unit) {
    ConnectedScaffold(title = stringResource(R.string.conn_st_title), onBack = onContinue) {
        item {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.md)) {
                when (state) {
                    Load.Idle, Load.Loading -> LoadingState(message = stringResource(R.string.conn_st_oauth_exchanging))
                    is Load.Ready -> EmptyState(
                        icon = AppIcons.CheckCircle,
                        title = stringResource(R.string.conn_st_oauth_done_title),
                        body = if (state.value.isEmpty()) {
                            stringResource(R.string.conn_st_oauth_done_body)
                        } else {
                            stringResource(R.string.conn_st_check_ok_locations, state.value.joinToString(stringResource(R.string.conn_list_separator)))
                        },
                        actionLabel = stringResource(R.string.conn_continue),
                        onAction = onContinue,
                    )
                    is Load.Failed -> {
                        EmptyState(
                            icon = AppIcons.Error,
                            title = stringResource(R.string.conn_st_oauth_failed_title),
                            body = errorText(state.error),
                        )
                        AppButton(text = stringResource(R.string.conn_continue), onClick = onContinue)
                    }
                }
            }
        }
    }
}
