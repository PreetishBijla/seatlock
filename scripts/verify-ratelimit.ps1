# Run against the app with its default limits (no RATE_LIMIT_IP / RATE_LIMIT_USER set).
Add-Type -AssemblyName System.Net.Http
$client = New-Object System.Net.Http.HttpClient
$user = "limit-" + [guid]::NewGuid().ToString()

"One user, 8 requests (expect five 404, then three 429 with Retry-After)"
foreach ($i in 1..8) {
    $request = New-Object System.Net.Http.HttpRequestMessage([System.Net.Http.HttpMethod]::Post, "http://localhost:28080/bookings/hold")
    $request.Headers.Add("Idempotency-Key", [guid]::NewGuid().ToString())
    $json = @{ userId = $user; seatId = 999999999 } | ConvertTo-Json -Compress
    $request.Content = New-Object System.Net.Http.StringContent($json, [Text.Encoding]::UTF8, "application/json")
    $response = $client.SendAsync($request).Result
    $retry = ""
    if ([int]$response.StatusCode -eq 429) { $retry = "Retry-After: " + $response.Headers.RetryAfter.Delta.TotalSeconds }
    "  $i  HTTP $([int]$response.StatusCode) $retry"
}
