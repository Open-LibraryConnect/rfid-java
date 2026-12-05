# ==============================================================================
# Script: install-feig-sdk.ps1
# Description: Installs bundled FEIG SDK Gen3 JARs into the local Maven repository (~/.m2/repository)
#              or publishes them to a remote Maven repository / GitHub Packages.
# ==============================================================================

param(
    [string]$RepositoryUrl = "",
    [string]$RepositoryId = ""
)

$ErrorActionPreference = "Stop"

$scriptDir = Split-Path -Parent $MyInvocation.MyCommand.Path
$projectRoot = Split-Path -Parent $scriptDir
$libDir = Join-Path $projectRoot "lib"

$mvnCmd = Join-Path $projectRoot "mvnw.cmd"
if (-not (Test-Path $mvnCmd)) {
    $mvnCmd = "mvn"
}

Write-Host "==========================================================" -ForegroundColor Cyan
Write-Host " FEIG SDK Gen3 Maven Installer" -ForegroundColor Cyan
Write-Host " Project root: $projectRoot" -ForegroundColor Cyan
Write-Host "==========================================================" -ForegroundColor Cyan

$artifacts = @(
    @{
        File = (Join-Path $libDir "fedm-java-api-7.1.0.jar")
        GroupId = "de.feig"
        ArtifactId = "fedm-java-api"
        Version = "7.1.0"
    },
    @{
        File = (Join-Path $libDir "fedm-funit-java-api-1.1.0.jar")
        GroupId = "de.feig"
        ArtifactId = "fedm-funit-java-api"
        Version = "1.1.0"
    },
    @{
        File = (Join-Path $libDir "fedm-service-java-api-11.2.1.jar")
        GroupId = "de.feig"
        ArtifactId = "fedm-service-java-api"
        Version = "11.2.1"
    }
)

foreach ($art in $artifacts) {
    if (-not (Test-Path $art.File)) {
        Write-Error "FEIG JAR file not found: $($art.File)"
        continue
    }

    if ($RepositoryUrl -ne "" -and $RepositoryId -ne "") {
        Write-Host "Deploying $($art.ArtifactId) ($($art.Version)) to $RepositoryUrl ($RepositoryId)..." -ForegroundColor Yellow
        & $mvnCmd deploy:deploy-file `
            "-Dfile=$($art.File)" `
            "-DgroupId=$($art.GroupId)" `
            "-DartifactId=$($art.ArtifactId)" `
            "-Dversion=$($art.Version)" `
            "-Dpackaging=jar" `
            "-Durl=$RepositoryUrl" `
            "-DrepositoryId=$RepositoryId"
    } else {
        Write-Host "Installing $($art.ArtifactId) ($($art.Version)) to local Maven repo (~/.m2)..." -ForegroundColor Green
        & $mvnCmd install:install-file `
            "-Dfile=$($art.File)" `
            "-DgroupId=$($art.GroupId)" `
            "-DartifactId=$($art.ArtifactId)" `
            "-Dversion=$($art.Version)" `
            "-Dpackaging=jar"
    }

    if ($LASTEXITCODE -ne 0) {
        Write-Error "Failed to install/deploy $($art.ArtifactId)"
    }
}

Write-Host "`nAll FEIG SDK JARs processed successfully." -ForegroundColor Green
