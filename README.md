# TLR Android Cheat Lab

《最后的神迹 Remastered》Android 1.0.3（versionCode 100004，ARM64）的修改器与构建源码。游戏和修改器均可使用英文界面。

**当前测试版 v124** · [下载页](../../releases/tag/v0.36-overlay-style) · [完整功能手册](docs/FEATURES.md) · [自动练级决策](docs/AUTO-TRAINING.md) · [安装与排障](docs/INSTALL.md) · [源码构建](docs/BUILD.md) · [修改记录](CHANGELOG.md)

下载附件 `TLR-1.0.3-v124-inventory-dropdown-hints.apk`。下载页保留历史标签 `v0.36-overlay-style`，以保持原下载地址可用。v124 可使用原始 OBB 和 data 内的原始 patch2。同签名的旧测试版可覆盖安装，换签名前先备份存档和下载数据。

项目所用输入 APK 的第三方来源见 [5play 游戏下载页](https://5play.org/en/11517-the-last-remnant-remastered.html)。输入版本和游戏数据放置方式见[安装文档](docs/INSTALL.md)。

## 修改器功能

| 页面 | 功能 |
| --- | --- |
| Cheats | God Mode、High Damage、无素材制作、战斗道具技能材料免消耗、Growth XP ×500、两组位置记录与传送、自动练级、装备索取模式、三组队伍预设、Add Item |
| Stats | 选择出战或板凳角色，查看觉醒、Focus、职业与词条、战斗异常和增益、武器和持法熟练度、武技、法术和道具技能经验 |
| Graphics | 帧率上限 30–120 FPS，每档 5 FPS。3D 渲染比例 30%–100%，每档 5%。两项均可选 Default，交回游戏处理 |
| Speed | Battle Turbo、Field Dash、Game Speed 均为 1.0×–5.0×，每档 0.1×。前两项仅作用于原生高速档，其 1.0× 表示沿用原生高速倍率。整体速度会叠乘，三个设置都会保存 |
| Enemy | 敌人 HP 0.1×–10.0×，下一场生效。敌人攻击 0.1×–5.0×，战中调整影响后续伤害。两项步长都是 0.1×，重启恢复 1.0×。可查看战斗中的当前／最大 HP，也可从普通怪、稀有怪和 Boss 列表选择下一次符合条件的遇敌替换 |

底栏依次为 **Hide → Reset → Return to Title → Quick Save → Quick Load**。Reset 需确认，只处理当前支持重置的页面。快速存读档使用游戏的 **99 号槽**。Quick Save 成功后可覆盖该槽。Quick Load 需确认，使用标题画面上的原生读档流程。

### Cheats 使用规则

- **Auto Training** 分析当前可选指令，兼顾正在练的技能、低阶武技解锁、复活、倒下人次和 30 回合内收尾。25 人次是策略目标，30 回合是估算目标。危险时可临时降低敌方伤害，界面会反馈实际倍率。游戏在前台自动练级时保持屏幕常亮。
- **Equipment Requests** 默认 Normal。Off 屏蔽装备索取及缺素材提醒。All 给符合资格的出战队友排队，技能学习和发展咨询优先。饰品仍按 Focus、当前槽品阶及原生索取计数筛选。接受更换时，旧饰品或对应的旧武器、盾牌会补回背包。补回的武器、盾牌采用物品基础成长数据。
- **Party Presets** 每槽记录队数、队伍顺序、阵型、成员和站位。覆盖、删除和载入均有确认。来宾由原生队伍处理。缺成员、缺阵型或当前队伍上限不足时会拒绝载入。
- **Save Position / Teleport** 有两个独立位置。传送要求可自由移动，或在世界／城市地图上可以自由选地点。战斗、对话、演出和加载期间不可用。
- **Add Item** 初始显示 Category 和 Item，列表只列真实选项。选择分类后才读取对应物品，同一次运行中会复用已读取的目录。装备和 Maps、Weekly、Daily 每次添加 1 件。地图和两类杂志已持有时会拒绝重复添加。支持批量的分类默认 99，可输入 1–99。添加操作需要在地图上可自由移动时执行。
- **Growth XP ×500** 影响代码支持的技能、武器与持法熟练度以及武器和盾牌成长，不增加 Battle Rank XP。Stats 的部分经验值在战斗中与战后使用不同的读取路径。

游戏补丁还包括自动 QTE 成功、符合资格的掉落槽通过概率判定、同伴装备菜单，以及普攻 `[Weapon]`、伤害型 `[Item Arts]`、Ragna-rock `[Unknown]` 等修正。材料掉落保留周刊、日报等资格条件，捕获使用原生规则。

## 相关下载与维护

- [历史 Releases](../../releases) 包含较早的测试包。
- [可选觉醒补丁与 Baulson 存档](../../releases/tag/v0.8-test) 沿用独立发布。游戏能否启动与是否使用觉醒补丁是两回事。
- [安装与日志](docs/INSTALL.md) 说明如何保留 OBB、备份存档、安装独立觉醒补丁并抓取 ADB 日志。
- [源码构建](docs/BUILD.md) 说明环境、构建命令、签名和测试。游戏资源、密钥和个人测试日志使用本地副本。

v124 已验证包签名和完整性，并与 v123 比对过原生游戏库和清单。v124 的 Add Item 下拉改动尚待手机实测。跨地图传送、队伍预设和特殊战斗仍受游戏当时状态影响。

---

# English

This is a trainer and build project for The Last Remnant Remastered Android 1.0.3 (versionCode 100004, ARM64). The game and trainer can both use English.

**Current test build v124** · [Download](../../releases/tag/v0.36-overlay-style) · [Full feature guide](docs/FEATURES.md#english) · [Auto Training decisions](docs/AUTO-TRAINING.md#english) · [Installation and troubleshooting](docs/INSTALL.md#english) · [Build from source](docs/BUILD.md#english) · [Changelog](CHANGELOG.md#english)

Download `TLR-1.0.3-v124-inventory-dropdown-hints.apk`. The download page retains the historical `v0.36-overlay-style` tag to preserve the original address. v124 supports the original OBB and original patch2 in data. Test builds signed with the same key can be updated in place. Back up saves and downloaded data before changing signatures.

The third-party input APK used by the project came from the [5play download page](https://5play.org/en/11517-the-last-remnant-remastered.html). See the [installation guide](docs/INSTALL.md#english) for the input version and game data locations.

## Trainer features

| Page | Features |
| --- | --- |
| Cheats | God Mode, High Damage, material-free crafting, Item Art component preservation, Growth XP ×500, two saved positions and teleport, Auto Training, equipment request modes, three party presets and Add Item |
| Stats | Select active or reserve characters and inspect awakening, Focus, class and bonuses, battle ailments and buffs, weapon and wield proficiency, Combat, Mystic and Item Art XP |
| Graphics | Frame cap 30–120 FPS in steps of 5 and 3D render scale 30%–100% in steps of 5%. Both offer Default to use the game's setting |
| Speed | Battle Turbo, Field Dash and Game Speed range from 1.0× to 5.0× in 0.1 steps. The first two affect only the native high-speed modes, where 1.0× preserves the native high-speed multiplier. Game Speed stacks with them. All three settings persist |
| Enemy | Enemy HP 0.1×–10.0× applies next battle. Enemy attack 0.1×–5.0× affects subsequent damage during battle. Both use 0.1 steps and reset to 1.0× on restart. The page shows current/max HP and offers Regular, Rare and Boss encounter replacements for eligible encounters |

The footer is **Hide → Reset → Return to Title → Quick Save → Quick Load**. Reset asks for confirmation and affects supported settings on the current page. Quick Save and Quick Load use game slot **99**. Quick Save can overwrite it. Quick Load asks for confirmation and uses the native title-screen load flow.

### Cheats usage

- **Auto Training** scores available commands for skill training, unlocking higher Combat Arts, revival, knockouts and finishing within 30 turns. Twenty-five knockouts and 30 turns are targets. Emergency damage reduction is reflected in the interface. The screen stays on while training in the foreground.
- **Equipment Requests** defaults to Normal. Off suppresses equipment requests and missing-material reminders. All queues eligible active members after skill and development consultations. Focus, current slot rank and native request counters still apply. Displaced accessories, weapons and shields are returned. Returned weapons and shields have base growth data.
- **Party Presets** save union count and order, formations, members and positions. Overwriting, deleting and loading require confirmation. The game manages guests. Missing members or formations and insufficient union limits block loading.
- **Save Position / Teleport** provides two independent positions. Teleport requires free movement or a selectable world/city map. Battle, dialogue, cutscenes and loading block it.
- **Add Item** starts with Category and Item placeholders. The dropdown contains real choices. Catalogs load on selection and are cached for the session. Equipment, Maps, Weekly and Daily add one. Existing maps and magazines cannot be added again. Batch categories default to 99 and accept 1–99. Add while freely moving.
- **Growth XP ×500** affects supported art, weapon and wield proficiency and weapon/shield growth, excluding Battle Rank XP. Stats uses different reading paths during and after battle.

Built-in patches also cover automatic QTE success, eligible drop rolls, the companion equipment menu and experimental Weapon, offensive Item Arts and Ragna-rock Unknown bonus fixes. Weekly/Daily eligibility remains in effect and capture follows the native rule.

## Downloads and maintenance

- [Historical releases](../../releases) contain earlier test builds.
- The [optional awakening patch and Baulson save](../../releases/tag/v0.8-test) are published separately.
- [Installation and logs](docs/INSTALL.md#english) covers OBB, save backups, the optional patch and ADB logs.
- [Building from source](docs/BUILD.md#english) covers prerequisites, commands, signing and tests. Game resources, signing keys and personal logs are supplied locally.

The v124 signature and package integrity were verified and its native library and manifest were compared with v123. The v124 Add Item dropdown change still needs phone testing. Teleport, party presets and special battles depend on the game state.
