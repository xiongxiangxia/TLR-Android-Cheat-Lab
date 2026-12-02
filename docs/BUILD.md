# 从源码构建

## v124 是怎么做出来的

发布的 v124 是在 Windows 本地用仓库的 [Build-Tlr.ps1](../Build-Tlr.ps1) 从现成 APK 重建的。输入是 `the-last-remnant-remastered-1.0.3-mod-menu-5play.ru.apk`，其中已经有 UE4 游戏和原始悬浮菜单。仓库提供修改用的 Java、smali 和 Python 脚本。整个流程只需要匹配的输入 APK 和下面列出的工具，构建 v124 时没有使用 OBB、手机或 UE4 工程。

1. **校验输入并生成基础包。** [build_tlr_battle_speed.py](../build_tlr_battle_speed.py) 读取 APK 中的 `lib/arm64-v8a/libUE4.so`，核对 SHA-256 和补丁点原始字节，应用移动、掉落、自动 QTE、同伴装备等基础修改，生成 `base.apk`。
2. **接入修改器界面。** [pack_preview.py](../tlr-ui/pack_preview.py) 从 `libRMS.so` 提取原有菜单 DEX。baksmali 将它反汇编成 smali，脚本加上打开浮窗时的入口，再用 smali 组回 DEX。与此同时，`javac` 编译 `tlr-ui/` 的 Java 源码，再由 D8 生成供 APK 加载的辅助 DEX。
3. **组装功能并重新打包。** [pack_preview.py](../tlr-ui/pack_preview.py) 放回原菜单 DEX、加入辅助 DEX 和遇敌目录，并调用对应 Python 模块写入游戏原生补丁。自动练级的选招主体在 Java，原生指令提交和伤害保护在 Python 生成的补丁里。这个阶段的输出是 `unsigned.apk`。
4. **对齐、签名并检查。** [package_integrity.py](../tlr-ui/package_integrity.py) 更新包内完整性数据。随后用 `zipalign` 对齐，`apksigner` 用项目测试密钥签名。构建脚本最后核对签名、包内完整性和对齐。最终文件写到 `-OutputApk`。

v124 签名和包完整性验证已通过。本地包的 SHA-256 与 GitHub Release 附件一致。独立构建时，工具版本、签名库和打包元数据都可能改变 APK 的文件哈希。

| 构建参考 | SHA-256 |
| --- | --- |
| v124 使用的输入 APK | `0ebf7ac6b91873d7c520ec40e479ff73dd2c3725dbcd61221bee58eee595fe24` |
| 脚本接受的输入 `libUE4.so` | `1dc21aab02391670888421ef2be89cd6207b650f21887e4dbdb44e94934f8ef8` |
| 已发布的 v124 APK | `a4b759fac444a275c0d93b621616ee66ea873d730925294721dffaa1dad18f7f` |

修改版依然在**运行时**读取游戏数据。手机端按[安装说明](INSTALL.md)保留 OBB 和 data。可选觉醒补丁单独生成和安装。

## 环境

- 匹配项目的《最后的神迹 Remastered》Android 1.0.3 ARM64 输入 APK。项目使用的输入来自 [5play 游戏下载页](https://5play.org/en/11517-the-last-remnant-remastered.html)。构建脚本会校验输入中的游戏库哈希及原始指令。
- Windows PowerShell、JDK 17、Android 编译用 API stub JAR，以及提供 D8、apksigner 和 zipalign 的 Android Build Tools。v124 发布时用的是 JDK 17.0.21.1、Build Tools 35.0.1 和本地 `tlr-android-stubs.jar`。已额外用官方 Android SDK Platform 35（revision 2）的 `android.jar` 完整重建验证，签名和包检查通过，APK 的清单与原生游戏库和发布版逐字节一致。
- 可用 `java -jar` 启动的 baksmali 和 smali，本地使用 3.0.10 的完整 JAR。
- PKCS#12 或 JKS 签名库及对应别名。与旧版使用相同签名时，才能覆盖安装旧版。密钥和口令由构建者保管。
- Python 和 `requirements-build.txt` 中的依赖。

## 签名准备与构建

已有测试签名库时沿用原库和别名。独立开发者可用自己的签名库。首次生成时，`keytool` 会交互询问口令。

```powershell
& 'C:\tools\jdk-17\bin\keytool.exe' -genkeypair -storetype PKCS12 `
  -keystore 'D:\TLR\my-tlr-test-key.p12' -alias 'tlr-test' `
  -keyalg RSA -keysize 2048 -validity 10000
```

用自己的签名构建后，Android 无法覆盖安装现有发布包。更换签名前按[安装说明](INSTALL.md)备份存档和游戏下载数据。

在仓库根目录打开 PowerShell。

```powershell
python -m pip install -r .\requirements-build.txt

$signingPassword = Read-Host 'Signing keystore password' -AsSecureString
$env:TLR_TEST_KEY_PASSWORD = [pscredential]::new('tlr', $signingPassword).GetNetworkCredential().Password
.\Build-Tlr.ps1 `
  -OriginalApk 'D:\TLR\input.apk' `
  -OutputApk 'D:\TLR\TLR-1.0.3-local.apk' `
  -JavaBin 'C:\tools\jdk-17\bin' `
  -AndroidJar 'C:\Android\Sdk\platforms\android-35\android.jar' `
  -BuildTools 'C:\Android\Sdk\build-tools\35.0.1' `
  -BaksmaliJar 'C:\tools\baksmali-3.0.10-fat-release.jar' `
  -SmaliJar 'C:\tools\smali-3.0.10-fat-release.jar' `
  -Keystore 'D:\TLR\my-tlr-test-key.p12' `
  -KeyAlias 'tlr-test'
Remove-Item Env:TLR_TEST_KEY_PASSWORD
```

改成实际路径，并确保输出 APK 文件名不存在。脚本编译 Java 修改器、重组 DEX、应用原生补丁、更新包内完整性数据、对齐并签名，最后验证签名和对齐。v124 的发布包使用默认构建参数。觉醒 patch2 的安装独立进行，详见[安装页](INSTALL.md)。

可在仓库根目录运行现有的 Python 检查。

```powershell
python -m pip install unicorn

$tests = 'party_preset_snapshot', 'party_preset_validation',
         'training_command_decode', 'training_game_data', 'training_policy'
foreach ($name in $tests) {
    python ".\tlr-ui\test_$name.py"
    if ($LASTEXITCODE -ne 0) { throw "Failed: $name" }
}

$apk = 'D:\TLR\TLR-1.0.3-local.apk'
$apkTests = 'saved_position_staging', 'training_battle_reset',
            'training_emergency', 'training_selection'
foreach ($name in $apkTests) {
    python ".\tlr-ui\test_$name.py" $apk
    if ($LASTEXITCODE -ne 0) { throw "Failed: $name" }
}
```

前一组检查队伍预设及练级数据和策略，第二组在 ARM64 模拟器上检查构建后的 APK。发布前还应在手机上检查启动和覆盖安装、战斗选招、Save/Load、跨图传送，以及 Add Item 展开和切页行为。

## 从哪里继续开发

有仓库访问权限的开发者可以从 `main` 克隆后切分支。要对照发布版，使用 [v124 源码快照](https://github.com/xiongxiangxia/TLR-Android-Cheat-Lab/tree/c453846076dba06fdc4c7ed1726e787ad79ff85f)。

```powershell
git clone https://github.com/xiongxiangxia/TLR-Android-Cheat-Lab.git
Set-Location .\TLR-Android-Cheat-Lab
git switch -c my-change
```

- 只改界面或开关交互时，从 `ProficiencyPreview.java` 下手。读取角色和物品数据看 `GameProficiency.java`。设置默认值、持久化和地址对应关系看 `OverlaySettings.java` 和 `GameToggles.java`。
- 改自动练级策略时，从 [Auto Training 实现文档](AUTO-TRAINING.md) 对照到 `AutoTraining.java`。涉及指令回传或临时降伤时，连同原生补丁和现有测试一起检查。
- 改游戏原生行为时，找到对应 `patch_*.py`，在匹配的输入 APK 上校验原始字节。新增补丁时要在 `pack_preview.py` 的组装顺序中接入，再从同一输入 APK 重建。脚本报 `Unsupported libUE4.so build` 时应先检查输入文件，原生偏移和指令依赖具体游戏版本。
- 构建完成后看本次的 `build-<ID>/` 定位中间文件。若在编译、重组、补丁或签名阶段失败，脚本会停止并报失败阶段。用更新后的 APK 重跑对应检查，安装验证后再更新版本记录。

## 源码导航

| 位置 | 用途 |
| --- | --- |
| [Build-Tlr.ps1](../Build-Tlr.ps1) | 重建、签名、核验 APK |
| [tlr-ui/](../tlr-ui/) | 修改器界面、数据读取、ARM64 原生补丁与相关测试 |
| [AutoTraining.java](../tlr-ui/AutoTraining.java) | 战斗指令读取、练级评分、复活与收尾估算 |
| [patch_party_talk.py](../tlr-ui/patch_party_talk.py) | 装备索取模式、队列及旧装备返还 |
| [patch_quick_save.py](../tlr-ui/patch_quick_save.py)、[patch_quick_load.py](../tlr-ui/patch_quick_load.py) | 槽位 99 的快捷流程 |
| [Apply-Tlr-Awakening.ps1](../Apply-Tlr-Awakening.ps1) | 由原始 patch2 和差分生成觉醒补丁的三件套 |
| [tools/](../tools/) | ADB 日志采集 |

---

# English

## How v124 is built

The Windows build starts with the existing 5play Android 1.0.3 ARM64 APK, which contains the game and original floating menu. The repository supplies Java, smali and Python changes. OBB and a phone are not needed for the build.

1. `build_tlr_battle_speed.py` validates the input libUE4.so hash and expected instructions, then applies the base movement, drop, automatic QTE and companion-equipment patches.
2. `pack_preview.py` extracts the menu DEX from libRMS.so. baksmali disassembles it, the bridge is added, and smali rebuilds it. javac and D8 compile the Java overlay.
3. The packer adds the DEX and encounter catalog, applies native patches and writes an unsigned APK.
4. `package_integrity.py` updates internal checks. zipalign aligns the package and apksigner signs it. The build verifies signature, integrity and alignment.

Input APK SHA-256 is `0ebf7ac6b91873d7c520ec40e479ff73dd2c3725dbcd61221bee58eee595fe24`. Input libUE4.so SHA-256 is `1dc21aab02391670888421ef2be89cd6207b650f21887e4dbdb44e94934f8ef8`. Released v124 APK SHA-256 is `a4b759fac444a275c0d93b621616ee66ea873d730925294721dffaa1dad18f7f`. Build tools, signing keys and metadata can change the output hash.

## Requirements and commands

Use Windows PowerShell, Python dependencies in requirements-build.txt, JDK 17, Android API stubs, Android Build Tools, baksmali and smali 3.0.10, and a PKCS#12 or JKS key. The released APK used JDK 17.0.21.1, Build Tools 35.0.1 and local stubs. A full build using official Android SDK Platform 35 revision 2 was also verified.

Generate a signing key if needed. keytool prompts for its password.

```powershell
& 'C:\tools\jdk-17\bin\keytool.exe' -genkeypair -storetype PKCS12 `
  -keystore 'D:\TLR\my-tlr-test-key.p12' -alias 'tlr-test' `
  -keyalg RSA -keysize 2048 -validity 10000
```

From the repository root, install dependencies, enter the signing password and build. Replace the example paths and choose an output file that does not already exist.

```powershell
python -m pip install -r .\requirements-build.txt

$signingPassword = Read-Host 'Signing keystore password' -AsSecureString
$env:TLR_TEST_KEY_PASSWORD = [pscredential]::new('tlr', $signingPassword).GetNetworkCredential().Password
.\Build-Tlr.ps1 `
  -OriginalApk 'D:\TLR\input.apk' `
  -OutputApk 'D:\TLR\TLR-1.0.3-local.apk' `
  -JavaBin 'C:\tools\jdk-17\bin' `
  -AndroidJar 'C:\Android\Sdk\platforms\android-35\android.jar' `
  -BuildTools 'C:\Android\Sdk\build-tools\35.0.1' `
  -BaksmaliJar 'C:\tools\baksmali-3.0.10-fat-release.jar' `
  -SmaliJar 'C:\tools\smali-3.0.10-fat-release.jar' `
  -Keystore 'D:\TLR\my-tlr-test-key.p12' `
  -KeyAlias 'tlr-test'
Remove-Item Env:TLR_TEST_KEY_PASSWORD
```

Run the existing tests. The first group checks party presets and training logic. The second group uses unicorn to simulate the built APK.

```powershell
python -m pip install unicorn

$tests = 'party_preset_snapshot', 'party_preset_validation',
         'training_command_decode', 'training_game_data', 'training_policy'
foreach ($name in $tests) {
    python ".\tlr-ui\test_$name.py"
    if ($LASTEXITCODE -ne 0) { throw "Failed: $name" }
}

$apk = 'D:\TLR\TLR-1.0.3-local.apk'
$apkTests = 'saved_position_staging', 'training_battle_reset',
            'training_emergency', 'training_selection'
foreach ($name in $apkTests) {
    python ".\tlr-ui\test_$name.py" $apk
    if ($LASTEXITCODE -ne 0) { throw "Failed: $name" }
}
``` A newly generated key cannot update the published APK in place. Back up saves and data before changing signatures. Follow automated checks with phone tests for startup, updating, battle selection, presets, teleport and item addition.

## Continue development

Clone the repository and create a branch.

```powershell
git clone https://github.com/xiongxiangxia/TLR-Android-Cheat-Lab.git
Set-Location .\TLR-Android-Cheat-Lab
git switch -c my-change
```

The [v124 source snapshot](https://github.com/xiongxiangxia/TLR-Android-Cheat-Lab/tree/c453846076dba06fdc4c7ed1726e787ad79ff85f) matches the released feature code.

- ProficiencyPreview.java handles overlay controls, GameProficiency.java reads game data, and OverlaySettings.java and GameToggles.java map and persist settings.
- AutoTraining.java contains decisions. See the [Auto Training guide](AUTO-TRAINING.md#english) for selection and emergency protection patches.
- Native behavior lives in patch_*.py. Verify original instructions, connect new patches in pack_preview.py and rebuild from the matching input. An unsupported libUE4.so error indicates an input mismatch.
- Inspect the generated build-<ID> directory to diagnose failed stages. Re-run relevant tests and update the changelog before releasing.

## Source map

| Location | Purpose |
| --- | --- |
| [Build-Tlr.ps1](../Build-Tlr.ps1) | Rebuild, sign and verify the APK |
| [tlr-ui/](../tlr-ui/) | Overlay, game data reading, ARM64 patches and tests |
| [AutoTraining.java](../tlr-ui/AutoTraining.java) | Command reading, scoring, revival and pacing |
| [patch_party_talk.py](../tlr-ui/patch_party_talk.py) | Equipment request modes, queue and old-equipment returns |
| [patch_quick_save.py](../tlr-ui/patch_quick_save.py), [patch_quick_load.py](../tlr-ui/patch_quick_load.py) | Slot 99 quick flows |
| [Apply-Tlr-Awakening.ps1](../Apply-Tlr-Awakening.ps1) | Generate the optional awakening patch2 file set |
| [tools/](../tools/) | ADB log collection |
