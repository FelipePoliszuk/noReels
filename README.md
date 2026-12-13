# Sin Reels

App de Android que saca los Reels de Instagram. Funciona como servicio de accesibilidad: lee lo que muestra Instagram y dibuja encima, sin modificar la app.

## Qué hace

- Saca la pestaña de Reels de la barra de abajo y reparte parejos los otros cuatro íconos. Los toques pasan a los botones reales de Instagram.
- Al tocar la lupa se abre directo el buscador, así la grilla de reels no aparece. Si volvés atrás desde el buscador, vas al inicio.
- Si un reel se abre por otro camino, vuelve atrás.
- Opcional: deja ver los reels que te mandan por chat. Si desde ahí deslizás a reels sugeridos, se cierra.

Cada función se prende y se apaga desde la pantalla de la app.

## Privacidad

La app no tiene permiso de internet: lo que ve en pantalla no sale del teléfono. Para redibujar la barra toma una imagen de la ventana de Instagram, se queda solo con la barra y no la guarda.

## Requisitos

- Android 11 o más nuevo.
- La barra redibujada necesita Android 14. En versiones anteriores, en lugar de la pestaña de Reels queda un hueco.

## Compilar e instalar

Hace falta el JDK 17 y el SDK de Android con la plataforma 36. Si el SDK no está en la ruta por defecto, indicala en `local.properties` con `sdk.dir=...`.

```bash
./gradlew assembleRelease
adb install -r app/build/outputs/apk/release/app-release.apk
```

La versión final se firma con la clave de depuración, que alcanza para instalarla en tu propio teléfono.

Después, activá el servicio en Ajustes > Accesibilidad > Apps descargadas > Sin Reels.

## Cómo está armado

- `BlockerService.kt`: el servicio de accesibilidad. Escucha los cambios de Instagram y decide qué mostrar.
- `Rules.kt`: qué tapar en cada pantalla. Acá están los nombres de las vistas de Instagram.
- `TabBar.kt`: la barra de abajo redibujada.
- `Overlays.kt`: las ventanas que tapan partes de la pantalla.
- `MainActivity.kt` y `Prefs.kt`: la pantalla de ajustes.

## Cuando Instagram se actualiza

Instagram puede cambiar los nombres de sus vistas, y entonces algo deja de funcionar. La versión de depuración (`./gradlew assembleDebug`) trae una herramienta que vuelca la pantalla actual al log, para encontrar los nombres nuevos:

```bash
adb shell am broadcast -a io.github.felipepoliszuk.sinreels.DUMP -p io.github.felipepoliszuk.sinreels
adb logcat -d -s SinReelsDump:I -v raw
```

Los nombres se cambian en `Rules.kt`.
