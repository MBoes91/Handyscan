# Handyscan

Web-App, die aus einem Handyvideo eines großen Blatts (A0–A4) einen zusammengesetzten, entzerrten und maßstabsgetreuen Scan macht (PDF in echter Blattgröße oder JPEG).

Läuft komplett im Browser (OpenCV.js), nichts wird hochgeladen. Seite: https://mboes91.github.io/Handyscan/

Ablauf: Video aufnehmen → Zusammensetzen (Merkmalsabgleich, Subpixel-Feinabgleich, Bündelausgleichung) → Blattecken prüfen, Format wählen → Scan erstellen → PDF/JPEG speichern. Weitere Videos können ergänzt werden.

## Android-App

Im Ordner `android/` liegt eine Android-Hülle um dieselbe Web-App. Vorteil: das Zusammensetzen läuft weiter, wenn man die App verlässt oder der Bildschirm ausgeht (Vordergrunddienst mit Benachrichtigung), OpenCV ist eingebaut (offline), PDF/JPEG landen in `Download/Handyscan`, aufgenommene Videos in `Movies/Handyscan`.

Die APK baut GitHub Actions bei jeder Änderung an `index.html` oder `android/` und legt sie als Release ab:
https://github.com/MBoes91/Handyscan/releases/latest/download/Handyscan.apk

Signiert wird mit dem Schlüssel aus dem Repo-Secret `HANDYSCAN_KEYSTORE_B64` (base64 einer JKS-Datei, Alias und Passwörter `handyscan`). Ohne Secret nimmt der Workflow einen Einweg-Schlüssel; dann lässt sich eine neue Version nur nach Deinstallation der alten installieren.
