param(
    [Parameter(Mandatory = $true)][string]$Method,
    [string]$Package = "com.dotroid.ee.integrationlab",
    [string[]]$Extra = @(),
    [string]$Serial = "HE8558H000567",
    [string]$EvidenceDir = "D:\iips\dotroidEeApp\docs\e2e-final-r2\evidence"
)
New-Item -ItemType Directory -Force $EvidenceDir | Out-Null
$suffix = if ($Package -ne "com.dotroid.ee.integrationlab") { "_" + ($Package -split "\.")[-1] } else { "" }
$raw = Join-Path $env:TEMP "r2_stream_$Method$suffix.txt"
adb -s $Serial logcat -c
$stream = Start-Process -FilePath adb -ArgumentList @("-s", $Serial, "logcat", "-v", "time") -RedirectStandardOutput $raw -NoNewWindow -PassThru
Start-Sleep -Seconds 1
$argList = @("-s", $Serial, "shell", "am", "instrument", "-w", "-r") + $Extra + @("-e", "class", "com.dotroid.ee.integrationlab.R2QualificationTest#$Method", "$Package.test/androidx.test.runner.AndroidJUnitRunner")
$inst = & adb @argList 2>&1
Start-Sleep -Seconds 2
Stop-Process -Id $stream.Id -Force -ErrorAction SilentlyContinue
Start-Sleep -Milliseconds 500
$log = Get-Content $raw
Remove-Item -LiteralPath $raw -Force -ErrorAction SilentlyContinue
$r2 = $log | Select-String "EE_R2" | ForEach-Object Line
$side = $log | Select-String "AdapterConnector|TopwiseBindSvc|TopwiseHal|TopwiseDeviceSvc|TopwiseAdapterSession|TopwiseAdapterApp|TopwiseIccReader|TopwiseRfCardReader|TopwiseMag|EeEntry|EntrySession|PayActivity|SettingsActivity|UpdatesActivity|PaymentHost|ConfigurationHost|EeHostService|lowmemorykiller: Killing '.*dotroid" | Select-String -NotMatch "iips.dotroid|NetworkRequest|TopTMS|topwise.mqtt|imei|macAddress" | ForEach-Object { $_.Line -replace "\b\d{12,19}\b", "[REDACTED_DIGITS]" }
$file = Join-Path $EvidenceDir "R2_$Method$suffix.log"
@("# $Method package=$Package $(Get-Date -Format o)", "## instrumentation") + ($inst | Select-String "OK \(|FAILURES|Tests run|INSTRUMENTATION_CODE|AssertionError|Exception" | ForEach-Object Line) + @("## EE_R2") + $r2 + @("## App B / adapter") + $side | Set-Content $file
($inst | Select-String "OK \(|FAILURES|Tests run|AssertionError|Exception:" | Select-Object -First 6 | ForEach-Object Line)
$r2 | ForEach-Object { ($_ -replace "^.*EE_R2\s*\(\s*\d+\):\s*", "") }
