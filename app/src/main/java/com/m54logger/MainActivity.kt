package com.m54logger

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.WindowManager
import android.widget.*
import android.app.Activity
import android.app.AlertDialog

class MainActivity : Activity() {
    private lateinit var status: TextView
    private lateinit var values: TextView
    private lateinit var est: TextView
    private lateinit var btnConnect: Button
    private lateinit var btnLog: Button
    private lateinit var btnMode: Button
    @Volatile private var running = false
    @Volatile private var logging = false
    @Volatile private var extended = false
    private var worker: Thread? = null

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(Color.BLACK); setPadding(24, 16, 24, 16) }
        status = TextView(this).apply { setTextColor(Color.LTGRAY); textSize = 16f; text = "Déconnecté" }
        values = TextView(this).apply { setTextColor(Color.WHITE); textSize = 34f; typeface = android.graphics.Typeface.MONOSPACE }
        est = TextView(this).apply { setTextColor(Color.rgb(255, 170, 0)); textSize = 28f; typeface = android.graphics.Typeface.MONOSPACE }
        val bar = LinearLayout(this).apply { gravity = Gravity.CENTER }
        btnConnect = Button(this).apply { text = "Connecter" }
        btnLog = Button(this).apply { text = "Log : OFF" }
        btnMode = Button(this).apply { text = "Mode : basique" }
        bar.addView(btnConnect); bar.addView(btnLog); bar.addView(btnMode)
        root.addView(status); root.addView(values); root.addView(est); root.addView(bar)
        setContentView(ScrollView(this).apply { setBackgroundColor(Color.BLACK); addView(root) })

        requestPermissions(arrayOf(Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.ACCESS_FINE_LOCATION), 1)
        btnConnect.setOnClickListener { if (running) stop() else pickDevice() }
        btnLog.setOnClickListener { logging = !logging; btnLog.text = if (logging) "Log : ON" else "Log : OFF" }
        btnMode.setOnClickListener { extended = !extended; btnMode.text = if (extended) "Mode : étendu" else "Mode : basique" }
    }

    private fun pickDevice() {
        val ad = BluetoothAdapter.getDefaultAdapter()
        if (ad == null || !ad.isEnabled) { status.text = "Active le Bluetooth"; return }
        val devs = try { ad.bondedDevices.toList() } catch (e: SecurityException) { status.text = "Permission Bluetooth refusée"; return }
        if (devs.isEmpty()) { status.text = "Appaire d'abord l'ELM327 (code 1234 ou 0000) dans les réglages Bluetooth"; return }
        val names = devs.map { (it.name ?: "?") + "  " + it.address }.toTypedArray()
        AlertDialog.Builder(this).setTitle("Choisis l'ELM327").setItems(names) { _, i -> start(devs[i]) }.show()
    }

    private fun start(d: BluetoothDevice) {
        running = true; btnConnect.text = "Déconnecter"
        worker = Thread { loop(d) }.also { it.start() }
    }

    private fun stop() { running = false; btnConnect.text = "Connecter" }

    private fun ui(f: () -> Unit) = runOnUiThread(f)

    private fun loop(d: BluetoothDevice) {
        var attempt = 0
        while (running) {
            val elm = ElmClient(d)
            var csv: CsvLogger? = null
            try {
                ui { status.text = "Connexion à l'ELM327..." }
                elm.connect()
                attempt = 0
                ui { status.text = "Connecté" }
                val last = HashMap<String, Double>()
                var fails = 0
                var pids = Pids.BASIC
                var curExt = false
                var idx = 0
                var count = 0; var t0 = System.currentTimeMillis(); var hz = 0.0
                while (running) {
                    if (curExt != extended || csv == null) {
                        csv?.close()
                        curExt = extended
                        pids = if (curExt) Pids.EXTENDED else Pids.BASIC
                        csv = CsvLogger(this, pids.map { it.key })
                        idx = 0
                    }
                    val p = pids[idx % pids.size]; idx++
                    val r = elm.cmd(p.cmd, 600)
                    val v = Pids.parse(p, r)
                    if (v != null) { last[p.key] = v; fails = 0 } else if (++fails > 12) throw RuntimeException("Trop d'échecs (dernier: $r)")
                    count++
                    if (idx % pids.size == 0) {
                        val rpm = last["rpm"]; val ld = last["load"]
                        var nm: Double? = null; var ch: Double? = null
                        if (rpm != null && ld != null) { nm = TorqueModel.nm(rpm, ld); ch = TorqueModel.ch(rpm, nm) }
                        if (logging) csv.write(last, nm, ch)
                        val now = System.currentTimeMillis()
                        if (now - t0 > 2000) { hz = count * 1000.0 / (now - t0); count = 0; t0 = now }
                        val txt = pids.joinToString("\n") { q -> "%-9s %7s %s".format(q.label.take(9), last[q.key]?.let { "%.1f".format(it) } ?: "--", q.unit) }
                        val e = if (nm != null && ch != null) "ESTIMATION\n%.0f Nm  %.0f ch".format(nm, ch) else "ESTIMATION\n-- Nm  -- ch"
                        ui { values.text = txt; est.text = e + "\n(modèle, non mesuré)"; status.text = "Connecté · %.1f req/s".format(hz) + if (logging) " · LOG" else "" }
                    }
                }
            } catch (e: Exception) {
                attempt++
                val wait = minOf(10, 2 * attempt)
                ui { status.text = "Erreur: ${e.message} — nouvelle tentative dans ${wait}s" }
                try { Thread.sleep(wait * 1000L) } catch (_: InterruptedException) {}
            } finally { csv?.close(); elm.close() }
        }
        ui { status.text = "Déconnecté" }
    }
}
