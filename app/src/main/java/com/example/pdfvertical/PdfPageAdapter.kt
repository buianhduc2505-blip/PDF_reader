package com.example.pdfvertical

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfRenderer
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

class PdfPageAdapter(
    private val renderer: PdfRenderer,
    private val renderLock: Any
) : RecyclerView.Adapter<PdfPageAdapter.PageViewHolder>() {

    var highlightPageIndex: Int = -1
    var highlightBounds: List<RectF> = emptyList()

    class PageViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val ivPage: ImageView = view.findViewById(R.id.ivPage)
        val tvPageNumber: TextView = view.findViewById(R.id.tvPageNumber)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): PageViewHolder {
        val v = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_pdf_page, parent, false)
        return PageViewHolder(v)
    }

    override fun onBindViewHolder(holder: PageViewHolder, position: Int) {
        holder.tvPageNumber.text = "Trang ${position + 1} / ${renderer.pageCount}"
        holder.ivPage.post {
            val viewWidth = if (holder.ivPage.width > 0) holder.ivPage.width else 1080
            val renderWidth = (viewWidth * 1.8f).toInt()
            val bitmap = renderPageBitmap(position, renderWidth)
            holder.ivPage.setImageBitmap(bitmap)
        }
    }

    private fun renderPageBitmap(pageIndex: Int, targetWidth: Int): Bitmap {
        synchronized(renderLock) {
            renderer.openPage(pageIndex).use { page ->
                val scale = targetWidth.toFloat() / page.width.coerceAtLeast(1)
                val targetHeight = (page.height * scale).toInt().coerceAtLeast(1)
                val bitmap = Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.ARGB_8888)
                bitmap.eraseColor(Color.WHITE)
                page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)

                if (pageIndex == highlightPageIndex && highlightBounds.isNotEmpty()) {
                    val canvas = Canvas(bitmap)
                    val paint = Paint().apply {
                        color = Color.argb(95, 255, 235, 59)
                        style = Paint.Style.FILL
                    }
                    for (rect in highlightBounds) {
                        canvas.drawRect(
                            rect.left * scale,
                            rect.top * scale,
                            rect.right * scale,
                            rect.bottom * scale,
                            paint
                        )
                    }
                }
                return bitmap
            }
        }
    }

    override fun getItemCount(): Int = renderer.pageCount
}
