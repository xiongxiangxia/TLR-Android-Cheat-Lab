@echo off
setlocal
set "game=com.square_enix.android_googleplay.thelastremnantremastered"
set "ADB_MDNS_AUTO_CONNECT=0"
set "adb=adb.exe"
if exist "%~dp0platform-tools\adb.exe" set "adb=%~dp0platform-tools\adb.exe"
if exist "%~dp0adb.exe" set "adb=%~dp0adb.exe"
if "%adb%"=="adb.exe" (
    where adb.exe >nul 2>&1
    if errorlevel 1 (
        echo Put this script in the same folder as adb.exe, then run it again.
        pause
        exit /b 1
    )
)

"%adb%" -L tcp:localhost:5037 -d get-state >nul 2>&1
if errorlevel 1 (
    echo Connect one phone, unlock it and approve the USB debugging prompt.
    echo Then run this script again.
    pause
    exit /b 1
)

echo Open The Last Remnant on your phone. Wait for it to close.
echo Then press any key on this computer to save the report.
pause >nul

set "report=%~dp0TLR-startup-log.txt"
(
    echo === Model ===
    "%adb%" -L tcp:localhost:5037 -d shell getprop ro.product.model
    echo === Android version ===
    "%adb%" -L tcp:localhost:5037 -d shell getprop ro.build.version.release
    echo === OS build ===
    "%adb%" -L tcp:localhost:5037 -d shell getprop ro.build.version.incremental
    echo === Page size ===
    "%adb%" -L tcp:localhost:5037 -d shell getconf PAGE_SIZE
    echo === Game process exit history ===
    "%adb%" -L tcp:localhost:5037 -d shell dumpsys activity exit-info %game%
    echo === Crash buffer ===
    "%adb%" -L tcp:localhost:5037 -d logcat -d -b crash -t 300 -v threadtime
    echo === Recent game log lines ===
    "%adb%" -L tcp:localhost:5037 -d logcat -d -b main -b system -t 2400 -v threadtime | findstr /i /l /c:"%game%" /c:"libRMS.so" /c:"libUE4.so" /c:"TLRPreview" /c:"patch2."
) >"%report%" 2>&1

echo Report saved locally:
echo "%report%"
pause
