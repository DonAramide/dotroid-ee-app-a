param(
    [Parameter(Mandatory = $true)][string]$Method,
    [string]$Package = "com.dotroid.ee.integrationlab",
    [string[]]$Extra = @(),
    [string]$Serial = "HE8558H000567",
    [string]$EvidenceDir = "D:\iips\dotroidEeApp\docs\e2e-final-r2\evidence"
)
New-Item -ItemType Directory -Force $EvidenceDir | Out-Null
adb -s $Serial logcat -c
$argList = @("-s", $Serial, "shell", "am", "instrument", "-w", "-r") + $Extra + @("-e", "class", "com.dotroid.ee.integrationlab.R2QualificationTest#$Method", "$Package.test/androidx.test.runner.AndroidJUnitRunner")
$inst = & adb @argList 2>&1
Start-Sleep -Seconds 2
$log = adb -s $Serial logcat -d -v time
$r2 = $log | Select-String "EE_R2" | ForEach-Object Line
$side = $log | Select-String "AdapterConnector|TopwiseBindSvc|TopwiseHal|TopwiseDeviceSvc|TopwiseAdapterSession|PayActivity|SettingsActivity|UpdatesActivity|PaymentHost|ConfigurationHost|EeHostService|lowmemorykiller: Killing '.*dotroid" | Select-String -NotMatch "iips.dotroid" | ForEach-Object Line
$suffix = if ($Package -ne "com.dotroid.ee.integrationlab") { "_" + ($Package -split "\.")[-1] } else { "" }
$file = Join-Path $EvidenceDir "R2_$Method$suffix.log"
@("# $Method package=$Package $(Get-Date -Format o)", "## instrumentation") + ($inst | Select-String "OK \(|FAILURES|Tests run|INSTRUMENTATION_CODE|AssertionError|Exception" | ForEach-Object Line) + @("## EE_R2") + $r2 + @("## App B / adapter") + $side | Set-Content $file
($inst | Select-String "OK \(|FAILURES|Tests run|AssertionError|Exception:" | Select-Object -First 6 | ForEach-Object Line)
$r2 | ForEach-Object { ($_ -replace "^.*EE_R2\s*\(\s*\d+\):\s*", "") }
