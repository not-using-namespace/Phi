param(
    [string]$ProjectRoot = $PSScriptRoot,
    [string]$Media3Version = "1.4.1"
)

$ErrorActionPreference = "Stop"

$libsDir = Join-Path $ProjectRoot "android\libs"
$tmpDir = Join-Path $ProjectRoot "android\build\media3_tmp"
New-Item -ItemType Directory -Force $libsDir, $tmpDir | Out-Null

$googleMaven = "https://dl.google.com/dl/android/maven2"
$mavenCentral = "https://repo1.maven.org/maven2"

$artifacts = @(
    @{ repo = $googleMaven; group = "androidx/media3"; name = "media3-common"; ver = $Media3Version; ext = "aar" },
    @{ repo = $googleMaven; group = "androidx/media3"; name = "media3-container"; ver = $Media3Version; ext = "aar" },
    @{ repo = $googleMaven; group = "androidx/media3"; name = "media3-database"; ver = $Media3Version; ext = "aar" },
    @{ repo = $googleMaven; group = "androidx/media3"; name = "media3-datasource"; ver = $Media3Version; ext = "aar" },
    @{ repo = $googleMaven; group = "androidx/media3"; name = "media3-decoder"; ver = $Media3Version; ext = "aar" },
    @{ repo = $googleMaven; group = "androidx/media3"; name = "media3-exoplayer"; ver = $Media3Version; ext = "aar" },
    @{ repo = $googleMaven; group = "androidx/media3"; name = "media3-exoplayer-hls"; ver = $Media3Version; ext = "aar" },
    @{ repo = $googleMaven; group = "androidx/media3"; name = "media3-extractor"; ver = $Media3Version; ext = "aar" },
    @{ repo = $googleMaven; group = "androidx/annotation"; name = "annotation-jvm"; ver = "1.8.0"; ext = "jar" },
    @{ repo = $googleMaven; group = "androidx/collection"; name = "collection-jvm"; ver = "1.4.2"; ext = "jar" },
    @{ repo = $googleMaven; group = "androidx/core"; name = "core"; ver = "1.13.1"; ext = "aar" },
    @{ repo = $googleMaven; group = "androidx/exifinterface"; name = "exifinterface"; ver = "1.3.7"; ext = "aar" },
    @{ repo = $googleMaven; group = "androidx/lifecycle"; name = "lifecycle-common"; ver = "2.6.2"; ext = "jar" },
    @{ repo = $googleMaven; group = "androidx/lifecycle"; name = "lifecycle-runtime"; ver = "2.6.2"; ext = "aar" },
    @{ repo = $googleMaven; group = "androidx/arch/core"; name = "core-common"; ver = "2.2.0"; ext = "jar" },
    @{ repo = $googleMaven; group = "androidx/concurrent"; name = "concurrent-futures"; ver = "1.1.0"; ext = "jar" },
    @{ repo = $googleMaven; group = "androidx/versionedparcelable"; name = "versionedparcelable"; ver = "1.1.1"; ext = "aar" },
    @{ repo = $mavenCentral; group = "com/google/guava"; name = "guava"; ver = "33.2.1-android"; ext = "jar" },
    @{ repo = $mavenCentral; group = "com/google/guava"; name = "failureaccess"; ver = "1.0.2"; ext = "jar" },
    @{ repo = $mavenCentral; group = "org/jetbrains/kotlin"; name = "kotlin-stdlib"; ver = "1.9.24"; ext = "jar" },
    @{ repo = $mavenCentral; group = "org/jetbrains/kotlinx"; name = "kotlinx-coroutines-core-jvm"; ver = "1.7.3"; ext = "jar" },
    @{ repo = $mavenCentral; group = "org/jetbrains/kotlinx"; name = "kotlinx-coroutines-android"; ver = "1.7.3"; ext = "jar" }
)

Add-Type -AssemblyName System.IO.Compression
Add-Type -AssemblyName System.IO.Compression.FileSystem

foreach ($a in $artifacts) {
    $fileName = "$($a.name)-$($a.ver).$($a.ext)"
    $outJar = Join-Path $libsDir "$($a.name)-$($a.ver).jar"
    if (Test-Path $outJar) {
        Write-Host "[skip] $($a.name)-$($a.ver).jar already present"
        continue
    }
    $url = "$($a.repo)/$($a.group)/$($a.name)/$($a.ver)/$fileName"
    $dlPath = Join-Path $tmpDir $fileName
    Write-Host "[get ] $url"
    & curl.exe -fsSL -o $dlPath $url
    if ($LASTEXITCODE -ne 0) { throw "Failed to download $url" }

    if ($a.ext -eq "aar") {
        $zip = [System.IO.Compression.ZipFile]::OpenRead($dlPath)
        try {
            $entry = $zip.GetEntry("classes.jar")
            if (-not $entry) { throw "No classes.jar inside $fileName" }
            [System.IO.Compression.ZipFileExtensions]::ExtractToFile($entry, $outJar, $true)
        } finally {
            $zip.Dispose()
        }
        Write-Host "[aar ] Extracted classes.jar -> $(Split-Path -Leaf $outJar) ($([math]::Round((Get-Item $outJar).Length / 1KB, 1)) KB)"
    } else {
        Move-Item -Force $dlPath $outJar
        Write-Host "[jar ] Saved $(Split-Path -Leaf $outJar) ($([math]::Round((Get-Item $outJar).Length / 1KB, 1)) KB)"
    }
}

Remove-Item -Recurse -Force $tmpDir -ErrorAction SilentlyContinue

$totalMB = [math]::Round(((Get-ChildItem $libsDir -Filter *.jar | Measure-Object -Property Length -Sum).Sum / 1MB), 2)
Write-Host "Done! Downloaded Media3 $Media3Version + runtime deps to android\libs ($totalMB MB total)."
Get-ChildItem $libsDir -Filter *.jar | Select-Object Name, @{n='KB';e={[math]::Round($_.Length/1KB,1)}} | Format-Table -AutoSize
