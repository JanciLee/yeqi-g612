# 「夜栖 · G612」暗夜侘寂（Nocturnal Wabi-Sabi）UI/UX 重构设计规范

> **定位**：面向卧室熄灯后 OLED 屏幕的商业级极简智能睡眠伴侣 App。
> **核心原则**：在 **100% 保持现有功能、协议、状态机与全部安全护栏零改动** 的前提下，将界面从“工程暗黑工具”升维为“有呼吸感、黑陶炭墨质感与东方静谧美学的夜间器物”。
> **适用栈**：Jetpack Compose + Material 3（Compose BOM `2024.12.01`，仅使用内置 `material-icons-core` 与原生 `Canvas`，**不新增第三方依赖**）。

---

## 一、核心美学哲学与色板体系（Nocturnal Wabi-Sabi）

### 1.1 美学基调
- **灵感意象**：京都月夜枯山水、手工黑陶（Sumi）、障子纸后微弱的暖灯、青瓷釉色、亚麻织物纹理。
- **OLED 夜间护眼法则**：
  - **拒绝死板纯黑 + 高饱和霓虹**：底层不用冰冷 `#000000` 配高饱和橙/蓝，改用极深微暖**濡羽炭墨 `#0B0A09`**（OLED 发光极低且无视觉割裂感），上层浮起**焙茶灰 `#141311`** 纸感卡片。
  - **发丝细线替代厚重投影（Hairline over Elevation）**：全应用 `shadowElevation = 0.dp`，仅靠极细微的明度阶梯 + `0.75.dp` 温润细边框界定层次。
  - **克制的动态呼吸**：动效如呼吸般缓慢柔和（`400ms–3200ms`），杜绝弹跳与高频闪烁。

### 1.2 精确 Hex Color Tokens（直接落入 `ui/Theme.kt`）

| Token 名称 | Hex 值 | 东方意象 | 用途说明 |
| :--- | :--- | :--- | :--- |
| `SumiBg` | `#0B0A09` | 濡羽炭墨 | 全局背景、Scaffold 底色、底部导航底色 |
| `SumiSurface` | `#141311` | 焙茶深灰 | 一级卡片（PanelBox）、抽屉（Sheet）、浮条底色 |
| `SumiElevated` | `#1C1A17` | 烟灰黑陶 | 气囊垫块默认态、输入槽底色、二级嵌套容器 |
| `SumiHairline` | `#2A2723` | 焦茶细线 | `0.75.dp` 卡片描边、中缝织物虚线、图表参考线 |
| `SumiTrack` | `#22201D` | 炭灰轨道 | 进度条底轨、滑块底轨、未填充刻度 |
| `WashiInk` | `#EAE5DC` | 素和纸暖白 | 主标题、核心正文、活跃数值 |
| `KareMuted` | `#968F84` | 枯草灰 | 次级说明、标签、未选中导航、副标题 |
| `MossFaint` | `#5E5951` | 苔藓暗灰 | 禁用态文字、弱提示、标尺数字 |
| `KaresansuiGold` | `#C9A46C` | 枯山水沙金 | **主强调色**：设定值、选中态描边、主确认动作、单侧锁定印记 |
| `GoldTint` | `#C9A46C` (12% α) | 宣纸微光 | 选中态底色、活跃分段胶囊底色、调实按钮柔底 |
| `CeladonMist` | `#7D989B` | 月釉青 | **次强调色**：实时压力水墨曲线、柔软倾向、调柔按钮、作用域徽章 |
| `CeladonTint` | `#7D989B` (12% α) | 溪雾微染 | 调柔按钮柔底、压力曲线渐变顶色（22% α → 0% α） |
| `TerracottaRed` | `#B86A54` | 陶土暗朱砂 | **安全停止 & 警示色**：「停止后续调节」按钮、`Phase.Uncertain` 状态提示 |
| `MossReady` | `#7F9A7C` | 苔青 | 连接状态 `Phase.Ready` 呼吸微光点（低饱和不刺眼） |
| `LeftSideDot` | `#7D989B` | 左席冷印 | 左席顶部极简 5dp 识别点（微妙冷色调） |
| `RightSideDot` | `#C9A46C` | 右席暖印 | 右席顶部极简 5dp 识别点（微妙暖色调） |
| `LockedVeil` | `#0B0A09` (48% α) | 淡墨薄纱 | 单侧落锁时的视觉压暗与宠物锁背景遮罩 |

> **气囊软硬度自然色阶（1500 Pa → 7500 Pa）**：
> 垫块背景随 `goal` 在 `SumiElevated (#1C1A17)` 上叠加极克制的矿物色微染，表达触觉软硬：
> - 偏柔（1500–3000 Pa）：向 `CeladonMist` 混入 `4% → 10%` 极淡青釉；
> - 适中（3500–4500 Pa）：温润炭墨本色 `#1D1B18`；
> - 偏实（5000–7500 Pa）：向 `KaresansuiGold` 混入 `5% → 14%` 温润陶沙。

---

## 二、排版、留白与器物细节（Typography, Spacing & Shape）

### 2.1 字体与数字策略
不引入外部字体文件，直接利用 Android 系统无衬线（Noto Sans CJK）配合字重与字距营造日式呼吸感：
- **品牌印记（「夜 栖」）**：`20.sp`，`FontWeight.Light`，`letterSpacing = 5.sp`，颜色 `WashiInk`。
- **页面主标题 / 卡片标题**：`16.sp`，`FontWeight.Medium`，`letterSpacing = 1.sp`，颜色 `WashiInk`。
- **和风眉标（Eyebrow，如「左 席」「基 线 软 硬」「床 垫 校 准」）**：`12.sp`，`FontWeight.Normal`，`letterSpacing = 2.sp`，颜色 `KareMuted`。
- **核心气压数字（所有 `Pa`、步数、倒计时）**：必须统一设置 `fontFeatureSettings = "tnum"`（等宽数字），**彻底消除 1–2 Hz 实时气压更新时的数字横向抖动**。
  - 大号数值（如齐平设定、拇指条主读数）：`22.sp`，`FontWeight.Light`，`tnum`。
  - 垫块设定数值：`14.sp`，`FontWeight.Medium`，`tnum`。
  - 实测次级数值：`12.sp`，`FontWeight.Normal`，`tnum`。
- **辅助说明文案**：`12.sp`，`lineHeight = 18.sp`，颜色 `KareMuted`。

### 2.2 留白、圆角与边框规范
- **页面水平边距**：`18.dp`（窄屏 `<360dp` 时可收敛至 `14.dp`）。
- **卡片外间距**：`16.dp`；卡片内边距：`18.dp`；内部元素间距：`12.dp`。
- **圆角体系**：
  - `CardShape = RoundedCornerShape(22.dp)`（外层容器、抽屉顶部圆角 `26.dp`）
  - `PadShape = RoundedCornerShape(14.dp)`（气囊垫块、基线档位卡、主按钮）
  - `PillShape = RoundedCornerShape(50)`（分段选择器、胶囊徽章、宠物锁芯片、解锁轨道）
- **发丝边框**：所有卡片与垫块统一使用 `BorderStroke(0.75.dp, SumiHairline)`；选中态升级为 `BorderStroke(1.dp, KaresansuiGold.copy(alpha = 0.85f))`。

### 2.3 图标风格规范
由于项目仅引入 `material-icons-core`，**禁止使用笨重的默认 Filled 图标堆砌**：
- 优先使用 `Icons.Default` 中最克制的几个基础图标，或用 `ui/WabiIcons.kt` 中 **10~15 行原生 `Canvas` 绘制的 `1.35.dp` 极细圆头禅意线条图标**（如：床榻图标、波纹预设图标、器物/校准图标、极简开锁/落锁图标、微小编辑笔图标），视觉高级感立竿见影。

---

## 三、关键界面重构蓝图（逐页 1:1 规范）

### 3.1 全局顶栏（TopBar）与底部导航（BottomBar）

#### 顶栏（极简双行，一眼见心）
1. **第一行**（`height = 52.dp`，水平 `18.dp`）：
   - **左侧**：品牌名「夜 栖」（`letterSpacing = 5.sp`） + `12.dp` 间距 + 极细竖线（`0.75.dp × 14.dp`, `SumiHairline`） + `12.dp` 间距 + **连接状态胶囊（可点击直达「设备」页）**：
     - 左侧为一个 **`7.dp` 呼吸微光点**：
       - `Phase.Ready`：`MossReady`，带缓慢 `3200ms` 无限正弦呼吸光晕（外圈 `alpha: 0.10f ↔ 0.35f`）；
       - `Phase.Connecting` / `reconnecting`：`CeladonMist`，`1400ms` 柔和脉冲；
       - `Phase.Uncertain`：`TerracottaRed`，静态警示；
       - 其他未连接态：`MossFaint`，静态暗点。
     - 文字：`G612 · {状态短语}`（`13.sp`，`maxLines = 1`）。
   - **右侧**：**宠物强锁极简胶囊**（`PillShape`，`height = 34.dp`，`BorderStroke(0.75.dp, ...)`）：
     - 未开启：炭墨透明底 + `SumiHairline` 细边 + `KareMuted` 锁图标与「宠物锁」；
     - 强锁已开（未锁态）：`GoldTint` 底 + `KaresansuiGold` 细边与「强锁已开」；
     - 已上锁（`control.locked`）：`KaresansuiGold` 微暖底或高亮细边 + 「已上锁」，此时不可直接点按关闭（保持 `!busy && !control.locked` 约束）。
2. **第二行（状态摘要条）**：
   - `state.message`，`12.sp`，`KareMuted`（`Phase.Uncertain` 时为 `TerracottaRed`），底部留 `8.dp` 空白与下方一条极细发丝分割线（`0.5.dp`, `SumiHairline.copy(alpha = 0.6f)`）。点击同样跳转至「设备」页。

#### 底部导航栏（极简禅意三项）
- 仅在 `!busy` 时显示（`busy` 时整块让位给「执行进度与停止浮条」）。
- 顶部一条 `0.5.dp` `SumiHairline` 分割线，背景 `SumiBg`，高度约 `62.dp` + `navigationBarsPadding()`。
- 三个 Tab（文案直觉克制，搭配 `1.35.dp` 极细禅意图标）：
  1. **床席**（首页整床与单区调节）
  2. **预设**（基线三档、一键齐平、自定义预设、快照恢复）
  3. **设备**（扫描绑定、方向校准、安全限位、诊断）
- **选中态设计**：取消 Material 默认的厚重药丸指示背景（`indicatorColor = Color.Transparent`），改为**图标与文字点亮为 `KaresansuiGold`，文字下方浮现一枚 `4.dp × 4.dp` 极简沙金圆点**。

---

### 3.2 首页「床席」（`Bed.kt`）—— 核心主舞台

#### 顶部控制条（紧凑一行 + 一行）
1. **作用域分段胶囊（`ScopePicker`）**：
   - 胶囊底轨 `SumiSurface` + `0.75.dp SumiHairline`；三等分「双人整床 / 仅左侧 / 仅右侧」；选中项为 `SumiElevated` + `0.75.dp KaresansuiGold.copy(0.45f)` 细框 + `KaresansuiGold` 文字。
2. **视图切换与图例行**：
   - 左侧标题：`床 榻 承 托`（舒适度模式）或 `实 时 墨 韵`（压力曲线模式），`14.sp`，`letterSpacing = 1.5.sp`，`WashiInk`。
   - 右侧**胶囊式双态切换钮**：`舒适度 ⇄ 压力图`（`PillShape`, `SumiSurface`, 细边 `SumiHairline`，文字 `KaresansuiGold`）。
   - 图例极简一行：舒适度模式显示 `柔 · 青釉` — `实 · 沙金`；压力图模式显示 `● 实测 Pa`（`CeladonMist`）与 `┄ 目标 Pa`（`KaresansuiGold`）。

#### 双人床榻俯视抽象图腾（核心视觉焦点）
- **外层床榻画框**：`SumiSurface` 底色，`22.dp` 圆角，`0.75.dp SumiHairline` 边框，内边距 `10.dp`。
  - **顶部床头暗示线**：在床榻容器最上方居中绘制一条极细微弧或圆角横条（`width = 44%`, `height = 3.dp`, `SumiHairline`），配极小字 `床 头`（`10.sp`, `MossFaint`, `letterSpacing = 3.sp`），无声传达床榻俯视朝向（当用户去「设备」页开启「首尾翻转」时，心理模型极其清晰）。
- **双席并列与织物中缝**：
  - `Scope.BOTH` 时，左右两席通过 `Row` 并列，中间留 `10.dp` 呼吸留白，并在正中用 `Canvas` 绘制一条 **`0.75.dp` 垂直虚线织物缝线**（`PathEffect.dashPathEffect(floatArrayOf(6f, 6f))`, `SumiHairline`）。
  - `Scope.LEFT` 或 `Scope.RIGHT` 时，单席居中舒展占满宽度。
- **单侧顶栏（嵌入床榻顶部）**：
  - 左侧：`5.dp` 冷暖微点（左 `LeftSideDot` / 右 `RightSideDot`） + `左 席` / `右 席`（`13.sp`, `letterSpacing = 2.sp`）。
  - 右侧：**单侧独立锁微胶囊**（`height = 28.dp`, `PillShape`）：
    - 未锁：无底色，`MossFaint` 极细开锁图标 + 「锁定」；
    - 已锁：`GoldTint` 底 + `0.75.dp KaresansuiGold` 细边 + `KaresansuiGold` 闭锁图标 + 「已锁」。
- **单侧落锁态视觉**：
  - 当 `side in control.sides` 时，该侧 6 个垫块与曲线整体应用 `graphicsLayer { alpha = 0.44f }` 柔和压暗，垫块不可点选（严格保留 `enabled = !control.locked && !locked && state.task == null`），呈现“静置封印”的优雅质感。
- **6 个气囊区垫块（1 区 → 6 区）**：
  - 纵向排列，间距 `6.dp`，每块高度 `52.dp`（舒适度模式）或 `44.dp`（压力图模式，给上方曲线留足呼吸空间），圆角 `14.dp`。
  - **底色**：按 `goal` 在 `SumiElevated` 上做极轻微的矿物冷暖混色（见 1.2 节）。
  - **选中态**：`BorderStroke(1.dp, KaresansuiGold)` + 背景叠一层微弱宣纸光晕 `GoldTint`。
  - **内容布局**：
    - 上行：左侧 `control.names[zone]`（`13.sp`, `WashiInk`, `maxLines = 1, Ellipsis`）；右侧等宽数字：
      - 舒适度模式：`${goal ?: "—"}`（`14.sp`, `KaresansuiGold`, `tnum`）；
      - 压力图模式：`${live ?: "—"}`（`12.sp`, `CeladonMist`, `tnum`） + ` / ` + `${goal ?: "—"}`（`13.sp`, `KaresansuiGold`, `tnum`）。
    - 下行（舒适度模式）：用一条 **`3.dp` 高度的圆角连续微光刻槽** 替代原版 13 个零碎小方块：
      - 槽底为 `SumiTrack`；
      - 填充比例 `((goal - 1500f) / 6000f).coerceIn(0f, 1f)`；
      - 填充渐变色：`Brush.horizontalGradient(listOf(CeladonMist, KaresansuiGold))`，末端微光柔和，既一眼读出软硬程度，又极其干净高级。

#### 实时压力「枯山水 / 水墨曲线」视图（`PressureCanvas`）
- 位于每侧垫块上方，高度 `138.dp`，内边距 `horizontal = 8.dp, vertical = 10.dp`。
- **Canvas 绘制层级（从底到顶）**：
  1. **3 条水平参考发丝线**：`0.5.dp`，`SumiHairline.copy(alpha = 0.7f)`。
  2. **水墨山峦渐变填充**：沿实测平滑三次贝塞尔曲线闭合至底边，填充 `Brush.verticalGradient(listOf(CeladonMist.copy(alpha = 0.24f), Color.Transparent))`。
  3. **实测主曲线**：`CeladonMist`，`2.dp` 线宽，`StrokeCap.Round`，节点之间用平滑三次贝塞尔连接，数据变化用 `animateFloatAsState(tween(420))` 丝滑过渡。
  4. **目标设定虚线**：`KaresansuiGold.copy(alpha = 0.85f)`，`1.25.dp` 线宽，`dashPathEffect(floatArrayOf(10f, 8f))`。
  5. **曲线数据节点**：每个有效实测点绘制双层圆点（外圈 `4.dp` `SumiSurface` 留白隔离 + 内芯 `2.5.dp` `CeladonMist`）。
- 曲线下方为极简标尺：`1  2  3  4  5  6`（`10.sp`, `MossFaint`, `tnum`）。

#### 下半屏单手拇指控制台（`Thumb`）
- 当 `page == 0 && selected != null && !busy && !control.locked` 时，在底部导航栏正上方通过 `AnimatedVisibility(enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically())` 展开。
- 外观：`SumiSurface` 背景，顶部圆角 `22.dp`，顶部 `0.75.dp KaresansuiGold.copy(0.35f)` 温润微光边。
- **第一行（分区信息与对比）**：
  - 左：`左3 · 腰部`（`15.sp`, `WashiInk`）+ 极简编辑铅笔微钮（`32.dp` 触控区，弹出重命名 `AlertDialog`，保持原 10 字限制与“留空恢复默认”逻辑）。
  - 右：若 `state.waitSeconds > 0` 显示 `冷却 ${state.waitSeconds}s`（`TerracottaRed`, `tnum`）；否则显示双行或紧凑对比：`设定 ${value ?: "—"} Pa`（`KaresansuiGold`, `16.sp`, `tnum`）+ 若有实测值附 `实测 ${live} Pa`（`CeladonMist`, `11.sp`, `tnum`）+ `×` 收起图标。
- **第二行（单手防抖调节条）**：
  - 左右双按钮等宽，高度 `52.dp`，圆角 `14.dp`，间距 `12.dp`：
    - 左按钮：**「调柔  − 500」**——底色 `CeladonTint`，边框 `0.75.dp CeladonMist.copy(0.55f)`，文字 `CeladonMist`；
    - 右按钮：**「调实  + 500」**——底色 `GoldTint`，边框 `0.75.dp KaresansuiGold.copy(0.6f)`，文字 `KaresansuiGold`；
  - 禁用态（超出 `control.limits` / 冷却中 / 未就绪 / 侧锁）：底色 `SumiTrack`，无高亮边，文字 `MossFaint`。
  - **交互铁律**：仅响应单击 `onClick`，长按绝不连发。

---

### 3.3 「预设」页（`Scenes.kt`）—— 心境与习惯

1. **顶部**：沿用统一的 `ScopePicker`（双人整床 / 仅左侧 / 仅右侧）。
2. **基线三档卡片组（`Firmness`）**：
   - 区块眉标：`基 线 软 硬  ·  {scope.label}`。
   - 三张并排等宽和风质感卡片（高度 `104.dp`，圆角 `16.dp`，间距 `10.dp`，`SumiElevated` + `0.75.dp SumiHairline`）：
     - **柔** · `2000 Pa` · 副标 `云端承托`（顶部一条 `2.dp` 极短 `CeladonMist` 微标）
     - **衡** · `4000 Pa` · 副标 `自然贴合`（顶部一条 `2.dp` 中等 `WashiInk.copy(0.45f)` 微标）
     - **实** · `6000 Pa` · 副标 `稳固护脊`（顶部一条 `2.dp` 较长 `KaresansuiGold` 微标）
   - 超出 `control.limits` 范围的档位自动降低透明度至 `0.38f` 并禁用点击。
   - 底部小字保留软限位提示。
3. **一键齐平 + 回溯上一步**：
   - **一键齐平卡片**：
     - 眉标：`一 键 齐 平  ·  {scope.label}`；
     - 居中步进器：左右两枚 `44.dp` 圆形细线按钮（`−` / `+`），中央大号等宽数字 `${target} Pa`（`24.sp`, `FontWeight.Light`, `KaresansuiGold`, `tnum`）；
     - 主操作钮（`48.dp`, `PadShape`, `GoldTint` + `0.75.dp KaresansuiGold`）：`预览齐平至 ${target} Pa`。
   - **回溯上一步（写前快照恢复）横条**：
     - 独立轻卡片（`SumiSurface`, `16.dp` 圆角, `0.75.dp SumiHairline`），左侧标题 `回溯上一步` + 副文 `恢复上批已确认改动的分区（不受上方范围影响）`，右侧胶囊按钮 `恢复`（`control::restore`）。
4. **保存当前设定**：
   - 极简和纸输入框（`OutlinedTextField` 定制为 `SumiElevated` 底、`SumiHairline` 未聚焦边、`KaresansuiGold` 聚焦边）+ 按钮「保存为预设 / 覆盖同名预设」。
5. **我的预设列表（带迷你软硬轮廓 Sparkline！）**：
   - 区块眉标：`我 的 预 设  ·  {count}`。
   - 空态：居中极简留白文字「尚无自定义预设，调好床席后可留存心境」。
   - 每张预设卡片：
     - 顶行：预设名（`16.sp`, `WashiInk`） + 作用域微胶囊（`CeladonMist` 细字） + 极简删除图标按钮；
     - **中段：迷你轮廓缩略图（`PresetSparklineCanvas`，高度 `40.dp`）**：
       - 用 `Canvas` 绘制该预设 6 区（单侧）或 12 区（双侧：左席 `CeladonMist` 曲线 + 右席 `KaresansuiGold` 曲线，或左右并排两组 6 根极细圆角柱）的软硬轮廓！
       - 缩略图下方保留极小号等宽数字行（`11.sp`, `MossFaint`, `tnum`），兼顾美感与精确可读性。
     - 底行：满宽细线按钮 `预览应用 · ${preset.scope.label}`。

---

### 3.4 「设备」页（`Devices.kt`）—— 器物与校准

1. **我的床垫（连接卡片）**：
   - 眉标：`我 的 床 垫`。
   - 已绑定时：设备名（`17.sp`, `WashiInk`）+ MAC 地址（`12.sp`, `KareMuted`, `tnum`）；右侧附当前连接态微光徽章。
   - 操作按钮按主次排布：重新连接（`GoldTint` 主按钮）、断开连接（细线按钮）、忘记设备（弱文字按钮 `KareMuted`）。
   - 扫描/更换床垫按钮 + 发现设备列表（每项带极细发丝底分割线 + 「连接并绑定」按钮）。
   - 底部保留后台保活与原厂 App 互斥提示。
2. **床垫方向校准（含实时微型床榻方向示意图！）**：
   - 眉标：`床 垫 方 向 校 准`。
   - 若 `state.task != null`，顶部显示 `TerracottaRed` 提示：「正在调节，任务结束后才能更改方向。」
   - **微型床榻方向示意图（`OrientationDiagramCanvas`，高度 `108.dp`）**：
     - 用 `Canvas` 绘制一个精致的双人床榻俯视简图，顶部有床头枕位标识；
     - 实时根据 `orientation.swapSides` 与 `orientation.reverseHeadFoot` 渲染：
       - 左右两席显示当前映射后的物理通道归属（例如正常态显示左席 `A1 → A6`、右席 `B1 → B6`；开启左右互换后两席颜色印记与标识对调；开启首尾翻转后箭头反转指向床头并标示 `6 → 1`）；
       - 让用户无需在脑中做空间心算，拨动开关即刻眼见为实。
   - 下方两行温润 `Switch`（选中轨道 `KaresansuiGold.copy(0.35f)`、滑块 `KaresansuiGold`）：
     - `左右镜像互换` + 说明文案；
     - `首尾顺序翻转（床垫倒装）` + 说明文案。
3. **安全软限位**：
   - 眉标：`安 全 软 限 位`。
   - 顶部增加一条 **只读区间可视化标尺（`1500 — 7500 Pa`）**：总轨 `SumiTrack`，当前允许区间 `[limits.low, limits.high]` 用 `CeladonMist → KaresansuiGold` 柔和渐变高亮，直观呈现安全窗口。
   - 下方保留精确的「下限 / 上限」`500 Pa` 步进器（防止手滑误拖导致限位突变），配日常建议说明。
4. **调节余量与系统诊断**：
   - 眉标：`调 节 与 诊 断`。
   - 5 分钟步数预算：`5 分钟内还可调节 ${state.remaining} / 24 步`（`tnum`） + 极细 `4.dp` 圆角进度条（`KaresansuiGold`）。
   - 冷却提示、引擎阶段与同步计数（`设定 X/16 · 实时压力 Y/12`，`tnum`）。
   - 触觉反馈 `Switch`。

---

### 3.5 三大关键浮层（安全护栏的优雅呈现）

#### 1. 差异预览确认抽屉（`DifferenceSheet`）
- `ModalBottomSheet`，底色 `SumiSurface`，顶部圆角 `26.dp`，拖拽把手为 `36.dp × 3.dp` `SumiHairline`。
- **头部**：标题 `确认调节 · ${scope}`（`20.sp`, `WashiInk`）；副行 `本批 ${count} 步 · 约 ${(count * 3 + 1) / 2} 秒 · 共 ${plan.total} 步`（`KaresansuiGold`, `tnum`）。若分批则附 `KareMuted` 说明。
- **变更手账清单**：
  - 每项为极简一行，底部 `0.5.dp SumiHairline` 分隔：
    - 左：`左3 · 腰部`（`14.sp`, `WashiInk`）；
    - 右：`${before} → ${after} Pa`（`tnum`, `WashiInk` / `KareMuted`）+ 极简微标签（`本批` 用 `KaresansuiGold` / `后续` 用 `MossFaint` / `终值 X` 用 `CeladonMist`）。
- **核心交互：「长按 1 秒确认本批」水墨渐进填充胶囊**：
  - 高度 `56.dp`，圆角 `PillShape`，底色 `SumiElevated`，边框 `1.dp KaresansuiGold.copy(0.65f)`（冷却或额度不足时为 `SumiTrack` 无高亮边）。
  - **长按渐进动效**：使用协程或 `Animatable(0f)` 在按下 `onPress` 时于 `1000ms` 内从 `0f` 线性推至 `1f`，在按钮底层以 `KaresansuiGold` 从左至右平滑填满光幕；松手未满 1 秒立即回弹归零；满 1 秒触发 `control.confirm(plan)`。
  - 文字随状态切换（保留原有 4 种状态文案：冷却额度不足 / 冷却 X 秒 / 保持按住… / 长按 1 秒确认本批）。
  - 下方弱文字按钮「取消」。

#### 2. 执行进度与「停止后续调节」常驻浮条（`Execution`）
- **绝对最高优先级**：只要 `state.task != null`，无论处于哪一页、无论宠物锁是否开启，底部始终固定显示此浮条（且隐藏底部导航栏，避免误切走）。
- 外观：`SumiSurface` 背景，顶部 `1.dp TerracottaRed.copy(0.45f)` 温润警示边，圆角顶角 `22.dp`，内边距 `18.dp`。
- 上行：`本批已确认  ${state.done} / ${task.steps.size} 步`（`tnum`） + 右侧百分比或步进细条（`4.dp` 高，`KaresansuiGold` 填充）。
- **核心停止按钮**：满宽，`minHeight = 58.dp`，圆角 `16.dp`，底色 **`TerracottaRed (#B86A54)`**，文字 `WashiInk (#EAE5DC)`，`18.sp`，`FontWeight.SemiBold`，`letterSpacing = 2.sp`——「停止后续调节」。沉稳、醒目、夜视绝不刺眼。
- 底部小字：`已发出的指令可能仍会生效`（`11.sp`, `KareMuted`）。

#### 3. 宠物强锁态与滑动解锁（`Unlock`）
- 当 `!busy && control.locked` 时，在底部导航栏上方展示：
  - 容器为 `SumiSurface` + `0.75.dp KaresansuiGold.copy(0.35f)` 细边，内边距 `16.dp`。
  - 提示语：`向右滑至尽头解锁  ·  闲置 30 秒回锁`（`12.sp`, `KaresansuiGold`, `letterSpacing = 0.5.sp`）。
  - **滑动轨道**：高度 `54.dp`，`PillShape`，底色 `SumiTrack`，细边 `SumiHairline`。
    - 拖动过程中，轨道左侧至滑块位置渐亮填充 `GoldTint`；
    - 滑块为 `46.dp` 圆形 `KaresansuiGold` 钮（内嵌纤细深色右箭头 `→`），四周留 `4.dp` 轨道内距，顺滑跟手。
    - **严格保留防误触算法**：`fromLeft = it.x < size.width * 0.25f`，且 `onDragEnd` 时 `fromLeft && progress >= 0.95f` 才触发 `control.unlock()`，否则回弹归零。
- **铁律**：宠物锁永远不会覆盖或阻塞 `Execution` 的「停止后续调节」按钮。

---

## 四、给 Codex 的 Jetpack Compose 实现约束清单

### 4.1 推荐文件拆分（仅限 `ui/` 目录）
- `ui/Theme.kt`：Color Tokens、`WabiColorScheme`、`WabiTypography`、通用圆角常量、基础容器 `WabiCard`、`WabiScopePicker`、`WabiStepper`、`WabiSwitch`。
- `ui/WabiCanvas.kt`：集中封装所有原生 `Canvas` 绘制组件：
  - `BreathingDot`（连接状态呼吸微光点）
  - `PressureMountainCanvas`（实时压力水墨贝塞尔曲线 + 目标虚线）
  - `PresetSparklineCanvas`（预设迷你 6/12 区轮廓缩略图）
  - `OrientationDiagramCanvas`（方向校准实时微型床榻示意图）
  - 极细禅意线条图标（床席、预设、设备、开锁/闭锁、编辑笔）
- `ui/NightApp.kt`：顶栏、极简底栏、主 Scaffold、执行停止浮条、滑动解锁条、拇指控制台。
- `ui/Bed.kt`：双人床榻俯视抽象图腾、单侧独立锁、6 区气囊垫块。
- `ui/Scenes.kt`：基线三档卡片、一键齐平、回溯上一步、保存与我的预设列表、`DifferenceSheet`（含 1 秒渐进填充长按按钮）。
- `ui/Devices.kt`：设备绑定与扫描、方向校准（集成示意图）、安全软限位（含区间标尺）、诊断与触觉开关。

### 4.2 性能与重组防抖约束（1–2 Hz 气压更新）
1. `Controller.timer` 每 100ms 会触发 `publish()`，且实测压力每 0.5–1 秒跳动一次。
2. **禁止在顶层 `NightApp` 或整张卡片频繁读取 `status.live` 引发无关重组**：
   - 将实时压力图封装在独立的 `PressureMountainCanvas(liveProvider = { control.status.live }, ...)` 或只在需要显示 `live` 的叶子 Composable 内读取；
   - 在 `Canvas` 中用 `remember` 缓存 `Path()` 与 `PathEffect.dashPathEffect(...)`，避免在 `DrawScope` 每帧重复分配大对象；
   - 呼吸微光动画（`rememberInfiniteTransition`）只在 `Phase.Ready / Connecting / reconnecting` 时启用，静态状态不运行动画；
   - 所有动态数字严格设置 `fontFeatureSettings = "tnum"`，避免文字宽度变化引发父布局 `Measure` 抖动。

### 4.3 屏幕适配与无障碍约束
- **窄屏兼容（360dp 宽）**：双人模式下左右两席各有约 `152dp` 宽度，垫块内分区名限制 `maxLines = 1, overflow = TextOverflow.Ellipsis`，右侧数值用紧凑 `tnum` 不折行；压力图模式垫块中 `live / goal` 字体为 `12.sp / 13.sp`，绝不挤压溢出。
- **大屏/平板兼容**：外层滚动内容可套 `widthIn(max = 560.dp)` 并居中，防止超宽屏下床榻被横向拉扯失真。
- **Edge-to-Edge**：顶栏保留 `statusBarsPadding()`，底栏与 `DifferenceSheet` 保留 `navigationBarsPadding()`，与 `MainActivity.enableEdgeToEdge` 完美契合。
- **触控热区**：所有核心操作按钮（调柔/调实、停止后续调节、长按确认、解锁轨道）高度 `>= 52.dp`，图标微按钮保持 `>= 40.dp` 触控热区。

### 4.4 不可逾越的安全与架构红线
- **严禁修改以下文件及逻辑**：`Controller.kt`、`LocalStore.kt`、`ZoneOrientationMapper.kt`、`ConnectionService.kt`、`ConnectionSession.kt`、`MainActivity.kt`、`engine/*`、`protocol/*`、`transport/*`。
- **100% 保留以下安全护栏行为**：
  1. 单区微调仅单击 ±500 Pa，长按绝不连发；
  2. 批量变更（基线三档、一键齐平、自定义预设、快照恢复）必须经 `DifferenceSheet` 预览并长按 1 秒确认；
  3. 执行中底部常驻「停止后续调节」，最高优先级，宠物锁不可遮挡；
  4. 宠物强锁开启后闲置 30 秒回锁、退后台回锁、解锁需从左 25% 滑至 ≥95%；
  5. 单侧独立锁、安全软限位（1500–7500 Pa 区间内步进）、24 步/5 分钟预算、1.5 秒冷却间隔、运行中禁止修改床垫方向校准。
- **编译验证**：重构完成后必须通过 `./gradlew :app:testDebugUnitTest :app:assembleDebug` 零报错验证。
