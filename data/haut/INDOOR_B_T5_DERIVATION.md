# HAUT 5号楼室内路网派生说明（W6-03）

> 状态：UNVERIFIED 试点草稿；不是校方确认数据，不是现场踏勘结果，也不能用于宣称无障碍可用。

## 公开输入

- 河南工业大学官方校园 GIS：https://gis.haut.edu.cn/cmipsh5/#/
- 5号楼（feature 12868）1F–5F 公开室内平面图：
  https://gis.haut.edu.cn/cmgis-server/map/v1/mapdata/indoorSource/12868?floorid=<0..4>&unionAll=true
- 宿主既有 W1-07 校园目录中 5号楼的 legacy 入口标签（“南门大厅”“西门通道”）；只借用标签，不把建筑中心坐标冒充入口坐标。

检索日期：2026-11-29；复核截止：2027-05-29。

## 派生规则

1. 楼层 item 使用 W1-07 稳定 ID 约定：haut/lianhuajie/floor/b_t5-f<1..5>，floorIndex 采用 1F=1。
2. 房间、楼梯、电梯节点只来自公开 GIS 有名称的 Polygon；坐标为对应多边形质心。room_category 保留在 item summary，不得被解读为开放状态或用途承诺。
3. 走廊连接点由房间/楼梯/电梯质心投影到公开 corridor polygon 的最近点生成；近似重合点按 1m 内聚类。
4. 同层连接边先计算走廊点之间的直线可见性；采样点允许 corridor polygon 外 2m 以内的矢量缝隙容差，再按每个节点最近 3 条可见边稀疏化，并用 Kruskal 只补足连通缺口。边长为公开坐标推导的水平距离。
5. 跨楼层边按相邻楼层同类楼梯/电梯多边形坐标的最近匹配生成。distanceMeters 是明确标注的通行成本估计：楼梯 6m、电梯 4m，加少量横向偏移修正；它不是实测距离。
6. 1F 入口坐标由 corridor polygon 南/西极值点派生，再与 legacy 入口标签作弱匹配。UI 必须继续显示“坐标待核验”和 UNVERIFIED。
7. 公开 GIS 未声明电梯运行、无障碍、门禁或楼梯开放状态，因此 accessible 一律缺省；无障碍模式不得把缺省值当成可用。

## 诚实边界

- 该包验证的是“公开几何可派生出一栋楼的可查询候选拓扑”，不是校方导航服务复刻。
- 派生拓扑可能绕路、漏连或把矢量缝隙误判为可通行；找不到路线时必须 fail-closed。
- 后续人工复核应逐层检查房间命名、入口、楼梯/电梯连通和走廊可见性，再逐条提升核验等级；不得批量把当前包改为 SOURCE_CONFIRMED。
