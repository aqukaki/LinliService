[CmdletBinding()]
param([switch]$Rebuild, [string]$MavenSettings, [switch]$OpenBrowser)
$ErrorActionPreference = 'Stop'
$root = $PSScriptRoot
$state = Join-Path $root '.local'
$site = 'http://127.0.0.1:5173'

function Test-LinliDemoReady {
    try {
        $records = Get-Content -LiteralPath "$state\demo.json" -Raw -Encoding UTF8 | ConvertFrom-Json
        if ($records.Count -ne 2) { return $false }
        foreach ($record in $records) {
            $proc = Get-Process -Id $record.Id -ErrorAction Stop
            if ($proc.ProcessName -ne $record.Name -or
                $proc.StartTime.ToFileTimeUtc().ToString() -ne $record.Started) { return $false }
        }
        $page = Invoke-WebRequest -Uri "$site/login" -UseBasicParsing -TimeoutSec 4
        $api = Invoke-WebRequest -Uri "$site/api/v1/public/houses" -UseBasicParsing -TimeoutSec 4
        return ($page.Content -like '*/src/main.js*' -and $api.StatusCode -eq 200 -and
            $api.Headers['Content-Type'] -match 'application/json')
    } catch { return $false }
}

if ($OpenBrowser -and !$Rebuild -and (Test-LinliDemoReady)) {
    Start-Process -FilePath "$site/login"
    return
}
$backend = Join-Path $root 'backend'
$frontend = Join-Path $root 'frontend'
$archive = Join-Path $backend 'target\linli-service-1.0.0.jar'
$javaPath = (Get-Command java.exe).Source
$nodePath = (Get-Command node.exe).Source

# Windows javapath can launch a child JVM. Track the JVM itself for Stop-Demo.
function Get-LinliJavaHome {
    $ErrorActionPreference = 'Continue'
    $settings = & $javaPath -XshowSettings:properties -version 2>&1 | Out-String
    if ($settings -match '(?m)java.home = (.+)$') {
        return $Matches[1].Trim()
    }
    throw 'Unable to locate Java. Check java -version.'
}
$jdk = Get-LinliJavaHome
$javaPath = Join-Path $jdk 'bin\java.exe'

function Wait-LinliService([System.Diagnostics.Process]$Process, [string]$Url) {
    for ($i=0; $i -lt 60; $i++) {
        if ($Process.HasExited) { break }
        try {
            $response = Invoke-WebRequest -Uri $Url -UseBasicParsing -TimeoutSec 2
            if ($response.StatusCode -eq 200) { return }
        } catch { Start-Sleep -Milliseconds 500 }
    }
    throw "Startup failed at $Url. See $state for logs."
}
New-Item -ItemType Directory -Force -Path $state | Out-Null
foreach ($port in 8080,5173) {
    if (Get-NetTCPConnection -State Listen -LocalPort $port -ErrorAction SilentlyContinue) {
        throw "Port $port is in use. If a demo is already running, use Stop-Demo.ps1 first."
    }
}
$stale = !(Test-Path -LiteralPath $archive)
if (!$stale) {
    $date = (Get-Item -LiteralPath $archive).LastWriteTime
    $stale = (Get-Item "$backend\pom.xml").LastWriteTime -gt $date -or
        [bool](Get-ChildItem "$backend\src\main" -File -Recurse | Where-Object LastWriteTime -gt $date)
}
if ($Rebuild -or $stale) {
    Push-Location $backend
    try {
        $env:JAVA_HOME = $jdk
        if ($MavenSettings) {
            & .\mvnw.cmd -s $MavenSettings -B -ntp package
        } else {
            & .\mvnw.cmd -B -ntp package
        }
        if ($LASTEXITCODE -ne 0) { throw 'Java build failed' }
    } finally { Pop-Location }
}
if ($Rebuild -or !(Test-Path "$frontend\node_modules\vite\bin\vite.js")) {
    Push-Location $frontend
    try {
        & npm.cmd ci --cache "$env:LOCALAPPDATA\npm-cache" --no-audit --no-fund
        if ($LASTEXITCODE -ne 0) { throw 'NPM install failed' }
    } finally { Pop-Location }
}
$api = $null
$web = $null
$started = @()
try {
    $api = Start-Process -FilePath $javaPath -WorkingDirectory $backend -WindowStyle Hidden -PassThru -RedirectStandardOutput "$state\server.log" -RedirectStandardError "$state\server-error.log" -ArgumentList @(
        '-jar','target/linli-service-1.0.0.jar','--server.address=127.0.0.1','--server.port=8080',
        '--spring.datasource.url=jdbc:h2:file:./data/demo;MODE=MySQL;DATABASE_TO_LOWER=TRUE',
        '--spring.datasource.username=sa','--spring.datasource.password=','--linli.demo=true','--DEMO_SAMPLES=true'
    )
    $started += $api
    Wait-LinliService $api 'http://127.0.0.1:8080/api/v1/public/houses'
    $env:API_TARGET = 'http://127.0.0.1:8080'
    $web = Start-Process -FilePath $nodePath -WorkingDirectory $frontend -WindowStyle Hidden -PassThru -RedirectStandardOutput "$state\web.log" -RedirectStandardError "$state\web-error.log" -ArgumentList 'node_modules/vite/bin/vite.js --host 127.0.0.1 --port 5173 --strictPort'
    $started += $web
    Wait-LinliService $web 'http://127.0.0.1:5173/api/v1/public/houses'
    Wait-LinliService $web "$site/login"
    $started | ForEach-Object {
        [pscustomobject]@{ Id=$_.Id; Started=$_.StartTime.ToFileTimeUtc().ToString(); Name=$_.ProcessName }
    } | ConvertTo-Json | Set-Content -LiteralPath "$state\demo.json" -Encoding UTF8
    Write-Output 'Linli demo ready: http://127.0.0.1:5173'
} catch {
    foreach ($proc in $started) { if (!$proc.HasExited) { Stop-Process -InputObject $proc } }
    throw
}
if ($OpenBrowser) { Start-Process -FilePath "$site/login" }
