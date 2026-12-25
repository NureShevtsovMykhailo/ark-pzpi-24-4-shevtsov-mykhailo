# MoodTrace: демонстрація лабораторної роботи № 3 (бізнес-логіка та адміністрування).
#   powershell -ExecutionPolicy Bypass -File .\scripts\lab3-demo.ps1
# Застосунок і база даних мають бути запущені. Один крок = один екран = один рисунок звіту.
param([string]$BaseUrl = "http://localhost:8080")
$ErrorActionPreference = "Stop"
[Console]::OutputEncoding = [System.Text.Encoding]::UTF8
Add-Type -AssemblyName System.Net.Http
$password = "password123"
$totalSteps = 18
$script:stepNumber = 0

# Надсилає запит, друкує метод, адресу та код відповіді і повертає тіло відповіді
function Api($method, $path, $body = $null, $token = "", $language = "uk-UA") {
    $request = @{ Uri = "$BaseUrl$path"; Method = $method; UseBasicParsing = $true
        Headers = @{ "Accept-Language" = $language } }
    if ($token) { $request.Headers["Authorization"] = "Bearer $token" }
    if ($null -ne $body) {
        $json = $body | ConvertTo-Json -Depth 5
        $request.Body = [System.Text.Encoding]::UTF8.GetBytes($json)
        $request.ContentType = "application/json; charset=utf-8"
    }
    $response = Invoke-WebRequest @request
    Write-Host "$method $path -> $([int]$response.StatusCode)" -ForegroundColor Yellow
    $text = [System.Text.Encoding]::UTF8.GetString($response.RawContentStream.ToArray())
    if ($text) { return ($text | ConvertFrom-Json) }
}

# Запит, який сервер має відхилити
function ExpectError($title, $method, $path, $body = $null, $token = "") {
    Write-Host "`n--- $title ---"
    try {
        Api $method $path $body $token | Out-Null
        Write-Host "НЕОЧІКУВАНИЙ УСПІХ" -ForegroundColor Red
    }
    catch {
        if (-not $_.Exception.Response) { throw }
        $status = [int]$_.Exception.Response.StatusCode
        Write-Host "$method $path -> $status (відмова, так і має бути)" -ForegroundColor Green
    }
}

function Step($title) {
    if ($script:stepNumber -gt 0) { Read-Host "`nНатисніть Enter" | Out-Null }
    $script:stepNumber++
    Clear-Host
    $figure = $script:stepNumber + 3
    Write-Host "=== Крок $($script:stepNumber) з $totalSteps. $title (рисунок $figure) ===`n" -ForegroundColor Cyan
}

function ShowUsers($page) {
    Write-Host "Знайдено користувачів: $($page.total)"
    foreach ($item in $page.items) {
        Write-Host "  $($item.email) | роль $($item.role) | заблокований: $($item.blocked)"
    }
}

function ShowSettings($document) {
    foreach ($property in $document.settings.PSObject.Properties) {
        Write-Host ("  {0,-28} {1}" -f $property.Name, $property.Value)
    }
}

# ---------------------------------------------------------------- користувач
Step "Реєстрація, згода та щоденник за 20 днів"
$run = Get-Date -Format "HHmmss"
$email = "demo_$run@example.com"
$user = Api POST "/api/auth/register" @{ email = $email; password = $password }
Api PUT "/api/consents" @{ type = "DIARY"; granted = $true } $user.token | Out-Null
# Настрій поступово росте, "sport" у парні дні, один незвичний день
for ($i = 19; $i -ge 0; $i--) {
    $day = 19 - $i
    $score = 6 + [math]::Floor($day / 7)
    $tag = "study"
    if ($day % 2 -eq 0) { $tag = "sport"; $score += 1 }
    if ($day -eq 10) { $score = 1 }
    $entry = @{ score = $score; note = "день $day"; tags = @($tag)
        entryDate = (Get-Date).AddDays(-$i).ToString("yyyy-MM-dd") }
    Invoke-WebRequest -UseBasicParsing -Method POST -Uri "$BaseUrl/api/diary/entries" `
        -Headers @{ Authorization = "Bearer $($user.token)" } -ContentType "application/json; charset=utf-8" `
        -Body ([System.Text.Encoding]::UTF8.GetBytes(($entry | ConvertTo-Json))) | Out-Null
}
Write-Host "Користувач $email, додано 20 записів щоденника"

Step "Тренд настрою (Тейл-Сен, Манн-Кендалл)"
$trend = Api GET "/api/analytics/trend" $null $user.token
Write-Host "Напрям: $($trend.direction)"
Write-Host "Зміна за тиждень: $($trend.slopePerWeek)"
Write-Host "p-значення: $($trend.pValue)"
Write-Host "Днів з оцінкою: $($trend.days), днів поспіль: $($trend.currentStreak)"
Write-Host "Примітка: $($trend.note)"

Step "Тижневі підсумки"
$weekly = Api GET "/api/analytics/weekly" $null $user.token
foreach ($week in $weekly.weeks) {
    Write-Host "  тиждень з $($week.weekStart): днів $($week.scoredDays), середня оцінка $($week.meanSelfScore)"
}

Step "Вплив тегів (дельта Кліффа)"
$tags = Api GET "/api/analytics/tags" $null $user.token
foreach ($item in $tags.tags) {
    Write-Host "  $($item.tag): з тегом $($item.meanWith), без тегу $($item.meanWithout)"
    Write-Host "      дельта $($item.cliffsDelta), ефект $($item.effect)"
}

Step "Незвичні дні (медіана та MAD)"
$unusual = Api GET "/api/analytics/anomalies" $null $user.token
Write-Host "Поріг: $($unusual.threshold)"
foreach ($item in $unusual.days) {
    Write-Host "  $($item.day): оцінка $($item.selfScore), z = $($item.zScore)"
}

Step "Локалізація: та сама відповідь двома мовами"
$ukrainian = Api GET "/api/analytics/trend" $null $user.token "uk-UA"
Write-Host "  $($ukrainian.note)`n"
$english = Api GET "/api/analytics/trend" $null $user.token "en-GB"
Write-Host "  $($english.note)"

Step "Права доступу: користувач не є адміністратором"
ExpectError "Без токена" GET "/api/analytics/trend"
ExpectError "Користувач викликає функцію адміністратора" GET "/api/admin/users" $null $user.token

# ---------------------------------------------------------------- адміністратор
Step "Вхід адміністратора, користувачі та статистика"
$credentials = @{ email = "admin@moodtrace.local"; password = $password }
try { $admin = Api POST "/api/auth/register" $credentials }
catch { $admin = Api POST "/api/auth/login" $credentials }
$adminToken = $admin.token
ShowUsers (Api GET "/api/admin/users?query=demo_$run" $null $adminToken)
$stats = Api GET "/api/admin/stats" $null $adminToken
Write-Host "Усього користувачів: $($stats.users), записів щоденника: $($stats.tables.diary_entries)"

Step "Блокування та розблокування"
Api PUT "/api/admin/users/$($user.userId)/status" @{ blocked = $true } $adminToken | Out-Null
ExpectError "Заблокований користувач зі старим токеном" GET "/api/analytics/trend" $null $user.token
Write-Host ""
$unblocked = Api PUT "/api/admin/users/$($user.userId)/status" @{ blocked = $false } $adminToken
Write-Host "Заблокований: $($unblocked.blocked)"

Step "Зміна ролі та захист власного запису"
$changed = Api PUT "/api/admin/users/$($user.userId)/role" @{ role = "RESEARCHER" } $adminToken
Write-Host "Нова роль користувача: $($changed.role)"
ExpectError "Адміністратор блокує сам себе" PUT "/api/admin/users/$($admin.userId)/status" @{ blocked = $true } $adminToken

Step "Налаштування бізнес-логіки: перегляд і зміна"
$exported = Api GET "/api/admin/settings" $null $adminToken
ShowSettings $exported
Write-Host ""
$updated = Api PUT "/api/admin/settings" @{ TAG_MIN_GROUP = 8 } $adminToken
Write-Host "TAG_MIN_GROUP після зміни: $($updated.settings.TAG_MIN_GROUP)"

Step "Перевірка значень та імпорт налаштувань"
ExpectError "Недопустиме значення CORRELATION_MIN_DAYS = 2" PUT "/api/admin/settings" @{ CORRELATION_MIN_DAYS = 2 } $adminToken
Write-Host ""
$imported = Api POST "/api/admin/settings/import" $exported $adminToken
Write-Host "TAG_MIN_GROUP після імпорту: $($imported.settings.TAG_MIN_GROUP)"

Step "Резервна копія: створення та завантаження"
$backup = Api POST "/api/admin/backups" $null $adminToken
Write-Host "Файл: $($backup.name), розмір: $($backup.size) байт"
$backupFile = Join-Path (Get-Location).Path $backup.name
Invoke-WebRequest -UseBasicParsing -Uri "$BaseUrl/api/admin/backups/$($backup.name)/download" `
    -Headers @{ Authorization = "Bearer $adminToken" } -OutFile $backupFile
$bytes = [System.IO.File]::ReadAllBytes($backupFile)
Write-Host "Завантажено. Перші 4 байти: $([System.Text.Encoding]::ASCII.GetString($bytes, 0, 4)) (далі лише зашифровані дані)"

Step "Перенесення копії: видалення на сервері та імпорт з файла"
Api DELETE "/api/admin/backups/$($backup.name)" $null $adminToken | Out-Null
$client = New-Object System.Net.Http.HttpClient
$client.DefaultRequestHeaders.Add("Authorization", "Bearer $adminToken")
$form = New-Object System.Net.Http.MultipartFormDataContent
$content = New-Object System.Net.Http.ByteArrayContent -ArgumentList (,$bytes)
$form.Add($content, "file", $backup.name)
$upload = $client.PostAsync("$BaseUrl/api/admin/backups/import", $form).Result
Write-Host "POST /api/admin/backups/import -> $([int]$upload.StatusCode)" -ForegroundColor Yellow
if (-not $upload.IsSuccessStatusCode) { throw "Імпорт копії не вдався" }
$copies = Api GET "/api/admin/backups" $null $adminToken
foreach ($copy in $copies) { Write-Host "  $($copy.name), $($copy.size) байт" }

Step "Відновлення: видалений користувач не повертається"
Api DELETE "/api/admin/users/$($user.userId)" $null $adminToken | Out-Null
$restored = Api POST "/api/admin/backups/$($backup.name)/restore" $null $adminToken
Write-Host "Відповідь: $($restored | ConvertTo-Json -Compress)"
Write-Host ""
ShowUsers (Api GET "/api/admin/users?query=demo_$run" $null $adminToken)

Step "Обслуговування: очищення та перерахунок агрегатів"
$cleanup = Api POST "/api/admin/maintenance/cleanup" $null $adminToken
Write-Host "Видалено старих сенсорних пакетів: $($cleanup.rawPacketsDeleted)`n"
Api POST "/api/admin/maintenance/reaggregate" $null $adminToken | Out-Null
Write-Host "Добові агрегати перераховано"

Step "Сертифікати: перегляд і перевірка"
$stored = @(Api GET "/api/admin/certificates" $null $adminToken)
Write-Host "Сертифікатів у сховищі сервера: $(@($stored | Where-Object { $_ }).Count) (сервер запущено без HTTPS)`n"
# Тимчасовий самопідписаний сертифікат на 10 днів, щоб показати перевірку строку дії
$rsa = [System.Security.Cryptography.RSA]::Create(2048)
$certificateRequest = New-Object System.Security.Cryptography.X509Certificates.CertificateRequest -ArgumentList `
    "CN=demo.moodtrace.local", $rsa, ([System.Security.Cryptography.HashAlgorithmName]::SHA256), `
    ([System.Security.Cryptography.RSASignaturePadding]::Pkcs1)
$certificate = $certificateRequest.CreateSelfSigned([DateTimeOffset]::Now.AddDays(-1), [DateTimeOffset]::Now.AddDays(10))
$pem = "-----BEGIN CERTIFICATE-----`n" + [Convert]::ToBase64String($certificate.RawData, "InsertLineBreaks") + "`n-----END CERTIFICATE-----"
$info = Api POST "/api/admin/certificates/inspect" @{ pem = $pem } $adminToken
Write-Host "Власник: $($info.subject)"
Write-Host "Залишилося днів: $($info.daysLeft), стан: $($info.status)"

Step "Журнал дій адміністратора"
$audit = Api GET "/api/admin/audit" $null $adminToken
foreach ($record in @($audit | ForEach-Object { $_ } | Select-Object -First 15)) {
    Write-Host ("  {0,-22} {1}" -f $record.action, $record.target)
}
Write-Host "`nДемонстрацію завершено." -ForegroundColor Green
