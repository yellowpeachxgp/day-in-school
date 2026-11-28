package cn.edu.haut.campus.feature.selectionsandbox.state

/** 选课沙盘一次性事件；不作为渲染状态保存。 */
sealed interface CourseSandboxUiEffect {
    data object NavigateBack : CourseSandboxUiEffect
}
