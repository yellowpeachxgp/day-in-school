package cn.edu.haut.campus.feature.knowledge.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import cn.edu.haut.campus.core.designsystem.components.CampusPrimaryButton
import cn.edu.haut.campus.core.designsystem.components.CampusTextButton
import cn.edu.haut.campus.core.designsystem.components.XPeachAlertDialog
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.feature.knowledge.R
import java.text.NumberFormat

@Composable
internal fun CourseMaterialImportDialog(
    initialCourseName: String,
    maxPhotoPixels: Long,
    onDismiss: () -> Unit,
    onChooseFile: (courseName: String, teachingWeek: Int) -> Unit
) {
    var courseName by remember { mutableStateOf(initialCourseName) }
    var weekText by remember { mutableStateOf("1") }
    val name = courseName.trim()
    val week = weekText.toIntOrNull()?.takeIf { it in 1..60 }
    val photoLimit = remember(maxPhotoPixels) { NumberFormat.getIntegerInstance().format(maxPhotoPixels) }

    XPeachAlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.cis_knowledge_import_dialog_title),
                modifier = Modifier.semantics { heading() }
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
            ) {
                Text(
                    text = stringResource(R.string.cis_knowledge_import_dialog_desc, photoLimit),
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(
                    value = courseName,
                    onValueChange = { courseName = it.take(256) },
                    label = { Text(stringResource(R.string.cis_knowledge_import_course_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = weekText,
                    onValueChange = { weekText = it.take(2) },
                    label = { Text(stringResource(R.string.cis_knowledge_import_week_label)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            CampusPrimaryButton(
                label = stringResource(R.string.cis_knowledge_import_choose_file),
                enabled = name.isNotBlank() && name.none(Char::isISOControl) && week != null,
                onClick = { week?.let { onChooseFile(name, it) } }
            )
        },
        dismissButton = {
            CampusTextButton(
                label = stringResource(R.string.cis_knowledge_import_cancel),
                onClick = onDismiss
            )
        }
    )
}
