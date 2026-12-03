[CmdletBinding()]
param(
    [string]$OutputPath = (Join-Path $PSScriptRoot 'bin\Your ip.exe')
)

$ErrorActionPreference = 'Stop'
$frameworkDirectories = @(
    (Join-Path $env:WINDIR 'Microsoft.NET\Framework64\v4.0.30319'),
    (Join-Path $env:WINDIR 'Microsoft.NET\Framework\v4.0.30319')
)
$compilerDirectory = $frameworkDirectories | Where-Object {
    Test-Path -LiteralPath (Join-Path $_ 'csc.exe') -PathType Leaf
} | Select-Object -First 1
if (!$compilerDirectory) {
    throw 'The .NET Framework C# compiler was not found. Install .NET Framework 4.8 or later.'
}
$compiler = Join-Path $compilerDirectory 'csc.exe'

$referenceDirectories = @(
    foreach ($programFiles in @(${env:ProgramFiles(x86)}, $env:ProgramFiles)) {
        if ($programFiles) {
            Join-Path $programFiles 'Reference Assemblies\Microsoft\Framework\.NETFramework\v4.8'
        }
    }
)
$referenceDirectories += $compilerDirectory
$referenceNames = @(
    'mscorlib.dll',
    'System.dll',
    'System.Core.dll',
    'System.Drawing.dll',
    'System.Windows.Forms.dll',
    'System.Net.Http.dll',
    'System.Web.Extensions.dll'
)
$referenceDirectory = foreach ($candidate in $referenceDirectories) {
    $missingReferences = $referenceNames | Where-Object {
        !(Test-Path -LiteralPath (Join-Path $candidate $_) -PathType Leaf)
    }
    if (!$missingReferences) {
        $candidate
        break
    }
}
if (!$referenceDirectory) {
    throw 'The .NET Framework assemblies required by Your ip were not found.'
}

$sources = @(Get-ChildItem -LiteralPath $PSScriptRoot -Filter '*.cs' -File | Sort-Object Name | ForEach-Object FullName)
$manifest = (Resolve-Path -LiteralPath (Join-Path $PSScriptRoot 'app.manifest')).Path
$icon = (Resolve-Path -LiteralPath (Join-Path $PSScriptRoot 'app.ico')).Path
$destination = $ExecutionContext.SessionState.Path.GetUnresolvedProviderPathFromPSPath($OutputPath)
if ([IO.Path]::GetExtension($destination) -ne '.exe') {
    throw 'OutputPath must name an .exe file.'
}
$outputDirectory = [IO.Directory]::CreateDirectory([IO.Path]::GetDirectoryName($destination)).FullName
$stageName = '.your-ip-build-' + [Guid]::NewGuid().ToString('N')
$stageDirectory = [IO.Directory]::CreateDirectory((Join-Path $outputDirectory $stageName)).FullName
$stagedExecutable = Join-Path $stageDirectory ([IO.Path]::GetFileName($destination))

try {
    $compilerArguments = @(
        '/nologo', '/noconfig', '/nostdlib+', '/codepage:65001', '/langversion:5',
        '/optimize+', '/platform:anycpu', '/target:winexe',
        "/out:$stagedExecutable", "/win32manifest:$manifest", "/win32icon:$icon"
    )
    $compilerArguments += $referenceNames | ForEach-Object {
        '/reference:' + (Join-Path $referenceDirectory $_)
    }
    $compilerArguments += $sources

    & $compiler @compilerArguments
    if ($LASTEXITCODE -ne 0) {
        throw "The C# compiler exited with code $LASTEXITCODE."
    }

    Move-Item -LiteralPath $stagedExecutable -Destination $destination -Force
    Get-Item -LiteralPath $destination
} finally {
    if (Test-Path -LiteralPath $stagedExecutable) {
        Remove-Item -LiteralPath $stagedExecutable -Force
    }
    Remove-Item -LiteralPath $stageDirectory -Force
}
