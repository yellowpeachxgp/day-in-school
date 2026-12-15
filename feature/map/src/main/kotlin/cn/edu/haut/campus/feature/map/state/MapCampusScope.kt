package cn.edu.haut.campus.feature.map.state

import cn.edu.haut.campus.core.domain.ClassroomBuildingResolver
import cn.edu.haut.campus.core.domain.SchoolDirectory
import cn.edu.haut.campus.core.location.CampusDetectionSource
import cn.edu.haut.campus.core.location.CampusGeofenceRecognizer
import cn.edu.haut.campus.core.location.CampusMapProviderRegistry
import cn.edu.haut.campus.core.location.DetectedCampusResult
import cn.edu.haut.campus.core.location.UserGeoLocation
import cn.edu.haut.campus.core.model.Building
import cn.edu.haut.campus.core.model.CustomCampusZone
import cn.edu.haut.campus.core.model.SchoolProfile

/** 旧区划格式只有学校名称。只认当前学校全名，未归属的区划保留原文，不猜所属学校。 */
internal class MapCampusScope(val school: SchoolProfile, private val storedZones: List<CustomCampusZone>) {
    val hasBuiltInMap = school.id == SchoolDirectory.HAUT_SCHOOL_ID &&
        CampusMapProviderRegistry.Default.resolve(school.id, school.primaryCampus?.id) != null
    val zones = storedZones.filter(::belongsHere)
    val available get() = hasBuiltInMap || zones.isNotEmpty()

    fun belongsHere(zone: CustomCampusZone): Boolean =
        zone.schoolName.trim() == school.displayName.trim() && zone.campusId.isNotBlank() &&
            zone.campusId != "auto" && !zone.campusId.contains("lianhuajie", ignoreCase = true) &&
            !zone.campusId.contains("songshan", ignoreCase = true)

    fun replaceZones(newZones: List<CustomCampusZone>): List<CustomCampusZone> =
        newZones.filter(::belongsHere).distinctBy { it.campusId } + storedZones.filterNot(::belongsHere)

    fun detect(
        place: MapPlaceTarget?,
        location: UserGeoLocation?,
        hints: List<String>,
        preference: String
    ): DetectedCampusResult {
        if (hasBuiltInMap) {
            return place?.detectCampus() ?: CampusGeofenceRecognizer.detectActiveCampus(
                location, zones, hints, preference
            )
        }
        val manual = zones.firstOrNull { it.campusId == preference }
        val nearby = location?.let { fix ->
            zones.firstOrNull { it.containsWgs84Point(fix.latitude, fix.longitude) }
        }
        val zone = manual ?: nearby ?: zones.firstOrNull()
        // 无图时仅保留占位状态；只有取得本机坐标并主动绘制时才显示通用街道底图。
        return DetectedCampusResult(
            campusId = zone?.campusId.orEmpty(),
            campusName = zone?.campusName.orEmpty(),
            centerLatitude = zone?.centerLatitude ?: location?.latitude ?: 0.0,
            centerLongitude = zone?.centerLongitude ?: location?.longitude ?: 0.0,
            source = if (manual == null && nearby != null) CampusDetectionSource.LIVE_GPS_CUSTOM_POLYGON
                else CampusDetectionSource.MANUAL_SELECTION,
            customZone = zone,
            isLowAccuracyGps = location != null && location.accuracyMeters > 90f,
            gpsAccuracyMeters = location?.accuracyMeters
        )
    }

    fun isLianhuajie(campus: DetectedCampusResult) = hasBuiltInMap && campus.customZone == null &&
        campus.campusId == SchoolDirectory.HAUT_LIANHUAJIE_CAMPUS_ID.value

    fun polygon(campus: DetectedCampusResult) = when {
        campus.customZone != null -> campus.customZone!!.polygonVertices
        isLianhuajie(campus) -> ClassroomBuildingResolver.HAUT_LIANHUAJIE_POLYGON
        hasBuiltInMap && campus.campusId == SchoolDirectory.HAUT_SONGSHANLU_CAMPUS_ID.value ->
            ClassroomBuildingResolver.HAUT_SONGSHANLU_POLYGON
        else -> emptyList()
    }

    fun buildings(campus: DetectedCampusResult, pool: List<Building>): List<Building> = when {
        campus.customZone != null -> campus.customZone!!.buildings.filter { it.campusId == campus.campusId }
        isLianhuajie(campus) -> pool.filter {
            it.campusId.isBlank() || it.campusId == "lianhuajie" || it.campusId == campus.campusId
        }
        hasBuiltInMap && campus.campusId == SchoolDirectory.HAUT_SONGSHANLU_CAMPUS_ID.value ->
            pool.filter { it.campusId == "songshanlu" || it.campusId == campus.campusId }
        else -> emptyList()
    }
}
