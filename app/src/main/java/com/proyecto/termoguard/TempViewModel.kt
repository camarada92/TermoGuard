package com.proyecto.termoguard

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.Query
import com.google.firebase.database.ValueEventListener

class TempViewModel : ViewModel() {
    private val auth = FirebaseAuth.getInstance()
    private val db = FirebaseDatabase.getInstance().reference

    var loggedIn by mutableStateOf(auth.currentUser != null)
        private set
    var email by mutableStateOf(auth.currentUser?.email ?: "")
        private set
    var role by mutableStateOf("viewer")
        private set
    var message by mutableStateOf<String?>(null)

    // Estado del dispositivo
    var temp by mutableStateOf<Double?>(null)
        private set
    var led by mutableStateOf("-")
        private set
    var lastTs by mutableStateOf(0L)
        private set

    // Configuración (la modifica el admin)
    var threshold by mutableStateOf(30.0)
        private set
    var mode by mutableStateOf("auto")
        private set
    var manualLed by mutableStateOf("green")
        private set

    // Historial (ts en segundos, temperatura)
    val history = mutableStateListOf<Pair<Long, Double>>()

    val isAdmin get() = role == "admin"

    private val listeners = mutableListOf<Pair<Query, ValueEventListener>>()

    init {
        if (auth.currentUser != null) startListening()
    }

    // ---------- Autenticación ----------
    fun login(mail: String, pass: String) {
        if (mail.isBlank() || pass.isBlank()) { message = "Completa correo y contraseña"; return }
        auth.signInWithEmailAndPassword(mail.trim(), pass)
            .addOnSuccessListener { onAuthOk() }
            .addOnFailureListener { message = "Error: ${it.localizedMessage}" }
    }

    fun register(mail: String, pass: String) {
        if (mail.isBlank() || pass.length < 6) { message = "Correo válido y contraseña de 6+ caracteres"; return }
        auth.createUserWithEmailAndPassword(mail.trim(), pass)
            .addOnSuccessListener { onAuthOk() }
            .addOnFailureListener { message = "No se pudo registrar: ${it.localizedMessage}" }
    }

    fun logout() {
        stopListening()
        auth.signOut()
        loggedIn = false
        temp = null; led = "-"; role = "viewer"; history.clear()
    }

    private fun onAuthOk() {
        message = null
        loggedIn = true
        email = auth.currentUser?.email ?: ""
        startListening()
    }

    // ---------- Lectura en tiempo real ----------
    private fun listen(q: Query, onData: (DataSnapshot) -> Unit) {
        val l = object : ValueEventListener {
            override fun onDataChange(s: DataSnapshot) = onData(s)
            override fun onCancelled(e: DatabaseError) { message = "Sin acceso a los datos" }
        }
        q.addValueEventListener(l)
        listeners.add(q to l)
    }

    private fun startListening() {
        val uid = auth.currentUser?.uid ?: return
        stopListening()

        listen(db.child("users").child(uid).child("role")) {
            role = it.getValue(String::class.java) ?: "viewer"
        }
        listen(db.child("device").child("state")) { s ->
            temp = (s.child("temp").value as? Number)?.toDouble()
            led = s.child("led").getValue(String::class.java) ?: "-"
            lastTs = (s.child("ts").value as? Number)?.toLong() ?: 0L
        }
        listen(db.child("device").child("config")) { s ->
            (s.child("threshold").value as? Number)?.let { threshold = it.toDouble() }
            s.child("mode").getValue(String::class.java)?.let { mode = it }
            s.child("manualLed").getValue(String::class.java)?.let { manualLed = it }
        }
        listen(db.child("readings").orderByChild("ts").limitToLast(60)) { s ->
            val list = s.children.mapNotNull {
                val ts = (it.child("ts").value as? Number)?.toLong()
                val t = (it.child("temp").value as? Number)?.toDouble()
                if (ts != null && t != null) ts to t else null
            }.sortedBy { it.first }
            history.clear()
            history.addAll(list)
        }
    }

    private fun stopListening() {
        listeners.forEach { (q, l) -> q.removeEventListener(l) }
        listeners.clear()
    }

    // ---------- Envío de instrucciones al ESP32 (solo admin) ----------
    private fun writeConfig(key: String, value: Any) {
        db.child("device").child("config").child(key).setValue(value)
            .addOnFailureListener { message = "Sin permiso para esta acción" }
    }

    fun updateThreshold(v: Double) = writeConfig("threshold", v)
    fun updateMode(m: String) = writeConfig("mode", m)
    fun updateManualLed(c: String) = writeConfig("manualLed", c)

    override fun onCleared() {
        stopListening()
    }
}
