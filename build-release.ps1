param([string]$PhonkwarePath = (Join-Path $PSScriptRoot '..\Phonkware'))
$ErrorActionPreference = 'Stop'
$PhonkwarePath = (Resolve-Path $PhonkwarePath).Path
Push-Location $PhonkwarePath
try {
    & .\gradlew.bat build --console=plain --no-daemon
    if ($LASTEXITCODE -ne 0) { throw 'Phonkware build failed' }
} finally { Pop-Location }
New-Item -ItemType Directory (Join-Path $PSScriptRoot 'libs\runtime') -Force | Out-Null
Copy-Item (Join-Path $PhonkwarePath 'build\libs\Phonkware.jar') (Join-Path $PSScriptRoot 'libs\Phonkware.jar') -Force
Add-Type -AssemblyName System.IO.Compression.FileSystem
$archive = [IO.Compression.ZipFile]::OpenRead((Join-Path $PSScriptRoot 'libs\Phonkware.jar'))
try {
    foreach ($entry in $archive.Entries) {
        if ($entry.FullName -like 'META-INF/jars/*.jar' -and $entry.Name -notlike 'baritone*') {
            [IO.Compression.ZipFileExtensions]::ExtractToFile($entry, (Join-Path $PSScriptRoot "libs\runtime\$($entry.Name)"), $true)
        }
    }
} finally { $archive.Dispose() }
Push-Location $PSScriptRoot
try {
    & .\gradlew.bat clean build --console=plain --no-daemon
    if ($LASTEXITCODE -ne 0) { throw 'Addon build failed' }
} finally { Pop-Location }
