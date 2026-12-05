# Installs Sedir Launcher on an Android TV over the network.
# Usage: .\install.ps1 <tv-ip> [folder-with-apks]
param([Parameter(Mandatory = $true)][string]$Tv, [string]$Dir = ".")
if (-not (Get-Command adb -ErrorAction SilentlyContinue)) { Write-Error "adb not found: install Android platform-tools"; exit 1 }
adb connect "${Tv}:5555"
Read-Host "If the TV asks 'Allow USB debugging?', choose Always allow, then press Enter"
foreach ($apk in @("Sedir-Launcher.apk")) {
    Write-Host "Installing $apk..."
    adb -s "${Tv}:5555" install -r (Join-Path $Dir $apk)
}
adb -s "${Tv}:5555" shell cmd package set-home-activity app.sedir.home/.MainActivity
Write-Host "Done. Press Home on the remote; Sedir is the home screen."
