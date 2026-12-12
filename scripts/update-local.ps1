[CmdletBinding()]
param([switch]$FollowLogs, [switch]$EnableDemo, [switch]$VerifyAssistant, [switch]$EnableLiveChat)

$ErrorActionPreference = 'Stop'
if (($VerifyAssistant -or $EnableLiveChat) -and -not $EnableDemo) {
    throw 'Use -EnableDemo to verify the assistant with a temporary demo sign-in.'
}
Set-Location (Split-Path $PSScriptRoot -Parent)

$loginTemplate = Get-Content -LiteralPath 'src/main/resources/templates/app.html' -Raw
if ($loginTemplate -notmatch '/js/app\.js\?v=([0-9][0-9A-Za-z.-]+)"') {
    throw 'Could not read the build version from the app template.'
}
$buildVersion = $Matches[1]
$expectedScript = '/js/app.js?v=' + $buildVersion + '"'

function Invoke-Compose {
    & docker compose @args
    if ($LASTEXITCODE -ne 0) { throw "Docker Compose failed (exit $LASTEXITCODE)." }
}

& docker info --format '{{.ServerVersion}}' | Out-Null
if ($LASTEXITCODE -ne 0) { throw 'Start Docker Desktop and wait for the engine before updating.' }

$envPath = Join-Path (Get-Location) '.env'
if (-not (Test-Path -LiteralPath $envPath)) {
    Copy-Item -LiteralPath '.env.example' -Destination $envPath
    if (-not $EnableDemo) { throw 'Set the three passwords in .env, then rerun this script.' }
}

$lines = [IO.File]::ReadAllLines($envPath)
$missingSecrets = @()
$accountConfig = $lines | Where-Object { $_ -match '^\s*ASSESSMENT_ACCOUNTS_JSON\s*=\s*\S+' }
if (-not $accountConfig -and -not $env:ASSESSMENT_ACCOUNTS_JSON) {
    foreach ($role in 'TEACHER','MARKER','MODERATOR') {
        $name = "${role}_PASSWORD"
        if (-not [Environment]::GetEnvironmentVariable($name) -and
            -not ($lines | Where-Object { $_ -match "^\s*$name\s*=\s*\S+" })) {
            if (-not $EnableDemo) { throw "Set $name in .env before updating." }
            $missingSecrets += $name
        }
    }
}

$saveSettings = $false
if ($EnableDemo) {
    $demoSettings = [ordered]@{
        ASSESSMENT_DEMO_WORKSPACE = 'true'
        ASSESSMENT_LOCAL_DEMO = 'false'
        ASSESSMENT_FORWARD_HEADERS = 'native'
        ASSESSMENT_SECURE_COOKIES = 'false'
    }
    foreach ($name in $demoSettings.Keys) {
        $value = $demoSettings[$name]
        $lines = @($lines | Where-Object { $_ -notmatch "^\s*(?:export\s+)?$name\s*=" }) + "$name=$value"
        [Environment]::SetEnvironmentVariable($name, $value, 'Process')
    }
    $saveSettings = $true
}

if (-not $env:ASSESSMENT_WORKER_TOKEN -and -not ($lines | Where-Object { $_ -match '^\s*ASSESSMENT_WORKER_TOKEN\s*=\s*\S+' })) {
    $missingSecrets += 'ASSESSMENT_WORKER_TOKEN'
}

if ($missingSecrets.Count -gt 0) {
    $rng = [Security.Cryptography.RandomNumberGenerator]::Create()
    try {
        $bytes = New-Object byte[] 32
        foreach ($name in $missingSecrets) {
            $rng.GetBytes($bytes)
            $value = [BitConverter]::ToString($bytes).Replace('-', '').ToLowerInvariant()
            $lines = @($lines | Where-Object { $_ -notmatch "^\s*$name\s*=" }) + "$name=$value"
        }
    } finally { $rng.Dispose() }
    $saveSettings = $true
}

if ($saveSettings) {
    [IO.File]::WriteAllLines($envPath, [string[]]$lines, (New-Object Text.UTF8Encoding($false)))
}

if ($EnableLiveChat) {
    # Compose resolves both the shell environment and .env. Keep its output off the console.
    $resolved = & docker compose config --format json
    if ($LASTEXITCODE -ne 0) { throw 'Could not resolve the Docker Compose settings.' }
    $appEnvironment = ($resolved -join "`n" | ConvertFrom-Json).services.app.environment
    $resolved = $null
    if ([string]::IsNullOrWhiteSpace($appEnvironment.GROQ_API_KEY) -and
        [string]::IsNullOrWhiteSpace($appEnvironment.GROQ_API_FALLBACK_KEY)) {
        throw 'Add your Groq key to the local .env as GROQ_API_KEY or GROQ_API_FALLBACK_KEY, then retry.'
    }
    $appEnvironment = $null
    $lines = @($lines | Where-Object { $_ -notmatch '^\s*(?:export\s+)?ASSESSMENT_AI_ENABLED\s*=' }) + 'ASSESSMENT_AI_ENABLED=true'
    [IO.File]::WriteAllLines($envPath, [string[]]$lines, (New-Object Text.UTF8Encoding($false)))
    $env:ASSESSMENT_AI_ENABLED = 'true'
}

Invoke-Compose build
Invoke-Compose stop app
Invoke-Compose run --rm --no-deps --user root --entrypoint chown app -R 10001:10001 /data/scripts
Invoke-Compose up -d --wait
Invoke-Compose ps

$port = $env:ASSESSMENT_HTTP_PORT
if (-not $port) {
    $portLine = $lines | Where-Object { $_ -match '^\s*ASSESSMENT_HTTP_PORT\s*=' } | Select-Object -Last 1
    if ($portLine -match '=\s*["'']?(\d+)') { $port = $Matches[1] }
    else { $port = '8085' }
}
$url = "http://localhost:$port/login"
$loaded = $false
for ($attempt = 0; $attempt -lt 30; $attempt++) {
    try {
        $page = Invoke-WebRequest -Uri $url -UseBasicParsing -TimeoutSec 3
        if ($page.Content.Contains($expectedScript)) { $loaded = $true; break }
    } catch {
        Start-Sleep -Seconds 2
        continue
    }
    Start-Sleep -Seconds 2
}
if (-not $loaded) { throw "The new build did not respond at $url. Check docker compose logs --tail 80 app worker mongo." }
if ($EnableDemo) {
    if ($page.Content -notmatch 'name="isolated-demo-workspace" content="true"') {
        throw 'Demo sign-in is unavailable. Check for pilot mode, institutional accounts, or configured authenticators.'
    }
    Write-Host "Demo Teacher, Demo Moderator, and Demo Marker are available below Sign In at $url."
}

if ($VerifyAssistant -or $EnableLiveChat) {
    $base = "http://localhost:$port"
    $loginPage = Invoke-WebRequest -Uri $url -UseBasicParsing -SessionVariable assistantSession -TimeoutSec 10
    if ($loginPage.Content -notmatch '<meta name="csrf-token" content="([^"]+)"') {
        throw 'Could not find the sign-in token for the assistant check.'
    }
    $loginToken = [System.Net.WebUtility]::HtmlDecode($Matches[1])
    Invoke-WebRequest -Uri $url -UseBasicParsing -WebSession $assistantSession -TimeoutSec 15 -Method Post `
        -Body @{ demoRole = 'TEACHER'; _csrf = $loginToken } | Out-Null

    $csrf = Invoke-RestMethod -Uri "$base/api/csrf" -WebSession $assistantSession -TimeoutSec 10
    $headers = @{ ($csrf.headerName) = $csrf.token }
    $requestBody = @{ topic = 'guide' }
    $expectedSource = 'Guide'
    if ($EnableLiveChat) {
        $requestBody = @{ topic = 'ask'; question = 'How do I publish a rubric?' }
        $expectedSource = 'AI guide'
    }
    $reply = Invoke-RestMethod -Uri "$base/api/assistant" -WebSession $assistantSession -TimeoutSec 90 `
        -Method Post -ContentType 'application/json' -Headers $headers -Body ($requestBody | ConvertTo-Json -Compress)
    if ($reply.source -ne $expectedSource -or [string]::IsNullOrWhiteSpace($reply.answer)) {
        throw "The assistant did not return the expected '$expectedSource' reply. Check Docker app logs and Groq settings."
    }
    Write-Host "Assessment Assistant verified ($expectedSource)."
}
Write-Host "Open $url and check for Build $buildVersion."
if ($FollowLogs) { Invoke-Compose logs --tail 80 -f app worker }
