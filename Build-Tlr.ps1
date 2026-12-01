param(
    [Parameter(Mandatory)][string]$OriginalApk,
    [Parameter(Mandatory)][string]$OutputApk,
    [Parameter(Mandatory)][string]$JavaBin,
    [Parameter(Mandatory)][string]$AndroidJar,
    [Parameter(Mandatory)][string]$BuildTools,
    [Parameter(Mandatory)][string]$BaksmaliJar,
    [Parameter(Mandatory)][string]$SmaliJar,
    [Parameter(Mandatory)][string]$Keystore,
    [string]$KeyAlias = 'tlr-test',
    [string]$AwakeningDelta
)

$ErrorActionPreference = 'Stop'
if (-not $env:TLR_TEST_KEY_PASSWORD) { throw 'Set TLR_TEST_KEY_PASSWORD before signing.' }

function Invoke-Checked([string]$Program, [string[]]$Arguments) {
    & $Program @Arguments
    if ($LASTEXITCODE -ne 0) { throw "$Program failed with exit code $LASTEXITCODE" }
}

$source = (Resolve-Path -LiteralPath $OriginalApk).Path
$destination = $ExecutionContext.SessionState.Path.GetUnresolvedProviderPathFromPSPath($OutputApk)
if (Test-Path -LiteralPath $destination) { throw "Output already exists: $destination" }
$temp = Join-Path $PSScriptRoot ('build-' + [guid]::NewGuid().ToString('N'))
$classes = Join-Path $temp 'classes'
$dexDir = Join-Path $temp 'dex'
New-Item -ItemType Directory -Path $temp, $classes, $dexDir | Out-Null
$ui = Join-Path $PSScriptRoot 'tlr-ui'
$pack = Join-Path $ui 'pack_preview.py'
$integrity = Join-Path $ui 'package_integrity.py'
$java = Join-Path $JavaBin 'java.exe'
$certificate = Join-Path $temp 'signer.der'
$menu = Join-Path $temp 'rms.dex'
$smali = Join-Path $temp 'rms-smali'
$rebuilt = Join-Path $temp 'rms-rebuilt.dex'
$jar = Join-Path $temp 'preview.jar'
$base = Join-Path $temp 'base.apk'
$unsigned = Join-Path $temp 'unsigned.apk'
$checked = Join-Path $temp 'checked.apk'
$aligned = Join-Path $temp 'aligned.apk'

Invoke-Checked 'python' @((Join-Path $PSScriptRoot 'build_tlr_battle_speed.py'), $source, $base)
Invoke-Checked 'python' @($pack, 'extract-menu', $base, $menu)
Invoke-Checked $java @('-jar', $BaksmaliJar, 'disassemble', $menu, '-o', $smali)
$generalSmali = Join-Path $smali 'com/fiveplay/mod/RMS/General.smali'
$generalText = [System.IO.File]::ReadAllText($generalSmali)
$logoCall = '    invoke-static {p1, p2, p0, p3, p4}, Lcom/fiveplay/mod/RMS/internal/LogoRMS;->Show(Ljava/util/concurrent/Semaphore;Ljava/lang/String;[BII)V'
if (($generalText.Split(@($logoCall), [System.StringSplitOptions]::None).Length - 1) -ne 1) {
    throw 'Unexpected 5play logo call'
}
$generalText = $generalText.Replace($logoCall, '    nop')
[System.IO.File]::WriteAllText($generalSmali, $generalText, [System.Text.UTF8Encoding]::new($false))
Invoke-Checked 'python' @($pack, 'hook-smali', (Join-Path $smali 'com/fiveplay/mod/RMS/internal/ModMenuRMS.smali'), '--external-helper')
Invoke-Checked $java @('-jar', $SmaliJar, 'assemble', $smali, '-o', $rebuilt)
$sources = @((Join-Path $ui 'ProficiencyPreview.java'), (Join-Path $ui 'GameProficiency.java'),
    (Join-Path $ui 'EncounterCatalog.java'), (Join-Path $ui 'OverlaySettings.java'),
    (Join-Path $ui 'GameToggles.java'), (Join-Path $ui 'AutoTraining.java'))
Invoke-Checked (Join-Path $JavaBin 'javac.exe') (@('-encoding','UTF-8','--release','8','-classpath',$AndroidJar,'-d',$classes) + $sources)
Invoke-Checked (Join-Path $JavaBin 'jar.exe') @('cf', $jar, '-C', $classes, 'tlr')
Invoke-Checked $java @('-cp',(Join-Path $BuildTools 'lib/d8.jar'),'com.android.tools.r8.D8','--min-api','24','--lib',$AndroidJar,'--output',$dexDir,$jar)
$packArgs = @($pack,'build',$base,$unsigned,$rebuilt,'--helper',(Join-Path $dexDir 'classes.dex'),
    '--enemy-hp','--encounter-selector')
if ($AwakeningDelta) { $packArgs += @('--awakening-delta', (Resolve-Path -LiteralPath $AwakeningDelta).Path) }
Invoke-Checked 'python' $packArgs
Invoke-Checked (Join-Path $JavaBin 'keytool.exe') @('-exportcert','-keystore',$Keystore,'-alias',$KeyAlias,'-storepass:env','TLR_TEST_KEY_PASSWORD','-file',$certificate)
Invoke-Checked 'python' @($integrity,'update',$unsigned,$certificate,'--output',$checked)
Invoke-Checked (Join-Path $BuildTools 'zipalign.exe') @('-P','16','-f','4',$checked,$aligned)
$signer = Join-Path $BuildTools 'lib/apksigner.jar'
Invoke-Checked $java @('-jar',$signer,'sign','--v1-signing-enabled','true','--v1-signer-name','TLRTEST','--v4-signing-enabled','false','--ks',$Keystore,'--ks-key-alias',$KeyAlias,'--ks-pass','env:TLR_TEST_KEY_PASSWORD','--out',$destination,$aligned)
Invoke-Checked $java @('-jar',$signer,'verify','--verbose',$destination)
Invoke-Checked 'python' @($integrity,'verify',$destination,$certificate)
Invoke-Checked (Join-Path $BuildTools 'zipalign.exe') @('-c','-P','16','4',$destination)
Write-Output $destination
