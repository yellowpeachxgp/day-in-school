package cn.edu.haut.campus.ui.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import cn.edu.haut.campus.R
import cn.edu.haut.campus.core.database.TimetableDemoProfile
import cn.edu.haut.campus.core.designsystem.XPeachAlertDialog
import cn.edu.haut.campus.core.designsystem.components.CampusPrimaryButton
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import java.time.format.TextStyle
import java.util.Locale

/** 预览只接收示例课程，关闭按钮、系统返回和点按对话框外部都丢弃当前档案。 */
@Composable
internal fun OnboardingDemoDialog(profile: TimetableDemoProfile, onExit: () -> Unit) {
    XPeachAlertDialog(
        onDismissRequest = onExit,
        title = {
            Text(
                text = stringResource(R.string.cis_onboarding_demo_title, profile.teachingWeek),
                modifier = Modifier.semantics { heading() }
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
            ) {
                Text(stringResource(R.string.cis_onboarding_demo_notice))
                profile.classesByDate.forEach { (date, classes) ->
                    Text(
                        text = date.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.SIMPLIFIED_CHINESE),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.semantics { heading() }
                    )
                    classes.forEach { lesson ->
                        Text(
                            text = stringResource(
                                R.string.cis_onboarding_demo_class,
                                lesson.startPeriod,
                                lesson.endPeriod,
                                lesson.courseName,
                                lesson.startTime,
                                lesson.endTime,
                                lesson.rawRoom
                            ),
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
        },
        confirmButton = {
            CampusPrimaryButton(
                label = stringResource(R.string.cis_onboarding_demo_exit),
                onClick = onExit
            )
        }
    )
}
