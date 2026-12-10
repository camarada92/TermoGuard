// Monitor de temperatura IoT - ESP32 + DHT11 + LED verde/rojo + Firebase RTDB
// Librerías (Gestor de librerías Arduino):
//   - "Firebase Arduino Client Library for ESP8266 and ESP32" (Mobizt)
//   - "DHT sensor library" (Adafruit) + "Adafruit Unified Sensor"
#include <WiFi.h>
#include <Firebase_ESP_Client.h>
#include <addons/TokenHelper.h>
#include <DHT.h>
#include <time.h>
#include "secrets.h"

#define DHT_PIN 4
#define DHT_TYPE DHT11
#define LED_GREEN 18
#define LED_RED 19

DHT dht(DHT_PIN, DHT_TYPE);
FirebaseData fbdo;
FirebaseAuth auth;
FirebaseConfig config;

// Configuración que controla la app (se lee de /device/config)
float threshold = 30.0;
String mode = "auto";        // "auto" | "manual"
String manualLed = "green";  // "green" | "red" (solo si mode == manual)

unsigned long lastCycle = 0;
unsigned long lastHistory = 0;
const unsigned long CYCLE_MS = 3000;     // lectura + sincronización
const unsigned long HISTORY_MS = 10000;  // guardado en historial

void setLeds(const String &led) {
  digitalWrite(LED_GREEN, led == "green" ? HIGH : LOW);
  digitalWrite(LED_RED, led == "red" ? HIGH : LOW);
}

void readConfig() {
  if (!Firebase.RTDB.getJSON(&fbdo, "/device/config")) return;
  FirebaseJson &j = fbdo.jsonObject();
  FirebaseJsonData d;
  if (j.get(d, "threshold") && d.success) threshold = d.floatValue;
  if (j.get(d, "mode") && d.success) mode = d.stringValue;
  if (j.get(d, "manualLed") && d.success) manualLed = d.stringValue;
}

void setup() {
  Serial.begin(115200);
  pinMode(LED_GREEN, OUTPUT);
  pinMode(LED_RED, OUTPUT);
  dht.begin();

  WiFi.begin(WIFI_SSID, WIFI_PASS);
  Serial.print("Conectando a WiFi");
  while (WiFi.status() != WL_CONNECTED) {
    delay(500);
    Serial.print(".");
  }
  Serial.println(" OK");

  configTime(0, 0, "pool.ntp.org", "time.google.com");  // hora UTC para timestamps

  config.api_key = API_KEY;
  config.database_url = DATABASE_URL;
  auth.user.email = DEVICE_EMAIL;      // usuario "device" dedicado
  auth.user.password = DEVICE_PASS;
  config.token_status_callback = tokenStatusCallback;
  Firebase.begin(&config, &auth);
  Firebase.reconnectWiFi(true);
}

void loop() {
  if (millis() - lastCycle < CYCLE_MS) return;
  lastCycle = millis();
  if (!Firebase.ready()) return;

  float t = dht.readTemperature();
  bool sensorOk = !isnan(t);
  if (!sensorOk) Serial.println("Error leyendo DHT11");

  readConfig();

  // El modo manual funciona aunque el sensor falle
  static String led = "green";
  if (mode == "manual") led = manualLed;
  else if (sensorOk) led = (t >= threshold) ? "red" : "green";
  setLeds(led);

  FirebaseJson state;
  if (sensorOk) state.set("temp", t);  // sin lectura válida se conserva la última temperatura
  state.set("led", led);
  state.set("ts", (int)time(nullptr));
  Firebase.RTDB.updateNode(&fbdo, "/device/state", &state);

  if (sensorOk && millis() - lastHistory >= HISTORY_MS) {
    lastHistory = millis();
    FirebaseJson r;
    r.set("temp", t);
    r.set("ts", (int)time(nullptr));
    Firebase.RTDB.pushJSON(&fbdo, "/readings", &r);
  }

  Serial.printf("T=%.1f umbral=%.1f modo=%s led=%s\n", t, threshold, mode.c_str(), led.c_str());
}
