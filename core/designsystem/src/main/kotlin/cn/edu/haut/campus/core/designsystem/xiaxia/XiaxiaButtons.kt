package cn.edu.haut.campus.core.designsystem.xiaxia

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import cn.edu.haut.campus.core.model.XiaxiaSkin

/** 为仍需自定义内容的 Material 按钮复用同一套按压效果，保留原有操作、间距与默认状态。 */
@Composable
internal fun buttonShape(base: Shape): Shape {
    val skin = LocalXiaxia.current.skin
    return if (skin == XiaxiaSkin.BASE) base else RoundedCornerShape(skin.finish.radius.dp)
}

@Composable
fun XiaxiaButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = ButtonDefaults.shape,
    colors: ButtonColors = ButtonDefaults.buttonColors(),
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    content: @Composable RowScope.() -> Unit
) {
    val source = remember { MutableInteractionSource() }
    Button(
        onClick = onClick, enabled = enabled, modifier = modifier.xiaxiaPress(source),
        interactionSource = source, shape = buttonShape(shape), colors = colors,
        contentPadding = contentPadding, content = content
    )
}

@Composable
fun XiaxiaOutlinedButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = ButtonDefaults.outlinedShape,
    border: BorderStroke? = ButtonDefaults.outlinedButtonBorder(enabled),
    colors: ButtonColors = ButtonDefaults.outlinedButtonColors(),
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    content: @Composable RowScope.() -> Unit
) {
    val source = remember { MutableInteractionSource() }
    OutlinedButton(
        border = border,
        onClick = onClick, enabled = enabled, modifier = modifier.xiaxiaPress(source),
        interactionSource = source, shape = buttonShape(shape), colors = colors,
        contentPadding = contentPadding, content = content
    )
}

@Composable
fun XiaxiaTextButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = ButtonDefaults.textShape,
    colors: ButtonColors = ButtonDefaults.textButtonColors(),
    contentPadding: PaddingValues = ButtonDefaults.TextButtonContentPadding,
    interactionSource: MutableInteractionSource? = null,
    content: @Composable RowScope.() -> Unit
) {
    val source = interactionSource ?: remember { MutableInteractionSource() }
    TextButton(
        onClick = onClick, enabled = enabled, modifier = modifier.xiaxiaPress(source),
        interactionSource = source, shape = buttonShape(shape), colors = colors,
        contentPadding = contentPadding, content = content
    )
}

@Composable
fun XiaxiaFilledTonalButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = ButtonDefaults.filledTonalShape,
    border: BorderStroke? = null,
    colors: ButtonColors = ButtonDefaults.filledTonalButtonColors(),
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    content: @Composable RowScope.() -> Unit
) {
    val source = remember { MutableInteractionSource() }
    FilledTonalButton(
        border = border,
        onClick = onClick, enabled = enabled, modifier = modifier.xiaxiaPress(source),
        interactionSource = source, shape = buttonShape(shape), colors = colors,
        contentPadding = contentPadding, content = content
    )
}

@Composable
fun XiaxiaIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    interactionSource: MutableInteractionSource? = null,
    content: @Composable () -> Unit
) {
    val source = interactionSource ?: remember { MutableInteractionSource() }
    IconButton(
        onClick = onClick, enabled = enabled, modifier = modifier.xiaxiaPress(source),
        interactionSource = source, content = content
    )
}
