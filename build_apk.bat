@echo off
chcp 65001 >nul
cd /d "%~dp0"
echo === 编译头显 APK（文竹 XR）===
call gradlew.bat assembleDebug
if errorlevel 1 (
  echo.
  echo [x] 编译失败，看上面的报错。
  pause
  exit /b 1
)
if not exist "..\dist" mkdir "..\dist"
copy /y "app\build\outputs\apk\debug\app-debug.apk" "..\dist\文竹XR-1.5.apk" >nul
echo.
echo [OK] 产物： dist\文竹XR-1.5.apk
echo 装到头显： adb install -r "dist\文竹XR-1.5.apk"
pause

