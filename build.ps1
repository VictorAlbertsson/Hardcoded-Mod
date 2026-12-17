# Builds the pack's own mod (Java, NeoForge; see src\main\resources\META-INF\neoforge.mods.toml) with Gradle, and
# copies the jar to ..\mods\ as hardcoded-<version>.jar, replacing an older build. The version is mod_version in
# gradle.properties. The code is compiled against the pack's own Hexal and Hex Casting jars in ..\mods\.
# Needs a Java 21 JDK: JAVA_HOME if it is one, else the first one Gradle installed under ~\.gradle\jdks.
# The first build in a fresh checkout sets up Minecraft's code (minutes); later builds take about half a minute.
# Usage (PowerShell): & .\hardcoded-mod\build.ps1 [-OutDir <folder>]   then, for the pack, run "packwiz refresh".
param([string]$OutDir = (Join-Path $PSScriptRoot '..\mods'))
$ErrorActionPreference = 'Stop'

function Test-Jdk21([string]$dir) {
  if (-not $dir -or -not (Test-Path -LiteralPath (Join-Path $dir 'bin\javac.exe'))) { return $false }
  $release = Join-Path $dir 'release'
  (Test-Path -LiteralPath $release) -and ([IO.File]::ReadAllText($release) -match 'JAVA_VERSION="21[."]')
}
$jdk = $env:JAVA_HOME
if (-not (Test-Jdk21 $jdk)) {
  $jdk = Get-ChildItem -LiteralPath (Join-Path $HOME '.gradle\jdks') -Directory -ErrorAction SilentlyContinue |
    Where-Object { Test-Jdk21 $_.FullName } | Select-Object -First 1 -ExpandProperty FullName
  if (-not $jdk) { throw 'no Java 21 JDK found: set JAVA_HOME to one' }
}
$env:JAVA_HOME = $jdk

$props = [IO.File]::ReadAllText((Join-Path $PSScriptRoot 'gradle.properties'))
if ($props -notmatch '(?m)^mod_version\s*=\s*(\S+)') { throw 'no mod_version in gradle.properties' }
$version = $Matches[1]

$libs = Join-Path $PSScriptRoot 'build\libs'
if (Test-Path -LiteralPath $libs) { Get-ChildItem -LiteralPath $libs -Filter '*.jar' | Remove-Item }
Push-Location $PSScriptRoot
try {
  # Gradle and javac write notes to stderr, which Windows PowerShell turns into errors under 'Stop': its exit code
  # decides instead.
  $ErrorActionPreference = 'Continue'
  & .\gradlew.bat build --no-daemon --console=plain 2>&1 | ForEach-Object { "$_" }
  $code = $LASTEXITCODE
  $ErrorActionPreference = 'Stop'
  if ($code -ne 0) { throw "the Gradle build failed (exit code $code)" }
} finally { Pop-Location }
$built = @(Get-ChildItem -LiteralPath $libs -Filter '*.jar')
if ($built.Count -ne 1) { throw "expected one jar in build\libs, found $($built.Count)" }

New-Item -ItemType Directory -Force -Path $OutDir | Out-Null
$OutDir = (Resolve-Path -LiteralPath $OutDir).Path
Get-ChildItem -LiteralPath $OutDir -Filter 'hardcoded-*.jar' | Where-Object { $_.Name -match '^hardcoded-[0-9][0-9.]*\.jar$' } | Remove-Item
$out = Join-Path $OutDir "hardcoded-$version.jar"
Copy-Item -LiteralPath $built[0].FullName -Destination $out
"wrote $out"
