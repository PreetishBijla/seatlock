param([int]$Vus = 2000)

function Query($sql) { docker compose exec -T postgres psql -U seatlock -d seatlock -t -A -c $sql }

k6 run --log-output=none -e VUS=$Vus .\k6\spike.js

$event = "(SELECT max(id) FROM events WHERE name = 'Spike')"
""
"Confirmed bookings | distinct seats (expect 10|10):"
Query "SELECT count(*), count(DISTINCT b.seat_id) FROM bookings b JOIN seats s ON s.id = b.seat_id WHERE b.status = 'CONFIRMED' AND s.event_id = $event"
"Seats with more than one live booking (expect 0):"
Query "SELECT count(*) FROM (SELECT seat_id FROM bookings WHERE status IN ('PENDING','CONFIRMED') GROUP BY seat_id HAVING count(*) > 1) d"
