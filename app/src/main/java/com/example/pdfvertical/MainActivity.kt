package com.example.pdfvertical

import android.content.Intent
import android.graphics.RectF
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import java.util.concurrent.Executors

data class SearchHit(
    val pageIndex: Int,
    val bounds: List<RectF>
)

class MainActivity : AppCompatActivity() {

    private lateinit var rvPdfPages: ZoomableRecyclerView
    private lateinit var etSearchQuery: EditText
    private lateinit var tvStatus: TextView

    private var fileDescriptor: ParcelFileDescriptor? = null
    private var pdfRenderer: PdfRenderer? = null
    private var pageAdapter: PdfPageAdapter? = null
    private val renderLock = Any()
    private val searchExecutor = Executors.newSingleThreadExecutor()

    private var searchHits: List<SearchHit> = emptyList()
    private var currentHitIndex: Int = -1

    private val openPdfLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
            if (uri != null) {
                openPdfUri(uri)
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        rvPdfPages = findViewById(R.id.rvPdfPages)
        etSearchQuery = findViewById(R.id.etSearchQuery)
        tvStatus = findViewById(R.id.tvStatus)
        val btnOpenPdf = findViewById<Button>(R.id.btnOpenPdf)
        val btnSearch = findViewById<Button>(R.id.btnSearch)
        val btnNextMatch = findViewById<Button>(R.id.btnNextMatch)

        rvPdfPages.layoutManager = LinearLayoutManager(this, RecyclerView.VERTICAL, false)

        btnOpenPdf.setOnClickListener {
            openPdfLauncher.launch(arrayOf("application/pdf"))
        }

        btnSearch.setOnClickListener {
            performSearch()
        }

        btnNextMatch.setOnClickListener {
            jumpToNextHit()
        }

        etSearchQuery.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                performSearch()
                true
            } else {
                false
            }
        }

        if (intent?.action == Intent.ACTION_VIEW && intent.data != null) {
            openPdfUri(intent.data!!)
        }
    }

    private fun openPdfUri(uri: Uri) {
        closeCurrentPdf()
        try {
            val pfd = contentResolver.openFileDescriptor(uri, "r") ?: return
            val renderer = PdfRenderer(pfd)
            fileDescriptor = pfd
            pdfRenderer = renderer
            searchHits = emptyList()
            currentHitIndex = -1

            val adapter = PdfPageAdapter(renderer, renderLock)
            pageAdapter = adapter
            rvPdfPages.adapter = adapter
            tvStatus.text = "Đã mở tài liệu (${renderer.pageCount} trang)"
        } catch (e: Exception) {
            Toast.makeText(this, "Không mở được PDF: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun performSearch() {
        val renderer = pdfRenderer
        if (renderer == null) {
            Toast.makeText(this, "Hãy mở file PDF trước", Toast.LENGTH_SHORT).show()
            return
        }
        val query = etSearchQuery.text.toString().trim()
        if (query.isEmpty()) {
            Toast.makeText(this, "Nhập từ khóa cần tìm", Toast.LENGTH_SHORT).show()
            return
        }

        tvStatus.text = "Đang tìm '$query'..."
        searchExecutor.execute {
            val hits = mutableListOf<SearchHit>()
            synchronized(renderLock) {
                for (i in 0 until renderer.pageCount) {
                    renderer.openPage(i).use { page ->
                        val matches = page.searchText(query)
                        if (matches.isNotEmpty()) {
                            val rects = matches.flatMap { it.bounds }
                            hits.add(SearchHit(i, rects))
                        }
                    }
                }
            }

            runOnUiThread {
                searchHits = hits
                if (hits.isEmpty()) {
                    currentHitIndex = -1
                    pageAdapter?.highlightPageIndex = -1
                    pageAdapter?.highlightBounds = emptyList()
                    pageAdapter?.notifyDataSetChanged()
                    tvStatus.text = "Không tìm thấy '$query'"
                } else {
                    currentHitIndex = 0
                    showHit(0, query)
                }
            }
        }
    }

    private fun jumpToNextHit() {
        if (searchHits.isEmpty()) return
        val query = etSearchQuery.text.toString().trim()
        currentHitIndex = (currentHitIndex + 1) % searchHits.size
        showHit(currentHitIndex, query)
    }

    private fun showHit(index: Int, query: String) {
        val hit = searchHits[index]
        val prevPage = pageAdapter?.highlightPageIndex ?: -1
        pageAdapter?.highlightPageIndex = hit.pageIndex
        pageAdapter?.highlightBounds = hit.bounds
        if (prevPage >= 0) pageAdapter?.notifyItemChanged(prevPage)
        pageAdapter?.notifyItemChanged(hit.pageIndex)

        rvPdfPages.scrollToPosition(hit.pageIndex)
        tvStatus.text = "Kết quả ${index + 1}/${searchHits.size} cho '$query' (Trang ${hit.pageIndex + 1})"
    }

    private fun closeCurrentPdf() {
        synchronized(renderLock) {
            try {
                pdfRenderer?.close()
            } catch (_: Exception) {
            }
            try {
                fileDescriptor?.close()
            } catch (_: Exception) {
            }
            pdfRenderer = null
            fileDescriptor = null
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        closeCurrentPdf()
        searchExecutor.shutdownNow()
    }
}
