#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
TARGET_DIR="$SCRIPT_DIR/target"
JAVA="${JAVA_HOME:+$JAVA_HOME/bin/}java"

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

if [ -f "$AOT_CACHE" ]; then
    exec "$JAVA" "-XX:AOTCache=$AOT_CACHE" -cp "$CP" clojure.main "$@"
else
    exec "$JAVA" -cp "$CP" clojure.main "$@"
fi
