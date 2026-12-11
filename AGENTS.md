# AGENTS.md — ImportManager

Guía para agentes de IA y desarrolladores que trabajen en este proyecto.

## Qué es
ImportManager es una app Android **100% offline** (Kotlin + Jetpack Compose +
Room) para gestionar importaciones a Cuba: compras, ventas, clientes, costos y
promociones para compartir por WhatsApp/Facebook.

- `applicationId`: `com.aistudio.importmanager.hxmpzq`
- `namespace`: `com.example`
- `minSdk` 24, `targetSdk`/`compileSdk` 36
- APK debug: `app/build/outputs/apk/debug/app-debug.apk`

## Metodología: Organic-Driven Development (ODD)
Este repositorio se desarrolla con un enfoque **orgánico e incremental**. Reglas
no negociables:

1. **Nunca destruir datos del usuario.** Toda evolución del esquema se hace con
   `Migration` explícita y *no* destructiva. **No** usar
   `fallbackToDestructiveMigration()`.
2. **Crecer por incrementos pequeños y verificables.** Cada cambio debe compilar
   y poder probarse en el dispositivo real antes del siguiente.
3. **Compatibilidad hacia atrás.** Respaldos y bases de datos antiguas deben
   seguir funcionando; los campos nuevos son opcionales con valores por defecto.
4. **Preservar el entorno vivo.** Al instalar en el teléfono se usa
   `adb install -r` con la **misma firma** que la versión instalada. Nunca
   `adb uninstall`, `pm clear` ni "Borrar datos" salvo que el usuario lo pida.
5. **Menor superficie de cambio.** Reutilizar patrones y componentes existentes
   en vez de introducir frameworks nuevos.
6. **Documentar la intención** (este archivo y `DESIGN.md`) junto con el código.

## Comandos
Compilar (Windows, desde la raíz):

```powershell
.\gradlew.bat assembleDebug
```

> **Importante (ruta con `!`)**: la carpeta del proyecto contiene `!`
> (`PROYECTOS NO BORRAR !`). KSP 2.3.5 falla con
> `InvalidPathException` porque interpreta el `!` como separador de jar. Si el
> build falla en `kspDebugKotlin`, compilar usando una unidad virtual sin `!`:
>
> ```powershell
> cmd /c 'subst Q: "<ruta real del proyecto>"'
> # luego ejecutar gradlew con workdir Q:\
> ```

Instalar conservando datos (misma firma):

```powershell
& "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" -s 69CQUODIXWBYMFBE install -r app\build\outputs\apk\debug\app-debug.apk
```

## Firma (crítico)
- El APK debug se firma con `debug.keystore` de la raíz (`signingConfigs.debugConfig`,
  alias `androiddebugkey`).
- El teléfono de referencia (`69CQUODIXWBYMFBE`) tiene instalada la app firmada
  con esa misma clave: **no cambiarla** o la actualización se rechaza.
- La copia de Google Drive del usuario está firmada con otra clave histórica no
  disponible en este equipo; **no** se puede restaurar sin el APK original.

## Datos y migraciones
- Base de datos Room: `importmanager_database` (actualmente versión 4).
- Migraciones en `data/AppDatabase.kt`. Cada versión nueva debe añadir su
  `Migration` y registrarse en `addMigrations(...)`.
- El teléfono puede contener datos reales del usuario. Antes de tocar el
  esquema, exportar una copia de la DB (ver `.device-backup/`, ignorado por git).

## Convenciones de código
- Compose + Material 3; pantallas en `ui/screens`, componentes en
  `ui/components`, lógica de estado en `ui/MainViewModel.kt`.
- Room: entidades en `data/Entities.kt`, DAOs en `data/Daos.kt`.
- Utilidades (compartir, respaldo, compresión) en `lib/`.
- Textos de UI en español. No añadir comentarios obvios; comentar solo lo no
  evidente (p. ej. decisiones de migración).
- Esta app no usa inyección de dependencias: el ViewModel usa los DAOs directo.

## Seguridad y repositorio
- Nunca commitear: `.env`, `debug.keystore`, `local.properties`,
  `.device-backup/`, `local-maven-repo/`, logs de build.
- No registrar secretos en logs ni en `toastMessage`.

## Pruebas
- `app/src/test`: unitarias/Robolectric/Roborazzi (algunas preexistentes fallan).
  La verificación mínima obligatoria es `assembleDebug` + instalar + probar en el
  dispositivo.
