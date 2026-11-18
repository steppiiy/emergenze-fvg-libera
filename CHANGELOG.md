# Changelog

## 0.1.1
- Posizione robusta senza Google (GrapheneOS/LineageOS): ultima posizione nota (<10 min) per risposta immediata, poi GPS + fornitore "fused" del sistema (Android 12+) + rete se presente, in parallelo (`getCurrentLocation` su Android 11+ e `requestLocationUpdates`). Attesa fino a 60 s con avanzamento ("Ricerca posizione GPS… N s") e pulsante Annulla. Messaggi specifici: localizzazione spenta, solo posizione approssimativa, GPS spento, nessun segnale (prova all'aperto).
- Scelta manuale del comune se la posizione non arriva (coordinate medie ricavate dagli open data già scaricati).
- Ogni sezione si apre sulla mappa; tocco su un segnaposto = scheda dettagli con "Aggiungi/Rimuovi dai preferiti". La lista mostra solo i preferiti (salvati solo sul telefono).
- Pronto Soccorso: tabella come l'app regionale (In attesa / In trattamento / Tempo medio attesa sempre visibile, Totale pazienti). Test di regressione che confronta ogni dipartimento con il JSON grezzo (campione delle 01:10 con San Vito al Tagliamento).
- Id stabile per le sedi di guardia medica (necessario per i preferiti).

## 0.1.0
- Prima versione: Pronto Soccorso, Guardia medica, Farmacie, mappe OpenStreetMap, nessun tracker.
