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
    & java "-XX:AOTCache=$aotCache" -cp $cp clojure.main @args
} else {
    & java -cp $cp clojure.main @args
}
exit $LASTEXITCODE