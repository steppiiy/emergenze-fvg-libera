#!/bin/bash
# Aggiorna l'istantanea OSM inclusa nell'app (colonnine di ricarica e punti idrogeno in FVG).
# Interroga Overpass sull'intera area del Friuli Venezia Giulia (nessuna posizione utente).
# Uso: da qualsiasi directory, ./tools/aggiorna_osm.sh
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
OUT="$ROOT/app/src/main/assets/osm_ricarica_fvg.json"
TMP="$(mktemp)"
QUERY="$(mktemp)"
trap 'rm -f "$TMP" "$QUERY"' EXIT

# south, west, north, east (area FVG, con un piccolo margine)
cat > "$QUERY" << 'OQ'
[out:json][timeout:90];
(
  node["amenity"="charging_station"](45.54,12.30,46.68,13.92);
  way["amenity"="charging_station"](45.54,12.30,46.68,13.92);
  relation["amenity"="charging_station"](45.54,12.30,46.68,13.92);
  node["fuel:h2"="yes"](45.54,12.30,46.68,13.92);
  way["fuel:h2"="yes"](45.54,12.30,46.68,13.92);
  node["amenity"="fuel"]["hydrogen"="yes"](45.54,12.30,46.68,13.92);
  way["amenity"="fuel"]["hydrogen"="yes"](45.54,12.30,46.68,13.92);
  node["amenity"="fuel"]["fuel:hydrogen"="yes"](45.54,12.30,46.68,13.92);
  way["amenity"="fuel"]["fuel:hydrogen"="yes"](45.54,12.30,46.68,13.92);
  node["amenity"="hydrogen_station"](45.54,12.30,46.68,13.92);
  way["amenity"="hydrogen_station"](45.54,12.30,46.68,13.92);
);
out center tags;
OQ

UA="EmergenzeFVGLibera/dev (open-source; aggiorna_osm.sh)"
OK=0
for URL in \
  "https://overpass.openstreetmap.fr/api/interpreter" \
  "https://overpass.osm.ch/api/interpreter" \
  "https://overpass-api.de/api/interpreter"
do
  echo "Provo $URL …"
  if curl -4 -sS -A "$UA" --fail --max-time 120 -X POST \
      -H "Content-Type: text/plain; charset=UTF-8" \
      --data-binary @"$QUERY" -o "$TMP" "$URL"; then
    OK=1
    break
  fi
done
if [ "$OK" != 1 ]; then
  echo "Impossibile raggiungere Overpass." >&2
  exit 1
fi

python3 "$ROOT/tools/converti_osm.py" "$TMP" "$OUT"
echo "Scritto $OUT"
