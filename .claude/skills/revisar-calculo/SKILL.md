---
name: revisar-calculo
description: Revisa las notas de HayPlan (Playita y Paseíto) con la previsión real de todas las zonas y busca contradicciones entre nota del día, mejores horas, "Ahora" y avisos. Úsala después de tocar algo en domain/ o docs/SCORING.md, y siempre que el usuario diga que una nota, unas horas o un aviso no cuadran, que la app se equivocó un día, o pida revisar el cálculo a fondo.
---

# Revisar el cálculo

Las pruebas normales usan datos inventados y no ven los fallos que solo salen con tiempo real: así
pasaron desapercibidas unas "mejores horas" peores que el propio día. Esta revisión puntúa la previsión
de verdad con el código de la app y busca esas contradicciones.

## Pasos

1. Ejecuta el sondeo desde la raíz del repo (tarda menos de un minuto):

   ```bash
   python .claude/skills/revisar-calculo/scripts/sondeo.py
   ```

   No modifica el proyecto: compila la sonda desde esta carpeta. Los datos se guardan una hora en la
   carpeta temporal, así que repetirlo tras un cambio compara con la misma previsión.

2. Lee el informe:
   - **Fallos**: cosas que nunca deberían pasar. Cualquier número mayor que cero es un error.
   - **A revisar**: pueden ser correctas. Mira un par de ejemplos de cada una antes de darlas por malas.
   - **Resumen**: los tres primeros de cada zona y día. Léelo con sentido común: ¿irías a ese sitio a
     esa hora con ese tiempo?

3. Para cada sospecha, busca la causa en `domain/` y compárala con `docs/SCORING.md`. Distingue un fallo
   del código, una regla que da mal resultado y un dato raro de Open-Meteo, porque se arreglan distinto.

4. Si el usuario cuenta un caso real ("fui a tal sitio y no acertó"), usa los datos de ese lugar y
   hora para explicarlo. Una previsión fallada no es un error de cálculo: ajusta una regla solo si
   mejora los casos en general.

## Qué entregar

Como mucho cinco hallazgos, del más útil al menos: lugar, día y hora, qué dice la app, qué debería decir y
por qué. Si no hay fallos, dilo en una frase. No cambies el cálculo sin que el usuario elija qué arreglar.

Si luego se arregla algo: añade una prueba con ese caso, actualiza `docs/SCORING.md` y repite el sondeo.
Si descubres una contradicción nueva que se pueda comprobar siempre, añádela a `scripts/Sondeo.kt`.
