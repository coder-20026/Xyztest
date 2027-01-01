package com.example.vidora

import android.graphics.Color
import android.os.Bundle
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import android.text.Html
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.content.Context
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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val page = SwipeLayout(this) { step -> show(index + step) }.apply {
            orientation = LinearLayout.VERTICAL
            fitsSystemWindows = true
            setBackgroundColor(Color.BLACK)
        }
        val view = YouTubePlayerView(this).apply {
            enableAutomaticInitialization = false
        }
        val back = TextView(this).apply {
            text = "←"
            textSize = 28f
            contentDescription = "Back"
            setTextColor(Color.WHITE)
            setPadding(40, 12, 40, 12)
            setOnClickListener { finish() }
        }
        // Back button player ke upar ki kaali patti mein hai
        page.addView(back, LinearLayout.LayoutParams(-2, -2))
        page.addView(view, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(page)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }

        lifecycle.addObserver(view)
        view.initialize(object : AbstractYouTubePlayerListener() {
            override fun onReady(youTubePlayer: YouTubePlayer) {
                player = youTubePlayer
                show(index)
            }
            override fun onStateChange(youTubePlayer: YouTubePlayer, state: PlayerConstants.PlayerState) {
                if (state == PlayerConstants.PlayerState.ENDED) show(index + 1)
            }
            override fun onError(youTubePlayer: YouTubePlayer, error: PlayerConstants.PlayerError) {
                show(index + 1)
            }
        }, IFramePlayerOptions.Builder(this).controls(1).build())
        load()
    }

    private fun show(i: Int) {
        val v = shorts.getOrNull(i) ?: return
        index = i
        player?.loadVideo(v.id, 0f)
        if (i >= shorts.size - 3 && nextPage.isNotEmpty()) load()
    }

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_LONG).show()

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
                // Sirf 60 second tak ke videos rakhein
                val ids = found.joinToString(",") { it.id }
                val details = JSONObject(URL("https://www.googleapis.com/youtube/v3/videos?part=contentDetails" +
                    "&id=$ids&key=${BuildConfig.YT_API_KEY}").readText()).getJSONArray("items")
                val small = (0 until details.length()).map { details.getJSONObject(it) }
                    .filter {
                        val time = it.getJSONObject("contentDetails").getString("duration")
                        time.matches(Regex("PT(\\d+S|1M|1M0S)"))
                    }
                    .map { it.getString("id") }.toSet()
                found.filter { it.id in small } to json.optString("nextPageToken")
            }
            runOnUiThread {
                loading = false
                result.onSuccess { (found, token) ->
                    val first = shorts.isEmpty()
                    if (first && found.isEmpty()) toast("Koi Short nahi mila")
                    shorts.addAll(found)
                    nextPage = token
                    if (first) show(0)
                }.onFailure { toast("Shorts load nahi hue. Internet ya API quota check karein.") }
            }
        }
    }
}

// Vertical swipe pakadta hai, simple tap player tak jaane deta hai
class SwipeLayout(context: Context, private val onSwipe: (Int) -> Unit) : LinearLayout(context) {
    private var startX = 0f
    private var startY = 0f
    private val slop = ViewConfiguration.get(context).scaledTouchSlop

    override fun onInterceptTouchEvent(e: MotionEvent): Boolean {
        if (e.actionMasked == MotionEvent.ACTION_DOWN) {
            startX = e.x
            startY = e.y
        }
        val dy = abs(e.y - startY)
        return e.actionMasked == MotionEvent.ACTION_MOVE && dy > slop && dy > abs(e.x - startX)
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.actionMasked == MotionEvent.ACTION_DOWN) {
            startX = e.x
            startY = e.y
        }
        if (e.actionMasked == MotionEvent.ACTION_UP && abs(e.y - startY) > slop * 4) {
            onSwipe(if (e.y < startY) 1 else -1)
        }
        return true
    }

    override fun requestDisallowInterceptTouchEvent(disallow: Boolean) {}
}
