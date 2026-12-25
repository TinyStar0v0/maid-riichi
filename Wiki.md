# 交互与按键说明 / Interactions & Controls

> 本文按当前代码逐项核实（`WorldTableClient`、`TableBlock`、`TableStool`、`TableScreen`、`RulesScreen`、`TableHud`、`MaidMatchLock`）。行为与 1.0.0 分支一致。

---

## 一、中文

### 1. 键位总览

| 按键 | 默认键 | 生效前提 | 效果 |
|---|---|---|---|
| 功能菜单 | **M**（可在原版"设置→按键控制"改键） | 站在牌桌附近、**没有**打开任何其他界面 | 在靠你一侧的桌沿弹出菜单：自动理牌 开/关、不吃碰杠 开/关、出牌音效 开/关、摸切颜色 开/关；再按 M 收起。菜单中**没有**结束牌局按钮 |
| HUD 布局 | **H**（可改键） | 手上没有打开任何界面（在世界里直接按） | 打开布局页：鼠标左键拖动计分板/状态栏预览，两把 50%–150% 大小滑杆，「保存 / 恢复默认 / 取消」 |
| 隐藏 HUD | **F1**（原版） | 任意时刻 | 同时隐藏计分板与状态栏 |
| 潜行 | **Shift**（原版） | — | 参与以下多个组合键 |
| 关闭界面 | **Esc**（原版） | — | 关闭桌规页/规则页/布局页 |

**没有任何键盘按键用于出牌或点按钮**：桌面的一切按钮和出牌操作都用**鼠标右键**完成；鼠标左键只用于拖拽理牌。Tab 不参与任何对局操作。

### 2. 鼠标交互一览（对准牌桌/桌面元素时）

| 手持 | 状态 | 操作 | 结果 |
|---|---|---|---|
| 调试扳手 | 站立 | **右键**桌子任一格 | 打开**桌规编辑屏**（改人数/赛制/赤牌/番缚/初始点/时限等）。仅**桌主或 OP≥2** 可进；牌局进行中会提示"桌规已锁定" |
| 调试扳手 | **潜行** | **右键**桌子任一格 | **强制结束牌局**（无二次确认；未完局不结算）。权限：桌主 / OP≥2 / 北侧开局者 / 调试局已入座玩家。破坏桌子也能达到同样效果 |
| 空手（双手均空） | **潜行** | **右键**桌子任一格 | 打开**只读规则页（Wiki 见下 §4）**：几麻、赛制、赤宝牌、几番缚、初始点数、思考时限、防窥。**任何人可看，无需 OP**；第三人称也生效 |
| 空手 | 不潜行 | 右键桌子本体（没对准按钮） | 无实际效果（仅静默刷新订阅） |
| 任意普通物品 | — | 右键桌子 | 原版行为（可能在桌上放置方块），不会打开任何模组界面 |
| 空手 | 第一人称 | **右键**准星下的**桌面按钮** | 触发该按钮：入座 / 离开 / 开局 / 开始对弈 / 吃 / 碰 / 杠 / 和 / 过 / 拔北 / 下一局 / 清桌 等。吃碰杠按钮显示为**立体牌面图标**，右键牌面图标等同于按该按钮 |
| 空手 | 第一人称 | **右键**自己的**手牌** | **打出这张牌**（轮到你时）。准星会预览打出后的听牌结果，状态栏同步显示 |
| 空手 | 立直选牌态 | **右键**手牌 | 只有**可立直的牌**能点（打出并宣言立直）；不能立直的牌显示为**灰色**，点了无效 |
| 空手 | 第一人称 | **右键**「立直选牌」按钮 | 进入/退出立直选牌态（按钮变「取消立直」）。这是**本地客户端**开关，不影响他人 |
| 空手 | 第一人称 | **左键按住**普通手牌 ≥0.2 秒，移到另一张牌上**松开** | **理牌换位**。刚摸的牌固定在末位单独槽，不能拖也不能作为插入目标 |
| 空手 | — | **右键凳子凳面** | 坐上凳子（须不潜行、双手空、没坐在别处）。拿东西右键凳子不会坐。潜行键起身。注意：**坐凳 ≠ 入桌**，加入麻将要右键桌上的「入座」 |
| 空手 | — | **潜行**右键凳子 | 不坐下（模组主动放行给原版），不会触发规则页——规则页只在**麻将桌**上触发 |

### 3. 对局各阶段可点的按钮（全部右键）

- **大厅（未开局）**：入座 / 离开；已坐满后「开局」；三麻全女仆局由真人站在北侧右键「开始对弈」（本人只观战）。
- **自己的回合**：右键手牌出牌；有立直资格时出现「立直选牌」→ 选牌 → 右键合法牌完成宣言。
- **响应阶段（别家弃牌后）**：只有有资格的人看得到自己一侧亮起的 吃/碰/杠/和/拔北/过 按钮；按钮带对应立体牌面。
- **结算（RESULT）**：「下一局」。**桌上有 ≥2 名真人玩家需要所有人各点一次**才会提前跳过；状态栏显示「跳过(X/N)」，25 秒倒计时到点自动跳。单人桌/纯女仆桌一人一点即跳。
- **整场结束（FINAL）**：「清桌」重开或收桌。权限：入座玩家 / 桌主 / OP≥2 / 全女仆局北侧开局者。

### 4. 只读规则页（新）

**空手 + 潜行 + 右键牌桌** → 弹出「牌桌规则（只读）」：

| 行 | 显示内容 |
|---|---|
| 参与人数类型 | 四人麻将 / 三人麻将 |
| 赛制 | 东风场 / 半庄 / 全庄 |
| 赤宝牌数量 | 0 ～ 席位数-1 张 |
| 最低海牌番数 | N 番起（番缚） |
| 初始分值 | 如 25000 / 35000 |
| 单次操作限时 | N 秒 |
| 对旁观防护 | 开启=旁观只见牌背 / 关闭=旁观可见手牌 |
| 人机对战难度 | 仅在**未安装车万女仆**时显示（关闭/简单/普通/困难/调试） |

数据来自服务端持续同步给附近玩家的只读快照，**不需要任何权限**，也不能在页面上修改；要改规则请用扳手（见 §2 第一行）。同时每张牌桌的规则会写入服务端本地文件 `config/maid_riichi/tables/<世界名>/<维度>_<x>_<y>_<z>.json`（保存桌规时更新、拆桌时删除），方便管理员留档。

### 5. 女仆联动（需安装车万女仆）

- 女仆工作菜单选「**对弈**」→ 10 格内自动找空凳入座。
- **对局进行中**：不能修改该女仆的工作状态（切其他工作会被拒绝并提示），也不能用**魂符**（含照片/胶片类收纳物）收回她——防止人走了牌桌留"空气"。结算后恢复正常。

### 6. 放置与拆除

- 牌桌为 **3×3** 一体：任一格被正常挖掉 → 整桌拆除、只掉 1 张桌（创造不掉落）、进行中的牌局直接结束（不结算）。

---

## 二、English

### 1. Keys at a glance

| Key | Default | Works when | Effect |
|---|---|---|---|
| Functions menu | **M** (rebindable) | Near a table, **no other screen** open | Rail menu on your side: Auto-sort, No calls, Discard sound, Drawn-tile tint (each toggles); press M again to close. No "end match" button here |
| HUD layout | **H** (rebindable) | No screen open | Layout editor: drag scoreboard/status bar, 50–150% size sliders, Save / Reset / Cancel |
| Hide HUD | **F1** (vanilla) | anytime | Hides both scoreboard and status bar |
| Sneak | **Shift** (vanilla) | — | Combines with mouse actions below |
| Close screen | **Esc** (vanilla) | — | Closes any mod screen |

**No keyboard key discards tiles or presses buttons** — every in-world button and discard is **right-click**. Left-click is only for drag-reordering. Tab is never used.

### 2. Mouse matrix (aiming at the table)

| Held | State | Action | Result |
|---|---|---|---|
| Debug Wrench | standing | **Right-click** any table block | Opens the **rule editor**. Table owner or OP≥2 only; locked mid-match ("table rules are locked") |
| Debug Wrench | **sneaking** | **Right-click** any table block | **Force-ends the match** (no confirmation, no settlement). Allowed for owner / OP≥2 / the north-side starter / seated debug players. Breaking the table does the same |
| Empty hands (both slots) | **sneaking** | **Right-click** any table block | Opens the **read-only rules screen** — players, match type, red fives, han requirement, starting points, turn timer, spectator privacy. **Anyone can view; no OP needed**; works in third person too |
| Empty hands | not sneaking | Right-click bare table surface | Nothing visible (silent subscription refresh) |
| Any normal item | — | Right-click table | Vanilla behavior (may place the block); opens no mod screen |
| Empty hands | first person | **Right-click** an in-world **button** | Activates it: Join / Leave / Start / call actions / Ron / Tsumo / Pass / Next hand / Clear. Chi/Pon/Kan buttons show the actual **3-D tile group**; right-clicking those tiles presses the button |
| Empty hands | first person | **Right-click your own tile** | **Discards it** on your turn (status bar previews the result) |
| Empty hands | riichi-picking mode | Right-click a tile | Only riichi-legal tiles work; illegal tiles render **grey** and clicking them does nothing |
| Empty hands | first person | Right-click **Declare Riichi** | Toggles riichi tile selection locally (button becomes Cancel Riichi) |
| Empty hands | first person | **Hold left-click** on a hand tile ≥0.2 s, move, release | **Reorders** your standing row. The drawn tile stays in its separate slot and cannot be dragged or targeted |
| Empty hands | — | **Right-click a stool top** | Sits (only while not sneaking, hands empty, not riding). Holding anything cancels. Sneak to stand. Sitting ≠ joining a match |
| Empty hands | — | **Sneak** right-click a stool | Nothing (seat action suppressed; the rules screen is table-only) |

### 3. Buttons by phase (all right-click)

- **Lobby**: Join / Leave; Start once filled; for an all-maid sanma game a human standing at the north edge right-clicks Start Maid Match (spectator role).
- **Your turn**: right-click a tile to discard; if eligible a Declare Riichi button appears → pick → right-click a legal tile.
- **Reply window**: only eligible players see Chi/Pon/Kan/Ron/Tsumo/Kita/Pass light up on their own side, with the tile group on the button.
- **Result screen**: Next hand. **With ≥2 human players everyone must click once** to skip early; the status bar shows "Skip (X/N)"; auto-advances after 25 s. One human → a single click skips.
- **Match end (FINAL)**: Clear table. Seated player / owner / OP≥2 / north starter of an all-maid game.

### 4. Read-only rules screen

Sneak + empty-hand right-click on the table shows: players (3/4), match type (East/Hanchan/Full), red fives, minimum han, starting points, per-action timer, spectator privacy, plus bot difficulty when Touhou Little Maid is absent. Values come from the synced view snapshot — no permission, no editing. Each table's rules are also mirrored server-side to `config/maid_riichi/tables/<world>/<dimension>_<x>_<y>_<z>.json` (updated on save, deleted when the table breaks).

### 5. Maid integration (requires Touhou Little Maid)

- Assign a maid the **Riichi** work task; she finds a free stool within 10 blocks.
- **Mid-match locks**: her work task cannot be changed and she cannot be stored with a Smart Slab (or photo/film items) — the mod cancels both client-side and server-side, so no invisible placeholder keeps playing.

### 6. Placement & teardown

- The table is a single 3×3 unit: breaking any cell removes all nine, drops one table item (none in creative) and ends the running match without settlement.
