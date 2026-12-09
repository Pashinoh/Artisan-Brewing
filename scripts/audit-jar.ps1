# Audit JAR Script for Artisan Brewing Plugin
# Checks for bundled third-party libraries and server internal references

$ErrorActionPreference = "Stop"
$RepoRoot = Split-Path -Parent $PSScriptRoot
$PluginJars = Get-ChildItem "$RepoRoot\build\libs\*.jar" -Filter "artisan-brewing*.jar" | Sort-Object LastWriteTime -Descending

if (-not $PluginJars) {
    Write-Host "Building plugin jar..."
    Push-Location $RepoRoot
    & .\gradlew.bat build
    Pop-Location
    $PluginJars = Get-ChildItem "$RepoRoot\build\libs\*.jar" -Filter "artisan-brewing*.jar" | Sort-Object LastWriteTime -Descending
}

if (-not $PluginJars) {
    Write-Error "No plugin jar found in build\libs"
    exit 1
}

$JarPath = $PluginJars[0].FullName
Write-Host "Auditing jar: $JarPath"

# Create temp directory for extraction
$TempDir = "$env:TEMP\artisan-jar-audit-$(Get-Random)"
New-Item -ItemType Directory -Force -Path $TempDir | Out-Null

try {
    # Extract jar
    Write-Host "Extracting jar..."
    & 7z x -y -o"$TempDir" "$JarPath" | Out-Null
    
    # Test 1: Check for bundled third-party libraries
    Write-Host "`n=== Test 1: Bundled third-party libraries ==="
    $ForbiddenPrefixes = @("net/kyori/", "com/google/gson/", "org/bukkit/", "io/papermc/")
    $ForbiddenFiles = @()
    
    foreach ($prefix in $ForbiddenPrefixes) {
        $files = Get-ChildItem -Path $TempDir -Recurse -File | Where-Object { $_.FullName.Replace($TempDir, "").TrimStart("\") -like "$prefix*" }
        if ($files) {
            $ForbiddenFiles += $files | ForEach-Object { $_.FullName.Replace($TempDir, "").TrimStart("\") }
        }
    }
    
    $EntryCount = (Get-ChildItem -Path $TempDir -Recurse -File).Count
    Write-Host "Entry count: $EntryCount"
    
    if ($ForbiddenFiles.Count -gt 0) {
        Write-Host "FAIL: Found bundled third-party library files:"
        foreach ($f in $ForbiddenFiles) { Write-Host "  $f" }
    } else {
        Write-Host "PASS: No bundled third-party libraries found"
    }
    
    # Test 2: Check for server internal references in class files
    Write-Host "`n=== Test 2: Server internal package references ==="
    $ClassFiles = Get-ChildItem -Path $TempDir -Recurse -Filter "*.class"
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
    $PluginPackageFiles = Get-ChildItem -Path $TempDir -Recurse -File | Where-Object { $_.FullName.Replace($TempDir, "").TrimStart("\") -like "com/server/brewing/*" }
    $PluginPackages = $PluginPackageFiles | ForEach-Object { $_.Directory.Name } | Sort-Object -Unique
    
    Write-Host "Plugin packages found:"
    foreach ($pkg in $PluginPackages) { Write-Host "  $pkg" }
    
    $ResourceFiles = @("plugin.yml", "config.yml", "messages.yml", "recipes.yml", "vessels.yml")
    Write-Host "`nResource files:"
    $FoundResources = @()
    foreach ($res in $ResourceFiles) {
        $found = Get-ChildItem -Path $TempDir -Recurse -Filter $res -ErrorAction SilentlyContinue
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