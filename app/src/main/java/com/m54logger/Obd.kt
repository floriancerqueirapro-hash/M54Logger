package com.m54logger

class Pid(val key: String, val cmd: String, val label: String, val unit: String, val dec: (IntArray) -> Double)

object Pids {
    val RPM = Pid("rpm", "010C", "Régime", "tr/min") { (it[0] * 256 + it[1]) / 4.0 }
    val LOAD = Pid("load", "0104", "Charge calculée", "%") { it[0] * 100.0 / 255 }
    val IAT = Pid("iat", "010F", "IAT", "°C") { it[0] - 40.0 }
    val ECT = Pid("ect", "0105", "ECT", "°C") { it[0] - 40.0 }
    val MAF = Pid("maf", "0110", "MAF", "g/s") { (it[0] * 256 + it[1]) / 100.0 }
    val TPS = Pid("tps", "0111", "Papillon", "%") { it[0] * 100.0 / 255 }
    val ADV = Pid("adv", "010E", "Avance", "°") { it[0] / 2.0 - 64 }
    val SPD = Pid("spd", "010D", "Vitesse", "km/h") { it[0].toDouble() }
    val BASIC = listOf(RPM, LOAD, IAT, ECT)
    val EXTENDED = listOf(RPM, LOAD, MAF, TPS, ADV, SPD, IAT, ECT)

    /** Extrait les octets de donnée d'une réponse type "410C1AF8" (ATH0, ATS0). */
    fun parse(p: Pid, raw: String): Double? {
        val s = raw.replace(" ", "").uppercase()
        val head = "41" + p.cmd.substring(2)
        val i = s.indexOf(head)
        if (i < 0) return null
        val hex = s.substring(i + 4)
        val n = if (p.cmd == "010C" || p.cmd == "0110") 2 else 1
        if (hex.length < n * 2) return null
        return try { p.dec(IntArray(n) { hex.substring(it * 2, it * 2 + 2).toInt(16) }) } catch (e: Exception) { null }
    }
}

/** ESTIMATION du couple : charge relative x courbe pleine charge. Pas une mesure. */
object TorqueModel {
    // régime -> Nm pleine charge. M54B30 stock approx. À recaler sur banc.
    var curve = mutableListOf(
        1000 to 220.0, 1500 to 260.0, 2000 to 285.0, 3000 to 295.0, 3500 to 300.0,
        4500 to 300.0, 5500 to 285.0, 6000 to 270.0, 6500 to 245.0
    )
    fun fullLoad(rpm: Double): Double {
        if (rpm <= curve.first().first) return curve.first().second
        if (rpm >= curve.last().first) return curve.last().second
        for (i in 0 until curve.size - 1) {
            val (r0, t0) = curve[i]; val (r1, t1) = curve[i + 1]
            if (rpm in r0.toDouble()..r1.toDouble()) return t0 + (t1 - t0) * (rpm - r0) / (r1 - r0)
        }
        return curve.last().second
    }
    fun nm(rpm: Double, loadPct: Double) = fullLoad(rpm) * (loadPct / 100.0)
    fun ch(rpm: Double, nm: Double) = nm * rpm / 7121.0
}
