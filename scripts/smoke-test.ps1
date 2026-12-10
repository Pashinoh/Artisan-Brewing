# Smoke Test Script for Artisan Brewing Plugin
# Tests plugin loading on PaperMC versions 26.1.2, 26.2, 26.3
param(
    [string[]]$Versions = @("26.1.2", "26.2", "26.3"),
    # Where the Paper jars and the run folders live. The CI passes the temp
    # folder of the runner, so the downloaded jars can be cached between runs.
    [string]$CacheRoot = "$env:LOCALAPPDATA\Temp\opencode\paper-smoke"
)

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
$PluginJarPath = $PluginJars[0].FullName
Write-Host "Using plugin jar: $PluginJarPath"

$BaseCacheDir = $CacheRoot
$BasePort = 25565
$AllPassed = $true
$Results = @()

foreach ($version in $Versions) {
    Write-Host "`n=== Testing PaperMC version $version ==="
    
    $versionNorm = $version.Trim()
    # Normalize version format
    if ($version -like "26.1*") { $versionNorm = "26.1.2" }
    elseif ($version -like "26.2*") { $versionNorm = "26.2" }
    elseif ($version -like "26.3*") { $versionNorm = "26.3" }
    
    $cacheDir = "$BaseCacheDir/$versionNorm"
    $cacheJar = "$cacheDir/paper.jar"
    $runDir = "$BaseCacheDir/run/$versionNorm"
    $logFile = "$BaseCacheDir/logs/$versionNorm.log"
    $repoLogDir = "$RepoRoot/build/smoke-logs"
    $repoLogFile = "$repoLogDir/$versionNorm.log"
    
    # Create directories
    New-Item -ItemType Directory -Force -Path "$BaseCacheDir/logs" | Out-Null
    New-Item -ItemType Directory -Force -Path $repoLogDir | Out-Null
    New-Item -ItemType Directory -Force -Path "$BaseCacheDir/console" | Out-Null
    
    # Download Paper if not cached
    if (-not (Test-Path $cacheJar)) {
        Write-Host "Downloading Paper $version..."
        $buildsUrl = "https://fill.papermc.io/v3/projects/paper/versions/$version/builds"
        try {
            $buildsJson = Invoke-RestMethod -Uri $buildsUrl -Method Get -TimeoutSec 30
            $stableBuild = $buildsJson | Where-Object { $_.channel -eq "STABLE" } | Select-Object -First 1
            if (-not $stableBuild) {
                $stableBuild = $buildsJson | Select-Object -First 1
            }
            if ($stableBuild) {
                $downloadUrl = $stableBuild.downloads.'server:default'.url
                Write-Host "Downloading from: $downloadUrl"
                New-Item -ItemType Directory -Force -Path $cacheDir | Out-Null
                Invoke-WebRequest -Uri $downloadUrl -OutFile $cacheJar -TimeoutSec 120
                Write-Host "Downloaded to: $cacheJar"
            } else {
                Write-Host "FAIL: No builds found for version $version"
                $Results += @{Version = $version; Status = "FAIL"; Reason = "No builds found"}
                $AllPassed = $false
                continue
            }
        } catch {
            Write-Host "FAIL: Error downloading Paper: $_"
            $Results += @{Version = $version; Status = "FAIL"; Reason = "Download error: $_"}
            $AllPassed = $false
            continue
        }
    } else {
        Write-Host "Using cached Paper jar: $cacheJar"
    }
    
    # Prepare server directory
    New-Item -ItemType Directory -Force -Path $runDir | Out-Null
    Copy-Item -Path $cacheJar -Destination "$runDir/paper.jar" -Force
    $port = $BasePort + ($Versions.IndexOf($version) + 1)
    Set-Content -Path "$runDir/eula.txt" -Value "eula=true"
    
    $serverProps = @"
online-mode=false
level-type=flat
view-distance=4
simulation-distance=4
spawn-protection=0
max-players=1
server-port=$port
"@
    Set-Content -Path "$runDir/server.properties" -Value $serverProps
    
    if (-not (Test-Path "$runDir/plugins")) {
        New-Item -ItemType Directory -Force -Path "$runDir/plugins" | Out-Null
    }
    Copy-Item -Path $PluginJarPath -Destination "$runDir/plugins/artisan-brewing.jar" -Force
    
    # Delete the data folder of an earlier run, so the server starts from the packaged
    # configuration. A stale messages.yml would only warn about the keys it misses.
    if (Test-Path "$runDir/plugins/ArtisanBrewing") {
        Remove-Item "$runDir/plugins/ArtisanBrewing" -Force -Recurse -ErrorAction SilentlyContinue
    }
    
    # Delete old log so that polling only sees output from the server instance that was just started.
    if (Test-Path "$runDir/logs") {
        Remove-Item "$runDir/logs/*" -Force -Recurse -ErrorAction SilentlyContinue
    }
    # Delete old world data. A force-stopped server could leave corrupted world files,
    # and Paper will crash when loading the world so that the plugin never becomes active.
    if (Test-Path "$runDir/world") {
        Remove-Item "$runDir/world" -Force -Recurse -ErrorAction SilentlyContinue
    }
    if (Test-Path "$runDir/world_nether") {
        Remove-Item "$runDir/world_nether" -Force -Recurse -ErrorAction SilentlyContinue
    }
    if (Test-Path "$runDir/world_the_end") {
        Remove-Item "$runDir/world_the_end" -Force -Recurse -ErrorAction SilentlyContinue
    }
    
    # Start server
    Write-Host "Starting server..."
    
    # Start server. Only stdin is redirected; output is read from Paper's log file
    # (logs/latest.log) so that the monitoring loop does not block on the pipe.
    $psi = New-Object System.Diagnostics.ProcessStartInfo
    $psi.FileName = "java"
    # Paper 26.1.2 preloads the crash report synchronously, and OSHI's WMI query
    # blocks forever when the host WMI service is unhealthy. Cap the query so the
    # server still boots instead of hanging before the plugin is loaded.
    $psi.Arguments = "-Doshi.util.wmi.timeout=2000", "-jar", "paper.jar"
    $psi.WorkingDirectory = $runDir
    $psi.RedirectStandardInput = $true
    $psi.UseShellExecute = $false
    $psi.CreateNoWindow = $true
    
    $serverProcess = New-Object System.Diagnostics.Process
    $serverProcess.StartInfo = $psi
    $serverProcess.Start() | Out-Null
    
    $pluginActive = $false
    $hasError = $false
    $timeoutSeconds = 180
    $stopTime = (Get-Date).AddSeconds($timeoutSeconds)
    
    # Create output log file for this run
    $consoleLogPath = "$BaseCacheDir/console/$versionNorm.log"
    New-Item -ItemType Directory -Force -Path "$BaseCacheDir/console" | Out-Null
    Set-Content -Path $consoleLogPath -Value ""
    
    $liveLog = "$runDir/logs/latest.log"
    # Snapshot log that is stable. Paper rotates latest.log on shutdown, so the content while
    # the server is running must be copied before the stop command is sent.
    $snapshotLog = "$BaseCacheDir/logs/$versionNorm.log"
    New-Item -ItemType Directory -Force -Path "$BaseCacheDir/logs" | Out-Null
    if (Test-Path $snapshotLog) { Remove-Item $snapshotLog -Force }
    
    try {
        while ((Get-Date) -lt $stopTime -and $serverProcess.HasExited -eq $false) {
            if (Test-Path $liveLog) {
                $stdout = Get-Content $liveLog -Raw -ErrorAction SilentlyContinue
                if ($stdout) {
                    foreach ($line in $stdout -split "`n") {
                        if ($line -match "Artisan Brewing active") {
                            if (-not $pluginActive) { Write-Host "Plugin reported active" }
                            $pluginActive = $true
                        }
                        if ($line -match "Error occurred while enabling" -or $line -match "Could not load") {
                            $hasError = $true
                            Write-Host "Error detected in server log"
                        }
                    }
                }
            }
            Start-Sleep -Milliseconds 500
        }
        
        if ($pluginActive -eq $false -and $hasError -eq $false) {
            Write-Host "Timeout waiting for plugin to activate"
        }
        
        # Snapshot log BEFORE sending the stop command: Paper rotates latest.log on shutdown
        # so the startup portion (including the "Artisan Brewing active" line) disappears from it.
        if (Test-Path $liveLog) {
            Copy-Item -Path $liveLog -Destination $snapshotLog -Force
        }
        
        # Send stop command if still running
        if ($serverProcess.HasExited -eq $false) {
            Write-Host "Sending stop command..."
            $serverProcess.StandardInput.WriteLine("stop")
            $serverProcess.StandardInput.Flush()
            $serverProcess.WaitForExit(15000)
        }
        
        $exitCode = $serverProcess.ExitCode
    } finally {
        if ($serverProcess -and $serverProcess.HasExited -eq $false) {
            $serverProcess.Kill()
            $serverProcess.WaitForExit(5000)
        }
        # Copy log Paper to console log for diagnostic purposes.
        if (Test-Path $snapshotLog) {
            Copy-Item -Path $snapshotLog -Destination $consoleLogPath -Force
        }
        # Scan one more time so that lines that appear in the last second are also read.
        foreach ($scan in @($liveLog, $snapshotLog)) {
            if (Test-Path $scan) {
                $finalOut = Get-Content $scan -Raw -ErrorAction SilentlyContinue
                foreach ($line in $finalOut -split "`n") {
                    if ($line -match "Artisan Brewing active") { $pluginActive = $true }
                    if ($line -match "Error occurred while enabling" -or $line -match "Could not load") { $hasError = $true }
                }
            }
        }
    }
    
    # Log final: snapshot (startup portion) combined with shutdown tail.
    # latest.log after shutdown contains only the last few lines of snapshot, so
    # it is combined line-by-line to avoid duplicates.
    $combinedLines = New-Object System.Collections.Generic.List[string]
    $seen = New-Object System.Collections.Generic.HashSet[string]
    foreach ($scan in @($snapshotLog, $liveLog)) {
        if (-not (Test-Path $scan)) { continue }
        foreach ($line in (Get-Content $scan -ErrorAction SilentlyContinue)) {
            if ($seen.Add($line)) { $combinedLines.Add($line) }
        }
    }
    $combined = ($combinedLines -join "`n")
    if ($combined) {
        if ($combined -match "Artisan Brewing active") {
            $pluginActive = $true
        }
        Set-Content -Path $logFile -Value $combined
        Set-Content -Path $repoLogFile -Value $combined
    }
    
    # Evaluate PASS/FAIL - PaperMC returns exit code 0 or 1 on clean shutdown
    # Exit code 1 is normal for PaperMC shutdown, so we check for successful startup
    if ($pluginActive -and -not $hasError) {
        $Results += @{Version = $version; Status = "PASS"; Reason = ""}
        Write-Host "PASS"
    } else {
        $reason = ""
        if (-not $pluginActive) { $reason = "Plugin not reported active in timeout" }
        if ($hasError) { 
            if ($reason) { $reason += "; " }
            $reason += "Error in server log"
        }
        if ($exitCode -ne 0 -and $exitCode -ne 1 -and $exitCode -ne -1) {
            if ($reason) { $reason += "; " }
            $reason += "Unexpected exit code: $exitCode"
        }
        $Results += @{Version = $version; Status = "FAIL"; Reason = $reason}
        Write-Host "FAIL: $reason"
        $AllPassed = $false
    }
}

# Summary
Write-Host "`n=== SMOKE TEST SUMMARY ==="
foreach ($r in $Results) {
    if ($r.Status -eq "PASS") {
        Write-Host "Version $($r.Version): PASS"
    } else {
        Write-Host "Version $($r.Version): FAIL - $($r.Reason)"
    }
}

if ($AllPassed) {
    Write-Host "`nAll versions PASSED"
    exit 0
} else {
    Write-Host "`nSome versions FAILED"
    exit 1
}