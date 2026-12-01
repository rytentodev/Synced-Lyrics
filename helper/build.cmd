@echo off
setlocal
set FW=%WINDIR%\Microsoft.NET\Framework64\v4.0.30319
set WM=%WINDIR%\System32\WinMetadata
if not exist "%~dp0bin" mkdir "%~dp0bin"
"%FW%\csc.exe" /nologo /optimize+ /target:exe /platform:anycpu /out:"%~dp0bin\SyncedLyricsHelper.exe" ^
 /r:"%WM%\Windows.Foundation.winmd" /r:"%WM%\Windows.Media.winmd" ^
 /r:"%FW%\System.Runtime.dll" ^
 "%~dp0MediaHelper.cs"
