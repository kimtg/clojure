#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
TARGET_DIR="$SCRIPT_DIR/target"
JAVA="${JAVA_HOME:+$JAVA_HOME/bin/}java"

mvn package "$@"

CLOJURE_JAR="$TARGET_DIR/clojure-1.13.0-master-SNAPSHOT.jar"
SPEC_JAR="$TARGET_DIR/spec.alpha-0.5.238.jar"
if [ ! -f "$SPEC_JAR" ]; then
    SPEC_JAR="$HOME/.m2/repository/org/clojure/spec.alpha/0.5.238/spec.alpha-0.5.238.jar"
fi
CORE_SPECS_JAR="$TARGET_DIR/core.specs.alpha-0.4.74.jar"
if [ ! -f "$CORE_SPECS_JAR" ]; then
    CORE_SPECS_JAR="$HOME/.m2/repository/org/clojure/core.specs.alpha/0.4.74/core.specs.alpha-0.4.74.jar"
fi

CP="$CLOJURE_JAR:$SPEC_JAR:$CORE_SPECS_JAR"
AOT_CACHE="$TARGET_DIR/clojure.aot"

rm -f "$AOT_CACHE"
echo "Generating OpenJDK AOT cache: $AOT_CACHE"
if ! "$JAVA" "-XX:AOTCacheOutput=$AOT_CACHE" -cp "$CP" clojure.main -e nil; then
    echo "Warning: Failed to generate AOT cache (requires JDK 25+); clj.sh will run without AOT cache." >&2
    rm -f "$AOT_CACHE"
fi
