package com.example.domain

import com.example.data.local.SessionEntity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object CsvExporter {

    private val dateFormatter = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())

    /**
     * Generates RFC-4180 compliant CSV with UTF-8 BOM so desktop spreadsheet apps
     * display Chinese charger labels cleanly without encoding issues.
     */
    fun buildSessionsCsv(sessions: List<SessionEntity>): String {
        val sb = StringBuilder()
        sb.append('\uFEFF')
        sb.appendLine(
            "ID,ChargerLabel,StartTime,EndTime,DurationMinutes,StartLevel%,EndLevel%," +
                "AvgPowerW,PeakPowerW,EnergyWh,AvgTempC,MaxTempC,SampleCount"
        )
        for (session in sessions) {
            val endMs = session.endTime ?: session.startTime
            val durationMin = ((endMs - session.startTime).coerceAtLeast(0L)) / 60_000.0
            sb.append(session.id).append(',')
            sb.append(escapeCsv(session.chargerLabel)).append(',')
            sb.append(escapeCsv(dateFormatter.format(Date(session.startTime)))).append(',')
            sb.append(escapeCsv(session.endTime?.let { dateFormatter.format(Date(it)) } ?: "")).append(',')
            sb.append(String.format(Locale.US, "%.1f", durationMin)).append(',')
            sb.append(session.startLevel).append(',')
            sb.append(session.endLevel).append(',')
            sb.append(String.format(Locale.US, "%.2f", session.avgPowerMw / 1000.0)).append(',')
            sb.append(String.format(Locale.US, "%.2f", session.peakPowerMw / 1000.0)).append(',')
            sb.append(String.format(Locale.US, "%.3f", session.energyWh)).append(',')
            sb.append(String.format(Locale.US, "%.1f", session.avgTempC)).append(',')
            sb.append(String.format(Locale.US, "%.1f", session.maxTempC)).append(',')
            sb.append(session.sampleCount)
            sb.appendLine()
        }
        return sb.toString()
    }

    private fun escapeCsv(value: String): String {
        val needsQuotes = value.contains(',') || value.contains('"') || value.contains('\n') || value.contains('\r')
        if (!needsQuotes) return value
        return "\"" + value.replace("\"", "\"\"") + "\""
    }
}
