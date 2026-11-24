# TLR Android Mod Lab

《最后的神迹 Remastered》Android 1.0.3（内部版本 100004）的个人测试项目。测试 APK 和觉醒补丁见 [Releases](../../releases)。

使用原始 OBB 时，请下载 [v0.17 原始 OBB 版](../../releases/tag/v0.17-proficiency-crafting)。浮窗属性页显示职业及其加成，Mods 页可以开启免素材制作和强化。战斗和移动高速档倍率会自动保存，敌人血量在重启时回到 1 倍。

## 下载哪个版本

| 版本 | 用途 | `patch2.obb` |
|---|---|---|
| [v0.17](../../releases/tag/v0.17-proficiency-crafting) | 觉醒修正、职业加成、素材开关和 30 FPS 上限 | 原始文件 |
| [v0.16](../../releases/tag/v0.16-speed-persistence) | 上一版，供回退 | 原始文件 |
| [v0.12](../../releases/tag/v0.12-speed-debug) | 手机上验证过的战斗测速版，供回退 | 原始文件 |
| [v0.8 Patch2](../../releases/tag/v0.8-test) | 觉醒红框对话补丁和配套 APK | 本项目补丁生成的文件 |

Baulson 的 [Master Guardian 存档](../../releases/download/v0.8-test/Baulson-Master-Guardian-savegame01.sav) 保留了原始 Master Scout 的阶级。

## 安装

1. **先保留可恢复的存档备份。** 手机如果已经安装本项目的测试版，可以覆盖安装。若当前是 5play 原安装包，签名不同，首次切到测试包需要先卸载，优先在测试机操作。安装 APK 后先别启动。
2. 把原版 `main.100004.…obb` 和 `patch.100004.…obb` 直接放回 `Android/obb/com.square_enix.android_googleplay.thelastremnantremastered/`，文件名保持原样。
3. **原始 OBB 版**使用原来的 `patch2.com.square_enix.android_googleplay.thelastremnantremastered.obb` 和原来的 `.hash`、`.check`。把三个文件放进 `Android/data/com.square_enix.android_googleplay.thelastremnantremastered/files/`。现有同签名测试包若已用这组文件正常运行，覆盖安装即可。
4. **v0.8 觉醒版**使用补丁重建的三件套。首次安装可从 v0.8 Release 下载 `Apply-Tlr-Awakening.ps1` 和 `tlr-awakening-patch2.delta`，在 Windows PowerShell 运行下方命令。把生成的同名 OBB、`.hash` 和 `.check` 放进第 3 步的 `files` 目录，替换旧文件。
5. 文件放好再启动。从觉醒版切回原始 OBB 版时，换回原来的 `patch2` 三件套。

```powershell
.\Apply-Tlr-Awakening.ps1 `
  -OriginalObb 'D:\TLR\data\com.square_enix.android_googleplay.thelastremnantremastered\files\patch2.com.square_enix.android_googleplay.thelastremnantremastered.obb' `
  -Delta '.\tlr-awakening-patch2.delta' `
  -OutputDirectory '.\patched-patch2'
```

已有 Python 时也可以用 `python patch_tlr_awakening.py apply <原始OBB> <delta> <新OBB完整路径>`。补丁脚本核对原始和成品 SHA-1。输出目录需要约 1.46 GB 空间。

## 测试顺序

在 `Speed` 页可分别调战斗和移动高速档。滑条以原生高速档为基准，范围为 1 到 5 倍，每次跳 0.5 倍。在战斗外拖动 `Enemy HP` 滑条，从下一场战斗开始生效。默认 1 倍，低于 1 倍按 0.1 间隔，从 1 倍往上按整数间隔。把血量设为 10 倍、两条速度都设为 3 倍，完全退出再打开游戏后，血量应回到 1 倍，两条速度仍为 3 倍。

`Proficiency` 页的 `Art XP` 是武技的等级经验，`Dir. XP` 是变异方向的经验。正值达到 +85 和 +577 分别进入 Mighty 和 Peerless，负值达到 -85 和 -577 分别进入 Nimble 和 Swift。切到 `Mods` 页，可在制作或强化前开启 `Craft Without Materials`，金币、配方解锁和升级所需的原装备仍照原规则处理。单独打开 `Keep Item Art Components` 时，战斗中发动道具技能后保留所用组件，发动时仍需持有足够的组件。两个开关会跨重启保存。`Graphics` 页可将引擎帧率上限设为 30 FPS，关闭开关即恢复原来的帧率规则。

`Encounters` 页默认选中 `None`。选中怪物后，符合条件的野外遇敌使用该怪物的原有编成和数量。选择持续到恢复默认、切回 `None` 或重启游戏。

测第 7 项时，请选已经满足前置条件、仍有后续红框对话的队友。完成一段对话后退出到世界地图，再进城一次，查看下一段是否出现。此改动保留招募、任务、主线和阶段条件。

已验证 APK 签名和包结构、敌人血量 ARM64 指令以及补丁重建后的 216 个比较点。手机上的安装、菜单和玩法尚未实测。

## 维护与复现

- `Build-Tlr.ps1` 从指定版本原始 APK 构建，增加 `-AwakeningDelta` 可生成 v0.8 的数据匹配版。运行 `Get-Help .\Build-Tlr.ps1 -Syntax` 查看参数。
- 构建需要 Python 3.11+、JDK 17、可供 `javac` 使用的 Android SDK `android.jar`、Android Build Tools、smali/baksmali 3.0.10。Python 构建依赖见 `requirements-build.txt`。
- 重建 OBB 补丁时先用 `scan_tlr_awakening.py <原始数据目录> <报告.json>`，再运行 `patch_tlr_awakening.py build <原始OBB> <报告.json> <新OBB路径> <新delta路径>`。
- 签名密钥由维护者在本地保存。自行用新密钥构建的 APK 无法直接覆盖 Release 里的测试版。
- 仓库提交包含维护脚本和界面源文件。APK 和小补丁位于 Release 附件，原始 OBB 和存档由使用者在本地保管。
