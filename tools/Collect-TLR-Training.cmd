@echo off
setlocal
set "ADB=%~dp0adb.exe"
set "REPORT=%~dp0TLR-training-log.txt"
if not exist "%ADB%" (
  echo adb.exe not found next to this script.
  pause
  exit /b 1
)
"%ADB%" devices
"%ADB%" -d logcat -d -v threadtime -s TLRAutoTraining:I AndroidRuntime:E DEBUG:E *:S > "%REPORT%"
if errorlevel 1 (
  echo Failed to collect the log. Check USB debugging and device authorization.
  pause
  exit /b 1
)
echo Log saved to "%REPORT%"
pause
