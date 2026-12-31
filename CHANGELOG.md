# Changelog

## 0.7.6
- Gli sconti regionali sul carburante restano gli stessi anche dal 1 al 31 gennaio 2027 (incluso), come stabilito dalla delibera della Giunta regionale del 29/12/2026. Resta invariato anche il contributo aggiuntivo di 0,05 €/l per i veicoli ibridi.
- Dopo la scadenza degli importi, la sezione Distributori (lista e mappa) mostra un avviso chiaro e i prezzi senza sconto.

## 0.7.5
- I distributori hanno una scelta delle province separata da quella delle farmacie, in Impostazioni → «Cambia le province dei distributori». Ci sono tutte le province italiane, raggruppate per regione (prima Friuli Venezia Giulia, poi Veneto): tocchi una regione per aprire le sue province, con «Seleziona tutta la regione» e il numero di province scelte. La Slovenia resta una voce a parte. Le province già scelte restano, le nuove sono deselezionate. La scelta delle farmacie non cambia.
- Dei file del Ministero vengono tenuti solo i distributori delle province scelte; le altre non compaiono né in elenco né sulla mappa.

## 0.7.4
- Nella scheda di ogni farmacia e parafarmacia, sotto la tabella degli orari, c'è «Modifica orari»: puoi scrivere tu gli orari di lunedì–domenica (fino a due fasce, o «Chiusa»). Restano sul telefono e hanno la precedenza su quelli abituali, tranne il turno o l'orario ufficiale del giorno. In tabella compaiono come «tuo orario». «Trova la farmacia aperta più vicina» li usa anche lei. «Copia su lun–ven» ripete il lunedì sui giorni feriali; «Cancella orari» toglie quelli che hai inserito.

## 0.7.3
- Corretto il crash di Impostazioni → «Cambia le province»: la schermata di scelta si apriva dentro la lista già scorrevole e Android la rifiutava. Adesso si apre a schermo intero, come la scelta del comune, e al salvataggio aggiorna farmacie e distributori senza chiudere l'app.
- Nella tabella degli orari, per 18 farmacie della provincia di Pordenone compare l'orario settimanale abituale raccolto il 5 dicembre 2026 dai siti ufficiali delle farmacie e delle farmacie comunali (orario invernale quando è indicato). Non è un open data: dove manca una fonte affidabile resta «—». Per esempio, alcune farmacie hanno l'orario settimanale, mentre per altre non è disponibile, perché non è stato possibile verificarlo su una pagina ufficiale. Le 21 parafarmacie della provincia restano senza orario settimanale. Le fonti sono in Impostazioni → Informazioni.

## 0.7.2
- L'aggiornamento di farmacie e parafarmacie usa solo le province già scelte (la stessa selezione del carburante). Se Venezia non è tra queste, non scarica più l'anagrafe nazionale del Ministero (circa 11 MB) né i turni dell'Ordine di Venezia. Se i dati sono già nell'app o in una cache ancora valida, non riscarica i file pesanti: all'avvio si aggiornano soprattutto gli orari FVG del giorno, che pesano poco.
- La richiesta delle province, se non le hai ancora scelte, resta la stessa già usata per i distributori, anche all'apertura di Farmacie.

## 0.7.1
- **Elenco Farmacie**: oltre ai preferiti, «Trova la farmacia aperta più vicina» ora mostra la più vicina e altre 4 vicine, anche parafarmacie (secondo il filtro Farmacie / Parafarmacie). Se tra i preferiti non c'è nessuna parafarmacia, un breve suggerimento spiega come aggiungerla dalla mappa.
- **Caricamento più robusto**: ogni fonte (FVG, Veneto, parafarmacie) è indipendente. Se una è rotta o non raggiungibile, le altre e le istantanee incluse nell'app (Veneto, parafarmacie, orari OpenStreetMap) si vedono lo stesso, anche senza rete. Se l'aggiornamento fallisce, riprova da solo dopo 20 secondi e poi dopo 90 secondi, senza bloccare l'app. Una sola operazione per volta per sezione.
- **«Dati non aggiornati»** compare solo quando sono vecchi i dati che cambiano ogni giorno (FVG). Anagrafiche e parafarmacie si ricontrollano in sottofondo senza avvisi. L'anagrafe del Veneto (file da 11 MB) si riscarica al massimo una volta al mese, le parafarmacie una volta a settimana.
- **Tabella orari**: se OpenStreetMap indica che un giorno è chiuso, compare «Chiusa · abituale» invece di «—»; sotto la tabella una riga spiega che i giorni senza dato si completano man mano.
- Test con dati reali (export FVG del 5/12/2026, parafarmacie e OSM inclusi): primo avvio senza rete, aggiornamento da 0.6.0 con preferiti vecchi, fonti rotte, copertura orari.

## 0.7.0
- Nella tabella degli orari di farmacie e guardie mediche si vedono i prossimi 7 giorni (oggi e i 6 successivi), non i giorni già passati. Per le farmacie, se la Regione non ha ancora pubblicato quel giorno, l'app completa la riga con l'orario abituale: quello imparato dalle aperture già viste sul telefono, oppure il tag opening_hours di OpenStreetMap (indicato in grigio come «abituale»). I turni ufficiali restano evidenziati. Non esiste un open data regionale con l'orario ordinario di tutta la settimana: il dataset FVG copre di solito solo oggi e domani, e l'API dell'app Insiel non è un endpoint pubblico. Gli orari OSM coprono una parte delle sedi (circa un farmacia FVG su cinque, poche a Venezia).
- Aggiunte le **parafarmacie** delle province scelte (Pordenone, Udine, Gorizia, Trieste, Venezia) dall'elenco del Ministero della Salute (IODL 2.0). In elenco e sulla mappa sono distinguibili (etichetta «Parafarmacia», segnaposto verde petrolio). Un filtro semplice consente di mostrare Farmacie, Parafarmacie o entrambe. Non sono mai «di turno». Fonti e licenze restano in Impostazioni → Informazioni.


## 0.6.0
- Tolti dai piedi delle liste di Sanità (e dei Distributori) i testi accessori su fonti, orari di aggiornamento e avvertenze. Resta il pulsante «Chiama 112». Se i dati non sono aggiornati compare solo un accenno discreto. Avvertenze e attribuzioni obbligatorie (Regione FVG e Veneto, Ministero della Salute, Ordine dei Farmacisti di Venezia, MIMIT, goriva.si, OpenStreetMap) restano in Impostazioni → Informazioni.
- Tolta la scheda «Info» dalla barra in basso della Sanità. Quello che serviva è in Impostazioni → Informazioni. Il tasto Indietro, da Farmacie o Guardia medica, torna ancora al Pronto soccorso e poi alla home.
- Nei dettagli di farmacie e guardie mediche, oltre allo stato attuale («Aperta fino alle …»), c'è la tabella degli orari da lunedì a domenica, con il giorno di oggi evidenziato. Per le farmacie di turno si vedono date e orari del turno, se ci sono. Il dataset FVG delle farmacie copre in genere solo oggi e domani.
- Tolta la sezione di debug (registro crash con Copia e Cancella). L'APK non è più contrassegnato «-debug» e non è più debuggabile, ma tiene lo stesso identificativo già installato (`it.liberafvg.emergenze.debug`) e la stessa firma, così l'aggiornamento resta sopra la versione precedente e conserva preferiti, province e QR.


## 0.5.2
- La scelta delle province vale anche per i **Distributori**, non solo per le farmacie: Pordenone, Udine, Gorizia, Trieste, Venezia. Se le avevi già scelte, non te le chiede di nuovo. I distributori sloveni vicino al confine restano visibili (la Slovenia è selezionata di default e la puoi togliere dalle Impostazioni). I preferiti fuori dalle province scelte restano in elenco.
- All'apertura dell'app, sanità e carburanti si aggiornano in sottofondo (rispettando le cache già sul telefono). La Home si apre subito; le sezioni mostrano prima i dati già salvati. Le tile della mappa OSM non vengono scaricate all'avvio.
- Tolto il banner «Sconto solo nei distributori aderenti. Perché?» sopra la lista e la mappa dei Distributori. Lo sconto funziona come prima; la spiegazione resta in Informazioni.
- Test sul filtro delle province (inclusi preferiti e Slovenia) e sulla migrazione della scelta già salvata.


## 0.5.1
- Sulla mappa dei Distributori il prezzo accanto ai pallini (non solo ai preferiti) è di nuovo leggibile: sfondo scuro arrotondato e testo bianco, come prima, quando lo zoom è abbastanza alto. Tutte le pompe restano visibili.
- Il tasto o il gesto Indietro del telefono torna alla schermata precedente e non chiude più l'app, tranne quando sei già sulla schermata iniziale. Chiude prima schede, dettagli e sottomenu; dalla mappa dei Distributori torna alla lista; da Farmacie, Guardia medica o Informazioni torna al Pronto soccorso, poi alla home.
- Tolta l'icona della casetta in alto a sinistra. Per tornare indietro si usa il tasto Indietro del telefono; l'ingranaggio delle Impostazioni resta a destra.
- Test sul comportamento del tasto Indietro.


## 0.5.0
- Sulla mappa dei **Distributori** si vedono sempre tutte le pompe (niente più limite di 80 segnaposto, che resta solo per le farmacie). I punti usano un disegno più leggero, adatto anche a un telefono con poca memoria. Nella scelta dei preferiti dei distributori non compare più «Mostra altre»: l'elenco è completo e cercabile.
- Aggiunti i prezzi dei distributori in **Slovenia**, nella fascia di circa 30 km dal confine (circa 110 impianti, dall'Isonzo a Capodistria). Fonte: [goriva.si](https://goriva.si/), portale ufficiale della Repubblica di Slovenia; riuso libero con attribuzione. L'app interroga centri fissi, senza inviare la tua posizione, e tiene una copia sul telefono (al massimo ogni 12 ore). Lo sconto regionale FVG non si applica. Sulla mappa i punti sloveni sono verde petrolio; in Informazioni c'è anche la nota sul tetto dei prezzi fuori autostrada.
- Alla prima apertura delle **Farmacie** (e al primo avvio, nel passo 3) l'app chiede quali province ti interessano: Pordenone, Udine, Gorizia, Trieste e Venezia. Poi mostra solo quelle. Si può cambiare la scelta nelle Impostazioni. L'anagrafe del Veneto non include più Treviso: se avevi una farmacia di Treviso tra i preferiti, non comparirà più in elenco.
- I preferiti delle farmacie compaiono subito all'apertura (sono salvati come piccole schede complete, non solo come codice). Il resto dell'elenco si carica in sottofondo, con la scritta «aggiornamento…». Le aperture successive rileggono un file già filtrato e compatto, senza rianalizzare il grande elenco regionale o il CSV nazionale.
- Test sul salvataggio immediato dei preferiti, sul filtro delle province, sui prezzi sloveni e sulla nuova copertura «solo Venezia».


## 0.4.1
- Le farmacie del Veneto sono limitate alle province di **Venezia** e **Treviso** (544 invece di circa 1.570), sia nell'istantanea inclusa sia negli aggiornamenti. I turni restano solo per la provincia di Venezia.
- La sezione Farmacie è più leggera e dovrebbe aprirsi prima: l'elenco parte dai dati già sul telefono, il file nazionale del Ministero (se viene aggiornato) è letto a pezzi senza tenerlo tutto in memoria, e sulla mappa si mostrano al massimo 80 segnaposto alla volta (zoomando se ne vedono altri). Nell'elenco, se ce ne sono tanti, compare «Mostra altre».
- Se qualcosa va storto, l'app cerca di mostrare un messaggio invece di chiudersi. Nelle Impostazioni, in fondo a Informazioni, può comparire l'ultimo errore salvato solo sul telefono, con i pulsanti «Copia» e «Cancella».
- Test sul filtro Venezia/Treviso, sul limite dei segnaposto e sul registro degli errori.

## 0.4.0
- L'app si chiama **Utilità FVG** (prima «Emergenze FVG Libera»). Stesso pacchetto e stessa firma: si installa sopra la versione precedente senza perdere preferiti e QR. Nuova icona (aquila del Friuli Venezia Giulia).
- Nella schermata iniziale c'è un pulsante **QR Carburante**, che apre direttamente il QR dello sconto salvato sul telefono (o chiede di sceglierne uno screenshot, come prima).
- La sezione **Carburante** si chiama ora **Distributori** e ha solo **Lista** e **Mappa**. Il QR non è più in quella sezione.

## 0.3.1
- All'apertura i preferiti e le liste usano subito i dati già salvati sul telefono, poi si aggiornano in sottofondo (comparirà una piccola scritta «aggiornamento…»). Se il download fallisce restano i dati precedenti.
- I Pronto Soccorso del Friuli e del Veneto si aggiornano in parallelo: uno non fa più aspettare l'altro.
- Le farmacie del Veneto partono dall'istantanea inclusa nell'app, senza aspettare il file nazionale del Ministero.
- I dati scaricati stanno in una cartella che Android non svuota per fare spazio (non più insieme alle tile della mappa). Se c'era una cache nella vecchia posizione, viene spostata tenendo la data di aggiornamento.
- L'aggiornamento giornaliero delle colonnine OSM parte quando si apre la sezione Carburante, così non ritarda i preferiti della Sanità.
- Test sulla migrazione della cache, sull'uso dell'istantanea delle farmacie venete e sui testi «Caricamento…» / «aggiornamento…».

## 0.3.0
- La sezione **Sanità** include anche il **Veneto**, accanto al Friuli Venezia Giulia, nelle stesse liste, mappe e preferiti.
- **Pronto Soccorso Veneto:** dati del portale regionale «Situazione nei Pronto Soccorso» (senza login). Per ogni sede si vedono le persone in attesa e in trattamento, divise in cinque colori (rosso, arancione, giallo, verde, bianco). Il Veneto **non pubblica i minuti di attesa**: l'app non li inventa e non mostra «attesa media». Fonte citata, con l'avvertenza già presente. I punti di primo intervento stagionali (Caorle, Bibione, Cavallino e, se comparissero, anche Malcesine, Auronzo, Lonigo) sono indicati come «stagionale»; si mostrano solo se il portale li elenca. Alcuni ospedali possono mancare se assenti dal portale ufficiale (es. Legnago, Montagnana, Schiavonia al momento della ricerca). Aggiornamento al massimo ogni 15 minuti.
- **Farmacie Veneto:** anagrafe del Ministero della Salute (solo quelle attive, licenza IODL 2.0). Un'istantanea è inclusa nell'app e può essere aggiornata una volta al giorno. I **turni** arrivano solo per la **provincia di Venezia**, dall'elenco settimanale dell'Ordine dei Farmacisti di Venezia (ODC-BY 1.0). Nelle altre province le farmacie compaiono in mappa senza orari e senza scritte come «chiusa» o «non di turno».
- **Guardie mediche Veneto:** non c'è un elenco regionale aperto. È inclusa una lista curata delle sedi **ULSS 2 Marca Trevigiana** e **ULSS 4 Veneto Orientale** (verifica 22/11/2026), con il **116117** in evidenza. Per l'ULSS 4 il Comune di Jesolo indica anche il 0421 484500; gli indirizzi civici ufficiali non risultano pubblicati, quindi in mappa compare il comune, non l'ingresso.
- Test sul parser HTML dei Pronto Soccorso veneti, sull'anagrafe e sui turni di Venezia, e sull'elenco curato delle guardie.


## 0.2.3
- Correzione: installando sopra la 0.2.1, la cache dei prezzi di oggi (solo FVG) veniva considerata ancora valida e i distributori del Veneto non comparivano. Ora la cache ha una versione di schema e l'area coperta («FVG_VENETO»): se non corrispondono, al prossimo avvio si riscaricano i file ufficiali, senza aspettare 24 ore.
- Se i dati arrivano dal fallback cruscotto (solo FVG) vengono segnati come parziali e al prossimo avvio si ritenta il CSV ufficiale.
- Stesso criterio per le colonnine OSM: una cache vecchia solo FVG non blocca l'elenco FVG+Veneto già incluso nell'app, e si può riprovare Overpass anche nello stesso giorno.
- Test: invalidazione della cache al cambio di schema o di area; cache parziale cruscotto; aggiornamento OSM se l'area non è coperta.

## 0.2.2
- La sezione **Carburante** include anche il **Veneto** (province BL, PD, RO, TV, VE, VI, VR): stessi prezzi MIMIT, stessa cache giornaliera. La **Sanità** resta solo FVG.
- Lo sconto regionale si applica solo agli impianti del FVG. Nei distributori del Veneto compare soltanto il prezzo, senza la riga dello sconto. L'elenco dei comuni di residenza resta quello FVG; è possibile scegliere «Non risiedo in Friuli Venezia Giulia», che nasconde tutti i riferimenti allo sconto.
- Se lo sconto si applica, il **prezzo scontato diventa quello in evidenza** (lista, mappa e dettaglio), con sotto il prezzo «senza sconto» e la dicitura «indicativo».
- Colonnine OSM: l'istantanea e l'aggiornamento una volta al giorno coprono FVG e Veneto (confini amministrativi interi, senza la posizione dell'utente).
- Mappa: i segnaposto si disegnano solo nella zona visibile; a zoom basso restano dei puntini senza etichetta, per restare fluida anche con migliaia di impianti.
- Dalla schermata iniziale spariscono l'avviso «App non ufficiale…» e la riga della versione: si trovano in fondo alle **Impostazioni**, nel blocco Informazioni.
- Nei dettagli del distributore compare la provincia (e la regione).
- Fallback cruscotto-italia (se i CSV MIMIT non rispondono): resta limitato ai comuni FVG, perché una richiesta per ogni comune del Veneto sarebbe troppo lenta. In quel caso i distributori veneti potrebbero mancare finché non torna il file ufficiale.
- Test: filtro province FVG+Veneto (e scarto di altre regioni), nessun sconto sugli impianti veneti, opzione «non residente», prezzo di riferimento scontato, interrogazione Overpass su IT-36 e IT-34.

## 0.2.1
- Interfaccia della sezione Carburante semplificata: in basso solo tre pulsanti grandi (Lista, Mappa, Mostra QR). Se non c'è un QR, «Mostra QR» invita a sceglierne uno; altrimenti si apre a schermo intero.
- Impostazioni uniche per tutta l'app (ingranaggio in alto e dalla schermata iniziale): comune di residenza, carburante del veicolo (Benzina, Diesel, GPL, Elettrica, Metano, Idrogeno), opzione ibrido (solo per benzina e diesel), QR e scelta iniziale dei preferiti della Sanità. Il pulsante «Cambia comune» è uscito dalla scheda Carburante.
- Al primo ingresso in Carburante si scelgono comune e carburante una volta sola, in due passi brevi; poi si cambiano solo dalle Impostazioni.
- Lista dei preferiti: scheda con nome, distanza in linea d'aria e il prezzo del *tuo* carburante in grande (self, oppure servito con etichetta). Se lo sconto si applica, sotto compare «con sconto circa X,XXX €/l». I dettagli, al tocco, mostrano solo i carburanti davvero presenti (niente «non disponibile»).
- Avviso sullo sconto ridotto a una riga, con «Perché?» per la spiegazione completa.
- La mappa mostra solo i punti che vendono il carburante dell'utente, con il prezzo sul segnaposto (le etichette si nascondono se lo zoom è basso).
- Colonnine elettriche e (se ci sono) punti idrogeno da OpenStreetMap (ODbL): un'istantanea è inclusa nell'app; al primo avvio di ogni giorno (calendario Europe/Rome) l'app può aggiornare l'elenco dell'intero FVG, senza inviare la posizione. Se lo scaricamento non riesce, restano i dati già presenti. In scheda: «dati OSM aggiornati al …». Per rigenerare l'istantanea: `tools/aggiorna_osm.sh`.
- Test: filtro del carburante dell'utente, omissione dei prezzi mancanti, sconto solo su benzina e diesel, parsing Overpass/istantanea, aggiornamento una sola volta al giorno (stesso giorno = niente, giorni saltati = una richiesta all'apertura successiva).


## 0.2.0
- Schermata iniziale con due sezioni, **Sanità** (invariata) e **Carburante**. Dalla barra in alto si torna sempre alla scelta iniziale.
- Nuova sezione **Carburante**: mappa OpenStreetMap di tutti i distributori del FVG (open data MIMIT, anagrafica + prezzi «alle 8»), scaricati al massimo una volta al giorno e conservati in cache. Se la rete manca si mostrano gli ultimi dati con la data dell'aggiornamento.
- Come per il Pronto Soccorso: al primo ingresso si sceglie il comune di residenza e i distributori preferiti dalla mappa; poi la sezione si apre sulla lista dei preferiti, con dettagli al tocco (bandiera, indirizzo, prezzi self/servito e orario di aggiornamento, distanza in linea d'aria calcolata sul telefono).
- Avviso sempre visibile: lo sconto regionale vale solo nei distributori aderenti (chiedere al gestore; l'elenco aggiornato è nell'app ufficiale della Regione). Non esiste un elenco pubblico aggiornato degli aderenti, quindi la mappa mostra tutti gli impianti FVG.
- Sconto indicativo: tabella inclusa di tutti i comuni FVG e della relativa Area (portale regionale). Importi DGR 1400/2026 (1/10–31/12/2026): Area 2 benzina 0,22 €/l e gasolio 0,16 €/l, Area 1 0,29/0,20, Area 0 0,39/0,30, più 0,05 €/l opzionale per i veicoli ibridi (L.R. 14/2010). Dopo il 31/12/2026 gli importi non vengono più applicati e compare «importi da verificare». Nessuno sconto su GPL e metano. I prezzi «con sconto» sono etichettati come indicativi.
- Un solo QR: si sceglie lo screenshot del QR dell'app ufficiale con il selettore di sistema (nessun permesso di storage); la copia resta nella memoria privata dell'app, si mostra a schermo intero con luminosità massima, si può sostituire o eliminare. L'app ufficiale resta il riferimento.
- Test: parsing CSV MIMIT (filtro FVG, self/servito, data più recente), comune→area e calcolo dello sconto (anche dopo la scadenza), freschezza della cache giornaliera.


## 0.1.3
- Correzione orari della guardia medica di San Vito al Tagliamento (Casa della Comunità): notte 20–8 dal lunedì al venerdì; dal sabato alle 8 fino al lunedì alle 8 senza interruzioni (sabato e domenica aperta 24 ore); festivi e prefestivi come il fine settimana. Sostituisce il "dalle 10" del sabato presente negli open data della Regione. Fonte: avviso ASFO del 29/04/2026, orari verificati il 20/11/2026.
- Le altre correzioni (Spilimbergo e ambulatori diurni 8–20) non cambiano.
- Test: stato aperta/chiusa della guardia di San Vito (sabato 09:00 aperta, mercoledì 10:00 chiusa, mercoledì 21:00 aperta, lunedì 07:00 aperta, ecc.).

## 0.1.2
- Interfaccia più semplice e intuitiva: al primo avvio si scelgono i preferiti sulla mappa (Pronto Soccorso; guardie mediche e farmacie facoltative), anche da elenco cercabile per comune; poi ogni sezione si apre sulla lista dei preferiti. I dettagli si aprono toccando la scheda.
- Scheda Pronto Soccorso: "in attesa" / "in trattamento" in evidenza e "Attesa media: circa N minuti" (media pesata per pazienti); nel dettaglio la tabella completa per codice colore, Indicazioni, Chiama.
- "Trova il più vicino": Pronto Soccorso; guardia medica attiva ora; farmacia aperta ora. "Aggiungi o togli dalla mappa" per cambiare i preferiti; "Rifai la scelta iniziale" in Info.
- **Correzioni locali** agli open data (`assets/corrections.json`, con fonte e data mostrate nella scheda): guardie mediche di San Vito al Tagliamento e Spilimbergo trasferite nelle Case della Comunità; aggiunti i nuovi ambulatori diurni 8–20 per patologie non differibili (avviso ASFO del 29/04/2026).
- Test: correzioni (modifica, aggiunta, idempotenza, sede già aggiornata ignorata) e attesa media riassuntiva.

## 0.1.1
- Posizione robusta senza Google (GrapheneOS/LineageOS): ultima posizione nota (<10 min) per risposta immediata, poi GPS + fornitore "fused" del sistema (Android 12+) + rete se presente, in parallelo (`getCurrentLocation` su Android 11+ e `requestLocationUpdates`). Attesa fino a 60 s con avanzamento ("Ricerca posizione GPS… N s") e pulsante Annulla. Messaggi specifici: localizzazione spenta, solo posizione approssimativa, GPS spento, nessun segnale (prova all'aperto).
- Scelta manuale del comune se la posizione non arriva (coordinate medie ricavate dagli open data già scaricati).
- Ogni sezione si apre sulla mappa; tocco su un segnaposto = scheda dettagli con "Aggiungi/Rimuovi dai preferiti". La lista mostra solo i preferiti (salvati solo sul telefono).
- Pronto Soccorso: tabella come l'app regionale (In attesa / In trattamento / Tempo medio attesa sempre visibile, Totale pazienti). Test di regressione che confronta ogni dipartimento con il JSON grezzo (campione delle 01:10 con San Vito al Tagliamento).
- Id stabile per le sedi di guardia medica (necessario per i preferiti).

## 0.1.0
- Prima versione: Pronto Soccorso, Guardia medica, Farmacie, mappe OpenStreetMap, nessun tracker.
