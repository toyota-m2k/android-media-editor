@echo off
rem Build the signed release APK without starting Android Studio.
rem Extra arguments are passed to Gradle (e.g. build-release.bat --refresh-dependencies).
setlocal

rem Use the JDK bundled with Android Studio if JAVA_HOME is not set.
if not defined JAVA_HOME set "JAVA_HOME=%LOCALAPPDATA%\Programs\Android Studio\jbr"

cd /d "%~dp0"
call "%~dp0gradlew.bat" :appMediaEditor:assembleRelease %*
exit /b %ERRORLEVEL%
