@echo off
rem build.cmd -- offline-friendly Gradle launcher for this project.
rem
rem Why not gradlew: services.gradle.org / downloads.gradle.org are unreachable on this
rem machine, so the 8.8 wrapper distribution (the workspace baseline) cannot be fetched.
rem We reuse a Gradle distribution that is already unpacked under
rem %USERPROFILE%\.gradle\wrapper\dists. 8.14.2 is the newest 8.x that is fully unpacked here.
rem
rem Usage:
rem   build.cmd build             -> build/libs/build_dimension-<version>.jar
rem   build.cmd compileJava       -> compile only
rem   build.cmd build --offline   -> offline build (after the first successful run)
rem
rem Override the Gradle launcher with:  set GRADLE_CMD=C:\path\to\gradle.bat

setlocal enabledelayedexpansion

set "JAVA_HOME=C:\Program Files\Java\jdk-17.0.4"
if not exist "%JAVA_HOME%\bin\java.exe" (
    echo [build.cmd] JDK 17 not found at "%JAVA_HOME%".
    exit /b 2
)

set "GRADLE_BIN="
if defined GRADLE_CMD if exist "%GRADLE_CMD%" set "GRADLE_BIN=%GRADLE_CMD%"

rem Preferred versions (first fully-unpacked one wins). Gradle 9.x is deliberately excluded:
rem ForgeGradle 6 does not support it.
for %%V in (8.8 8.14.2 8.10.2 8.9 8.7 8.6 8.5 8.4 8.3 8.2 8.1.1 8.1 8.0.2 7.6.4 7.6.3 7.6.2 7.6.1 7.6) do (
    if not defined GRADLE_BIN (
        for /d %%D in ("%USERPROFILE%\.gradle\wrapper\dists\gradle-%%V-bin\*") do (
            if exist "%%D\gradle-%%V\bin\gradle.bat" set "GRADLE_BIN=%%D\gradle-%%V\bin\gradle.bat"
        )
    )
)

if not defined GRADLE_BIN (
    echo [build.cmd] No usable Gradle 7.6/8.x distribution found under
    echo             "%USERPROFILE%\.gradle\wrapper\dists".
    echo             Set GRADLE_CMD to a gradle.bat and retry.
    exit /b 2
)

rem Gradle extracts and loads native-platform.dll from GRADLE_USER_HOME. On this machine the
rem shared %USERPROFILE%\.gradle cache cannot be used for that (the DLL fails to load), so keep
rem a project-local Gradle home. It is git-ignored and only holds this project's caches.
if not defined GRADLE_USER_HOME set "GRADLE_USER_HOME=%CD%\.gradle-home"

echo [build.cmd] JAVA_HOME=%JAVA_HOME%
echo [build.cmd] gradle   =%GRADLE_BIN%
echo [build.cmd] cache    =%GRADLE_USER_HOME%

call "%GRADLE_BIN%" %*
exit /b %ERRORLEVEL%
