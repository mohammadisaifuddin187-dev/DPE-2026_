# Verantwortlich: Mohammed (T2-33 Startskript für die Demo)
#
# Startet die ganze Anwendung von Team 2 für die Demo, in dieser Reihenfolge:
#   1. MySQL und ActiveMQ (Docker-Container team2-mysql und activemq)
#   2. CIB seven (Process Engine, Port 8080)
#   3. Quarkus-Module: prozesslogik (8092), benachrichtigung (8091), persistenz (8093), integration (Camel), eventing (Camel + Esper)
#   4. Deploy aller BPMN-, DMN- und JS-Dateien aus prozesse/team2
#
# Aufruf (PowerShell im Repo):   .\werkzeuge\start\team2_start.ps1
#   -Bauen        baut alle Module vorher neu (mvn package, ohne Tests)
#   -Werkzeuge    Ordner mit JDK, Maven, cibseven-run und team2.env (Standard siehe unten)
# Stoppen:                       .\werkzeuge\start\team2_stop.ps1
#
# Zugangsdaten stehen NICHT im Repo, sondern in <Werkzeuge>\team2.env (Vorlage: team2.env.beispiel).

param(
  [switch]$Bauen,
  [string]$Werkzeuge
)
$ErrorActionPreference = 'Stop'
$repo = (Resolve-Path "$PSScriptRoot\..\..").Path
$code = "$repo\code\team2"
$rest = 'http://localhost:8080/engine-rest'

# --- Werkzeug-Ordner finden ---------------------------------------------------
if (-not $Werkzeuge) {
  $kandidaten = @($env:DPE_WERKZEUGE, "$env:USERPROFILE\Documents\DPE-Werkzeuge", "$env:USERPROFILE\Documents\Master\DPE\Werkzeuge")
  $Werkzeuge = $kandidaten | Where-Object { $_ -and (Test-Path "$_\cibseven-run") } | Select-Object -First 1
}
if (-not $Werkzeuge) { throw 'Werkzeug-Ordner mit cibseven-run nicht gefunden. Mit -Werkzeuge <Pfad> angeben oder DPE_WERKZEUGE setzen.' }
$logs = "$Werkzeuge\logs"
New-Item -ItemType Directory -Force $logs | Out-Null
Write-Host "Repo:      $repo"
Write-Host "Werkzeuge: $Werkzeuge"

# --- Java, Maven und Umgebungsvariablen ---------------------------------------
$jdk = Get-ChildItem $Werkzeuge -Directory -Filter 'jdk-*' | Select-Object -First 1
if ($jdk) { $env:JAVA_HOME = $jdk.FullName; $env:Path = "$env:JAVA_HOME\bin;$env:Path" }
$mvn = Get-ChildItem $Werkzeuge -Directory -Filter 'apache-maven-*' | Select-Object -First 1
if ($mvn) { $env:Path = "$($mvn.FullName)\bin;$env:Path" }
$java = if ($env:JAVA_HOME) { "$env:JAVA_HOME\bin\java.exe" } else { 'java' }

$envDatei = "$Werkzeuge\team2.env"
if (Test-Path $envDatei) {
  foreach ($zeile in Get-Content $envDatei) {
    if ($zeile -match '^\s*([A-Za-z_][A-Za-z0-9_]*)\s*=(.*)$') { [Environment]::SetEnvironmentVariable($matches[1], $matches[2].Trim()) }
  }
} else {
  Write-Warning "$envDatei fehlt. Die Module laufen dann mit den Standardwerten aus application.properties (ohne Passwörter)."
}
# Dienste nur lokal erreichbar machen
$env:QUARKUS_HTTP_HOST = '127.0.0.1'; $env:SERVER_ADDRESS = '127.0.0.1'

function Test-Port([int]$port) {
  $c = New-Object Net.Sockets.TcpClient
  try { $c.Connect('127.0.0.1', $port); $true } catch { $false } finally { $c.Close() }
}
function Wait-Port([int]$port, [string]$name, [int]$sekunden = 120) {
  for ($i = 0; $i -lt $sekunden; $i += 2) {
    if (Test-Port $port) { Write-Host "  OK     $name (Port $port)"; return $true }
    Start-Sleep 2
  }
  Write-Host "  FEHLER $name antwortet nicht auf Port $port, siehe $logs" -ForegroundColor Red; return $false
}
function Get-ModulProzess([string]$modul) {
  Get-CimInstance Win32_Process -Filter "Name='java.exe'" | Where-Object { $_.CommandLine -like "*$modul\target\quarkus-app\quarkus-run.jar*" }
}
function Start-Modul([string]$modul) {
  if (Get-ModulProzess $modul) { return }
  Remove-Item "$logs\$modul.log", "$logs\$modul.err.log" -ErrorAction SilentlyContinue
  Start-Process $java -WindowStyle Hidden -WorkingDirectory $code `
    -ArgumentList '-jar', "$modul\target\quarkus-app\quarkus-run.jar" `
    -RedirectStandardOutput "$logs\$modul.log" -RedirectStandardError "$logs\$modul.err.log"
}
# Module ohne HTTP-Server (nur Camel): bereit, sobald Camel die Routen gestartet hat
function Wait-Camel([string]$modul, [int]$sekunden = 60) {
  for ($i = 0; $i -lt $sekunden; $i++) {
    if ((Test-Path "$logs\$modul.log") -and (Select-String -Quiet 'Routes startup' "$logs\$modul.log")) { Write-Host "  OK     $modul (Camel-Routen gestartet)"; return $true }
    if (-not (Get-ModulProzess $modul)) { break }
    Start-Sleep 1
  }
  Write-Host "  FEHLER $modul, siehe $logs\$modul.log" -ForegroundColor Red; return $false
}

$module = [ordered]@{ prozesslogik = 8092; benachrichtigung = 8091; persistenz = 8093; integration = 0; eventing = 0 }

# --- 0. Bauen (nur wenn gewünscht oder ein Jar fehlt) -------------------------
$fehlt = $module.Keys | Where-Object { -not (Test-Path "$code\$_\target\quarkus-app\quarkus-run.jar") }
if ($Bauen -or $fehlt) {
  Write-Host "Baue Module ($(if ($fehlt) { 'fehlt: ' + ($fehlt -join ', ') } else { 'auf Wunsch' })) ..."
  Push-Location $code
  try { & mvn -q -B package -DskipTests; if ($LASTEXITCODE -ne 0) { throw 'mvn package fehlgeschlagen' } } finally { Pop-Location }
}

# --- 1. MySQL und ActiveMQ ----------------------------------------------------
Write-Host '1. MySQL und ActiveMQ'
docker start team2-mysql activemq | Out-Null
if ($LASTEXITCODE -ne 0) { throw 'Docker-Container team2-mysql/activemq nicht gestartet. Läuft Docker Desktop?' }
$ok = (Wait-Port 3306 'MySQL') -and (Wait-Port 61616 'ActiveMQ JMS') -and (Wait-Port 8161 'ActiveMQ Konsole')
if (-not $ok) { exit 1 }

# --- 2. CIB seven -------------------------------------------------------------
Write-Host '2. CIB seven'
if (-not (Test-Port 8080)) {
  Start-Process cmd.exe -WindowStyle Hidden -WorkingDirectory "$Werkzeuge\cibseven-run" `
    -ArgumentList "/c internal\run.bat start > `"$logs\cibseven.log`" 2>&1 <nul"
}
if (-not (Wait-Port 8080 'CIB seven' 180)) { exit 1 }
# Die REST-API ist erst etwas nach dem Port bereit
for ($i = 0; $i -lt 30; $i++) { try { Invoke-RestMethod "$rest/engine" | Out-Null; break } catch { Start-Sleep 2 } }

# --- 3. Quarkus-Module --------------------------------------------------------
Write-Host '3. Module'
foreach ($m in $module.Keys) { Start-Modul $m }
$alleOk = $true
foreach ($m in $module.Keys) {
  $ergebnis = if ($module[$m] -gt 0) { Wait-Port $module[$m] $m 90 } else { Wait-Camel $m }
  $alleOk = $alleOk -and $ergebnis
}

# --- 4. Deploy ----------------------------------------------------------------
Write-Host '4. Deploy prozesse/team2'
$dateien = Get-ChildItem "$repo\prozesse\team2" -File | Where-Object { $_.Extension -in '.bpmn', '.dmn', '.js' }
$argumente = @('-s', '-S', '-X', 'POST', "$rest/deployment/create", '-F', 'deployment-name=team2', '-F', 'enable-duplicate-filtering=true')
foreach ($d in $dateien) { $argumente += @('-F', "$($d.Name)=@$($d.FullName)") }
$antwort = & curl.exe @argumente
if ($LASTEXITCODE -ne 0 -or $antwort -match '"type"\s*:\s*"\w*Exception"') {
  Write-Host "  FEHLER Deploy: $antwort" -ForegroundColor Red; $alleOk = $false
} else {
  $p = (Invoke-RestMethod "$rest/process-definition/count?latestVersion=true").count
  $e = (Invoke-RestMethod "$rest/decision-definition/count?latestVersion=true").count
  Write-Host "  OK     $($dateien.Count) Dateien deployt (Engine kennt $p Prozesse, $e Entscheidungen)"
}

Write-Host ''
if ($alleOk) {
  Write-Host 'Alles läuft. Cockpit: http://localhost:8080 (demo/demo), ActiveMQ: http://localhost:8161' -ForegroundColor Green
} else {
  Write-Host "Nicht alles läuft, siehe Logs in $logs" -ForegroundColor Yellow; exit 1
}
