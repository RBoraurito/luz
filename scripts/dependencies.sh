#!/usr/bin/env bash
# Source this file from the project root. The Android package only uses jsoup.
if [[ -z "${JAVA_HOME:-}" && -d "$PWD/.local/amazon-corretto-17.jdk/Contents/Home" ]]; then
  export JAVA_HOME="$PWD/.local/amazon-corretto-17.jdk/Contents/Home"
fi
if [[ -n "${JAVA_HOME:-}" ]]; then export PATH="$JAVA_HOME/bin:$PATH"; fi
mkdir -p .local

ensure_jar() {
  local dest=".local/$1.jar" path="$2" digest="$3"
  if [[ ! -f "$dest" ]]; then
    curl -fsSL "https://repo.maven.apache.org/maven2/$path" -o "$dest.part"
    echo "$digest  $dest.part" | shasum -a 256 -c -
    mv "$dest.part" "$dest"
  else
    echo "$digest  $dest" | shasum -a 256 -c -
  fi
}

ensure_jar jsoup org/jsoup/jsoup/1.15.4/jsoup-1.15.4.jar \
  006830d0797710408de5589c18d864343c0ef1a3a0c603c9cb138c943b67d9a4
if [[ "${1:-}" == desktop ]]; then
  ensure_jar json org/json/json/20240303/json-20240303.jar \
    3cf6cd6892e32e2b4c1c39e0f52f5248a2f5b37646fdfbb79a66b46b618414ed
fi
