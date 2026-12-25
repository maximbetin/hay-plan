---
name: revisar-pantallas
description: Dibuja las pantallas de HayPlan en el PC con la previsión real (inicio, detalle, ajustes, modo oscuro, letra grande) y pasa las pruebas de pantalla, sin emulador ni móvil. Úsala después de cambiar cualquier cosa de ui/, textos o iconos, y siempre que el usuario pida revisar la interfaz, ver cómo queda la app, simplificar, buscar textos cortados o enseñarle capturas.
---

# Revisar las pantallas

En este PC no hay emulador, y leer el código no enseña si algo se corta, se repite o se contradice.
Estas capturas sí: la primera vez descubrieron que "Ahora" y la lista recomendaban horas distintas.

## Pasos

1. Dibuja las pantallas desde la raíz del repo (un par de minutos la primera vez, luego menos):

   ```bash
   python .claude/skills/revisar-pantallas/scripts/pantallas.py
   ```

   Opciones: `--zona ASTURIAS|GRAN_CANARIA|SPAIN`, `--lugar las-palmas` (el marcado con la estrella; debe
   ser de esa zona) y `--hora 16:30` (la hora simulada de hoy; prueba también una a punto de anochecer si
   el cambio afecta a "Ahora"). No modifica el proyecto.

2. El script lista las pruebas de pantalla y las láminas creadas. Abre solo las que toquen: `claro.png`
   suele bastar; `oscuro.png` y `grande.png` si cambian colores, tamaños o textos largos.

3. Mira cada pantalla como quien abre la app con prisa y pregúntate:
   - ¿Se sabe en tres segundos si salir, adónde y a qué hora?
   - ¿Hay algo dicho dos veces, o dos datos que se contradigan (tarjeta, lista y detalle)?
   - ¿Se corta algún texto, sobre todo nombres largos y con letra grande?
   - ¿Se distingue todo sin depender del color?
   - ¿Qué se podría quitar sin que nadie lo echara de menos?

   La hora es simulada, pero la previsión es la real de hoy: los números deben tener sentido.

## Qué entregar

Envía al usuario la lámina más útil con SendUserFile, porque a menudo sigue la conversación desde el móvil.
Después, como mucho cinco mejoras, ordenadas por utilidad, diciendo qué se quita o cambia y por qué.
Quitar suele valer más que añadir: la app se rediseñó porque estaba sobrecargada. No cambies la interfaz
sin que el usuario elija.

Si se cambia algo: respeta la sección de interfaz de `AGENTS.md`, mantén los textos en español e inglés
y vuelve a dibujar para comprobarlo. Nadie lo ha visto en un móvil de verdad hasta que el usuario lo diga.
