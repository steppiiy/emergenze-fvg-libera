#!/usr/bin/env python3
"""Converte una risposta Overpass nell'istantanea inclusa nell'app (ODbL)."""
import json, sys
from datetime import datetime, timezone, timedelta
from pathlib import Path

SOCKET_NAMES = [
    ("type2_combo", "CCS"),
    ("type2_cable", "Type 2 cavo"),
    ("type2", "Type 2"),
    ("ccs", "CCS"),
    ("chademo", "CHAdeMO"),
    ("tesla_supercharger", "Tesla Supercharger"),
    ("tesla_destination", "Tesla Destination"),
    ("tesla", "Tesla"),
    ("type1", "Type 1"),
    ("type3", "Type 3"),
    ("type3a", "Type 3a"),
    ("type3c", "Type 3c"),
    ("schuko", "Schuko"),
    ("cee_blue", "CEE blu"),
    ("cee_red", "CEE rosso"),
]


def is_h2(tags):
    return (
        tags.get("fuel:h2") == "yes"
        or tags.get("hydrogen") == "yes"
        or tags.get("fuel:hydrogen") == "yes"
        or tags.get("amenity") in ("hydrogen_station", "hydrogen")
        or tags.get("substance") == "hydrogen"
    )


def is_charging(tags):
    return tags.get("amenity") == "charging_station"


def coords(e):
    if "lat" in e and "lon" in e:
        return e["lat"], e["lon"]
    c = e.get("center") or {}
    if "lat" in c and "lon" in c:
        return c["lat"], c["lon"]
    return None


def indirizzo(tags):
    street = tags.get("addr:street") or ""
    hn = tags.get("addr:housenumber") or ""
    city = tags.get("addr:city") or tags.get("addr:place") or ""
    parts = []
    if street:
        parts.append((street + (" " + hn if hn else "")).strip())
    elif hn:
        parts.append(hn)
    if city:
        parts.append(city)
    return ", ".join(parts)


def spine(tags):
    out, used = [], set()
    for key, label in SOCKET_NAMES:
        k = "socket:" + key
        if k not in tags:
            continue
        used.add(k)
        val = tags[k]
        power = tags.get(k + ":output") or tags.get(k + ":current")
        bits = [label]
        if val not in ("yes", "1", True, "true"):
            try:
                n = int(val)
                if n > 1:
                    bits.append(f"×{n}")
            except Exception:
                if val and val != "yes":
                    bits.append(str(val))
        if power:
            bits.append(str(power))
        out.append(" ".join(bits))
    for k, v in tags.items():
        if not k.startswith("socket:"):
            continue
        if k.endswith(":output") or k.endswith(":current") or k.endswith(":voltage") or k.endswith(":currentType"):
            continue
        if k in used:
            continue
        used.add(k)
        name = k.split(":", 1)[1].replace("_", " ")
        bits = [name]
        if v not in ("yes", "true", "1"):
            bits.append(str(v))
        power = tags.get(k + ":output")
        if power:
            bits.append(str(power))
        out.append(" ".join(bits))
    return out


def potenza(tags):
    for k in ("charging_station:output", "maxpower", "output"):
        if tags.get(k):
            return tags[k]
    for k, v in tags.items():
        if k.startswith("socket:") and k.endswith(":output") and v:
            return v
    return None


def converti(raw: dict) -> dict:
    ts = (raw.get("osm3s") or {}).get("timestamp_osm_base") or ""
    agg = datetime.now(timezone(timedelta(hours=1))).date().isoformat()
    if ts:
        s = ts.split(".")[0].replace("Z", "")
        try:
            dt = datetime.strptime(s, "%Y-%m-%dT%H:%M:%S").replace(tzinfo=timezone.utc)
            # Europe/Rome: CET (UTC+1) o CEST (UTC+2). Usiamo la data locale.
            # dst grezzo: ultima domenica di marzo–ottobre ≈ CEST
            month, day = dt.month, dt.day
            cest = 3 < month < 10 or (month == 3 and day >= 25) or (month == 10 and day < 25)
            rome = dt.astimezone(timezone(timedelta(hours=2 if cest else 1)))
            agg = rome.date().isoformat()
        except ValueError:
            if len(ts) >= 10:
                agg = ts[:10]
    punti, seen = [], set()
    for e in raw.get("elements", []):
        tags = e.get("tags") or {}
        xy = coords(e)
        if not xy:
            continue
        typ = e.get("type", "node")
        eid = f"{typ}/{e.get('id')}"
        if eid in seen:
            continue
        seen.add(eid)
        h2, ch = is_h2(tags), is_charging(tags)
        if not h2 and not ch:
            continue
        tipo = "idrogeno" if h2 and not ch else ("elettrica" if ch and not h2 else "entrambi")
        nome = tags.get("name") or tags.get("operator") or tags.get("brand") or (
            "Colonnina di ricarica" if ch else "Distributore a idrogeno"
        )
        rec = {
            "id": eid,
            "tipo": tipo,
            "nome": nome,
            "operatore": tags.get("operator") or None,
            "brand": tags.get("brand") or None,
            "lat": xy[0],
            "lon": xy[1],
            "indirizzo": indirizzo(tags) or None,
            "spine": spine(tags) or None,
            "potenza": potenza(tags),
            "accesso": tags.get("access") or None,
        }
        rec = {k: v for k, v in rec.items() if v is not None and v != []}
        punti.append(rec)
    punti.sort(key=lambda p: (p["tipo"], p.get("nome", ""), p["id"]))
    return {
        "aggiornato": agg,
        "fonte": "OpenStreetMap",
        "licenza": "ODbL 1.0",
        "attribuzione": "© OpenStreetMap contributors",
        "url": "https://www.openstreetmap.org/copyright",
        "bbox": [44.75, 10.53, 46.70, 13.92],
        "aree": ["IT-36", "IT-34"],
        "nota": "Istantanea delle colonnine di ricarica e dei punti idrogeno in Friuli Venezia Giulia e Veneto, da Overpass (confini amministrativi ISO3166-2 IT-36 e IT-34). L'app può aggiornarla al primo avvio di ogni giorno sull'intera area delle due regioni, senza la posizione dell'utente.",
        "punti": punti,
    }


def main():
    if len(sys.argv) != 3:
        print("uso: converti_osm.py <overpass.json> <osm_ricarica_fvg.json>", file=sys.stderr)
        sys.exit(2)
    src, dst = Path(sys.argv[1]), Path(sys.argv[2])
    raw = json.loads(src.read_text(encoding="utf-8"))
    meta = converti(raw)
    dst.parent.mkdir(parents=True, exist_ok=True)
    dst.write_text(json.dumps(meta, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    n = len(meta["punti"])
    ne = sum(1 for p in meta["punti"] if p["tipo"] in ("elettrica", "entrambi"))
    nh = sum(1 for p in meta["punti"] if p["tipo"] in ("idrogeno", "entrambi"))
    print(f"{n} punti (elettrica {ne}, idrogeno {nh}), aggiornati al {meta['aggiornato']}")


if __name__ == "__main__":
    main()
