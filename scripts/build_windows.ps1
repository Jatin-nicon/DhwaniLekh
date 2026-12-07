param(
    [string]$Version = "0.2.0"
)

$ErrorActionPreference = "Stop"
$RepoRoot = Split-Path -Parent $PSScriptRoot
Set-Location $RepoRoot

$PythonExe = if (Test-Path ".venv\Scripts\python.exe") {
    ".venv\Scripts\python.exe"
} else {
    "python"
}

$DistAppDir = Join-Path $RepoRoot "dist\DhwaniLekh"
Get-Process -Name "DhwaniLekh" -ErrorAction SilentlyContinue | Where-Object {
    $_.Path -and $_.Path.StartsWith($DistAppDir, [System.StringComparison]::OrdinalIgnoreCase)
} | ForEach-Object {
    Write-Host "Stopping running DhwaniLekh.exe (PID $($_.Id)) before rebuild..." -ForegroundColor Yellow
    Stop-Process -Id $_.Id -Force
}

Write-Host "=== Generating application icon ===" -ForegroundColor Cyan
& $PythonExe "packaging\generate_icon.py"
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

Write-Host "=== Building standalone DhwaniLekh.exe with PyInstaller ===" -ForegroundColor Cyan
& $PythonExe -m PyInstaller "packaging\dhwanilekh.spec" --noconfirm --clean
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

$DistAppDir = Join-Path $RepoRoot "dist\DhwaniLekh"
Copy-Item "LICENSE" (Join-Path $DistAppDir "LICENSE.txt") -Force
Copy-Item "README.md" (Join-Path $DistAppDir "README.md") -Force
Copy-Item "settings.example.json" (Join-Path $DistAppDir "settings.example.json") -Force

$ZipPath = Join-Path $RepoRoot "dist\DhwaniLekh-$Version-windows-x64-portable.zip"
if (Test-Path $ZipPath) { Remove-Item $ZipPath -Force }
Write-Host "=== Creating portable ZIP: $ZipPath ===" -ForegroundColor Cyan
Compress-Archive -Path "$DistAppDir\*" -DestinationPath $ZipPath

$Iscc = Get-Command "iscc" -ErrorAction SilentlyContinue
if (-not $Iscc -and (Test-Path "C:\Program Files (x86)\Inno Setup 6\ISCC.exe")) {
    $Iscc = "C:\Program Files (x86)\Inno Setup 6\ISCC.exe"
}
if ($Iscc) {
    Write-Host "=== Building Windows Setup Installer with Inno Setup ===" -ForegroundColor Cyan
    & $Iscc "/DMyAppVersion=$Version" "packaging\installer.iss"
} else {
    Write-Host "Inno Setup (iscc) not found locally; skipping Setup.exe (portable ZIP created)." -ForegroundColor Yellow
}

Write-Host "`nBuild complete! Output files in dist\:" -ForegroundColor Green
Get-ChildItem "dist" | Select-Object Name, Length
