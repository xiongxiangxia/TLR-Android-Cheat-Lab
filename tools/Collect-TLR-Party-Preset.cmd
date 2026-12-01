@echo off
setlocal
set "ADB_MDNS_AUTO_CONNECT=0"
set "ADB=%~dp0adb.exe"
set "REPORT=%~dp0TLR-party-preset-log.txt"
if not exist "%ADB%" (
    echo adb.exe was not found next to this script.
    exit /b 1
)
"%ADB%" -L tcp:localhost:5037 -d get-state >nul 2>&1
if errorlevel 1 (
    echo Connect and authorize one Android device over ADB.
    exit /b 1
)
"%ADB%" -L tcp:localhost:5037 -d logcat -d -v threadtime -s TLRPartyPreset:I *:S > "%REPORT%"
if errorlevel 1 exit /b 1
findstr /c:"TLRPartyPreset" "%REPORT%" >nul
if errorlevel 1 (
    echo No preset report found. Long-press Load on the occupied slot first.
    exit /b 1
)
echo Saved "%REPORT%"
