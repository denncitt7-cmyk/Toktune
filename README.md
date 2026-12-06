<div align="center">

<img src="docs/icon.png" width="112" alt="Icona TokTune"/>

# TokTune

**Dai video TikTok alle tue orecchie.**
Incolla un link TikTok (o condividilo dall'app) e TokTune lo trasforma in un brano da ascoltare in un player in stile Spotify, con un'interfaccia *liquid glass* leggerissima.

[![Scarica APK](https://img.shields.io/badge/Scarica-TokTune.apk-25F4EE?style=for-the-badge&logo=android&logoColor=white)](https://github.com/denncitt7-cmyk/Toktune/releases/latest/download/TokTune.apk)
&nbsp;
[![Download diretto](https://img.shields.io/badge/oppure-download%20diretto-FFFFFF?style=for-the-badge)](https://github.com/denncitt7-cmyk/Toktune/raw/main/release/TokTune.apk)
&nbsp;
![Android 8+](https://img.shields.io/badge/Android-8.0%2B-FE2C55?style=for-the-badge&logo=android&logoColor=white)
&nbsp;
![Peso](https://img.shields.io/badge/APK-64%20KB-7B5CFF?style=for-the-badge)

</div>

---

## ✨ Funzioni

| | |
|---|---|
| 🔗 **Da link ad audio** | Incolla un link `tiktok.com` o `vm.tiktok.com` e premi *Trasforma in audio*. |
| 📤 **Dal menu Condividi** | In TikTok: *Condividi → Altro → Ascolta con TokTune*. L'audio parte da solo. |
| 🎧 **Player stile Spotify** | Mini player in basso, player a schermo intero con copertina grande, barra di avanzamento, avanti/indietro, casuale e ripeti. |
| 🫧 **Interfaccia liquid glass** | Pannelli in vetro traslucido, sfondo con la copertina sfocata e tinta presa dai suoi colori. |
| 🌙 **Riproduzione in background** | Continua a schermo spento, con i controlli nella notifica e nella schermata di blocco (MediaSession). |
| 📚 **Libreria offline** | Ogni brano viene salvato sul telefono con copertina, titolo e autore: si ascolta anche senza internet. |
| 💾 **Salva in Musica** | Copia l'MP3 in `Musica/TokTune`, visibile in qualsiasi lettore musicale. |
| 🪶 **Leggerissima** | Java puro, **zero librerie esterne**: l'APK pesa circa 64 KB. |

Per i *suoni originali* TokTune usa come titolo la didascalia del video (senza hashtag) e come copertina il fotogramma del video; per i brani musicali usa titolo, artista e copertina della canzone.

## 📲 Installazione

1. Scarica **[TokTune.apk](https://github.com/denncitt7-cmyk/Toktune/releases/latest/download/TokTune.apk)** dal telefono (in alternativa: [download diretto](https://github.com/denncitt7-cmyk/Toktune/raw/main/release/TokTune.apk)).
2. Aprilo e, se Android lo chiede, consenti *Installa app sconosciute* per il browser o il file manager.
3. Al primo avvio consenti le notifiche (servono per i controlli della musica).

Requisiti: Android 8.0 (API 26) o successivo, connessione internet per la conversione.

## 🚀 Come si usa

1. Su TikTok tocca **Condividi → Copia link** (oppure *Condividi → Altro → TokTune*).
2. In TokTune tocca 📋 per incollare, poi **Trasforma in audio**.
3. Il brano compare in cima alla libreria e parte subito. Tocca il mini player per aprire il player completo, trascinalo verso il basso per chiuderlo.
4. Tieni premuto un brano (o tocca ⋮) per *Salva in Musica*, *Apri il video su TikTok*, *Condividi link* o *Elimina*.

## 🛠️ Come funziona

```
link TikTok ──► tikwm.com API ──► URL audio + metadati ──► download MP3 + copertina
                                                              │
                                   memoria privata dell'app ◄─┘
                                              │
                         MediaPlayer + PlayerService (foreground, MediaSession)
```

| File | Ruolo |
|---|---|
| `src/.../MainActivity.java` | Interfaccia: input del link, libreria, mini player, player a schermo intero, gesti e animazioni. |
| `src/.../PlayerService.java` | Riproduzione in background, coda, casuale/ripeti, audio focus, notifica multimediale. |
| `src/.../Resolver.java` | Estrae il link dal testo condiviso, interroga l'API e scarica audio e copertina. |
| `src/.../Library.java` | Libreria salvata in `library.json` nella memoria dell'app. |
| `src/.../Images.java` | Caricamento copertine con cache, sfocatura economica e colore dominante. |
| `res/drawable/glass_*.xml` | Gli effetti vetro: riempimento traslucido, bordo luminoso e riflesso in alto. |

L'effetto vetro usa `RenderEffect` (sfocatura reale) su Android 12+ e una sfocatura "a ingrandimento" sulle versioni precedenti.

## 🧱 Compilare da sorgente

Serve l'Android SDK con `platforms;android-35` e `build-tools;35.0.0`, più un JDK 17+. Nessun Gradle:

```bash
export ANDROID_HOME=/percorso/android-sdk
./build.sh            # produce TokTune.apk firmato
```

Lo script usa `aapt2 → javac → d8 → zipalign → apksigner` e crea una chiave di firma locale (`toktune.keystore`) se non esiste. Ogni push compila anche l'APK con GitHub Actions (scheda *Actions* → artefatto `TokTune-apk`).

## ⚠️ Note

- La conversione usa il servizio gratuito e **non ufficiale** [tikwm.com](https://www.tikwm.com). Se smette di funzionare, va sostituito in `Resolver.java`.
- Scaricare contenuti da TikTok va contro i suoi termini di servizio e molti audio sono protetti da copyright: usa TokTune **solo per ascolto personale**.
- TokTune non è affiliata né approvata da TikTok o Spotify.

## 🤖 Crediti

App progettata, scritta e compilata da **Claude** (Anthropic) su richiesta di [@denncitt7-cmyk](https://github.com/denncitt7-cmyk).

Licenza: [MIT](LICENSE)
