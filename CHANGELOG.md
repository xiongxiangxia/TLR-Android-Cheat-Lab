# 修改记录

## v124

- Add Item 初次打开显示 Category 和 Item。分类下拉只含实际分类，物品列表在选分类后才加载。同一次游戏运行里保留选择并缓存目录。
- APK 放在保留原地址的 `v0.36-overlay-style` Release 中。构建验证确认与 v123 同签名，原生游戏库与 Android 清单一致。

## v118–v123

- v118 调整 Auto Training 的技能与伤害评分，优先考虑未满级技能和单人练级指令，根据敌方剩余 HP 与实际输出估算收尾时机，保留复活与低血保护。
- v119 统一 Cheats 功能行间距。
- v120–v121 调整 Add Item 的目录加载和初始分类行为。
- v122 底栏改为 Hide、Reset、Return to Title、Quick Save、Quick Load。
- v123 增加自动练级的详细选招日志，包括备选指令、伤害估算、倒下人次、紧迫度和最终选项。

## v67–v117

- 更新 Stats 的 Focus 和实战经验显示，改进敌方当前 HP 的战斗读取，并调整页面顺序和布局。
- 增加 Auto Training，按候选指令训练未满技能、辅助解锁最高阶武技、控制输出和安排复活。加入临时敌方降伤以及自动练级时保持屏幕常亮。
- 增加三组队伍预设，记录队伍顺序、阵型、队员及站位。加载前校验可用成员和阵型，空槽 Load 置灰。
- 增加 Normal／Off／All 装备索取模式，保留学习和发展咨询优先级。装备交接时把原有装备补回背包。
- 增加原生 99 号槽的 Quick Save 和 Quick Load。Quick Load 需确认，通过标题画面载入。

## v0.66 测试版

- Add Item 新增 Maps、Weekly、Daily 分类，各物品数量固定为 1，已持有时拦截重复添加。
- 地图和杂志入库边界已模拟验证，游戏内实际使用效果待手机验证。

## v0.49–v0.65

- 修正普通攻击 [Weapon]、伤害型 [Item Arts] 及 Ragna-rock [Unknown] 加成的计算路径。修正已做代码及模拟检查，具体实战结果待验证。
- 增加战斗状态与敌人实时 HP 显示、敌人攻击实时倍率、Growth XP ×500、物品添加。
- 调整 Stats、Cheats、Enemy、Speed 和 Graphics 页面，新增数量键盘、细分选项和布局调整。
- 修正已定位的传送状态内存写入启动崩溃。修复方案需要在目标手机上验证。
- 添加物品支持武器、盾牌、饰品、消耗品、素材及捕获怪物。装备每次添加 1 件，其他物品可设置数量。

## v0.37–v0.48

- 扩展战斗信息、战斗中打开修改器时显示 Cheats、保存位置持久化及成长经验开关。
- 禁用 Arcana 时限制自动合成对应禁用技能，保留允许使用的技能。

## v0.26–v0.36

- 引入实验性跨地图保存与传送、速度与画质选项，以及修改器界面布局。
- v0.26 Release 当前附件为 v0.34 APK，标签保留历史名称。

## v0.8 觉醒补丁

- 提供可选 patch2 差分补丁和 Baulson Master Guardian 存档。原始 patch2 版与补丁版按 Release 说明分别安装。

以上按功能阶段概述，并非每个中间测试包的逐条记录。

---

# English

## v124

- Add Item displays Category and Item placeholders. Real categories are listed and item catalogs load on selection and are cached for the session.
- The APK is in the historical `v0.36-overlay-style` release. Its signing certificate, native library and manifest were checked against v123.

## v118–v123

- v118 revised training and damage pacing while retaining revival and low-health protection.
- v119 aligned Cheats rows. v120–v121 changed item catalog loading. v122 reordered footer controls. v123 added training decision diagnostics.

## v67–v117

- Updated Stats Focus and XP, enemy HP reading and page layout.
- Added Auto Training, temporary enemy damage protection, screen-on behavior, three party presets, equipment request modes and old-equipment returns.
- Added Quick Save and Quick Load using slot 99. Quick Load asks for confirmation and uses the title-screen flow.

## v0.66

- Added Maps, Weekly and Daily as single non-duplicate items. Inventory boundaries were simulated and in-game usage awaited testing.

## v0.49–v0.65

- Added experimental Weapon, offensive Item Arts and Ragna-rock Unknown bonus fixes.
- Added battle status, live enemy HP and attack multiplier, Growth XP ×500, item addition, keyboard and layout changes. Revised teleport startup handling.

## v0.37–v0.48

- Expanded battle information, saved positions and growth settings. Automatic Arcana checks the leader's availability setting.

## v0.26–v0.36

- Added experimental cross-map teleport, speed and graphics controls. The v0.26 release retains its historic tag and contains v0.34.

## v0.8

- Released the optional awakening patch2 delta and Baulson Master Guardian save.

These entries summarize development phases, not every intermediate test build.
