# Carátulas: visto en una captura real (HryFine, 26/12/2026)

Reloj: "Watch4 Pro". Registro HCI del teléfono; 6 envíos, todos los CRC correctos.

## Envío de archivo (FF02 escribe, FF01 responde)
- Inicio: `D5 tipo 01 01 00 00 00 06 00 FD <largo 4 bytes> suma`. El segundo byte es 01.
- Reloj: `D5 tipo 01 81 ... 00 EB 00 14 0A 14` (trama 235, 20 ms, 10 por grupo).
- Datos: `D6` + 234 bytes, en una sola escritura, sin partir.
- Por grupo `... 02 ... <crc8>` -> `82` estado 0. Al final `... 03 ... <crc8 archivo>` -> `83` estado 0.
- CRC-8 polinomio 0x31, inicial 0, sin reflejar.

## Foto propia (tipo 2, archivo .par, empieza `50 41`, 240x240)
1. `0F/05` con `00 00 00 01 00 00 00 00 | timeX(2) timeY(2) color(2) arriba abajo 01` -> `0F/06 [01]`.
2. Envío tipo 2. Visto: 66273 y 69424 bytes (límite documentado 118784).

## Carátula de la tienda (tipo 5, empieza `57 46`)
- Sin orden previa. Visto: 48299 a 69393 bytes.
- Reemplaza el lugar de "carátula descargada"; las 4 de fábrica no cambian.

## Lista (`0F/01` -> `0F/09`)
6 entradas: 4 de fábrica, 1 descargada y 1 de foto (`0000000100000000`).
HryFine no usó `0F/03`: para volver a una carátula la envía de nuevo.
