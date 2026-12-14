#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
lab="${1:-4}"
case "$lab" in 1|2|3|4|test) ;; *) echo "Запуск: ./run.sh 1|2|3|4|test" >&2; exit 2 ;; esac

idea="/Applications/IntelliJ IDEA CE.app/Contents"
if [[ -x "$idea/jbr/Contents/Home/bin/java" && -z "${JAVA_HOME:-}" ]]; then
  export JAVA_HOME="$idea/jbr/Contents/Home"
fi
if [[ -n "${JAVA_HOME:-}" ]]; then export PATH="$JAVA_HOME/bin:$PATH"; fi
if ! command -v mvn >/dev/null; then export PATH="$idea/plugins/maven/lib/maven3/bin:$PATH"; fi

if [[ -d tmp/m2 ]]; then export MAVEN_ARGS="-Dmaven.repo.local=$PWD/tmp/m2"; fi
if [[ "$lab" == test ]]; then
  driver="$PWD/tmp/chromedriver-mac-arm64/chromedriver"
  chrome="$PWD/tmp/chrome-mac-arm64/Google Chrome for Testing.app/Contents/MacOS/Google Chrome for Testing"
  if [[ -x "$driver" && -x "$chrome" ]]; then
    exec mvn -ntp -Dwebdriver.chrome.driver="$driver" -Dchrome.binary="$chrome" test
  fi
  exec mvn -ntp test
fi

clients=lab1/target/lab1-1.0-app.jar
bank="lab$lab/target/lab$lab-1.0-app.jar"
if [[ ! -f "$clients" || ! -f "$bank" || "${BUILD:-}" == 1 ]]; then
  mvn -q -DskipTests package
fi
echo 'Клиенты — http://localhost:8081/'
if [[ "$lab" == 1 ]]; then exec java -jar "$clients"; fi

java -jar "$clients" &
pid=$!
trap 'kill "$pid" 2>/dev/null || true' EXIT
for i in {1..60}; do
  kill -0 "$pid" || exit 1
  if curl -fsS http://localhost:8081/api/clients/1 >/dev/null 2>&1; then break; fi
  sleep 0.5
done
echo 'Банк — http://localhost:8080/'
if [[ "$lab" == 4 ]]; then echo 'Банкомат — http://localhost:8080/atm.html'; fi
java -jar "$bank"
