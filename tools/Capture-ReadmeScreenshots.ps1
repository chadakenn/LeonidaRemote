param(
    [Parameter(Mandatory = $true)] [string] $ApkPath,
    [Parameter(Mandatory = $true)] [string] $OutputDirectory,
    [string] $DeviceSerial,
    [int] $WaitSeconds = 20,
    [string] $OriginalZipPath,
    [switch] $SeedSyntheticData,
    [string[]] $OnlyScreens
)

$ErrorActionPreference = 'Stop'
$apk = (Resolve-Path -LiteralPath $ApkPath).Path
$out = [System.IO.Path]::GetFullPath($OutputDirectory)
$sdk = $env:ANDROID_SDK_ROOT
if (-not $sdk) { $sdk = $env:ANDROID_HOME }
if (-not $sdk) { $sdk = Join-Path $env:LOCALAPPDATA 'Android\Sdk' }
$adb = if (Get-Command adb -ErrorAction SilentlyContinue) { (Get-Command adb).Source } else { Join-Path $sdk 'platform-tools\adb.exe' }
$aapt = Get-ChildItem (Join-Path $sdk 'build-tools') -Filter aapt.exe -Recurse -ErrorAction SilentlyContinue |
    Sort-Object FullName -Descending | Select-Object -First 1 -ExpandProperty FullName
if (-not (Test-Path -LiteralPath $adb)) { throw "adb not found: $adb" }
if (-not $aapt) { throw 'Android build-tools aapt.exe was not found.' }
$badging = & $aapt dump badging $apk
if ($LASTEXITCODE -ne 0) { throw 'Could not inspect the APK package.' }
$package = [regex]::Match(($badging -join "`n"), "package: name='([^']+)'").Groups[1].Value
if (-not $package.EndsWith('.ps5test')) { throw "Expected a private ps5test APK; found '$package'." }

$devices = @(& $adb devices | Select-Object -Skip 1 | Where-Object { $_ -match '\S+\s+device$' } |
    ForEach-Object { ($_ -split '\s+')[0] })
if (-not $DeviceSerial) {
    if ($devices.Count -eq 0) { throw 'No ready Android emulator/device found.' }
    if ($devices.Count -gt 1) { throw 'More than one device is ready; pass -DeviceSerial explicitly.' }
    $DeviceSerial = $devices[0]
}
if ($DeviceSerial -notin $devices) { throw "Device '$DeviceSerial' is not ready." }
$adbArgs = @('-s', $DeviceSerial)
$tmpXml = Join-Path $env:TEMP 'leonidaremote-screenshot-ui.xml'
$deviceXml = '/sdcard/leonidaremote-screenshot-ui.xml'
$results = [System.Collections.Generic.List[object]]::new()

function Invoke-Adb([string[]] $Arguments) {
    & $script:adb @script:adbArgs @Arguments
    if ($LASTEXITCODE -ne 0) { throw "adb failed: $($Arguments -join ' ')" }
}

function Get-UiNodes {
    for ($attempt = 0; $attempt -lt 3; $attempt++) {
        & $script:adb @script:adbArgs shell uiautomator dump --compressed $script:deviceXml | Out-Null
        if ($LASTEXITCODE -eq 0) {
            & $script:adb @script:adbArgs pull $script:deviceXml $script:tmpXml | Out-Null
            if ($LASTEXITCODE -eq 0 -and (Test-Path $script:tmpXml)) {
                try {
                    $doc = [System.Xml.XmlDocument]::new()
                    $doc.Load($script:tmpXml)
                    return @($doc.SelectNodes('//node'))
                } catch { }
            }
        }
        Start-Sleep -Milliseconds 500
    }
    return @()
}

function Test-UiText([string] $Pattern) {
    $nodes = Get-UiNodes
    return [bool]($nodes | Where-Object {
        $_.GetAttribute('text') -match $Pattern -or $_.GetAttribute('content-desc') -match $Pattern
    } | Select-Object -First 1)
}

function Wait-UiText([string] $Pattern) {
    $until = (Get-Date).AddSeconds($script:WaitSeconds)
    do {
        if (Test-UiText $Pattern) { return $true }
        Start-Sleep -Milliseconds 500
    } while ((Get-Date) -lt $until)
    return $false
}

function Tap-UiText([string] $Pattern) {
    for ($swipe = 0; $swipe -lt 6; $swipe++) {
        $nodes = Get-UiNodes
        $node = $nodes | Where-Object {
            $_.GetAttribute('text') -match $Pattern -or $_.GetAttribute('content-desc') -match $Pattern
        } | Where-Object {
            $bounds = [regex]::Match($_.GetAttribute('bounds'), '\[(\d+),(\d+)\]\[(\d+),(\d+)\]')
            $bounds.Success -and [int]$bounds.Groups[2].Value -lt 2700
        } | Select-Object -First 1
        if ($node) {
            $match = [regex]::Match($node.GetAttribute('bounds'), '\[(\d+),(\d+)\]\[(\d+),(\d+)\]')
            if (-not $match.Success) { return $false }
            $x = [int](([int]$match.Groups[1].Value + [int]$match.Groups[3].Value) / 2)
            $y = [int](([int]$match.Groups[2].Value + [int]$match.Groups[4].Value) / 2)
            Invoke-Adb @('shell','input','tap',"$x","$y") | Out-Null
            Start-Sleep -Milliseconds 700
            return $true
        }
        Invoke-Adb @('shell','input','swipe','700','2350','700','1050','350') | Out-Null
        Start-Sleep -Milliseconds 300
    }
    return $false
}

function Tap-Tab([string] $Name) {
    $nodes = Get-UiNodes
    $node = $nodes | Where-Object { $_.GetAttribute('text') -eq $Name } | Select-Object -Last 1
    if (-not $node) { return $false }
    $match = [regex]::Match($node.GetAttribute('bounds'), '\[(\d+),(\d+)\]\[(\d+),(\d+)\]')
    if (-not $match.Success) { return $false }
    $x = [int](([int]$match.Groups[1].Value + [int]$match.Groups[3].Value) / 2)
    $y = [int](([int]$match.Groups[2].Value + [int]$match.Groups[4].Value) / 2)
    Invoke-Adb @('shell','input','tap',"$x","$y") | Out-Null
    Start-Sleep -Milliseconds 700
    return $true
}

function Go-Tab([string] $Name) {
    if (-not (Tap-UiText "^$([regex]::Escape($Name))$")) { return $false }
    return Wait-UiText "^$([regex]::Escape($Name))$"
}

function Capture([string] $Name, [string] $Expected, [string[]] $Route) {
    try {
        Invoke-Adb @('shell','monkey','-p',$script:package,'1') | Out-Null
        if (-not (Wait-UiText '^Setup$')) { throw 'App did not return to the foreground.' }
        if (-not (Tap-Tab 'Setup')) { throw 'could not return to the Setup tab' }
        foreach ($step in $Route) {
            if ($step.StartsWith('tab:')) {
                $target = $step.Substring(4)
                if (-not (Tap-Tab $target)) { throw "tab not found: $target" }
            } elseif (-not (Tap-UiText $step)) { throw "selector not found: $step" }
        }
        if ($Name -eq 'viceonline-qr-invitation') {
            if (-not (Tap-UiText 'Session ID or invitation link')) { throw 'session ID field was not found' }
            Invoke-Adb @('shell','input','text','424242') | Out-Null
            Invoke-Adb @('shell','input','keyevent','4') | Out-Null
            Start-Sleep -Milliseconds 500
            if (-not (Tap-UiText '^Show invitation QR$')) { throw 'QR invitation action was not found' }
            Start-Sleep -Seconds 1
        }
        if (-not (Wait-UiText $Expected)) { throw "screen text not found: $Expected" }
        # Let Compose finish drawing and refuse captures with a keyboard or transient progress UI.
        Start-Sleep -Milliseconds 500
        $nodes = Get-UiNodes
        $texts = @($nodes | ForEach-Object { $_.GetAttribute('text') })
        if ($texts -match '^(Loading…|Loading\.\.\.|Scanning…|Validating…|Importing…)$') {
            throw 'screen still contains a loading/progress label'
        }
        if ($texts -match '^(Done|Go|Next)$' -and $texts -match '^(Session ID or invitation link)$') {
            throw 'keyboard is visible; dismiss it before capture'
        }
        $remote = '/sdcard/leonidaremote-readme-capture.png'
        Invoke-Adb @('shell','screencap','-p',$remote) | Out-Null
        $png = Join-Path $script:out ($Name + '.png')
        Invoke-Adb @('pull',$remote,$png) | Out-Null
        $image = [System.Drawing.Image]::FromFile($png)
        try {
            $jpegCodec = [System.Drawing.Imaging.ImageCodecInfo]::GetImageEncoders() | Where-Object MimeType -eq 'image/jpeg' | Select-Object -First 1
            $encoder = [System.Drawing.Imaging.Encoder]::Quality
            $parameters = [System.Drawing.Imaging.EncoderParameters]::new(1)
            $parameters.Param[0] = [System.Drawing.Imaging.EncoderParameter]::new($encoder, [long]88)
            $image.Save((Join-Path $script:out ($Name + '.jpg')), $jpegCodec, $parameters)
            $size = $image.Size
        } finally { $image.Dispose(); Remove-Item -LiteralPath $png -Force }
        $results.Add([pscustomobject]@{ screenshot = "$Name.jpg"; result = 'captured'; resolution = "$($size.Width)x$($size.Height)" })
    } catch {
        $results.Add([pscustomobject]@{ screenshot = "$Name.jpg"; result = 'failed'; reason = $_.Exception.Message })
    }
}

New-Item -ItemType Directory -Path $out -Force | Out-Null
Invoke-Adb @('install','-r',$apk) | Out-Null
Invoke-Adb @('shell','monkey','-p',$package,'1') | Out-Null
if (-not (Wait-UiText '^Setup$')) { throw 'App did not reach its main screen.' }

if ($OriginalZipPath) {
    $original = (Resolve-Path -LiteralPath $OriginalZipPath).Path
    $deviceOriginalPath = "/sdcard/Download/LeonidaRemoteImport-$([guid]::NewGuid().ToString('N')).zip"
    $deviceOriginalName = [IO.Path]::GetFileName($deviceOriginalPath)
    Invoke-Adb @('push',$original,$deviceOriginalPath) | Out-Null
    Invoke-Adb @('shell','am','broadcast','-a','android.intent.action.MEDIA_SCANNER_SCAN_FILE','-d',"file://$deviceOriginalPath") | Out-Null
    if (-not (Tap-Tab 'Setup') -or -not (Tap-UiText '^Import original ZIP or ELF$')) { throw 'Could not open the original importer.' }
    if (-not (Tap-UiText ([regex]::Escape($deviceOriginalName)))) { throw 'Original ZIP was copied but is not selectable in the document picker.' }
    if (Wait-UiText '^(OPEN|Open|SAVE|Save)$') { [void](Tap-UiText '^(OPEN|Open|SAVE|Save)$') }
    if (-not (Wait-UiText '^Imported:')) { throw 'Original ZIP import did not finish.' }
    Invoke-Adb @('shell','rm','-f',$deviceOriginalPath) | Out-Null
}

if ($SeedSyntheticData) {
    if (-not (Tap-Tab 'Mods') -or -not (Tap-UiText '^Community Studio$')) { throw 'Could not open Community Studio to seed the synthetic example.' }
    if (Test-UiText '^Preview$') {
        Write-Output 'Community data already exists; keeping existing app data.'
    } else {
    $fixture = Join-Path $env:TEMP 'leonidaremote-demo-community.xml'
    [System.IO.File]::WriteAllText($fixture, '<Favorites name="Synthetic Demo Favorites" author="LeonidaRemote Demo"><Model hash="1"/></Favorites>', [System.Text.UTF8Encoding]::new($false))
    $deviceFixturePath = "/sdcard/Download/LeonidaRemoteDemo-$([guid]::NewGuid().ToString('N')).xml"
    Invoke-Adb @('push',$fixture,$deviceFixturePath) | Out-Null
    Invoke-Adb @('shell','am','broadcast','-a','android.intent.action.MEDIA_SCANNER_SCAN_FILE','-d',"file://$deviceFixturePath") | Out-Null
    if (-not (Tap-UiText '^Import XML$')) { throw 'Community XML import action was not found.' }
    if (-not (Tap-UiText ([regex]::Escape([IO.Path]::GetFileName($deviceFixturePath))))) { throw 'Synthetic XML is copied but not visible in the document picker.' }
    if (Wait-UiText '^(OPEN|Open|SAVE|Save)$') { [void](Tap-UiText '^(OPEN|Open|SAVE|Save)$') }
    if (-not (Wait-UiText 'Synthetic Demo Favorites')) { throw 'Synthetic XML import did not complete.' }
    }
}

$plan = @(
    @{ n='dashboard'; e='^Dashboard$'; r=@('tab:Dashboard') },
    @{ n='setup'; e='^Install Leonida$'; r=@('tab:Setup') },
    @{ n='universal-installer'; e='^Choose release ZIP$'; r=@('tab:Setup','^Install from ZIP$') },
    @{ n='payload-manager'; e='^Payloads$'; r=@('tab:Payloads') },
    @{ n='mods-hub'; e='^Favorites'; r=@('tab:Mods') },
    @{ n='universal-favorites'; e='^Favorites$'; r=@('tab:Mods','Favorites') },
    @{ n='vehicle-customization'; e='^Vehicle'; r=@('tab:Mods','Vehicle') },
    @{ n='character-browser'; e='^Characters$|Search characters'; r=@('tab:Mods','^Characters$') },
    @{ n='wardrobe-garments'; e='^Garments$|Search garments'; r=@('tab:Mods','^Garments$') },
    @{ n='wardrobe-outfits'; e='^Ready outfits$|Search ready outfits'; r=@('tab:Mods','^Ready outfits$') },
    @{ n='animation-studio'; e='^Animations$|Search animations'; r=@('tab:Mods','^Animations$') },
    @{ n='ipl-interiors'; e='IPLs & interiors|Search IPLs'; r=@('tab:Mods','^IPLs and interiors$') },
    @{ n='viceonline-hub'; e='^ViceOnline$'; r=@('tab:Online') },
    @{ n='viceonline-host'; e='Create the private session|^Host a session$'; r=@('tab:Online','^Host a session$') },
    @{ n='viceonline-join'; e='Session ID or invitation link'; r=@('tab:Online','^Join a friend$') },
    @{ n='viceonline-qr-invitation'; e='Private invitation QR'; r=@('tab:Online','^Host a session$') },
    @{ n='community-studio'; e='Import XML|Community Studio'; r=@('tab:Mods','^Community Studio$') },
    @{ n='community-xml-preview'; e='SHA-256|original destination'; r=@('tab:Mods','^Community Studio$','^Preview$') },
    @{ n='compatibility-updates'; e='Compatibility pack|^Updates$'; r=@('tab:Updates') }
)

if ($OnlyScreens) {
    $unknown = @($OnlyScreens | Where-Object { $_ -notin $plan.n })
    if ($unknown.Count -gt 0) { throw "Unknown screen name(s): $($unknown -join ', ')" }
    $plan = @($plan | Where-Object { $_.n -in $OnlyScreens })
}
foreach ($item in $plan) { Capture $item.n $item.e $item.r }
$results | ConvertTo-Json -Depth 4 | Set-Content -LiteralPath (Join-Path $out 'capture-results.json') -Encoding UTF8
$failed = @($results | Where-Object result -ne 'captured')
$results | Format-Table -AutoSize | Out-String | Write-Output
if ($failed.Count -gt 0) { exit 1 }
