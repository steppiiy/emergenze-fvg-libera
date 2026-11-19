# Emergenze FVG Libera

App Android **libera e senza tracker** che mostra, per il Friuli Venezia Giulia:

- **Pronto Soccorso** – pazienti presenti, in attesa e in visita per codice colore (rosso, arancione, azzurro, verde, bianco) e attesa media.
- **Guardia medica** (continuità assistenziale) – sedi (con correzioni da avvisi ufficiali e i nuovi ambulatori diurni), orari, comuni serviti, stima "attiva ora", chiamata al **116117**.
- **Farmacie** – aperte ora e di turno, orari di oggi e domani.

### Come si usa

Al **primo avvio** l'app mostra la mappa e chiede quali **Pronto Soccorso** aggiungere ai preferiti (tocco sul segnaposto, che diventa giallo; in alternativa un **elenco** cercabile per comune), poi, facoltativamente, guardie mediche e farmacie. Da lì in poi ogni sezione si apre sulla **lista dei preferiti**:

- scheda Pronto Soccorso: numeri **in attesa** / **in trattamento** e **"Attesa media: circa N minuti"**; toccando la scheda si apre il dettaglio con la tabella completa per codice colore, **Indicazioni stradali** e **Chiama**;
- guardia medica: stato "aperta adesso" (indicativo), orari, comuni serviti, **Chiama 116117**; farmacie: aperta/di turno ora, Chiama, Indicazioni;
- **Trova il … più vicino** (Pronto Soccorso; sede di guardia medica attiva ora; farmacia aperta ora) con il pulsante per aggiungerlo ai preferiti;
- **Aggiungi o togli dalla mappa** riapre la scelta dei preferiti; **Chiama 112** sempre in alto.

Testi di dimensione normale che seguono l'ingrandimento caratteri impostato nel telefono; descrizioni per TalkBack.

*Attesa media riassuntiva*: media dei tempi medi di attesa forniti per ciascun codice colore, **pesata per il numero di pazienti** (in attesa + in trattamento) di quel codice; i codici senza pazienti non contano; arrotondata a 5 minuti. È un'indicazione generica: l'attesa reale dipende dal codice assegnato al triage.

> App **non ufficiale**, non affiliata a Regione FVG, Insiel S.p.A. o alle Aziende sanitarie.
> I dati hanno valenza puramente indicativa. **In caso di emergenza chiama il 112.**

## Schermate

| Informazioni |
|---| 
| ![](docs/06-info.png) |

## Privacy

- Nessun SDK di statistiche, pubblicità, crash reporting; nessun account.
- **Nessuna libreria Google**: niente Google Play Services, niente Google Maps, niente chiavi API.
  (Unica dipendenza con prefisso `com.google` è `guava:listenablefuture`, una singola interfaccia Java richiesta da AndroidX, senza codice di rete.)
- Posizione: chiesta **solo** quando premi "Trova il … più vicino", letta con il `LocationManager` di Android (GPS, fornitore *fused* del sistema su Android 12+, rete se presente), usata **solo sul telefono** per calcolare le distanze, mai salvata né inviata. Funziona anche su GrapheneOS/LineageOS senza Google: primo aggancio GPS fino a 60 s (annullabile); se la posizione non arriva puoi **scegliere il comune** a mano (coordinate medie ricavate dagli open data).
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

### Correzioni locali (`app/src/main/assets/corrections.json`)

Gli open data delle guardie mediche non sempre seguono i trasferimenti annunciati dalle Aziende sanitarie. L'app include un piccolo file di correzioni, applicato dopo il download: voci **modifica** (trovate per id o per comune + parte del campo "presso"; se la sede non si trova, ad es. perché la Regione ha già aggiornato il dataset, la correzione viene ignorata) e voci **aggiungi**. Ogni voce ha la fonte ufficiale e la data, mostrate nella scheda ("Dato corretto da avviso ASFO del 29/04/2026", con link).

| Correzione | Fonte |
|---|---|
| Guardia medica **San Vito al Tagliamento**: da "Hospice, via Scrosoppi" a **Casa della Comunità, Via della Bontà 2** (di fronte all'Ass. "La Nostra Famiglia"); accesso solo chiamando il 116117 | [Avviso ASFO 29/04/2026](https://asfo.sanita.fvg.it/it/avvisi/2026_04_29-00.html) |
| Guardia medica **Spilimbergo**: da "Ospedale, via Raffaello 1" a **Casa della Comunità, Via R. Sanzio 1** (piazzale antistante il Pronto Soccorso); accesso solo chiamando il 116117 | stesso avviso |
| **Nuovi** "Ambulatori di cure primarie per patologie non differibili" (diurni, tutti i giorni 8–20, dal 29/04/2026) a San Vito al Tagliamento e Spilimbergo, segnaposto color verde acqua ed etichetta "DIURNO" | stesso avviso |

Coordinate: OpenStreetMap/Nominatim. Nessun numero di telefono inventato: per gli ambulatori l'avviso non ne indica, quindi l'app propone il 116117.
Verificati e già corretti negli open data (nessuna correzione necessaria): Udine (Casa della Comunità, via San Valentino 18, [avviso ASUFC](https://asufc.sanita.fvg.it/it/avvisi/dist_ud-trasferimento-gm.html)) e San Daniele (via Carducci 5, [avviso ASUFC](https://asufc.sanita.fvg.it/it/avvisi/gm_sd.html)).
Le correzioni sono manuali: vanno ricontrollate periodicamente e possono diventare obsolete.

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
  data/      Modelli, parser JSON (org.json), download con cache, correzione mojibake, correzioni locali, preferiti, impostazioni
  util/      Distanze, stato farmacie (aperta/di turno), orari guardie e festività, posizione
  ui/        Compose: liste dei preferiti e dettagli (ListScreens.kt), primo avvio e scelta preferiti, Info, mappa OSM
app/src/main/assets/corrections.json   Correzioni locali agli open data, con fonte
```

## Limiti noti

- L'endpoint del Pronto Soccorso non è un'API documentata: può cambiare senza preavviso.
- Il dataset farmacie copre solo oggi e domani (aggiornato ogni notte alle 01:00).
- Lo stato "attiva ora" delle guardie mediche è una stima dagli orari testuali e dalle festività nazionali (non considera i patroni locali).
- Le distanze sono in linea d'aria (scelta voluta: nessun servizio di percorsi esterno riceve la tua posizione).
- Correzioni locali manuali: possono diventare obsolete se le Aziende sanitarie spostano di nuovo le sedi.
- I 417 segnaposto delle farmacie nella scelta dei preferiti non sono raggruppati (si può usare l'elenco con ricerca).

## Licenza

GNU GPL v3 o successiva – vedi [LICENSE](LICENSE).
Dati: Regione Autonoma Friuli Venezia Giulia (IODL 2.0); mappe © OpenStreetMap contributors.
