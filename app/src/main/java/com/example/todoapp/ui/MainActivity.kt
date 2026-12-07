package com.example.todoapp.ui

import android.content.Intent
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.todoapp.data.Task
import com.example.todoapp.databinding.ActivityMainBinding
import com.example.todoapp.databinding.DialogAddTaskBinding
import com.example.todoapp.viewmodel.TaskViewModel
import com.google.android.material.chip.Chip
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.sqrt

class MainActivity : AppCompatActivity(), SensorEventListener {

    private lateinit var sensorManager: SensorManager

    // Sensor 1: Acelerómetro
    private var accelerometer: Sensor? = null
    private var lastShakeTime = 0L
    private var shakeThreshold = 25f

    // Sensor 2: Luz ambiental (con margen y cooldown para evitar parpadeos)
    private var lightSensor: Sensor? = null
    private var lastThemeChangeTime = 0L

    private var lastDeletedTask: Task? = null

    private lateinit var binding: ActivityMainBinding
    private lateinit var viewModel: TaskViewModel
    private lateinit var adapter: TaskAdapter
    private lateinit var preferencesManager: PreferencesManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        preferencesManager = PreferencesManager(this)
        viewModel = ViewModelProvider(this)[TaskViewModel::class.java]

        // Inicializar ambos sensores
        sensorManager = getSystemService(SENSOR_SERVICE) as SensorManager
        accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        lightSensor = sensorManager.getDefaultSensor(Sensor.TYPE_LIGHT)

        setupRecyclerView()
        setupCategoryFilter()

        // Observar lista de tareas
        viewModel.activeTasks.observe(this) { taskList ->
            adapter.updateData(taskList)
        }

        // Cargar sesión, tema e idioma desde DataStore
        lifecycleScope.launch {
            val isLoggedIn = preferencesManager.isLoggedInFlow.first()
            val savedUserId = preferencesManager.activeUserIdFlow.first()
            val isDark = preferencesManager.isDarkThemeFlow.first()
            val lang = preferencesManager.languageFlow.first()

            if (!isLoggedIn || savedUserId == -1) {
                startActivity(Intent(this@MainActivity, LoginActivity::class.java))
                finish()
                return@launch
            }

            // Solo aplicar el tema guardado si aún no hay uno activo (evita bucle al recrear)
            if (AppCompatDelegate.getDefaultNightMode() == AppCompatDelegate.MODE_NIGHT_UNSPECIFIED) {
                AppCompatDelegate.setDefaultNightMode(
                    if (isDark) AppCompatDelegate.MODE_NIGHT_YES else AppCompatDelegate.MODE_NIGHT_NO
                )
            }
            AppCompatDelegate.setApplicationLocales(
                LocaleListCompat.forLanguageTags(lang)
            )

            viewModel.activeUserId = savedUserId
            viewModel.loadActiveTasks()
        }

        // Búsqueda en tiempo real
        binding.etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                viewModel.filterQuery = s?.toString()?.trim().orEmpty()
                if (viewModel.activeUserId != -1) {
                    viewModel.loadActiveTasks()
                }
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        // Botones de la interfaz
        binding.btnAddTask.setOnClickListener { showAddTaskDialog() }

        binding.btnGoHistory.setOnClickListener {
            startActivity(Intent(this, CompletedHistoryActivity::class.java))
        }

        binding.btnSettings.setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }

        binding.btnLogout.setOnClickListener {
            lifecycleScope.launch {
                preferencesManager.saveSession(isLoggedIn = false, userId = -1)
                AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO)
                AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags("es"))
                startActivity(Intent(this@MainActivity, LoginActivity::class.java))
                finish()
            }
        }
    }

    override fun onSensorChanged(event: SensorEvent?) {
        event?.let {
            when (it.sensor.type) {
                // Lógica del Acelerómetro
                Sensor.TYPE_ACCELEROMETER -> {
                    val x = it.values[0]
                    val y = it.values[1]
                    val z = it.values[2]

                    val acceleration = sqrt(x * x + y * y + z * z)
                    val currentTime = System.currentTimeMillis()

                    if (acceleration > shakeThreshold && currentTime - lastShakeTime > 1000) {
                        lastShakeTime = currentTime
                        showShakeConfirmation()
                    }
                }

                // Lógica del Sensor de Luz (en lux) sin parpadeo
                Sensor.TYPE_LIGHT -> {
                    val lux = it.values[0]
                    val currentTime = System.currentTimeMillis()
                    val currentNightMode = AppCompatDelegate.getDefaultNightMode()

                    if (currentTime - lastThemeChangeTime > 2000) {
                        if (lux < 10f && currentNightMode != AppCompatDelegate.MODE_NIGHT_YES) {
                            lastThemeChangeTime = currentTime
                            AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES)
                        } else if (lux > 30f && currentNightMode != AppCompatDelegate.MODE_NIGHT_NO) {
                            lastThemeChangeTime = currentTime
                            AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO)
                        }
                    }
                }
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    private fun showShakeConfirmation() {
        val firstPendingTask = viewModel.activeTasks.value?.firstOrNull()

        if (firstPendingTask == null) {
            Toast.makeText(this, "No hay tareas pendientes para completar", Toast.LENGTH_SHORT).show()
            return
        }

        AlertDialog.Builder(this)
            .setTitle("¡Movimiento detectado!")
            .setMessage("¿Deseas completar la tarea \"${firstPendingTask.title}\"?")
            .setPositiveButton("Completar") { _, _ ->
                val updatedTask = firstPendingTask.copy(status = "COMPLETADA")
                viewModel.updateTask(updatedTask)
                Snackbar.make(binding.root, "Tarea completada", Snackbar.LENGTH_SHORT).show()
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun setupRecyclerView() {
        adapter = TaskAdapter(
            tasks = emptyList(),
            onStatusChange = { task, newStatus ->
                val updatedTask = task.copy(status = newStatus)
                viewModel.updateTask(updatedTask)
            },
            onDelete = { task ->
                lastDeletedTask = task
                viewModel.deleteTask(task.id)
            }
        )
        binding.rvTasks.layoutManager = LinearLayoutManager(this)
        binding.rvTasks.adapter = adapter
    }

    private fun setupCategoryFilter() {
        val spinnerAdapter = DialogAddTaskBinding.inflate(layoutInflater).spCategory.adapter
        val categories = if (spinnerAdapter != null) {
            (0 until spinnerAdapter.count).map { index ->
                spinnerAdapter.getItem(index).toString()
            }
        } else {
            emptyList()
        }
        val allOptions = listOf("Todas") + categories

        binding.chipGroupCategories.removeAllViews()

        allOptions.forEachIndexed { index, categoryName ->
            val chip = Chip(this).apply {
                text = categoryName
                isCheckable = true
                isChecked = (index == 0)

                setOnCheckedChangeListener { _, isChecked ->
                    if (isChecked) {
                        viewModel.filterCategory = if (categoryName == "Todas") null else categoryName
                        if (viewModel.activeUserId != -1) {
                            viewModel.loadActiveTasks()
                        }
                    }
                }
            }
            binding.chipGroupCategories.addView(chip)
        }
    }

    private fun showAddTaskDialog() {
        val dialogBinding = DialogAddTaskBinding.inflate(LayoutInflater.from(this))

        AlertDialog.Builder(this)
            .setView(dialogBinding.root)
            .setPositiveButton("Guardar") { dialog, _ ->
                val title = dialogBinding.etTitle.text.toString().trim()
                val desc = dialogBinding.etDescription.text.toString().trim()
                val category = dialogBinding.spCategory.selectedItem?.toString().orEmpty()
                val priority = dialogBinding.spPriority.selectedItem?.toString().orEmpty()

                if (title.isNotEmpty()) {
                    viewModel.addTask(title, desc, category, priority, "PENDIENTE")
                } else {
                    Toast.makeText(this, "El título es obligatorio", Toast.LENGTH_SHORT).show()
                }
                dialog.dismiss()
            }
            .setNegativeButton("Cancelar") { dialog, _ -> dialog.dismiss() }
            .create()
            .show()
    }

    override fun onResume() {
        super.onResume()
        if (viewModel.activeUserId != -1) {
            viewModel.loadActiveTasks()
        }
        accelerometer?.let {
            sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_UI)
        }
        lightSensor?.let {
            sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL)
        }
    }

    override fun onPause() {
        super.onPause()
        sensorManager.unregisterListener(this)
    }
}