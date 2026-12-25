---
name: publicar
description: Publica una versión nueva de HayPlan - verificación completa, commit, push a main y comprobación de la APK en GitHub. Úsala solo cuando el usuario pida publicar, subir o sacar versión con sus palabras ("publícala", "súbelo", "saca la APK") o acepte tu pregunta de si publicar. Terminar un cambio no es motivo para usarla.
---

# Publicar una versión

Cada push a `main` compila y publica una APK que el usuario instala en su móvil, así que no hay marcha
atrás discreta. Publica solo lo que ha pedido y solo si todo pasa.

## Pasos

1. **Mira qué se va a publicar**: `git fetch`, `git status -sb` y `git diff --stat`. Si hay cambios que no
   son de esta tarea, o `main` va por detrás de `origin/main`, para y pregunta.

2. **Verifica** con el comando completo de "Verification" en `AGENTS.md`, con `GRADLE_USER_HOME` y
   `ANDROID_HOME` apuntando a `.gradle` y `.gradle\android-sdk` del repo. Si ya pasó en esta sesión y no ha
   cambiado nada desde entonces, no lo repitas. Si cambió el cálculo o la interfaz y no se ha pasado
   `revisar-calculo` o `revisar-pantallas`, pásala antes.
   Con cualquier fallo, no hagas commit ni push: di qué falla.

3. **Commit**: añade los archivos por su nombre, no todo de golpe, y comprueba que no entra nada temporal.
   Mensaje en inglés, en imperativo, que diga qué cambia para quien usa la app.

4. **Push** a `main`. Nunca fuerces.

5. **Comprueba la versión**, porque el push no garantiza la APK:

   ```bash
   gh run list --branch main --limit 1 --json databaseId,headSha,status
   gh run watch <id> --exit-status --interval 15
   gh release view --json tagName,name,targetCommitish,assets
   ```

   El `headSha` y el `targetCommitish` deben ser los del commit subido, y debe existir `hayplan.apk`. Si la
   compilación falla, mira `gh run view <id> --log-failed` y cuéntalo; la versión anterior sigue disponible.

## Sin APK

Los cambios que solo tocan `*.md` o `docs/` no generan versión. Para otros que no afecten a la app, como
las skills, pon `[skip ci]` en el mensaje del commit.

## Qué entregar

Número de versión, el enlace
https://github.com/maximbetin/hay-plan/releases/latest/download/hayplan.apk, qué cambia en una o dos frases
y qué no se ha probado en un móvil de verdad.
