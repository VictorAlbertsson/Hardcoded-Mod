# Builds the pack's code-free mod from src\ into ..\mods\hardcoded-<version>.jar (version from neoforge.mods.toml),
# replacing an older build. Entries get a fixed date, so an unchanged src\ rebuilds to the same bytes.
# Usage (PowerShell): & .\hardcoded-mod\build.ps1   then run "packwiz refresh".
$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.IO.Compression, System.IO.Compression.FileSystem
$src = Join-Path $PSScriptRoot 'src'
$toml = [IO.File]::ReadAllText((Join-Path $src 'META-INF\neoforge.mods.toml'))
if ($toml -notmatch '(?m)^version\s*=\s*"([^"]+)"') { throw 'no version in neoforge.mods.toml' }
$version = $Matches[1]
$mods = (Resolve-Path (Join-Path $PSScriptRoot '..\mods')).Path
Get-ChildItem -LiteralPath $mods -Filter 'hardcoded-*.jar' | Where-Object { $_.Name -match '^hardcoded-[0-9][0-9.]*\.jar$' } | Remove-Item
$out = Join-Path $mods "hardcoded-$version.jar"
$zip = [IO.Compression.ZipFile]::Open($out, 'Create')
foreach ($f in (Get-ChildItem -LiteralPath $src -Recurse -File | Sort-Object FullName)) {
  $name = $f.FullName.Substring($src.Length + 1).Replace('\', '/')
  $e = $zip.CreateEntry($name, 'Optimal'); $e.LastWriteTime = [DateTimeOffset]::new(2026, 1, 1, 0, 0, 0, [TimeSpan]::Zero)
  $bytes = [IO.File]::ReadAllBytes($f.FullName); $s = $e.Open(); $s.Write($bytes, 0, $bytes.Length); $s.Close()
}
$zip.Dispose()
"wrote $out"
