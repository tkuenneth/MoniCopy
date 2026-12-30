& {
    $ErrorActionPreference = 'Stop'
    $ProgressPreference = 'SilentlyContinue'

    $url = 'https://github.com/tkuenneth/monicopy/releases/latest/download/monicopy_windows_portable.zip'

    $programs = (New-Object -ComObject Shell.Application).NameSpace('shell:UserProgramFiles').Self.Path
    if (-not $programs) {
        $programs = Join-Path $env:LOCALAPPDATA 'Programs'
    }
    $target = Join-Path $programs 'MoniCopy'
    $exe = Join-Path $target 'MoniCopy.exe'

    $shell = New-Object -ComObject WScript.Shell
    $policy = Get-ItemProperty 'HKLM:\SYSTEM\CurrentControlSet\Control\CI\Policy' -ErrorAction SilentlyContinue
    $useJava = $policy.VerifiedAndReputablePolicyState -eq 1
    if ($useJava) {
        $candidates = @()
        if ($env:JAVA_HOME) {
            $candidates += "$env:JAVA_HOME\bin\javaw.exe"
        }
        $candidates += Get-Command javaw.exe -All -ErrorAction SilentlyContinue | ForEach-Object { $_.Source }
        $javaw = $candidates | Where-Object { (Test-Path $_) -and (Get-Item $_).VersionInfo.FileMajorPart -ge 21 } | Select-Object -First 1
        if (-not $javaw) {
            $message = "MoniCopy needs Java 21 or newer, but it was not found on this PC.`n`nPlease install Java, for example from https://adoptium.net. Then open a new PowerShell window and paste the line again."
            $shell.Popup($message, 0, 'MoniCopy', 4144) | Out-Null
            return
        }
    }

    $running = Get-CimInstance Win32_Process -Filter "Name='MoniCopy.exe' OR Name='javaw.exe'" |
        Where-Object { $_.Name -eq 'MoniCopy.exe' -or "$($_.CommandLine)".Contains($target) }
    if ($running) {
        $shell.Popup('MoniCopy is running. Please close it and paste the line again.', 0, 'MoniCopy', 4144) | Out-Null
        return
    }

    $temp = Join-Path ([IO.Path]::GetTempPath()) ([Guid]::NewGuid())
    New-Item -ItemType Directory -Path $temp | Out-Null
    try {
        Write-Host 'Downloading MoniCopy...'
        $zip = Join-Path $temp 'monicopy.zip'
        Invoke-WebRequest -Uri $url -OutFile $zip -UseBasicParsing
        Expand-Archive -Path $zip -DestinationPath $temp

        $installer = New-Object -ComObject WindowsInstaller.Installer
        foreach ($product in $installer.RelatedProducts('{7A7524F4-596B-44D2-82C2-8551C0E3FFF9}')) {
            Write-Host 'Removing the previous MoniCopy installation. Windows will ask for your permission.'
            $uninstall = Start-Process msiexec.exe -ArgumentList '/uninstall', $product, '/passive', '/norestart' -Wait -PassThru
            if ($uninstall.ExitCode -notin 0, 3010) {
                $shell.Popup('The previous MoniCopy installation could not be removed. Please uninstall it under "Installed apps" and paste the line again.', 0, 'MoniCopy', 4144) | Out-Null
                return
            }
        }

        New-Item -ItemType Directory -Path $programs -Force | Out-Null
        if (Test-Path $target) {
            Remove-Item -Path $target -Recurse -Force
        }
        Copy-Item -Path (Join-Path $temp 'MoniCopy') -Destination $target -Recurse
    } finally {
        Remove-Item -Path $temp -Recurse -Force
    }

    $menu = Join-Path ([Environment]::GetFolderPath('Programs')) 'MoniCopy.lnk'
    $shortcut = $shell.CreateShortcut($menu)
    if ($useJava) {
        $app = Join-Path $target 'app'
        $config = Get-Content (Join-Path $app 'MoniCopy.cfg')
        $options = $config -match '^java-options=' -replace '^java-options=' | ForEach-Object { '"' + $_.Replace('$APPDIR', $app) + '"' }
        $mainClass = $config -match '^app\.mainclass=' -replace '^app\.mainclass='
        $shortcut.TargetPath = $javaw
        $shortcut.Arguments = "$options -cp `"$app\*`" $mainClass"
    } else {
        $shortcut.TargetPath = $exe
    }
    $shortcut.IconLocation = "$exe,0"
    $shortcut.WorkingDirectory = $target
    $shortcut.Save()

    Copy-Item -Path $menu -Destination ([Environment]::GetFolderPath('Desktop')) -Force

    Write-Host "MoniCopy is installed in $target. You can start it from the Start menu."
}
