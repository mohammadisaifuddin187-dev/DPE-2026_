# Verantwortlich: Mohammed (T2-33 Startskript für die Demo)
#
# Stoppt, was team2_start.ps1 gestartet hat: die fünf Quarkus-Module, CIB seven und die Container team2-mysql und activemq.
# Andere Java-Programme auf dem Rechner bleiben unberührt.
# Aufruf: .\werkzeuge\start\team2_stop.ps1  (-Werkzeuge <Pfad> wie beim Start)

param([string]$Werkzeuge)
$repo = (Resolve-Path "$PSScriptRoot\..\..").Path
if (-not $Werkzeuge) {
  $kandidaten = @($env:DPE_WERKZEUGE, "$env:USERPROFILE\Documents\DPE-Werkzeuge", "$env:USERPROFILE\Documents\Master\DPE\Werkzeuge")
  $Werkzeuge = $kandidaten | Where-Object { $_ -and (Test-Path "$_\cibseven-run") } | Select-Object -First 1
}

$java = Get-CimInstance Win32_Process -Filter "Name='java.exe'" | Where-Object {
  $_.CommandLine -like "*$repo\code\team2*quarkus-run.jar*" -or
  $_.CommandLine -match '(prozesslogik|benachrichtigung|persistenz|integration|eventing)\\target\\quarkus-app' -or
  ($Werkzeuge -and $_.CommandLine -like "*$Werkzeuge\cibseven-run*")
}
foreach ($p in $java) { Stop-Process -Id $p.ProcessId -Force; Write-Host "gestoppt: Java-Prozess $($p.ProcessId)" }

docker stop activemq team2-mysql | Out-Null
Write-Host 'gestoppt: Container activemq und team2-mysql'
