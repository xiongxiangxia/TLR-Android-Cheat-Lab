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

TLR Android Cheat Lab is a trainer and build project for The Last Remnant Remastered 1.0.3 on Android ARM64. **The current test APK is v124**, available from the [existing release](../../releases/tag/v0.36-overlay-style). The historical tag preserves the download address.

The trainer includes Cheats, Stats, Graphics, Speed and Enemy pages. Features include Auto Training, party presets, teleport, item addition, enemy multipliers, encounter replacement and quick save/load. See the [feature guide](docs/FEATURES.md#english) and [Auto Training decision details](docs/AUTO-TRAINING.md#english).

Back up saves and game data before installation. The APK can update a build signed with the same key and uses original OBB and data patch2 files. The optional awakening patch is in the [v0.8 release](../../releases/tag/v0.8-test). The source APK used here came from [5play](https://5play.org/en/11517-the-last-remnant-remastered.html). See [installation and logs](docs/INSTALL.md#english), [building](docs/BUILD.md#english) and the [changelog](CHANGELOG.md#english).

Signature and package integrity were verified locally. The v124 Add Item dropdown change still needs phone testing.
