package com.artus.finanzas

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.ProgressBar
import android.widget.Spinner
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.Executors

class QuickAddActivity : AppCompatActivity() {

    private val executor = Executors.newSingleThreadExecutor()

    private val tipoOptions = listOf(
        "Gastos Variables",
        "Gastos Fijos",
        "Ingresos",
        "Ahorros"
    )

    private val spanishMonths = listOf(
        "enero", "febrero", "marzo", "abril", "mayo", "junio",
        "julio", "agosto", "septiembre", "octubre", "noviembre", "diciembre"
    )

    private var months: List<OptionItem> = emptyList()
    private var categories: List<OptionItem> = emptyList()

    private lateinit var tipoSpinner: Spinner
    private lateinit var nombreInput: EditText
    private lateinit var montoInput: EditText
    private lateinit var presupuestoInput: EditText
    private lateinit var mesSpinner: Spinner
    private lateinit var categoriaSpinner: Spinner
    private lateinit var fechaInput: EditText
    private lateinit var saveBtn: Button
    private lateinit var progress: ProgressBar

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_quick_add)

        window.setLayout(
            (resources.displayMetrics.widthPixels * 0.94).toInt(),
            WindowManager.LayoutParams.WRAP_CONTENT
        )
        setFinishOnTouchOutside(true)

        tipoSpinner = findViewById(R.id.spinner_tipo)
        nombreInput = findViewById(R.id.input_nombre)
        montoInput = findViewById(R.id.input_monto)
        presupuestoInput = findViewById(R.id.input_presupuesto)
        mesSpinner = findViewById(R.id.spinner_mes)
        categoriaSpinner = findViewById(R.id.spinner_categoria)
        fechaInput = findViewById(R.id.input_fecha)
        saveBtn = findViewById(R.id.btn_save)
        progress = findViewById(R.id.progress_saving)

        val btnCancel = findViewById<Button>(R.id.btn_cancel)
        btnCancel.setOnClickListener { finish() }

        // Setup Tipo spinner
        val tipoAdapter = ArrayAdapter(this, R.layout.spinner_item, tipoOptions)
        tipoAdapter.setDropDownViewResource(R.layout.spinner_dropdown_item)
        tipoSpinner.adapter = tipoAdapter

        val requestedTipo = intent.getStringExtra(FinanceWidgetProvider.EXTRA_TIPO)
        val tipoIdx = tipoOptions.indexOf(requestedTipo)
        if (tipoIdx >= 0) tipoSpinner.setSelection(tipoIdx)

        // Default date = today (local)
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        fechaInput.setText(sdf.format(Calendar.getInstance().time))

        // Load cached options immediately so the dialog opens instantaneously
        months = Prefs.getMonths(this)
        categories = Prefs.getCategories(this)
        bindOptions()

        // Silently refresh options in background
        refreshOptionsInBackground()

        saveBtn.setOnClickListener { submit() }

        nombreInput.requestFocus()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val requestedTipo = intent.getStringExtra(FinanceWidgetProvider.EXTRA_TIPO)
        val tipoIdx = tipoOptions.indexOf(requestedTipo)
        if (tipoIdx >= 0) tipoSpinner.setSelection(tipoIdx)
    }

    private fun bindOptions() {
        val mesAdapter = ArrayAdapter(this, R.layout.spinner_item, months)
        mesAdapter.setDropDownViewResource(R.layout.spinner_dropdown_item)
        mesSpinner.adapter = mesAdapter

        // Auto-select current month by Spanish name
        val currentMonthName = spanishMonths[Calendar.getInstance().get(Calendar.MONTH)]
        val matchIdx = months.indexOfFirst {
            it.name.trim().lowercase(Locale.ROOT).contains(currentMonthName)
        }
        if (matchIdx >= 0) mesSpinner.setSelection(matchIdx)

        val catAdapter = ArrayAdapter(this, R.layout.spinner_item, categories)
        catAdapter.setDropDownViewResource(R.layout.spinner_dropdown_item)
        categoriaSpinner.adapter = catAdapter
    }

    private fun refreshOptionsInBackground() {
        val baseUrl = Prefs.getBaseUrl(this)
        val pin = Prefs.getPin(this)
        executor.execute {
            val res = ApiClient.fetchOptions(baseUrl, pin)
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                if (res.ok) {
                    val hadEmpty = months.isEmpty() || categories.isEmpty()
                    months = res.months
                    categories = res.categories
                    Prefs.saveOptions(this, months, categories)
                    if (hadEmpty) bindOptions()
                } else if (res.statusCode == 401) {
                    Toast.makeText(
                        this,
                        "Configura tu PIN en la app Finanzas Artus",
                        Toast.LENGTH_LONG
                    ).show()
                    startActivity(Intent(this, MainActivity::class.java))
                    finish()
                } else if (months.isEmpty() || categories.isEmpty()) {
                    Toast.makeText(
                        this,
                        "No se pudieron cargar opciones: ${res.error}",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
    }

    private fun submit() {
        val nombre = nombreInput.text.toString().trim()
        val monto = montoInput.text.toString().trim().replace(",", ".")
        val presupuesto = presupuestoInput.text.toString().trim().replace(",", ".")
        val fecha = fechaInput.text.toString().trim()
        val tipo = tipoOptions.getOrNull(tipoSpinner.selectedItemPosition) ?: "Gastos Variables"
        val mes = months.getOrNull(mesSpinner.selectedItemPosition)
        val cat = categories.getOrNull(categoriaSpinner.selectedItemPosition)

        if (nombre.isEmpty()) {
            nombreInput.error = "Requerido"
            nombreInput.requestFocus()
            return
        }
        if (monto.isEmpty() || monto.toDoubleOrNull() == null) {
            montoInput.error = "Monto inválido"
            montoInput.requestFocus()
            return
        }
        if (mes == null || cat == null) {
            Toast.makeText(
                this,
                "Abre Finanzas Artus y pulsa Guardar y sincronizar primero",
                Toast.LENGTH_LONG
            ).show()
            return
        }

        saveBtn.isEnabled = false
        progress.visibility = View.VISIBLE

        val baseUrl = Prefs.getBaseUrl(this)
        val pin = Prefs.getPin(this)

        executor.execute {
            val res = ApiClient.submitTransaction(
                baseUrl = baseUrl,
                pin = pin,
                nombre = nombre,
                cantidadReal = monto,
                presupuesto = presupuesto,
                tipoOperacion = tipo,
                mesId = mes.id,
                categoriaId = cat.id,
                fecha = fecha
            )
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                saveBtn.isEnabled = true
                progress.visibility = View.GONE
                if (res.ok) {
                    Toast.makeText(
                        this,
                        "¡Registrado en Notion! ($nombre - \$$monto)",
                        Toast.LENGTH_SHORT
                    ).show()
                    finish()
                } else if (res.statusCode == 401) {
                    Toast.makeText(
                        this,
                        "PIN incorrecto. Actualízalo en Finanzas Artus.",
                        Toast.LENGTH_LONG
                    ).show()
                } else {
                    Toast.makeText(
                        this,
                        "Error: ${res.error}",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
    }

    override fun onDestroy() {
        executor.shutdown()
        super.onDestroy()
    }
}
