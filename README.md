# TLR Android Cheat Lab

《最后的神迹 Remastered》Android 1.0.3（内部版本 100004）的个人修改与研究项目。修改器为英文界面，游戏资源和存档需自行提供。

## 下载

目前最新的 APK 是 **v0.66 测试版**，附件位于 [v0.36 Release](../../releases/tag/v0.36-overlay-style) 中，文件名为 `TLR-1.0.3-v66-maps-magazines-test.apk`。Release 标签沿用原名称，实际版本以附件文件名为准。

[觉醒对话 patch2 补丁和 Baulson 存档](../../releases/tag/v0.8-test)单独保留。其他旧版本见 [Releases](../../releases)。

## 安装与存档

先备份存档。当前手机已安装同签名测试版时，可覆盖安装。不同签名的 APK 不能直接覆盖，切换前请确认存档及游戏数据已经备份。v0.66 使用原始 OBB 和原始 data 内的 patch2 文件，保留现有目录与文件名。缺失的游戏下载数据可能需要由游戏重新下载。

觉醒红框补丁是可选的独立 patch2 修改。使用原始 patch2 时，对应觉醒补丁功能不生效。补丁脚本及操作说明见 [v0.8 Release](../../releases/tag/v0.8-test)。

### 生成觉醒 patch2

从 v0.8 Release 下载 `Apply-Tlr-Awakening.ps1` 和 `tlr-awakening-patch2.delta`，放在同一目录。在该目录打开 PowerShell，并把示例路径替换成原始 patch2 文件的完整路径：

```powershell
.\Apply-Tlr-Awakening.ps1 `
  -OriginalObb 'D:\TLR\data\com.square_enix.android_googleplay.thelastremnantremastered\files\patch2.com.square_enix.android_googleplay.thelastremnantremastered.obb' `
  -Delta '.\tlr-awakening-patch2.delta' `
  -OutputDirectory '.\patched-patch2'
```

脚本生成 patch2 OBB、`.hash` 和 `.check`，将三件套放入手机的 `Android/data/com.square_enix.android_googleplay.thelastremnantremastered/files/`，替换原来的对应文件。请先备份原文件。脚本核对文件哈希，输出目录需要约 1.46 GB 空间。

## 修改器功能

- **Cheats** 提供 God Mode、High Damage、两个保存位置、跨地图传送、无素材制作、保留道具技能消耗品、成长经验倍率及添加物品。
- **Stats** 显示队伍成员的职业、觉醒状态、战斗状态、熟练度和武技数据。
- **Enemy** 可调整敌人 HP、攻击伤害并选择遇敌替换。HP 设置在下一场战斗生效，敌人攻击倍率可在战斗中调整。实时 HP 为参考显示。
- **Speed** 控制战斗高速档、移动高速档和整体游戏速度。速度设置会保存，倍率会叠加。
- **Graphics** 提供帧率上限和渲染比例选项，Default 表示使用游戏原有设置。
- 添加物品支持装备、消耗品、素材、捕获怪物以及 Maps、Weekly、Daily。地图及杂志固定数量 1，已持有时拒绝重复添加。

普攻 [Weapon]、伤害型 [Item Arts] 及 Ragna-rock 的 [Unknown] 加成包含实验性修正。自动 QTE 成功、队友装备、掉落概率等修改保留在游戏补丁中。具体范围和版本变化见 [修改记录](CHANGELOG.md)。

## 测试状态

这是测试项目。v0.66 的地图和杂志已通过入库边界模拟测试，其地图显示、额外掉落判定仍需手机验证。启动修复、悬浮窗口键盘、跨地图传送等功能依赖设备和场景，使用前请保留存档备份。敌人倍率等功能不保证对每一场特殊战斗生效。

## 源码与构建

`tlr-ui/` 包含悬浮界面、游戏数据读取及 ARM64 补丁；`Build-Tlr.ps1` 负责编译、重打包和签名；`requirements-build.txt` 列出 Python 依赖。构建需要匹配版本的原始 APK、JDK、Android 构建工具、smali/baksmali 和签名密钥。原始 APK、OBB、个人存档、密钥和构建临时目录不在源码仓库中。

设置 `TLR_TEST_KEY_PASSWORD` 后，按 `Build-Tlr.ps1` 的参数传入上述工具和文件路径。不同签名的构建结果不能直接覆盖安装。

## 日志

连接手机并启用 USB debugging，在电脑运行 `Collect-TLR-Startup.cmd`，按提示打开游戏并在闪退后生成 `TLR-startup-log.txt`。日志可能包含设备及应用信息，分享前可自行检查。
