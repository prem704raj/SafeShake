param()
$ErrorActionPreference = 'Stop'
$taskRoot = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..'))
Push-Location -LiteralPath $taskRoot
try {
    # Signing values come from environment variables; never write or print their contents.
    & .\gradlew.bat --no-daemon --max-workers=2 verifyPlayRelease
    if ($LASTEXITCODE -ne 0) { throw 'Play release configuration is incomplete. See play-store/RELEASE_CHECKLIST.md.' }
    & .\gradlew.bat --no-daemon --max-workers=2 testDebugUnitTest lintRelease assembleRelease bundleRelease
    if ($LASTEXITCODE -ne 0) { throw 'Release verification or packaging failed.' }
    & (Join-Path $PSScriptRoot 'verify-release-manifest.ps1')
    Write-Output 'Signed artifacts are in app/build/outputs/apk/release and app/build/outputs/bundle/release. Complete the manual release gates before uploading.'
} finally { Pop-Location }
