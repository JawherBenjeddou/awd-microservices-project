# Test d'integration MS2 <-> MS5 (PowerShell 5.1). Resultats dans test-results.txt
param([string]$Mysql = "C:\xampp\mysql\bin\mysql.exe", [string]$DbUser = "root")

$ErrorActionPreference = "Continue"
Start-Transcript -Path (Join-Path $PSScriptRoot "test-results.txt") -Force | Out-Null

$ms2 = "http://localhost:8082"
$ms5 = "http://localhost:8085"
$gw = "http://localhost:8080"
$script:ok = 0
$script:ko = 0
if ($env:DB_PASSWORD) { $env:MYSQL_PWD = $env:DB_PASSWORD }
if (-not (Test-Path $Mysql)) {
    $found = Get-ChildItem "C:\wamp64\bin\mysql\*\bin\mysql.exe" -ErrorAction SilentlyContinue | Select-Object -First 1
    if ($found) { $Mysql = $found.FullName }
}

function Call([string]$Method, [string]$Url, $Body) {
    $p = @{ Method = $Method; Uri = $Url; UseBasicParsing = $true; TimeoutSec = 20 }
    if ($Body) { $p.Body = ($Body | ConvertTo-Json -Compress); $p.ContentType = "application/json" }
    try {
        $r = Invoke-WebRequest @p -ErrorAction Stop
        $code = [int]$r.StatusCode
        if ($r.Content -is [byte[]]) { $text = [Text.Encoding]::UTF8.GetString($r.Content) }
        else { $text = [string]$r.Content }
    } catch {
        $code = 0
        $text = $_.Exception.Message
        if ($_.Exception.Response) {
            $code = [int]$_.Exception.Response.StatusCode
            if ($_.ErrorDetails.Message) { $text = $_.ErrorDetails.Message }
        }
    }
    Write-Host "  $Method $Url -> HTTP $code $text"
    $json = $null
    try { $json = $text | ConvertFrom-Json } catch { }
    return [pscustomobject]@{ Code = $code; Text = $text; Json = $json }
}

function Check([string]$Name, [bool]$Condition) {
    if ($Condition) { $script:ok++; Write-Host "[OK]    $Name" -ForegroundColor Green }
    else { $script:ko++; Write-Host "[ECHEC] $Name" -ForegroundColor Red }
}

function Sql([string]$Query) {
    if (Test-Path $Mysql) {
        $out = (& $Mysql -u $DbUser -N -B -e $Query 2>&1 | Out-String).Trim()
        Write-Host "  SQL> $Query => $out"
        return $out
    }
    Write-Host "  Executez dans phpMyAdmin : $Query"
    return (Read-Host "  Resultat affiche (Entree si aucun)")
}

function WaitFor([scriptblock]$Test) {
    for ($i = 0; $i -lt 10; $i++) {
        if (& $Test) { return $true }
        Start-Sleep -Seconds 2
    }
    return $false
}

function NewAgency([string]$Name) {
    $mail = "test$(Get-Random)@autoworld.tn"
    return (Call "POST" "$ms5/api/pros" @{ nom = $Name; ville = "Tunis"; email = $mail }).Json
}

function NewVehicle([long]$AgencyId) {
    return @{ agenceId = $AgencyId; marque = "Kia"; modele = "Rio"; annee = 2024
        categorie = "CITADINE"; nbPlaces = 5; ville = "Tunis" }
}

Write-Host "`n=== 0. Infrastructure ==="
Check "RabbitMQ ecoute sur 5672" (Test-NetConnection localhost -Port 5672 -InformationLevel Quiet -WarningAction SilentlyContinue)
foreach ($url in $ms2, $ms5, $gw) {
    $h = Call "GET" "$url/actuator/health"
    Check "Health UP $url" ($h.Json.status -eq "UP")
}
try {
    $apps = (Invoke-RestMethod "http://localhost:8761/eureka/apps" -Headers @{ Accept = "application/json" }).applications.application
} catch { $apps = @(); Write-Host "  Eureka inaccessible : $($_.Exception.Message)" }
foreach ($name in "VEHICLE-RENTAL-SERVICE", "PROFESSIONAL-SERVICE", "API-GATEWAY") {
    $app = $apps | Where-Object { $_.name -eq $name }
    Check "Eureka : $name UP" (@($app.instance | Where-Object { $_.status -eq "UP" }).Count -ge 1)
}

Write-Host "`n=== 1. Synchrone MS2 -> MS5 : verification d'agence ==="
$a = NewAgency "Agence Test"
if (-not $a.id) {
    Write-Host "Impossible de creer une agence : MS5 ne repond pas. Arret."
    Stop-Transcript | Out-Null
    exit 1
}
$null = Call "PUT" "$ms5/api/pros/$($a.id)/verification" @{ statut = "VERIFIEE" }
$v = Call "POST" "$ms2/api/rentals/vehicles" (NewVehicle $a.id)
if ($v.Code -ne 201) { Start-Sleep 20; $v = Call "POST" "$ms2/api/rentals/vehicles" (NewVehicle $a.id) }
Check "Agence verifiee : publication acceptee (201)" ($v.Code -eq 201)
$vid = $v.Json.id

$b = NewAgency "Agence Non Verifiee"
$refus = Call "POST" "$ms2/api/rentals/vehicles" (NewVehicle $b.id)
Check "Agence non verifiee : refus (403)" ($refus.Code -eq 403)

$r = Call "GET" "$gw/api/pros/$($a.id)/verified"
Check "Gateway -> MS5 : verified = true" (($r.Code -eq 200) -and ($r.Text -eq "true"))
$r = Call "POST" "$gw/api/rentals/vehicles" (NewVehicle $b.id)
Check "Gateway -> MS2 -> MS5 : refus (403)" ($r.Code -eq 403)

Write-Host "`n=== 1b. Synchrone MS2 -> MS5 : recuperer l'agence d'un vehicule ==="
foreach ($base in $ms2, $gw) {
    $ag = Call "GET" "$base/api/rentals/vehicles/$vid/agency"
    Check "Agence du vehicule $vid = agence $($a.id), donnees MS5 ($base)" (($ag.Code -eq 200) -and ($ag.Json.id -eq $a.id) -and ($ag.Json.nom -eq "Agence Test") -and ($ag.Json.verified -eq $true))
}
$ag = Call "GET" "$ms2/api/rentals/vehicles/999999999/agency"
Check "Vehicule inconnu : 404" ($ag.Code -eq 404)

Write-Host "`n=== 2. Synchrone MS5 -> MS2 : flotte et suppression ==="
foreach ($base in $ms5, $gw) {
    $f = Call "GET" "$base/api/pros/$($a.id)/vehicles"
    Check "Flotte contient le vehicule $vid ($base)" (@($f.Json | Where-Object { $_.id -eq $vid }).Count -eq 1)
    $d = Call "DELETE" "$base/api/pros/$($a.id)"
    Check "Suppression refusee, vehicule actif (409) ($base)" ($d.Code -eq 409)
}
$d = Call "DELETE" "$ms5/api/pros/$($b.id)"
Check "Agence sans vehicule : suppression (204)" ($d.Code -eq 204)

Write-Host "`n=== 3. Asynchrone MS5 -> MS2 : professional.verified ==="
$q = "SELECT verifiee+0 FROM rental_db.verification_agences WHERE agence_id=$($a.id)"
$null = Call "PUT" "$ms5/api/pros/$($a.id)/verification" @{ statut = "REJETEE" }
Check "Base MS2 : verifiee = 0 apres REJETEE" (WaitFor { (Sql $q) -eq "0" })
$null = Call "PUT" "$gw/api/pros/$($a.id)/verification" @{ statut = "VERIFIEE" }
Check "Base MS2 : verifiee = 1 apres VERIFIEE (via Gateway)" (WaitFor { (Sql $q) -eq "1" })

Write-Host "`n=== 4. Asynchrone MS2 -> MS5 : damage.reported (seuil 3) ==="
$null = Call "PUT" "$ms2/api/rentals/vehicles/$vid/pricing" @{ prixJour = 100; prixSemaine = 600; caution = 500; kmInclusParJour = 200 }
Write-Host "  MS6 (paiement) est absent : le statut CONFIRMEE est positionne en base comme donnee de test."
for ($i = 1; $i -le 3; $i++) {
    $base = $ms2
    if ($i -eq 3) { $base = $gw }
    $debut = (Get-Date).AddDays(10 * $i).ToString("yyyy-MM-dd")
    $fin = (Get-Date).AddDays(10 * $i + 2).ToString("yyyy-MM-dd")
    $res = Call "POST" "$base/api/bookings" @{ vehiculeId = $vid; clientId = "client-test"; dateDebut = $debut; dateFin = $fin }
    $rid = $res.Json.id
    if (-not $rid) { Check "Reservation $i creee" $false; continue }
    $null = Sql "UPDATE rental_db.reservations_location SET statut='CONFIRMEE' WHERE id=$rid"
    $in = Call "POST" "$base/api/bookings/$rid/checkin" @{ kilometrage = 1000; niveauCarburant = 80 }
    $out = Call "POST" "$base/api/bookings/$rid/checkout" @{ kilometrage = 1200; niveauCarburant = 60; dommages = "Pare-choc raye" }
    Check "MS2 : depart et retour $i (201)" (($in.Code -eq 201) -and ($out.Code -eq 201))
    Check "MS5 : incident de la reservation $rid enregistre" (WaitFor {
        $inc = Call "GET" "$ms5/api/pros/$($a.id)/incidents"
        @($inc.Json | Where-Object { $_.reservationId -eq $rid }).Count -eq 1
    })
    $statut = (Call "GET" "$ms5/api/pros/$($a.id)").Json.statut
    if ($i -lt 3) { Check "Agence encore VERIFIEE apres $i incident(s)" ($statut -eq "VERIFIEE") }
    else { Check "Agence SUSPENDUE apres 3 incidents" ($statut -eq "SUSPENDUE") }
}
Check "Base MS2 : verifiee = 0 apres suspension" (WaitFor { (Sql $q) -eq "0" })
$r = Call "POST" "$ms2/api/rentals/vehicles" (NewVehicle $a.id)
Check "Agence suspendue : publication refusee (403)" ($r.Code -eq 403)
$ag = Call "GET" "$ms2/api/rentals/vehicles/$vid/agency"
Check "MS2 -> MS5 apres suspension : verified = false" (($ag.Code -eq 200) -and ($ag.Json.verified -eq $false))

Write-Host "`n=== Preuves en base ==="
$null = Sql "SELECT id, statut, active+0 FROM agency_db.agences WHERE id=$($a.id)"
$null = Sql "SELECT reservation_id, agence_id, dommages FROM agency_db.incidents_dommage WHERE agence_id=$($a.id)"

Write-Host "`n=== Bilan : $($script:ok) OK, $($script:ko) ECHEC ==="
Write-Host "Non couvert par ce script : MS5 arrete (503 attendu sur /agency) et agence inconnue de MS5 (404), voir les tests Maven."
Stop-Transcript | Out-Null
