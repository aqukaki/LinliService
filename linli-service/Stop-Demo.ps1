$ErrorActionPreference = 'Stop'
$file = Join-Path $PSScriptRoot '.local\demo.json'
if (!(Test-Path -LiteralPath $file)) { Write-Output 'No demo process record.'; return }
$records = Get-Content -LiteralPath $file -Encoding UTF8 -Raw | ConvertFrom-Json
foreach ($record in $records) {
    $proc = Get-Process -Id $record.Id -ErrorAction SilentlyContinue
    if ($proc -and ($proc.ProcessName -in @('java','node')) -and ($proc.ProcessName -eq $record.Name) -and ($proc.StartTime.ToFileTimeUtc().ToString() -eq $record.Started)) {
        Stop-Process -InputObject $proc
        $proc.WaitForExit(5000) | Out-Null
    }
}
Write-Output 'Linli demo stopped. Data retained.'
