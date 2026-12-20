package app.reelsaver

import android.app.Activity
import android.content.ContentValues
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import java.io.File
import kotlin.concurrent.thread

class MainActivity : Activity() {

    private lateinit var input: EditText
    private lateinit var downloadBtn: Button
    private lateinit var updateBtn: Button
    private lateinit var bar: ProgressBar
    private lateinit var log: TextView
    private lateinit var scroll: ScrollView

    @Volatile
    private var ready = false
    @Volatile
    private var busy = false

    private val ink = Color.rgb(25, 39, 58)
    private val muted = Color.rgb(104, 119, 137)
    private val teal = Color.rgb(0, 121, 107)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pad = dp(20)

        val title = TextView(this).apply {
            text = "Reel Saver"
            textSize = 30f
            setTextColor(ink)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        }
        val subtitle = label("Save videos you have permission to access.")
        subtitle.setPadding(0, dp(4), 0, dp(20))

        val inputLabel = label("VIDEO LINK")
        inputLabel.setPadding(dp(2), 0, 0, dp(8))
        input = EditText(this).apply {
            hint = "Paste a Facebook video or reel link"
            minLines = 3
            gravity = Gravity.TOP
            textSize = 16f
            setTextColor(ink)
            setHintTextColor(Color.rgb(145, 157, 171))
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            setPadding(dp(16), dp(14), dp(16), dp(14))
            background = rounded(Color.WHITE, dp(14), Color.rgb(222, 230, 237), dp(1))
        }

        downloadBtn = Button(this).apply {
            text = "Download video"
            isAllCaps = false
            textSize = 16f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextColor(Color.WHITE)
            background = rounded(teal, dp(14))
            minimumHeight = dp(54)
            stateListAnimator = null
        }

        bar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progressTintList = android.content.res.ColorStateList.valueOf(teal)
            progressBackgroundTintList =
                android.content.res.ColorStateList.valueOf(Color.rgb(222, 230, 237))
        }

        val statusTitle = TextView(this).apply {
            text = "Activity"
            textSize = 16f
            setTextColor(ink)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        }
        log = TextView(this).apply {
            textSize = 14f
            setTextColor(muted)
            setLineSpacing(dp(2).toFloat(), 1f)
            text = "Starting download engine…"
        }
        scroll = ScrollView(this).apply {
            isFillViewport = true
            addView(log)
        }
        val statusCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
            background = rounded(Color.WHITE, dp(14), Color.rgb(230, 235, 241), dp(1))
            addView(statusTitle)
            addView(
                scroll,
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    0,
                    1f
                ).apply { topMargin = dp(8) }
            )
        }

        updateBtn = Button(this).apply {
            text = "Update download engine"
            isAllCaps = false
            textSize = 15f
            setTextColor(teal)
            background = rounded(Color.WHITE, dp(14), Color.rgb(190, 216, 211), dp(1))
            minimumHeight = dp(50)
            stateListAnimator = null
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
            setBackgroundColor(Color.rgb(246, 248, 251))
            addView(title)
            addView(subtitle)
            addView(inputLabel)
            addView(
                input,
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(112))
            )
            addView(
                downloadBtn,
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(56))
                    .apply { topMargin = dp(14) }
            )
            addView(
                bar,
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(4))
                    .apply { topMargin = dp(12) }
            )
            addView(
                statusCard,
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
                    .apply { topMargin = dp(12); bottomMargin = dp(14) }
            )
            addView(
                updateBtn,
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(52))
            )
        }
        setContentView(root)
        window.statusBarColor = Color.rgb(246, 248, 251)
        window.navigationBarColor = Color.rgb(246, 248, 251)
        window.decorView.systemUiVisibility =
            View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR

        downloadBtn.setOnClickListener { startDownloads() }
        updateBtn.setOnClickListener { updateEngine() }
        takeShared(intent)

        thread {
            try {
                YoutubeDL.init(application)
                FFmpeg.init(application)
                ready = true
                say("Download engine is ready.")
            } catch (e: Exception) {
                say("Engine could not start: ${friendlyError(e)}")
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        takeShared(intent)
    }

    private fun takeShared(intent: Intent?) {
        if (intent == null || intent.action != Intent.ACTION_SEND) return
        val text = intent.getStringExtra(Intent.EXTRA_TEXT) ?: return
        input.append(text.trim() + "\n")
    }

    private fun startDownloads() {
        if (!ready) {
            say("The engine is still starting. Please try again shortly.")
            return
        }
        if (busy) return
        val urls = Regex("https?://\\S+")
            .findAll(input.text)
            .map { it.value.trimEnd(',', ')', '.') }
            .distinct()
            .toList()
        if (urls.isEmpty()) {
            say("Paste a video link first.")
            return
        }

        setBusy(true)
        thread {
            try {
                urls.forEachIndexed { index, url ->
                    say("[${index + 1}/${urls.size}] Downloading $url")
                    runOnUiThread { bar.progress = 0 }
                    val dir = File(cacheDir, "dl_${System.nanoTime()}").apply { mkdirs() }
                    try {
                        val request = YoutubeDLRequest(url).apply {
                            addOption("-f", "bv*[height<=1080]+ba/b[height<=1080]/b")
                            addOption("--merge-output-format", "mp4")
                            addOption("--no-playlist")
                            addOption("--retries", "3")
                            addOption("--extractor-retries", "3")
                            addOption("--socket-timeout", "20")
                            addOption("-o", "${dir.absolutePath}/%(id)s.%(ext)s")
                        }
                        YoutubeDL.execute(request) { progress, _, _ ->
                            runOnUiThread { bar.progress = progress.toInt().coerceIn(0, 100) }
                        }
                        val file = dir.listFiles()
                            ?.filter { it.isFile && it.extension.equals("mp4", ignoreCase = true) }
                            ?.maxByOrNull { it.length() }
                        if (file == null) {
                            say("No MP4 was produced. The video may be unavailable or require sign-in.")
                        } else {
                            saveToGallery(file)
                            say("Saved to Movies/ReelSaver/${file.name}")
                        }
                    } catch (e: Exception) {
                        say(friendlyError(e))
                    } finally {
                        dir.deleteRecursively()
                    }
                }
            } catch (e: Exception) {
                say("Download failed: ${friendlyError(e)}")
            } finally {
                runOnUiThread { bar.progress = 0 }
                setBusy(false)
            }
        }
    }

    private fun saveToGallery(file: File) {
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, file.name)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/ReelSaver")
            put(MediaStore.Video.Media.IS_PENDING, 1)
        }
        val uri = contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
            ?: throw IllegalStateException("Could not create a file in Movies/ReelSaver.")
        try {
            val output = contentResolver.openOutputStream(uri)
                ?: throw IllegalStateException("Could not open the saved video.")
            output.use { stream -> file.inputStream().use { it.copyTo(stream) } }
            values.clear()
            values.put(MediaStore.Video.Media.IS_PENDING, 0)
            contentResolver.update(uri, values, null, null)
        } catch (e: Exception) {
            contentResolver.delete(uri, null, null)
            throw e
        }
    }

    private fun updateEngine() {
        if (!ready) {
            say("The engine is still starting.")
            return
        }
        if (busy) return
        setBusy(true)
        say("Checking for a yt-dlp update…")
        thread {
            try {
                when (YoutubeDL.updateYoutubeDL(application).toString()) {
                    "DONE" -> say("yt-dlp update completed.")
                    "ALREADY_UP_TO_DATE" -> say("yt-dlp is already up to date.")
                    else -> say("yt-dlp update did not complete. Please check your connection and retry.")
                }
            } catch (e: Exception) {
                say("Engine update failed: ${friendlyError(e)}")
            } finally {
                setBusy(false)
            }
        }
    }

    private fun friendlyError(error: Throwable): String {
        val details = generateSequence(error) { it.cause }
            .mapNotNull { it.message }
            .joinToString(" ")
        return when {
            details.contains("UnknownHostException", ignoreCase = true) ||
                details.contains("No address associated with hostname", ignoreCase = true) ->
                "Network/DNS error: can't reach the video or update server. Check your internet connection or DNS, then retry."
            details.contains("No video formats found", ignoreCase = true) ->
                "Facebook returned no downloadable video formats. The link may require sign-in, be restricted, or need a newer extractor. Update the engine and retry."
            details.contains("private", ignoreCase = true) ||
                details.contains("login", ignoreCase = true) ||
                details.contains("sign in", ignoreCase = true) ->
                "This video may require sign-in or may not be available to your account."
            else -> error.message?.lines()?.lastOrNull { it.isNotBlank() }
                ?: error.javaClass.simpleName
        }
    }

    private fun setBusy(value: Boolean) {
        busy = value
        runOnUiThread {
            downloadBtn.isEnabled = !value
            updateBtn.isEnabled = !value
            downloadBtn.alpha = if (value) 0.6f else 1f
            updateBtn.alpha = if (value) 0.6f else 1f
        }
    }

    private fun say(message: String) = runOnUiThread {
        log.append("\n$message")
        scroll.post { scroll.fullScroll(View.FOCUS_DOWN) }
    }

    private fun label(text: String) = TextView(this).apply {
        this.text = text
        textSize = 12f
        setTextColor(muted)
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }

    private fun rounded(
        fill: Int,
        radius: Int,
        stroke: Int? = null,
        strokeWidth: Int = 0
    ) = GradientDrawable().apply {
        setColor(fill)
        cornerRadius = radius.toFloat()
        if (stroke != null) setStroke(strokeWidth, stroke)
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
