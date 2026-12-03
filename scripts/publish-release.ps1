#Requires -Version 5.1
<#
.SYNOPSIS
    Publishes built APKs to a GitHub release.

.DESCRIPTION
    Creates (or reuses) the release for -Tag and uploads every given file.

.EXAMPLE
    $env:GITHUB_TOKEN = "ghp_..."
    .\scripts\publish-release.ps1 -Tag v0.1.0 -Files dist\KokaZero-0.1.0-universal.apk
#>
param(
    [Parameter(Mandatory = $true)]
    [string]$Tag,

    [string]$Repo = "moseszz007/KokaZero",

    [string]$Token = $env:GITHUB_TOKEN,

    [string[]]$Files,

    [string]$Title = "",
    [string]$Notes = "",

    # Publish as a normal (non-prerelease) release and mark it Latest.
    [switch]$Stable
)

$ErrorActionPreference = "Stop"

if (-not $Token) { throw "Set GITHUB_TOKEN or pass -Token" }
if (-not $Files) { throw "Pass at least one -Files entry" }

$headers = @{
    Authorization          = "Bearer $Token"
    Accept                 = "application/vnd.github+json"
    "X-GitHub-Api-Version" = "2022-11-28"
    "User-Agent"           = "KokaZero-release"
}

$body = @{
    tag_name         = $Tag
    name             = if ($Title) { $Title } else { "KokaZero $Tag" }
    body             = $Notes
    draft            = $false
    prerelease       = (-not $Stable.IsPresent)
    make_latest      = if ($Stable) { "true" } else { "false" }
    generate_release_notes = $false
} | ConvertTo-Json

# PowerShell 5.1 would otherwise send the JSON as ISO-8859-1 and mangle Cyrillic.
$bodyBytes = [System.Text.Encoding]::UTF8.GetBytes($body)

$existing = $null
try {
    $existing = Invoke-RestMethod -Uri "https://api.github.com/repos/$Repo/releases/tags/$Tag" -Headers $headers
} catch {
    $existing = $null
}

if ($existing) {
    Write-Host "Release $Tag already exists, uploading assets to it" -ForegroundColor Yellow
    $release = $existing
} else {
    $release = Invoke-RestMethod -Method Post -Uri "https://api.github.com/repos/$Repo/releases" `
        -Headers $headers -ContentType "application/json; charset=utf-8" -Body $bodyBytes
    Write-Host "Created release $($release.html_url)" -ForegroundColor Green
}

foreach ($file in $Files) {
    if (-not (Test-Path $file)) { throw "Missing file: $file" }
    $name = Split-Path -Leaf $file
    Write-Host "Uploading $name ($([math]::Round((Get-Item $file).Length / 1MB, 1)) MB)" -ForegroundColor Cyan
    $uri = "https://uploads.github.com/repos/$Repo/releases/$($release.id)/assets?name=$name"
    Invoke-RestMethod -Method Post -Uri $uri -Headers $headers `
        -ContentType "application/vnd.android.package-archive" `
        -InFile $file | Out-Null
}

Write-Host "Done: $($release.html_url)" -ForegroundColor Green
