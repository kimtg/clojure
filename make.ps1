$env:path += ";C:\Program Files\Git\usr\bin"

mvn package @args
if ($LASTEXITCODE -ne 0) {
    exit $LASTEXITCODE
}

$targetDir = Join-Path $PSScriptRoot "target"
$clojureJar = Join-Path $targetDir "clojure-1.13.0-master-SNAPSHOT.jar"
$specJar = Join-Path $targetDir "spec.alpha-0.5.238.jar"
if (-not (Test-Path $specJar)) {
    $specJar = Join-Path $HOME ".m2\repository\org\clojure\spec.alpha\0.5.238\spec.alpha-0.5.238.jar"
}
$coreSpecsJar = Join-Path $targetDir "core.specs.alpha-0.4.74.jar"
if (-not (Test-Path $coreSpecsJar)) {
    $coreSpecsJar = Join-Path $HOME ".m2\repository\org\clojure\core.specs.alpha\0.4.74\core.specs.alpha-0.4.74.jar"
}

$cp = "$clojureJar;$specJar;$coreSpecsJar"
$aotCache = Join-Path $targetDir "clojure.aot"

if (Test-Path $aotCache) {
    Remove-Item -Force $aotCache
}

Write-Host "Generating OpenJDK AOT cache: $aotCache"
& java "-XX:AOTCacheOutput=$aotCache" -cp $cp clojure.main -e nil
if ($LASTEXITCODE -ne 0) {
    Write-Warning "Failed to generate AOT cache (requires JDK 25+); clj.ps1 will run without AOT cache."
    if (Test-Path $aotCache) {
        Remove-Item -Force $aotCache
    }
}
