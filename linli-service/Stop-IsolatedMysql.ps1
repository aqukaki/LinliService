$ErrorActionPreference = 'Stop'
$bin = 'E:\Docker\linli\envs\community\mysql\bin'
$listener = Get-NetTCPConnection -LocalPort 13316 -State Listen -ErrorAction SilentlyContinue
if (!$listener) { return }
if ((Get-Process -Id $listener.OwningProcess).Path -ne "$bin\mysqld.exe") { throw 'Unexpected process at 13316.' }
$old = $env:MYSQL_PWD
try {
    $env:MYSQL_PWD = (Import-Clixml 'E:\Docker\linli\private\root.xml').GetNetworkCredential().Password
    & "$bin\mysqladmin.exe" --no-defaults '--host=127.0.0.1' -P13316 -uroot shutdown
    if ($LASTEXITCODE) { throw 'MySQL shutdown failed' }
} finally { $env:MYSQL_PWD = $old }
