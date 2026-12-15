#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
source scripts/dependencies.sh desktop
mkdir -p build/test
cp=".local/jsoup.jar:.local/json.jar"
javac --release 8 -encoding UTF-8 -classpath "$cp" -d build/test app/src/main/java/doapp/luz/{Commands,Sources,Recent,SavedStore,Item,Catalog,BookRules}.java tests/Core.java tests/RecentTest.java tests/SavedTest.java
java -classpath "build/test:$cp" doapp.luz.Core "$@"
java -classpath "build/test:$cp" doapp.luz.RecentTest
java -classpath "build/test:$cp" doapp.luz.SavedTest
