package cn.edu.haut.campus.feature.map.simulation

// 来源为 CampusMapNavigator 的莲花街南部子图，底本 71036f79，路网文件修订于 2026-11-15。
// 只取已有节点、两端都在片区内的边及有明确入口对应的楼宇。没有实时开放信息。
internal object TeachingDistrict {
    const val sourceRevision = "71036f79"
    const val sourceDate = "2026-11-15"
    const val south = "r_gate_south"
    const val west = "r_c_west_gate"
    val points = listOf(
        Junction("r_gate_south", "莲花街南门广场", 34.82872, 113.54532),
        Junction("r_s_west", "实训南环路口", 34.82932, 113.54230),
        Junction("r_s_t1_w", "中轴西侧南路口", 34.82932, 113.54420),
        Junction("r_s_axis", "南门中轴路口", 34.82932, 113.54532),
        Junction("r_s_t4", "4教南路口", 34.82932, 113.54642),
        Junction("r_s_t3", "3教南路口", 34.82932, 113.54785),
        Junction("r_t2_gate", "32号楼（土建楼）入口", 34.83052, 113.53908),
        Junction("r_t1_gate", "31号楼（电气信息楼）入口", 34.83052, 113.54058),
        Junction("r_t4_gate", "4号教学楼入口", 34.83002, 113.54642),
        Junction("r_t3_gate", "3号教学楼入口", 34.82971, 113.54785),
        Junction("r_m_west_s", "西门南侧步道", 34.83060, 113.53685),
        Junction("r_m_dorm_s", "生活区南路口", 34.83060, 113.53880),
        Junction("r_m_cant_s", "四餐厅南路口", 34.83060, 113.54135),
        Junction("r_m_eng_s", "实训中心南路口", 34.83060, 113.54230),
        Junction("r_m_t1_n", "中轴西侧林荫道", 34.83060, 113.54420),
        Junction("r_m_axis", "教学区中轴十字", 34.83060, 113.54532),
        Junction("r_m_t2_s", "4教北侧路口", 34.83060, 113.54642),
        Junction("r_m_t3_n", "3教北路口", 34.83060, 113.54785),
        Junction("r_eng_gate", "实训中心入口", 34.83123, 113.54230),
        Junction("r_c_west_gate", "长椿路西门广场", 34.83185, 113.53675),
        Junction("r_c_dorm_m", "公寓区中路路口", 34.83185, 113.53880),
        Junction("r_c_cant_gate", "第四餐厅路口", 34.83185, 113.54135),
        Junction("r_c_eng_n", "实训中心北路口", 34.83185, 113.54230),
        Junction("r_c_lib_w", "图书馆西侧步道", 34.83185, 113.54420),
        Junction("r_c_lib_s", "图书馆南广场", 34.83185, 113.54565),
        Junction("r_c_t2_n", "东中轴景观路口", 34.83185, 113.54642),
        Junction("r_c_east", "东环中路路口", 34.83185, 113.54785),
        Junction("r_lib_gate", "图书馆主入口", 34.83210, 113.54570),
        Junction("r_cant_door", "第四学生餐厅入口", 34.83226, 113.54130),
    ).associateBy { it.id }

    val streets = listOf(
        Street("r_gate_south", "r_s_axis", "南门迎宾大道"),
        Street("r_s_west", "r_s_t1_w", "南环主干道"),
        Street("r_s_t1_w", "r_s_axis", "南环主干道"),
        Street("r_s_axis", "r_s_t4", "南环主干道"),
        Street("r_s_t4", "r_s_t3", "南环主干道"),
        Street("r_m_dorm_s", "r_t2_gate", "32号楼北侧步道"),
        Street("r_t2_gate", "r_t1_gate", "31-32号楼连廊步道"),
        Street("r_t1_gate", "r_m_cant_s", "31号楼东侧步道"),
        Street("r_s_t4", "r_t4_gate", "4教西侧通道"),
        Street("r_t4_gate", "r_m_t2_s", "4教北侧通道"),
        Street("r_s_t3", "r_t3_gate", "3教南侧广场"),
        Street("r_t3_gate", "r_m_t3_n", "3教东环步道"),
        Street("r_m_west_s", "r_m_dorm_s", "南生活区步道"),
        Street("r_m_dorm_s", "r_m_cant_s", "南生活区步道"),
        Street("r_m_cant_s", "r_m_eng_s", "实训南路"),
        Street("r_m_eng_s", "r_m_t1_n", "教学区中路"),
        Street("r_m_t1_n", "r_m_axis", "教学区中路"),
        Street("r_m_axis", "r_m_t2_s", "教学区中路"),
        Street("r_m_t2_s", "r_m_t3_n", "教学区中路"),
        Street("r_s_west", "r_m_eng_s", "实训西路"),
        Street("r_m_eng_s", "r_eng_gate", "实训西路"),
        Street("r_eng_gate", "r_c_eng_n", "实训西路"),
        Street("r_s_t1_w", "r_m_t1_n", "中轴西侧林荫道"),
        Street("r_m_t1_n", "r_c_lib_w", "图书馆西路"),
        Street("r_s_axis", "r_m_axis", "校园中轴大道"),
        Street("r_m_axis", "r_c_lib_s", "校园中轴大道"),
        Street("r_m_t2_s", "r_c_t2_n", "东中轴步行道"),
        Street("r_m_t3_n", "r_c_east", "东环路"),
        Street("r_c_west_gate", "r_c_dorm_m", "西门景观大道"),
        Street("r_c_dorm_m", "r_c_cant_gate", "生活区主干道"),
        Street("r_c_cant_gate", "r_c_eng_n", "中心景观大道"),
        Street("r_c_eng_n", "r_c_lib_w", "中心景观大道"),
        Street("r_c_lib_w", "r_c_lib_s", "中心景观大道"),
        Street("r_c_lib_s", "r_c_t2_n", "中心景观大道"),
        Street("r_c_t2_n", "r_c_east", "中心景观大道"),
        Street("r_c_lib_s", "r_lib_gate", "图书馆南广场步道"),
        Street("r_c_cant_gate", "r_cant_door", "四餐厅通道"),
        Street("r_m_west_s", "r_c_west_gate", "西环路"),
        Street("r_m_dorm_s", "r_c_dorm_m", "公寓东路"),
        Street("r_m_cant_s", "r_c_cant_gate", "餐厅东路"),
    )

    val entrances = mapOf(
        "b_t1" to "r_t1_gate",
        "b_t2" to "r_t2_gate",
        "b_t3" to "r_t3_gate",
        "b_t4" to "r_t4_gate",
        "b_lib" to "r_lib_gate",
        "b_canteen4" to "r_cant_door",
    )
}
