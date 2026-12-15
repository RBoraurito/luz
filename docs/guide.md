# Setting up Luz

[Overview](../README.md) · [Developer guide](development.md)

## A first session with the reader

1. Start Luz from the tablet’s app list. Leave the existing home screen in place while testing.
2. Raise the media volume and open **Ajustes → Voz de lectura**. Select a Spanish voice and download it for offline use if the device supports that option.
3. Tap **Hablar**, or hold a finger anywhere on a Luz screen for about a second and release. Wait for the dictation prompt. Give one command at a time.
4. Say **Una pausa para dar gracias**. This short meditation ships with Luz. Try it in airplane mode. If dictation needs a connection, choose **Meditaciones**, use **Siguiente** to reach the title and tap **Escuchar**.
5. With Wi-Fi enabled, try **Opus Dei**, **siguiente** and **escuchar**. Pause, go home and say **seguir leyendo**. Give the reader a chance to repeat the sequence independently.

If Luz is comfortable to use, choose **Ajustes → Pantalla de inicio** and select Luz. To undo the change, open the same setting and select the original launcher. **Ajustes → Otras aplicaciones** opens the list of installed apps.

## Voice reference

The interface and recognized phrases are in Spanish. Press the talk button or use the long press before each command.

| Say | Result |
| --- | --- |
| **Ayuda** | Hear the available options. |
| **Evangelio** | Listen to today’s Gospel. |
| **Opus Dei** or **mi selección** | Browse recent articles or the curated list. |
| **Encíclicas** or **lee Laudato si** | Browse the letters or open a title directly. |
| **Meditaciones** or **meditación de hoy** | Browse the selection or open the latest available video. Its publication date may differ from today. |
| **Audiolibros** | Open Google Play Books. |
| **Siguiente** or **anterior** | Move between titles, or between passages during playback. |
| **Escuchar** or **descargar** | Read the selected title or save it for later. |
| **Resumen** | Hear the summary if one is available. |
| **Pausa**, **seguir** or **repite** | Pause, resume or repeat a passage. |
| **Más lento**, **más rápido** or **desde el principio** | Adjust the speed or restart. |
| **Lista** or **inicio** | Return to the list or home screen. |
| **Guardados** or **seguir leyendo** | Browse saved titles or resume the last reading from home. |

Leaving Luz pauses the reading. The screen stays awake during playback. Switching apps, device menus and speech providers can behave differently across Android versions.

## Add a reading

Open the [catalog editor](http://127.0.0.1:8765/panel/) while the preview runs, or open the local file `panel/index.html` in a browser. Edit and reorder entries, then export the JSON file. Keep a backup outside browser storage.

Transfer the file to the tablet. Choose **Ajustes → Importar catálogo de Luz** and confirm the item count. Import replaces the catalog and preserves saved readings. **Restaurar catálogo inicial** restores the original selection. Changes made in the web editor require a new import on Android.

To add a personal text directly, choose **Ajustes → Añadir texto** and select a UTF-8 TXT file. To convert a PDF you have permission to copy, run this command from the project root on macOS.

```sh
swift scripts/pdf.swift "/path/to/book.pdf"
```

The converter uses PDFKit and runs Vision text recognition on pages with little extractable text. It writes numbered TXT files beside the PDF without overwriting existing files. Review scanned text, headers, columns and page breaks before importing.

## Save and recover a reading

Luz saves readings you start and titles you explicitly download. Browsing the list does not extend a download’s lifetime. If you hear that a connection is needed, say **escuchar** or tap **Volver a descargar**. A failed download leaves the saved reference in place. Updates to the source can change which words appear at the saved passage number.

Keep personal originals backed up. Uninstalling Luz or clearing app storage removes its library and progress. Install updates over the existing app with the same signing key.

## External players

**Google Play Books.** First play an owned audiobook in the official app. The optional voice service requires Android 5.1 or later. Review the permission with the reader before enabling **Luz en Play Libros** in Android accessibility settings. If unavailable, choose **Solo abrir**.

Tap the yellow overlay before each command. Try **biblioteca**, **audiolibros**, **títulos**, **abrir** followed by a visible title, **reproducir**, **pausa** and **capítulo siguiente**. Say **inicio** or hold the overlay to return to Luz. Disable the service in accessibility settings to remove it.

The service checks the active app and uses accessibility labels. Some controls may be missing or mistaken for titles. Test together in the library. Luz does not provide a purchase flow or extract audiobooks.

**YouTube.** Playback opens in YouTube or the browser. Advertising, sign-in prompts and playback controls belong to the external player.
