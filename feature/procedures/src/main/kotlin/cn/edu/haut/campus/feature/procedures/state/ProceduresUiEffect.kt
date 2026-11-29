package cn.edu.haut.campus.feature.procedures.state

/** 办事导航一次性平台/导航效果；ViewModel 不直接打开地图、浏览器或剪贴板。 */
sealed interface ProceduresUiEffect {
    data class OpenMap(val query: String?, val label: String) : ProceduresUiEffect
    data class OpenUrl(val url: String, val sourceItemId: String? = null) : ProceduresUiEffect
    data class CopyText(val label: String, val text: String) : ProceduresUiEffect
}
