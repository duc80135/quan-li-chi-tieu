$ErrorActionPreference = "Stop"

$appUrl = "http://localhost:8080"
$mainClass = "com.example.expense.ExpenseManagerApplication"
$sourceFile = "src/main/java/com/example/expense/ExpenseManagerApplication.java"

Set-Location -LiteralPath $PSScriptRoot

function Find-JdkCommand($commandName) {
    $command = Get-Command $commandName -ErrorAction SilentlyContinue
    if ($command) {
        return $command.Source
    }

    $javaHome = [Environment]::GetEnvironmentVariable("JAVA_HOME", "User")
    if (-not $javaHome) {
        $javaHome = [Environment]::GetEnvironmentVariable("JAVA_HOME", "Machine")
    }
    if ($javaHome) {
        $candidate = Join-Path $javaHome "bin\$commandName.exe"
        if (Test-Path $candidate) {
            return $candidate
        }
    }

    $roots = @(
        "C:\Program Files\Eclipse Adoptium",
        "C:\Program Files\Java",
        "C:\Program Files\Microsoft",
        "C:\Program Files\BellSoft"
    )
    foreach ($root in $roots) {
        if (Test-Path $root) {
            $candidate = Get-ChildItem -Path $root -Recurse -Filter "$commandName.exe" -ErrorAction SilentlyContinue |
                Select-Object -First 1
            if ($candidate) {
                return $candidate.FullName
            }
        }
    }

    return $null
}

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

function Test-AppRunning {
    try {
        $response = Invoke-WebRequest -Uri $appUrl -UseBasicParsing -TimeoutSec 2
        return $response.StatusCode -ge 200
    } catch {
        return $false
    }
}

function Open-AppUrl {
    $browserInfo = [System.Diagnostics.ProcessStartInfo]::new()
    $browserInfo.FileName = $appUrl
    $browserInfo.UseShellExecute = $true
    [System.Diagnostics.Process]::Start($browserInfo) | Out-Null
}

if (Test-AppRunning) {
    Open-AppUrl
    exit 0
}

$javac = Find-JdkCommand "javac"
$java = Find-JdkCommand "java"

if (-not $javac -or -not $java) {
    Write-Host "Khong tim thay Java/JDK. Hay cai JDK 17 tro len truoc khi chay ung dung." -ForegroundColor Red
    Read-Host "Nhan Enter de dong"
    exit 1
}

$maven = Find-MavenCommand
if ($maven) {
    $serverInfo = [System.Diagnostics.ProcessStartInfo]::new()
    $serverInfo.FileName = "cmd.exe"
    $serverInfo.WorkingDirectory = $PSScriptRoot
    $serverInfo.Arguments = "/c ""$maven"" compile exec:java"
    $serverInfo.UseShellExecute = $false
    $serverInfo.CreateNoWindow = $true
    [System.Diagnostics.Process]::Start($serverInfo) | Out-Null

    for ($i = 0; $i -lt 30; $i++) {
        Start-Sleep -Seconds 1
        if (Test-AppRunning) {
            Open-AppUrl
            exit 0
        }
    }

    Write-Host "Server dang khoi dong. Mo trinh duyet tai $appUrl" -ForegroundColor Yellow
    exit 0
}

$drivers = Get-ChildItem -Path "lib" -Filter "*.jar"
if (-not $drivers) {
    Write-Host "Khong tim thay JDBC driver trong thu muc lib." -ForegroundColor Red
    Read-Host "Nhan Enter de dong"
    exit 1
}
$driverClasspath = ($drivers | ForEach-Object { "lib\$($_.Name)" }) -join ";"

New-Item -ItemType Directory -Force -Path "out" | Out-Null
& $javac -encoding UTF-8 -d out $sourceFile

$serverInfo = [System.Diagnostics.ProcessStartInfo]::new()
$serverInfo.FileName = $java
$serverInfo.WorkingDirectory = $PSScriptRoot
$serverInfo.Arguments = "-cp ""out;$driverClasspath"" $mainClass"
$serverInfo.UseShellExecute = $false
$serverInfo.CreateNoWindow = $true
[System.Diagnostics.Process]::Start($serverInfo) | Out-Null

for ($i = 0; $i -lt 10; $i++) {
    Start-Sleep -Seconds 1
    if (Test-AppRunning) {
        Open-AppUrl
        exit 0
    }
}

Write-Host "Server dang khoi dong. Mo trinh duyet tai $appUrl" -ForegroundColor Yellow
