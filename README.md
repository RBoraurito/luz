<p align="center">
  <img src="docs/images/luz.svg" width="76" height="76" alt="">
</p>

<h1 align="center">Luz</h1>

<p align="center">
  <strong>A voice-guided Android home screen for people with low vision</strong><br>
  Android 5.0+ &nbsp; · &nbsp; Spanish voice commands &nbsp; · &nbsp; Version 0.3.0
</p>

<p align="center">
  <a href="#quick-start">Quick start</a> &nbsp; · &nbsp;
  <a href="docs/guide.md">Reader and caregiver guide</a> &nbsp; · &nbsp;
  <a href="docs/development.md">Development</a>
</p>

A reader can rest a finger anywhere on the screen for a second, lift it, and ask for a reading. Luz announces one title at a time. The reader can ask for the next title, start listening, or return to a saved passage without finding a small button.

<p align="center">
  <img src="docs/images/home.png" width="31%" alt="Luz home screen with a large yellow Talk button and six reading categories">
  <img src="docs/images/articles.png" width="31%" alt="The first of 30 articles is available offline, with Previous, Listen and Next controls">
  <img src="docs/images/reader.png" width="31%" alt="A reading on passage three of fourteen with speed, restart and pause controls">
</p>

## What you can listen to

| Collection | How it works |
| --- | --- |
| Daily Gospel | Reads the passage for the tablet’s date from [Vatican News](https://www.vaticannews.va/es/evangelio-de-hoy.html). |
| Opus Dei | Checks the [Dominican edition](https://opusdei.org/es-do/page/publicaciones-recientes/) daily and keeps the latest 30 titles. |
| Encyclicals | Reads Vatican texts in short passages, with adjustable speed and a saved position. |
| Meditations | Opens selected YouTube videos, including [Don José Brage’s daily meditations](https://www.youtube.com/@DonJoseBrageMeditacionDiaria). |
| Audiobooks | Opens Google Play Books. An optional, experimental accessibility service supports voice navigation. |
| Personal readings | Reads imported text, including text extracted from PDFs with the macOS helper. |

## Quick start

### Try the browser preview

Use JDK 17, Bash, `curl` and `shasum`. On macOS, install the Xcode command line tools for the WebKit reader. The first run downloads two Java libraries and verifies their checksums.

```sh
git clone git@github.com:RBoraurito/luz.git
cd luz
./scripts/preview.sh
```

Open [Luz](http://127.0.0.1:8765/) and type **Una pausa para dar gracias** to try the built-in meditation. Try **pausa**, **seguir** and **inicio**. The [catalog editor](http://127.0.0.1:8765/panel/) runs on the same computer.

The preview shares Android’s command parser. Live Opus Dei articles need an internet connection. Other web examples depend on local source snapshots, which are excluded from Git. Use Android to test live Gospel readings, Play Books and the home screen.

### Build for Android

Use JDK 17, Android SDK Platform 35 and Build Tools 35.0.0. Set `ANDROID_HOME` to the SDK directory and put `adb` on your path.

```sh
./scripts/test.sh
./scripts/build.sh
adb install -r build/Luz.apk
```

Open Luz as a regular app first. Choose a Spanish voice under **Ajustes → Voz de lectura**. Test a saved reading in airplane mode before making Luz the default home screen. The [setup guide](docs/guide.md) explains how to switch back.

## Offline reading and privacy

Luz stores text and uses Android’s speech engine to read it aloud. A downloaded Spanish voice lets the reader listen offline. Dictation is activated one command at a time and may send audio to the device’s speech provider.

- **Saved readings** have an 8 MiB budget for downloadable text. After a calendar month without use, Luz removes the local text and keeps the title, link and position. If space runs out sooner, it evicts the least recently used copies first.
- **Recent articles** have a separate 4 MiB budget. Android schedules downloads on unmetered networks. A saved article uses one copy across both collections.
- **Original text without a link** stays on the device. Originals, metadata and app files take additional space. To restore a removed copy, the source must still be online.

## Project status

Luz is a working prototype tested on an Android 11 emulator and in Chromium. Performance, speech recognition and background scheduling still need validation on the target tablet. Play Books controls depend on the accessibility labels exposed by the installed version.

See the [development guide](docs/development.md) for architecture, tests and how to add commands. This independent project is unaffiliated with the content providers. Linked works belong to their respective owners. The Android package includes [jsoup and its license](app/src/main/assets/jsoup-LICENSE.txt).
