# Shows what the server received from the tracker. ASCII only.
#   powershell -ExecutionPolicy Bypass -File .\scripts\check-server.ps1
param([string]$BaseUrl = "http://localhost:8080")
$ErrorActionPreference = "Stop"
$cred = @{ email = "tracker@moodtrace.local"; password = "password123" } | ConvertTo-Json
$auth = Invoke-RestMethod "$BaseUrl/api/auth/login" -Method Post -Body $cred -ContentType "application/json"
$h = @{ Authorization = "Bearer $($auth.token)" }
$export = Invoke-RestMethod "$BaseUrl/api/export" -Headers $h
Write-Host "`n=== Wear sessions ===" -ForegroundColor Cyan
$export.sessions | Select-Object -First 3 | Format-Table id, status, deviceName, startedAt, endedAt -AutoSize
Write-Host "=== Daily aggregates (updated by the server every minute) ===" -ForegroundColor Cyan
Invoke-RestMethod "$BaseUrl/api/stats/daily" -Headers $h | Format-Table day, motion, qualityWindows, validDay -AutoSize
