---
name: deploy
description: Backend oder Dashboard auf die Leo Cloud deployen – Backup prüfen, ./scripts/deploy-cloud.sh backend|dashboard, danach Agent live-check und Wiki. Verwenden bei „deploy das Backend“, „bring das live“, „Dashboard deployen“, „neue Quizfragen online stellen“ oder nach Server-Änderungen.
---

# Deploy (Leo Cloud)

Quellen: `docs/wiki/komponenten/deployment.md`, `docs/wiki/befehle.md`, `docs/wiki/stolperfallen/backend.md`.

## Grenzen
- **Deploy, Push und Merge nur nach Rückfrage** bei Basti – jedes Mal.
- **Live-Datenbank nur lesen.** Backups per kubectl, Schreibzugriffe und Passwort-Eingaben macht Basti selbst; Befehle nur vorbereiten.
- Keine Passwörter, Schlüssel oder Tokens in Code, Doku oder Commits (liegen in Bitwarden „Challengr“ und Kubernetes-Secrets).
- Die Schule nicht nennen (Ausnahme: Server-URL).

## Checkliste
1. **Was geht raus?** Commits seit dem letzten Deploy (`docs/wiki/ueberblick.md`, `docs/wiki/log.md`). Alles committet? Neue Tabellen, Spalten, Umgebungsvariablen, Endpunkte?
2. **Reihenfolge mit der App:** neue Challenges/Nachrichtentypen erst deployen, wenn die meisten Tester den neuen Build haben; Figuren/Skins/Sticker zuerst deployen (`stolperfallen/testflight.md`).
3. **Backup** in `~/Developer/ChallengrProjekt/Backups/` prüfen (`ls -t … | head`). **Bei neuen Tabellen oder Spalten Pflicht** – fehlt ein frisches, Basti diesen Befehl geben (er führt ihn selbst aus):
   `kubectl -n student-it220257 exec deploy/challengr-postgres -- pg_dump -U postgres postgres | gzip > ~/Developer/ChallengrProjekt/Backups/challengr-$(date +%Y%m%d-%H%M)-vor-<anlass>.sql.gz`
4. **Neue Umgebungsvariablen?** `deploy-cloud.sh` macht nur `rollout restart` → vorher braucht es `kubectl apply -f k8s/backend.yaml`, neue Secrets legt Basti an.
5. **Rückfrage an Basti:** „Backend/Dashboard jetzt deployen?“
6. **Deployen:** `./scripts/deploy-cloud.sh backend|dashboard|both` (baut inkl. Backend-Tests; braucht Docker Desktop und kubectl-Kontext `leocloud`).
   Lange Ausgabe über `node ~/basti-os/werkzeuge/kurz.mjs -- …`.
7. **Kontrolle:** Agent `live-check` – im Auftrag mitgeben, was neu ist (Spalten, Tabellen, Endpunkte, Umgebungsvariablen).
8. **Wiki einarbeiten:** Agent `doku-pfleger` mit Deploy-Zeit, Commit, Backup-Datei, Ergebnis von `live-check`.
