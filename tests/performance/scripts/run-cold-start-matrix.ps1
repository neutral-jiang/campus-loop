# 重新验证 200 并发冷启动时 Tomcat accept-count 的影响（Issue #53）。
# 每次运行启动一个全新的后端 JVM，健康检查通过后立即用 200 线程/rampUp=1 登录；
# 不使用已预热进程的多次重试结果代替冷启动结果。
param(
    [string]$RepoRoot = (Resolve-Path (Join-Path $PSScriptRoot '..\..\..')).Path,
    [string]$JdkHome = $env:JAVA_HOME,
    [string]$JmeterHome = $env:JMETER_HOME,
    [string]$DbUrl = $env:CAMPUS_LOOP_DB_URL,
    [int]$ServerPort = 18080,
    [string]$AcceptCounts = '100,300',
    [int]$Runs = 3,
    [int]$Threads = 200,
    [string]$Jar = '',
    [string]$OutRoot = ''
)

$ErrorActionPreference = 'Stop'

if ([string]::IsNullOrWhiteSpace($JdkHome)) { throw '请先设置 JAVA_HOME 指向 JDK 21' }
if ([string]::IsNullOrWhiteSpace($JmeterHome)) { throw '请先设置 JMETER_HOME 指向 apache-jmeter-5.6.3' }
if ([string]::IsNullOrWhiteSpace($DbUrl)) {
    $DbUrl = 'jdbc:mysql://127.0.0.1:3308/campus_loop?useUnicode=true&characterEncoding=UTF-8&serverTimezone=Asia/Shanghai&allowPublicKeyRetrieval=true&useSSL=false'
}
if ([string]::IsNullOrWhiteSpace($Jar)) {
    $Jar = Join-Path $RepoRoot 'backend\target\campus-loop-backend-0.1.0-SNAPSHOT.jar'
}
if (-not (Test-Path -LiteralPath $Jar)) { throw "后端 jar 不存在：$Jar（先执行 mvn verify/package）" }
if ([string]::IsNullOrWhiteSpace($OutRoot)) {
    $OutRoot = Join-Path $RepoRoot 'tests\performance\results\qa-02-followup-20261230\cold-start'
}

$jmeter = Join-Path $JmeterHome 'bin\jmeter.bat'
$java = Join-Path $JdkHome 'bin\java.exe'
$loginJmx = Join-Path $RepoRoot 'tests\performance\login-baseline.jmx'
foreach ($path in @($jmeter, $java, $loginJmx)) {
    if (-not (Test-Path -LiteralPath $path)) { throw "文件不存在：$path" }
}

$env:JAVA_HOME = $JdkHome
$env:CAMPUS_LOOP_DB_URL = $DbUrl
$env:CAMPUS_LOOP_SERVER_PORT = [string]$ServerPort

function Test-Health {
    try {
        $response = Invoke-WebRequest -UseBasicParsing -Uri "http://localhost:$ServerPort/api/v1/health" -TimeoutSec 2
        return $response.StatusCode -eq 200
    } catch {
        return $false
    }
}

function Wait-Health([int]$TimeoutSeconds = 60) {
    $deadline = (Get-Date).AddSeconds($TimeoutSeconds)
    while ((Get-Date) -lt $deadline) {
        if (Test-Health) { return $true }
        Start-Sleep -Milliseconds 500
    }
    return $false
}

function Wait-PortFree([int]$TimeoutSeconds = 30) {
    $deadline = (Get-Date).AddSeconds($TimeoutSeconds)
    while ((Get-Date) -lt $deadline) {
        if (-not (Test-Health)) { return $true }
        Start-Sleep -Milliseconds 500
    }
    return $false
}

if (Test-Health) { throw "端口 $ServerPort 已有服务在运行，请先停止现有后端，避免复用已预热 JVM" }

$acceptList = $AcceptCounts -split ',' | ForEach-Object { [int]$_.Trim() } | Where-Object { $_ -gt 0 }
New-Item -ItemType Directory -Force -Path $OutRoot | Out-Null
$summaryRows = @()

function Get-ReportPath([string]$Path) {
    $full = (Resolve-Path -LiteralPath $Path).Path
    $prefix = $RepoRoot.TrimEnd('\') + '\'
    if ($full.StartsWith($prefix, [System.StringComparison]::OrdinalIgnoreCase)) {
        return $full.Substring($prefix.Length).Replace('\', '/')
    }
    return $full
}

foreach ($accept in $acceptList) {
    for ($run = 1; $run -le $Runs; $run++) {
        $runDir = Join-Path $OutRoot "accept-$accept\run-$run"
        New-Item -ItemType Directory -Force -Path $runDir | Out-Null
        $jtl = Join-Path $runDir "login-$Threads.jtl"
        $jmeterLog = Join-Path $runDir 'jmeter.log'
        $jmeterOut = Join-Path $runDir 'jmeter.out.txt'
        $backendOut = Join-Path $runDir 'backend.out.txt'
        $backendErr = Join-Path $runDir 'backend.err.txt'

        Write-Output "[cold-start] accept-count=$accept run=$run -> $runDir"
        $proc = Start-Process -FilePath $java `
            -ArgumentList @('-jar', $Jar, "--server.tomcat.accept-count=$accept", '--server.tomcat.max-connections=8192', '--server.tomcat.threads.max=200') `
            -PassThru -NoNewWindow `
            -RedirectStandardOutput $backendOut -RedirectStandardError $backendErr

        try {
            if (-not (Wait-Health)) {
                throw "后端未在超时内就绪（accept-count=$accept, run=$run）；请查看 $backendOut"
            }

            $jmeterArgs = @(
                '-n', '-Jhost=localhost', "-Jport=$ServerPort", "-Jthreads=$Threads", '-JrampUp=1', '-Jloops=1',
                '-t', $loginJmx, '-l', $jtl, '-j', $jmeterLog
            )
            $oldErrorAction = $ErrorActionPreference
            $ErrorActionPreference = 'Continue'
            try {
                & $jmeter @jmeterArgs *> $jmeterOut
                $jmeterExit = $LASTEXITCODE
            } finally {
                $ErrorActionPreference = $oldErrorAction
            }
            Write-Output "[cold-start] accept-count=$accept run=$run jmeter exit=$jmeterExit"
            $summaryRows += [pscustomobject]@{
                acceptCount = $accept
                run = $run
                jmeterExit = $jmeterExit
                jtl = Get-ReportPath $jtl
                backendOut = Get-ReportPath $backendOut
            }
        }
        finally {
            if ($proc -and -not $proc.HasExited) {
                Stop-Process -Id $proc.Id -Force -ErrorAction SilentlyContinue
                Wait-Process -Id $proc.Id -Timeout 15 -ErrorAction SilentlyContinue
            }
            if (-not (Wait-PortFree)) {
                Write-Warning "端口 $ServerPort 在后端停止后仍可访问，下一次冷启动可能受影响"
            }
        }
    }
}

$manifest = Join-Path $OutRoot 'cold-start-manifest.json'
@($summaryRows) | ConvertTo-Json -Depth 4 | Set-Content -LiteralPath $manifest -Encoding UTF8
Write-Output "完成：$OutRoot"
Write-Output "下一步：node tests/performance/scripts/summarize-qa02-followup.mjs"
