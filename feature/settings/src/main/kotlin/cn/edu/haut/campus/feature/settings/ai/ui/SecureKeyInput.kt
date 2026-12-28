package cn.edu.haut.campus.feature.settings.ai.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EnhancedEncryption
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import cn.edu.haut.campus.core.designsystem.xiaxia.XiaxiaIconButton as IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.password
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import cn.edu.haut.campus.core.designsystem.tokens.RadiusTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.feature.settings.R

/**
 * Key 输入的安全持有器（D3：Key 不明文回显、保存后即清、不在内存中驻留完整 String）。
 *
 * 设计约束：Compose 文本框只能持有 String，而 String 不可变、无法清零。
 * 因此完整 Key 在本类中**从不以 String 形式存在**——输入片段逐段并入可清零的
 * CharArray 缓冲区，UI 只回显与长度相同的占位符。已知边界：
 * 系统输入法/剪贴板在粘贴瞬间会把片段（可能是整段 Key）作为临时 String 交给我们，
 * 这是平台输入边界无法消除的瞬时副本；本持有器不保留它，回调结束即交由 GC 回收。
 * 与既有 Android 密码框相比，本类消除了「完整 Key 长期驻留内存」这一主要风险。
 *
 * 编辑语义：只允许末尾追加与末尾删除（占位符全部相同，盲编辑中段没有意义）；
 * 每次变化后强制光标回末尾。需要修改时请清空重输。
 */
class SecureKeyInput(
    private val maxLength: Int = MAX_KEY_CHARS
) {
    private var buffer = CharArray(maxLength)

    /** 当前长度；Compose snapshot 状态，只用于渲染占位符个数，不携带任何秘密内容。 */
    var length by mutableIntStateOf(0)
        private set

    val isEmpty: Boolean get() = length == 0

    /**
     * 追加输入片段。片段内容立即复制进缓冲区；入参 String 不被保留。
     * 超长部分直接拒绝，避免静默截断出用户意料之外的 Key。
     */
    fun appendFragment(fragment: String) {
        if (fragment.isEmpty()) return
        if (length + fragment.length > maxLength) return
        for (index in fragment.indices) {
            buffer[length + index] = fragment[index]
        }
        length += fragment.length
    }

    /** 末尾删除 count 个字符并立即清零对应槽位。 */
    fun deleteLast(count: Int) {
        if (count <= 0) return
        val target = (length - count).coerceAtLeast(0)
        for (index in target until length) {
            buffer[index] = '\u0000'
        }
        length = target
    }

    /** 清空整个缓冲区；对话框关闭、保存发起、会话失效时必须调用。 */
    fun clear() {
        buffer.fill('\u0000')
        length = 0
    }

    /**
     * 取出秘密的可清零副本；调用方负责在使用后 fill 清零。
     * 这是秘密唯一离开持有器的方式，且只发生在「安全保存」瞬间。
     */
    fun copySecret(): CharArray = buffer.copyOfRange(0, length)

    companion object {
        const val MAX_KEY_CHARS = 4096
        const val MASK_CHAR = '•'

        fun mask(length: Int): String = MASK_CHAR.toString().repeat(length)
    }
}

/**
 * 强隐蔽模式变换：仅作用于已经全部为圆点占位符的文本，将其统一折叠为固定 8 位圆点，
 * 避免旁观者推测密钥长度；绝不读取或回显真实 Key 内容。
 */
private object FixedBulletMaskTransformation : VisualTransformation {
    private const val FIXED_MASK_LENGTH = 8
    private val FIXED_MASK = SecureKeyInput.MASK_CHAR.toString().repeat(FIXED_MASK_LENGTH)

    override fun filter(text: AnnotatedString): TransformedText {
        val originalLength = text.text.length
        if (originalLength == 0) {
            return TransformedText(AnnotatedString(""), OffsetMapping.Identity)
        }
        return TransformedText(
            text = AnnotatedString(FIXED_MASK),
            offsetMapping = object : OffsetMapping {
                override fun originalToTransformed(offset: Int): Int =
                    ((offset.coerceIn(0, originalLength) * FIXED_MASK_LENGTH) / originalLength)
                        .coerceIn(0, FIXED_MASK_LENGTH)

                override fun transformedToOriginal(offset: Int): Int =
                    ((offset.coerceIn(0, FIXED_MASK_LENGTH) * originalLength) / FIXED_MASK_LENGTH)
                        .coerceIn(0, originalLength)
            }
        )
    }
}

/**
 * 安全 Key 输入框：不回显明文、不自动填充、不学习拼写。
 * 提供 >=48dp 的密文遮蔽模式切换键（按位圆点 / 隐藏长度，两种模式均绝不显示明文）与清空键；
 * TalkBack 仅播报安全输入状态，绝不播报真实 Key 内容。
 */
@Composable
fun SecureKeyInputField(
    holder: SecureKeyInput,
    modifier: Modifier = Modifier,
    testTag: String = "ai-input-key"
) {
    // 文本框内容永远只是占位符；真实字符只存在于 holder 的 CharArray 中。
    val currentLength = holder.length
    val expectedMask = SecureKeyInput.mask(currentLength)
    var fieldValue by remember(holder) {
        mutableStateOf(
            TextFieldValue(
                text = expectedMask,
                selection = TextRange(currentLength)
            )
        )
    }
    val syncedFieldValue = if (fieldValue.text == expectedMask) {
        fieldValue
    } else {
        TextFieldValue(text = expectedMask, selection = TextRange(expectedMask.length))
    }
    var hideLengthMask by remember(holder) { mutableStateOf(false) }

    LaunchedEffect(holder, currentLength) {
        if (fieldValue.text != expectedMask) {
            fieldValue = TextFieldValue(
                text = expectedMask,
                selection = TextRange(expectedMask.length)
            )
        }
    }

    DisposableEffect(holder) {
        onDispose {
            // 无论保存、取消、对话框关闭还是 Profile 切换导致离开组合，缓冲区立即清零。
            holder.clear()
        }
    }

    val fieldStateDesc = when {
        holder.isEmpty -> stringResource(R.string.settings_ai_key_state_empty)
        hideLengthMask -> stringResource(R.string.settings_ai_key_state_filled_hidden_length)
        else -> stringResource(R.string.settings_ai_key_state_filled_dots)
    }
    val maskToggleCd = stringResource(
        if (hideLengthMask) R.string.settings_ai_key_mask_show_dots_cd
        else R.string.settings_ai_key_mask_hide_length_cd
    )
    val maskToggleStateDesc = stringResource(
        if (hideLengthMask) R.string.settings_ai_key_mask_state_hidden_length
        else R.string.settings_ai_key_mask_state_dots
    )
    val clearCd = stringResource(R.string.settings_ai_key_clear_cd)

    OutlinedTextField(
        value = syncedFieldValue,
        onValueChange = { incoming ->
            val maskLength = holder.length
            val newText = incoming.text.replace("\n", "").replace("\r", "")
            // 绝不把占位符圆点 '•' 写入真实密钥缓冲区，防止外部 clear() 后残留圆点或输入法缓存污染 Key。
            val addedFragment = newText.filter { it != SecureKeyInput.MASK_CHAR }
            val maskCharCount = newText.length - addedFragment.length
            when {
                addedFragment.isNotEmpty() -> {
                    if (maskCharCount < maskLength) {
                        holder.deleteLast(maskLength - maskCharCount)
                    }
                    holder.appendFragment(addedFragment)
                }
                maskCharCount < maskLength -> {
                    holder.deleteLast(maskLength - maskCharCount)
                }
                else -> Unit
            }
            val nextMask = SecureKeyInput.mask(holder.length)
            fieldValue = TextFieldValue(text = nextMask, selection = TextRange(nextMask.length))
        },
        label = { Text(stringResource(R.string.settings_ai_key_label)) },
        supportingText = {
            Text(
                text = stringResource(R.string.settings_ai_key_supporting),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        trailingIcon = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = { hideLengthMask = !hideLengthMask },
                    modifier = Modifier
                        .defaultMinSize(
                            minWidth = TouchTargetTokens.MinTouchTarget,
                            minHeight = TouchTargetTokens.MinTouchTarget
                        )
                        .semantics { stateDescription = maskToggleStateDesc }
                        .testTag("$testTag-mask-toggle")
                ) {
                    Icon(
                        imageVector = if (hideLengthMask) {
                            Icons.Rounded.EnhancedEncryption
                        } else {
                            Icons.Rounded.VisibilityOff
                        },
                        contentDescription = maskToggleCd,
                        modifier = Modifier.size(TouchTargetTokens.IconLg)
                    )
                }
                IconButton(
                    onClick = {
                        holder.clear()
                        fieldValue = TextFieldValue(text = "", selection = TextRange.Zero)
                    },
                    enabled = !holder.isEmpty,
                    modifier = Modifier
                        .defaultMinSize(
                            minWidth = TouchTargetTokens.MinTouchTarget,
                            minHeight = TouchTargetTokens.MinTouchTarget
                        )
                        .testTag("$testTag-clear")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = clearCd,
                        modifier = Modifier.size(TouchTargetTokens.IconLg)
                    )
                }
            }
        },
        maxLines = 2,
        shape = RoundedCornerShape(RadiusTokens.Control),
        visualTransformation = if (hideLengthMask) {
            FixedBulletMaskTransformation
        } else {
            VisualTransformation.None
        },
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Password,
            autoCorrectEnabled = false
        ),
        modifier = modifier
            .fillMaxWidth()
            .semantics {
                password()
                stateDescription = fieldStateDesc
            }
            .testTag(testTag)
    )
}
