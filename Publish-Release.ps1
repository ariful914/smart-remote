
[CmdletBinding()]
param(
    [Parameter(Mandatory = $true)]
    [ValidateNotNullOrEmpty()]
    [string] $Apk,

    [switch] $Publish,

    [string] $Tag,

    [string] $Title,

    [string] $Notes = "Smart Remote Android release.",

    [switch] $Prerelease
)

$ErrorActionPreference = "Stop"

function Invoke-GitHubCli {
    param([Parameter(Mandatory = $true)][string[]] $Arguments)

    & gh @Arguments
    if ($LASTEXITCODE -ne 0) {
        throw "GitHub CLI failed with exit code $LASTEXITCODE."
    }
}

if (-not (Get-Command gh -ErrorAction SilentlyContinue)) {
    throw "GitHub CLI (gh) is required. Install it and run 'gh auth login'."
}

$repoRoot = $PSScriptRoot
$apkPath = $Apk
if (-not [System.IO.Path]::IsPathRooted($apkPath)) {
    $apkPath = Join-Path $repoRoot $apkPath
}
$apkPath = [System.IO.Path]::GetFullPath($apkPath)

if (-not (Test-Path -LiteralPath $apkPath -PathType Leaf)) {
    throw "APK was not found: $apkPath"
}
if ([System.IO.Path]::GetExtension($apkPath) -ne ".apk") {
    throw "The release asset must be an APK file."
}

Push-Location $repoRoot
try {
    $remoteUrl = (& git remote get-url origin 2>$null)
    if ($LASTEXITCODE -ne 0 -or [string]::IsNullOrWhiteSpace($remoteUrl)) {
        throw "Git remote 'origin' is missing."
    }

    if ([string]::IsNullOrWhiteSpace($Tag)) {
        $versionLine = Select-String -Path (Join-Path $repoRoot "app/build.gradle.kts") -Pattern 'versionName\s*=\s*"([^"]+)"'
        if (-not $versionLine -or $versionLine.Line -notmatch 'versionName\s*=\s*"([^"]+)"') {
            throw "Set -Tag explicitly or define versionName in app/build.gradle.kts."
        }
        $Tag = "v$($Matches[1])"
    }

    if ([string]::IsNullOrWhiteSpace($Title)) {
        $Title = "Smart Remote $Tag"
    }

    if (-not $Publish) {
        Write-Host "Validated APK: $apkPath"
        Write-Host "Release tag: $Tag"
        Write-Host "Preview only. Add -Publish to create or update the GitHub release."
        return
    }

    Invoke-GitHubCli @("auth", "status")
    $repo = (& gh repo view --json nameWithOwner --jq .nameWithOwner)
    if ($LASTEXITCODE -ne 0 -or [string]::IsNullOrWhiteSpace($repo)) {
        throw "Could not identify the GitHub repository from origin."
    }

    $releaseTags = (& gh release list --repo $repo --limit 200 --json tagName --jq '.[].tagName')
    if ($LASTEXITCODE -ne 0) {
        throw "Could not list releases for $repo."
    }
    $releaseExists = $releaseTags -contains $Tag

    if ($releaseExists) {
        $uploadArgs = @("release", "upload", $Tag, $apkPath, "--repo", $repo, "--clobber")
        Invoke-GitHubCli $uploadArgs
        if ($Prerelease) {
            Invoke-GitHubCli @("release", "edit", $Tag, "--repo", $repo, "--prerelease")
        }
    } else {
        $createArgs = @(
            "release", "create", $Tag, $apkPath,
            "--repo", $repo,
            "--title", $Title,
            "--notes", $Notes
        )
        if ($Prerelease) {
            $createArgs += "--prerelease"
        }
        Invoke-GitHubCli $createArgs
    }

    Write-Host "Published $apkPath to https://github.com/$repo/releases/tag/$Tag"
} finally {
    Pop-Location
}
