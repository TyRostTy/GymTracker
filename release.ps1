# Publishes a new GymTracker release to GitHub.
# Usage:  .\release.ps1 -Version 1.1.0 -Notes "Added templates"
# Needs: keystore.properties (see keystore.properties.example), GitHub CLI (gh) logged in, Android Studio installed.
param(
    [Parameter(Mandatory = $true)][string]$Version,
    [string]$Notes = ""
)
$ErrorActionPreference = "Stop"
Set-Location $PSScriptRoot

if ($Version -notmatch '^\d+\.\d+\.\d+$') { throw "Version must look like 1.2.3" }
if (-not (Test-Path "keystore.properties")) { throw "keystore.properties is missing. Releases must be signed with your key." }
if (-not (Get-Command gh -ErrorAction SilentlyContinue)) { throw "GitHub CLI (gh) is not installed or not on PATH." }

# Use Android Studio's bundled JDK and a cached Gradle 8.4 so no wrapper is needed.
$jbr = "C:\Program Files\Android\Android Studio\jbr"
if (-not (Test-Path $jbr)) { throw "Android Studio JDK not found at $jbr" }
$env:JAVA_HOME = $jbr
$gradle = Get-ChildItem "$env:USERPROFILE\.gradle\wrapper\dists\gradle-8.4-bin" -Recurse -Filter gradle.bat | Select-Object -First 1
if (-not $gradle) { throw "Gradle 8.4 not found. Open the project in Android Studio once to download it." }

# Bump versionName and versionCode in app/build.gradle.kts
$file = "app\build.gradle.kts"
$text = Get-Content $file -Raw
$code = [int]([regex]::Match($text, 'versionCode = (\d+)').Groups[1].Value) + 1
$text = $text -replace 'versionCode = \d+', "versionCode = $code"
$text = $text -replace 'versionName = "[^"]*"', "versionName = `"$Version`""
Set-Content $file $text -NoNewline
Write-Host "Building $Version (versionCode $code)..."

& $gradle.FullName assembleRelease --no-daemon
if ($LASTEXITCODE -ne 0) { throw "Gradle build failed." }

$apk = "app\build\outputs\apk\release\app-release.apk"
if (-not (Test-Path $apk)) { throw "Release APK not found at $apk" }
$named = "app\build\outputs\apk\release\GymTracker-$Version.apk"
Copy-Item $apk $named -Force

# Native tools like git write harmless warnings to stderr; don't let PowerShell treat those as fatal.
$ErrorActionPreference = "Continue"
function Run-Step($label, [scriptblock]$cmd) {
    & $cmd
    if ($LASTEXITCODE -ne 0) { throw "$label failed." }
}
Run-Step "git add" { git add -A }
Run-Step "git commit" { git commit -m "Release v$Version" }
Run-Step "git tag" { git tag "v$Version" }
Run-Step "git push" { git push origin HEAD --tags }
Run-Step "gh release" { gh release create "v$Version" $named --title "GymTracker $Version" --notes $Notes }
Write-Host "Done. Open GymTracker on your phone: Settings > Check for updates."
