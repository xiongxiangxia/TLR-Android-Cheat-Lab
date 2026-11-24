# TLR Android Mod Lab

《最后的神迹 Remastered》Android 1.0.3（内部版本 100004）的个人测试项目。测试 APK 和觉醒补丁见 [Releases](../../releases)。

首次测试建议从 [启动修复版](../../releases/tag/v0.10-startup-fix) 下载 v0.10 原始 OBB 版。它包含熟练度、敌人血量和遇敌页，使用现有的原始资源备份。早期测试 APK 沿用了 5play 原包的签名文件名和哈希，可能在启动阶段卡住或退出。修复版按实际打包内容生成校验值，并在签名后重新核对。

## 下载哪个版本

| 版本 | 用途 | `patch2.obb` |
|---|---|---|
| v0.10 原始 OBB 版 | 增加「遇敌」页，从原版怪物名单选择野外战斗编成 | 原始文件 |
| v0.10 觉醒版 | 同样有「遇敌」页，并包含 v0.8 的红框对话改动 | 与 v0.8 相同 |
| v0.9 | 浮窗通过下拉列表查看实际出战和板凳队员的熟练度 | 与 v0.8 相同 |
| v0.7 | 先验证浮窗、熟练度滚动页和敌人血量滑条 | 原始文件 |
| v0.8 | 包含 v0.7 功能，额外把符合前置条件的红框对话等待降为进城一次 | 本项目补丁生成的文件 |

这几个版本均含战斗高速档 4 倍、原冲刺系数再乘 3、战斗材料掉落、自动 QTE 和同伴装备入口。v0.7 和 v0.8 的熟练度页使用示例。v0.9 从运行中的游戏读取队员、法术、道具技能、武器类别和持法等级。固定血量版 v0.4 仅作为历史测试留档。

## 安装

1. **先保留可恢复的存档备份。** 手机如果已经安装本项目的测试版，可以覆盖安装。若当前是 5play 原安装包，签名不同，首次切到测试包需要先卸载，优先在测试机操作。安装 APK 后先别启动。
2. 把原版 `main.100004.…obb` 和 `patch.100004.…obb` 直接放回 `Android/obb/com.square_enix.android_googleplay.thelastremnantremastered/`，文件名保持原样。
3. **v0.7 或 v0.10 原始 OBB 版**使用原来的 `patch2.com.square_enix.android_googleplay.thelastremnantremastered.obb` 和原来的 `.hash`、`.check`。把三个文件放进 `Android/data/com.square_enix.android_googleplay.thelastremnantremastered/files/`。
4. **v0.8、v0.9 和 v0.10 觉醒版**使用同一组觉醒补丁数据。已有 v0.8 的三件套时，覆盖安装新 APK 后可直接使用。首次安装可从 v0.8 Release 下载 `Apply-Tlr-Awakening.ps1` 和 `tlr-awakening-patch2.delta`，在 Windows PowerShell 运行下方命令。把生成的同名 OBB、`.hash` 和 `.check` 放进第 3 步的 `files` 目录，替换旧文件。
5. 文件放好再启动。若要从 v0.8 退回 v0.7，换回原来的 `patch2` 三件套。另两份 OBB 通用。

```powershell
.\Apply-Tlr-Awakening.ps1 `
  -OriginalObb 'D:\TLR\data\com.square_enix.android_googleplay.thelastremnantremastered\files\patch2.com.square_enix.android_googleplay.thelastremnantremastered.obb' `
  -Delta '.\tlr-awakening-patch2.delta' `
  -OutputDirectory '.\patched-patch2'
```

已有 Python 时也可以用 `python patch_tlr_awakening.py apply <原始OBB> <delta> <新OBB完整路径>`。补丁脚本核对原始和成品 SHA-1。输出目录需要约 1.46 GB 空间。

## 测试顺序

读档后打开浮窗，切到「熟练度」。在 v0.9 下拉列表分别选一名出战角色和一名板凳角色，再滑到最后一组。换队或打完战斗后可点「刷新」。再切到「敌人血量」，选定倍率后点「应用」，看到已应用提示后再进战斗。默认 1 倍，低于 1 倍按 0.1 间隔，从 1 倍往上按整数间隔。战斗中点击应用应提示拒绝，本场锁定值保持不变。

v0.10 的「遇敌」页默认选中「无」。选中白泽后，进入普通野外接触战，原敌群应变为一只白泽。选择持续到切回「无」或重启游戏。Boss 可使用原版敌方编成单独挑战，剧情战斗和多阶段事件脚本走原有流程。

测第 7 项时，请选已经满足前置条件、仍有后续红框对话的队友。完成一段对话后退出到世界地图，再进城一次，查看下一段是否出现。此改动保留招募、任务、主线和阶段条件。

已验证 APK 签名和包结构、敌人血量 ARM64 指令以及补丁重建后的 216 个比较点。手机上的安装、菜单和玩法尚未实测。

## 维护与复现

- `Build-Tlr.ps1` 从指定版本原始 APK 构建，增加 `-AwakeningDelta` 可生成 v0.8 的数据匹配版。运行 `Get-Help .\Build-Tlr.ps1 -Syntax` 查看参数。
- 构建需要 Python 3.11+、JDK 17、可供 `javac` 使用的 Android SDK `android.jar`、Android Build Tools、smali/baksmali 3.0.10。Python 构建依赖见 `requirements-build.txt`。
- 重建 OBB 补丁时先用 `scan_tlr_awakening.py <原始数据目录> <报告.json>`，再运行 `patch_tlr_awakening.py build <原始OBB> <报告.json> <新OBB路径> <新delta路径>`。
- 签名密钥由维护者在本地保存。自行用新密钥构建的 APK 无法直接覆盖 Release 里的测试版。
- 仓库提交包含维护脚本和界面源文件。APK 和小补丁位于 Release 附件，原始 OBB 和存档由使用者在本地保管。
