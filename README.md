# Handyscan

Web-App, die aus einem Handyvideo eines großen Blatts (A0–A4) einen zusammengesetzten, entzerrten und maßstabsgetreuen Scan macht (PDF in echter Blattgröße oder JPEG).

Läuft komplett im Browser (OpenCV.js), nichts wird hochgeladen. Seite: https://mboes91.github.io/Handyscan/

Ablauf: Video aufnehmen → Zusammensetzen (Merkmalsabgleich, Subpixel-Feinabgleich, Bündelausgleichung) → Blattecken prüfen, Format wählen → Scan erstellen → PDF/JPEG speichern. Weitere Videos können ergänzt werden.
