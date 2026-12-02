#!/bin/zsh
# Startet ein Test-Backend für den Lasttest: Kopie von Backend/challengrbackend, H2-Datenbank im Speicher,
# Test-Login (X-Player-Id), als normales Jar (kein Dev-Modus, damit die Zahlen näher am Betrieb sind).
#
#   ./scripts/lasttest/backend-starten.sh          # baut und startet auf Port 8090 (Vordergrund, Strg+C beendet)
#   PORT=8091 ./scripts/lasttest/backend-starten.sh
#
# Die Datenbank ist bei jedem Start leer – für jeden Lauf neu starten, sonst zählen alte Bots mit.
set -e
H=${0:A:h}
SRC=$H/../../Backend/challengrbackend
WORK=$H/.backend
PORT=${PORT:-8090}

mkdir -p $WORK
rsync -a --delete --exclude target --exclude .idea $SRC/ $WORK/
# H2 auch zur Laufzeit (im Repo nur für Tests)
python3 - $WORK/pom.xml <<'PY'
import sys
p = sys.argv[1]; s = open(p).read()
old = """            <artifactId>quarkus-jdbc-h2</artifactId>
            <scope>test</scope>"""
assert old in s, "H2-Abhängigkeit im pom.xml nicht gefunden"
open(p, 'w').write(s.replace(old, """            <artifactId>quarkus-jdbc-h2</artifactId>"""))
PY
(cd $WORK && ./mvnw -q package -DskipTests -Dquarkus.profile=test)
echo "Test-Backend startet auf http://localhost:$PORT (Strg+C beendet)"
cd $WORK && exec java -Xmx2g -Dquarkus.profile=test -Dquarkus.http.port=$PORT -Dquarkus.http.host=127.0.0.1 \
  -jar target/quarkus-app/quarkus-run.jar
