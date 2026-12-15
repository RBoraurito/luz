#!/bin/bash
set -eu
cd "$(dirname "$0")/.."
source scripts/dependencies.sh desktop
mkdir -p build/preview
if [[ "$(uname -s)" == Darwin && ( ! -x .local/OpusReader || preview/OpusReader.swift -nt .local/OpusReader ) ]]; then
    swiftc -module-cache-path .local/swift-cache preview/OpusReader.swift -o .local/OpusReader
fi
cp=".local/jsoup.jar:.local/json.jar"
javac --release 17 -encoding UTF-8 -classpath "$cp" -d build/preview app/src/main/java/doapp/luz/{Commands,Sources,Recent,SavedStore,Item,Catalog}.java preview/Preview.java
exec java -classpath "build/preview:$cp" doapp.luz.Preview
