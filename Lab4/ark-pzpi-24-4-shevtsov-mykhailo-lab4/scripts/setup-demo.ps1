# Prepares the tracker account: registration, consents, closing of old sessions. ASCII only.
#   powershell -ExecutionPolicy Bypass -File .\scripts\setup-demo.ps1
param([string]$BaseUrl = "http://localhost:8080")
$ErrorActionPreference = "Stop"
$cred = @{ email = "tracker@moodtrace.local"; password = "password123" } | ConvertTo-Json
try { $auth = Invoke-RestMethod "$BaseUrl/api/auth/register" -Method Post -Body $cred -ContentType "application/json" }
catch { $auth = Invoke-RestMethod "$BaseUrl/api/auth/login" -Method Post -Body $cred -ContentType "application/json" }
$h = @{ Authorization = "Bearer $($auth.token)" }
foreach ($type in "MOTION", "PULSE", "DIARY") {
    $body = @{ type = $type; granted = $true } | ConvertTo-Json
    Invoke-RestMethod "$BaseUrl/api/consents" -Method Put -Headers $h -Body $body -ContentType "application/json" | Out-Null
    Write-Host "Consent $type granted"
}
$export = Invoke-RestMethod "$BaseUrl/api/export" -Headers $h
foreach ($s in $export.sessions) {
    if ($s.status -eq "ACTIVE") {
        Invoke-RestMethod "$BaseUrl/api/sessions/$($s.id)/stop" -Method Post -Headers $h | Out-Null
        Write-Host "Closed old session $($s.id)"
    }
}
Write-Host "Ready: $($auth.userId)"
