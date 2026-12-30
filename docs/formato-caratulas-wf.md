# Carátulas de la tienda (archivo tipo 5): lo deducido de 4 archivos capturados (26/12/2026)

## Estructura (verificada en los 4)
- Cabecera de 42 bytes: `57 46 fc 03`, id en 8..11, ancho y alto (240) en 12..15.
- Bytes 16..23: SIN DESCIFRAR (cambian entre carátulas). Averiguar si es una comprobación antes de modificar nada.
- Desde 42, registros de 20 bytes: posición del recurso (4, absoluta), tipo (2), cantidad (2), x (2), y (2), extra (8).
- Tras la tabla, el fondo 240x240 en formato `.par` (igual al que genera la app).
- Cada recurso es un `.par` con sus dibujos apilados: alto = cantidad x alto de uno.

## Tipos (deducidos comparando con las capturas; SIN PROBAR)
| tipo | n | parece ser |
|---|---|---|
| 0405 / 0406 | 10 | hora / minutos (2 cifras) |
| 0408..040b | 10 | las 4 cifras de la hora, sueltas |
| 0402 / 0403 | 10 | mes / día |
| 0404 | 14 | día de la semana |
| 021c | 6 | nivel de batería (dibujo) |
| 047f | 10 | porcentaje de batería (cifras) |
| 0215 | 9 | icono del clima |
| 0445 | 11 | temperatura (con signo menos) |
| 0216 | 2 | Bluetooth |
| 0441 / 0442 | 10 | pasos / pulso |
| 0440, 0501, 0211 | | sin identificar |

## Prueba de modificación (26/12/2026)
- yinyang con 53 bytes de paleta cambiados (fondo 282 y anillo 021c, verde a azul), cabecera intacta: el reloj completa la transferencia y no se cuelga, pero se sigue viendo verde, también después de mandar "relojes" antes.
- Sin explicar: copia guardada en el reloj (¿por bytes 8..11?), comprobación en 16..23, o la paleta no es lo que creemos.
- El fondo y el anillo de batería (021c) tienen los únicos verdes del archivo; los naranjas están en 0215, 0501 y 0211.
