package com.artus.finanzas

import android.app.DatePickerDialog
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.view.inputmethod.InputMethodManager
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.Executors

class QuickAddActivity : AppCompatActivity() {

    private val executor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())

    private val spanishMonths = listOf(
        "enero", "febrero", "marzo", "abril", "mayo", "junio",
        "julio", "agosto", "septiembre", "octubre", "noviembre", "diciembre"
    )

    private val tipoLabels = mapOf(
        "Gastos Variables" to "Variable",
        "Gastos Fijos" to "Fijo",
        "Ingresos" to "Ingreso",
        "Ahorros" to "Ahorro"
    )

    private var selectedTipo: String = "Gastos Variables"
    private var selectedCalendar: Calendar = Calendar.getInstance()
    private var months: List<OptionItem> = emptyList()
    private var categories: List<OptionItem> = emptyList()

    private lateinit var glassCard: FrameLayout
    private lateinit var stageMenu: LinearLayout
    private lateinit var stageSubmenu: LinearLayout
    private lateinit var stageForm: LinearLayout
    private lateinit var stageDone: LinearLayout

    private lateinit var submenuTitle: TextView
    private lateinit var subOptLeft: View
    private lateinit var subOptLeftIcon: ImageView
    private lateinit var subOptLeftLabel: TextView
    private lateinit var subOptRight: View
    private lateinit var subOptRightIcon: ImageView
    private lateinit var subOptRightLabel: TextView

    private lateinit var chipTipoLabel: TextView
    private lateinit var todayBadge: TextView
    private lateinit var nombreInput: EditText
    private lateinit var montoInput: EditText
    private lateinit var presupuestoInput: EditText
    private lateinit var fechaInput: EditText
    private lateinit var mesSpinner: Spinner
    private lateinit var categoriaSpinner: Spinner
    private lateinit var sectionMore: LinearLayout
    private lateinit var btnToggleMore: TextView
    private lateinit var saveBtn: Button
    private lateinit var progress: ProgressBar
    private lateinit var doneCircle: FrameLayout
    private lateinit var doneSubtitle: TextView

    private lateinit var optionViews: List<View>

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_quick_add)

        // Full-screen translucent overlay with real blur behind on Android 12+
        window.setLayout(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
            window.attributes = window.attributes.apply {
                blurBehindRadius = 48
            }
        }

        val scrimRoot = findViewById<FrameLayout>(R.id.scrim_root)
        scrimRoot.setOnClickListener { dismissSmoothly() }

        glassCard = findViewById(R.id.glass_card)
        stageMenu = findViewById(R.id.stage_menu)
        stageSubmenu = findViewById(R.id.stage_submenu)
        stageForm = findViewById(R.id.stage_form)
        stageDone = findViewById(R.id.stage_done)

        submenuTitle = findViewById(R.id.submenu_title)
        subOptLeft = findViewById(R.id.sub_opt_left)
        subOptLeftIcon = findViewById(R.id.sub_opt_left_icon)
        subOptLeftLabel = findViewById(R.id.sub_opt_left_label)
        subOptRight = findViewById(R.id.sub_opt_right)
        subOptRightIcon = findViewById(R.id.sub_opt_right_icon)
        subOptRightLabel = findViewById(R.id.sub_opt_right_label)

        chipTipoLabel = findViewById(R.id.chip_tipo_label)
        nombreInput = findViewById(R.id.input_nombre)
        montoInput = findViewById(R.id.input_monto)
        presupuestoInput = findViewById(R.id.input_presupuesto)
        fechaInput = findViewById(R.id.input_fecha)
        mesSpinner = findViewById(R.id.spinner_mes)
        categoriaSpinner = findViewById(R.id.spinner_categoria)
        sectionMore = findViewById(R.id.section_more)
        btnToggleMore = findViewById(R.id.btn_toggle_more)
        saveBtn = findViewById(R.id.btn_save)
        progress = findViewById(R.id.progress_saving)
        doneCircle = findViewById(R.id.done_circle)
        doneSubtitle = findViewById(R.id.done_subtitle)

        val optGroupIngresos = findViewById<View>(R.id.opt_group_ingresos)
        val optGroupGastos = findViewById<View>(R.id.opt_group_gastos)
        optionViews = listOf(optGroupIngresos, optGroupGastos)

        optGroupIngresos.setOnClickListener { openSubmenu("Ingresos") }
        optGroupGastos.setOnClickListener { openSubmenu("Gastos") }

        findViewById<View>(R.id.btn_back_root).setOnClickListener { morphToMenu() }

        findViewById<ImageView>(R.id.btn_open_settings).setOnClickListener {
            startActivity(Intent(this, MainActivity::class.java))
            finish()
        }

        findViewById<View>(R.id.btn_back_menu).setOnClickListener {
            hideKeyboard()
            morphToSubmenu()
        }

        // Default date = today (local) + tappable DatePickerDialog
        todayBadge = findViewById(R.id.text_today_badge)
        updateDateDisplay()
        todayBadge.setOnClickListener { openDatePicker() }
        fechaInput.setOnClickListener { openDatePicker() }

        btnToggleMore.setOnClickListener {
            val showing = sectionMore.visibility == View.VISIBLE
            if (showing) {
                sectionMore.visibility = View.GONE
                btnToggleMore.text = "+ Presupuesto / Fecha"
            } else {
                sectionMore.visibility = View.VISIBLE
                sectionMore.alpha = 0f
                sectionMore.animate().alpha(1f).setDuration(180).start()
                btnToggleMore.text = "− Ocultar extras"
            }
        }

        saveBtn.setOnClickListener { submit() }

        // Load cached options instantly and refresh silently in background
        months = Prefs.getMonths(this)
        categories = Prefs.getCategories(this)
        bindOptions()
        refreshOptionsInBackground()

        // Animate entrance of the Liquid Glass sheet + staggered option pills
        animateEntrance()
    }

    private fun animateEntrance() {
        glassCard.alpha = 0f
        glassCard.scaleX = 0.88f
        glassCard.scaleY = 0.88f
        glassCard.translationY = 24f
        glassCard.animate()
            .alpha(1f)
            .scaleX(1f)
            .scaleY(1f)
            .translationY(0f)
            .setDuration(240)
            .setInterpolator(OvershootInterpolator(0.9f))
            .start()

        optionViews.forEachIndexed { i, v ->
            v.alpha = 0f
            v.translationY = 20f
            v.scaleX = 0.94f
            v.scaleY = 0.94f
            v.animate()
                .alpha(1f)
                .translationY(0f)
                .scaleX(1f)
                .scaleY(1f)
                .setStartDelay((45 * i).toLong())
                .setDuration(220)
                .setInterpolator(DecelerateInterpolator())
                .start()
        }
    }

    private fun openSubmenu(group: String) {
        submenuTitle.text = group
        if (group == "Ingresos") {
            subOptLeftIcon.setImageResource(R.drawable.ic_ingreso)
            subOptLeftLabel.text = "Ingreso"
            subOptLeft.setOnClickListener { openFormFor("Ingresos") }

            subOptRightIcon.setImageResource(R.drawable.ic_ahorro)
            subOptRightLabel.text = "Ahorro"
            subOptRight.setOnClickListener { openFormFor("Ahorros") }
        } else {
            subOptLeftIcon.setImageResource(R.drawable.ic_variable)
            subOptLeftLabel.text = "Variable"
            subOptLeft.setOnClickListener { openFormFor("Gastos Variables") }

            subOptRightIcon.setImageResource(R.drawable.ic_fijo)
            subOptRightLabel.text = "Fijo"
            subOptRight.setOnClickListener { openFormFor("Gastos Fijos") }
        }

        stageMenu.animate()
            .alpha(0f)
            .translationY(-14f)
            .setDuration(130)
            .withEndAction {
                stageMenu.visibility = View.GONE
                stageSubmenu.visibility = View.VISIBLE
                stageSubmenu.alpha = 0f
                stageSubmenu.translationY = 16f
                stageSubmenu.animate()
                    .alpha(1f)
                    .translationY(0f)
                    .setDuration(190)
                    .setInterpolator(DecelerateInterpolator())
                    .start()
            }
            .start()
    }

    private fun openFormFor(tipo: String) {
        selectedTipo = tipo
        chipTipoLabel.text = tipoLabels[tipo] ?: tipo

        stageSubmenu.animate()
            .alpha(0f)
            .translationY(-16f)
            .setDuration(140)
            .withEndAction {
                stageSubmenu.visibility = View.GONE
                stageForm.visibility = View.VISIBLE
                stageForm.alpha = 0f
                stageForm.translationY = 18f
                stageForm.animate()
                    .alpha(1f)
                    .translationY(0f)
                    .setDuration(200)
                    .setInterpolator(DecelerateInterpolator())
                    .withEndAction {
                        nombreInput.requestFocus()
                        showKeyboard(nombreInput)
                    }
                    .start()
            }
            .start()
    }

    private fun morphToSubmenu() {
        stageForm.animate()
            .alpha(0f)
            .translationY(16f)
            .setDuration(130)
            .withEndAction {
                stageForm.visibility = View.GONE
                stageSubmenu.visibility = View.VISIBLE
                stageSubmenu.alpha = 0f
                stageSubmenu.translationY = -12f
                stageSubmenu.animate()
                    .alpha(1f)
                    .translationY(0f)
                    .setDuration(180)
                    .setInterpolator(DecelerateInterpolator())
                    .start()
            }
            .start()
    }

    private fun morphToMenu() {
        stageSubmenu.animate()
            .alpha(0f)
            .translationY(16f)
            .setDuration(130)
            .withEndAction {
                stageSubmenu.visibility = View.GONE
                stageMenu.visibility = View.VISIBLE
                stageMenu.alpha = 0f
                stageMenu.translationY = -12f
                stageMenu.animate()
                    .alpha(1f)
                    .translationY(0f)
                    .setDuration(180)
                    .setInterpolator(DecelerateInterpolator())
                    .start()
            }
            .start()
    }

    private fun showDoneAndClose(nombre: String, monto: String) {
        hideKeyboard()
        doneSubtitle.text = "$nombre · \$$monto"
        stageForm.animate()
            .alpha(0f)
            .scaleX(0.95f)
            .scaleY(0.95f)
            .setDuration(140)
            .withEndAction {
                stageForm.visibility = View.GONE
                stageDone.visibility = View.VISIBLE
                doneCircle.scaleX = 0.5f
                doneCircle.scaleY = 0.5f
                doneCircle.animate()
                    .scaleX(1f)
                    .scaleY(1f)
                    .setDuration(280)
                    .setInterpolator(OvershootInterpolator(1.3f))
                    .start()
                mainHandler.postDelayed({ dismissSmoothly() }, 900)
            }
            .start()
    }

    private fun dismissSmoothly() {
        hideKeyboard()
        glassCard.animate()
            .alpha(0f)
            .scaleX(0.92f)
            .scaleY(0.92f)
            .setDuration(150)
            .withEndAction {
                finish()
                overridePendingTransition(0, 0)
            }
            .start()
    }

    private fun showKeyboard(view: View) {
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.showSoftInput(view, InputMethodManager.SHOW_IMPLICIT)
    }

    private fun hideKeyboard() {
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        currentFocus?.let { imm.hideSoftInputFromWindow(it.windowToken, 0) }
    }

    private fun updateDateDisplay() {
        val iso = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(selectedCalendar.time)
        val short = SimpleDateFormat("d MMM", Locale("es", "ES")).format(selectedCalendar.time)
        fechaInput.setText(iso)
        todayBadge.text = "$short ▾"
    }

    private fun openDatePicker() {
        hideKeyboard()
        val year = selectedCalendar.get(Calendar.YEAR)
        val month = selectedCalendar.get(Calendar.MONTH)
        val day = selectedCalendar.get(Calendar.DAY_OF_MONTH)

        DatePickerDialog(
            this,
            android.R.style.Theme_DeviceDefault_Dialog_Alert,
            { _, y, m, d ->
                selectedCalendar.set(Calendar.YEAR, y)
                selectedCalendar.set(Calendar.MONTH, m)
                selectedCalendar.set(Calendar.DAY_OF_MONTH, d)
                updateDateDisplay()
                // Also sync the Month dropdown to match the picked date
                val pickedMonthName = spanishMonths[m]
                val matchIdx = months.indexOfFirst {
                    it.name.trim().lowercase(Locale.ROOT).contains(pickedMonthName)
                }
                if (matchIdx >= 0) mesSpinner.setSelection(matchIdx)
            },
            year,
            month,
            day
        ).show()
    }

    private fun bindOptions() {
        val mesAdapter = ArrayAdapter(this, R.layout.spinner_item, months)
        mesAdapter.setDropDownViewResource(R.layout.spinner_dropdown_item)
        mesSpinner.adapter = mesAdapter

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
                        "Configura tu PIN en Finanzas Artus",
                        Toast.LENGTH_LONG
                    ).show()
                    startActivity(Intent(this, MainActivity::class.java))
                    finish()
                }
            }
        }
    }

    private fun submit() {
        val nombre = nombreInput.text.toString().trim()
        val monto = montoInput.text.toString().trim().replace(",", ".")
        val presupuesto = presupuestoInput.text.toString().trim().replace(",", ".")
        val fecha = fechaInput.text.toString().trim()
        val mes = months.getOrNull(mesSpinner.selectedItemPosition)
        val cat = categories.getOrNull(categoriaSpinner.selectedItemPosition)

        if (nombre.isEmpty()) {
            nombreInput.error = "Requerido"
            nombreInput.requestFocus()
            return
        }
        if (monto.isEmpty() || monto.toDoubleOrNull() == null) {
            montoInput.error = "Inválido"
            montoInput.requestFocus()
            return
        }
        if (mes == null || cat == null) {
            Toast.makeText(
                this,
                "Toca ⚙ y pulsa Guardar y sincronizar primero",
                Toast.LENGTH_LONG
            ).show()
            return
        }

        saveBtn.isEnabled = false
        saveBtn.text = ""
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
                tipoOperacion = selectedTipo,
                mesId = mes.id,
                categoriaId = cat.id,
                fecha = fecha
            )
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                saveBtn.isEnabled = true
                saveBtn.text = "Guardar"
                progress.visibility = View.GONE
                if (res.ok) {
                    showDoneAndClose(nombre, monto)
                } else if (res.statusCode == 401) {
                    Toast.makeText(
                        this,
                        "PIN incorrecto. Actualízalo en ⚙",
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
        mainHandler.removeCallbacksAndMessages(null)
        executor.shutdown()
        super.onDestroy()
    }
}
