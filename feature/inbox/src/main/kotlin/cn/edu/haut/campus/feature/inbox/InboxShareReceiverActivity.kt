package cn.edu.haut.campus.feature.inbox

import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import cn.edu.haut.campus.core.designsystem.components.CampusOutlinedButton
import cn.edu.haut.campus.core.designsystem.components.CampusStateAction
import cn.edu.haut.campus.core.designsystem.components.CampusStateView
import cn.edu.haut.campus.core.designsystem.components.CampusViewState
import cn.edu.haut.campus.core.designsystem.theme.HautCampusTheme
import cn.edu.haut.campus.core.designsystem.theme.XPeachTheme
import cn.edu.haut.campus.core.designsystem.tokens.MotionTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.reminder.AccountBackgroundScope
import kotlinx.coroutines.launch

/** 系统分享的临时授权随接收 Activity 存续，配置重建由同一个 ViewModel 接续。 */
class InboxShareReceiverActivity : ComponentActivity() {
    private val share: InboxShareViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        share.receive(intent, restoredActivity = savedInstanceState != null)
        setContent {
            val state by share.state.collectAsStateWithLifecycle()
            HautCampusTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = XPeachTheme.pageContainerBackground
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .statusBarsPadding()
                            .navigationBarsPadding()
                            .padding(SpacingTokens.Xxxl),
                        contentAlignment = Alignment.Center
                    ) {
                        when (val current = state) {
                            is InboxShareState.Processing -> {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xl)
                                ) {
                                    CampusStateView(
                                        state = CampusViewState.Loading(
                                            title = stringResource(R.string.cis_inbox_share_processing_title),
                                            description = current.message,
                                            progress = MotionTokens.ReducedMotionStaticLoadingProgress
                                        )
                                    )
                                    CampusOutlinedButton(
                                        label = stringResource(R.string.cis_inbox_share_cancel),
                                        onClick = { finish() }
                                    )
                                }
                            }
                            is InboxShareState.Imported -> {
                                CampusStateView(
                                    state = CampusViewState.Loading(
                                        title = stringResource(R.string.cis_inbox_share_importing_title),
                                        description = current.message,
                                        progress = 1f
                                    )
                                )
                            }
                            is InboxShareState.Closed -> {
                                CampusStateView(
                                    state = CampusViewState.Error(
                                        title = stringResource(R.string.cis_inbox_share_closed_title),
                                        description = current.message,
                                        retryable = false,
                                        primaryAction = CampusStateAction(
                                            label = stringResource(R.string.cis_inbox_action_close),
                                            onClick = { finish() }
                                        )
                                    )
                                )
                            }
                        }
                    }
                }
            }
        }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                share.state.collect { state ->
                    if (state is InboxShareState.Imported && share.openInbox(state, ::launchInbox)) finish()
                }
            }
        }
    }

    override fun finish() {
        share.cancel()
        super.finish()
    }

    private fun launchInbox(scope: AccountBackgroundScope): Boolean {
        val launch = Intent().apply {
            component = ComponentName(packageName, "cn.edu.haut.campus.MainActivity")
            putExtra("extra_overlay_route", "inbox")
            scope.attach(this)
            addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        return runCatching { startActivity(launch) }.isSuccess
    }
}
