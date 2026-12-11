package com.auraos.tahir.system

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.util.Base64
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayOutputStream
import java.util.concurrent.ConcurrentHashMap

class AuraAccessibilityService : AccessibilityService() {

    companion object {
        @Volatile
        var instance: AuraAccessibilityService? = null
            private set

        @Volatile
        var currentPackageName: String = ""
            private set

        @Volatile
        var lastUiEventMs: Long = 0L
            private set

        fun isRunning(): Boolean = instance != null
    }

    private val lastNodeBounds = ConcurrentHashMap<Int, Rect>()
    private val lastNodeRefs = ConcurrentHashMap<Int, AccessibilityNodeInfo>()

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val pkg = event?.packageName?.toString()
        if (!pkg.isNullOrBlank()) {
            currentPackageName = pkg
        }
        val type = event?.eventType ?: 0
        if (type == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED ||
            type == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED
        ) {
            lastUiEventMs = System.currentTimeMillis()
        }
    }

    override fun onInterrupt() {
        // Service interrupted by system
    }

    override fun onDestroy() {
        if (instance === this) {
            instance = null
        }
        lastNodeBounds.clear()
        lastNodeRefs.clear()
        super.onDestroy()
    }

    /**
     * Waits dynamically until the UI fires a window/content update and briefly settles,
     * cutting wasted fixed delays in half compared to blind sleeps.
     */
    suspend fun waitForUiSettle(actionStartMs: Long, minWaitMs: Long = 220L, maxWaitMs: Long = 850L) {
        delay(minWaitMs)
        val deadline = actionStartMs + maxWaitMs
        while (System.currentTimeMillis() < deadline) {
            val lastEv = lastUiEventMs
            if (lastEv > actionStartMs && (System.currentTimeMillis() - lastEv) >= 140L) {
                return
            }
            delay(70L)
        }
    }

    /**
     * X-Ray Compact Multi-Window UI Tree Dump (v3.2):
     * - Scans active window + visible overlays/dialogs/popups.
     * - Merges child text into clickable containers so buttons & chat rows have full context in 1 node.
     * - Extracts hintText, focus, checked state, and ultra-compact keys (60% fewer LLM tokens = 2x faster).
     */
    fun dumpUiTreeJson(maxNodes: Int = 110): String {
        val roots = collectVisibleWindowRoots()
        if (roots.isEmpty()) {
            return JsonObject().apply { addProperty("error", "No active window available") }.toString()
        }

        lastNodeBounds.clear()
        lastNodeRefs.clear()

        val nodesArray = JsonArray()
        var nextId = 1
        var interactiveCount = 0

        fun collectChildLabel(node: AccessibilityNodeInfo, depth: Int = 0): String {
            if (depth > 3) return ""
            val parts = mutableListOf<String>()
            val t = node.text?.toString()?.trim().orEmpty()
            val d = node.contentDescription?.toString()?.trim().orEmpty()
            if (t.isNotEmpty()) parts.add(t)
            else if (d.isNotEmpty()) parts.add(d)
            for (i in 0 until node.childCount) {
                val c = node.getChild(i) ?: continue
                val sub = collectChildLabel(c, depth + 1)
                if (sub.isNotEmpty()) parts.add(sub)
                if (parts.size >= 4) break
            }
            return parts.distinct().joinToString(" | ").take(120)
        }

        fun traverse(node: AccessibilityNodeInfo?, depth: Int) {
            if (node == null || nextId > maxNodes || depth > 24) return
            val rect = Rect()
            node.getBoundsInScreen(rect)

            val visible = node.isVisibleToUser && rect.width() > 4 && rect.height() > 4
            if (!visible) return

            val rawText = node.text?.toString()?.trim().orEmpty()
            val desc = node.contentDescription?.toString()?.trim().orEmpty()
            val hint = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                node.hintText?.toString()?.trim().orEmpty()
            } else ""
            val viewId = node.viewIdResourceName?.substringAfterLast("/")?.trim().orEmpty()

            val isClickable = node.isClickable
            val isEditable = node.isEditable
            val isScrollable = node.isScrollable
            val isCheckable = node.isCheckable

            // Merge nested text into clickable containers when container itself has no direct text
            val mergedText = if (rawText.isEmpty() && isClickable && node.childCount in 1..6) {
                collectChildLabel(node)
            } else rawText

            val interesting = mergedText.isNotEmpty() ||
                desc.isNotEmpty() ||
                hint.isNotEmpty() ||
                isClickable ||
                isEditable ||
                isScrollable ||
                isCheckable

            if (interesting) {
                val id = nextId++
                lastNodeBounds[id] = Rect(rect)
                lastNodeRefs[id] = node
                if (isClickable || isEditable) interactiveCount++

                val flags = buildString {
                    if (isClickable) append("C")
                    if (isEditable) append("E")
                    if (isScrollable) append("S")
                    if (node.isFocused) append("F")
                    if (node.isChecked) append("K")
                }

                val obj = JsonObject().apply {
                    addProperty("i", id)
                    if (mergedText.isNotEmpty()) addProperty("t", mergedText.take(110))
                    if (desc.isNotEmpty() && desc != mergedText) addProperty("d", desc.take(90))
                    if (hint.isNotEmpty() && hint != mergedText) addProperty("h", hint.take(60))
                    if (viewId.isNotEmpty()) addProperty("r", viewId.take(40))
                    addProperty("x", rect.centerX())
                    addProperty("y", rect.centerY())
                    if (flags.isNotEmpty()) addProperty("f", flags)
                }
                nodesArray.add(obj)
            }

            for (i in 0 until node.childCount) {
                val child = node.getChild(i)
                if (child != null) {
                    traverse(child, depth + 1)
                }
            }
        }

        roots.forEach { r -> traverse(r, 0) }

        val dm = resources.displayMetrics
        val activePkg = roots.firstOrNull()?.packageName?.toString() ?: currentPackageName
        val result = JsonObject().apply {
            addProperty("pkg", activePkg)
            addProperty("w", dm.widthPixels)
            addProperty("h", dm.heightPixels)
            addProperty("n", nodesArray.size())
            addProperty("interactive", interactiveCount)
            add("nodes", nodesArray)
        }
        return result.toString()
    }

    private fun collectVisibleWindowRoots(): List<AccessibilityNodeInfo> {
        val list = mutableListOf<AccessibilityNodeInfo>()
        rootInActiveWindow?.let { list.add(it) }
        runCatching {
            val allWin = windows ?: return@runCatching
            for (win in allWin) {
                val r = win.root ?: continue
                val pkg = r.packageName?.toString().orEmpty()
                if (pkg == packageName) continue // skip AURA's own floating orb overlay
                if (list.none { it == r }) {
                    list.add(r)
                }
            }
        }
        return list
    }

    /**
     * Native Android 11+ Screenshot Vision capture (zero MediaProjection popup needed!).
     * Returns compact downscaled JPEG Base64 (~25-45KB) so Gemini sees exact screen pixels.
     */
    suspend fun captureScreenJpegBase64(maxWidth: Int = 540, quality: Int = 55): String? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        val deferred = CompletableDeferred<String?>()
        return try {
            takeScreenshot(
                Display.DEFAULT_DISPLAY,
                mainExecutor,
                object : TakeScreenshotCallback {
                    override fun onSuccess(screenshot: ScreenshotResult) {
                        val b64 = runCatching {
                            val hwBitmap = Bitmap.wrapHardwareBuffer(
                                screenshot.hardwareBuffer,
                                screenshot.colorSpace
                            )
                            screenshot.hardwareBuffer.close()
                            if (hwBitmap == null) return@runCatching null
                            val swBitmap = hwBitmap.copy(Bitmap.Config.ARGB_8888, false)
                            hwBitmap.recycle()
                            val scale = if (swBitmap.width > maxWidth) {
                                maxWidth.toFloat() / swBitmap.width.toFloat()
                            } else 1f
                            val finalBmp = if (scale < 1f) {
                                Bitmap.createScaledBitmap(
                                    swBitmap,
                                    (swBitmap.width * scale).toInt().coerceAtLeast(1),
                                    (swBitmap.height * scale).toInt().coerceAtLeast(1),
                                    true
                                ).also { swBitmap.recycle() }
                            } else swBitmap
                            val baos = ByteArrayOutputStream()
                            finalBmp.compress(Bitmap.CompressFormat.JPEG, quality, baos)
                            finalBmp.recycle()
                            Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
                        }.getOrNull()
                        deferred.complete(b64)
                    }

                    override fun onFailure(errorCode: Int) {
                        deferred.complete(null)
                    }
                }
            )
            withTimeoutOrNull(2500L) { deferred.await() }
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Instant tap by node ID: tries native ACTION_CLICK first (0ms latency), falls back to exact gesture tap.
     */
    suspend fun tapNodeById(nodeId: Int): Boolean {
        val node = lastNodeRefs[nodeId]
        if (node != null) {
            val clicked = runCatching {
                if (node.isClickable) {
                    node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                } else {
                    var p = node.parent
                    var ok = false
                    var hops = 0
                    while (p != null && hops < 3) {
                        if (p.isClickable) {
                            ok = p.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                            break
                        }
                        p = p.parent
                        hops++
                    }
                    ok
                }
            }.getOrDefault(false)
            if (clicked) return true
        }
        val rect = lastNodeBounds[nodeId] ?: return false
        FloatingOrbService.notifyAction("Tapping...", rect.centerX().toFloat(), rect.centerY().toFloat())
        return tapCoordinates(rect.centerX().toFloat(), rect.centerY().toFloat())
    }

    /**
     * Direct 1-step tap by visible text, contentDescription, or hintText.
     */
    suspend fun tapByText(query: String): Pair<Boolean, String> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return false to "Empty text query."
        val roots = collectVisibleWindowRoots()
        if (roots.isEmpty()) return false to "No active window."

        var bestNode: AccessibilityNodeInfo? = null
        var bestScore = 0
        var bestRect = Rect()

        fun scan(node: AccessibilityNodeInfo?, depth: Int) {
            if (node == null || depth > 24) return
            val rect = Rect()
            node.getBoundsInScreen(rect)
            if (!node.isVisibleToUser || rect.width() <= 4 || rect.height() <= 4) return

            val t = node.text?.toString()?.trim()?.lowercase().orEmpty()
            val d = node.contentDescription?.toString()?.trim()?.lowercase().orEmpty()
            val h = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                node.hintText?.toString()?.trim()?.lowercase().orEmpty()
            } else ""

            val score = when {
                t == q || d == q -> 100
                t.startsWith(q) || d.startsWith(q) -> 80
                t.contains(q) || d.contains(q) || h.contains(q) -> 60
                else -> 0
            } + (if (node.isClickable) 10 else 0)

            if (score > bestScore) {
                bestScore = score
                bestNode = node
                bestRect = Rect(rect)
            }
            for (i in 0 until node.childCount) {
                scan(node.getChild(i), depth + 1)
            }
        }

        roots.forEach { scan(it, 0) }

        val target = bestNode ?: return false to "No visible element matched '$query'"
        val nativeClicked = runCatching {
            if (target.isClickable) target.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            else {
                var p = target.parent
                var ok = false
                var hops = 0
                while (p != null && hops < 3) {
                    if (p.isClickable) {
                        ok = p.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                        break
                    }
                    p = p.parent
                    hops++
                }
                ok
            }
        }.getOrDefault(false)

        if (nativeClicked) return true to "Tapped '$query'"
        val gestureOk = tapCoordinates(bestRect.centerX().toFloat(), bestRect.centerY().toFloat())
        return gestureOk to if (gestureOk) "Tapped '$query' at (${bestRect.centerX()}, ${bestRect.centerY()})" else "Tap failed for '$query'"
    }

    suspend fun tapCoordinates(x: Float, y: Float, durationMs: Long = 55L): Boolean {
        val path = Path().apply { moveTo(x, y) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, durationMs)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return dispatchGestureSuspend(gesture)
    }

    suspend fun longPressCoordinates(x: Float, y: Float): Boolean {
        return tapCoordinates(x, y, durationMs = 700L)
    }

    suspend fun swipe(startX: Float, startY: Float, endX: Float, endY: Float, durationMs: Long = 260L): Boolean {
        val path = Path().apply {
            moveTo(startX, startY)
            lineTo(endX, endY)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, durationMs.coerceIn(80L, 1500L))
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return dispatchGestureSuspend(gesture)
    }

    suspend fun typeText(text: String, nodeId: Int? = null, pressEnter: Boolean = false): Boolean {
        if (nodeId != null) {
            tapNodeById(nodeId)
            delay(180)
        }
        val root = rootInActiveWindow ?: return false
        val target = findFocusedOrEditableNode(root) ?: return false

        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        var typed = target.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        if (!typed) {
            typed = try {
                val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("aura_input", text))
                target.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
                target.performAction(AccessibilityNodeInfo.ACTION_PASTE)
            } catch (_: Exception) {
                false
            }
        }

        if (typed && pressEnter) {
            delay(120)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val imeDone = runCatching {
                    target.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id)
                }.getOrDefault(false)
                if (!imeDone) {
                    // Fallback: try tapping a visible Send / Search button if present
                    val sendRes = tapByText("Send")
                    if (!sendRes.first) tapByText("Search")
                }
            }
        }
        return typed
    }

    fun performSystemGlobalAction(actionName: String): Boolean {
        val action = when (actionName.uppercase().trim()) {
            "BACK" -> GLOBAL_ACTION_BACK
            "HOME" -> GLOBAL_ACTION_HOME
            "RECENTS" -> GLOBAL_ACTION_RECENTS
            "NOTIFICATIONS" -> GLOBAL_ACTION_NOTIFICATIONS
            "QUICK_SETTINGS" -> GLOBAL_ACTION_QUICK_SETTINGS
            "POWER_DIALOG" -> GLOBAL_ACTION_POWER_DIALOG
            "LOCK_SCREEN" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) GLOBAL_ACTION_LOCK_SCREEN else return false
            "TAKE_SCREENSHOT" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) GLOBAL_ACTION_TAKE_SCREENSHOT else return false
            else -> return false
        }
        return performGlobalAction(action)
    }

    private fun findFocusedOrEditableNode(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)?.let {
            if (it.isEditable) return it
        }
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        while (queue.isNotEmpty()) {
            val curr = queue.removeFirst()
            if (curr.isEditable && curr.isVisibleToUser) return curr
            for (i in 0 until curr.childCount) {
                curr.getChild(i)?.let { queue.add(it) }
            }
        }
        return null
    }

    private suspend fun dispatchGestureSuspend(gesture: GestureDescription): Boolean {
        val deferred = CompletableDeferred<Boolean>()
        val dispatched = dispatchGesture(gesture, object : GestureResultCallback() {
            override fun onCompleted(gestureDescription: GestureDescription?) {
                deferred.complete(true)
            }

            override fun onCancelled(gestureDescription: GestureDescription?) {
                deferred.complete(false)
            }
        }, null)
        if (!dispatched) return false
        return withTimeoutOrNull(2500L) { deferred.await() } ?: false
    }

    /**
     * Live Screen-Vision Co-Pilot (v5.0):
     * Extracts clean readable text from the active screen for instant Gemini Live explanation.
     */
    fun readVisibleScreenSummary(maxLines: Int = 45): String {
        val roots = collectVisibleWindowRoots()
        if (roots.isEmpty()) return "No visible screen content detected."
        val lines = LinkedHashSet<String>()
        fun walk(node: AccessibilityNodeInfo?, depth: Int) {
            if (node == null || lines.size >= maxLines || depth > 22) return
            if (node.isVisibleToUser) {
                val t = node.text?.toString()?.trim().orEmpty()
                val d = node.contentDescription?.toString()?.trim().orEmpty()
                if (t.isNotBlank() && t.length <= 180) lines.add(t)
                else if (d.isNotBlank() && d.length <= 140) lines.add(d)
            }
            for (i in 0 until node.childCount) {
                if (lines.size >= maxLines) break
                walk(node.getChild(i), depth + 1)
            }
        }
        roots.forEach { walk(it, 0) }
        val appPkg = currentPackageName.ifBlank { "unknown" }
        return if (lines.isEmpty()) {
            "Active app: $appPkg (no readable text nodes found)."
        } else {
            "Active app: $appPkg\nVisible screen text:\n" + lines.joinToString("\n")
        }
    }
}
