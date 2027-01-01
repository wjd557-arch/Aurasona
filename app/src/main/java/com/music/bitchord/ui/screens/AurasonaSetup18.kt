package com.music.bitchord.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.music.bitchord.R
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.playback.dlna.DlnaOutput
import kotlinx.coroutines.*

@Composable
private fun SetupAction18(label:String, modifier:Modifier=Modifier.fillMaxWidth(),
    strong:Boolean=false, enabled:Boolean=true, action:()->Unit) {
    val c=MaterialTheme.colorScheme
    Button(onClick=action, enabled=enabled, modifier=modifier.heightIn(min=52.dp),
        shape=RoundedCornerShape(18.dp),
        colors=ButtonDefaults.buttonColors(
            containerColor=if(strong)c.onSurface else c.onSurface.copy(alpha=.16f),
            contentColor=if(strong)c.surface else c.onSurface
        ),contentPadding=PaddingValues(horizontal=12.dp,vertical=12.dp)){
        Text(label,style=MaterialTheme.typography.titleSmall,textAlign=androidx.compose.ui.text.style.TextAlign.Center)
    }
}

@Composable
private fun SetupChoice18(title:String, hint:String, selected:Boolean, choose:()->Unit){
    val c=MaterialTheme.colorScheme
    Surface(onClick=choose, modifier=Modifier.fillMaxWidth(),
        color=if(selected)c.primaryContainer else c.onSurface.copy(alpha=.11f),
        contentColor=if(selected)c.onPrimaryContainer else c.onSurface,
        shape=RoundedCornerShape(20.dp),
        border=BorderStroke(if(selected)2.dp else 1.dp,c.onSurface.copy(alpha=if(selected).65f else .22f))){
        Row(Modifier.padding(16.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(4.dp)){
                Text(title,style=MaterialTheme.typography.titleMedium)
                if(hint.isNotBlank()) Text(hint,style=MaterialTheme.typography.bodyMedium)
            }
            Text(if(selected)"✓" else "○",style=MaterialTheme.typography.titleLarge)
        }
    }
}

@Composable
internal fun FirstService(google:Boolean, login:()->Unit, finish:()->Unit) {
    val showKo18=androidx.compose.ui.platform.LocalConfiguration.current.locales[0].language=="ko"
    val ctx=LocalContext.current
    val palette=MaterialTheme.colorScheme
    val ink=palette.onSurface
    val dark=palette.surface.luminance()<.5f
    val scope=rememberCoroutineScope()
    val signed by ConnectAuth.signed.collectAsState()
    val busy by ConnectAuth.busy.collectAsState()
    val issue by ConnectAuth.accountIssue.collectAsState()
    val notice by ConnectAuth.notice.collectAsState()
    val session by AppSettings.spotifySpdcToken.collectAsState()
    val link by NativeMusic.linkState.collectAsState()
    val note by NativeMusic.setupState.collectAsState()
    val dlna by DlnaOutput.state.collectAsState()
    val linked=signed && !dlna.active && (link=="기기 활성화됨" || link=="오디오 수신 확인")
    val supported=remember { SoloistRuntime.isSupported(ctx) }
    var sp by rememberSaveable { mutableStateOf(signed) }
    var yt by rememberSaveable { mutableStateOf(google) }
    var useSolo by rememberSaveable { mutableStateOf(supported && (!signed || DirectCatalog.enabled.value)) }
    var history by rememberSaveable { mutableStateOf(intArrayOf(0)) }
    val page=history.last()
    var client by remember { mutableStateOf(AppSettings.directClient()) }
    var secret by remember { mutableStateOf("") }
    var preparing by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var waiting by rememberSaveable { mutableStateOf(false) }
    var copied by remember { mutableStateOf(false) }
    val keyboard=androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    fun go(target:Int){
        keyboard?.hide()
        if(history.last()!=target) history=history+target
    }
    fun previous(){
        if(!preparing && history.size>1){
            keyboard?.hide()
            waiting=false
            secret=""
            history=history.copyOf(history.size-1)
        }
    }
    fun startSpotify()=if(signed) 4 else 1
    BackHandler(page!=0){previous()}
    LaunchedEffect(page,signed,busy,waiting){
        if(page==3 && waiting && signed && !busy){
            waiting=false
            go(4)
        }
    }
    val stage=if(page==7 && linked) 8 else if(page==16) 6 else page
    val next=stringResource(R.string.onboarding_next)
    val later=stringResource(R.string.aura19_ui_14)
    val name=remember {NativeMusic.name(ctx)}
    val errorOpen=stringResource(R.string.aura18_open)
    fun launch(intent:android.content.Intent){
        runCatching {ctx.startActivity(intent)}.onFailure {
            android.widget.Toast.makeText(ctx,errorOpen,android.widget.Toast.LENGTH_SHORT).show()
        }
    }
    fun openDashboard18(url:String)=launch(android.content.Intent(android.content.Intent.ACTION_VIEW,android.net.Uri.parse(url)))
    val title=when(stage){
        0 -> stringResource(R.string.aura18_service)
        1 -> stringResource(R.string.aura18_uri)
        2 -> stringResource(R.string.aura18_app)
        3 -> stringResource(R.string.aura18_auth)
        4 -> stringResource(R.string.aura18_web)
        5 -> stringResource(R.string.aura18_play)
        6 -> if(page==16) stringResource(R.string.aura18_input) else stringResource(R.string.aura18_key)
        7 -> stringResource(R.string.aura18_device)
        8 -> stringResource(R.string.aura18_ready)
        9 -> "YouTube Music"
        10 -> stringResource(R.string.aura19_ui_0)
        else -> stringResource(R.string.aura19_ui_23)
    }
    val status=when(stage){
        in 1..8 -> "Spotify  ·  $stage / 8"
        9 -> "Google"
        else -> ""
    }
    val owner18=androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(owner18,page,dlna.active){
        val watcher=androidx.lifecycle.LifecycleEventObserver { _,event ->
            if(page==7 && !dlna.active && event==androidx.lifecycle.Lifecycle.Event.ON_RESUME) NativeMusic.checkOutput176()
        }
        owner18.lifecycle.addObserver(watcher)
        onDispose {owner18.lifecycle.removeObserver(watcher)}
    }
    val scroll=rememberScrollState()
    LaunchedEffect(stage,page){scroll.scrollTo(0)}
    val background=if(dark) listOf(Color(0xff153c41),Color(0xff191c2f),Color(0xff101117))
        else listOf(Color(0xffd6f3ed),Color(0xffe3e6fa),Color(0xfffff3ee))
    val actionLabel=when {
        page==0 && !sp && !yt -> stringResource(R.string.onboarding_skip_sign_in)
        page==3 && !signed -> if(busy) stringResource(R.string.aura18_wait) else stringResource(R.string.aura18_auth)
        page==4 && session.isBlank() -> later
        page==9 && !google -> later
        page==16 -> if(preparing) stringResource(R.string.aura18_preparing) else stringResource(R.string.aura18_startsolo)
        page==7 && !linked -> stringResource(R.string.aura18_pending)
        page==11 -> stringResource(R.string.aura18_start)
        else -> next
    }
    val enabled=!preparing && when(page){
        3 -> signed || (!busy && client.matches(Regex("[0-9a-fA-F]{32}")))
        7 -> linked
        16 -> !dlna.active && (secret.isNotBlank() || AppSettings.soloistKey().isNotBlank())
        else -> true
    }
    Box(Modifier.fillMaxSize().background(Brush.linearGradient(background)).systemBarsPadding().imePadding(),contentAlignment=Alignment.TopCenter){
        Column(Modifier.widthIn(max=600.dp).fillMaxSize().padding(horizontal=18.dp)){
            Row(Modifier.fillMaxWidth().padding(vertical=14.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
                Icon(androidx.compose.ui.res.painterResource(R.drawable.ic_logo),null,Modifier.size(34.dp),tint=ink)
                Text("Aurasona",Modifier.weight(1f),style=MaterialTheme.typography.titleLarge,color=ink)
                if(status.isNotEmpty()) Text(status,style=MaterialTheme.typography.labelLarge,color=ink)
            }
            if(stage in 1..8) Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(5.dp)){
                repeat(8){i->Spacer(Modifier.weight(1f).height(4.dp).background(ink.copy(alpha=if(i<stage).92f else .14f),RoundedCornerShape(4.dp)))}
            }
            Column(Modifier.weight(1f).verticalScroll(scroll).padding(vertical=18.dp)){
                Surface(Modifier.fillMaxWidth(),shape=RoundedCornerShape(28.dp),
                    color=palette.surface.copy(alpha=.78f),contentColor=ink,
                    border=BorderStroke(1.dp,ink.copy(alpha=.12f))){
                    Column(Modifier.padding(18.dp),verticalArrangement=Arrangement.spacedBy(14.dp)){
                        if(page!=10) Text(title,style=MaterialTheme.typography.headlineSmall)
                        when(page){
                            0 -> {
                                Text(stringResource(R.string.aura18_both))
                                SetupChoice18("Spotify",if(signed) stringResource(R.string.aura18_signed) else stringResource(R.string.aura18_spot),sp){sp=!sp}
                                SetupChoice18("YouTube Music",if(google) stringResource(R.string.aura18_signed) else stringResource(R.string.aura18_google),yt){yt=!yt}
                            }
                            9 -> {
                                Text(if(google) stringResource(R.string.aura18_signed) else stringResource(R.string.aura18_google))
                                if(!google) SetupAction18(stringResource(R.string.aura18_login),strong=true){login()}
                            }
                            1 -> {
                                Text(stringResource(R.string.aura18_copyhelp))
                                Text(ConnectAuth.redirect,style=MaterialTheme.typography.bodyMedium)
                                SetupAction18(if(copied) stringResource(R.string.aura18_copied) else stringResource(R.string.aura18_copy)){
                                    ctx.getSystemService(android.content.ClipboardManager::class.java)?.setPrimaryClip(
                                        android.content.ClipData.newPlainText("Redirect URI",ConnectAuth.redirect))
                                    copied=true
                                }
                            }
                            2 -> {
                                Text(stringResource(R.string.aura18_apphelp))
                                Text(stringResource(R.string.aura18_idhelp))
                                SetupAction18(stringResource(R.string.aura19_ui_13)){openDashboard18("https://developer.spotify.com/dashboard")}
                            }
                            3 -> {
                                if(signed) Text(stringResource(R.string.aura18_signed)) else {
                                    Text(stringResource(R.string.aura18_authhelp))
                                    OutlinedTextField(client,{client=it.trim()},Modifier.fillMaxWidth(),singleLine=true,label={Text("Client ID")})
                                    if(busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                                    else if(notice.isNotBlank() || issue.isNotBlank()) Text(if(showKo18) issue.ifBlank{notice} else errorOpen,color=palette.error)
                                }
                            }
                            4 -> {
                                Text(stringResource(R.string.aura18_webhelp))
                                WebAccount18(session)
                            }
                            5 -> {
                                if(supported) SetupChoice18("Spotify · Soloist",stringResource(R.string.aura18_direct),useSolo){useSolo=true}
                                else Text(stringResource(R.string.aura19_ui_91))
                                SetupChoice18(stringResource(R.string.aura18_default),stringResource(R.string.aura18_sources),!useSolo){useSolo=false}
                                Text(stringResource(R.string.aura18_dlna),style=MaterialTheme.typography.bodySmall)
                            }
                            6 -> {
                                Text(stringResource(R.string.aura18_keyhelp))
                                SetupAction18(stringResource(R.string.aura19_ui_13)){openDashboard18("https://developer.spotify.com/dashboard/soloist")}
                            }
                            16 -> {
                                Text(stringResource(R.string.aura18_paste))
                                OutlinedTextField(secret,{secret=it.trim()},Modifier.fillMaxWidth(),singleLine=true,
                                    enabled=!preparing,visualTransformation=PasswordVisualTransformation(),
                                    label={Text(if(AppSettings.soloistKey().isBlank()) "Soloist API Key" else stringResource(R.string.aura18_saved))})
                                val fallback by DirectCatalog.fallback.collectAsState()
                                Row(verticalAlignment=Alignment.CenterVertically){
                                    Text(stringResource(R.string.aura18_fallback),Modifier.weight(1f))
                                    Switch(fallback,{AppSettings.spotifyChoice("fallback",it);DirectCatalog.fallback.value=it})
                                }
                                if(dlna.active) Text(stringResource(R.string.aura18_phone))
                                if(preparing) LinearProgressIndicator(Modifier.fillMaxWidth())
                                if(failed) Text(if(showKo18) note.ifBlank{errorOpen} else errorOpen,color=palette.error)
                            }
                            7 -> {
                                if(linked) Text("✓  $name") else if(dlna.active) Text(stringResource(R.string.aura18_phone)) else {
                                    Text(stringResource(R.string.aura18_pick,name))
                                    SetupAction18(stringResource(R.string.aura18_opensp),strong=true){
                                        val intent=ctx.packageManager.getLaunchIntentForPackage("com.spotify.music")
                                        if(intent!=null) launch(intent) else openDashboard18("spotify:")
                                    }
                                    Text(stringResource(R.string.aura18_tip),style=MaterialTheme.typography.bodySmall,color=ink.copy(alpha=.8f))
                                    if(note.contains("실패") || note.contains("오류") || note.contains("신호가 없")) Text(if(showKo18) note else errorOpen,color=palette.error)
                                }
                            }
                            10 -> AuraPlayerPicker()
                            11 -> Battery18()
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(bottom=14.dp),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically){
                if(page!=0) SetupAction18(stringResource(R.string.back),Modifier.weight(1f,fill=false).widthIn(min=88.dp),enabled=!preparing){previous()}
                else Spacer(Modifier.width(1.dp))
                SetupAction18(actionLabel,Modifier.weight(1f,fill=false).widthIn(min=88.dp),strong=page!=0 || sp || yt,enabled=enabled){
                    when(page){
                        0 -> go(if(yt)9 else if(sp)startSpotify() else 10)
                        9 -> go(if(sp)startSpotify() else 10)
                        1,2 -> go(page+1)
                        3 -> if(signed) go(4) else {
                            waiting=true
                            ConnectAuth.begin(ctx,client)
                        }
                        4 -> go(5)
                        5 -> {
                            DirectCatalog.prefer(useSolo)
                            go(if(useSolo)6 else 10)
                        }
                        6 -> go(16)
                        16 -> {
                            if(!preparing){
                                keyboard?.hide()
                                preparing=true
                                failed=false
                                scope.launch {
                                    try {
                                        if(secret.isNotBlank() && secret!=AppSettings.soloistKey()){
                                            SpotifyDeck.close()
                                            AppSettings.saveSoloistKey(secret)
                                        }
                                        secret=""
                                        NativeMusic.prepareSolo(ctx,manual=true)
                                        NativeMusic.checkOutput176()
                                        go(7)
                                    } catch(e:CancellationException){throw e} catch(e:Exception){
                                        NativeMusic.setupState.value=(e as? ConnectError)?.detail ?: errorOpen
                                        failed=true
                                    } finally {preparing=false}
                                }
                            }
                        }
                        7 -> if(linked) go(10)
                        10 -> go(11)
                        11 -> {
                            if(signed && useSolo && DirectCatalog.enabled.value && !dlna.active)
                                NativeMusic.finishSetup23()
                            finish()
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WebAccount18(session:String){
    val ctx=LocalContext.current
    val korean=androidx.compose.ui.platform.LocalConfiguration.current.locales[0].language=="ko"
    val scope=rememberCoroutineScope()
    var result by remember(session){mutableStateOf(0)}
    val saved=session.isNotBlank()
    if(saved){
        Surface(shape=RoundedCornerShape(14.dp),color=MaterialTheme.colorScheme.onSurface.copy(alpha=.09f),
            contentColor=MaterialTheme.colorScheme.onSurface){
            Column(Modifier.fillMaxWidth().padding(14.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
                Text("✓  "+stringResource(R.string.aura18_session),style=MaterialTheme.typography.titleSmall)
                if(result!=0) Text(when(result){
                    -1 -> stringResource(R.string.aura18_checking)
                    -2 -> stringResource(R.string.aura18_empty)
                    else -> stringResource(R.string.aura18_rows,result)
                },style=MaterialTheme.typography.bodySmall)
            }
        }
    }
    SetupAction18(if(saved) stringResource(R.string.aura18_reconnect) else stringResource(R.string.aura18_weblogin),strong=!saved,enabled=result != -1){
        ctx.startActivity(android.content.Intent(ctx,SpotifyLoginActivity::class.java).putExtra("ko",korean))
    }
    if(saved) SetupAction18(stringResource(R.string.aura18_check),enabled=result != -1){
        result=-1
        scope.launch {
            result=try {
                feedRows176(PersonalFeed.home()).size.takeIf { it>0 } ?: -2
            } catch(e:CancellationException){throw e} catch(_:Exception){-2}
        }
    }
}

@Composable
private fun Battery18(){
    val context=LocalContext.current
    val owner=androidx.lifecycle.compose.LocalLifecycleOwner.current
    fun exempt()=context.getSystemService(android.os.PowerManager::class.java)?.isIgnoringBatteryOptimizations(context.packageName)==true
    var unrestricted by remember {mutableStateOf(exempt())}
    DisposableEffect(owner) {
        val observer=androidx.lifecycle.LifecycleEventObserver { _,event ->
            if(event==androidx.lifecycle.Lifecycle.Event.ON_RESUME) unrestricted=exempt()
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    if(unrestricted) Text("✓  "+stringResource(R.string.aura18_exempt)) else {
        val fallback=stringResource(R.string.aura18_batpath)
        Text(stringResource(R.string.aura18_bathelp))
        SetupAction18(stringResource(R.string.open_battery_settings)){
            runCatching {
                context.startActivity(android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,android.net.Uri.fromParts("package",context.packageName,null)))
            }.onFailure {android.widget.Toast.makeText(context,fallback,1).show()}
        }
    }
}
