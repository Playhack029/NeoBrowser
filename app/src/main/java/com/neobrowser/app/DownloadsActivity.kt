package com.neobrowser.app

import android.app.DownloadManager
import android.content.Intent
import android.os.Bundle
import android.os.Environment
import android.os.StatFs
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.webkit.MimeTypeMap
import android.widget.*
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.chip.ChipGroup
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

data class DownloadFileItem(
    val file: File,
    val category: String,
    val dateLabel: String
)

class DownloadsActivity : AppCompatActivity() {

    private lateinit var recycler: RecyclerView
    private lateinit var tvStorageInfo: TextView
    private lateinit var tvEmptyState: TextView
    private lateinit var etSearch: EditText
    private lateinit var tvHeaderTitle: TextView
    private lateinit var chipGroup: ChipGroup

    private val allFiles = mutableListOf<DownloadFileItem>()
    private val filteredFiles = mutableListOf<DownloadFileItem>()
    private var selectedCategory = "ALL"
    private var searchQuery = ""

    private lateinit var adapter: DownloadAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_downloads)

        recycler = findViewById(R.id.recyclerDownloads)
        tvStorageInfo = findViewById(R.id.tvStorageInfo)
        tvEmptyState = findViewById(R.id.tvEmptyState)
        etSearch = findViewById(R.id.etSearchDownload)
        tvHeaderTitle = findViewById(R.id.tvHeaderTitle)
        chipGroup = findViewById(R.id.chipGroupCategory)

        val btnSearchToggle: ImageButton = findViewById(R.id.btnSearchToggle)
        val btnClose: ImageButton = findViewById(R.id.btnCloseDownloads)

        btnClose.setOnClickListener { finish() }

        btnSearchToggle.setOnClickListener {
            if (etSearch.visibility == View.GONE) {
                tvHeaderTitle.visibility = View.GONE
                etSearch.visibility = View.VISIBLE
                etSearch.requestFocus()
            } else {
                etSearch.setText("")
                etSearch.visibility = View.GONE
                tvHeaderTitle.visibility = View.VISIBLE
            }
        }

        etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                searchQuery = s?.toString()?.trim()?.lowercase() ?: ""
                applyFilters()
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        chipGroup.setOnCheckedStateChangeListener { _, checkedIds ->
            selectedCategory = when (checkedIds.firstOrNull()) {
                R.id.chipVideo -> "VIDEO"
                R.id.chipAudio -> "AUDIO"
                R.id.chipImage -> "IMAGE"
                R.id.chipOther -> "OTHER"
                else -> "ALL"
            }
            applyFilters()
        }

        adapter = DownloadAdapter(
            items = filteredFiles,
            onItemClick = { openFile(it.file) },
            onMoreClick = { view, item -> showItemMenu(view, item) }
        )

        recycler.layoutManager = LinearLayoutManager(this)
        recycler.adapter = adapter

        updateStorageInfo()
        loadDownloads()
    }

    private fun updateStorageInfo() {
        try {
            val path = Environment.getExternalStorageDirectory()
            val stat = StatFs(path.path)
            val totalBytes = stat.totalBytes
            val availBytes = stat.availableBytes
            val usedBytes = totalBytes - availBytes
            tvStorageInfo.text = "${formatSize(usedBytes)} terpakai dari ${formatSize(totalBytes)}"
        } catch (e: Exception) {
            tvStorageInfo.text = "Folder Download"
        }
    }

    private fun loadDownloads() {
        allFiles.clear()
        val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        val files = dir?.listFiles()?.filter { it.isFile }?.sortedByDescending { it.lastModified() } ?: emptyList()

        for (f in files) {
            allFiles.add(
                DownloadFileItem(
                    file = f,
                    category = detectCategory(f.name),
                    dateLabel = formatDateHeader(f.lastModified())
                )
            )
        }
        applyFilters()
    }

    private fun applyFilters() {
        filteredFiles.clear()
        for (item in allFiles) {
            val matchCat = selectedCategory == "ALL" || item.category == selectedCategory
            val matchQuery = searchQuery.isEmpty() || item.file.name.lowercase().contains(searchQuery)
            if (matchCat && matchQuery) {
                filteredFiles.add(item)
            }
        }
        adapter.notifyDataSetChanged()
        tvEmptyState.visibility = if (filteredFiles.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun detectCategory(name: String): String {
        val ext = name.substringAfterLast('.', "").lowercase()
        return when (ext) {
            "mp4", "mkv", "webm", "avi", "mov", "3gp" -> "VIDEO"
            "mp3", "wav", "m4a", "ogg", "flac", "aac" -> "AUDIO"
            "jpg", "jpeg", "png", "gif", "webp", "bmp" -> "IMAGE"
            else -> "OTHER"
        }
    }

    private fun formatDateHeader(millis: Long): String {
        val now = Calendar.getInstance()
        val target = Calendar.getInstance().apply { timeInMillis = millis }
        val fmt = SimpleDateFormat("dd MMM yyyy", Locale("id", "ID"))

        return when {
            now.get(Calendar.YEAR) == target.get(Calendar.YEAR) &&
                    now.get(Calendar.DAY_OF_YEAR) == target.get(Calendar.DAY_OF_YEAR) ->
                "Hari ini - ${fmt.format(Date(millis))}"
            now.get(Calendar.YEAR) == target.get(Calendar.YEAR) &&
                    now.get(Calendar.DAY_OF_YEAR) - target.get(Calendar.DAY_OF_YEAR) == 1 ->
                "Kemarin - ${fmt.format(Date(millis))}"
            else -> fmt.format(Date(millis))
        }
    }

    private fun formatSize(bytes: Long): String {
        val kb = 1024.0
        val mb = kb * 1024
        val gb = mb * 1024
        return when {
            bytes >= gb -> String.format(Locale.US, "%.2f GB", bytes / gb)
            bytes >= mb -> String.format(Locale.US, "%.2f MB", bytes / mb)
            bytes >= kb -> String.format(Locale.US, "%.2f KB", bytes / kb)
            else -> "$bytes B"
        }
    }

    private fun getMimeType(file: File): String {
        val ext = file.extension.lowercase()
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "*/*"
    }

    private fun openFile(file: File) {
        try {
            val uri = FileProvider.getUriForFile(this, "${packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, getMimeType(file))
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(intent, "Buka dengan..."))
        } catch (e: Exception) {
            Toast.makeText(this, "Tidak bisa membuka file: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun shareFile(file: File) {
        try {
            val uri = FileProvider.getUriForFile(this, "${packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = getMimeType(file)
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(intent, "Bagikan file..."))
        } catch (e: Exception) {
            Toast.makeText(this, "Gagal membagikan: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun showItemMenu(anchor: View, item: DownloadFileItem) {
        val popup = PopupMenu(this, anchor)
        popup.menu.add(0, 1, 0, "Buka")
        popup.menu.add(0, 2, 1, "Bagikan")
        popup.menu.add(0, 3, 2, "Buka di Download Sistem")
        popup.menu.add(0, 4, 3, "Hapus File")
        popup.setOnMenuItemClickListener { m ->
            when (m.itemId) {
                1 -> openFile(item.file)
                2 -> shareFile(item.file)
                3 -> startActivity(Intent(DownloadManager.ACTION_VIEW_DOWNLOADS))
                4 -> {
                    AlertDialog.Builder(this@DownloadsActivity)
                        .setTitle("Hapus File?")
                        .setMessage("Hapus file " + item.file.name + " dari penyimpanan?")
                        .setPositiveButton("Hapus") { _, _ ->
                            if (item.file.delete()) {
                                Toast.makeText(this, "File dihapus", Toast.LENGTH_SHORT).show()
                                loadDownloads()
                            } else {
                                Toast.makeText(this, "Gagal menghapus file", Toast.LENGTH_SHORT).show()
                            }
                        }
                        .setNegativeButton("Batal", null)
                        .show()
                }
            }
            true
        }
        popup.show()
    }

    inner class DownloadAdapter(
        private val items: List<DownloadFileItem>,
        private val onItemClick: (DownloadFileItem) -> Unit,
        private val onMoreClick: (View, DownloadFileItem) -> Unit
    ) : RecyclerView.Adapter<DownloadAdapter.VH>() {

        inner class VH(v: View) : RecyclerView.ViewHolder(v) {
            val tvDateHeader: TextView = v.findViewById(R.id.tvDateHeader)
            val itemContainer: View = v.findViewById(R.id.itemContainer)
            val ivFileIcon: ImageView = v.findViewById(R.id.ivFileIcon)
            val tvFileName: TextView = v.findViewById(R.id.tvFileName)
            val tvFileMeta: TextView = v.findViewById(R.id.tvFileMeta)
            val btnItemMore: ImageButton = v.findViewById(R.id.btnItemMore)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val v = LayoutInflater.from(parent.context).inflate(R.layout.item_download, parent, false)
            return VH(v)
        }

        override fun getItemCount(): Int = items.size

        override fun onBindViewHolder(holder: VH, position: Int) {
            val item = items[position]
            val showHeader = position == 0 || items[position - 1].dateLabel != item.dateLabel
            holder.tvDateHeader.visibility = if (showHeader) View.VISIBLE else View.GONE
            holder.tvDateHeader.text = item.dateLabel

            holder.tvFileName.text = item.file.name
            holder.tvFileMeta.text = formatSize(item.file.length())

            val iconRes = when (item.category) {
                "VIDEO" -> android.R.drawable.ic_media_play
                "AUDIO" -> android.R.drawable.ic_lock_silent_mode_off
                "IMAGE" -> android.R.drawable.ic_menu_gallery
                else -> android.R.drawable.ic_menu_save
            }
            holder.ivFileIcon.setImageResource(iconRes)

            holder.itemContainer.setOnClickListener { onItemClick(item) }
            holder.btnItemMore.setOnClickListener { onMoreClick(it, item) }
        }
    }
}
