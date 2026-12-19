package com.m54logger

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

class CsvLogger(ctx: Context, private val keys: List<String>) {
    val file: File
    private val w: java.io.BufferedWriter
    init {
        val dir = ctx.getExternalFilesDir(null) ?: ctx.filesDir
        val name = "log_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date()) + ".csv"
        file = File(dir, name)
        w = file.bufferedWriter()
        w.write("t_ms," + keys.joinToString(",") + ",nm_est,ch_est\n")
    }
    private val t0 = System.currentTimeMillis()
    fun write(v: Map<String, Double>, nm: Double?, ch: Double?) {
        val row = keys.joinToString(",") { v[it]?.let { x -> "%.2f".format(Locale.US, x) } ?: "" }
        w.write("${System.currentTimeMillis() - t0},$row,${nm?.let { "%.1f".format(Locale.US, it) } ?: ""},${ch?.let { "%.1f".format(Locale.US, it) } ?: ""}\n")
    }
    fun close() { try { w.flush(); w.close() } catch (_: Exception) {} }
}
