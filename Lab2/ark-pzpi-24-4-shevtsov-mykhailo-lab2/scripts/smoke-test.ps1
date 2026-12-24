# MoodTrace API: automated check of the whole scenario (lab 2, item 5)
# Run from the MoodTracer folder (the application and the DB must be running):
#   powershell -ExecutionPolicy Bypass -File .\scripts\smoke-test.ps1
# The script creates new users with unique emails, so it can be run many times.
# This file is ASCII-only on purpose: Windows PowerShell 5.1 misreads UTF-8 without BOM.

param([string]$BaseUrl = "http://localhost:8080")

$script:results = @()
$run = Get-Date -Format "yyyyMMddHHmmss"
$email1 = "user1_$run@example.com"
$email2 = "user2_$run@example.com"
$password = "password123"

# ---------- helper functions ----------

function Call([string]$method, [string]$path, $body = $null, [string]$token = "") {
    $headers = @{}
    if ($token) { $headers["Authorization"] = "Bearer $token" }
    $params = @{ Uri = "$BaseUrl$path"; Method = $method; Headers = $headers; UseBasicParsing = $true }
    if ($null -ne $body) {
        $params.Body = [System.Text.Encoding]::UTF8.GetBytes([string]$body)
        $params.ContentType = "application/json; charset=utf-8"
    }
    $code = 0
    $text = ""
    try {
        $r = Invoke-WebRequest @params
        $code = [int]$r.StatusCode
        $text = [string]$r.Content
    }
    catch {
        $resp = $_.Exception.Response
        if ($null -eq $resp) { throw }
        $code = [int]$resp.StatusCode
        if ($_.ErrorDetails -and $_.ErrorDetails.Message) {
            $text = $_.ErrorDetails.Message
        }
        else {
            try {
                $reader = New-Object System.IO.StreamReader($resp.GetResponseStream())
                $text = $reader.ReadToEnd()
            }
            catch { $text = "" }
        }
    }
    $obj = $null
    if ($text) { try { $obj = $text | ConvertFrom-Json } catch { $obj = $null } }
    return [pscustomobject]@{ Code = $code; Body = $obj; Raw = $text }
}

function Check([string]$step, [int]$expected, $res) {
    $ok = ($res.Code -eq $expected)
    $label = if ($ok) { "PASS" } else { "FAIL" }
    $script:results += [pscustomobject]@{ Step = $step; Expected = $expected; Actual = $res.Code; Result = $label }
    $color = if ($ok) { "Green" } else { "Red" }
    Write-Host ("[{0}] {1}: expected {2}, got {3}" -f $label, $step, $expected, $res.Code) -ForegroundColor $color
    if (-not $ok) { Write-Host ("       body: " + $res.Raw) -ForegroundColor Yellow }
}

function Verify([string]$step, [bool]$condition, [string]$detail = "") {
    $label = if ($condition) { "PASS" } else { "FAIL" }
    $script:results += [pscustomobject]@{ Step = $step; Expected = "true"; Actual = "$condition"; Result = $label }
    $color = if ($condition) { "Green" } else { "Red" }
    Write-Host ("[{0}] {1}" -f $label, $step) -ForegroundColor $color
    if (-not $condition -and $detail) { Write-Host ("       " + $detail) -ForegroundColor Yellow }
}

function Section([string]$title) {
    Write-Host ""
    Write-Host "=== $title ===" -ForegroundColor Cyan
}

# ---------- CRC32 and packet encoding (same as PacketCodec on the server) ----------

$script:crcTable = New-Object 'long[]' 256
for ($i = 0; $i -lt 256; $i++) {
    [long]$entry = $i
    for ($k = 0; $k -lt 8; $k++) {
        if (($entry -band 1) -eq 1) { $entry = 3988292384 -bxor ($entry -shr 1) } else { $entry = $entry -shr 1 }
    }
    $script:crcTable[$i] = $entry
}

function Get-Crc32([byte[]]$data) {
    [long]$crc = 4294967295
    foreach ($b in $data) {
        $idx = ($crc -bxor $b) -band 255
        $crc = $script:crcTable[$idx] -bxor ($crc -shr 8)
    }
    return (($crc -bxor 4294967295) -band 4294967295)
}

function BigEndian([byte[]]$bytes) {
    [Array]::Reverse($bytes)
    return ,$bytes
}

function New-PacketJson([int]$seq, [long]$startTs, [bool]$badCrc = $false) {
    $buf = New-Object System.Collections.Generic.List[byte]
    $buf.AddRange([byte[]](BigEndian ([BitConverter]::GetBytes([int]$seq))))
    $buf.AddRange([byte[]](BigEndian ([BitConverter]::GetBytes([long]$startTs))))
    # accel: 250 triples [0, 0, 1] as float32 big-endian
    $zero = [byte[]](BigEndian ([BitConverter]::GetBytes([single]0)))
    $one = [byte[]](BigEndian ([BitConverter]::GetBytes([single]1)))
    for ($i = 0; $i -lt 250; $i++) {
        $buf.AddRange($zero); $buf.AddRange($zero); $buf.AddRange($one)
    }
    # contact: 10 values of 1 (one byte each)
    for ($i = 0; $i -lt 10; $i++) { $buf.Add([byte]1) }
    # hr: 10 values of 70 as int16 big-endian
    $hr70 = [byte[]](BigEndian ([BitConverter]::GetBytes([int16]70)))
    for ($i = 0; $i -lt 10; $i++) { $buf.AddRange($hr70) }

    $crc = Get-Crc32 ($buf.ToArray())
    if ($badCrc) { $crc = $crc + 1 }

    $accelJson = "[" + ((1..250 | ForEach-Object { "[0,0,1]" }) -join ",") + "]"
    $contactJson = "[" + ((1..10 | ForEach-Object { "1" }) -join ",") + "]"
    $hrJson = "[" + ((1..10 | ForEach-Object { "70" }) -join ",") + "]"
    return "{`"seq`":$seq,`"startTs`":$startTs,`"accel`":$accelJson,`"contact`":$contactJson,`"hr`":$hrJson,`"crc`":$crc}"
}

# ================= SCENARIO =================

Write-Host "MoodTrace smoke test, server: $BaseUrl" -ForegroundColor White
Write-Host "Users: $email1, $email2"

Section "API specification"
$r = Call "GET" "/v3/api-docs"
Check "OpenAPI specification is available (/v3/api-docs)" 200 $r

Section "0. Registration and authentication"
$r = Call "POST" "/api/auth/register" "{`"email`":`"$email1`",`"password`":`"$password`"}"
Check "0.1 Register user 1" 201 $r
$token1 = if ($r.Body) { [string]$r.Body.token } else { "" }
$userId1 = if ($r.Body) { [string]$r.Body.userId } else { "" }
Verify "0.1 Response contains token and userId" (($token1.Length -gt 20) -and ($userId1.Length -gt 10))

$r = Call "POST" "/api/auth/register" "{`"email`":`"$email1`",`"password`":`"$password`"}"
Check "0.2 Register the same email again" 409 $r

$r = Call "POST" "/api/auth/register" "{`"email`":`"short_$run@example.com`",`"password`":`"123`"}"
Check "0.3 Password too short" 400 $r

$r = Call "POST" "/api/auth/login" "{`"email`":`"$email1`",`"password`":`"wrong-password`"}"
Check "0.4 Login with a wrong password" 401 $r

$r = Call "POST" "/api/auth/login" "{`"email`":`"$email1`",`"password`":`"$password`"}"
Check "0.5 Login with the right password" 200 $r

$r = Call "GET" "/api/me"
Check "0.6 /api/me without a token" 401 $r

$r = Call "GET" "/api/me" $null $token1
Check "0.7 /api/me with a token" 200 $r
Verify "0.7 userId in the response matches the token" ($r.Body -and ([string]$r.Body.userId -eq $userId1))

Section "A. Consents and diary (user 1)"
$r = Call "GET" "/api/consents" $null $token1
Check "A1 List consents" 200 $r
$consentCount = if ($r.Body) { @($r.Body).Count } else { 0 }
$allOff = $true
if ($r.Body) { foreach ($item in @($r.Body)) { if ($item.granted) { $allOff = $false } } }
Verify "A1 Five consents, all switched off" (($consentCount -eq 5) -and $allOff) "consents: $consentCount"

$entryBody = '{"score":7,"note":"Normal day","tags":["work"]}'
$r = Call "POST" "/api/diary/entries" $entryBody $token1
Check "A2 Create entry without DIARY consent" 403 $r

$r = Call "PUT" "/api/consents" '{"type":"DIARY","granted":true}' $token1
Check "A3 Grant DIARY consent" 200 $r

$r = Call "POST" "/api/diary/entries" $entryBody $token1
Check "A4 Create entry" 201 $r
$entryId = if ($r.Body) { [string]$r.Body.id } else { "" }
Verify "A4 Response contains the entry id" ($entryId.Length -gt 10)

$r = Call "GET" "/api/diary/entries" $null $token1
Check "A5 List entries" 200 $r
Verify "A5 The list has one entry" (@($r.Body).Count -eq 1) ("entries: " + @($r.Body).Count)

$r = Call "PUT" "/api/diary/entries/$entryId" '{"score":11,"note":"Test","tags":["work"]}' $token1
Check "A6 Score 11 (outside 1-10)" 400 $r

$r = Call "PUT" "/api/diary/entries/$entryId" '{"score":8,"note":"Changed","tags":["work","sleep"]}' $token1
Check "A7 Update entry" 200 $r
Verify "A7 Score is 8 and there are two tags" ($r.Body -and ([int]$r.Body.score -eq 8) -and (@($r.Body.tags).Count -eq 2))

Section "B. Data isolation (user 2)"
$r = Call "POST" "/api/auth/register" "{`"email`":`"$email2`",`"password`":`"$password`"}"
Check "B1 Register user 2" 201 $r
$token2 = if ($r.Body) { [string]$r.Body.token } else { "" }

$r = Call "PUT" "/api/consents" '{"type":"DIARY","granted":true}' $token2
Check "B2 DIARY consent for user 2" 200 $r

$r = Call "PUT" "/api/diary/entries/$entryId" '{"score":1,"note":"Foreign","tags":[]}' $token2
Check "B3 Update someone else's entry" 404 $r

$r = Call "DELETE" "/api/diary/entries/$entryId" $null $token2
Check "B4 Delete someone else's entry" 404 $r

$r = Call "GET" "/api/diary/entries" $null $token2
Check "B5 List entries of user 2" 200 $r
Verify "B5 The list is empty (foreign entries are not visible)" (@($r.Body).Count -eq 0) ("entries: " + @($r.Body).Count)

Section "C. Data deletion when consent is withdrawn (user 1)"
$r = Call "POST" "/api/diary/entries" '{"score":5,"note":"To delete","tags":[]}' $token1
Check "C1 Create one more entry" 201 $r

$r = Call "PUT" "/api/consents" '{"type":"DIARY","granted":false}' $token1
Check "C2 Withdraw DIARY consent" 200 $r

$r = Call "GET" "/api/diary/entries" $null $token1
Check "C3 Read diary without consent" 403 $r

$r = Call "PUT" "/api/consents" '{"type":"DIARY","granted":true}' $token1
Check "C4 Grant DIARY consent again" 200 $r

$r = Call "GET" "/api/diary/entries" $null $token1
Check "C5 Read diary after consent is granted again" 200 $r
Verify "C5 No entries (the data was deleted)" (@($r.Body).Count -eq 0) ("entries: " + @($r.Body).Count)

Section "D. Wear sessions and packet ingestion (user 1)"
$r = Call "POST" "/api/sessions" '{"deviceName":"ESP32-01"}' $token1
Check "D1 Start session without MOTION consent" 403 $r

$r = Call "PUT" "/api/consents" '{"type":"MOTION","granted":true}' $token1
Check "D2a Grant MOTION consent" 200 $r
$r = Call "PUT" "/api/consents" '{"type":"PULSE","granted":true}' $token1
Check "D2b Grant PULSE consent" 200 $r

$r = Call "POST" "/api/sessions" '{"deviceName":"ESP32-01"}' $token1
Check "D3 Start session" 201 $r
$sessionId = if ($r.Body) { [string]$r.Body.id } else { "" }
Verify "D3 Session status is ACTIVE" ($r.Body -and ([string]$r.Body.status -eq "ACTIVE"))

$r = Call "POST" "/api/sessions" '{"deviceName":"ESP32-01"}' $token1
Check "D4 Second active session" 409 $r

$r = Call "POST" "/api/sessions/$sessionId/packets" '{"seq":0}' $token1
Check "D5 Incomplete packet" 400 $r

$ts = [DateTimeOffset]::UtcNow.ToUnixTimeMilliseconds()

$r = Call "POST" "/api/sessions/$sessionId/packets" (New-PacketJson 0 $ts) $token1
Check "D6 Valid packet seq=0" 201 $r
Verify "D6 Status is ACCEPTED" ($r.Body -and ([string]$r.Body.status -eq "ACCEPTED"))

$r = Call "POST" "/api/sessions/$sessionId/packets" (New-PacketJson 0 $ts) $token1
Check "D7 Same packet seq=0 again (duplicate)" 200 $r
Verify "D7 Status is DUPLICATE" ($r.Body -and ([string]$r.Body.status -eq "DUPLICATE"))

$r = Call "POST" "/api/sessions/$sessionId/packets" (New-PacketJson 1 ($ts + 10000) $true) $token1
Check "D8 Packet with a wrong CRC" 422 $r

$r = Call "POST" "/api/sessions/$sessionId/packets" (New-PacketJson 1 ($ts + 10000)) $token1
Check "D9 Valid packet seq=1" 201 $r

$r = Call "PUT" "/api/consents" '{"type":"MOTION","granted":true}' $token2
Check "D10a MOTION consent for user 2" 200 $r

$r = Call "POST" "/api/sessions/$sessionId/packets" (New-PacketJson 2 ($ts + 20000)) $token2
Check "D10b Packet into someone else's session" 404 $r

$r = Call "POST" "/api/sessions/$sessionId/stop" $null $token1
Check "D11 Stop session" 200 $r
Verify "D11 Status is STOPPED" ($r.Body -and ([string]$r.Body.status -eq "STOPPED"))

$r = Call "POST" "/api/sessions/$sessionId/stop" $null $token1
Check "D12 Stop session again" 409 $r

$r = Call "POST" "/api/sessions/$sessionId/packets" (New-PacketJson 2 ($ts + 20000)) $token1
Check "D13 Packet into a stopped session" 409 $r

$r = Call "PUT" "/api/consents" '{"type":"MOTION","granted":false}' $token1
Check "D14 Withdraw MOTION consent" 200 $r

$r = Call "POST" "/api/sessions/$sessionId/packets" (New-PacketJson 3 ($ts + 30000)) $token1
Check "D15 Packet without MOTION consent" 403 $r

# ================= SUMMARY =================

Write-Host ""
Write-Host "=== SUMMARY ===" -ForegroundColor Cyan
$script:results | Format-Table -AutoSize
$failed = @($script:results | Where-Object { $_.Result -eq "FAIL" }).Count
$total = $script:results.Count
if ($failed -eq 0) {
    Write-Host "All checks passed: $total of $total" -ForegroundColor Green
}
else {
    Write-Host "Failed: $failed of $total. Send this output (or the FAIL lines) for analysis." -ForegroundColor Red
}