# v124 完整功能手册

[下载与安装](INSTALL.md) · [自动练级完整逻辑](AUTO-TRAINING.md) · [版本记录](../CHANGELOG.md)

每项功能都列出操作、生效时机和实现入口。括号中的英文名称与浮窗对应。

## Cheats

| 功能 | 怎么用及何时生效 | 实现逻辑 |
| --- | --- | --- |
| God Mode | 打开后对后续受击生效 | 浮窗的新开关调用原修改器的 God Mode 入口。 |
| High Damage | 对命中并产生正伤害的敌方目标生效 | 原修改器的敌方目标检查通过后，将低于 1,000,000 的正伤害提高到这个下限。闪避、免疫等造成的零伤害保留。见 [pack_preview.py](../tlr-ui/pack_preview.py)。 |
| Save Position 1／2 | 开启该行开关，在城镇或野外自由走动时记录一次。再次记录可先关闭再打开。关闭会清除这一槽位置 | 读取原生地图标识、XYZ、朝向及定位所需数据，校验后写进应用私有偏好。手机重启后从保存值重新建立传送状态。 |
| Teleport | 回到该行位置。可从自由移动或能自由选点的世界／城市地图发起。战斗、对话、过场和加载期间不可用。进到传送执行阶段时自动隐藏浮窗 | 同图调用原生位移流程，跨图触发原生场景切换并在目标场景初始化时设置落点。显示的 `CRK_0101` 一类字符串是内部地图标识。见 [patch_teleport.py](../tlr-ui/patch_teleport.py)。 |
| Craft Without Materials | 开启后可在商店制作或升级可选的配方，即使材料不足 | 修改制作／升级确认与材料扣除路径。配方解锁、菜单可用性等原有条件仍由游戏判定。 |
| Keep Item Art Components | 开启后，战斗中使用草药、炸弹、魔片等道具技能时保留消耗材料 | 只绕过战斗道具技能的材料扣除调用。技能能否进入指令菜单仍由原生规则决定。见 [GameToggles.java](../tlr-ui/GameToggles.java)。 |
| Growth XP ×500 | 开启后，本次新入账的技能、熟练度和装备成长可获得倍率。打到一半关闭，已结算的经验保留，之后入账按关闭状态结算 | 在武技、武器及持法、法术和道具技各自的经验入账入口乘以 500，武器及盾牌成长在结算时读取开关。原生上限仍可限制实际涨幅。基础属性、武技方向经验和 BR 不走这些入口。见 [patch_enemy_attack.py](../tlr-ui/patch_enemy_attack.py)。 |
| Auto Training (Test) | 开启后在战斗指令界面逐队自动选招。前台保持屏幕常亮 | 提交原生菜单选项，按练级、复活风险和剩余回合估算评分。详见[自动练级完整逻辑](AUTO-TRAINING.md)。 |
| Party Presets | 三槽。点 Save 保存当前队，已有记录时询问覆盖。长按 Saved 可删除。Load 先预览并确认，空槽置灰 | 保存队伍顺序、阵型、成员和阵型位置。应用前校验可用成员、阵型、队伍和人数上限。来宾单独由游戏管理。见 [patch_party_presets.py](../tlr-ui/patch_party_presets.py)。 |
| Equipment Requests | Normal 沿用原生流程。Off 静音装备索取和缺料提醒。All 排队询问符合资格的出战成员 | All 先排学习、发展咨询，再生成原生装备请求候选。保留 Focus、槽位品阶和索取计数。背包里唯一一件被前面拿走后，后续队列会跳过该物品。装备交接后补回旧装备，武器和盾牌采用基础成长数据。见 [patch_party_talk.py](../tlr-ui/patch_party_talk.py)。 |
| Add Item | 选分类、物品和数量，地图上可自由走动时点 Add | 初始占位为 Category 和 Item，目录按需读取并在本次运行缓存。原生入库路径再次校验物品和容量。装备、Maps、Weekly、Daily 每次 1 件，后三类已有时跳过。Consumables、Materials、Captured Monsters 可输入 1–99，默认 99。见 [GameProficiency.java](../tlr-ui/GameProficiency.java) 和 [patch_inventory.py](../tlr-ui/patch_inventory.py)。 |

Cheats 的开关、装备索取模式、位置和队伍预设都在应用内保存。重启后会重新读取这些设置。Add Item 的选择与目录缓存用于本次运行。

## Stats

- 角色列表包含出战和板凳角色。展开时以不同颜色区分，显示觉醒和当前 Focus。没有觉醒机制或 Focus 的角色显示占位。
- 上半区显示职业、职业词条与当前战斗的异常及增益，滑动查看余下内容。职业变化取决于游戏的属性、技能等条件。
- 下半区读取武器、持法、武技、法术及道具技能记录。单招 XP、整系熟练度和武技方向经验分别读取。`to next` 是当前记录距离对应阈值的差额。`max` 代表该项读到最终阶段。
- **Refresh** 重新读取角色数据。战斗内使用可读取的当前记录，战斗外显示已结算的记录。实际入账时机由游戏决定。

读取和格式化见 [GameProficiency.java](../tlr-ui/GameProficiency.java) 与 [ProficiencyPreview.java](../tlr-ui/ProficiencyPreview.java)。

## Graphics、Speed 和 Enemy

| 功能 | 生效时间和细节 | 实现 |
| --- | --- | --- |
| Frame Rate Limit | Default 或 30–120 FPS，每步 5。数值是引擎设定的上限，实际取决于设备和场景 | 改原生帧率上限返回值。 |
| Render Scale | Default 或 30%–100%，每步 5%，影响 3D 渲染分辨率 | 改原生视口渲染比例参数。Graphics 的 Default 保留引擎的原始路径。见 [patch_graphics_options.py](../tlr-ui/patch_graphics_options.py)。 |
| Battle Turbo | 1.0×–5.0×，每步 0.1×。乘在游戏战斗高速档的 2 倍上 | 修改高速执行阶段使用的倍率，普通战斗档仍走本来的速度入口。 |
| Field Dash | 同样乘在游戏移动高速档的 2 倍上。这个包另有普通移动档 2× 改动 | 保留摇杆幅度，按普通／高速分支写移动倍率。 |
| Game Speed | 1.0×–5.0×，每步 0.1×。它会和 Battle Turbo、Field Dash 叠乘 | 修改全局游戏速度。例如 Battle Turbo 2.5×、Game Speed 2× 时，战斗高速阶段相对原速为 10×。见 [速度设置](../tlr-ui/patch_speed_settings.py) 与 [全局速度](../tlr-ui/patch_game_speed.py)。 |
| Enemy HP | 0.1×–10.0×，每步 0.1×。在战斗外调整，下一场开战时锁定 | 在开战时读取设定值，缩放对应敌方 HP 初始化路径。战斗中拖动会退回现有设置。见 [patch_enemy_hp.py](../tlr-ui/patch_enemy_hp.py)。 |
| 当前／最大 HP | 战斗中自动刷新，格式为 `当前 HP / 最大 HP`。多目标可滚动切换 | 读取游戏战斗队伍的当前／最大 HP 字段。敌方编队里有多名成员时，这个读数对应游戏的敌方队伍。 |
| Enemy Attack Damage | 0.1×–5.0×，每步 0.1×。改动影响之后结算的敌方伤害。临时保护期间滑条锁定 | 只缩放敌人对我方产生的正伤害。自动练级的临时保护可以覆盖生效值。见 [patch_enemy_attack.py](../tlr-ui/patch_enemy_attack.py)。 |
| Encounter Replacement | 先选 Regular、Rare 或 Boss，再选怪物。下一次符合条件的野外遇敌才使用。None 恢复原生遇敌 | 用目标战斗数据组织敌方编队和数量，让单只 Boss 按自身编队出现。事件战斗使用各自流程。见 [patch_encounter.py](../tlr-ui/patch_encounter.py)。 |

速度和画质写入应用偏好。敌方 HP 和攻击倍率重启回到 1.0×。这些规则也适用于测试特殊战斗时的对照。

## 底栏

| 按钮 | 行为 |
| --- | --- |
| Hide | 隐藏浮窗。战斗中重新打开时，如果当前页是 Cheats，会显示顶部的 God Mode。 |
| Reset | 确认后恢复当前页面受支持的设置。Cheats 关闭已开启的相关开关并恢复 Normal。Enemy 恢复 1.0× 和 None，受战中 HP 与应急锁定限制。Speed 恢复三个 1.0×，Graphics 恢复 Default。Stats 置灰。 |
| Return to Title | 确认后走原生回标题入口。当前未保存进度会丢失。 |
| Quick Save | 使用 99 号槽。场景状态适合保存时执行，完成后显示结果。战斗、对话、装备编辑和原生读写窗口等状态会被阻挡。 |
| Quick Load | 确认后尝试通过标题画面的原生 Continue 和存档列表载入 99 号槽。槽缺失或读档失败会提示。 |

## APK 内置改动

| 功能 | 实现和范围 |
| --- | --- |
| 自动 QTE 成功 | 触发自动 QTE 后走原生成功分支。触发概率仍由游戏决定。 |
| 掉落概率 | 战后四个普通／稀有掉落槽，以及已满足资格的两个额外槽，跳过随机失败。周刊、日报资格和无效物品检查仍生效。捕获用原生规则。 |
| 同伴装备 | 打开游戏原有的同伴装备选项路径。武器和持法适配、来宾限制继续走原生规则。 |
| 禁用禁忌法术 | 自动合成 Arcana 前读取当前队长的技能可用标记，使禁用的招式在该路径上不会自动合成。 |
| 普攻与道具技能加成 | 普攻读取原来被丢弃的通用 `[Weapon]` 数值，伤害型道具技能应用通用 `[Item Arts]` 加成。 |
| Ragna-rock 的 `[Unknown] Bonus` | 将目标匹配接到原生种族判定，只对符合条件的目标加成。 |
| 可选觉醒对话补丁 | 独立 patch2 修改，使合格角色更容易触发红框对话。安装和还原步骤见[安装文档](INSTALL.md#可选觉醒补丁)。 |

内置改动入口见 [build_tlr_battle_speed.py](../build_tlr_battle_speed.py)、[patch_enemy_attack.py](../tlr-ui/patch_enemy_attack.py) 和 [patch_combat_effects.py](../tlr-ui/patch_combat_effects.py)。

---

# English

This guide describes v124. [Installation](INSTALL.md#english) · [Detailed Auto Training decisions](AUTO-TRAINING.md#english).

## Cheats

- **God Mode** calls the original trainer switch. **High Damage** raises positive damage dealt to an eligible enemy to at least 1,000,000, leaving zero or negative damage unchanged.
- **Save Position 1/2** records map, coordinates and orientation while freely moving in a field or town. Turning a slot off clears it. **Teleport** works from free movement or selectable world/city maps. Battle, dialogue, cutscenes and loading block it. The overlay hides when teleport starts. Saved positions persist in application preferences.
- **Craft Without Materials** bypasses material checks and deductions for available recipes and upgrades. **Keep Item Art Components** bypasses the battle Item Art material deduction. Other game eligibility conditions still apply.
- **Growth XP ×500** scales newly awarded Combat, Mystic and Item Art XP, weapon and wield proficiency, and weapon/shield growth. Equipment growth checks the switch at battle settlement. Base-stat XP, direction XP and Battle Rank XP use their original paths. Native caps apply.
- **Auto Training (Test)** scores available battle commands for practice, survival and pacing. It keeps the screen on in the foreground. The [decision guide](AUTO-TRAINING.md#english) documents each rule and score.
- **Party Presets** has three slots. Save records unions, order, formations, members and positions. Overwriting, deleting by long press, and loading require confirmation. Loading validates availability and limits. Guests are managed by the game.
- **Equipment Requests** has Normal, Off and All. Off suppresses equipment requests and material reminders. All queues eligible active members after skill and development consultations. Focus, slot rank and request counters remain relevant. Unavailable items are skipped. Replaced gear is returned; weapons and shields use base growth data.
- **Add Item** starts with Category and Item placeholders. Select a category to load its catalog. Equipment, Maps, Weekly and Daily add one, with duplicates blocked for maps and magazines. Consumables, Materials and Captured Monsters accept 1–99, defaulting to 99. Add while freely moving on a map.

Cheat switches, equipment request mode, positions and presets persist in app preferences and are restored after restart. The item selection and catalog cache last for the current session.

Position records are validated and stored with the map identifier, XYZ, orientation and data needed for placement. A map identifier such as `CRK_0101` is an internal game name. Same-map returns use native movement. Cross-map returns use the native transition and place the character after target initialization. See [patch_teleport.py](../tlr-ui/patch_teleport.py).

High Damage uses the original trainer's enemy-target check and applies its minimum after a positive hit. Crafting retains recipe and menu eligibility. Item Art preservation only bypasses the battle component debit. The Growth XP multiplier is applied at each supported XP award entry point and checks equipment growth at settlement. See [pack_preview.py](../tlr-ui/pack_preview.py), [GameToggles.java](../tlr-ui/GameToggles.java) and [patch_enemy_attack.py](../tlr-ui/patch_enemy_attack.py).

Presets are checked for available members, formations, union count and member limits before applying. Equipment Requests All retains the game's Focus, rank and request-counter checks and skips a queued item if an earlier request consumed its only copy. Item addition uses the native inventory path and validates item and capacity. See [patch_party_presets.py](../tlr-ui/patch_party_presets.py), [patch_party_talk.py](../tlr-ui/patch_party_talk.py) and [patch_inventory.py](../tlr-ui/patch_inventory.py).

## Stats

The roster includes active and reserve characters, distinguished by colors when expanded, with awakening and Focus where applicable. Characters without those mechanics show a placeholder. The upper area scrolls through class, class bonuses and current battle effects. Class changes follow the game's stat and skill requirements. The lower area reads weapon, wield, Combat, Mystic and Item Art proficiency, individual XP and direction XP. `to next` shows the remaining XP for the threshold and `max` indicates the final stage. Refresh reads available battle data in battle and settled data outside it. The game determines when XP is credited. See [GameProficiency.java](../tlr-ui/GameProficiency.java) and [ProficiencyPreview.java](../tlr-ui/ProficiencyPreview.java).

## Graphics, Speed and Enemy

- **Frame Rate Limit** offers Default or 30–120 FPS in steps of 5. **Render Scale** offers Default or 30–100% in steps of 5%.
- **Battle Turbo** and **Field Dash** are 1.0–5.0× in 0.1 steps on top of each original high-speed mode. Normal field speed also has a 2× patch. **Game Speed** is 1.0–5.0× and stacks with both. For example, turbo 2.5× and game speed 2× yield 10× original battle speed in the high-speed mode.
- **Enemy HP** is 0.1–10.0× in 0.1 steps. Set it outside battle for the next battle. The live display shows current and maximum enemy-union HP.
- **Enemy Attack Damage** is 0.1–5.0× in 0.1 steps and affects subsequent positive enemy damage to the party. Auto Training emergency protection can temporarily override and lock the slider.
- **Encounter Replacement** selects Regular, Rare or Boss and affects the next eligible field encounter. None restores ordinary encounters. The chosen battle data supplies the enemy formation and count.

Speed and graphics settings persist. Enemy HP and damage multipliers return to 1.0× after restarting.

## Footer and built-in patches

Hide closes the overlay. Reset asks for confirmation and resets supported controls on the current page. Return to Title asks for confirmation. Quick Save writes slot 99 when the game state allows it. Quick Load confirms and uses the native title-screen load flow.

If Cheats is the current page when reopened during battle, it scrolls to God Mode. Reset on Cheats disables the supported active switches and restores Normal requests. Enemy resets to 1.0× and None subject to battle and emergency locks. Speed returns to three 1.0× values, Graphics to Default, and Stats disables Reset. Return to Title discards unsaved progress. Quick Save is blocked during battle, dialogue, equipment editing and native save/load windows. Quick Load reports a missing slot or failure.

The APK also changes automatic QTE success, eligible drop rolls, companion equipment access, disabled Arcana handling, ordinary-attack Weapon bonuses, offensive Item Arts bonuses and Ragna-rock's Unknown bonus. Weekly/Daily requirements still gate extra drops and capture uses the game's rules. The awakening dialogue patch is a separate optional patch2.
