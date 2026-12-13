# Uninstalls CPU Builder: deletes your saved progress and settings, then removes the program.
# This script ships inside the installed app, in <install folder>\app\resources.

$installDir = Split-Path -Parent (Split-Path -Parent $PSScriptRoot)
$launcher = Join-Path $installDir 'cpu-builder.exe'

Set-Location $env:TEMP

Write-Host 'Deleting your saved progress and settings...'
$cleanup = Start-Process -FilePath $launcher -ArgumentList '--delete-user-data' -Wait -PassThru
if ($cleanup.ExitCode -ne 0) {
    Write-Host "Warning: could not delete all of your saved progress and settings (exit code $($cleanup.ExitCode))."
}

Write-Host 'Removing the CPU Builder program...'
$keys = @(
    'HKLM:\Software\Microsoft\Windows\CurrentVersion\Uninstall\*',
    'HKLM:\Software\WOW6432Node\Microsoft\Windows\CurrentVersion\Uninstall\*',
    'HKCU:\Software\Microsoft\Windows\CurrentVersion\Uninstall\*'
)
$entry = Get-ItemProperty -Path $keys -ErrorAction SilentlyContinue |
    Where-Object { $_.DisplayName -eq 'cpu-builder' } |
    Select-Object -First 1

if ($null -eq $entry) {
    Write-Host 'CPU Builder is not registered with Windows, so nothing was uninstalled.'
    exit 1
}

$uninstall = Start-Process -FilePath 'msiexec.exe' -ArgumentList '/x', $entry.PSChildName, '/passive' -Wait -PassThru
Write-Host "The uninstaller finished with exit code $($uninstall.ExitCode)."
if ($uninstall.ExitCode -eq 0) {
    Write-Host 'CPU Builder was removed.'
} else {
    Write-Host 'CPU Builder may not have been removed completely.'
}
exit $uninstall.ExitCode
