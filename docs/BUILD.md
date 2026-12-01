# 从源码构建

## 环境

- 匹配项目的《最后的神迹 Remastered》Android 1.0.3 ARM64 输入 APK。项目使用的输入来自 [5play 游戏下载页](https://5play.org/en/11517-the-last-remnant-remastered.html)。构建脚本会校验输入中的游戏库哈希及原始指令。
- Windows PowerShell、JDK 17、Android SDK 的 `android.jar`，以及提供 D8、apksigner 和 zipalign 的 Android Build Tools。
- 可用 `java -jar` 启动的 baksmali 和 smali，本地使用 3.0.10 的完整 JAR。
- PKCS#12 或 JKS 签名库及对应别名。与旧版使用相同签名时，才能覆盖安装旧版。密钥和口令由构建者保管。
- Python 和 `requirements-build.txt` 中的依赖。

## 构建与检查

在仓库根目录打开 PowerShell。

```powershell
python -m pip install -r .\requirements-build.txt

# 在当前 PowerShell 会话中预先设置 TLR_TEST_KEY_PASSWORD。
.\Build-Tlr.ps1 `
  -OriginalApk 'D:\TLR\input.apk' `
  -OutputApk 'D:\TLR\TLR-1.0.3-local.apk' `
  -JavaBin 'C:\tools\jdk-17\bin' `
  -AndroidJar 'C:\Android\Sdk\platforms\android-35\android.jar' `
  -BuildTools 'C:\Android\Sdk\build-tools\35.0.0' `
  -BaksmaliJar 'C:\tools\baksmali-3.0.10-fat-release.jar' `
  -SmaliJar 'C:\tools\smali-3.0.10-fat-release.jar' `
  -Keystore 'D:\TLR\tlr-test-key.p12' `
  -KeyAlias 'tlr-test'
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
