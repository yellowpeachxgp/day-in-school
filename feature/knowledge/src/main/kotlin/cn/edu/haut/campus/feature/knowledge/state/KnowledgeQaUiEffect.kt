package cn.edu.haut.campus.feature.knowledge.state

/** 课程问答一次性导航/平台事件；不进入渲染状态，绝不携带 Key、consent token 或出站全文副本。 */
sealed interface KnowledgeQaUiEffect {
    data class OpenMaterial(val materialId: String) : KnowledgeQaUiEffect
    data object NavigateToLogin : KnowledgeQaUiEffect
    data object RequestFilePermission : KnowledgeQaUiEffect
}
