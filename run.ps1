$ErrorActionPreference = "Stop"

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

$javac = Find-JdkCommand "javac"
$java = Find-JdkCommand "java"
if (-not $javac -or -not $java) {
    Write-Host "Khong tim thay javac. Hay cai JDK 17 tro len truoc khi chay demo." -ForegroundColor Red
    exit 1
}

$maven = Find-MavenCommand
if ($maven) {
    & $maven compile exec:java
    exit $LASTEXITCODE
}

$drivers = Get-ChildItem -Path "lib" -Filter "*.jar"
if (-not $drivers) {
    Write-Host "Khong tim thay JDBC driver trong thu muc lib." -ForegroundColor Red
    exit 1
}
$driverClasspath = ($drivers | ForEach-Object { "lib\$($_.Name)" }) -join ";"

New-Item -ItemType Directory -Force -Path "out" | Out-Null
& $javac -encoding UTF-8 -cp $driverClasspath -d out (Get-ChildItem -Path "src/main/java/com/example/expense" -Filter "*.java" | ForEach-Object { $_.FullName })
& $java -cp "out;$driverClasspath" com.example.expense.ExpenseDesktopApplication
