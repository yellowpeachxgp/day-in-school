package cn.edu.haut.campus.feature.knowledge.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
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
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("导入课程资料") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("选择一份不超过 16 MiB 的 PDF、照片或 UTF-8 文本。照片最多 $photoLimit 像素。")
                OutlinedTextField(
                    value = courseName,
                    onValueChange = { courseName = it.take(256) },
                    label = { Text("课程名称") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = weekText,
                    onValueChange = { weekText = it.take(2) },
                    label = { Text("教学周（1–60）") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                )
            }
        },
        confirmButton = {
            Button(
                enabled = name.isNotBlank() && name.none(Char::isISOControl) && week != null,
                onClick = { week?.let { onChooseFile(name, it) } }
            ) { Text("选择文件") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}
