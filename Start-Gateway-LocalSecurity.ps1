# Run from library-api-gateway. Loads local E2E credentials without printing them.
$ErrorActionPreference = "Stop"
$secretDir = Join-Path $PSScriptRoot "..\..\.secrets"
$keyFile = Join-Path $secretDir "libhub-local-e2e-keys.env"
$publicFile = Join-Path $secretDir "user-access-public.pem"

if (!(Test-Path -LiteralPath $keyFile -PathType Leaf)) {
    throw "Missing libhub-local-e2e-keys.env"
}
if (!(Test-Path -LiteralPath $publicFile -PathType Leaf)) {
    throw "Missing user-access-public.pem"
}

$lines = @(Get-Content -LiteralPath $keyFile |
    Where-Object { $_ -match '^GATEWAY_TO_USER_KEY=' })
if ($lines.Count -ne 1 -or
    $lines[0] -notmatch '^GATEWAY_TO_USER_KEY=[0-9a-fA-F]{64}$') {
    throw "Missing, duplicated or invalid GATEWAY_TO_USER_KEY"
}
$env:GATEWAY_TO_USER_KEY = ($lines[0] -split '=', 2)[1]
$env:JWT_PUBLIC_KEY_LOCATION = "file:../../.secrets/user-access-public.pem"

# Local only: do not expose a development Gateway to the LAN accidentally.
$env:SPRING_PROFILES_ACTIVE = "local"
$env:GATEWAY_PORT = "8080"
$env:USER_SERVICE_URL = "http://127.0.0.1:5001"
$env:BOOK_SERVICE_URL = "http://127.0.0.1:3002"
$env:BORROW_SERVICE_URL = "http://127.0.0.1:5003"
$env:ADMIN_SERVICE_URL = "http://127.0.0.1:4000"

Write-Host "Gateway Local E2E security configuration loaded (no secrets printed)."

Push-Location $PSScriptRoot
try {
    & .\mvnw.cmd spring-boot:run
    if ($LASTEXITCODE -ne 0) {
        throw "Gateway command failed (exit $LASTEXITCODE)."
    }
} finally {
    Pop-Location
}
