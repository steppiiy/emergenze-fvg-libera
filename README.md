# Emergenze FVG Libera

App Android **libera e senza tracker** che, al primo schermo, lascia scegliere tra due sezioni per il Friuli Venezia Giulia:

- **Sanità**
  - **Pronto Soccorso** – pazienti presenti, in attesa e in visita per codice colore (rosso, arancione, azzurro, verde, bianco) e attesa media.
  - **Guardia medica** (continuità assistenziale) – sedi (con correzioni da avvisi ufficiali e i nuovi ambulatori diurni), orari, comuni serviti, stima "attiva ora", chiamata al **116117**.
  - **Farmacie** – aperte ora e di turno, orari di oggi e domani.
- **Carburante** – prezzi dei distributori in FVG e in Veneto (open data MIMIT), prezzo indicativo con lo sconto regionale (solo FVG) e spazio per lo screenshot del QR dell'app ufficiale.

### Come si usa

All'apertura si sceglie **Sanità** o **Carburante**. Il pulsante Home in alto a sinistra riporta sempre a questa scelta.

Nella sezione **Sanità**, al **primo ingresso** l'app mostra la mappa e chiede quali **Pronto Soccorso** aggiungere ai preferiti (tocco sul segnaposto, che diventa giallo; in alternativa un **elenco** cercabile per comune), poi, facoltativamente, guardie mediche e farmacie. Da lì in poi ogni sotto-sezione si apre sulla **lista dei preferiti**:

- scheda Pronto Soccorso: numeri **in attesa** / **in trattamento** e **"Attesa media: circa N minuti"**; toccando la scheda si apre il dettaglio con la tabella completa per codice colore, **Indicazioni stradali** e **Chiama**;
- guardia medica: stato "aperta adesso" (indicativo), orari, comuni serviti, **Chiama 116117**; farmacie: aperta/di turno ora, Chiama, Indicazioni;
- **Trova il … più vicino** (Pronto Soccorso; sede di guardia medica attiva ora; farmacia aperta ora) con il pulsante per aggiungerlo ai preferiti;
- **Aggiungi o togli dalla mappa** riapre la scelta dei preferiti; **Chiama 112** sempre in alto.

Nella sezione **Carburante**, al primo ingresso si scelgono il **comune di residenza** in FVG (oppure «Non risiedo in Friuli Venezia Giulia») e il **carburante del veicolo** (una volta sola; poi si cambiano dalle **Impostazioni**, l'ingranaggio in alto). La sezione ha tre pulsanti in basso: **Lista**, **Mappa** e **Mostra QR**.

- nella lista ogni preferito mostra nome, distanza in linea d'aria e il **prezzo del tuo carburante** in grande (self, oppure servito). Se lo sconto si applica (residenza in FVG e distributore in FVG), il prezzo scontato è quello in evidenza, con sotto «senza sconto …» e la dicitura «indicativo». Nei distributori del Veneto, o se non si vive in FVG, resta il prezzo normale. Al tocco si vedono solo i prezzi realmente presenti e la provincia;
- la mappa mostra solo i punti che vendono il tuo carburante, con il prezzo sul segnaposto (quello scontato, se si applica; le etichette spariscono se sei molto allontanato, e i segnaposto fuori dalla zona visibile non vengono disegnati);
- l'avviso sullo sconto è una riga breve, con **Perché?** per i dettagli;
- **Mostra QR** apre a schermo intero il QR salvato, oppure chiede di sceglierne uno se ancora non c'è. Lo screenshot dell'app ufficiale si sceglie con il selettore di sistema (nessun permesso di archiviazione) e resta solo sul telefono. L'app ufficiale resta il riferimento.

Per **elettrica** e **idrogeno** le posizioni arrivano da OpenStreetMap (nessun prezzo): un'istantanea è inclusa nell'app e, al primo avvio di ogni giorno, può essere aggiornata per tutto il FVG e il Veneto senza inviare la posizione.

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
- Le richieste ai server scaricano sempre le liste complete: non contengono dati personali né posizione. Il comune di residenza, l'opzione veicolo ibrido, i preferiti e lo screenshot del QR dello sconto restano solo su questo telefono.
- Mappe OpenStreetMap via [osmdroid](https://github.com/osmdroid/osmdroid): il telefono scarica le tile da `tile.openstreetmap.org` (che vede IP e zona di mappa visualizzata). User-agent identificabile come richiesto dalla [policy OSM](https://operations.osmfoundation.org/policies/tiles/); cache tile nella memoria privata dell'app.
- `allowBackup=false`, regole di data extraction che escludono tutto, solo HTTPS (`usesCleartextTraffic=false`).
- Niente blob "dependency metadata" di Google nell'APK (`dependenciesInfo` disattivato, come richiesto da F-Droid).

## Fonti dei dati

| Sezione | Fonte | Licenza | Cache nell'app |
|---|---|---|---|
| Pronto soccorso | `https://servizionline.sanita.fvg.it/tempiAttesaService/tempiAttesaPs` (servizio pubblico del sito regionale "Tempi di attesa PS") | nessuna licenza dichiarata – uso di consultazione con attribuzione | ≥ 5 minuti, anche premendo "aggiorna" |
| Farmacie | Open data Regione FVG, dataset `jbxd-m6xe` – `https://www.dati.friuliveneziagiulia.it/resource/jbxd-m6xe.json` | IODL 2.0 | 6 ore (aggiornamento manuale ≥ 1 min) |
| Guardie mediche | Open data Regione FVG, dataset `my2j-r3t4` – `https://www.dati.friuliveneziagiulia.it/resource/my2j-r3t4.json` | IODL 2.0 | 6 ore (aggiornamento manuale ≥ 1 min) |
| Distributori e prezzi | Open data MIMIT «Prezzi praticati e anagrafica degli impianti» (`anagrafica_impianti_attivi.csv`, `prezzo_alle_8.csv`) – [scheda del dataset](https://www.mimit.gov.it/it/open-data/elenco-dataset/carburanti-prezzi-praticati-e-anagrafica-degli-impianti). Copre FVG e Veneto. Eventuale fallback: [cruscotto-italia.dati.gov.it](https://cruscotto-italia.dati.gov.it/) (stessa fonte, **solo comuni FVG**: una richiesta per comune sarebbe troppo lenta per tutto il Veneto) | IODL 2.0 | 24 ore (al massimo un download al giorno) |
| Aree e importi dello sconto regionale | Tabella dei comuni inclusa nell'app, da [carburanti.regione.fvg.it/riduzioni.asp](https://carburanti.regione.fvg.it/riduzioni.asp); importi della DGR 1400/2026 (BUR n. 40 del 7/10/2026), in vigore dal 1/10/2026 al 31/12/2026; extra ibrido L.R. 14/2010, art. 3, comma 7 | dati pubblici regionali | inclusa nell'app (dopo il 31/12/2026 non si applicano più gli importi scaduti) |
| Colonnine elettriche e punti idrogeno | OpenStreetMap, interrogazione Overpass sull'intera area di FVG e Veneto (confini ISO3166-2, mai la posizione; istantanea inclusa nell'app, aggiornamento al primo avvio del giorno) | ODbL | istantanea in `assets/osm_ricarica_fvg.json`; cache locale dopo un aggiornamento riuscito (al massimo una richiesta al giorno, calendario Europe/Rome) |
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
./tools/aggiorna_osm.sh          # (opzionale) rigenera l'istantanea OSM delle colonnine
```

L'APK di debug ha id `it.liberafvg.emergenze.debug` e può stare accanto alla futura versione release.

## Struttura

```
app/src/main/java/it/liberafvg/emergenze/
  data/      Modelli, parser JSON e CSV MIMIT, download con cache, correzione mojibake, correzioni locali, sconto regionale, preferiti, impostazioni, QR
  util/      Distanze, stato farmacie (aperta/di turno), orari guardie e festività, posizione
  ui/        Compose: schermata iniziale, liste dei preferiti e dettagli (ListScreens.kt, CarburantiScreens.kt), primo avvio e scelta preferiti, Info, mappa OSM
app/src/main/assets/corrections.json   Correzioni locali agli open data, con fonte
app/src/main/assets/comuni_aree.json   Comuni FVG e area di contribuzione (residenza)
app/src/main/assets/osm_ricarica_fvg.json  Istantanea OSM colonnine/idrogeno FVG+Veneto (ODbL)
tools/aggiorna_osm.sh                  Rigenera l'istantanea OSM
```

## Limiti noti

- L'endpoint del Pronto Soccorso non è un'API documentata: può cambiare senza preavviso.
- Il dataset farmacie copre solo oggi e domani (aggiornato ogni notte alle 01:00).
- Lo stato "attiva ora" delle guardie mediche è una stima dagli orari testuali e dalle festività nazionali (non considera i patroni locali).
- Le distanze sono in linea d'aria (scelta voluta: nessun servizio di percorsi esterno riceve la tua posizione).
- Correzioni locali manuali: possono diventare obsolete se le Aziende sanitarie spostano di nuovo le sedi.
- I molti segnaposto delle farmacie e dei distributori (FVG e Veneto) nella scelta dei preferiti non sono raggruppati (si può usare l'elenco con ricerca; sulla mappa si disegnano solo quelli nella zona visibile).
- Non esiste un elenco pubblico aggiornato dei soli distributori aderenti allo sconto regionale: la mappa mostra tutti gli impianti FVG e Veneto e chiede di verificare dal gestore. Lo sconto indicativo vale solo in FVG. L'app ufficiale della Regione resta il riferimento anche per il QR (qui se ne conserva solo uno screenshot, che potrebbe non restare valido).
- I prezzi MIMIT sono quelli «praticati alle 8» del giorno di estrazione, non in tempo reale. Lo sconto mostrato è indicativo e, dopo il 31/12/2026, gli importi della DGR 1400/2026 non vengono più applicati.
- Le colonnine e i punti idrogeno dipendono da OpenStreetMap: l'app parte da un'istantanea e, se aperta, può aggiornarla una volta al giorno (intera area FVG e Veneto, mai la posizione). Se un giorno l'app non viene aperta, non succede nulla; se lo scaricamento fallisce restano i dati già presenti. Una colonnina nuova può comparire il giorno in cui si apre l'app dopo la modifica su OSM.
- Se i CSV ufficiali MIMIT non rispondono, il fallback cruscotto-italia copre solo i comuni FVG: i distributori del Veneto potrebbero mancare, e al prossimo avvio si ritenta il file ufficiale (la cache parziale non resta bloccata per 24 ore).

## Licenza

GNU GPL v3 o successiva – vedi [LICENSE](LICENSE).
Dati: Regione Autonoma Friuli Venezia Giulia (IODL 2.0); Ministero delle Imprese e del Made in Italy – prezzi carburanti (IODL 2.0); mappe © OpenStreetMap contributors.
