<p align="center"><img src="../images/banner.gif" alt="Karbyn OS" width="720"></p>

<h3 align="center">Un sistema privado para el teléfono, basado en GrapheneOS</h3>

<p align="center">SMS y llamadas cifrados, reinicio de emergencia y un cortafuegos para cada aplicación. Activos desde el primer arranque.</p>

<p align="center"><a href="../../README.md">English</a> · <a href="README.pl.md">Polski</a> · <a href="README.de.md">Deutsch</a> · <a href="README.fr.md">Français</a> · <b>Español</b> · <a href="README.uk.md">Українська</a></p>

<p align="center"><img src="../images/screens-es.webp" alt="Qué incluye"></p>

> [!WARNING]
> **Esto es una vista previa.** Las aplicaciones funcionan y se pueden probar en un emulador de Android. El sistema en sí todavía no se ha compilado ni arrancado en un teléfono, y nadie ajeno al proyecto ha revisado el código. No confíes en él cuando sea importante.

## Descargar

| | | |
|---|---|---|
| **En tu ordenador** | Dos teléfonos en ventanas que se abren con un doble clic. A tu propio teléfono no le pasa nada. | **[Guía](../install/README.es.md#1-en-un-ordenador)** |
| **En un teléfono Android** | Karbyn SMS, Karbyn Call, Notas, Caja fuerte, Safe Share y la pantalla de inicio, en Android 13 o posterior. | **[Descargar](../../../../releases/latest)** · [Guía](../install/README.es.md#2-aplicaciones-sueltas-en-un-teléfono-android) |
| **El sistema completo en un Pixel** | Aún no disponible: antes hay que compilarlo y probarlo. | [Qué esperar](../install/README.es.md#3-el-sistema-completo-en-un-pixel) |

Compilar el sistema requiere Linux, 32 GB de memoria y unos 240 GB de disco. [La guía de desarrollo](../development.md#build-the-os) lo describe.

## Qué incluye

| | |
|---|---|
| **Karbyn&nbsp;SMS** | Mensajes cifrados de extremo a extremo por SMS normal, con [libsignal](https://github.com/signalapp/libsignal). Sin cuenta ni servidor. Dos personas se emparejan escaneando cada una el código QR de la otra. |
| **Karbyn&nbsp;Call** | Llamadas cifradas con modulador de voz. El servidor intermedio transmite el sonido y no puede escucharlo. |
| **Escudo** | Reinicia el teléfono, lo que borra las claves de la memoria: con un botón, cinco pulsaciones del botón de encendido, tras 5 contraseñas incorrectas o al sacar la tarjeta SIM. |
| **Cortafuegos** | Quita internet a cualquier aplicación o lo da durante 5, 15 o 60 minutos. Las aplicaciones nuevas empiezan sin él. |
| **Karbyn&nbsp;Store** | Instala Signal, Session, Telegram, Proton Mail y Tor Browser el primer día y los actualiza a diario. Comprueba la firma del desarrollador y rechaza todo lo demás. F-Droid y Accrescent llevan a más aplicaciones. |
| **Notas** | Notas cifradas con fotos, protegidas con su propia contraseña. |
| **Caja&nbsp;fuerte** | Cifra archivos con una contraseña. Un pequeño programa los abre también en el ordenador. |
| **Safe&nbsp;Share** | Elimina la ubicación, el dispositivo y las fechas de fotos, vídeos y archivos PDF antes de enviarlos. |
| **Teléfono,&nbsp;SMS** | Para quienes no tienen Karbyn OS. Ambas dicen con claridad que nada está cifrado. |
| **Pantalla&nbsp;de&nbsp;inicio** | Reloj, búsqueda, arrastrar y soltar, puntos de notificación y seis colores. |

Cada aplicación habla 15 idiomas.

<p align="center"><img src="../images/chat.webp" alt="Karbyn SMS" width="560"><br><sub>Karbyn SMS en dos teléfonos. Por la red solo pasa texto ilegible.</sub></p>

## Activo desde el primer arranque

No hay que activar nada, y las opciones de desarrollador permanecen desactivadas.

- El puerto USB solo carga. Un ordenador no encuentra ningún dispositivo.
- Un teléfono bloqueado se reinicia a las 4 horas, tras 5 contraseñas incorrectas y al sacar la tarjeta SIM.
- Las aplicaciones nuevas no tienen internet, sensores ni acceso al portapapeles hasta que lo permitas.
- Los dígitos del teclado del PIN cambian de sitio.
- El wifi, el Bluetooth y el NFC se apagan cuando no se usan, y la ubicación está desactivada.
- El etiquetado de memoria protege todas las aplicaciones en los teléfonos que lo admiten.

La lista completa, comparada con GrapheneOS: [docs/security.md](../security.md)

## Lo que no puede hacer

- La red móvil siempre sabe dónde está un teléfono con la radio activa.
- Con los SMS cifrados, el operador sigue viendo quién escribe a quién y cuándo.
- Ningún teléfono es inviolable. Una contraseña larga y un reinicio son lo que menos deja a un atacante.
- Cinco pulsaciones del botón de encendido sustituyen a la llamada SOS de Android. Las llamadas de emergencia desde la pantalla de bloqueo siguen funcionando.

## Documentación

- [security.md](../security.md): protecciones, límites y puntos abiertos
- [messages-protocol.md](../messages-protocol.md): cómo funcionan los SMS cifrados
- [calls.md](../calls.md): cómo funcionan las llamadas y cómo montar un servidor intermedio
- [vault-format.md](../vault-format.md): el formato de los archivos de la Caja fuerte
- [roadmap.md](../roadmap.md): lo que viene
- [development.md](../development.md): pruebas, compilación y estructura del proyecto

Los documentos están en inglés.

## Licencia

MIT, salvo Karbyn SMS, que está bajo la AGPL-3.0 por libsignal.

Karbyn OS no está afiliado a GrapheneOS, Signal, Session, Telegram, Proton ni Tor Project, ni cuenta con su respaldo.
