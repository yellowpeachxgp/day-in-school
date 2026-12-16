package cn.edu.haut.campus.feature.settings.moments.preview

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import cn.edu.haut.campus.core.campusservices.CampusCloudOidcHelper
import cn.edu.haut.campus.core.database.AppPreferencesState
import cn.edu.haut.campus.core.database.CloudIdentityBindingEntity
import cn.edu.haut.campus.core.designsystem.preview.CampusPreviewHarness
import cn.edu.haut.campus.core.model.AntiLostTagItem
import cn.edu.haut.campus.core.model.CampusMajorTrack
import cn.edu.haut.campus.core.model.CampusMomentsSnapshot
import cn.edu.haut.campus.core.model.MASKED_ON_REQUEST_MOMENTS_CONTACT
import cn.edu.haut.campus.core.model.MomentsContactMessage
import cn.edu.haut.campus.core.model.MomentsMatchedClue
import cn.edu.haut.campus.core.model.MomentsPostComment
import cn.edu.haut.campus.core.model.MomentsPostItem
import cn.edu.haut.campus.core.model.MomentsPostType
import cn.edu.haut.campus.core.model.MomentsTextbookListing
import cn.edu.haut.campus.core.model.StudentProfile
import cn.edu.haut.campus.feature.settings.moments.state.CampusMomentsUiAction
import cn.edu.haut.campus.feature.settings.moments.state.CampusMomentsUiState
import cn.edu.haut.campus.feature.settings.moments.ui.CampusMomentsScreenContent
import cn.edu.haut.campus.feature.settings.moments.ui.MomentsPostDetailDialog
import cn.edu.haut.campus.feature.settings.state.SettingsUiMatrix

/**
 * W0-06c 状态矩阵 fixtures。
 *
 * 覆盖统一矩阵：Loading、Empty、Content、Partial、Stale、可重试/不可重试 Error、
 * NeedsPermission、NeedsLogin、Offline、Unsupported。拆分首阶段保留原渲染分支，
 * 状态标记用于截图与后续 neon 状态语义核对。
 */
object CampusMomentsPreviewFixtures {
    val loading = CampusMomentsUiState(matrix = SettingsUiMatrix.Loading)
    val empty = CampusMomentsUiState(matrix = SettingsUiMatrix.Empty)
    val content = CampusMomentsUiState(matrix = SettingsUiMatrix.Content)
    val partial = CampusMomentsUiState(matrix = SettingsUiMatrix.Partial)
    val stale = CampusMomentsUiState(matrix = SettingsUiMatrix.Stale)
    val errorRetryable = CampusMomentsUiState(matrix = SettingsUiMatrix.error(retryable = true, message = "预览错误（可重试）"))
    val errorTerminal = CampusMomentsUiState(matrix = SettingsUiMatrix.error(retryable = false, message = "预览错误（不可重试）"))
    val needsPermission = CampusMomentsUiState(matrix = SettingsUiMatrix.NeedsPermission)
    val needsLogin = CampusMomentsUiState(matrix = SettingsUiMatrix.NeedsLogin)
    val offline = CampusMomentsUiState(matrix = SettingsUiMatrix.Offline)
    val unsupported = CampusMomentsUiState(matrix = SettingsUiMatrix.Unsupported)

    val matrixStates: Map<String, CampusMomentsUiState> = linkedMapOf(
        "loading" to loading,
        "empty" to empty,
        "content" to content,
        "partial" to partial,
        "stale" to stale,
        "error_retryable" to errorRetryable,
        "error_terminal" to errorTerminal,
        "needs_permission" to needsPermission,
        "needs_login" to needsLogin,
        "offline" to offline,
        "unsupported" to unsupported
    )

    // --- 阶段 N 增量富数据夹具与三套预览（不改动上方既有符号） ---

    val sampleStudentProfile = StudentProfile(
        id = "preview_student_moments",
        schoolId = "haut",
        displayName = "示例同学",
        major = "计算机科学与技术",
        enrollmentYear = 2024
    )

    val sampleDetailPost = MomentsPostItem(
        id = "preview_post_1",
        type = MomentsPostType.FOUND,
        title = "图书馆三楼西区拾到深蓝色保温杯",
        category = "水杯雨伞",
        campus = "莲花街校区",
        location = "图书馆三楼西区阅览桌",
        description = "今天上午自习结束后在靠窗座位发现，杯身贴有学校社团贴纸，已暂存图书馆一楼服务台，核对贴纸图案即可领取。",
        contact = MASKED_ON_REQUEST_MOMENTS_CONTACT,
        rewardNote = "请凭杯身贴纸特征联系核对",
        status = "OPEN",
        authorName = "热心同学A",
        likesCount = 6,
        favoritesCount = 2,
        comments = listOf(
            MomentsPostComment(
                id = "preview_comment_1",
                authorName = "路过同学B",
                content = "刚刚在一楼服务台登记本看到记录了，失主可以直接带校园卡去核对。",
                createdAt = "09:40"
            )
        ),
        matchedClues = listOf(
            MomentsMatchedClue(
                id = "preview_post_2",
                type = MomentsPostType.LOST,
                title = "寻深蓝色保温杯（带贴纸）",
                location = "图书馆三楼",
                contact = MASKED_ON_REQUEST_MOMENTS_CONTACT,
                matchScore = 88
            )
        ),
        createdAt = "今天 09:15",
        contactVisibility = "ON_REQUEST",
        hasProtectedContact = true
    )

    val ownerPost = sampleDetailPost.copy(
        isOwner = true, canManage = true, viewerRole = "OWNER", pendingContactRequestsCount = 2,
        contact = "本人核对方式", hasProtectedContact = false
    )
    val viewerBinding = CloudIdentityBindingEntity(
        profileId = "preview", cloudUserId = "preview_viewer", ssoIssuer = "", ssoSubject = "",
        displayName = "示例同学", peachBalanceMicropeach = 0L, linkedAtEpochMillis = 1L, updatedAtEpochMillis = 1L
    )

    val samplePosts: List<MomentsPostItem> = listOf(
        sampleDetailPost,
        MomentsPostItem(
            id = "preview_post_2",
            type = MomentsPostType.LOST,
            title = "寻校园一卡通与灰色卡套",
            category = "证件",
            campus = "莲花街校区",
            location = "一餐厅二楼至31号楼沿途",
            description = "午饭后步行回教学楼途中遗失，卡套内仅含校园卡与宿舍门禁卡，如拾到麻烦联系或放至一餐厅值班台。",
            contact = "一餐厅一楼失物招领台留言",
            status = "OPEN",
            authorName = "同学C",
            likesCount = 3,
            favoritesCount = 1,
            createdAt = "昨天 13:20",
            contactVisibility = "PUBLIC",
            hasProtectedContact = false
        )
    )

    val sampleBooks: List<MomentsTextbookListing> = listOf(
        MomentsTextbookListing(
            id = "preview_book_1",
            title = "数据结构（C语言版）",
            isbn = "978-7-302-00001-0",
            authorPublisher = "示例出版社",
            courseName = "数据结构",
            majorTrack = CampusMajorTrack.CS_AI_SOFTWARE,
            campus = "莲花街校区",
            conditionLabel = "含笔记",
            priceYuan = 16,
            originalPriceYuan = 49,
            deliveryMode = "校内自提",
            contact = "莲花街北苑菜鸟驿站旁当面交接"
        )
    )

    val sampleAntiLostTags: List<AntiLostTagItem> = listOf(
        AntiLostTagItem(
            id = "preview_tag_1",
            tagCode = "HAUT-TAG-SAMPLE01",
            itemName = "银色金属U盘",
            category = "数码",
            campus = "莲花街校区",
            ownerName = "示例同学",
            ownerContact = "通过认领页留言联系",
            returnNote = "如在机房拾到请交至实验楼值班室，万分感谢",
            status = "NORMAL",
            isOwner = true,
            canManage = true
        )
    )

    val sampleContactRequests: List<CampusCloudOidcHelper.MomentsContactRequestDto> = listOf(
        CampusCloudOidcHelper.MomentsContactRequestDto(
            id = "preview_req_1",
            postId = sampleDetailPost.id,
            senderUserId = "preview_user_2",
            senderName = "失主同学D",
            message = "你好，保温杯背面是绿色校徽贴纸，请问方便在图书馆一楼服务台核对吗？",
            contactInfo = "核对后约定交接",
            status = "PENDING",
            replyMessage = null,
            initiatorContact = null,
            createdAt = "今天 09:32",
            messages = listOf(
                MomentsContactMessage(
                    id = "preview_msg_1",
                    senderRole = "REQUESTER",
                    senderName = "失主同学D",
                    content = "你好，保温杯背面是绿色校徽贴纸，请问方便在图书馆一楼服务台核对吗？",
                    createdAt = "09:32"
                )
            )
        )
    )

    val competingRequests = sampleContactRequests + sampleContactRequests.first().copy(
        id = "preview_req_2", senderUserId = "preview_user_3", senderName = "另一位申请人",
        message = "我的杯子底部有名字缩写，可以核对吗？", messages = emptyList()
    )

    val richSnapshot = CampusMomentsSnapshot(
        updatedAt = "2026-09-01 09:45",
        posts = samplePosts,
        bookListings = sampleBooks,
        antiLostTags = sampleAntiLostTags,
        favoritePostIds = setOf("preview_post_2")
    )

    val richContent = CampusMomentsUiState(
        matrix = SettingsUiMatrix.Content,
        prefs = AppPreferencesState(
            campusMomentsSnapshot = richSnapshot
        ),
        studentProfile = sampleStudentProfile
    )

    val stageNMatrix: Map<String, CampusMomentsUiState> = linkedMapOf(
        "loading" to richContent.copy(matrix = SettingsUiMatrix.Loading),
        "empty" to CampusMomentsUiState(
            matrix = SettingsUiMatrix.Empty,
            prefs = AppPreferencesState(campusMomentsSnapshot = CampusMomentsSnapshot()),
            studentProfile = sampleStudentProfile
        ),
        "content" to richContent,
        "partial" to richContent.copy(matrix = SettingsUiMatrix.Partial),
        "stale" to richContent.copy(matrix = SettingsUiMatrix.Stale),
        "error_retryable" to richContent.copy(
            matrix = SettingsUiMatrix.error(retryable = true, message = "互助广场拉取超时，请稍后重试")
        ),
        "error_terminal" to richContent.copy(
            matrix = SettingsUiMatrix.error(retryable = false, message = "互助广场服务暂不可用")
        ),
        "needs_permission" to richContent.copy(matrix = SettingsUiMatrix.NeedsPermission),
        "needs_login" to richContent.copy(matrix = SettingsUiMatrix.NeedsLogin),
        "offline" to richContent.copy(matrix = SettingsUiMatrix.Offline),
        "unsupported" to richContent.copy(matrix = SettingsUiMatrix.Unsupported)
    )

    val previewActions: CampusMomentsUiAction = object : CampusMomentsUiAction {
        override suspend fun currentCloudUserId(): String = "preview_viewer"
        override suspend fun refreshCampusMomentsSnapshot(): Result<CampusMomentsSnapshot> =
            Result.success(richSnapshot)

        override suspend fun publishMomentsPost(
            type: MomentsPostType,
            title: String,
            category: String,
            campus: String,
            location: String,
            description: String,
            contact: String,
            rewardNote: String,
            contactVisibility: String
        ): Result<MomentsPostItem> = Result.success(sampleDetailPost)

        override suspend fun addMomentsComment(
            postId: String,
            content: String,
            contactHint: String,
            clientMessageId: String?
        ): Result<MomentsPostItem> = Result.success(sampleDetailPost)

        override suspend fun submitMomentsContactRequest(
            postId: String,
            message: String,
            contactInfo: String,
            clientMessageId: String?
        ): Result<CampusCloudOidcHelper.MomentsContactRequestDto> =
            Result.success(sampleContactRequests.first())

        override suspend fun fetchMomentsContactRequestsResult(
            postId: String
        ): CampusCloudOidcHelper.MomentsContactRequestsListResult =
            CampusCloudOidcHelper.MomentsContactRequestsListResult(requests = sampleContactRequests.filter { it.postId == postId }, loaded = true)

        override suspend fun claimLegacyMomentsPostOwnership(
            postId: String,
            claimToken: String
        ): Result<MomentsPostItem> = Result.success(sampleDetailPost)

        override suspend fun handleMomentsContactRequestAction(
            postId: String,
            requestId: String,
            action: String,
            replyMessage: String?,
            reason: String?,
            clientMessageId: String?
        ): Result<CampusCloudOidcHelper.MomentsContactRequestDto> =
            Result.success(sampleContactRequests.first())

        override suspend fun reportMomentsPost(postId: String, reason: String): Result<Boolean> =
            Result.success(true)

        override suspend fun toggleMomentsPostLike(postId: String) = Unit
        override suspend fun toggleMomentsPostFavorite(postId: String) = Unit
        override suspend fun toggleMomentsPostResolved(postId: String, expectedResolved: Boolean): Result<Boolean> = Result.success(true)
        override suspend fun deleteMomentsPost(postId: String): Result<Boolean> = Result.success(true)

        override suspend fun publishMomentsBookListing(
            title: String,
            isbn: String,
            authorPublisher: String,
            courseName: String,
            majorTrack: CampusMajorTrack,
            campus: String,
            conditionLabel: String,
            priceYuan: Int,
            originalPriceYuan: Int,
            deliveryMode: String,
            contact: String
        ): Result<MomentsTextbookListing> = Result.success(sampleBooks.first())

        override suspend fun toggleMomentsBookFavorite(bookId: String) = Unit
        override suspend fun toggleMomentsBookSold(bookId: String): Result<Boolean> = Result.success(true)
        override suspend fun deleteMomentsBookListing(bookId: String): Result<Boolean> = Result.success(true)

        override suspend fun upsertAntiLostTag(
            tagCode: String,
            itemName: String,
            category: String,
            campus: String,
            ownerContact: String,
            returnNote: String,
            status: String
        ): Result<AntiLostTagItem> = Result.success(sampleAntiLostTags.first())

        override suspend fun reportAntiLostTagFound(
            tagCode: String,
            finderName: String,
            foundLocation: String,
            finderContact: String,
            message: String
        ): Result<Boolean> = Result.success(true)
    }
}

@Preview(name = "CampusMoments Light")
@Composable
private fun CampusMomentsLightPreview() {
    CampusPreviewHarness(darkTheme = false, fontScale = 1f, reduceMotion = true) {
        CampusMomentsScreenContent(
            state = CampusMomentsPreviewFixtures.richContent,
            actions = CampusMomentsPreviewFixtures.previewActions,
            onBack = {}
        )
    }
}

@Preview(name = "CampusMoments Dark")
@Composable
private fun CampusMomentsDarkPreview() {
    CampusPreviewHarness(darkTheme = true, fontScale = 1f, reduceMotion = true) {
        CampusMomentsScreenContent(
            state = CampusMomentsPreviewFixtures.richContent,
            actions = CampusMomentsPreviewFixtures.previewActions,
            onBack = {}
        )
    }
}

@Preview(name = "CampusMoments Font200")
@Composable
private fun CampusMomentsFont200Preview() {
    CampusPreviewHarness(darkTheme = false, fontScale = 2.0f, reduceMotion = true) {
        CampusMomentsScreenContent(
            state = CampusMomentsPreviewFixtures.richContent,
            actions = CampusMomentsPreviewFixtures.previewActions,
            onBack = {}
        )
    }
}

@Preview(name = "CampusMomentsDetail Light")
@Composable
private fun CampusMomentsDetailLightPreview() {
    CampusPreviewHarness(darkTheme = false, fontScale = 1f, reduceMotion = true) {
        MomentsPostDetailDialog(
            post = CampusMomentsPreviewFixtures.sampleDetailPost,
            matchedClues = CampusMomentsPreviewFixtures.sampleDetailPost.matchedClues,
            contactRequests = CampusMomentsPreviewFixtures.sampleContactRequests,
            isMine = false,
            viewerCloudUserId = "preview_viewer",
            onDismiss = {},
            onCopyContact = {},
            onJumpToCluePost = {},
            onToggleResolved = {},
            onDelete = {}
        )
    }
}

@Preview(name = "本人发布与多条认领线索")
@Composable
private fun MomentsOwnerPreview() {
    val fixtures = CampusMomentsPreviewFixtures
    CampusPreviewHarness(reduceMotion = true) {
        MomentsPostDetailDialog(
            post = fixtures.ownerPost,
            matchedClues = emptyList(),
            contactRequests = fixtures.competingRequests,
            isMine = true,
            viewerCloudUserId = fixtures.viewerBinding.cloudUserId,
            onDismiss = {},
            onCopyContact = {},
            onJumpToCluePost = {},
            onToggleResolved = {},
            onDelete = {}
        )
    }
}
