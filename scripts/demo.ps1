# End-to-end demo against a running server (http://localhost:8080).
# Usage: .\scripts\demo.ps1

$ErrorActionPreference = "Stop"
$base = "http://localhost:8080/api/v1"

function Show($label, $value) {
    Write-Host ""
    Write-Host "== $label" -ForegroundColor Cyan
    $value | ConvertTo-Json -Depth 6
}

Show "health" (Invoke-RestMethod "$base/health")

$customer = Invoke-RestMethod -Method Post "$base/customers" -ContentType "application/json" -Body (@{
    firstName = "Asha"; lastName = "Rao"; email = "asha.$([guid]::NewGuid().ToString('N').Substring(0,8))@example.com"
} | ConvertTo-Json)
Show "customer created" $customer

$from = Invoke-RestMethod -Method Post "$base/accounts" -ContentType "application/json" -Body (@{
    customerId = $customer.id; type = "CHECKING"; currency = "INR"
} | ConvertTo-Json)
Show "account opened" $from

$toCustomer = Invoke-RestMethod -Method Post "$base/customers" -ContentType "application/json" -Body (@{
    firstName = "Ravi"; lastName = "Kumar"; email = "ravi.$([guid]::NewGuid().ToString('N').Substring(0,8))@example.com"
} | ConvertTo-Json)
$to = Invoke-RestMethod -Method Post "$base/accounts" -ContentType "application/json" -Body (@{
    customerId = $toCustomer.id; type = "SAVINGS"; currency = "INR"
} | ConvertTo-Json)

Show "deposit 1000" (Invoke-RestMethod -Method Post "$base/accounts/$($from.id)/deposits" -ContentType "application/json" -Body (@{ amount = 1000; description = "salary" } | ConvertTo-Json))
Show "withdraw 250" (Invoke-RestMethod -Method Post "$base/accounts/$($from.id)/withdrawals" -ContentType "application/json" -Body (@{ amount = 250; description = "atm" } | ConvertTo-Json))

$key = "demo-$([guid]::NewGuid().ToString('N').Substring(0,8))"
$transferBody = @{ fromAccountId = $from.id; toAccountId = $to.id; amount = 300; description = "rent" } | ConvertTo-Json
Show "transfer 300 (new)" (Invoke-RestMethod -Method Post "$base/transfers" -Headers @{ "Idempotency-Key" = $key } -ContentType "application/json" -Body $transferBody)
Show "same key replayed (no double spend)" (Invoke-RestMethod -Method Post "$base/transfers" -Headers @{ "Idempotency-Key" = $key } -ContentType "application/json" -Body $transferBody)

Show "source statement" (Invoke-RestMethod "$base/accounts/$($from.id)/statement")
Show "trial balance" (Invoke-RestMethod "$base/reports/trial-balance")
