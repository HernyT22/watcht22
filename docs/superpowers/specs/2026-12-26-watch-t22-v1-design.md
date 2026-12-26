# Watch T22: diseño de la primera versión

Estado: **borrador para revisar**. Todavía no hay código.

## Para qué

Reemplazar a Hryfine en tu reloj (se anuncia como `Watch4 Pro`) con una app propia: que reconecte sola, sin anuncios ni datos que no usás.

## Qué hace la versión 1

1. **Reconexión automática:** vuelve a conectarse al volver al alcance, al prender el Bluetooth y al reiniciar el teléfono.
2. **Hora:** la pone al conectar.
3. **Notificaciones:** WhatsApp y las apps que elijas, con vibración corta, sin sonido propio y sin emojis.
4. **Llamadas (del teléfono y de las apps que elijas):** el reloj avisa y deja de sonar apenas atendés o cortás en el teléfono.
5. **Batería:** la app no consulta nada en forma periódica; solo actúa cuando hay algo que mandar.

**Agregado tras la primera demo:** ícono propio, registro en vivo, interruptores de mensajes y llamadas, y ajustes del reloj (levantar la mano, no molestar, aviso para moverme, aviso de agua, formato 12 h), más "enviar prueba" y "buscar reloj".

**Fuera de la versión 1:** esfera propia (segunda etapa), agente de IA (después), alarmas.
**No se hace:** salud, juegos, cámara, NFC, cambios al firmware.

## Formas de construirlo

| Opción | A favor | En contra |
|---|---|---|
| **A. App nativa de Android en Kotlin** (elegida) | Es 100 % tuya y hace solo lo que pedís | Hay que resolver la reconexión desde cero |
| B. Sumar el reloj a Gadgetbridge | Reconexión y notificaciones ya resueltas | Trabajar dentro de un proyecto grande y ajeno |
| C. PWA | Fácil de instalar | No puede leer notificaciones ni quedar conectada en segundo plano |

## Partes de la app

- **Conexión:** un servicio en primer plano (deja un aviso fijo en el celular) y el reloj registrado como dispositivo acompañante.
- **Protocolo:** arma las tramas, calcula el checksum, confirma las respuestas y manda de a una. No depende de Android, así se puede probar en la compu.
- **Notificaciones:** lee las de las apps elegidas, saca emojis, descarta duplicados y las pone en cola. Si el mensaje era solo un emoji, manda "(emoji)" (propuesta).
- **Llamadas:** detecta llamada entrante, atendida y terminada.
- **Pantalla:** estado de la conexión, lista de apps y permisos.

Instalación: APK propio, sin Google Play.

## Protocolo: comprobado en tu reloj (2026-12-26, desde la compu)

| Qué | Dato |
|---|---|
| Escribir / escuchar | `6E400002` / `6E400003` |
| Trama | `DF`, largo (2), checksum, comando, `10`, clave, largo de datos (2), datos |
| Checksum | suma de todos los bytes menos el cuarto, módulo 256 |
| Más de 20 bytes | partes de 20 con 20 ms entre una y otra |
| Funciones | `19/00` |
| Leer ajustes | `09/00` |
| Hora | `02/01` |
| Notificación | `02/12` (hex), tipo `08` = WhatsApp |
| Aviso de llamada | `02/11` (hex): `01 00 nombre` suena; `00 00` corta |
| Vibración | `02/08`: `01` encendida, `00` apagada |
| No molestar | `02/14` (hex) |
| Buscar reloj | `02/0B`: vibra |

- **Vibración corta:** mandar la notificación, a los 0,5 s apagar la vibración y volver a encenderla después. Si la conexión se corta en el medio, la app la enciende al reconectar.
- **No molestar:** estaba encendido de 22:00 a 08:00 y no vibraba. Quedó apagado.
- **Emojis:** el 😊 se ve como un cuadrado.
- **Vinculación:** no hizo falta para nada de lo probado.

La fuente es el [pedido #6849 de Gadgetbridge](https://codeberg.org/Freeyourgadget/Gadgetbridge/issues/6849), escrito para otro modelo.

## Sin comprobar (riesgos)

- **Los cortes a los 15 minutos:** no sabemos si los causa Hryfine, Android o el reloj. Es lo primero a medir.
- **Llamadas de WhatsApp:** se detectan por su aviso en el teléfono; sin probar.
- **Orden "atendida"** del aviso de llamada.
- **Llamada real:** cómo conviven el aviso de la app y el audio por Bluetooth clásico. "Audio multimedia" se apaga a mano en el teléfono; ahí TikTok quedó en el teléfono.
- **Otras apps:** solo probamos el tipo WhatsApp.
- **Varios mensajes seguidos** con la vibración cortada.

## Cómo sabemos que está lista

- Pasa 24 horas en uso y, si se aleja el reloj, vuelve solo.
- Un WhatsApp llega, vibra corto y se lee.
- Una llamada atendida en el teléfono deja de sonar en el reloj.
- Un TikTok suena solo en el teléfono.

## Orden de trabajo

1. Conexión y reconexión, midiendo los cortes.
2. Hora y notificaciones.
3. Llamadas.
4. Esfera (etapa 2).
