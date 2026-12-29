package com.artus.finanzas

import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.ProgressBar
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity() {

    private val executor = Executors.newSingleThreadExecutor()

    private lateinit var urlInput: EditText
    private lateinit var pinInput: EditText
    private lateinit var syncBtn: Button
    private lateinit var progress: ProgressBar
    private lateinit var statusText: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        urlInput = findViewById(R.id.input_url)
        pinInput = findViewById(R.id.input_pin)
        syncBtn = findViewById(R.id.btn_sync)
        progress = findViewById(R.id.progress_sync)
        statusText = findViewById(R.id.text_status)

        urlInput.setText(Prefs.getBaseUrl(this))
        pinInput.setText(Prefs.getPin(this))

        val cachedM = Prefs.getMonths(this).size
        val cachedC = Prefs.getCategories(this).size
        if (cachedM > 0 && cachedC > 0) {
            statusText.text = "Sincronizado · $cachedM meses · $cachedC categorías"
        }

        syncBtn.setOnClickListener { saveAndSync() }
    }

    private fun saveAndSync() {
        val url = urlInput.text.toString().trim().trimEnd('/')
        val pin = pinInput.text.toString().trim()

        if (!url.startsWith("https://")) {
            statusText.text = "La URL debe empezar con https://"
            return
        }

        Prefs.setBaseUrl(this, url)
        Prefs.setPin(this, pin)

        syncBtn.isEnabled = false
        progress.visibility = View.VISIBLE
        statusText.text = "Conectando..."

        executor.execute {
            val verify = ApiClient.verifyPin(url, pin)
            if (!verify.ok) {
                runOnUiThread {
                    syncBtn.isEnabled = true
                    progress.visibility = View.GONE
                    statusText.text = "Error de PIN: ${verify.error}"
                }
                return@execute
            }

            val opts = ApiClient.fetchOptions(url, pin)
            runOnUiThread {
                syncBtn.isEnabled = true
                progress.visibility = View.GONE
                if (opts.ok) {
                    Prefs.saveOptions(this, opts.months, opts.categories)
                    FinanceWidgetProvider.updateAll(this)
                    statusText.text =
                        "✅ Conectado · ${opts.months.size} meses · ${opts.categories.size} categorías\n\nYa puedes agregar el widget desde tu pantalla de inicio."
                } else {
                    statusText.text = "Error al sincronizar: ${opts.error}"
                }
            }
        }
    }

    override fun onDestroy() {
        executor.shutdown()
        super.onDestroy()
    }
}
