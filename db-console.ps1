$ErrorActionPreference = "Stop"

Set-Location -LiteralPath $PSScriptRoot

$sqlite = Get-Command sqlite3 -ErrorAction SilentlyContinue

if (-not $sqlite) {
    $sqlitePath = Join-Path $env:LOCALAPPDATA "Microsoft\WinGet\Packages\SQLite.SQLite_Microsoft.Winget.Source_8wekyb3d8bbwe\sqlite3.exe"
    if (Test-Path $sqlitePath) {
        $sqlite = [pscustomobject]@{ Source = $sqlitePath }
    }
}

if (-not $sqlite) {
    Write-Host "Khong tim thay sqlite3. Hay mo terminal moi hoac cai SQLite truoc." -ForegroundColor Red
    exit 1
}

New-Item -ItemType Directory -Force -Path "db" | Out-Null
& $sqlite.Source "db\expense.db"
