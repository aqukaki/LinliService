$ErrorActionPreference = 'Stop'
. "$PSScriptRoot\Use-Environment.ps1"
$dir = 'E:\Docker\linli'
$bin = "$dir\envs\community\mysql"
$data = "$dir\mysql-data"
$port = 13316
if (!(Test-Path "$bin\bin\mysqld.exe")) { throw 'Missing isolated MySQL runtime.' }
if (Get-NetTCPConnection -LocalPort $port -State Listen -ErrorAction SilentlyContinue) { throw 'Port 13316 already in use.' }
$secrets = "$dir\private"
New-Item -ItemType Directory -Path $secrets -Force | Out-Null
& icacls.exe $secrets /inheritance:r /grant:r "$([Security.Principal.WindowsIdentity]::GetCurrent().Name):(OI)(CI)F" | Out-Null
if ($LASTEXITCODE) { throw 'Cannot protect local credentials.' }
$init = "$secrets\init.sql"
$cred = "$secrets\root.xml"
$firstRun = !(Test-Path $data)
if ($firstRun) {
    $key = [guid]::NewGuid().ToString('N') + [guid]::NewGuid().ToString('N')
    [pscredential]::new('root',(ConvertTo-SecureString $key -AsPlainText -Force)) | Export-Clixml $cred
    $first = Start-Process -WindowStyle Hidden -FilePath "$bin\bin\mysqld.exe" -PassThru -Wait -ArgumentList @('--no-defaults',"--basedir=$bin","--datadir=$data",'--initialize-insecure',"--log-error=$dir\init.log")
    if ($first.ExitCode) { throw 'MySQL initialization failed. See init.log.' }
}
if (!(Test-Path $cred)) { throw 'Missing environment credentials.' }
try {
    $options = @(
        '--no-defaults',"--basedir=$bin","--datadir=$data",'--bind-address=127.0.0.1',"--port=$port",
        '--mysqlx=OFF','--local-infile=OFF','--secure-file-priv=NULL','--default-time-zone=+08:00',
        "--log-error=$dir\mysql.log"
    )
    if ($firstRun) {
        "ALTER USER 'root'@'localhost' IDENTIFIED BY '$key';" | Set-Content -Encoding ASCII $init
        $options += "--init-file=$init"
    }
    $proc = Start-Process -FilePath "$bin\bin\mysqld.exe" -WindowStyle Hidden -PassThru -ArgumentList $options
    for ($i=0;$i -lt 60;$i++) {
        if ($proc.HasExited) { throw 'MySQL failed. See mysql.log.' }
        $listener = Get-NetTCPConnection -LocalPort $port -State Listen -ErrorAction SilentlyContinue
        if ($listener -and (Get-Process -Id $listener.OwningProcess).Path -eq "$bin\bin\mysqld.exe") {
            Write-Output 'Private MySQL ready at 127.0.0.1:13316'
            return
        }
        Start-Sleep -Milliseconds 500
    }
    throw 'MySQL startup timeout'
} finally { if ($firstRun) { Remove-Item -LiteralPath $init -ErrorAction SilentlyContinue } }
