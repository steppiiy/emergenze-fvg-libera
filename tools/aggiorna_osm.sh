#!/bin/bash
# Aggiorna l'istantanea OSM inclusa nell'app (colonnine di ricarica e punti idrogeno in FVG e Veneto).
# Interroga Overpass sull'intera area delle due regioni (confini ISO3166-2), mai la posizione utente.
# Uso: da qualsiasi directory, ./tools/aggiorna_osm.sh
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
OUT="$ROOT/app/src/main/assets/osm_ricarica_fvg.json"
TMP="$(mktemp)"
QUERY="$(mktemp)"
trap 'rm -f "$TMP" "$QUERY"' EXIT

# IT-36 = Friuli Venezia Giulia, IT-34 = Veneto (niente rettangolo, per evitare traboccamenti in Trentino/Lombardia/Emilia)
cat > "$QUERY" << 'OQ'
[out:json][timeout:180];
area["ISO3166-2"="IT-36"]->.fvg;
area["ISO3166-2"="IT-34"]->.veneto;
(
  node["amenity"="charging_station"](area.fvg);
  way["amenity"="charging_station"](area.fvg);
  relation["amenity"="charging_station"](area.fvg);
  node["fuel:h2"="yes"](area.fvg);
  way["fuel:h2"="yes"](area.fvg);
  node["amenity"="fuel"]["hydrogen"="yes"](area.fvg);
  way["amenity"="fuel"]["hydrogen"="yes"](area.fvg);
  node["amenity"="fuel"]["fuel:hydrogen"="yes"](area.fvg);
  way["amenity"="fuel"]["fuel:hydrogen"="yes"](area.fvg);
  node["amenity"="hydrogen_station"](area.fvg);
  way["amenity"="hydrogen_station"](area.fvg);
  node["amenity"="charging_station"](area.veneto);
  way["amenity"="charging_station"](area.veneto);
  relation["amenity"="charging_station"](area.veneto);
  node["fuel:h2"="yes"](area.veneto);
  way["fuel:h2"="yes"](area.veneto);
  node["amenity"="fuel"]["hydrogen"="yes"](area.veneto);
  way["amenity"="fuel"]["hydrogen"="yes"](area.veneto);
  node["amenity"="fuel"]["fuel:hydrogen"="yes"](area.veneto);
  way["amenity"="fuel"]["fuel:hydrogen"="yes"](area.veneto);
  node["amenity"="hydrogen_station"](area.veneto);
  way["amenity"="hydrogen_station"](area.veneto);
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
  if curl -4 -sS -A "$UA" --fail --max-time 180 -X POST \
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
