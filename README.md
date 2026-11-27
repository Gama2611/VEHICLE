# FleetGuard (Android nativo · Kotlin + Jetpack Compose)

Control de mantenimiento de vehículos (carros, motos, camiones, gandolas) y máquinas industriales.

## Funciones
- Activos: vehículos y máquinas, kilometraje/horas, recordatorio de servicio preventivo.
- Mantenimiento: fallas y cambios de partes, severidad, costo, resuelto/abierto.
- Combustible: tanqueadas, consumo promedio (km/L) y costo por km.
- OBD-II: adaptador ELM327 por Bluetooth (emparejado), lectura/borrado de DTC, datos en vivo (RPM, velocidad, temperatura, etc.).
- Máquinas/PLC: lectura de un endpoint HTTP que devuelva JSON (manual o cada 5 s) y guardado en historial.
- Mecánico virtual: chat con IA (Gemini, ChatGPT, Claude o DeepSeek) con contexto del activo, su mantenimiento y el último diagnóstico.
- Datos 100 % locales (Room/SQLite). Claves de IA cifradas en el teléfono (Android Keystore).

## Compilar release firmado con GitHub Actions
1. Crea el keystore (una sola vez, guárdalo en un lugar seguro: si lo pierdes no podrás actualizar la app en Play Store):
   ```
   keytool -genkeypair -v -keystore release.jks -alias fleetguard -keyalg RSA -keysize 2048 -validity 10000
   ```
2. Conviértelo a Base64:
   - Linux/macOS: `base64 -w0 release.jks`
   - Windows (PowerShell): `[Convert]::ToBase64String([IO.File]::ReadAllBytes("release.jks"))`
3. En GitHub: Settings → Secrets and variables → Actions → New repository secret:

   | Secreto | Valor |
   |---|---|
   | `KEYSTORE_BASE64` | el Base64 del paso 2 |
   | `KEYSTORE_PASSWORD` | contraseña del keystore |
   | `KEY_ALIAS` | `fleetguard` (o el alias que usaste) |
   | `KEY_PASSWORD` | contraseña de la clave |

4. Sube el proyecto a GitHub y haz push a `main` (o crea un tag `v1.0.0` para publicar un Release con APK y AAB).
5. Descarga el APK/AAB firmado desde Actions → ejecución → Artifacts → `FleetGuard-release`.

El workflow falla con un mensaje claro si falta algún secreto. No necesita `gradlew`: instala Gradle 8.7 por sí mismo.
Para abrir el proyecto en Android Studio, ábrelo normalmente (genera el wrapper al sincronizar).

## Claves de IA
No van en GitHub ni en el APK. Cada usuario las pega en **Ajustes → Inteligencia artificial** (se guardan cifradas).
Si un proveedor responde que el modelo no existe, cambia el nombre del modelo en esa misma pantalla.

## Uso del OBD-II
Conecta el ELM327 al vehículo, pon la llave en ON, empareja el adaptador en Ajustes de Bluetooth del teléfono (PIN 1234 o 0000) y elígelo en la pestaña OBD-II.

## Pendiente antes de publicar en Play Store
- Cobro de suscripciones: la pantalla de Planes es informativa; hay que integrar Google Play Billing con productos creados en Play Console.
- Probar el parseo OBD-II con tu adaptador y vehículos reales (los clones ELM327 varían).
