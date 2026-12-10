# TermoGuard – Monitor de Temperatura IoT (ESP32 + Android + Firebase)

> **Archivos que NO están en este repositorio (por seguridad):**
> - `app/google-services.json`: descárgalo desde Firebase y colócalo en `app/` (hay un `google-services.json.example` de referencia).
> - `esp32/secrets.h`: copia `esp32/secrets.h.example` como `secrets.h` y completa Wi-Fi, clave de API y cuenta del dispositivo.
> - Los UID de `firebase/datos-iniciales.example.json` deben reemplazarse por los de tus usuarios.

Prototipo IoT: un ESP32 mide la temperatura, la sincroniza con Firebase y enciende un LED
**verde** (temperatura OK) o **rojo** (supera el umbral). Una app Android (Kotlin) muestra la
temperatura actual, el historial en un gráfico y permite al administrador cambiar el umbral o
forzar el LED manualmente.

## Estructura
```
esp32/        firmware Arduino (esp32.ino) + secrets.h.example
app/          app Android en Kotlin (MainActivity.kt, TempViewModel.kt)
firebase/     reglas de seguridad y datos iniciales de ejemplo
```

## 1. Montaje del circuito
Placa: ESP32 DevKit de 30 pines (en el IDE: **ESP32 Dev Module**).

| Componente | Pin ESP32 |
|---|---|
| DHT11 DATA (pin `S`) | GPIO 4 (D4) |
| DHT11 VCC (pin central) | 3V3 |
| DHT11 GND (pin `−`) | GND |
| LED verde (ánodo, con 220 Ω) | GPIO 18 (D18) |
| LED rojo (ánodo, con 220 Ω) | GPIO 19 (D19) |
| Cátodos de ambos LEDs | GND |

Notas de montaje:
- El orden de los pines del DHT11 cambia según el módulo: guíate por las marcas impresas en la placa (`−`, `S`) y no por la posición. En el módulo de 3 pines, el del medio es VCC. Si es un sensor suelto de 4 patas, agrega una resistencia de 10 kΩ entre DATA y VCC.
- Cada LED lleva su resistencia de 220 Ω en serie: pin → resistencia → pata larga del LED → pata corta a GND.
- Los GND del sensor y de los LED se unen al GND de la placa.

## 2. Configurar Firebase
1. Crea un proyecto en https://console.firebase.google.com
2. **Authentication → Sign-in method → Correo/contraseña**: habilitar.
3. **Realtime Database → Crear base de datos** (modo bloqueado) y pega `firebase/database.rules.json`
   en la pestaña *Reglas* → Publicar.
4. **Authentication → Users → Agregar usuario**: crea `device@...` (para el ESP32) y tu usuario admin.
5. **Roles**: en Realtime Database crea manualmente (reemplaza por los UID de cada usuario):
   ```
   users/<UID_DEVICE>/role = "device"
   users/<UID_ADMIN>/role  = "admin"
   ```
   Cualquier otra cuenta creada desde la app queda como `viewer` (solo lectura).
6. Crea los valores iniciales:
   ```
   device/config/threshold = 30
   device/config/mode = "auto"
   device/config/manualLed = "green"
   ```
7. Configuración del proyecto: copia la **Web API Key** (ESP32) y descarga
   `google-services.json` registrando una app Android con el package de tu proyecto.

## 3. ESP32
1. Arduino IDE con soporte ESP32 y la placa **ESP32 Dev Module**. Instala las librerías indicadas en `esp32.ino`:
   Firebase Arduino Client Library for ESP8266 and ESP32 (Mobizt), DHT sensor library (Adafruit) y Adafruit Unified Sensor.
2. Copia `secrets.h.example` a `secrets.h` (misma carpeta que el `.ino`) y complétalo.
   La red Wi-Fi debe ser de 2,4 GHz. Usa el hotspot de tu celular si el Wi-Fi de la institución tiene portal cautivo.
3. Sube el sketch y abre el monitor serial (115200). Debe mostrar `Conectando a WiFi... OK`, el token en estado `ready` y una línea cada 3 s, por ejemplo:
   ```
   T=27.1 umbral=16.0 modo=auto led=red
   ```

Funcionamiento del firmware (ciclo de 3 s):
- Lee la temperatura del DHT11 y la configuración de `/device/config` (umbral, modo y LED manual).
- **Modo auto:** LED rojo si la temperatura es mayor o igual al umbral; verde en caso contrario.
- **Modo manual:** el LED sigue la orden de la app (`manualLed`). Funciona aunque el sensor falle.
- Actualiza `/device/state` con la temperatura, el LED y la hora; cada 10 s guarda una lectura en `/readings`.
- Si el sensor no entrega lectura, el monitor muestra `Error leyendo DHT11`: no se guarda temperatura ni historial, pero el modo manual sigue respondiendo.

## 4. App Android
Abre la carpeta raíz del proyecto en Android Studio, coloca tu `google-services.json` en `app/` y genera el APK con
**Build → Build APK(s)**. Instala el APK en **dos celulares**:
inicia sesión como admin en uno y como usuario viewer en el otro.

## Seguridad aplicada (ISO/IEC 27400 – IoT)
- **Autenticación**: Firebase Authentication (correo y contraseña); las contraseñas nunca se guardan en la app ni en texto plano.
- **Control de acceso**: reglas de la base de datos por rol (`admin` cambia configuración, `device` publica lecturas, `viewer` solo lee). Usuarios sin sesión no leen nada.
- **Comunicación segura**: todo el tráfico va por HTTPS/TLS (SDK de Firebase en la app y en el ESP32).
- **Validación de datos**: las reglas validan rango de umbral y valores permitidos de modo/LED.
- **Gestión de secretos**: `secrets.h` y `google-services.json` están en `.gitignore` y no se suben al repositorio.
- **Mínimo privilegio**: el ESP32 usa una cuenta propia con rol `device`, sin permisos de administración.

## Justificación de decisiones (para la defensa)
- **Wi-Fi** en vez de Bluetooth: mayor alcance, permite que varios celulares vean los mismos datos a la vez y es el medio natural para Firebase.
- **Firebase** en vez de SQLite/MySQL: tiempo real y sincronización entre dos dispositivos sin montar ni hospedar un backend; autenticación y TLS ya resueltos.
- **LEDs como actuadores**: representan el estado de alarma; la app los controla de forma remota (modo manual) y por umbral configurable (modo automático), con comunicación bidireccional.

## Pruebas sugeridas para la demo
1. Login correcto e incorrecto; registro de usuario nuevo (queda como viewer).
2. Calentar el sensor con la mano: el LED pasa a rojo y la app lo refleja en ambos celulares.
3. Admin baja/sube el umbral desde la app: el LED cambia según la lectura actual.
4. Modo manual: forzar verde/rojo desde la app.
5. Viewer intenta cambiar el umbral: los controles están deshabilitados y las reglas lo rechazan.
