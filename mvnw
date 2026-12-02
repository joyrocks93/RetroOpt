#!/usr/bin/env sh
set -eu

BASE_DIR="$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)"
WRAPPER_PROPERTIES="$BASE_DIR/.mvn/wrapper/maven-wrapper.properties"
MVN_URL="$(grep '^distributionUrl=' "$WRAPPER_PROPERTIES" | cut -d'=' -f2-)"
MVN_DIST_DIR="${HOME}/.m2/wrapper/dists/apache-maven-3.9.9"
MVN_HOME="${MVN_DIST_DIR}/apache-maven-3.9.9"

if [ ! -x "$MVN_HOME/bin/mvn" ]; then
  echo "Downloading Apache Maven from $MVN_URL ..."
  mkdir -p "$MVN_DIST_DIR"
  TMP_ZIP="$MVN_DIST_DIR/apache-maven.zip"
  if command -v curl >/dev/null 2>&1; then
    curl -fsSL "$MVN_URL" -o "$TMP_ZIP"
  elif command -v wget >/dev/null 2>&1; then
    wget -q "$MVN_URL" -O "$TMP_ZIP"
  else
    echo "ERROR: curl or wget is required to download Maven." >&2
    exit 1
  fi
  unzip -q -o "$TMP_ZIP" -d "$MVN_DIST_DIR"
  rm -f "$TMP_ZIP"
fi

exec "$MVN_HOME/bin/mvn" "$@"
