package com.music.bitchord.ui.screens

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.util.Base64
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONObject

import com.music.bitchord.data.settings.AppSettings
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
internal fun refreshDelay174(status:Int, attempt:Int):Long? = when {
    attempt !in 0..1 -> null
    status==408 || status in 500..599 || status==0 -> if(attempt==0) 800L else 2400L
    else -> null
}
internal fun grantCurrent174(active:Long, started:Long, stored:String, used:String) =
    active==started && stored.isNotBlank() && stored==used

internal object ConnectAuth {
    private var cooldownUntil=0L
    private var cooldownReason=""
    private var backgroundCheck:Job?=null
    private var renewal:Job?=null
    val accountIssue=MutableStateFlow("")
    fun checkSession(force:Boolean=false) {
        if(!signed.value || busy.value || backgroundCheck?.isActive==true || token()!=null) return
        if(force && !cooldownReason.contains("요청 제한")) cooldownUntil=0L
        backgroundCheck=scope.launch {
            try { fresh() }
            catch(e:CancellationException){ throw e }
            catch(_:Exception){ /* accountIssue is updated by refresh */ }
        }
    }
    private fun scheduleCheck() {
        renewal?.cancel()
        renewal=scope.launch {
            delay((expires-SystemClock.elapsedRealtime()).coerceAtLeast(30000L))
            if(SpotifyDeck.playing.value) checkSession()
        }
    }
    private suspend fun renew(fields:Map<String,String>):JSONObject {
        var attempt=0
        while(true) {
            try { return exchangeCode(fields) }
            catch(e:java.io.IOException) {
                val wait=refreshDelay174(0,attempt++) ?: throw ConnectError("Spotify 네트워크 연결을 확인해 주세요.")
                delay(wait)
            } catch(e:ConnectError) {
                val code=e.detail.substringAfter("응답 오류 (","").substringBefore(")").toIntOrNull() ?: throw e
                delay(refreshDelay174(code,attempt++) ?: throw e)
            }
        }
    }
    const val redirect = "aurasona-connect://callback"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private data class Pending(val client: String, val state: String, val verifier: String, val start: Long)
    private fun restorePending(): Pending? {
        val fields = AppSettings.pendingSpotify().split('|')
        if (fields.size != 4) return null
        val start = fields[3].toLongOrNull() ?: return null
        if (System.currentTimeMillis() - start !in 0L..600000L) {
            AppSettings.savePendingSpotify("")
            return null
        }
        return Pending(fields[0], fields[1], fields[2], start)
    }
    private var pending: Pending? = restorePending()
    val returnToSetup = MutableStateFlow(false)
    val busy = MutableStateFlow(pending != null)
    private fun clearPending() {
        pending = null
        AppSettings.savePendingSpotify("")
    }
    private fun fail(message: String) {
        notice.value = message
        busy.value = false
    }
    fun onReturn() {
        val request = pending ?: return
        scope.launch {
            delay(1500)
            if (pending === request) fail("Spotify의 응답이 도착하지 않았어요. 브라우저에서 동의하고 Aurasona로 열거나 다시 로그인하세요.")
        }
    }
    private var exchange: Job? = null
    private var access: String? = null
    private var expires = 0L
    val notice = MutableStateFlow(if (pending != null) "Spotify 동의 대기 중…" else "")
    val signed = MutableStateFlow(AppSettings.directRefresh().isNotEmpty())
    private val lock = Mutex()
    private var revision = 0L
    fun reset() {
        revision++
        backgroundCheck?.cancel()
        renewal?.cancel()
        cooldownUntil=0L
        accountIssue.value=""
        signed.value = false
        AppSettings.saveDirectRefresh("")
        // Soloist API key is independent of OAuth. Clear only on explicit unlink.
        SpotifyDeck.close()
        exchange?.cancel()
        clearPending()
        busy.value = false
        access = null
        notice.value = ""
    }
    fun token(): String? = access?.takeIf { SystemClock.elapsedRealtime() < expires }
    private fun encode(data: ByteArray) = Base64.encodeToString(data, Base64.NO_WRAP or Base64.NO_PADDING or Base64.URL_SAFE)
    private fun nonce() = encode(ByteArray(32).also { SecureRandom().nextBytes(it) })
    fun begin(context: Context, id: String) {
        if(id!=AppSettings.directClient()) {
            reset()
            NativeMusic.forget(context)
            AppSettings.saveDirectClient(id)
        } else {
            exchange?.cancel()
            clearPending()
        }
        val p = Pending(id, nonce(), nonce(), System.currentTimeMillis())
        pending = p
        AppSettings.savePendingSpotify(listOf(id, p.state, p.verifier, p.start.toString()).joinToString("|"))
        busy.value = true
        notice.value = "Spotify 동의 대기 중…"
        val uri = Uri.parse("https://accounts.spotify.com/authorize").buildUpon()
            .appendQueryParameter("client_id", id)
            .appendQueryParameter("response_type", "code")
            .appendQueryParameter("redirect_uri", redirect)
            .appendQueryParameter("state", p.state)
            .appendQueryParameter("scope", "streaming user-read-private user-read-email user-read-playback-state user-modify-playback-state playlist-read-private playlist-read-collaborative user-library-read user-library-modify user-top-read user-read-recently-played")
            .appendQueryParameter("code_challenge_method", "S256")
            .appendQueryParameter("code_challenge", encode(MessageDigest.getInstance("SHA-256").digest(p.verifier.toByteArray())))
            .build()
        try { context.startActivity(Intent(Intent.ACTION_VIEW, uri)) }
        catch (_: android.content.ActivityNotFoundException) { fail("브라우저가 필요해요.") }
    }
    fun receive(uri: Uri): Boolean {
        if (!uri.isHierarchical || uri.scheme != "aurasona-connect" || uri.authority != "callback" ||
            uri.path !in listOf(null, "", "/")) return false
        val p = pending ?: return false
        if (uri.getQueryParameter("state") != p.state) {
            fail("이전 로그인 요청의 응답이에요. 가장 최근에 연 화면에서 동의해 주세요.")
            return false
        }
        clearPending()
        returnToSetup.value = true
        val code = uri.getQueryParameter("code")
        if (code.isNullOrBlank() || System.currentTimeMillis() - p.start !in 0L..600000L) {
            fail("동의가 취소되었거나 인증 시간이 지났어요. 다시 로그인하세요.")
            return true
        }
        busy.value = true
        exchange = scope.launch {
            notice.value = "Spotify 권한 확인 중…"
            try {
                val result = exchangeCode(mapOf("client_id" to p.client, "code" to code,
                    "redirect_uri" to redirect, "grant_type" to "authorization_code","code_verifier" to p.verifier))
                if(result.optString("refresh_token").isBlank()) throw ConnectError("Spotify 로그인 정보를 저장할 수 없어요. 다시 로그인해 주세요.")
                lock.withLock {
                    currentCoroutineContext().ensureActive()
                    revision++
                    store(result)
                }
                notice.value = "인증을 완료했어요. 아래에서 재생 방식을 선택하세요."
            } catch (e: CancellationException) { throw e } catch (e: ConnectError) { fail(e.detail) } catch (_: Exception) { fail("연결 실패 · 인터넷 연결을 확인하고 다시 로그인하세요.") } finally { if (currentCoroutineContext().isActive) busy.value = false }
        }
        return true
    }
    private fun store(result: JSONObject) {
        val newAccess=result.getString("access_token").takeIf { it.isNotBlank() && it!="null" }
            ?: throw ConnectError("Spotify 로그인 응답을 확인할 수 없어요.")
        val ttl=result.optLong("expires_in",3600L).coerceIn(1L,86400L)*1000L
        val rotated=result.optString("refresh_token").takeIf { it.isNotBlank() && it!="null" }
        if(rotated!=null && rotated!=AppSettings.directRefresh()) AppSettings.saveDirectRefresh(rotated)
        expires=SystemClock.elapsedRealtime()+ttl-minOf(60000L,ttl/4)
        access=newAccess
        cooldownUntil=0L
        accountIssue.value=""
        if(!busy.value) notice.value=""
        signed.value=true
        scheduleCheck()
    }
    suspend fun rejected(value:String) = withContext(Dispatchers.Main.immediate) {
        lock.withLock { if(access==value) { access=null; expires=0L } }
    }
    suspend fun fresh(): String = withContext(Dispatchers.Main.immediate) {
        lock.withLock {
            token()?.let { return@withLock it }
            if(SystemClock.elapsedRealtime()<cooldownUntil) throw ConnectError(cooldownReason)
            val epoch=revision
            val refresh=AppSettings.directRefresh()
            if(refresh.isBlank()) throw ConnectError("Spotify 원곡 재생에 로그인해 주세요.")
            val client=AppSettings.directClient().trim()
            if(client.isEmpty()){
                accountIssue.value="Spotify Client ID를 확인하고 다시 로그인하세요."
                throw ConnectError(accountIssue.value)
            }
            // A cancelled screen must not discard the rotated grant. Only the
            // bounded exchange and persistence run to completion, under lock.
            withContext(NonCancellable) {
                try {
                    val data=renew(mapOf("client_id" to client,"grant_type" to "refresh_token","refresh_token" to refresh))
                    if(!grantCurrent174(revision,epoch,AppSettings.directRefresh(),refresh))
                        throw ConnectError("Spotify 계정이 변경됐어요.")
                    store(data)
                    requireNotNull(token())
                } catch(e:Exception) {
                    val reason=(e as? ConnectError)?.detail ?: "Spotify 인증 갱신 실패 · 다시 시도해 주세요."
                    if(grantCurrent174(revision,epoch,AppSettings.directRefresh(),refresh)){
                        accountIssue.value=reason
                        cooldownReason=reason
                        cooldownUntil=SystemClock.elapsedRealtime()+if(reason.contains("요청 제한")) 60000L else 12000L
                        if(reason.startsWith("Spotify 인증 만료")) {
                            access=null
                            signed.value=false
                            AppSettings.saveDirectRefresh("")
                            notice.value=reason
                        }
                    }
                    throw ConnectError(reason)
                }
            }
        }
    }
    private suspend fun exchangeCode(fields: Map<String,String>) = withContext(Dispatchers.IO) {
        val body = fields.entries.joinToString("&") { it.key + "=" + URLEncoder.encode(it.value, "UTF-8") }
        val c = URL("https://accounts.spotify.com/api/token").openConnection() as HttpURLConnection
        try {
            c.instanceFollowRedirects = false
            c.connectTimeout = 10000
            c.readTimeout = 10000
            c.requestMethod = "POST"
            c.doOutput = true
            c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
            c.outputStream.use { it.write(body.toByteArray()) }
            if (c.responseCode != 200) {
                val reason = when (c.responseCode) {
                    400, 401 -> {
                        val code=runCatching { c.errorStream?.bufferedReader()?.use { JSONObject(it.readText()).optString("error") } }.getOrNull()
                        if(fields["grant_type"]=="refresh_token" && code=="invalid_grant") "Spotify 인증 만료 · 다시 로그인하세요."
                        else if(code=="invalid_client") "Spotify Client ID를 확인하고 다시 로그인하세요."
                        else if(fields["grant_type"]=="refresh_token") "Spotify 음악 목록 인증 갱신 실패 · 다시 시도해 주세요."
                        else "Spotify 로그인 요청 실패 · Client ID와 Redirect URI를 확인하세요."
                    }
                    429 -> "Spotify 요청 제한 · 잠시 후 다시 시도하세요."
                    else -> "인증 서버 응답 오류 (${c.responseCode})"
                }
                throw ConnectError(reason)
            }
            JSONObject(c.inputStream.bufferedReader().use { it.readText() })
        } finally { c.disconnect() }
    }

}

class ConnectCallbackActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (intent?.data?.let { ConnectAuth.receive(it) } == true) {
            startActivity(Intent(this, com.music.bitchord.MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP))
        }
        finish()
    }
}
