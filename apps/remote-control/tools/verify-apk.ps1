param(
    [Parameter(Mandatory=$true)][string]$Apk,
    [string]$SdkRoot
)
$ErrorActionPreference = 'Stop'
$apkPath = (Resolve-Path -LiteralPath $Apk).Path
if (-not $SdkRoot) {
    if ($env:ANDROID_SDK_ROOT) { $SdkRoot = $env:ANDROID_SDK_ROOT }
    elseif ($env:ANDROID_HOME) { $SdkRoot = $env:ANDROID_HOME }
    else { $SdkRoot = Join-Path $env:LOCALAPPDATA 'Android\Sdk' }
}
$tools = Get-ChildItem -LiteralPath (Join-Path $SdkRoot 'build-tools') -Directory |
    Where-Object { (Test-Path (Join-Path $_.FullName 'aapt.exe')) -and (Test-Path (Join-Path $_.FullName 'apksigner.bat')) } |
    Sort-Object { try { [version]$_.Name } catch { [version]'0.0' } } -Descending |
    Select-Object -First 1
if (-not $tools) { throw 'Install Android SDK Build-Tools first.' }
$aapt = Join-Path $tools.FullName 'aapt.exe'
$signer = Join-Path $tools.FullName 'apksigner.bat'
$manifest = & $aapt dump badging $apkPath 2>&1
if ($LASTEXITCODE -ne 0) { throw 'aapt could not read APK.' }
$pkg = ($manifest | Where-Object { $_ -match '^package:' } | Select-Object -First 1)
if ($pkg -notmatch "name='com\.geo\.remotecontrol'" -or $pkg -notmatch "versionCode='8'" -or $pkg -notmatch "versionName='1\.2\.5'") { throw "Unexpected package/version: $pkg" }
$all = & $aapt dump permissions $apkPath 2>&1
if ($LASTEXITCODE -ne 0) { throw 'Could not read APK permissions.' }
$expected=@('android.permission.INTERNET','android.permission.FOREGROUND_SERVICE','android.permission.FOREGROUND_SERVICE_MEDIA_PROJECTION','android.permission.POST_NOTIFICATIONS','android.permission.CAMERA','android.permission.ACCESS_NETWORK_STATE')
$found = @($all | ForEach-Object { if ($_ -match "uses-permission(?:-sdk-23)?: name='([^']+)'") { $Matches[1] } })
$found = @($found | Where-Object { $_ -ne "com.geo.remotecontrol.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION" })
$diff = Compare-Object ($expected | Sort-Object) ($found | Sort-Object -Unique)
if ($diff) { $diff | Format-Table; throw 'Unexpected permissions in APK; do not distribute.' }
$xml = & $aapt dump xmltree $apkPath AndroidManifest.xml 2>&1
if ($LASTEXITCODE -ne 0) { throw 'Could not read binary manifest.' }
if (($xml -join "`n") -match 'BIND_NOTIFICATION_LISTENER_SERVICE|REQUEST_INSTALL_PACKAGES|SYSTEM_ALERT_WINDOW') { throw 'Unexpected privileged component in APK; do not distribute.' }
if (($xml -join "`n") -notmatch 'BIND_ACCESSIBILITY_SERVICE' -or ($xml -join "`n") -notmatch 'ControlService') { throw 'Expected protected accessibility component missing.' }
if (($xml -join "`n") -notmatch "PairingFileProvider" -or ($xml -join "`n") -notmatch "QrScanActivity") { throw "Expected QR components missing." }
& $signer verify --verbose --print-certs $apkPath
if ($LASTEXITCODE -ne 0) { throw 'APK signature verification failed.' }
Write-Host "PASS: expected package, version, minimal permissions, and APK signature."
Write-Host 'This local inspection is not a Play Protect verdict or approval. Keep Play Protect enabled.'
