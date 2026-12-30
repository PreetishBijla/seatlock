$ErrorActionPreference = "Stop"
$base = "http://localhost:28080"
Add-Type -AssemblyName System.Net.Http
[Net.ServicePointManager]::DefaultConnectionLimit = 100
$client = New-Object System.Net.Http.HttpClient

function Send-Holds($seatId, $count, $sameKey) {
    $run = [guid]::NewGuid().ToString()
    $tasks = @(foreach ($i in 1..$count) {
        $key = $run; $user = "same-user"
        if (-not $sameKey) { $key = "$run-$i"; $user = "user-$i" }
        $request = New-Object System.Net.Http.HttpRequestMessage([System.Net.Http.HttpMethod]::Post, "$base/bookings/hold")
        $request.Headers.Add("Idempotency-Key", $key)
        $json = @{ userId = $user; seatId = $seatId } | ConvertTo-Json -Compress
        $request.Content = New-Object System.Net.Http.StringContent($json, [Text.Encoding]::UTF8, "application/json")
        $client.SendAsync($request)
    })
    [System.Threading.Tasks.Task]::WaitAll([System.Threading.Tasks.Task[]]$tasks)
    $tasks | ForEach-Object { [int]$_.Result.StatusCode } | Group-Object | Sort-Object Name |
        ForEach-Object { "  HTTP $($_.Name): $($_.Count)" }
}

$event = Invoke-RestMethod "$base/events" -Method Post -ContentType "application/json" -Body '{"name":"Phase2","totalSeats":2,"startTime":"2027-06-01T18:00:00Z"}'
$seats = Invoke-RestMethod "$base/events/$($event.id)/seats"

"Test 1: 50 users, one seat (expect 201: 1, 409: 49)"
Send-Holds $seats[0].id 50 $false

"Test 2: 20 copies of one request (expect 200: 19, 201: 1)"
Send-Holds $seats[1].id 20 $true

$wait = 30
"Test 3: waiting $wait s for the holds to expire (app must run with HOLD_TTL=PT20S)"
Start-Sleep -Seconds $wait
Invoke-RestMethod "$base/events/$($event.id)/seats" | ForEach-Object { "  seat $($_.id): $($_.status)  (expect AVAILABLE)" }
