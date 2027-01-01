package com.music.bitchord.ui.screens

import androidx.compose.runtime.*
import com.music.bitchord.data.model.HomeShelf
import com.music.bitchord.data.model.ShelfItem
import androidx.compose.material3.*
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.music.bitchord.data.canvas.SpotifyToken
import com.music.bitchord.data.settings.AppSettings
import kotlinx.coroutines.*
import kotlinx.serialization.json.*
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit
import java.util.Locale

internal fun JsonElement?.node(key:String):JsonElement?=(this as? JsonObject)?.get(key)
internal fun JsonElement?.str(key:String)=(node(key) as? JsonPrimitive)?.contentOrNull.orEmpty()
internal fun JsonElement?.array(key:String)=(node(key) as? JsonArray).orEmpty()
internal object PersonalFeed {
    const val HOME="76243c78b0e20ecdbe41b794dec8cbe73f75e585b0a7201b8d2e84578412847a"
    private val http by lazy { OkHttpClient.Builder().callTimeout(10,TimeUnit.SECONDS)
        .followRedirects(false).followSslRedirects(false).retryOnConnectionFailure(false).build() }
    @Volatile private var retryAt=0L
    fun sections(raw: String): List<JsonElement> {
        val root = runCatching {
            Json.parseToJsonElement(raw)
        }.getOrNull()

        val data = root.node("data")
        val home = data.node("home")
        val container = home.node("sectionContainer")
        val sections = container.node("sections")
        val items = sections.array("items")

        fun keys(element: JsonElement?) =
            (element as? JsonObject)?.keys?.joinToString()
                ?: "null"

        android.util.Log.d("AurasonaHome", "Root: ${keys(root)}")
        android.util.Log.d("AurasonaHome", "Data: ${keys(data)}")
        android.util.Log.d("AurasonaHome", "Home: ${keys(home)}")
        android.util.Log.d("AurasonaHome", "Container: ${keys(container)}")
        android.util.Log.d("AurasonaHome", "Sections: ${keys(sections)}")
        android.util.Log.d("AurasonaHome", "Items: ${items.size}")

        root.array("errors").forEach { error ->
            val code = error.node("extensions").str("code")
            android.util.Log.d(
                "AurasonaHome",
                "GraphQL error: ${code.ifBlank { "unknown" }}"
            )
        }

        return items
    }
    fun payload(hash:String=HOME):String {
        require(hash.matches(Regex("[a-fA-F0-9]{64}")))
        return buildJsonObject {
            put("operationName","home")
            putJsonObject("variables"){
                put("homeEndUserIntegration","INTEGRATION_WEB_PLAYER")
                put("timeZone",java.util.TimeZone.getDefault().id)
                put("sp_t","");put("facet","");put("sectionItemsLimit",10)
                put("includeEpisodeContentRatingsV2",false)
            }
            putJsonObject("extensions"){putJsonObject("persistedQuery"){put("version",1);put("sha256Hash",hash)}}
        }.toString()
    }
    internal suspend fun read(request:Request):String?=withContext(Dispatchers.IO){
        require(request.url.isHttps && request.url.host in setOf("api-partner.spotify.com","spclient.wg.spotify.com"))
        val cookie=AppSettings.spotifySpdcToken.value
        android.util.Log.d(
            "AurasonaHome",
            "Cookie present=${cookie.isNotBlank()}, " +
                    "signed=${ConnectAuth.signed.value}, " +
                    "cooldown=${System.currentTimeMillis() < retryAt}"
        )
        if(cookie.isBlank() || !ConnectAuth.signed.value || System.currentTimeMillis()<retryAt) return@withContext null
        try {
            for(attempt in 0..1){
                ensureActive()
                val token=SpotifyToken.accessToken() ?: return@withContext null
                val client=SpotifyToken.clientToken() ?: return@withContext null
                if(cookie!=AppSettings.spotifySpdcToken.value || !ConnectAuth.signed.value) return@withContext null
                val appVersion = SpotifyToken.clientVersion() ?: "1.2.97.155.g5dd0dcaf-development"
                val req=request.newBuilder().header("Authorization","Bearer $token").header("client-token",client)
                    .header("User-Agent", SpotifyToken.userAgent())
                    .header("App-platform","WebPlayer").header("Accept","application/json")
                    .header("Accept-Language",Locale.getDefault().toLanguageTag())
                    .header("spotify-app-version", appVersion)
                    .header("Origin","https://open.spotify.com").header("Referer","https://open.spotify.com/").build()
                android.util.Log.d(
                    "AurasonaHome",
                    "Req UA=${req.header("User-Agent") ?: "okhttp-default"}, " +
                            "AppVer=${req.header("spotify-app-version")}, " +
                            "ContentType=${req.body?.contentType()}, " +
                            "HasAuth=${!req.header("Authorization").isNullOrBlank()}, " +
                            "HasClientToken=${!req.header("client-token").isNullOrBlank()}"
                )
                http.newCall(req).execute().use { r ->
                    android.util.Log.d(
                        "AurasonaHome",
                        "HTTP ${r.code} / ${request.url.host}"
                    )
                    ensureActive()
                    if(cookie!=AppSettings.spotifySpdcToken.value || !ConnectAuth.signed.value) return@withContext null
                    when {
                        r.code==401 && attempt==0 -> SpotifyToken.invalidate()
                        r.code==429 -> {
                            retryAt=System.currentTimeMillis()+1000L*(r.header("Retry-After")?.toLongOrNull() ?: 60L).coerceIn(1L,86400L)
                            return@withContext null
                        }
                        !r.isSuccessful -> {
                            val errorBody = r.body.string()

                            val errorJson = runCatching {
                                Json.parseToJsonElement(errorBody)
                            }.getOrNull()

                            val error = errorJson.node("error")
                            android.util.Log.d(
                                "AurasonaHome",
                                "Error fields=${(error as? JsonObject)?.keys}"
                            )

                            android.util.Log.d(
                                "AurasonaHome",
                                "HTTP error code=${r.code}"
                            )

                            android.util.Log.d(
                                "AurasonaHome",
                                "Error status=${error.str("status")}"
                            )

                            android.util.Log.d(
                                "AurasonaHome",
                                "Error message=${error.str("message")}"
                            )

                            android.util.Log.d(
                                "AurasonaHome",
                                "Response type=${r.header("Content-Type")}"
                            )

                            return@withContext null
                        }
                        else -> return@withContext r.body.string()
                    }
                }
            }
            null
        } catch(e:CancellationException){throw e} catch(_:Exception){null}
    }
    suspend fun home()=withTimeoutOrNull(18000L){
        val request=Request.Builder().url("https://api-partner.spotify.com/pathfinder/v2/query")
            .post(payload().toByteArray(Charsets.UTF_8).toRequestBody("application/json".toMediaType())).build()
        read(request)?.let(::sections)
    }.orEmpty()
}
@Composable
internal fun FeedCheck176(ko:Boolean){
    val scope=rememberCoroutineScope()
    val cookie by AppSettings.spotifySpdcToken.collectAsState()
    var status by remember(cookie){mutableStateOf("")}
    var busy by remember {mutableStateOf(false)}
    var login by remember {mutableStateOf(false)}
    if(cookie.isBlank()) Button({login=true},Modifier.fillMaxWidth(),colors=ButtonDefaults.buttonColors(containerColor=androidx.compose.ui.graphics.Color(0xff76f3b0),contentColor=androidx.compose.ui.graphics.Color(0xff0b332a))){
        Text(if(ko)"Spotify 웹 로그인" else "Spotify web sign-in")
    } else OutlinedButton({login=true},Modifier.fillMaxWidth()){Text(if(ko)"웹 계정 다시 연결" else "Reconnect web account",color=androidx.compose.ui.graphics.Color.White)}
    if(login) SpotifyWeb176(ko){login=false}
    if(cookie.isNotBlank()) Text(if(ko)"✓ 웹 세션 저장됨" else "✓ Web session saved")
    if(cookie.isNotBlank()) OutlinedButton(modifier=Modifier.fillMaxWidth(),enabled=!busy,onClick={
        busy=true
        scope.launch {
            try {
                val rows=PersonalFeed.home()
                val count=feedRows176(rows).size
                status=if(count>0) (if(ko)"홈 섹션 수신 · $count" else "Home sections received · $count")
                    else if(ko)"홈 응답을 확인하지 못했어요. 기존 추천을 사용해요." else "No home response. Using existing recommendations."
            } finally {busy=false}
        }
    }){Text(if(ko)"개인화 홈 수신 확인" else "Check personal feed",color=androidx.compose.ui.graphics.Color.White)}
    if(status.isNotEmpty()) Text(status)
}

internal fun webHost176(scheme:String?,host:String?):Boolean {
    val h=host?.lowercase(Locale.ROOT) ?: return false
    return scheme=="https" && (h=="spotify.com" || h.endsWith(".spotify.com"))
}

internal fun allowed1763(scheme:String?,host:String?,main:Boolean,path:String?):Boolean {
    if(!main)return scheme=="https" || scheme=="about" || scheme=="blob" || scheme=="data"
    if(webHost176(scheme,host))return true
    if(scheme!="https" || path==null)return false
    return (host ?: return false).lowercase(Locale.ROOT) in setOf("www.google.com","www.recaptcha.net","recaptcha.google.com") &&
        (path.startsWith("/recaptcha/api2/") || path.startsWith("/recaptcha/enterprise/"))
}
internal fun jsKind1763(message:String):String=when{
    message.contains("Content Security Policy",true)->"CSP"
    message.contains("CORS",true)->"CORS"
    message.contains("ERR_NAME_NOT_RESOLVED")->"DNS"
    message.contains("ERR_BLOCKED_BY_CLIENT")->"ERR_BLOCKED_BY_CLIENT"
    message.contains("ERR_CONNECTION")->"ERR_CONNECTION"
    message.contains("ChunkLoadError")->"ChunkLoadError"
    message.contains("TypeError")->"TypeError"
    message.contains("ReferenceError")->"ReferenceError"
    message.contains("SyntaxError")->"SyntaxError"
    message.contains("SecurityError")->"SecurityError"
    else->"JS error"
}
private fun origin1763(uri:android.net.Uri):String {
    val scheme=uri.scheme?.takeIf{it.matches(Regex("[a-zA-Z][a-zA-Z0-9+.\\-]{0,20}"))} ?: return "unknown"
    if(scheme !in setOf("http","https"))return scheme+":"
    val host=uri.host?.takeIf{it.matches(Regex("[a-zA-Z0-9.\\-]{1,253}"))} ?: return scheme+":"
    return scheme+"://"+host
}
@Composable private fun SpotifyWeb176(ko:Boolean,close:()->Unit){
    val ctx=androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(Unit){
        ctx.startActivity(android.content.Intent(ctx,SpotifyLoginActivity::class.java).putExtra("ko",ko))
        close()
    }
}

class SpotifyLoginActivity : androidx.activity.ComponentActivity() {
    private var webView: android.webkit.WebView? = null
    private val handler = android.os.Handler(android.os.Looper.getMainLooper())
    private val origin = "https://open.spotify.com/"
    private val loginUrl = "https://accounts.spotify.com/login?continue=https%3A%2F%2Fopen.spotify.com%2F"
    private var pollTask: Runnable? = null

    private fun readSpdc(): String? =
        android.webkit.CookieManager.getInstance().getCookie(origin).orEmpty()
            .split(";").map { it.trim() }
            .firstOrNull { it.startsWith("sp_dc=") }
            ?.substringAfter("=")
            ?.takeIf { it.isNotBlank() }

    override fun onCreate(savedInstanceState: android.os.Bundle?) {
        super.onCreate(savedInstanceState)
        val ko = intent?.getBooleanExtra("ko", true) ?: true
        val dp = resources.displayMetrics.density
        fun px(v: Int) = (v * dp).toInt()

        val root = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            fitsSystemWindows = true
            setBackgroundColor(android.graphics.Color.parseColor("#121212"))
        }

        val topBar = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
            setPadding(px(8), px(8), px(12), px(8))
        }

        val cancelBtn = android.widget.Button(this, null, android.R.attr.borderlessButtonStyle).apply {
            text = if (ko) "취소" else "Cancel"
            setTextColor(android.graphics.Color.WHITE)
            setOnClickListener { finish() }
        }

        val titleView = android.widget.TextView(this).apply {
            text = "accounts.spotify.com"
            setTextColor(android.graphics.Color.LTGRAY)
            textSize = 13f
            maxLines = 1
            layoutParams = android.widget.LinearLayout.LayoutParams(0, android.view.ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = px(8)
                marginEnd = px(8)
            }
        }

        val connectBtn = android.widget.Button(this).apply {
            text = if (ko) "이 계정 연결" else "Connect"
            isEnabled = false
            setOnClickListener {
                readSpdc()?.let { token ->
                    android.webkit.CookieManager.getInstance().flush()
                    AppSettings.setSpotifySpdcToken(token)
                    finish()
                }
            }
        }

        topBar.addView(cancelBtn)
        topBar.addView(titleView)
        topBar.addView(connectBtn)

        val statusView = android.widget.TextView(this).apply {
            text = if (ko) "같은 Spotify 계정으로 로그인하면 상단의 '이 계정 연결' 버튼이 활성화돼요." else "Sign in with the same Spotify account to enable Connect."
            setTextColor(android.graphics.Color.parseColor("#B3B3B3"))
            textSize = 12f
            setPadding(px(16), 0, px(16), px(8))
        }

        val wv = android.webkit.WebView(this).apply {
            layoutParams = android.widget.LinearLayout.LayoutParams(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
            val cookies = android.webkit.CookieManager.getInstance()
            cookies.setAcceptCookie(true)
            cookies.setAcceptThirdPartyCookies(this, true)
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.useWideViewPort = true
            settings.loadWithOverviewMode = true
            settings.cacheMode = android.webkit.WebSettings.LOAD_DEFAULT
            webViewClient = object : android.webkit.WebViewClient() {
                override fun shouldOverrideUrlLoading(
                    view: android.webkit.WebView,
                    request: android.webkit.WebResourceRequest
                ): Boolean {
                    val uri = request.url
                    return !allowed1763(uri.scheme, uri.host, request.isForMainFrame, uri.path)
                }

                override fun onPageStarted(view: android.webkit.WebView, url: String, favicon: android.graphics.Bitmap?) {
                    titleView.text = android.net.Uri.parse(url).host.orEmpty()
                }
            }
            loadUrl(loginUrl)
        }
        webView = wv

        root.addView(topBar)
        root.addView(statusView)
        root.addView(wv)
        setContentView(root)

        val task = object : Runnable {
            override fun run() {
                val found = readSpdc() != null
                connectBtn.isEnabled = found
                if (found) {
                    statusView.text = if (ko) "✓ 로그인 감지됨 · 오른쪽 위 '이 계정 연결'을 눌러주세요." else "✓ Session found. Tap Connect above."
                    statusView.setTextColor(android.graphics.Color.parseColor("#1DB954"))
                }
                handler.postDelayed(this, 650L)
            }
        }
        pollTask = task
        handler.post(task)
    }

    override fun onDestroy() {
        pollTask?.let { handler.removeCallbacks(it) }
        webView?.stopLoading()
        webView?.destroy()
        webView = null
        super.onDestroy()
    }
}

internal fun interleave176(left:List<HomeShelf>,right:List<HomeShelf>):List<HomeShelf>{
    val rows=linkedMapOf<String,HomeShelf>()
    for(i in 0 until maxOf(left.size,right.size)) for(row in listOfNotNull(left.getOrNull(i),right.getOrNull(i))){
        val old=rows[row.title]
        rows[row.title]=if(old==null) row else old.copy(items=(old.items+row.items).distinctBy {it.browseId ?: it.videoId ?: it.title})
    }
    return rows.values.toList()
}
internal fun feedRows176(sections:List<JsonElement>):List<HomeShelf>{
    val regular=mutableListOf<HomeShelf>()
    val baseline=linkedMapOf<String,HomeShelf>()
    val uriPattern=Regex("spotify:(playlist|artist|album|track):[0-9A-Za-z]{22}")
    for(s in sections){
        val d=s.node("data")
        val title=d.node("title").str("transformedLabel").trim()
        if(title.isBlank()) continue
        val tiles=s.node("sectionItems").array("items").mapNotNull { tile->
            val body=tile.node("content").node("data")
            val uri=tile.str("uri").ifBlank {body.str("uri")}
            if(!uriPattern.matches(uri))return@mapNotNull null
            val name=body.str("name").ifBlank {body.node("profile").str("name")}
            if(name.isBlank())return@mapNotNull null
            val art=listOf(body.node("images").array("items").firstOrNull(),body.node("coverArt"),
                body.node("visuals").node("avatarImage"),body.node("albumOfTrack").node("coverArt"))
                .flatMap { it.array("sources") }.filter {it.str("url").startsWith("https://")}
                .maxByOrNull { it.str("width").toIntOrNull() ?: 0 }?.str("url")
            val credit=body.node("artists").array("items").map {it.node("profile").str("name")}.filter {it.isNotBlank()}.joinToString(", ")
            val id=if(uri.startsWith("spotify:track:")) DIRECT+uri.substringAfterLast(':') else null
            ShelfItem(name,credit.ifBlank {"Spotify"},art,id,if(id==null)uri else null)
        }.distinctBy {it.browseId ?: it.videoId}
        if(tiles.isEmpty()) continue
        val row=HomeShelf(title,tiles,"Spotify")
        if(d.str("__typename")=="HomeFeedBaselineSectionData"){
            val key=d.node("headerEntity").node("data").str("uri").takeIf {it.startsWith("spotify:artist:")} ?: title
            val old=baseline[key]
            baseline[key]=if(old==null)row else old.copy(items=(old.items+tiles).distinctBy {it.browseId ?: it.videoId})
        } else regular+=row
    }
    return interleave176(regular+baseline.values,emptyList())
}
