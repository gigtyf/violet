@echo off
chcp 65001 >nul
title Build violet_pregnancy jar
cd /d "%~dp0"

echo ============================================================
echo  Building the mod jar. First run takes 10-40 minutes
echo  (Gradle downloads Minecraft/Forge once, then it's fast).
echo  Do NOT close this window until it says BUILD SUCCESSFUL
echo  or BUILD FAILED.
echo ============================================================
echo.

call gradlew.bat build

if errorlevel 1 (
    echo.
    echo ============================================================
    echo  BUILD FAILED. Copy the text above ^(last 30-50 lines^)
    echo  and send it to the chat - it will be fixed.
    echo ============================================================
    pause
    exit /b 1
)

echo.
echo ============================================================
echo  DONE! The jar is here: build\libs\violet_pregnancy-0.3.0.jar
echo  Copy it to %%APPDATA%%\.minecraft\mods
echo ============================================================
pause
start "" explorer "%~dp0build\libs"
