package cn.edu.haut.campus.feature.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import cn.edu.haut.campus.core.designsystem.preview.CampusPreviewHarness
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.feature.settings.focus.preview.StudyFocusPreviewFixtures
import cn.edu.haut.campus.feature.settings.focus.ui.StudyFocusScreenContent
import cn.edu.haut.campus.feature.settings.root.update.preview.SettingsUpdatePreviewFixtures
import cn.edu.haut.campus.feature.settings.root.update.ui.SettingsUpdateSectionContent
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 设置二级页基础 Roborazzi 黄金图回归测试（N-02e 独占维护既有 4 张基线）：
 * 使用 N-01 [CampusPreviewHarness] 验证 StudyFocus 与 SettingsUpdate 的 Loading / Content 区分渲染。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = RobolectricDeviceQualifiers.Pixel5)
class SettingsPreviewRoborazziTest {

    @Test
    fun studyFocus_loading() {
        captureRoboImage {
            TestPreviewFrame {
                StudyFocusScreenContent(
                    state = StudyFocusPreviewFixtures.loading,
                    onBack = {},
                    onAction = {}
                )
            }
        }
    }

    @Test
    fun studyFocus_content() {
        captureRoboImage {
            TestPreviewFrame {
                StudyFocusScreenContent(
                    state = StudyFocusPreviewFixtures.content,
                    onBack = {},
                    onAction = {}
                )
            }
        }
    }

    @Test
    fun settingsUpdate_loading() {
        captureRoboImage {
            TestPreviewFrame {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(SpacingTokens.PageHorizontal)
                ) {
                    SettingsUpdateSectionContent(
                        state = SettingsUpdatePreviewFixtures.loading,
                        onAction = {}
                    )
                }
            }
        }
    }

    @Test
    fun settingsUpdate_content() {
        captureRoboImage {
            TestPreviewFrame {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(SpacingTokens.PageHorizontal)
                ) {
                    SettingsUpdateSectionContent(
                        state = SettingsUpdatePreviewFixtures.content,
                        onAction = {}
                    )
                }
            }
        }
    }
}

@Composable
private fun TestPreviewFrame(content: @Composable () -> Unit) {
    CampusPreviewHarness(
        darkTheme = false,
        fontScale = 1f,
        reduceMotion = true
    ) {
        content()
    }
}
