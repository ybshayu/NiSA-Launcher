@echo off
REM NiSA launcher - one-shot build (Gradle-free chain, see tools/build_apk.ps1).
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0build.ps1" %*
