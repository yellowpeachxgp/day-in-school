package cn.edu.haut.campus.core.database

import cn.edu.haut.campus.core.model.HomeCardModule

/** 首页布局只决定卡片排布。学校能力与服务许可还要在真正进入页面前核对。 */
fun AppPreferencesState.canOpenCampusLife(module: HomeCardModule, supportsHautServices: Boolean): Boolean =
    when (module) {
        HomeCardModule.STUDY_FOCUS -> focusEnabled
        HomeCardModule.DORM_ELECTRICITY -> supportsHautServices && utilitiesEnabled
        HomeCardModule.LIBRARY_CATALOG -> supportsHautServices && libraryNativeEnabled
        HomeCardModule.LIBRARY_SEAT -> supportsHautServices && librarySeatEnabled
        HomeCardModule.EMPTY_CLASSROOM, HomeCardModule.CAMPUS_COMMUNITY,
        HomeCardModule.COMPETITION_GUIDE, HomeCardModule.CAMPUS_DINING -> supportsHautServices
        else -> true
    }

fun AppPreferencesState.effectiveHiddenHomeCards(supportsHautServices: Boolean): Set<String> =
    hiddenHomeCards + HomeCardModule.entries.filterNot { canOpenCampusLife(it, supportsHautServices) }.map { it.id }
