# Always and Forever: zips the game files your PC launcher prepared, for the phone.
# Run it on the PC after the game has run there once:
#   powershell -ExecutionPolicy Bypass -File packaging\android\export-game-files.ps1
# It makes "Always and Forever game files.zip" on your Desktop. Copy that to the phone
# and pick it with "Import game files" in the app.
$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.IO.Compression.FileSystem

$roots = @(
  (Join-Path $env:APPDATA 'horizon-launcher'),
  (Join-Path $env:LOCALAPPDATA 'horizon-launcher')
) | Where-Object { Test-Path $_ }

$found = foreach ($root in $roots) {
  Get-ChildItem -Path $root -Recurse -Filter 'horizon-resources.json' -ErrorAction SilentlyContinue |
    Where-Object { $_.DirectoryName -match '\\\.local\\horizon-client\\' }
}
if (-not $found) {
  Write-Host "Couldn't find the prepared game files. Open the Always and Forever launcher, press Play once, then run this again." -ForegroundColor Red
  exit 1
}
$newest = $found | Sort-Object LastWriteTime -Descending | Select-Object -First 1
$source = $newest.DirectoryName
$size = (Get-ChildItem $source -Recurse -File | Measure-Object Length -Sum).Sum / 1MB
Write-Host ("Game files: {0} ({1:N0} MB)" -f $source, $size)

$desktop = [Environment]::GetFolderPath('Desktop')
$zip = Join-Path $desktop 'Always and Forever game files.zip'
if (Test-Path $zip) { Remove-Item $zip }
Write-Host "Zipping... this can take a few minutes."
[System.IO.Compression.ZipFile]::CreateFromDirectory($source, $zip, [System.IO.Compression.CompressionLevel]::Optimal, $false)
$zipSize = (Get-Item $zip).Length / 1MB
Write-Host ("Done: {0} ({1:N0} MB). Copy it to your phone and pick it with Import game files." -f $zip, $zipSize) -ForegroundColor Green
