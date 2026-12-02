# 安装、数据目录与日志

## 安装 v124

1. 从 [v124 下载页](../../../releases/tag/v0.36-overlay-style) 下载 `TLR-1.0.3-v124-inventory-dropdown-hints.apk`。下载页保留原标签，以保持地址可用。
2. 备份游戏存档、外部 OBB 和已下载的数据。用文件管理器或电脑检查备份可读后，再进行安装。设备对 `Android/data/` 的访问权限因系统版本而异。
3. 如果手机已装同签名的测试版，关闭游戏后直接覆盖安装。若 Android 提示签名不一致，先确认备份齐全，再从原签名切到测试签名。卸载会清除应用私有数据，可能也会清除外部应用目录。
4. 使用原始游戏下载数据启动。若游戏要求下载，先检查文件名、目录和数据是否齐全，也可让游戏完成原生下载。只复制 `Android/obb/` 可能仍缺 `Android/data/` 下的内容。

项目所用输入 APK 来自 [5play 游戏下载页](https://5play.org/en/11517-the-last-remnant-remastered.html)。这是第三方来源，v124 修改版的附件在上面的 GitHub Release。

包名为 `com.square_enix.android_googleplay.thelastremnantremastered`。手机上的两个路径用途不同。

| 手机路径 | 内容 |
| --- | --- |
| `Android/obb/<包名>/` | 游戏的外部 OBB |
| `Android/data/<包名>/files/` | 游戏下载的文件，包括适用版本的 patch2 OBB、校验文件和 UE4Game 数据 |

备份整个 `UE4Game` 目录，或至少备份里面的 `SaveGames`。移回存档前关闭游戏。Quick Save 使用游戏的 99 号槽，初次使用前保留单独的手动存档。修改器的应用内设置与游戏存档分别保存。

## 可选觉醒补丁

觉醒红框对话的改动在独立 patch2 中。v124 可以使用原始 patch2，保留原版觉醒红框触发条件。想应用独立补丁时，从 [v0.8 Release](../../../releases/tag/v0.8-test) 下载 `Apply-Tlr-Awakening.ps1` 和 `tlr-awakening-patch2.delta`，把两者放在同一目录，在该目录打开 PowerShell。

```powershell
.\Apply-Tlr-Awakening.ps1 `
  -OriginalObb 'D:\你的备份目录\patch2.com.square_enix.android_googleplay.thelastremnantremastered.obb' `
  -Delta '.\tlr-awakening-patch2.delta' `
  -OutputDirectory '.\patched-patch2'
```

把 `-OriginalObb` 改成电脑上原始 patch2 的完整路径。脚本只需要 Windows PowerShell。它会校验输入并在输出目录生成一个同名的新 patch2 OBB，以及对应的 `.hash` 和 `.check`。准备约 1.46 GB 空间。手机上先备份原有三件套，再用**生成的三件套**替换 `Android/data/<包名>/files/` 里的对应文件。切回原版时一起还原三件。

## 抓取日志

电脑端解压 [Android SDK Platform-Tools](https://developer.android.com/tools/releases/platform-tools)。将仓库 [tools](../tools/) 内需要的 `.cmd` 放在 `adb.exe` 旁边。手机开启开发者选项和 **USB debugging**，用数据线连接，解锁并授权这台电脑。可在 PowerShell 运行 `.\adb.exe -d get-state` 检查，正常会显示 `device`。

| 场景 | 步骤 | 输出 |
| --- | --- | --- |
| 启动闪退 | 双击 `Collect-TLR-Startup.cmd`，在手机上复现闪退，再到电脑按任意键 | `TLR-startup-log.txt` |
| 自动练级问题 | **开战前**双击 `Collect-TLR-Training-Live.cmd`，打完整场，回电脑按 Ctrl+C 停止 | `TLR-training-live-log.txt` |
| 战斗已经打完 | 立即双击 `Collect-TLR-Training.cmd`，读取手机日志缓冲区 | `TLR-training-log.txt` |
| 队伍预设 | 在已保存的槽位长按 Load 生成诊断，再运行 `Collect-TLR-Party-Preset.cmd` | `TLR-party-preset-log.txt` |

日志写到脚本所在目录。同名日志在下一次采集时会覆盖，保留多场时请先改名。战后采集只能看到手机日志缓冲区尚存的记录，想看完整战斗优先用实时采集。自动练级日志包含候选指令、估伤、倒下人次和最终选项，可用于复现选招问题。分享问题时附上 APK 版本、手机型号、复现步骤和对应日志。

---

# English

## Install v124

1. Download `TLR-1.0.3-v124-inventory-dropdown-hints.apk` from the [release](../../../releases/tag/v0.36-overlay-style). Its historical tag preserves the URL.
2. Back up saves, external OBB and downloaded game data, and check the copies can be read.
3. Close the game and update an existing build signed with the same key. Different signatures require switching installations after backing up. Uninstallation can remove application data.
4. Start with the original downloaded data. If prompted to download, check filenames and directories or allow the game to download its content.

The package is `com.square_enix.android_googleplay.thelastremnantremastered`. External OBB files reside in `Android/obb/<package>/`. Downloaded patch2, verification files and UE4Game data reside in `Android/data/<package>/files/`. Back up the entire UE4Game directory or at least SaveGames. Quick Save uses slot 99. Trainer preferences are separate from saves. The project's input APK came from the third-party [5play page](https://5play.org/en/11517-the-last-remnant-remastered.html).

## Optional awakening patch

Download `Apply-Tlr-Awakening.ps1` and `tlr-awakening-patch2.delta` from the [v0.8 release](../../../releases/tag/v0.8-test), place them together and open PowerShell there.

```powershell
.\Apply-Tlr-Awakening.ps1 `
  -OriginalObb 'D:\backup\patch2.com.square_enix.android_googleplay.thelastremnantremastered.obb' `
  -Delta '.\tlr-awakening-patch2.delta' `
  -OutputDirectory '.\patched-patch2'
```

Replace the example with the full path to the original patch2. Windows PowerShell is sufficient. The script validates the input and writes a new OBB, .hash and .check to the output directory. Allow approximately 1.46 GB. Back up the original three files, then copy all three generated files into `Android/data/<package>/files/`. Restore all three originals to revert.

## Collect logs

Extract [Android SDK Platform-Tools](https://developer.android.com/tools/releases/platform-tools) and place the repository's [tools](../tools/) scripts beside adb.exe. Enable developer options and USB debugging, connect and unlock the phone, and approve the computer. `.\adb.exe -d get-state` should return `device`.

- Startup crash: run Collect-TLR-Startup.cmd, reproduce the crash, and press a key on the computer.
- Complete training battle: run Collect-TLR-Training-Live.cmd before combat, then press Ctrl+C afterward.
- Recent training: run Collect-TLR-Training.cmd immediately afterward. Results depend on the remaining phone log buffer.
- Party preset: long-press Load on a saved slot, then run Collect-TLR-Party-Preset.cmd.

Logs are saved beside the scripts and overwritten by the next capture of the same name. Rename files to retain multiple battles. Include the APK version, device and reproduction steps when sharing a report.
