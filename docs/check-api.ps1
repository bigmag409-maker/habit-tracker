param(
    [string]$BaseUrl = 'http://localhost:8080',
    [string]$WslDistro,
    [switch]$Recreate
)

$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot

function Invoke-Compose {
    if ($WslDistro) {
        $env:WSL_UTF8 = '1'
        & wsl.exe -d $WslDistro -- docker compose @args
    } else {
        & docker compose @args
    }
    if ($LASTEXITCODE -ne 0) { throw "Compose failed: $args" }
}

function Invoke-Api {
    param([string]$Method, [string]$Path, [int]$Expected, [string]$Profile, [hashtable]$Body)

    $curl = Get-Command curl.exe -ErrorAction SilentlyContinue
    if (!$curl) { $curl = Get-Command curl }
    $options = @('--silent', '--show-error', '--max-time', '20', '--write-out', '\n%{http_code}', '--request', $Method, "$($BaseUrl.TrimEnd('/'))$Path")
    if ($Profile) { $options += @('--header', "X-Profile-Id: $Profile") }
    $inputFile = $null
    try {
        if ($Body) {
            $inputFile = [IO.Path]::GetTempFileName()
            [IO.File]::WriteAllText($inputFile, ($Body | ConvertTo-Json -Compress))
            $options += @('--header', 'Content-Type: application/json', '--data-binary', "@$inputFile")
        }
        $parts = @(& $curl.Source @options)
        if ($LASTEXITCODE -ne 0 -or $parts.Count -lt 2) { throw "curl failed for $Method $Path" }
        $status = [int]$parts[-1]
        $json = $parts[0..($parts.Count - 2)] -join "`n"
        Write-Host "$Method $Path -> HTTP $status"
        Write-Host $json
        if ($status -ne $Expected) { throw "Expected HTTP $Expected, received $status" }
        $json | ConvertFrom-Json
    } finally {
        if ($inputFile) { [IO.File]::Delete($inputFile) }
    }
}

Push-Location $root
try {
    Invoke-Compose ps
    $null = Invoke-Api GET '/health' 200
    $samples = @(Invoke-Api GET '/habits' 200)
    if ($samples.Count -ne 3 -or $samples[0].name -ne 'Пить воду') { throw 'Legacy demo API changed' }

    $profile = Invoke-Api POST '/api/profiles' 201 -Body @{name = 'Проверка API'}
    $null = Invoke-Api GET "/api/profiles/$($profile.id)" 200
    $null = Invoke-Api POST '/api/habits' 400 -Profile $profile.id -Body @{title = ' '}
    $habit = Invoke-Api POST '/api/habits' 201 -Profile $profile.id -Body @{title = 'Читать 20 минут'; color = 'green'}
    if ($habit.bestStreak -ne 0) { throw 'A new habit must start with an empty streak' }
    $moscow = if ([Environment]::OSVersion.Platform -eq 'Win32NT') { 'Russian Standard Time' } else { 'Europe/Moscow' }
    $today = [TimeZoneInfo]::ConvertTimeBySystemTimeZoneId([DateTimeOffset]::UtcNow, $moscow).ToString('yyyy-MM-dd')
    $date = [datetime]::ParseExact($today, 'yyyy-MM-dd', [Globalization.CultureInfo]::InvariantCulture)
    $week = $date.AddDays(-(([int]$date.DayOfWeek + 6) % 7)).ToString('yyyy-MM-dd')
    $yesterday = $date.AddDays(-1).ToString('yyyy-MM-dd')
    $tomorrow = $date.AddDays(1).ToString('yyyy-MM-dd')
    $checkIn = "/api/habits/$($habit.id)/check-ins/$today"
    $null = Invoke-Api PUT "/api/habits/$($habit.id)/check-ins/$tomorrow" 400 -Profile $profile.id
    $other = Invoke-Api POST '/api/profiles' 201 -Body @{name = 'Второй профиль'}
    $null = Invoke-Api PUT $checkIn 404 -Profile $other.id
    $null = Invoke-Api PUT $checkIn 200 -Profile $profile.id
    $null = Invoke-Api PUT $checkIn 200 -Profile $profile.id
    $list = "/api/habits?week=$week"
    $items = @(Invoke-Api GET $list 200 -Profile $profile.id)
    if ($items.Count -ne 1 -or $items[0].completedDates.Count -ne 1 -or
            $items[0].completedDates[0] -ne $today -or $items[0].bestStreak -ne 1) {
        throw 'Expected exactly one completed date'
    }

    $null = Invoke-Api PUT "/api/habits/$($habit.id)/check-ins/$yesterday" 200 -Profile $profile.id
    $items = @(Invoke-Api GET $list 200 -Profile $profile.id)
    if ($items[0].bestStreak -ne 2) { throw 'Two consecutive dates should form a two-day streak' }
    Write-Host 'OK: two consecutive dates form a two-day streak'
    $null = Invoke-Api DELETE $checkIn 200 -Profile $profile.id
    $items = @(Invoke-Api GET $list 200 -Profile $profile.id)
    if ($today -in $items[0].completedDates -or $items[0].bestStreak -ne 1) {
        throw 'Removing a mark should update the weekly list and streak'
    }
    $null = Invoke-Api PUT $checkIn 200 -Profile $profile.id
    $events = @(Invoke-Compose logs --tail 120 activity | Select-String -SimpleMatch "habit=$($habit.id)")
    foreach ($action in @('created', 'checked', 'unchecked')) {
        if (!($events -match "event action=$action ")) { throw "Missing $action event in Activity" }
    }
    $events | ForEach-Object { Write-Host $_.Line }
    if ($Recreate) {
        Write-Host 'docker compose down (keep named volume)'
        Invoke-Compose down
        Write-Host 'docker compose up -d --wait'
        Invoke-Compose up -d --wait
        Invoke-Compose ps
        $items = @(Invoke-Api GET $list 200 -Profile $profile.id)
        if ($items.Count -ne 1 -or $items[0].id -ne $habit.id -or
                $today -notin $items[0].completedDates -or $items[0].bestStreak -ne 2) {
            throw 'The habit, completed date, or streak disappeared after container recreation'
        }
        Write-Host 'OK: habit, completed date, and streak persisted'
    }
    Write-Host 'OK: API cases passed'
} finally {
    Pop-Location
}
