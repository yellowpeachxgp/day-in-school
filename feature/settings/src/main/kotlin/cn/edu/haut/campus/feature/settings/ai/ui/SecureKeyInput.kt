package cn.edu.haut.campus.feature.settings.ai.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue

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
 * 安全 Key 输入框：不回显明文、不自动填充、不学习拼写。
 * 输入 diff 只按「末尾追加 / 末尾删除」解释；任何变化后光标强制回末尾。
 */
@Composable
fun SecureKeyInputField(
    holder: SecureKeyInput,
    modifier: Modifier = Modifier,
    testTag: String = "ai-input-key"
) {
    // 文本框内容永远只是占位符；真实字符只存在于 holder 的 CharArray 中。
    var fieldValue by remember(holder) {
        mutableStateOf(
            TextFieldValue(
                text = SecureKeyInput.mask(holder.length),
                selection = TextRange(holder.length)
            )
        )
    }

    DisposableEffect(holder) {
        onDispose {
            // 无论保存、取消、对话框关闭还是 Profile 切换导致离开组合，缓冲区立即清零。
            holder.clear()
        }
    }

    OutlinedTextField(
        value = fieldValue,
        onValueChange = { incoming ->
            val maskLength = holder.length
            val newText = incoming.text
            when {
                newText.length > maskLength -> {
                    // 末尾追加：占位符之外的尾部即新片段（粘贴或逐键输入都走这里）。
                    holder.appendFragment(newText.substring(maskLength))
                }
                newText.length < maskLength -> {
                    holder.deleteLast(maskLength - newText.length)
                }
                else -> Unit
            }
            val nextMask = SecureKeyInput.mask(holder.length)
            fieldValue = TextFieldValue(text = nextMask, selection = TextRange(nextMask.length))
        },
        label = { Text("API Key（不回显 · 不进备份/日志/诊断）") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        modifier = modifier.fillMaxWidth().testTag(testTag)
    )
}
