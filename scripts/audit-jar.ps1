# Audit JAR Script for Artisan Brewing Plugin
# Checks for bundled third-party libraries and server internal references

$ErrorActionPreference = "Stop"
$RepoRoot = Split-Path -Parent $PSScriptRoot
$IsWindowsHost = ($env:OS -eq "Windows_NT")
$PluginJars = Get-ChildItem -Path (Join-Path $RepoRoot "build/libs/*.jar") -Filter "artisan-brewing*.jar" -ErrorAction SilentlyContinue | Sort-Object LastWriteTime -Descending

if (-not $PluginJars) {
    Write-Host "Building plugin jar..."
    Push-Location $RepoRoot
    if ($IsWindowsHost) { & .\gradlew.bat build } else { & ./gradlew build }
    Pop-Location
    $PluginJars = Get-ChildItem -Path (Join-Path $RepoRoot "build/libs/*.jar") -Filter "artisan-brewing*.jar" -ErrorAction SilentlyContinue | Sort-Object LastWriteTime -Descending
}

if (-not $PluginJars) {
    Write-Error "No plugin jar found in build/libs"
    exit 1
}

$JarPath = $PluginJars[0].FullName
Write-Host "Auditing jar: $JarPath"

# The jar is unpacked with the .NET zip API, so the script needs no external
# tool and runs the same way on Windows PowerShell 5.1 and on Linux PowerShell 7.
if (-not ("System.IO.Compression.ZipFile" -as [type])) {
    Add-Type -AssemblyName System.IO.Compression.FileSystem
}
$TempDir = Join-Path ([System.IO.Path]::GetTempPath()) "artisan-jar-audit-$(Get-Random)"

try {
    # Extract jar
    Write-Host "Extracting jar..."
    [System.IO.Compression.ZipFile]::ExtractToDirectory($JarPath, $TempDir)

    # Path of a file inside the jar, relative to the extraction folder and always
    # separated with forward slashes, on every platform.
    function Get-JarPath($file) {
        return $file.FullName.Substring($TempDir.Length).TrimStart([char[]]@('\', '/')).Replace('\', '/')
    }

    $AllFiles = Get-ChildItem -Path $TempDir -Recurse -File

    # Test 1: Check for bundled third-party libraries
    Write-Host "`n=== Test 1: Bundled third-party libraries ==="
    $ForbiddenPrefixes = @("net/kyori/", "com/google/gson/", "org/bukkit/", "io/papermc/")
    $ForbiddenFiles = @()

    foreach ($prefix in $ForbiddenPrefixes) {
        $files = $AllFiles | Where-Object { (Get-JarPath $_) -like "$prefix*" }
        if ($files) {
            $ForbiddenFiles += $files | ForEach-Object { Get-JarPath $_ }
        }
    }

    $EntryCount = $AllFiles.Count
    Write-Host "Entry count: $EntryCount"

    if ($ForbiddenFiles.Count -gt 0) {
        Write-Host "FAIL: Found bundled third-party library files:"
        foreach ($f in $ForbiddenFiles) { Write-Host "  $f" }
    } else {
        Write-Host "PASS: No bundled third-party libraries found"
    }

    # Test 2: Check for server internal references in class files
    Write-Host "`n=== Test 2: Server internal package references ==="
    $ClassFiles = $AllFiles | Where-Object { $_.Extension -eq ".class" }
    $InternalRefs = @()

    foreach ($classFile in $ClassFiles) {
        $bytes = [System.IO.File]::ReadAllBytes($classFile.FullName)
        $utf8String = [System.Text.Encoding]::UTF8.GetString($bytes)
        if ($utf8String -match "net/minecraft") {
            $InternalRefs += $classFile.Name
        }
    }

    if ($InternalRefs.Count -gt 0) {
        Write-Host "FAIL: Found server internal references in class files:"
        foreach ($f in $InternalRefs) { Write-Host "  $f" }
    } else {
        Write-Host "PASS: No server internal package references found"
    }

    # Test 3: List plugin packages and resources
    Write-Host "`n=== Test 3: Plugin packages and resources ==="
    $PluginPackageFiles = $AllFiles | Where-Object { (Get-JarPath $_) -like "com/server/brewing/*" }
    $PluginPackages = $PluginPackageFiles | ForEach-Object { $_.Directory.Name } | Sort-Object -Unique

    Write-Host "Plugin packages found:"
    foreach ($pkg in $PluginPackages) { Write-Host "  $pkg" }

    $ResourceFiles = @("plugin.yml", "config.yml", "messages.yml", "recipes.yml", "vessels.yml", "preparations.yml")
    Write-Host "`nResource files:"
    $FoundResources = @()
    foreach ($res in $ResourceFiles) {
        $found = $AllFiles | Where-Object { $_.Name -eq $res }
        if ($found) {
            Write-Host "  $res (found)"
            $FoundResources += $res
        } else {
            Write-Host "  $res (not found)"
        }
    }

    # Summary
    Write-Host "`n=== AUDIT SUMMARY ==="
    Write-Host "Entry count: $EntryCount"
    Write-Host "Forbidden libraries: $($ForbiddenFiles.Count)"
    Write-Host "Internal references: $($InternalRefs.Count)"
    Write-Host "Resources found: $($FoundResources.Count)/$($ResourceFiles.Count)"

    if ($ForbiddenFiles.Count -eq 0 -and $InternalRefs.Count -eq 0) {
        Write-Host "`nOVERALL: PASS - Jar is clean"
        exit 0
    } else {
        Write-Host "`nOVERALL: FAIL - Issues found"
        exit 1
    }
} finally {
    # Cleanup
    Remove-Item -Path $TempDir -Recurse -Force -ErrorAction SilentlyContinue
}
