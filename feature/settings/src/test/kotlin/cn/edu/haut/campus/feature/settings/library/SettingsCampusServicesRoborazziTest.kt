package cn.edu.haut.campus.feature.settings.library

import cn.edu.haut.campus.core.designsystem.preview.CampusPreviewHarness
import cn.edu.haut.campus.feature.settings.dorm.preview.DormElectricityPreviewFixtures
import cn.edu.haut.campus.feature.settings.dorm.ui.DormElectricityScreenContent
import cn.edu.haut.campus.feature.settings.emptyclassroom.preview.EmptyClassroomPreviewFixtures
import cn.edu.haut.campus.feature.settings.emptyclassroom.ui.EmptyClassroomScreenContent
import cn.edu.haut.campus.feature.settings.library.catalog.preview.LibraryCatalogPreviewFixtures
import cn.edu.haut.campus.feature.settings.library.catalog.ui.LibraryCatalogScreenContent
import cn.edu.haut.campus.feature.settings.library.seat.preview.LibrarySeatPreviewFixtures
import cn.edu.haut.campus.feature.settings.library.seat.ui.LibrarySeatBookingScreenContent
import cn.edu.haut.campus.feature.settings.schoolcenter.preview.SchoolCenterPreviewFixtures
import cn.edu.haut.campus.feature.settings.schoolcenter.ui.SchoolCenterScreenContent
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * N-02c 设置校园生活服务（馆藏检索 / 图书馆选座 / 空教室 / 宿舍水电 / 学校中心）
 * 浅色、深色、200% 大字号与关键降级/演练态（SIMULATED / DERIVED / ESTIMATED / UNVERIFIED / STALE）
 * Roborazzi 黄金基线测试（共 18 张；只允许在 `<devbox>` Linux 录制）。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = RobolectricDeviceQualifiers.Pixel5)
class SettingsCampusServicesRoborazziTest {

    @Test
    fun libraryCatalog_content_light() {
        captureRoboImage {
            CampusPreviewHarness(darkTheme = false, reduceMotion = true) {
                LibraryCatalogScreenContent(
                    state = LibraryCatalogPreviewFixtures.richContent,
                    onBack = {}
                )
            }
        }
    }

    @Test
    fun libraryCatalog_content_dark() {
        captureRoboImage {
            CampusPreviewHarness(darkTheme = true, reduceMotion = true) {
                LibraryCatalogScreenContent(
                    state = LibraryCatalogPreviewFixtures.richContent,
                    onBack = {}
                )
            }
        }
    }

    @Test
    fun libraryCatalog_content_font200() {
        captureRoboImage {
            CampusPreviewHarness(darkTheme = false, fontScale = 2f, reduceMotion = true) {
                LibraryCatalogScreenContent(
                    state = LibraryCatalogPreviewFixtures.richContent,
                    onBack = {}
                )
            }
        }
    }

    @Test
    fun libraryCatalog_detail_light() {
        captureRoboImage {
            CampusPreviewHarness(darkTheme = false, reduceMotion = true) {
                LibraryCatalogScreenContent(
                    state = LibraryCatalogPreviewFixtures.richDetail,
                    onBack = {}
                )
            }
        }
    }

    @Test
    fun librarySeat_workbench_light() {
        captureRoboImage {
            CampusPreviewHarness(darkTheme = false, reduceMotion = true) {
                LibrarySeatBookingScreenContent(
                    state = LibrarySeatPreviewFixtures.richContent,
                    actions = LibrarySeatPreviewFixtures.previewActions,
                    onBack = {},
                    clock = LibrarySeatPreviewFixtures.fixedClock,
                    initialTargetHour = 8,
                    initialTargetMinute = 30,
                    initialMockDrillStep = 2
                )
            }
        }
    }

    @Test
    fun librarySeat_workbench_dark() {
        captureRoboImage {
            CampusPreviewHarness(darkTheme = true, reduceMotion = true) {
                LibrarySeatBookingScreenContent(
                    state = LibrarySeatPreviewFixtures.richContent,
                    actions = LibrarySeatPreviewFixtures.previewActions,
                    onBack = {},
                    clock = LibrarySeatPreviewFixtures.fixedClock,
                    initialTargetHour = 8,
                    initialTargetMinute = 30,
                    initialMockDrillStep = 2
                )
            }
        }
    }

    @Test
    fun librarySeat_workbench_font200() {
        captureRoboImage {
            CampusPreviewHarness(darkTheme = false, fontScale = 2f, reduceMotion = true) {
                LibrarySeatBookingScreenContent(
                    state = LibrarySeatPreviewFixtures.richContent,
                    actions = LibrarySeatPreviewFixtures.previewActions,
                    onBack = {},
                    clock = LibrarySeatPreviewFixtures.fixedClock,
                    initialTargetHour = 8,
                    initialTargetMinute = 30,
                    initialMockDrillStep = 1
                )
            }
        }
    }

    @Test
    fun librarySeat_loadingMatrix_light() {
        captureRoboImage {
            CampusPreviewHarness(darkTheme = false, reduceMotion = true) {
                LibrarySeatBookingScreenContent(
                    state = LibrarySeatPreviewFixtures.loading,
                    actions = LibrarySeatPreviewFixtures.previewActions,
                    onBack = {},
                    clock = LibrarySeatPreviewFixtures.fixedClock
                )
            }
        }
    }

    @Test
    fun emptyClassroom_content_light() {
        captureRoboImage {
            CampusPreviewHarness(darkTheme = false, reduceMotion = true) {
                EmptyClassroomScreenContent(
                    state = EmptyClassroomPreviewFixtures.richContent,
                    onNavigateToMapWithRoom = {},
                    onBack = {},
                    nowProvider = { EmptyClassroomPreviewFixtures.fixedNow }
                )
            }
        }
    }

    @Test
    fun emptyClassroom_content_dark() {
        captureRoboImage {
            CampusPreviewHarness(darkTheme = true, reduceMotion = true) {
                EmptyClassroomScreenContent(
                    state = EmptyClassroomPreviewFixtures.richContent,
                    onNavigateToMapWithRoom = {},
                    onBack = {},
                    nowProvider = { EmptyClassroomPreviewFixtures.fixedNow }
                )
            }
        }
    }

    @Test
    fun emptyClassroom_content_font200() {
        captureRoboImage {
            CampusPreviewHarness(darkTheme = false, fontScale = 2f, reduceMotion = true) {
                EmptyClassroomScreenContent(
                    state = EmptyClassroomPreviewFixtures.richContent,
                    onNavigateToMapWithRoom = {},
                    onBack = {},
                    nowProvider = { EmptyClassroomPreviewFixtures.fixedNow }
                )
            }
        }
    }

    @Test
    fun dormElectricity_content_light() {
        captureRoboImage {
            CampusPreviewHarness(darkTheme = false, reduceMotion = true) {
                DormElectricityScreenContent(
                    state = DormElectricityPreviewFixtures.richContent,
                    actions = DormElectricityPreviewFixtures.previewActions,
                    onBack = {}
                )
            }
        }
    }

    @Test
    fun dormElectricity_content_dark() {
        captureRoboImage {
            CampusPreviewHarness(darkTheme = true, reduceMotion = true) {
                DormElectricityScreenContent(
                    state = DormElectricityPreviewFixtures.richContent,
                    actions = DormElectricityPreviewFixtures.previewActions,
                    onBack = {}
                )
            }
        }
    }

    @Test
    fun dormElectricity_content_font200() {
        captureRoboImage {
            CampusPreviewHarness(darkTheme = false, fontScale = 2f, reduceMotion = true) {
                DormElectricityScreenContent(
                    state = DormElectricityPreviewFixtures.richContent,
                    actions = DormElectricityPreviewFixtures.previewActions,
                    onBack = {}
                )
            }
        }
    }

    @Test
    fun dormElectricity_staleBanner_light() {
        captureRoboImage {
            CampusPreviewHarness(darkTheme = false, reduceMotion = true) {
                DormElectricityScreenContent(
                    state = DormElectricityPreviewFixtures.staleCachedContent,
                    actions = DormElectricityPreviewFixtures.previewActions,
                    onBack = {}
                )
            }
        }
    }

    @Test
    fun schoolCenter_directory_light() {
        captureRoboImage {
            CampusPreviewHarness(darkTheme = false, reduceMotion = true) {
                SchoolCenterScreenContent(
                    state = SchoolCenterPreviewFixtures.richDirectoryContent,
                    directory = SchoolCenterPreviewFixtures.previewDirectory,
                    onBack = {}
                )
            }
        }
    }

    @Test
    fun schoolCenter_directory_dark() {
        captureRoboImage {
            CampusPreviewHarness(darkTheme = true, reduceMotion = true) {
                SchoolCenterScreenContent(
                    state = SchoolCenterPreviewFixtures.richDirectoryContent,
                    directory = SchoolCenterPreviewFixtures.previewDirectory,
                    onBack = {}
                )
            }
        }
    }

    @Test
    fun schoolCenter_detailUnverified_font200() {
        captureRoboImage {
            CampusPreviewHarness(darkTheme = false, fontScale = 2f, reduceMotion = true) {
                SchoolCenterScreenContent(
                    state = SchoolCenterPreviewFixtures.richDetailUnverifiedContent,
                    directory = SchoolCenterPreviewFixtures.previewDirectory,
                    onBack = {}
                )
            }
        }
    }
}
