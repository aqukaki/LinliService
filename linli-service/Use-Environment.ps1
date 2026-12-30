# Process-local runtime selection. No registry or user PATH changes.
$prefix = 'E:\Docker\linli\envs\community'
if (Test-Path -LiteralPath "$prefix\conda-meta\history") {
    $env:MAMBA_ROOT_PREFIX = 'E:\Docker\linli'
    $env:CONDA_PREFIX = $prefix
    $env:JAVA_HOME = "$prefix\jdk"
    $env:PATH = "$prefix\jdk\bin;$prefix\node;$prefix\maven\bin;$prefix\mysql\bin;$env:PATH"
    $env:MAVEN_OPTS = "-Dmaven.repo.local=$prefix\repo"
    $env:npm_config_cache = "$prefix\npm-cache"
    $env:TEMP = "$prefix\tmp"
    $env:TMP = $env:TEMP
    New-Item -ItemType Directory -Force $env:TEMP | Out-Null
}
