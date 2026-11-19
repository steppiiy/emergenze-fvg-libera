# Changelog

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
