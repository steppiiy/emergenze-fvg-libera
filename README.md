# Emergenze FVG Libera

App Android **libera e senza tracker** che mostra, per il Friuli Venezia Giulia:

- **Pronto Soccorso** – pazienti presenti, in attesa e in visita per codice colore (rosso, arancione, azzurro, verde, bianco), attesa media, ordinamento per distanza / meno attesa / nome, filtro adulti/pediatrici.
- **Guardia medica** (continuità assistenziale) – sedi, orari feriali/prefestivi/festivi, comuni serviti, stima "attiva ora", chiamata al **116117**.
- **Farmacie** – orari di oggi e domani, filtri "aperte ora" e "di turno ora", ricerca per comune.

Ogni sezione si apre sulla **Mappa** (OpenStreetMap): toccando un segnaposto si apre la scheda con tutti i dettagli e la stella **Aggiungi ai preferiti**. La vista **Preferiti** mostra solo le strutture salvate (solo sul telefono). Il pulsante **Più vicino** centra la mappa sulla struttura più vicina e ne apre la scheda. Sempre visibile il pulsante **Emergenza 112**.

> App **non ufficiale**, non affiliata a Regione FVG, Insiel S.p.A. o alle Aziende sanitarie.
> I dati hanno valenza puramente indicativa. **In caso di emergenza chiama il 112.**

## Schermate

| Pronto Soccorso (mappa) | Informazioni |
|---| ---| 
| ![](docs/01-ps-mappa.png) | ![](docs/06-info.png) |

## Privacy

- Nessun SDK di statistiche, pubblicità, crash reporting; nessun account.
- **Nessuna libreria Google**: niente Google Play Services, niente Google Maps, niente chiavi API.
  (Unica dipendenza con prefisso `com.google` è `guava:listenablefuture`, una singola interfaccia Java richiesta da AndroidX, senza codice di rete.)
- Posizione: chiesta **solo** quando premi "Più vicino", letta con il `LocationManager` di Android (GPS, fornitore *fused* del sistema su Android 12+, rete se presente), usata **solo sul telefono** per calcolare le distanze, mai salvata né inviata. Funziona anche su GrapheneOS/LineageOS senza Google: primo aggancio GPS fino a 60 s (annullabile); se la posizione non arriva puoi **scegliere il comune** a mano (coordinate medie ricavate dagli open data).
- Le richieste ai server scaricano sempre le liste complete: non contengono dati personali né posizione.
- Mappe OpenStreetMap via [osmdroid](https://github.com/osmdroid/osmdroid): il telefono scarica le tile da `tile.openstreetmap.org` (che vede IP e zona di mappa visualizzata). User-agent identificabile come richiesto dalla [policy OSM](https://operations.osmfoundation.org/policies/tiles/); cache tile nella memoria privata dell'app.
- `allowBackup=false`, regole di data extraction che escludono tutto, solo HTTPS (`usesCleartextTraffic=false`).
- Niente blob "dependency metadata" di Google nell'APK (`dependenciesInfo` disattivato, come richiesto da F-Droid).

## Fonti dei dati

| Sezione | Fonte | Licenza | Cache nell'app |
|---|---|---|---|
| Pronto soccorso | `https://servizionline.sanita.fvg.it/tempiAttesaService/tempiAttesaPs` (servizio pubblico del sito regionale "Tempi di attesa PS") | nessuna licenza dichiarata – uso di consultazione con attribuzione | ≥ 5 minuti, anche premendo "aggiorna" |
| Farmacie | Open data Regione FVG, dataset `jbxd-m6xe` – `https://www.dati.friuliveneziagiulia.it/resource/jbxd-m6xe.json` | IODL 2.0 | 6 ore (aggiornamento manuale ≥ 1 min) |
| Guardie mediche | Open data Regione FVG, dataset `my2j-r3t4` – `https://www.dati.friuliveneziagiulia.it/resource/my2j-r3t4.json` | IODL 2.0 | 6 ore (aggiornamento manuale ≥ 1 min) |
| Mappe | © OpenStreetMap contributors | ODbL | cache tile osmdroid (max 80 MB) |

L'app **non** usa il token `APID` dell'app ufficiale. Se la rete non risponde vengono mostrati gli ultimi dati salvati, segnalati come "NON aggiornati".
Gli open data contengono testo con codifica errata (es. `UnitÃ`): l'app lo corregge (`fixMojibake`).

## Compilare

Requisiti: JDK 17, Android SDK (platform 35, build-tools 35).

```bash
echo "sdk.dir=/percorso/android-sdk" > local.properties
./gradlew testDebugUnitTest      # test di parsing su risposte reali salvate in app/src/test/resources/fixtures
./gradlew assembleDebug          # APK in app/build/outputs/apk/debug/
```

L'APK di debug ha id `it.liberafvg.emergenze.debug` e può stare accanto alla futura versione release.

## Struttura

```
app/src/main/java/it/liberafvg/emergenze/
  data/      Modelli, parser JSON (org.json), download con cache, correzione mojibake
  util/      Distanze, stato farmacie (aperta/di turno), orari guardie e festività, posizione
  ui/        Compose: Pronto Soccorso, Guardia medica, Farmacie, Info, mappa OSM
```

## Limiti noti

- L'endpoint del Pronto Soccorso non è un'API documentata: può cambiare senza preavviso.
- Il dataset farmacie copre solo oggi e domani (aggiornato ogni notte alle 01:00).
- Lo stato "attiva ora" delle guardie mediche è una stima dagli orari testuali e dalle festività nazionali (non considera i patroni locali).
- Le distanze sono in linea d'aria (scelta voluta: nessun servizio di percorsi esterno riceve la tua posizione).
- I 417 segnaposto delle farmacie non sono raggruppati (il filtro predefinito "Aperte ora" ne riduce il numero).

## Licenza

GNU GPL v3 o successiva – vedi [LICENSE](LICENSE).
Dati: Regione Autonoma Friuli Venezia Giulia (IODL 2.0); mappe © OpenStreetMap contributors.
