package com.example.scanner

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.sqrt

data class Res(val sym: String, val signal: Int, val winRate: Double, val trades: Int)

object Engine {
    val crypto = listOf("BTCUSDT", "ETHUSDT", "BNBUSDT", "SOLUSDT", "XRPUSDT")
    val forex = listOf("EURUSD", "GBPUSD", "USDJPY", "AUDUSD")
    const val PAYOUT = 0.82 // ubah sesuai payout kamu

    private fun http(u: String): String {
        val c = URL(u).openConnection() as HttpURLConnection
        c.connectTimeout = 8000; c.readTimeout = 8000
        c.setRequestProperty("User-Agent", "Mozilla/5.0")
        return c.inputStream.bufferedReader().use { it.readText() }
    }

    // Data publik: Binance (kripto) dan Yahoo Finance (forex). BUKAN harga Stockity.
    fun closes(sym: String, tf: String): DoubleArray =
        if (sym.endsWith("USDT")) {
            val a = JSONArray(http("https://data-api.binance.vision/api/v3/klines?symbol=$sym&interval=$tf&limit=1000"))
            DoubleArray(a.length()) { a.getJSONArray(it).getString(4).toDouble() }
        } else {
            val j = JSONObject(http("https://query1.finance.yahoo.com/v8/finance/chart/$sym=X?interval=$tf&range=5d"))
            val q = j.getJSONObject("chart").getJSONArray("result").getJSONObject(0)
                .getJSONObject("indicators").getJSONArray("quote").getJSONObject(0).getJSONArray("close")
            (0 until q.length()).filter { !q.isNull(it) }.map { q.getDouble(it) }.toDoubleArray()
        }

    fun ema(c: DoubleArray, p: Int): DoubleArray {
        val k = 2.0 / (p + 1); val e = DoubleArray(c.size); e[0] = c[0]
        for (i in 1 until c.size) e[i] = c[i] * k + e[i - 1] * (1 - k)
        return e
    }

    fun rsi(c: DoubleArray, p: Int = 14): DoubleArray {
        val r = DoubleArray(c.size) { 50.0 }
        var g = 0.0; var l = 0.0
        for (i in 1 until c.size) {
            val d = c[i] - c[i - 1]
            val up = maxOf(d, 0.0); val dn = maxOf(-d, 0.0)
            if (i <= p) { g += up / p; l += dn / p }
            else { g = (g * (p - 1) + up) / p; l = (l * (p - 1) + dn) / p }
            if (i >= p) r[i] = if (l == 0.0) 100.0 else 100 - 100 / (1 + g / l)
        }
        return r
    }

    // +1 = UP, -1 = DOWN, 0 = tunggu. Skor: tren EMA9/21 + RSI ekstrem + Bollinger(20,2).
    fun signals(c: DoubleArray): IntArray {
        val f = ema(c, 9); val s = ema(c, 21); val r = rsi(c)
        return IntArray(c.size) { i ->
            if (i < 30) 0 else {
                var m = 0.0; for (j in i - 19..i) m += c[j]; m /= 20
                var v = 0.0; for (j in i - 19..i) v += (c[j] - m) * (c[j] - m)
                val sd = sqrt(v / 20)
                var sc = if (f[i] > s[i]) 1 else -1
                if (r[i] < 35) sc++ else if (r[i] > 65) sc--
                if (c[i] < m - 2 * sd) sc++ else if (c[i] > m + 2 * sd) sc--
                if (sc >= 2) 1 else if (sc <= -2) -1 else 0
            }
        }
    }

    // Candle terakhir (masih berjalan) dibuang; backtest: tebak arah candle berikutnya.
    fun run(sym: String, tf: String): Res {
        val c = closes(sym, tf).let { it.copyOf(it.size - 1) }
        val s = signals(c)
        var w = 0; var n = 0
        for (i in 30 until c.size - 1) if (s[i] != 0) {
            n++; if ((c[i + 1] - c[i]) * s[i] > 0) w++
        }
        return Res(sym, s[c.size - 1], if (n > 0) w * 100.0 / n else 0.0, n)
    }
}
