@file:OptIn(UnstableApi::class, ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)

package com.example.profilearchive

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.net.Uri
import android.view.LayoutInflater
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.ui.PlayerView
import androidx.navigation.NavController
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/** Ícones da barra de status brancos enquanto a tela tem fundo preto. */
@Composable
fun WhiteStatusBarIcons() {
    val view = LocalView.current
    val act = LocalContext.current.findActivity()
    DisposableEffect(Unit) {
        val c = act?.let { WindowCompat.getInsetsController(it.window, view) }
        val was = c?.isAppearanceLightStatusBars ?: false
        c?.isAppearanceLightStatusBars = false
        onDispose { c?.isAppearanceLightStatusBars = was }
    }
}

/**
 * Player configurado para arquivos locais:
 * - decoder fallback: se o decodificador de hardware recusar o arquivo, tenta o próximo em vez de dar erro;
 * - buffers curtos: arquivo local não precisa de 50 s de buffer; começa a tocar em ~250 ms e
 *   os 3 players do feed ocupam bem menos RAM.
 */
fun buildPlayer(ctx: Context, loop: Boolean, gain: GainProcessor? = null, audioFocus: Boolean = true): ExoPlayer {
    val renderers = object : DefaultRenderersFactory(ctx) {
        // ganho de volume (normalização) antes da saída de áudio
        override fun buildAudioSink(context: Context, enableFloatOutput: Boolean, enableAudioTrackPlaybackParams: Boolean): AudioSink? =
            if (gain == null) super.buildAudioSink(context, enableFloatOutput, enableAudioTrackPlaybackParams)
            else DefaultAudioSink.Builder(context)
                .setEnableFloatOutput(false)
                .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                .setAudioProcessors(arrayOf<AudioProcessor>(gain))
                .build()
    }.setEnableDecoderFallback(true)
    val load = DefaultLoadControl.Builder()
        .setBufferDurationsMs(2_000, 15_000, 250, 500)
        .build()
    return ExoPlayer.Builder(ctx, renderers).setLoadControl(load).build().apply {
        repeatMode = if (loop) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
        // audioFocus = false: não tira o foco de outro player do app (ex.: vídeo de carrossel x música do post)
        setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(), audioFocus)
    }
}

@Composable
fun rememberPlayer(loop: Boolean, audioFocus: Boolean = true): ExoPlayer {
    val ctx = LocalContext.current
    val player = remember { buildPlayer(ctx, loop, audioFocus = audioFocus) }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val o = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_PAUSE) player.pause() }
        owner.lifecycle.addObserver(o)
        onDispose { owner.lifecycle.removeObserver(o); player.release() }
    }
    return player
}

internal fun inflatePlayer(c: Context): PlayerView =
    LayoutInflater.from(c).inflate(R.layout.player_texture, null) as PlayerView

// ───────────────────────── Menu ⋮ (Sobre / Excluir) ─────────────────────────

@Composable
fun PostMenu(profile: Profile, post: Post, tint: Color, modifier: Modifier = Modifier, onDelete: (Post) -> Unit) {
    var menu by remember { mutableStateOf(false) }
    var about by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    Box(modifier) {
        IconButton({ menu = true }) { Icon(Icons.Default.MoreVert, "Mais opções", tint = tint) }
        DropdownMenu(menu, { menu = false }) {
            DropdownMenuItem({ Text("Sobre") }, { menu = false; about = true }, leadingIcon = { Icon(Icons.Default.Info, null) })
            DropdownMenuItem({ Text("Excluir") }, { menu = false; confirm = true }, leadingIcon = { Icon(Icons.Default.Delete, null) })
        }
    }
    if (about) AboutSheet(profile, post) { about = false }
    if (confirm) ConfirmDeleteMedia({ onDelete(post); confirm = false }, { confirm = false })
}

@Composable
fun AboutSheet(profile: Profile, post: Post, onDismiss: () -> Unit) {
    val meta by produceState<List<Pair<String, String>>>(emptyList(), post.key) {
        value = withContext(Dispatchers.IO) { loadMeta(profile, post) }
    }
    ModalBottomSheet(onDismiss) {
        Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 24.dp).padding(bottom = 24.dp)) {
            Text("Sobre", style = MaterialTheme.typography.titleLarge)
            meta.forEach { (k, v) ->
                Text(k, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 14.dp))
                Text(v, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

// ───────────────────────── Tela de publicação: escolhe o player por plataforma ─────────────────────────

@Composable
fun PostScreen(key: String, nav: NavController) {
    val ctx = LocalContext.current
    val dao = remember { Db.get(ctx).dao() }
    val scope = rememberCoroutineScope()
    val pid = remember(key) { key.substringBefore(':').toLong() }
    // mesmos dados em cache da tela do perfil: o feed abre já com a lista pronta
    val posts by remember(pid) { ProfileData.posts(ctx, pid) }.collectAsState()
    val profile by remember(pid) { ProfileData.profile(ctx, pid) }.collectAsState()
    val prof = profile
    val list = posts

    val delete: (Post) -> Unit = { p ->
        scope.launch(Dispatchers.IO) { p.deleteFiles(); dao.deletePost(p.key); dao.recount(p.profileId) }
    }

    if (prof == null || list == null) { Box(Modifier.fillMaxSize().background(Color.Black)); return }

    // YouTube abre no player do próprio canal (YouTubeHost); aqui só TikTok e Instagram
    val supported = prof.platform == "tiktok" || prof.platform == "instagram"
    LaunchedEffect(list.isEmpty(), supported) { if (list.isEmpty() || !supported) nav.popBackStack() }
    if (supported && list.isNotEmpty()) FeedPager(prof, list, key, nav, delete)
}
