package cn.edu.haut.campus.feature.settings.cloud.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import cn.edu.haut.campus.core.designsystem.xiaxia.XiaxiaButton as Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import cn.edu.haut.campus.core.designsystem.xiaxia.XiaxiaOutlinedButton as OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import cn.edu.haut.campus.core.designsystem.xiaxia.XiaxiaTextButton as TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.edu.haut.campus.core.campusservices.CampusCloudOidcHelper
import cn.edu.haut.campus.core.campusservices.NativeOidcLoginResult
import cn.edu.haut.campus.core.campusservices.XpeachCloudAccountProfile
import cn.edu.haut.campus.core.database.CloudLoginScope
import cn.edu.haut.campus.core.database.CloudLoginSupersededException
import cn.edu.haut.campus.core.designsystem.XPeachCard
import cn.edu.haut.campus.core.designsystem.XPeachGlassSurface
import cn.edu.haut.campus.core.designsystem.XPeachInsetDivider
import cn.edu.haut.campus.core.designsystem.XPeachTheme
import cn.edu.haut.campus.core.designsystem.tokens.MotionTokens
import cn.edu.haut.campus.core.designsystem.tokens.RadiusTokens
import cn.edu.haut.campus.core.designsystem.tokens.SizeTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.feature.settings.R
import cn.edu.haut.campus.feature.settings.cloud.state.XPeachCloudUiAction
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal fun interface NativeCloudLogin {
    suspend fun authenticate(identifier: String, password: String, totp: String?, installId: String): NativeOidcLoginResult
}

internal val nativeCloudLogin = NativeCloudLogin { identifier, password, totp, installId ->
    withContext(Dispatchers.IO) {
        CampusCloudOidcHelper.loginWithNativeOidcCredentials(
            identifier = identifier,
            password = password,
            totpCode = totp,
            installEphemeralId = installId
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun XpeachNativeOidcLoginDialog(
    actions: XPeachCloudUiAction,
    profileGeneration: Long,
    login: NativeCloudLogin,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val reducedMotion = XPeachTheme.reducedMotion
    val installEphemeralId = "eph_${actions.profileId}"

    var identifierInput by remember { mutableStateOf("") }
    var passwordInput by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var totpInput by remember { mutableStateOf("") }
    var needsTotp by remember { mutableStateOf(false) }

    var isSubmitting by remember { mutableStateOf(false) }
    var statusHint by remember { mutableStateOf("登录 XPeach 后可同步余额和云端预约记录") }
    var errorHint by remember { mutableStateOf<String?>(null) }
    var activeBrowserLogin by remember(actions, profileGeneration) {
        mutableStateOf(CloudBrowserLogin.current(actions.profileId, profileGeneration))
    }
    var browserRevocationFailed by remember(actions, profileGeneration) { mutableStateOf(false) }
    val receivedBrowserLogin by CloudBrowserLogin.receivedCallbacks.collectAsStateWithLifecycle()

    fun runLogin(hint: String, work: suspend () -> Unit) {
        if (isSubmitting || !actions.isCurrentProfileSession()) return
        isSubmitting = true
        errorHint = null
        statusHint = hint
        scope.launch {
            try {
                work()
            } catch (failure: Exception) {
                if (failure is CancellationException) throw failure
                if (actions.isCurrentProfileSession()) {
                    errorHint = if (failure is CloudLoginSupersededException) {
                        "云端会话已变化，请重新发起登录"
                    } else {
                        "登录未能完成，请重试"
                    }
                }
            } finally {
                isSubmitting = false
            }
        }
    }

    fun revokePendingBrowserLogin(): Boolean {
        val pending = activeBrowserLogin ?: return true
        if (!CloudBrowserLogin.discard(pending)) {
            browserRevocationFailed = true
            statusHint = "浏览器授权尚未撤销"
            errorHint = "未能撤销浏览器授权，请重试关闭"
            return false
        }
        activeBrowserLogin = null
        browserRevocationFailed = false
        return true
    }

    fun dismissLogin() {
        if (revokePendingBrowserLogin()) onDismiss()
    }

    suspend fun saveBinding(profile: XpeachCloudAccountProfile, owner: CloudLoginScope) {
        statusHint = "正在保存云账号…"
        actions.saveVerifiedXpeachCloudAccount(profile, owner)
        if (actions.isCurrentProfileSession()) dismissLogin()
    }

    fun resumeBrowserLogin() {
        if (browserRevocationFailed) return
        val pending = activeBrowserLogin ?: return
        runLogin("正在读取浏览器授权结果…") {
            val profile = CloudBrowserLogin.consume(pending, actions)
            if (profile == null) {
                statusHint = "请在系统浏览器完成授权"
            } else {
                activeBrowserLogin = null
                saveBinding(profile, pending.owner)
            }
        }
    }

    LaunchedEffect(receivedBrowserLogin, activeBrowserLogin, isSubmitting) {
        if (receivedBrowserLogin != null && receivedBrowserLogin === activeBrowserLogin) resumeBrowserLogin()
    }

    DisposableEffect(lifecycleOwner, activeBrowserLogin) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) resumeBrowserLogin()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun submitNativeLogin() {
        if (isSubmitting) return
        if (identifierInput.isBlank() || passwordInput.isBlank()) {
            errorHint = "请输入 XPeach 用户名（或邮箱）与登录密码"
            return
        }
        if (needsTotp && totpInput.trim().length < 6) {
            errorHint = "请输入 6 位两步验证码（或 2FA 恢复码）"
            return
        }
        if (!revokePendingBrowserLogin()) return
        runLogin("正在验证云账号…") {
            val owner = actions.captureCloudLoginScope()
            val result = login.authenticate(
                identifierInput.trim(),
                passwordInput,
                totpInput.trim().takeIf { it.isNotEmpty() },
                installEphemeralId
            )
            if (actions.captureCloudLoginScope() != owner) throw CloudLoginSupersededException()
            when (result) {
                is NativeOidcLoginResult.Success -> saveBinding(result.profile, owner)
                is NativeOidcLoginResult.TotpRequired -> {
                    needsTotp = true
                    statusHint = "密码验证通过，请继续输入 6 位两步验证码"
                    errorHint = result.message
                }
                is NativeOidcLoginResult.Failure -> {
                    errorHint = result.message
                    statusHint = "请核对账号信息后重试"
                }
            }
        }
    }

    Dialog(
        onDismissRequest = { if (!isSubmitting) dismissLogin() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        XPeachGlassSurface(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .imePadding(),
            shape = RoundedCornerShape(RadiusTokens.Dialog),
            containerColor = XPeachTheme.dialogSurfaceColor
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(SpacingTokens.PageHorizontal),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.SectionGap)
            ) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                ) {
                    Column(
                        modifier = Modifier.padding(end = SpacingTokens.Md),
                        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xxs)
                    ) {
                        Text(
                            text = stringResource(R.string.settings_sec_cloud_login_dialog_title),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.semantics { heading() }
                        )
                        Text(
                            text = statusHint,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    TextButton(
                        enabled = !isSubmitting,
                        onClick = { dismissLogin() },
                        contentPadding = PaddingValues(
                            horizontal = SpacingTokens.Regular,
                            vertical = SpacingTokens.Sm
                        ),
                        modifier = Modifier.defaultMinSize(
                            minWidth = TouchTargetTokens.TextActionButtonMinWidth,
                            minHeight = TouchTargetTokens.MinTouchTarget
                        )
                    ) {
                        Text(stringResource(R.string.settings_sec_action_close))
                    }
                }

                if (isSubmitting) {
                    if (reducedMotion) {
                        LinearProgressIndicator(
                            progress = { MotionTokens.ReducedMotionStaticLoadingProgress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(SizeTokens.ProgressTrackDefault)
                                .clip(CircleShape)
                        )
                    } else {
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(SizeTokens.ProgressTrackDefault)
                                .clip(CircleShape)
                        )
                    }
                }

                errorHint?.let { err ->
                    XPeachCard(containerColor = XPeachTheme.errorAccentCardColor) {
                        Text(
                            text = err,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                OutlinedTextField(
                    value = identifierInput,
                    onValueChange = { identifierInput = it },
                    label = { Text(stringResource(R.string.settings_sec_cloud_login_identifier_label)) },
                    singleLine = true,
                    shape = RoundedCornerShape(RadiusTokens.Control),
                    enabled = !isSubmitting,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Email,
                        imeAction = ImeAction.Next
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = passwordInput,
                    onValueChange = { passwordInput = it },
                    label = { Text(stringResource(R.string.settings_sec_cloud_login_password_label)) },
                    singleLine = true,
                    shape = RoundedCornerShape(RadiusTokens.Control),
                    enabled = !isSubmitting,
                    visualTransformation = if (showPassword) {
                        VisualTransformation.None
                    } else {
                        PasswordVisualTransformation()
                    },
                    trailingIcon = {
                        TextButton(
                            onClick = { showPassword = !showPassword },
                            contentPadding = PaddingValues(
                                horizontal = SpacingTokens.Md,
                                vertical = SpacingTokens.Xs
                            ),
                            modifier = Modifier.defaultMinSize(
                                minWidth = TouchTargetTokens.TextActionButtonMinWidth,
                                minHeight = TouchTargetTokens.MinTouchTarget
                            )
                        ) {
                            Text(
                                text = if (showPassword) {
                                    stringResource(R.string.settings_sec_cloud_login_hide_pwd)
                                } else {
                                    stringResource(R.string.settings_sec_cloud_login_show_pwd)
                                }
                            )
                        }
                    },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = if (needsTotp) ImeAction.Next else ImeAction.Done
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                if (needsTotp) {
                    OutlinedTextField(
                        value = totpInput,
                        onValueChange = { totpInput = it.trim() },
                        label = { Text(stringResource(R.string.settings_sec_cloud_login_totp_label)) },
                        placeholder = { Text(stringResource(R.string.settings_sec_cloud_login_totp_placeholder)) },
                        singleLine = true,
                        shape = RoundedCornerShape(RadiusTokens.Control),
                        enabled = !isSubmitting,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.NumberPassword,
                            imeAction = ImeAction.Done
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(
                            onClick = { needsTotp = true },
                            contentPadding = PaddingValues(
                                horizontal = SpacingTokens.Md,
                                vertical = SpacingTokens.Xs
                            ),
                            modifier = Modifier.defaultMinSize(
                                minWidth = TouchTargetTokens.TextActionButtonMinWidth,
                                minHeight = TouchTargetTokens.MinTouchTarget
                            )
                        ) {
                            Text(stringResource(R.string.settings_sec_cloud_login_totp_prompt))
                        }
                    }
                }

                Button(
                    enabled = !isSubmitting && !browserRevocationFailed &&
                        identifierInput.isNotBlank() && passwordInput.isNotBlank(),
                    onClick = { submitNativeLogin() },
                    shape = RoundedCornerShape(RadiusTokens.Control),
                    contentPadding = PaddingValues(
                        horizontal = SpacingTokens.Xl,
                        vertical = SpacingTokens.Regular
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = TouchTargetTokens.ActionButtonMinHeight)
                ) {
                    Text(
                        text = if (isSubmitting) {
                            stringResource(R.string.settings_sec_cloud_login_submitting)
                        } else {
                            stringResource(R.string.settings_sec_cloud_login_submit)
                        }
                    )
                }

                XPeachInsetDivider(verticalPadding = SpacingTokens.Xs)

                OutlinedButton(
                    enabled = !isSubmitting && !browserRevocationFailed,
                    onClick = {
                        if (revokePendingBrowserLogin()) runLogin("正在打开浏览器授权…") {
                            val owner = actions.captureCloudLoginScope()
                            val txn = withContext(Dispatchers.IO) {
                                CampusCloudOidcHelper.startRemoteMobileAuthTransaction(
                                    installEphemeralId = installEphemeralId
                                )
                            }
                            if (actions.captureCloudLoginScope() != owner) throw CloudLoginSupersededException()
                            activeBrowserLogin = CloudBrowserLogin.register(txn, owner)
                            statusHint = "请在系统浏览器完成授权，完成后将自动跳回 App"
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse(txn.authorizeUrl)).apply {
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                            )
                        }
                    },
                    shape = RoundedCornerShape(RadiusTokens.Control),
                    contentPadding = PaddingValues(
                        horizontal = SpacingTokens.Lg,
                        vertical = SpacingTokens.Regular
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = TouchTargetTokens.ActionButtonMinHeight)
                ) {
                    Text(stringResource(R.string.settings_sec_cloud_login_browser_btn))
                }
            }
        }
    }
}
