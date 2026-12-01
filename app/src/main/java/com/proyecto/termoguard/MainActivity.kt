package com.proyecto.termoguard

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.background
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {
    private val vm: TempViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Surface(Modifier.fillMaxSize()) {
                    if (vm.loggedIn) DashboardScreen(vm) else LoginScreen(vm)
                }
            }
        }
    }
}

@Composable
fun LoginScreen(vm: TempViewModel) {
    var mail by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("TermoGuard", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(24.dp))
        OutlinedTextField(mail, { mail = it }, label = { Text("Correo") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            pass, { pass = it }, label = { Text("Contraseña") }, singleLine = true,
            visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(16.dp))
        Button({ vm.login(mail, pass) }, Modifier.fillMaxWidth()) { Text("Iniciar sesión") }
        OutlinedButton({ vm.register(mail, pass) }, Modifier.fillMaxWidth()) { Text("Crear cuenta") }
        vm.message?.let {
            Spacer(Modifier.height(12.dp))
            Text(it, color = MaterialTheme.colorScheme.error)
        }
    }
}

@Composable
fun DashboardScreen(vm: TempViewModel) {
    var sliderValue by remember(vm.threshold) { mutableFloatStateOf(vm.threshold.toFloat()) }
    val ledColor = when (vm.led) {
        "green" -> Color(0xFF2E7D32)
        "red" -> Color(0xFFC62828)
        else -> Color.Gray
    }

    Column(Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState())) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column {
                Text(vm.email, style = MaterialTheme.typography.bodyMedium)
                Text("Rol: ${vm.role}", style = MaterialTheme.typography.bodySmall)
            }
            TextButton({ vm.logout() }) { Text("Salir") }
        }

        Spacer(Modifier.height(12.dp))
        Card(Modifier.fillMaxWidth()) {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Temperatura actual", style = MaterialTheme.typography.labelLarge)
                    Text(
                        vm.temp?.let { "%.1f °C".format(it) } ?: "-- °C",
                        style = MaterialTheme.typography.displayMedium
                    )
                    if (vm.lastTs > 0) {
                        val f = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
                        Text("Última lectura: ${f.format(Date(vm.lastTs * 1000))}", style = MaterialTheme.typography.bodySmall)
                    }
                }
                Box(Modifier.size(56.dp).clip(CircleShape).background(ledColor))
            }
        }

        Spacer(Modifier.height(12.dp))
        Text("Historial (últimas lecturas)", style = MaterialTheme.typography.titleMedium)
        TempChart(vm.history.map { it.second }, vm.threshold, Modifier.fillMaxWidth().height(200.dp))

        Spacer(Modifier.height(12.dp))
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Text("Control", style = MaterialTheme.typography.titleMedium)
                if (!vm.isAdmin) Text("Solo lectura (rol viewer)", style = MaterialTheme.typography.bodySmall)

                Spacer(Modifier.height(8.dp))
                Text("Umbral: %.1f °C".format(sliderValue))
                Slider(
                    value = sliderValue,
                    onValueChange = { sliderValue = it },
                    onValueChangeFinished = { vm.updateThreshold(sliderValue.toDouble().let { Math.round(it * 2) / 2.0 }) },
                    valueRange = 0f..60f,
                    enabled = vm.isAdmin
                )

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Modo manual", Modifier.weight(1f))
                    Switch(
                        checked = vm.mode == "manual",
                        onCheckedChange = { vm.updateMode(if (it) "manual" else "auto") },
                        enabled = vm.isAdmin
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val manualOn = vm.isAdmin && vm.mode == "manual"
                    Button(
                        { vm.updateManualLed("green") }, enabled = manualOn,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2E7D32))
                    ) { Text("LED verde") }
                    Button(
                        { vm.updateManualLed("red") }, enabled = manualOn,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFC62828))
                    ) { Text("LED rojo") }
                }
            }
        }

        vm.message?.let {
            Spacer(Modifier.height(8.dp))
            Text(it, color = MaterialTheme.colorScheme.error)
        }
    }
}

/** Gráfico de línea simple dibujado con Canvas (sin librerías externas). */
@Composable
fun TempChart(values: List<Double>, threshold: Double, modifier: Modifier = Modifier) {
    val lineColor = MaterialTheme.colorScheme.primary
    val axisColor = Color.LightGray
    Canvas(modifier) {
        if (values.size < 2) return@Canvas
        val minV = minOf(values.min(), threshold) - 1
        val maxV = maxOf(values.max(), threshold) + 1
        val range = (maxV - minV).coerceAtLeast(1.0)
        fun y(v: Double) = (size.height - ((v - minV) / range * size.height)).toFloat()
        val stepX = size.width / (values.size - 1)

        // línea del umbral
        drawLine(Color(0xFFC62828), Offset(0f, y(threshold)), Offset(size.width, y(threshold)), strokeWidth = 2f)
        drawLine(axisColor, Offset(0f, size.height), Offset(size.width, size.height), strokeWidth = 1f)

        val path = Path()
        values.forEachIndexed { i, v ->
            val p = Offset(i * stepX, y(v))
            if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
        }
        drawPath(path, lineColor, style = Stroke(width = 4f))
    }
}
