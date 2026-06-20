$ErrorActionPreference = "Stop"

Set-Location -LiteralPath $PSScriptRoot

function Find-MavenCommand {
    $command = Get-Command "mvn" -ErrorAction SilentlyContinue
    if ($command) {
        return $command.Source
    }

    $mavenHome = [Environment]::GetEnvironmentVariable("MAVEN_HOME", "User")
    if (-not $mavenHome) {
        $mavenHome = [Environment]::GetEnvironmentVariable("MAVEN_HOME", "Machine")
    }
    if ($mavenHome) {
        $candidate = Join-Path $mavenHome "bin\mvn.cmd"
        if (Test-Path $candidate) {
            return $candidate
        }
    }

    $candidate = Join-Path $env:LOCALAPPDATA "Programs\Apache\Maven\apache-maven-3.9.16\bin\mvn.cmd"
    if (Test-Path $candidate) {
        return $candidate
    }

    return $null
}

$maven = Find-MavenCommand
if (-not $maven) {
    Write-Host "Khong tim thay Maven. Hay mo PowerShell moi hoac cai Maven truoc." -ForegroundColor Red
    Read-Host "Nhan Enter de dong"
    exit 1
}

& $maven compile exec:java
