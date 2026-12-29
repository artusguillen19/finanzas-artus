package com.artus.finanzas

import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

data class OptionsResult(
    val ok: Boolean,
    val statusCode: Int,
    val months: List<OptionItem> = emptyList(),
    val categories: List<OptionItem> = emptyList(),
    val error: String = ""
)

data class ApiResult(
    val ok: Boolean,
    val statusCode: Int,
    val error: String = ""
)

object ApiClient {
    private const val TIMEOUT_MS = 15_000

    private fun readBody(conn: HttpURLConnection): String {
        val stream = try {
            if (conn.responseCode in 200..299) conn.inputStream else conn.errorStream
        } catch (_: Exception) {
            conn.errorStream
        } ?: return ""
        return BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }
    }

    private fun parseOptionArray(arr: JSONArray?): List<OptionItem> {
        if (arr == null) return emptyList()
        val list = ArrayList<OptionItem>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            list.add(OptionItem(o.getString("id"), o.getString("name")))
        }
        return list
    }

    fun verifyPin(baseUrl: String, pin: String): ApiResult {
        var conn: HttpURLConnection? = null
        return try {
            val url = URL("$baseUrl/api/auth/verify")
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                if (pin.isNotEmpty()) setRequestProperty("X-App-Pin", pin)
            }
            val body = JSONObject().put("pin", pin).toString()
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(body) }
            val code = conn.responseCode
            if (code in 200..299) {
                ApiResult(true, code)
            } else {
                val errBody = readBody(conn)
                val msg = extractError(errBody, "PIN incorrecto ($code)")
                ApiResult(false, code, msg)
            }
        } catch (e: Exception) {
            ApiResult(false, 0, e.message ?: "Error de conexión")
        } finally {
            conn?.disconnect()
        }
    }

    fun fetchOptions(baseUrl: String, pin: String): OptionsResult {
        var conn: HttpURLConnection? = null
        return try {
            val url = URL("$baseUrl/api/options")
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
                if (pin.isNotEmpty()) setRequestProperty("X-App-Pin", pin)
            }
            val code = conn.responseCode
            val body = readBody(conn)
            if (code in 200..299) {
                val json = JSONObject(body)
                OptionsResult(
                    ok = true,
                    statusCode = code,
                    months = parseOptionArray(json.optJSONArray("meses")),
                    categories = parseOptionArray(json.optJSONArray("categorias"))
                )
            } else {
                OptionsResult(
                    ok = false,
                    statusCode = code,
                    error = extractError(body, "Error HTTP $code")
                )
            }
        } catch (e: Exception) {
            OptionsResult(false, 0, error = e.message ?: "Error de conexión")
        } finally {
            conn?.disconnect()
        }
    }

    fun submitTransaction(
        baseUrl: String,
        pin: String,
        nombre: String,
        cantidadReal: String,
        presupuesto: String,
        tipoOperacion: String,
        mesId: String,
        categoriaId: String,
        fecha: String
    ): ApiResult {
        var conn: HttpURLConnection? = null
        return try {
            val url = URL("$baseUrl/api/transactions")
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                if (pin.isNotEmpty()) setRequestProperty("X-App-Pin", pin)
            }
            val payload = JSONObject()
                .put("nombre", nombre)
                .put("cantidadReal", cantidadReal)
                .put("tipoOperacion", tipoOperacion)
                .put("mesId", mesId)
                .put("categoriaId", categoriaId)
                .put("fecha", fecha)
            if (presupuesto.isNotBlank()) {
                payload.put("presupuesto", presupuesto)
            }
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use {
                it.write(payload.toString())
            }
            val code = conn.responseCode
            if (code in 200..299) {
                ApiResult(true, code)
            } else {
                val errBody = readBody(conn)
                ApiResult(false, code, extractError(errBody, "Error HTTP $code"))
            }
        } catch (e: Exception) {
            ApiResult(false, 0, e.message ?: "Error de conexión")
        } finally {
            conn?.disconnect()
        }
    }

    private fun extractError(body: String, fallback: String): String {
        if (body.isBlank()) return fallback
        return try {
            val json = JSONObject(body)
            val err = json.opt("error")
            when (err) {
                is JSONObject -> err.optString("message", fallback)
                is String -> err.ifBlank { fallback }
                else -> json.optString("message", fallback)
            }
        } catch (_: Exception) {
            fallback
        }
    }
}
