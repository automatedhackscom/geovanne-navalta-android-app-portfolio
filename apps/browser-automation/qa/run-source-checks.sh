#!/bin/sh
# Host-only simulated checks; these fixtures are not Android SDK classes.
set -eu
cd "$(dirname "$0")/.."
TMP=$(mktemp -d)
trap 'rm -rf "$TMP"' EXIT
java qa/ParseJava.java app/src/main/java/com/geo/automation/*.java
javac -source 17 -target 17 -d "$TMP" $(find qa/testsrc -name '*.java') app/src/main/java/com/geo/automation/Workflow.java app/src/main/java/com/geo/automation/Runner.java
java -cp "$TMP" com.geo.automation.TestEngine "$TMP/generated-js.jsonl"
node - "$TMP/generated-js.jsonl" <<'JS'
const fs=require('fs');
const lines=fs.readFileSync(process.argv[2],'utf8').trim().split('\n');
for(const line of lines)new Function('return '+JSON.parse(line));
console.log('PASS: '+lines.length+' generated JavaScript programs parse successfully');
JS
