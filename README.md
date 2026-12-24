# noReels

![La caverna de Platón: unos prisioneros miran sombras en la pared mientras otros suben hacia la luz del día](docs/caverna.webp)

App de Android que saca los Reels de Instagram. Funciona como servicio de accesibilidad: lee lo que muestra Instagram y dibuja encima, sin modificar la app.

Es un proyecto personal, sin relación con Instagram ni con Meta.

## Qué hace

- Saca la pestaña de Reels de la barra de abajo y reparte parejos los otros cuatro íconos. Los toques pasan a los botones reales de Instagram.
- Al tocar la lupa se abre directo el buscador, así la grilla de reels no aparece. Si volvés atrás desde el buscador, vas al inicio.
- Si un reel se abre por otro camino, vuelve atrás.
- Opcional: deja ver los reels que te mandan por chat. Si desde ahí deslizás a reels sugeridos, se cierra.

Cada función se prende y se apaga desde la pantalla de la app.

## Privacidad

El permiso de accesibilidad alcanza a todas las apps, pero noReels solo lee Instagram. De las demás solo mira cuál está adelante, para sacar lo que dibujó cuando salís de Instagram.

La app no tiene permiso de internet: lo que ve en pantalla no sale del teléfono. Para redibujar la barra toma una imagen de la ventana de Instagram, se queda solo con la barra y no la guarda.

## Requisitos

- Android 11 o más nuevo.
- La barra redibujada necesita Android 14. En versiones anteriores, en lugar de la pestaña de Reels queda un hueco.
- Está probada solo en un Pixel 9a con Android 17.

## Instalar

1. Desde el teléfono, bajá `noReels.apk` de la [última versión](https://github.com/FelipePoliszuk/noReels/releases/latest) y abrilo. Android te va a pedir permiso para instalar apps desde el navegador.
2. Activá el servicio en Ajustes > Accesibilidad > Apps descargadas > noReels.

Desde Android 13, el sistema puede frenar el segundo paso con un aviso de ajuste restringido, porque la app no viene de Google Play. En ese caso, entrá en Ajustes > Apps > noReels, tocá el menú de los tres puntos y elegí "Permitir ajustes restringidos". Después volvé a activar el servicio. Está explicado en la [ayuda de Google](https://support.google.com/android/answer/12623953?hl=es).

Para actualizarla, bajá el APK nuevo de la misma página: se instala encima y mantiene los ajustes. La app no avisa cuando hay una versión nueva, porque no usa internet.

## Compilar

Hace falta el JDK 17 y el SDK de Android con la plataforma 36. Si el SDK no está en la ruta por defecto, indicala en `local.properties` con `sdk.dir=...`.

```bash
git clone https://github.com/FelipePoliszuk/noReels.git
cd noReels
./gradlew test
./gradlew assembleRelease
adb install -r app/build/outputs/apk/release/app-release.apk
```

Si tenés instalada la versión de Releases, desinstalala antes: la tuya queda firmada con otra clave y Android no la instala encima.

El número de versión es la cantidad de commits, así cada APK nuevo tiene un número más alto que el anterior.

## Cómo se trabaja

1. Cada cambio se hace en una rama y se sube con un pull request a `main`.
2. GitHub corre los tests y arma el APK en el pull request. Si algo falla, se ve ahí antes de mergear.
3. Al mergear a `main`, GitHub publica un release nuevo con el APK.

Todo eso está en `.github/workflows/android.yml`.

## Clave de firma

Android solo instala una versión encima de otra si las dos están firmadas con la misma clave. Al compilar, la app se firma con la clave de depuración de esa computadora (`~/.android/debug.keystore`). Los releases usan siempre la misma, guardada en el secreto `ANDROID_KEYSTORE` del repo.

Si hacés un fork, cargá tu propia clave. Sin ella, GitHub arma el APK pero no publica el release:

```bash
base64 -w0 ~/.android/debug.keystore | gh secret set ANDROID_KEYSTORE
```

Guardá una copia de ese archivo. Si se pierde, la próxima versión no se va a poder instalar encima: hay que desinstalar la app y volver a activarla.

## Cómo está armado

- `BlockerService.kt`: el servicio de accesibilidad. Escucha los cambios de Instagram y decide qué mostrar.
- `Rules.kt`: qué tapar en cada pantalla. Acá están los nombres de las vistas de Instagram.
- `TabBar.kt`: la barra de abajo redibujada.
- `Overlays.kt`: las ventanas que tapan partes de la pantalla.
- `Layout.kt`: las cuentas de la barra, separadas de Android para poder probarlas.
- `MainActivity.kt` y `Prefs.kt`: la pantalla de ajustes.
- `app/src/test`: los tests.

## Cuando Instagram se actualiza

Instagram puede cambiar los nombres de sus vistas, y entonces algo deja de funcionar. La versión de depuración (`./gradlew assembleDebug`) trae una herramienta que vuelca la pantalla actual al log, para encontrar los nombres nuevos:

```bash
adb shell am broadcast -a io.github.felipepoliszuk.noreels.DUMP -p io.github.felipepoliszuk.noreels
adb logcat -d -s noReelsDump:I -v raw
```

El volcado incluye las vistas que no muestran nada. Para ver solo lo que ve el servicio cuando trabaja, agregá `--ez servicio true` al primer comando. Cada vista trae su orden de dibujo entre sus hermanas (`o=`), y una `u` si para Instagram no es importante: así aparecen, por ejemplo, los botones de la barra cuando hay una hoja abierta encima.

Los nombres se cambian en `Rules.kt`.
