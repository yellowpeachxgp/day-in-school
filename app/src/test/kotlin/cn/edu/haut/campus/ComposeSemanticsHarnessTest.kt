package cn.edu.haut.campus

import android.app.Application
import android.os.Looper
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.platform.AndroidUiDispatcher
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.ContinuationInterceptor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class ComposeSemanticsHarnessTest {
    @Test
    fun delayedFirstValueRecomposesOnMainAfterWindowReplacement() {
        val values = MutableSharedFlow<String>(replay = 1)
        repeat(2) { index ->
            val onMain = AtomicBoolean()
            val expected = "窗口已就绪$index"
            ComposeSemanticsHarness.withIsolatedWindow {
                ComposeSemanticsHarness.launch {
                    LaunchedEffect(Unit) {
                        onMain.set(Looper.myLooper() === Looper.getMainLooper())
                        check(coroutineContext[ContinuationInterceptor] !is AndroidUiDispatcher) {
                            "窗口仍在复用跨用例的界面调度器"
                        }
                    }
                    Text(values.collectAsState(initial = "等待首值").value)
                }
            }.use { app ->
                if (index == 0) app.requireText("等待首值") else app.requireText("窗口已就绪0")
                assertTrue(onMain.get())
                runBlocking(Dispatchers.IO) { values.emit(expected) }
                app.requireText(expected)
            }
        }
    }
}
