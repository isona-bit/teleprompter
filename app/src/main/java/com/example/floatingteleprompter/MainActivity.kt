package com.example.floatingteleprompter

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.provider.OpenableColumns
import android.util.TypedValue
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.SeekBar
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import java.io.BufferedReader
import java.io.InputStreamReader
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var etProjectTitle: EditText
    private lateinit var etScript: EditText
    private lateinit var spFont: Spinner
    private lateinit var sbFontSize: SeekBar
    private lateinit var tvFontSizeLabel: TextView
    private lateinit var sbLetterSpacing: SeekBar
    private lateinit var tvLetterSpacingLabel: TextView
    private lateinit var sbLineSpacing: SeekBar
    private lateinit var tvLineSpacingLabel: TextView
    private lateinit var sbOpacity: SeekBar
    private lateinit var tvOpacityLabel: TextView
    private lateinit var sbSpeed: SeekBar
    private lateinit var tvSpeedLabel: TextView

    private var currentProjectId: String? = null
    private var selectedColorHex: String = "#FFFFFF"
    private var selectedFontIndex: Int = 0

    private val overlayPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        if (Settings.canDrawOverlays(this)) {
            startPrompterService()
        } else {
            Toast.makeText(this, "다른 앱 위에 표시 권한이 필요합니다.", Toast.LENGTH_SHORT).show()
        }
    }

    private val txtPickerLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            loadTextFileFromUri(uri)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        etProjectTitle = findViewById(R.id.etProjectTitle)
        etScript = findViewById(R.id.etScript)
        spFont = findViewById(R.id.spFont)
        sbFontSize = findViewById(R.id.sbFontSize)
        tvFontSizeLabel = findViewById(R.id.tvFontSizeLabel)
        sbLetterSpacing = findViewById(R.id.sbLetterSpacing)
        tvLetterSpacingLabel = findViewById(R.id.tvLetterSpacingLabel)
        sbLineSpacing = findViewById(R.id.sbLineSpacing)
        tvLineSpacingLabel = findViewById(R.id.tvLineSpacingLabel)
        sbOpacity = findViewById(R.id.sbOpacity)
        tvOpacityLabel = findViewById(R.id.tvOpacityLabel)
        sbSpeed = findViewById(R.id.sbSpeed)
        tvSpeedLabel = findViewById(R.id.tvSpeedLabel)

        val btnNewProject: Button = findViewById(R.id.btnNewProject)
        val btnLoadProject: Button = findViewById(R.id.btnLoadProject)
        val btnSaveProject: Button = findViewById(R.id.btnSaveProject)
        val btnImportTxt: Button = findViewById(R.id.btnImportTxt)
        val btnStart: Button = findViewById(R.id.btnStartOverlay)
        val btnStop: Button = findViewById(R.id.btnStopOverlay)

        val prefs = getSharedPreferences("prompter_prefs", Context.MODE_PRIVATE)
        currentProjectId = prefs.getString("current_project_id", null)
        etProjectTitle.setText(prefs.getString("current_project_title", ""))
        etScript.setText(prefs.getString("script", ""))

        selectedColorHex = prefs.getString("text_color", "#FFFFFF") ?: "#FFFFFF"
        selectedFontIndex = prefs.getInt("font_index", 0)
        val savedFontSize = prefs.getInt("font_size", 18).coerceIn(8, 44)
        val savedLetterStep = prefs.getInt("letter_step", 5)
        val savedLineStep = prefs.getInt("line_step", 13)
        val savedOpacityStep = prefs.getInt("opacity_step", 7)
        val savedSpeed = prefs.getInt("speed", 3)

        val adapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, FontHelper.fontNames)
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        spFont.adapter = adapter
        spFont.setSelection(selectedFontIndex)

        sbFontSize.progress = savedFontSize
        sbLetterSpacing.progress = savedLetterStep
        sbLineSpacing.progress = savedLineStep
        sbOpacity.progress = savedOpacityStep
        sbSpeed.progress = savedSpeed

        updatePreview()

        btnNewProject.setOnClickListener {
            AlertDialog.Builder(this)
                .setTitle("새 프로젝트")
                .setMessage("현재 작성 중인 제목과 대본을 비우고 새 프로젝트를 시작할까요?")
                .setPositiveButton("새로 만들기") { _, _ ->
                    currentProjectId = null
                    etProjectTitle.setText("")
                    etScript.setText("")
                    saveDraftState()
                    Toast.makeText(this, "새 프로젝트가 준비되었습니다.", Toast.LENGTH_SHORT).show()
                }
                .setNegativeButton("취소", null)
                .show()
        }

        btnSaveProject.setOnClickListener {
            val titleInput = etProjectTitle.text.toString().trim()
            val finalTitle = if (titleInput.isBlank()) {
                val firstLine = etScript.text.toString().lines().firstOrNull { it.isNotBlank() }?.trim().orEmpty()
                if (firstLine.isNotBlank()) firstLine.take(20) else "새 대본 프로젝트"
            } else {
                titleInput
            }
            etProjectTitle.setText(finalTitle)

            val saved = ProjectStorage.saveProject(
                context = this,
                projectId = currentProjectId,
                title = finalTitle,
                script = etScript.text.toString()
            )
            currentProjectId = saved.id
            saveDraftState()
            Toast.makeText(this, "'${saved.title}' 저장 완료", Toast.LENGTH_SHORT).show()
        }

        btnLoadProject.setOnClickListener {
            showProjectListDialog()
        }

        btnImportTxt.setOnClickListener {
            txtPickerLauncher.launch(arrayOf("text/*", "application/octet-stream"))
        }

        findViewById<Button>(R.id.btnColorWhite).setOnClickListener {
            selectedColorHex = "#FFFFFF"; updatePreview()
        }
        findViewById<Button>(R.id.btnColorYellow).setOnClickListener {
            selectedColorHex = "#FFE600"; updatePreview()
        }
        findViewById<Button>(R.id.btnColorCyan).setOnClickListener {
            selectedColorHex = "#00F0FF"; updatePreview()
        }
        findViewById<Button>(R.id.btnColorGreen).setOnClickListener {
            selectedColorHex = "#5CFF5C"; updatePreview()
        }
        findViewById<Button>(R.id.btnColorPink).setOnClickListener {
            selectedColorHex = "#FF80DF"; updatePreview()
        }

        spFont.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                (parent?.getChildAt(0) as? TextView)?.setTextColor(Color.WHITE)
                selectedFontIndex = position
                updatePreview()
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        sbFontSize.setOnSeekBarChangeListener(simpleSeekListener { updatePreview() })
        sbLetterSpacing.setOnSeekBarChangeListener(simpleSeekListener { updatePreview() })
        sbLineSpacing.setOnSeekBarChangeListener(simpleSeekListener { updatePreview() })
        sbOpacity.setOnSeekBarChangeListener(simpleSeekListener { updatePreview() })
        sbSpeed.setOnSeekBarChangeListener(simpleSeekListener { updatePreview() })

        btnStart.setOnClickListener {
            saveDraftState()
            if (!Settings.canDrawOverlays(this)) {
                val intent = Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:$packageName")
                )
                overlayPermissionLauncher.launch(intent)
            } else {
                startPrompterService()
            }
        }

        btnStop.setOnClickListener {
            stopService(Intent(this, OverlayPrompterService::class.java))
        }
    }

    private fun showProjectListDialog() {
        val projects = ProjectStorage.getAllProjects(this)
        if (projects.isEmpty()) {
            Toast.makeText(this, "저장된 프로젝트가 없습니다.", Toast.LENGTH_SHORT).show()
            return
        }

        val df = SimpleDateFormat("MM/dd HH:mm", Locale.KOREA)
        val labels = projects.map { proj ->
            val timeStr = if (proj.updatedAt > 0L) df.format(Date(proj.updatedAt)) else ""
            "▪ ${proj.title}  ($timeStr)"
        }.toTypedArray()

        AlertDialog.Builder(this)
            .setTitle("저장된 프로젝트 불러오기")
            .setItems(labels) { _, which ->
                val chosen = projects[which]
                currentProjectId = chosen.id
                etProjectTitle.setText(chosen.title)
                etScript.setText(chosen.script)
                saveDraftState()
                Toast.makeText(this, "'${chosen.title}' 불러왔습니다.", Toast.LENGTH_SHORT).show()
            }
            .setNeutralButton("삭제 관리") { _, _ ->
                showDeleteProjectDialog(projects, labels)
            }
            .setNegativeButton("닫기", null)
            .show()
    }

    private fun showDeleteProjectDialog(projects: List<PrompterProject>, labels: Array<String>) {
        AlertDialog.Builder(this)
            .setTitle("삭제할 프로젝트 선택")
            .setItems(labels) { _, which ->
                val target = projects[which]
                ProjectStorage.deleteProject(this, target.id)
                if (currentProjectId == target.id) {
                    currentProjectId = null
                }
                Toast.makeText(this, "'${target.title}' 삭제됨", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("취소", null)
            .show()
    }

    private fun loadTextFileFromUri(uri: Uri) {
        try {
            val displayName = queryDisplayName(uri)
            val sb = StringBuilder()
            contentResolver.openInputStream(uri)?.use { inputStream ->
                BufferedReader(InputStreamReader(inputStream, Charsets.UTF_8)).use { reader ->
                    var line: String?
                    var first = true
                    while (reader.readLine().also { line = it } != null) {
                        if (!first) sb.append('
')
                        sb.append(line)
                        first = false
                    }
                }
            }
            etScript.setText(sb.toString())
            if (etProjectTitle.text.toString().isBlank() && !displayName.isNullOrBlank()) {
                etProjectTitle.setText(displayName.substringBeforeLast("."))
            }
            saveDraftState()
            Toast.makeText(this, "텍스트 파일을 불러왔습니다.", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(this, "파일을 읽는 중 오류가 발생했습니다.", Toast.LENGTH_SHORT).show()
        }
    }

    private fun queryDisplayName(uri: Uri): String? {
        var name: String? = null
        contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (nameIndex >= 0 && cursor.moveToFirst()) {
                name = cursor.getString(nameIndex)
            }
        }
        return name
    }

    private fun simpleSeekListener(onChange: () -> Unit): SeekBar.OnSeekBarChangeListener {
        return object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                onChange()
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        }
    }

    private fun updatePreview() {
        val fontSize = sbFontSize.progress
        val letterSpacing = (sbLetterSpacing.progress - 5) / 100f
        val lineMultiplier = sbLineSpacing.progress / 10f
        val opacityPercent = sbOpacity.progress.coerceIn(1, 10) * 10
        val speed = sbSpeed.progress

        tvFontSizeLabel.text = "글자 크기: ${fontSize}sp"
        tvLetterSpacingLabel.text = String.format("자간: %.2f", letterSpacing)
        tvLineSpacingLabel.text = String.format("행간격: %.1f배", lineMultiplier)
        tvOpacityLabel.text = "배경 투명도: ${opacityPercent}%"
        tvSpeedLabel.text = "스크롤 속도: $speed"

        etScript.setTextColor(Color.parseColor(selectedColorHex))
        etScript.setTextSize(TypedValue.COMPLEX_UNIT_SP, fontSize.toFloat())
        etScript.letterSpacing = letterSpacing
        etScript.setLineSpacing(0f, lineMultiplier)
        val (tf, style) = FontHelper.applyFont(selectedFontIndex)
        etScript.setTypeface(tf, style)
    }

    private fun saveDraftState() {
        val prefs = getSharedPreferences("prompter_prefs", Context.MODE_PRIVATE)
        prefs.edit()
            .putString("current_project_id", currentProjectId ?: "")
            .putString("current_project_title", etProjectTitle.text.toString())
            .putString("script", etScript.text.toString())
            .putString("text_color", selectedColorHex)
            .putInt("font_index", selectedFontIndex)
            .putInt("font_size", sbFontSize.progress)
            .putInt("letter_step", sbLetterSpacing.progress)
            .putInt("line_step", sbLineSpacing.progress)
            .putInt("opacity_step", sbOpacity.progress.coerceIn(1, 10))
            .putInt("speed", sbSpeed.progress)
            .apply()
    }

    private fun startPrompterService() {
        val intent = Intent(this, OverlayPrompterService::class.java).apply {
            putExtra("title", etProjectTitle.text.toString().trim())
            putExtra("script", etScript.text.toString())
            putExtra("text_color", selectedColorHex)
            putExtra("font_index", selectedFontIndex)
            putExtra("font_size", sbFontSize.progress)
            putExtra("letter_step", sbLetterSpacing.progress)
            putExtra("line_step", sbLineSpacing.progress)
            putExtra("opacity_step", sbOpacity.progress.coerceIn(1, 10))
            putExtra("speed", sbSpeed.progress)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(intent)
        } else {
            startService(intent)
        }
        moveTaskToBack(true)
    }
}
