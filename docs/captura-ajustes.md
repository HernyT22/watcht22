# Ajustes capturados de HryFine (2026-12-26)

Tramas vistas en el HCI snoop de este reloj (TX por NUS 6E400002, checksum verificado).

| Función | CMD/KEY | Payload | Significado |
|---|---|---|---|
| Pulso automático | 02/16 | `on sueño ciclo(2) inicio(2) fin(2)` | minutos; capturado `01 01 003c 01e0 0528` y `00 00 003c 01e0 0528` |
| Monitor de sueño | 02/0f | `on inicio(2) fin(2)` | `01 0528 01e0` = 22:00 a 08:00 |
| Mano | 02/06 | `01` izquierda, `02` derecha | |
| Pronóstico | 02/23 | 7 días | lo manda HryFine al conectar |
| Clima actual | 02/1d | como `Protocol.weather` | coincide con lo nuestro |
| Contactos | archivo FF02, tipo 4, second 1 | `MD5(16) + lista` | formato en Gadgetbridge #6849 |

No se tocó la actualización OTA.

## Tramas
```
06 df000600021006000102
06 df0006ff021006000101
0f df000a1d02100f000500052801e0
0f df000a1e02100f000501052801e0
16 df000d6602101600080000003c01e00528
16 df000d6802101600080101003c01e00528
```
