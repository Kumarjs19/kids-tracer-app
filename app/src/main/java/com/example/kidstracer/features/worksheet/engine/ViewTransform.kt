package com.example.kidstracer.features.worksheet.engine

/**
 * Zoom and pan maths for the tracing canvases, kept free of Android so it can be tested.
 *
 * Content is drawn at `screen = origin + point * scale`, where `scale = fit * zoom`. [fit] is the scale at which the
 * whole content fits the view (zoom 1). Pan is stored so the content never leaves the view: when it is smaller than
 * the view it is centred, otherwise its edges stop at the view's edges.
 */
data class ViewState(val zoom: Float = 1f, val panX: Float = 0f, val panY: Float = 0f) {
    companion object { val FIT = ViewState() }
}

object ViewTransform {
    const val MIN_ZOOM = 1f

    fun clampPan(pan: Float, view: Float, content: Float): Float =
        if (content <= view) (view - content) / 2f else pan.coerceIn(view - content, 0f)

    /** Where the content's top-left corner is on screen. */
    fun originX(v: ViewState, viewW: Float, contentW: Float, fit: Float) = clampPan(v.panX, viewW, contentW * fit * v.zoom)
    fun originY(v: ViewState, viewH: Float, contentH: Float, fit: Float) = clampPan(v.panY, viewH, contentH * fit * v.zoom)

    /** A screen point expressed in content units, so a stroke lands where the finger is at any zoom. */
    fun toContent(v: ViewState, viewW: Float, viewH: Float, contentW: Float, contentH: Float, fit: Float, x: Float, y: Float): Pair<Float, Float> {
        val s = fit * v.zoom
        return (x - originX(v, viewW, contentW, fit)) / s to (y - originY(v, viewH, contentH, fit)) / s
    }

    /**
     * One two-finger update: the content point under the fingers stays under them while zooming, then the fingers'
     * own movement pans. Zoom is limited to [minZoom]..[maxZoom] and the result is clamped so the content stays visible.
     */
    fun pinch(
        v: ViewState, viewW: Float, viewH: Float, contentW: Float, contentH: Float, fit: Float,
        centroidX: Float, centroidY: Float, panDx: Float, panDy: Float, zoomChange: Float,
        minZoom: Float = MIN_ZOOM, maxZoom: Float = 3f,
    ): ViewState {
        val oldS = fit * v.zoom
        val ox = originX(v, viewW, contentW, fit); val oy = originY(v, viewH, contentH, fit)
        val nz = (v.zoom * zoomChange).coerceIn(minZoom, maxZoom)
        val ns = fit * nz
        val cx = (centroidX - ox) / oldS; val cy = (centroidY - oy) / oldS
        return ViewState(
            nz,
            clampPan(centroidX - cx * ns + panDx, viewW, contentW * ns),
            clampPan(centroidY - cy * ns + panDy, viewH, contentH * ns),
        )
    }
}
