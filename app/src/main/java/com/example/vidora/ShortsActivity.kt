package com.example.vidora

import android.os.Bundle
import android.text.Html
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.widget.*
import androidx.activity.ComponentActivity
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.PlayerConstants
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.YouTubePlayer
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.listeners.AbstractYouTubePlayerListener
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.options.IFramePlayerOptions
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.views.YouTubePlayerView
import org.json.JSONObject
import java.net.URL
import kotlin.concurrent.thread
import kotlin.math.abs

class ShortsActivity : ComponentActivity() {
    private val shorts = mutableListOf<Video>()
    private var index = 0
    private var player: YouTubePlayer? = null
    private var nextPage = ""
    private var loading = false
    private lateinit var title: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            fitsSystemWindows = true
        }
        val view = YouTubePlayerView(this).apply {
            enableAutomaticInitialization = false
            matchParent()
        }
        title = TextView(this).apply {
            text = "Shorts load ho rahe hain…"
            gravity = Gravity.CENTER
            maxLines = 2
            setPadding(24, 16, 24, 16)
        }
        // Swipe area player ke neeche hai: player ke upar kuch nahi rakhna hota
        val swipe = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent) = true
            override fun onFling(e1: MotionEvent?, e2: MotionEvent, vx: Float, vy: Float): Boolean {
                if (abs(vy) > abs(vx)) show(index + if (vy < 0) 1 else -1)
                return true
            }
        })
        title.setOnTouchListener { _, e -> swipe.onTouchEvent(e) }
        val buttons = LinearLayout(this)
        listOf("▲ Pichla" to -1, "▼ Agla" to 1).forEach { (label, step) ->
            buttons.addView(Button(this).apply {
                text = label
                setOnClickListener { show(index + step) }
            }, LinearLayout.LayoutParams(0, -2, 1f))
        }
        page.addView(view, LinearLayout.LayoutParams(-1, 0, 1f))
        page.addView(title, LinearLayout.LayoutParams(-1, (110 * resources.displayMetrics.density).toInt()))
        page.addView(buttons)
        setContentView(page)

        lifecycle.addObserver(view)
        view.initialize(object : AbstractYouTubePlayerListener() {
            override fun onReady(youTubePlayer: YouTubePlayer) {
                player = youTubePlayer
                show(index)
            }
            override fun onStateChange(youTubePlayer: YouTubePlayer, state: PlayerConstants.PlayerState) {
                if (state == PlayerConstants.PlayerState.ENDED) show(index + 1)
            }
        }, IFramePlayerOptions.Builder(this).controls(1).build())
        load()
    }

    private fun show(i: Int) {
        val v = shorts.getOrNull(i) ?: return
        index = i
        title.text = "${v.title}\n${v.channel}"
        player?.loadVideo(v.id, 0f)
        if (i >= shorts.size - 3 && nextPage.isNotEmpty()) load()
    }

    private fun load() {
        if (loading) return
        loading = true
        var url = "https://www.googleapis.com/youtube/v3/search?part=snippet&type=video" +
            "&q=%23shorts&videoDuration=short&videoEmbeddable=true&regionCode=IN" +
            "&maxResults=25&key=${BuildConfig.YT_API_KEY}"
        if (nextPage.isNotEmpty()) url += "&pageToken=$nextPage"
        thread {
            val result = runCatching {
                val json = JSONObject(URL(url).readText())
                val items = json.getJSONArray("items")
                val found = (0 until items.length()).map {
                    val item = items.getJSONObject(it)
                    val s = item.getJSONObject("snippet")
                    Video(
                        item.getJSONObject("id").getString("videoId"),
                        Html.fromHtml(s.getString("title"), Html.FROM_HTML_MODE_LEGACY).toString(),
                        s.getString("channelTitle"), ""
                    )
                }
                found to json.optString("nextPageToken")
            }
            runOnUiThread {
                loading = false
                result.onSuccess { (found, token) ->
                    val first = shorts.isEmpty()
                    shorts.addAll(found)
                    nextPage = token
                    if (first) show(0)
                }.onFailure { title.text = "Shorts load nahi hue. Internet ya API quota check karein." }
            }
        }
    }
}
