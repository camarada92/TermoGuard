# TermoGuard – Monitor de Temperatura IoT (ESP32 + Android + Firebase)

Un ESP32 mide la temperatura con un sensor DHT11, la envía a Firebase y enciende un LED
**verde** (temperatura OK) o **rojo** (supera el umbral). Una app Android muestra la temperatura,
el historial en un gráfico y permite al administrador cambiar el umbral o forzar el LED manualmente.

> **Archivos que NO están en este repositorio (por seguridad):**
> - `app/google-services.json`: se descarga desde Firebase y se coloca en `app/` (hay un `google-services.json.example` de referencia).
> - `esp32/secrets.h`: copiar `esp32/secrets.h.example` como `secrets.h` y completar Wi-Fi, clave de API y cuenta del dispositivo.
> - Los UID de `firebase/datos-iniciales.example.json` deben reemplazarse por los de los usuarios propios.

## Estructura
```
esp32/        firmware Arduino (esp32.ino) + secrets.h.example
app/          app Android en Kotlin
firebase/     reglas de seguridad y datos iniciales de ejemplo
```

## 1. Montaje del circuito
Placa ESP32 DevKit de 30 pines.

| Componente | Pin ESP32 |
|---|---|
| DHT11 DATA | GPIO 4 (D4) |
| DHT11 VCC | 3V3 |
| DHT11 GND | GND |
| LED verde (con resistencia de 220 Ω) | GPIO 18 (D18) |
| LED rojo (con resistencia de 220 Ω) | GPIO 19 (D19) |
| Cátodos de ambos LEDs | GND |

## 2. Configurar Firebase
1. Crear un proyecto en https://console.firebase.google.com
2. **Authentication → Sign-in method → Correo/contraseña**: habilitar.
3. **Realtime Database → Crear base de datos** (modo bloqueado) y pegar `firebase/database.rules.json`
   en la pestaña *Reglas* → Publicar.
4. **Authentication → Users → Agregar usuario**: crear `device@...` (para el ESP32) y un usuario admin.
5. **Roles**: en Realtime Database crear manualmente (con el UID de cada usuario):
   ```
   users/<UID_DEVICE>/role = "device"
   users/<UID_ADMIN>/role  = "admin"
   ```
   Cualquier otra cuenta creada desde la app queda como `viewer` (solo lectura).
6. Crear los valores iniciales:
   ```
   device/config/threshold = 30
   device/config/mode = "auto"
   device/config/manualLed = "green"
   ```
7. Copiar la **Web API Key** (para el ESP32) y descargar `google-services.json`
   registrando una app Android con el package del proyecto.

## 3. ESP32
1. Arduino IDE con la placa **ESP32 Dev Module** y las librerías indicadas en `esp32.ino`.
2. Copiar `secrets.h.example` a `secrets.h` (misma carpeta que el `.ino`) y completarlo. La red Wi-Fi debe ser de 2,4 GHz.
3. Subir el sketch y abrir el monitor serial (115200) para ver las lecturas.

## 4. App Android
Abrir la carpeta raíz del proyecto en Android Studio, colocar `google-services.json` en `app/` y generar el APK con
**Build → Build APK(s)**. Instalarlo en dos celulares: iniciar sesión como admin en uno y como viewer en el otro.
