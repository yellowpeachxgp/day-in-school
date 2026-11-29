package cn.edu.haut.campus.feature.inbox

import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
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
            Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (state is InboxShareState.Processing) {
                        CircularProgressIndicator()
                        Spacer(Modifier.height(16.dp))
                    }
                    Text(state.message, style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(16.dp))
                    Button(onClick = {
                        share.cancel()
                        finish()
                    }) {
                        Text(if (state is InboxShareState.Processing) "取消" else "关闭")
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
