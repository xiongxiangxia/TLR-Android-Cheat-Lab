@echo off
setlocal
set "ADB_MDNS_AUTO_CONNECT=0"
set "ADB=%~dp0adb.exe"
set "REPORT=%~dp0TLR-training-live-log.txt"
if not exist "%ADB%" (
    echo Put this script next to adb.exe and try again.
    pause
    exit /b 1
)
"%ADB%" -L tcp:localhost:5037 -d get-state >nul 2>&1
if errorlevel 1 (
    echo Connect one phone over USB and approve the USB debugging prompt.
    pause
    exit /b 1
)
echo Recording to "%REPORT%"
echo Reproduce the issue, then press Ctrl+C to stop recording.
"%ADB%" -L tcp:localhost:5037 -d logcat -T 1 -v threadtime -s TLRAutoTraining:I AndroidRuntime:E DEBUG:E *:S > "%REPORT%"
