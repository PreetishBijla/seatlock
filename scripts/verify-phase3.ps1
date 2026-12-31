$ErrorActionPreference = "Stop"
$base = "http://localhost:28080"
Add-Type -AssemblyName System.Net.Http
[Net.ServicePointManager]::DefaultConnectionLimit = 100
$client = New-Object System.Net.Http.HttpClient

function Start-Payment($bookingId, $key) {
    $request = New-Object System.Net.Http.HttpRequestMessage([System.Net.Http.HttpMethod]::Post, "$base/webhooks/payment")
    $request.Headers.Add("Idempotency-Key", $key)
    $json = @{ bookingId = $bookingId } | ConvertTo-Json -Compress
    $request.Content = New-Object System.Net.Http.StringContent($json, [Text.Encoding]::UTF8, "application/json")
    $client.SendAsync($request)
}

function Hold($seatId) {
    Invoke-RestMethod "$base/bookings/hold" -Method Post -ContentType "application/json" `
        -Headers @{ "Idempotency-Key" = [guid]::NewGuid().ToString() } `
        -Body (@{ userId = "payer"; seatId = $seatId } | ConvertTo-Json)
}

$event = Invoke-RestMethod "$base/events" -Method Post -ContentType "application/json" -Body '{"name":"Phase3","totalSeats":2,"startTime":"2027-06-01T18:00:00Z"}'
$seats = Invoke-RestMethod "$base/events/$($event.id)/seats"
$paid = Hold $seats[0].id
$late = Hold $seats[1].id
$key = [guid]::NewGuid().ToString()

"Test 1: the same payment webhook 10 times at once (expect 200: 10)"
$tasks = @(foreach ($i in 1..10) { Start-Payment $paid.bookingId $key })
[System.Threading.Tasks.Task]::WaitAll([System.Threading.Tasks.Task[]]$tasks)
$tasks | ForEach-Object { [int]$_.Result.StatusCode } | Group-Object |
    ForEach-Object { "  HTTP $($_.Name): $($_.Count)" }

"Test 2: a new key for a confirmed booking (expect 409)"
"  HTTP $([int](Start-Payment $paid.bookingId ([guid]::NewGuid().ToString())).Result.StatusCode)"

"Test 3: paying after the hold expired (app must run with HOLD_TTL=PT20S; waiting 30 s)"
Start-Sleep -Seconds 30
"  HTTP $([int](Start-Payment $late.bookingId ([guid]::NewGuid().ToString())).Result.StatusCode)  (expect 409)"
$after = Invoke-RestMethod "$base/events/$($event.id)/seats"
foreach ($seat in $after) { "  seat $($seat.id): $($seat.status)" }
"  (expect the first BOOKED, the second AVAILABLE)"

"Test 4: outbox rows for the paid booking (expect 1|t)"
docker compose exec -T postgres psql -U seatlock -d seatlock -t -A -c "SELECT count(*), bool_and(processed) FROM outbox_events WHERE aggregate_id = $($paid.bookingId)"
