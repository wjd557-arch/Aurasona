// Adapted for Aurasona from Lelonio/Square, GPL-3.0, d4a624329d7c83d0f444a03d1c2f678595d9e5d8.
// https://github.com/Lelonio/Square — see LICENSE. Integration changes 2026-12-30.
package com.music.bitchord.ui.screens

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.util.Log

/**
 * Soloist's Spotify Connect announcement, made by Android for it.
 *
 * Soloist answers Connect's sign-in on a local HTTP port (ZeroConf) and would
 * announce it over mDNS itself, but in the app sandbox it finds no IPv4
 * address to announce. Android's NsdManager announces the same service, so the
 * Spotify app on the network lists "Square" and signs Soloist in when it is
 * picked; after that Soloist keeps its credentials.
 */
internal object ZeroConf {
    private const val TAG = "SoloistZeroConf"
    private const val TYPE = "_spotify-connect._tcp"

    @Volatile private var listener: NsdManager.RegistrationListener? = null

    @Synchronized
    fun announce(context: Context, port: Int, path: String, report: (String) -> Unit) {
        val nsd = context.getSystemService(NsdManager::class.java) ?: return report("Android 기기 검색 서비스를 사용할 수 없어요.")
        withdraw(context)
        val info = NsdServiceInfo().apply {
            serviceName = NativeMusic.name(context)
            serviceType = TYPE
            setPort(port)
            setAttribute("CPath", path)
            setAttribute("VERSION", "1.0")
            setAttribute("Stack", "SP")
        }
        val registration = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(info: NsdServiceInfo) {
                if (listener === this) report("기기 등록 완료 · Spotify에서 ${info.serviceName} 선택")
                Log.i(TAG, "announced ${info.serviceName} on port $port")
            }
            override fun onRegistrationFailed(info: NsdServiceInfo, code: Int) {
                if (listener === this) report("Android 기기 등록 실패 · 오류 $code")
                Log.w(TAG, "announcement failed: $code")
            }
            override fun onServiceUnregistered(info: NsdServiceInfo) = Unit
            override fun onUnregistrationFailed(info: NsdServiceInfo, code: Int) = Unit
        }
        listener = registration
        runCatching { nsd.registerService(info, NsdManager.PROTOCOL_DNS_SD, registration) }
            .onFailure { listener = null; report("기기 등록 실패 · ${it.javaClass.simpleName}") }
    }

    @Synchronized
    fun withdraw(context: Context) {
        val registration = listener ?: return
        listener = null
        val nsd = context.getSystemService(NsdManager::class.java) ?: return
        runCatching { nsd.unregisterService(registration) }
    }
}
