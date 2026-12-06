@echo off
rem Builds PogoJump-<version>.jar with plain javac + jar (no Gradle needed).
rem Needs: a Java 25 JDK (javac + jar on PATH, or JAVA_HOME set) and ..\libs\HytaleServer.jar
setlocal
cd /d "%~dp0"
set VERSION=0.4.31
set SERVER_JAR=..\libs\HytaleServer.jar
if exist libs\HytaleServer.jar set SERVER_JAR=libs\HytaleServer.jar
if not exist "%SERVER_JAR%" (
  echo Could not find HytaleServer.jar. Copy it into the libs folder next to this project.
  pause & exit /b 1
)
set JAVAC=javac
set JAR=jar
if defined JAVA_HOME (
  set "JAVAC=%JAVA_HOME%\bin\javac"
  set "JAR=%JAVA_HOME%\bin\jar"
)
"%JAVAC%" -version >nul 2>nul || (
  echo Java 25 JDK not found. Install a JDK 25 ^(e.g. Adoptium Temurin 25^) or set JAVA_HOME.
  pause & exit /b 1
)
if exist build rmdir /s /q build
mkdir build\classes
echo Compiling...
"%JAVAC%" --release 25 -nowarn -d build\classes -cp "%SERVER_JAR%" src\main\java\dev\moxinatdel\pogojump\*.java
if errorlevel 1 ( echo Compile failed. & pause & exit /b 1 )
echo Copying assets...
xcopy /e /i /q /y src\main\resources build\classes >nul
rem 0.3.38: the 598 lean/flip poses ship zipped (Grid.zip). The game can't read a zip, so unpack it
rem into the Grid folder and leave the zip out of the jar. Without this, leaning and flips don't show.
set "LEAN=build\classes\Common\Characters\Animations\PogoJump\Lean"
if exist "%LEAN%\Grid.zip" (
  if not exist "%LEAN%\Grid" (
    echo Unpacking lean poses...
    tar -xf "%LEAN%\Grid.zip" -C "%LEAN%" 2>nul || powershell -NoProfile -Command "Expand-Archive -Force '%LEAN%\Grid.zip' '%LEAN%'"
  )
  del /q "%LEAN%\Grid.zip"
)
if not exist "%LEAN%\Grid\PogoLean_F40_L0.blockyanim" (
  echo Lean poses missing from the build - leaning and flips won't show. & pause & exit /b 1
)
echo Packing jar...
"%JAR%" --create --file PogoJump-%VERSION%.jar -C build\classes .
if errorlevel 1 ( echo Packing failed. & pause & exit /b 1 )
echo.
echo Built PogoJump-%VERSION%.jar - copy it into your Hytale Mods folder.
pause
