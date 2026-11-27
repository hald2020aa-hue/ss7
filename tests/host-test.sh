#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
tmp=$(mktemp -d); trap 'rm -rf "$tmp"' EXIT
# Only replace the serialization annotation for the pure JVM financial-model test.
printf 'package kotlinx.serialization\nannotation class Serializable\n' > "$tmp/SerializableStub.kt"
kotlinc "$tmp/SerializableStub.kt" app/src/main/java/com/beiti/budget/Finance.kt tests/HostTest.kt -include-runtime -d "$tmp/test.jar"
java -jar "$tmp/test.jar"
