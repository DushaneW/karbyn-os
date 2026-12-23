# Instalación

[English](README.md) · [Polski](README.pl.md) · [Deutsch](README.de.md) · [Français](README.fr.md) · **Español** · [Українська](README.uk.md)

[← Volver a la presentación](../readme/README.es.md)

Hay tres maneras. Las dos primeras funcionan hoy. La tercera necesita un sistema compilado, que todavía no existe.

| | | |
|---|---|---|
| **1. En un ordenador** | Dos teléfonos en ventanas. A tu propio teléfono no le pasa nada. | funciona |
| **2. Aplicaciones sueltas en un teléfono Android** | Karbyn SMS, Karbyn Call, Notas, Caja fuerte, Safe Share y la pantalla de inicio en Android 13 o posterior. | funciona |
| **3. El sistema completo en un Pixel** | Sustituye Android y borra el teléfono. | aún no disponible |

## 1. En un ordenador

Hace falta Windows 10 u 11 con procesador Intel o AMD, 16 GB de memoria y 25 GB libres en el disco.

1. [Descarga el proyecto como archivo ZIP](../../../../archive/refs/heads/main.zip) y descomprímelo. No en una carpeta en la nube como OneDrive.
2. Instala Python si no lo tienes. Abre el menú Inicio, escribe `cmd`, pulsa Intro y pega:

   ```
   winget install Python.Python.3.12
   ```
3. Haz doble clic en `start.cmd` en la carpeta descomprimida. Si Windows avisa de un archivo desconocido, elige *Más información* y luego *Ejecutar de todas formas*.
4. La ventana muestra un enlace a la licencia de las herramientas de Android. Escribe `yes` si la aceptas.
5. Espera. El primer arranque descarga unos 2 GB y crea dos teléfonos. Los siguientes son mucho más rápidos.
6. Se abren dos ventanas: Ala y Ola. Deja abierta la ventana negra, es la que lleva los mensajes entre ellas.

Para probar:

- Escribe de Ala a Ola en Karbyn SMS y llama en Karbyn Call. El primer arranque ya las ha emparejado. El micrófono del emulador está apagado hasta que lo actives en su menú.
- Quita internet a Tor Browser en el Cortafuegos y mira cómo pierde la conexión.
- Mantén pulsado el botón del Escudo. El teléfono se reinicia.

En Linux ejecuta `sh start.sh`. Aún no se ha probado. Para quitarlo todo, borra la carpeta.

## 2. Aplicaciones sueltas en un teléfono Android

El teléfono conserva su Android. Hace falta Android 13 o posterior.

1. Abre la [última versión](../../../../releases/latest) en el teléfono y toca los archivos que quieras.
2. Abre el archivo descargado. Android pregunta si el navegador puede instalar aplicaciones: permítelo y vuelve atrás.
3. Con Karbyn SMS, algunos teléfonos bloquean el permiso de SMS a las aplicaciones de fuera de Play Store. Abre *Ajustes > Aplicaciones > Karbyn SMS*, toca los tres puntos y elige *Permitir ajustes restringidos*.
4. Para la pantalla de inicio, pulsa el botón de inicio y elige *Karbyn Home*.

| | |
|---|---|
| `Karbyn-SMS` | Se empareja escaneando. Ambas personas necesitan la aplicación y una tarifa con SMS. |
| `Karbyn-Call` | Necesita Karbyn-SMS y un [servidor intermedio](../calls.md#relay). |
| `Karbyn-Notes` | Funciona por sí sola. |
| `Karbyn-Vault` | Funciona por sí sola, también desde Android 8. |
| `Karbyn-SafeShare` | Funciona por sí sola. Aparece en el menú de compartir. |
| `Karbyn-Home` | Funciona por sí sola. |

Escudo, Cortafuegos y Karbyn Store tienen que formar parte del sistema y no están incluidos. En un Android normal falta también la protección del propio sistema. Los archivos están firmados con una clave de vista previa. Puede que una versión posterior haya que instalarla desde cero, lo que borra los datos de estas aplicaciones.

Para comprobar una descarga, compárala con `SHA256SUMS.txt` de la misma versión:

```powershell
Get-FileHash Karbyn-SMS-0.7.0.apk
```

## 3. El sistema completo en un Pixel

**Todavía no hay nada que descargar.** El sistema nunca se ha compilado ni arrancado en un teléfono. Así será la instalación, para que sepas lo que viene:

1. Usa un Pixel [compatible con GrapheneOS](https://grapheneos.org/faq#supported-devices). Otros teléfonos no servirán. Los que vende una operadora a menudo no se pueden desbloquear.
2. Haz copia de todo. El teléfono se borra dos veces.
3. En Android, toca siete veces *Ajustes > Información del teléfono > Número de compilación* y activa *Sistema > Opciones para desarrolladores > Desbloqueo de OEM*.
4. Descarga el archivo de instalación y comprueba su firma.
5. Conecta el teléfono al ordenador y desbloquea el bootloader: `fastboot flashing unlock`. Confírmalo en el teléfono.
6. Ejecuta el script de instalación del archivo. Escribe el sistema y la clave con la que el teléfono lo comprueba.
7. Vuelve a bloquear el bootloader: `fastboot flashing lock`. Sin este paso cualquiera puede cambiar el sistema.
8. Tras el primer arranque está activo todo lo de la lista [Activo desde el primer arranque](../readme/README.es.md#activo-desde-el-primer-arranque). Las opciones de desarrollador están desactivadas.

Con Linux, 32 GB de memoria y 300 GB de disco, o alquilando un servidor así, se puede compilar el sistema con un solo comando: [Build the OS](../development.md#build-the-os). Esa compilación está firmada con claves de prueba públicas. Úsala solo para pruebas y no bloquees el bootloader con ella.

## Si algo no funciona

- **El emulador dice que no hay ningún hipervisor en marcha.** Abre *Activar o desactivar las características de Windows*, marca *Plataforma del hipervisor de Windows* y reinicia. Si no basta, activa la virtualización en la BIOS.
- **Las ventanas van lentas.** Cierra otros programas. Los dos teléfonos necesitan unos 6 GB de memoria.
- **`start.cmd` se detuvo a medias.** Ejecútalo otra vez. Continúa con lo que falta.
- **Se ha cerrado uno de los teléfonos.** Vuelve a hacer doble clic en `start.cmd`.
