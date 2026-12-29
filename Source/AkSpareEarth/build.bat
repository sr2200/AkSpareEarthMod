@echo off
rem AK Spare Earth: development build.
rem   Runs "gradlew build": unit tests and the mod jar (build\libs).
rem   The version is not raised: build.gradle names a development build <next patch>-dev.<commits>+<Minecraft>
rem   (e.g. 0.2.1-dev.3+26.4.1). gradle.properties changes only when publishing (release.bat).
rem   Arguments go to Gradle (e.g. build.bat --offline)
setlocal
cd /d "%~dp0"

rem Full path: some environments do not run programs from the current folder (NoDefaultCurrentDirectoryInExePath).
call "%~dp0gradlew.bat" build %*
if errorlevel 1 (
  echo Build failed.
  exit /b 1
)

echo.
echo Mod jar: %~dp0build\libs
endlocal
