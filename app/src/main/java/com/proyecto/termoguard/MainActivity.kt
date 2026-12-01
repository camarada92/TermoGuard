package com.proyecto.termoguard

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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
import androidx.compose.ui.input.pointer.pointerInput
import kotlin.math.roundToInt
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
                val statusText = when (vm.led) {
                    "green" -> "Temperatura\nnormal"
                    "red" -> "¡Sobre el\numbral!"
                    else -> "Sin datos"
                }
                Box(
                    Modifier.clip(RoundedCornerShape(12.dp)).background(ledColor).padding(horizontal = 12.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        statusText,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        Text("Historial (toca la curva para ver cada valor)", style = MaterialTheme.typography.titleMedium)
        TempChart(vm.history, vm.threshold, Modifier.fillMaxWidth().height(200.dp))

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

/**
 * Gráfico de línea con puntos y valores en los ejes (dibujado con Canvas, sin librerías externas).
 * Al tocar, arrastrar o pasar el cursor sobre la curva se muestra la temperatura y la hora de ese punto.
 */
@Composable
fun TempChart(points: List<Pair<Long, Double>>, threshold: Double, modifier: Modifier = Modifier) {
    val lineColor = MaterialTheme.colorScheme.primary
    val axisColor = Color.LightGray
    val thresholdColor = Color(0xFFC62828)
    val values = points.map { it.second }

    if (values.size < 2) {
        Box(modifier, contentAlignment = Alignment.Center) {
            Text("Aún no hay suficientes lecturas", style = MaterialTheme.typography.bodySmall)
        }
        return
    }

    var selected by remember { mutableStateOf<Int?>(null) }
    val sel = selected?.coerceIn(0, points.size - 1)

    val minV = minOf(values.min(), threshold) - 1
    val maxV = maxOf(values.max(), threshold) + 1
    val range = (maxV - minV).coerceAtLeast(1.0)
    val timeFmt = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
    fun timeLabel(ts: Long) = timeFmt.format(Date(ts * 1000))
    val labelStyle = MaterialTheme.typography.labelSmall

    Column(modifier) {
        Row(Modifier.weight(1f).fillMaxWidth()) {
            // Eje Y: valores máximo, medio y mínimo
            Column(
                Modifier.width(44.dp).fillMaxHeight(),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.End
            ) {
                Text("%.1f".format(maxV), style = labelStyle)
                Text("%.1f".format((maxV + minV) / 2), style = labelStyle)
                Text("%.1f".format(minV), style = labelStyle)
            }
            Spacer(Modifier.width(6.dp))

            BoxWithConstraints(Modifier.weight(1f).fillMaxHeight()) {
                val chartHeight = maxHeight
                val chartWidth = maxWidth

                Canvas(
                    Modifier.fillMaxSize().pointerInput(points.size) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent()
                                val pos = event.changes.firstOrNull()?.position ?: continue
                                if (size.width > 0) {
                                    selected = ((pos.x / size.width) * (points.size - 1))
                                        .roundToInt().coerceIn(0, points.size - 1)
                                }
                            }
                        }
                    }
                ) {
                    fun y(v: Double) = (size.height - ((v - minV) / range * size.height)).toFloat()
                    val stepX = size.width / (values.size - 1)

                    // línea del umbral y ejes
                    drawLine(thresholdColor, Offset(0f, y(threshold)), Offset(size.width, y(threshold)), strokeWidth = 2f)
                    drawLine(axisColor, Offset(0f, size.height), Offset(size.width, size.height), strokeWidth = 1f)
                    drawLine(axisColor, Offset(0f, 0f), Offset(0f, size.height), strokeWidth = 1f)

                    // curva que une los puntos
                    val path = Path()
                    values.forEachIndexed { i, v ->
                        val p = Offset(i * stepX, y(v))
                        if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
                    }
                    drawPath(path, lineColor, style = Stroke(width = 4f))

                    // puntos
                    values.forEachIndexed { i, v ->
                        drawCircle(lineColor, radius = 6f, center = Offset(i * stepX, y(v)))
                    }

                    // punto seleccionado
                    sel?.let { i ->
                        val cx = i * stepX
                        drawLine(Color.Gray, Offset(cx, 0f), Offset(cx, size.height), strokeWidth = 1f)
                        drawCircle(Color.White, radius = 11f, center = Offset(cx, y(values[i])))
                        drawCircle(lineColor, radius = 8f, center = Offset(cx, y(values[i])))
                    }
                }

                // etiqueta del umbral
                val frac = ((maxV - threshold) / range).toFloat()
                Text(
                    "Umbral %.1f".format(threshold),
                    color = thresholdColor,
                    style = labelStyle,
                    modifier = Modifier.align(Alignment.TopEnd).offset(y = chartHeight * frac - 16.dp)
                )

                // globo con el valor del punto seleccionado
                sel?.let { i ->
                    val xDp = chartWidth * (i.toFloat() / (points.size - 1))
                    Column(
                        Modifier
                            .offset(x = (xDp - 45.dp).coerceIn(0.dp, maxOf(0.dp, chartWidth - 90.dp)), y = 0.dp)
                            .width(90.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.inverseSurface)
                            .padding(6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            "%.1f °C".format(values[i]),
                            color = MaterialTheme.colorScheme.inverseOnSurface,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.labelLarge
                        )
                        Text(
                            timeLabel(points[i].first),
                            color = MaterialTheme.colorScheme.inverseOnSurface,
                            style = labelStyle
                        )
                    }
                }
            }
        }
        // Eje X: hora de la primera y de la última lectura
        Row(
            Modifier.fillMaxWidth().padding(start = 50.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(timeLabel(points.first().first), style = labelStyle)
            Text(timeLabel(points.last().first), style = labelStyle)
        }
    }
}
