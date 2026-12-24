package com.jeiel85.jogakbo.ui

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import com.jeiel85.jogakbo.core.Cloth
import com.jeiel85.jogakbo.core.Sewing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlin.math.sin
import kotlin.random.Random

class MainActivity : ComponentActivity() {
    private lateinit var sound: Sound
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        sound = Sound(this)
        val sp = getSharedPreferences("play", Context.MODE_PRIVATE)
        setContent {
            var number by remember { mutableIntStateOf(sp.getInt("cloth", 1)) }
            var album by rememberSaveable { mutableStateOf(false) }
            var on by remember { mutableStateOf(sp.getBoolean("sound", true)) }
            val sewing = remember(number) { Sewing(Cloth(number), sp.getString("log", "").orEmpty()) }
            val hour = if (album) WEAVES[0] else sewing.cloth.weave
            sound.on = on
            LaunchedEffect(hour) { (if (hour.ground.luminance() < .4f) SystemBarStyle.dark(0) else SystemBarStyle.light(0, 0)).let { enableEdgeToEdge(it, it) } }
            MaterialTheme(lightColorScheme(primary = hour.ink, surface = hour.ground, onSurface = hour.ink)) {
                Box(Modifier.fillMaxSize().background(hour.ground)) {
                    if (album) Album(if (sewing.done) number else number - 1, hour) { album = false }
                    else key(number) {
                        Play(sewing, sound, on, { on = !on; sp.edit { putBoolean("sound", on) } }, { sp.edit { putString("log", it) } }, { album = true }) {
                            sp.edit { putInt("cloth", number + 1); putString("log", "") }; number++
                        }
                    }
                }
            }
        }
    }
    override fun onDestroy() { sound.release(); super.onDestroy() }
}

private val WORDS = listOf("조각조각이 모여 한 장이 됐어요.", "자투리도 버릴 게 없어요.", "한 땀 한 땀, 서두르지 않아도 돼요.", "서로 다른 빛깔이라 더 고와요.", "오늘 하루도 곱게 이어 붙였어요.")

private class Fly(var at: Offset, val speed: Offset, var life: Float, val size: Float, val beat: Float)

@Composable
private fun Play(sewing: Sewing, sound: Sound, soundOn: Boolean, setSound: () -> Unit, save: (String) -> Unit, album: () -> Unit, next: () -> Unit) {
    val cloth = sewing.cloth; val weave = cloth.weave; val n = cloth.patches.size
    val haptic = LocalHapticFeedback.current
    var version by remember { mutableIntStateOf(0) }
    var time by remember { mutableFloatStateOf(0f) }
    var glow by remember { mutableFloatStateOf(if (sewing.done) 1f else 0f) }
    var finished by remember { mutableStateOf(sewing.done) }
    // The patch under the finger, and where its box's corner is on the screen.
    var held by remember { mutableIntStateOf(-1) }
    var heldAt by remember { mutableStateOf(Offset.Zero) }
    val flies = remember { ArrayList<Fly>() }

    fun changed(sewn: Boolean) {
        version++; save(sewing.log)
        if (sewn) { sound.place(sewing.sewn); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) } else sound.tok(.2f)
        if (sewing.done && !finished) { finished = true; sound.bowl(); haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
    }

    BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
        val px = LocalDensity.current.density
        val w = constraints.maxWidth.toFloat(); val h = constraints.maxHeight.toFloat()
        val wide = w > h; val bar = 60 * px; val gap = 20 * px; val split = bar + (h - 2 * bar) * .6f
        val boardArea = if (wide) Rect(gap, bar, w * .55f, h - bar) else Rect(gap, bar + gap / 2, w - gap, split)
        val basket = if (wide) Rect(w * .58f, bar, w - gap, h - bar) else Rect(gap, split + gap / 2, w - gap, h - bar)
        // A split screen can be lower than the bars; cloth and basket are then small, never of no size.
        val c = minOf(boardArea.width / cloth.w, boardArea.height / cloth.h, 110 * px).coerceAtLeast(6 * px)
        val origin = boardArea.center - Offset(cloth.w * c / 2, cloth.h * c / 2)
        // Every patch has its own place in the basket, which stays empty while the patch is on the cloth.
        val cols = when { n <= 4 -> n; n <= 10 -> (n + 1) / 2; else -> (n + 2) / 3 }; val rows = (n + cols - 1) / cols
        val slot = minOf(basket.width / cols, basket.height / rows).coerceAtLeast(4 * px)
        val first = basket.center - Offset(cols * slot / 2, rows * slot / 2)
        val small = slot * .82f / cloth.patches.maxOf { maxOf(it.bw, it.bh) }
        fun cellAt(p: Offset): Int? { val x = floor((p.x - origin.x) / c).toInt(); val y = floor((p.y - origin.y) / c).toInt(); return if (x in 0 until cloth.w && y in 0 until cloth.h) x + y * cloth.w else null }
        fun slotAt(p: Offset): Int? { val x = floor((p.x - first.x) / slot).toInt(); val y = floor((p.y - first.y) / slot).toInt(); return if (x in 0 until cols && y in 0 until rows) (x + y * cols).takeIf { it < n } else null }
        fun onCloth(i: Int) = sewing.where(i)?.let { origin + Offset(it % cloth.w * c, it / cloth.w * c) }
        fun inBasket(i: Int) = cloth.patches[i].let { first + Offset((i % cols + .5f) * slot - it.bw * small / 2, (i / cols + .5f) * slot - it.bh * small / 2) }
        fun under(at: Offset) = ((at.x - origin.x) / c).roundToInt() to ((at.y - origin.y) / c).roundToInt()

        LaunchedEffect(w, h) {
            var last = 0L
            while (true) withFrameNanos { t ->
                val dt = if (last == 0L) 0f else ((t - last) / 1e9f).coerceAtMost(.04f); last = t; time += dt
                glow += ((if (finished) 1f else 0f) - glow) * (dt * 1.6f).coerceAtMost(1f)
                flies.removeAll { f -> f.at += f.speed * dt; f.life -= dt * .14f; f.life <= 0 }
                if (finished && flies.size < 26 && Random.nextFloat() < dt * 5) flies += Fly(Offset(Random.nextFloat() * w, h * (.2f + Random.nextFloat() * .6f)), Offset((Random.nextFloat() - .5f) * 30 * px, -(8 + Random.nextFloat() * 22) * px), 1f, (1.6f + Random.nextFloat() * 2) * px, Random.nextFloat() * 6f)
            }
        }

        val told = when { version < 0 -> ""; finished -> "${cloth.number}번째 보자기, 다 지었어요"; else -> "조각 ${n}장 중 ${sewing.sewn}장을 놓았어요" }
        Canvas(Modifier.fillMaxSize().semantics { contentDescription = told }.pointerInput(w, h) {
            awaitEachGesture {
                val down = awaitFirstDown(); held = -1
                if (finished) return@awaitEachGesture
                down.consume()
                val sewn = cellAt(down.position)?.let { sewing.patchAt(it) }?.takeIf { it >= 0 }
                var grab = Offset.Zero; var far = false
                // A patch in the basket comes up at once, a little above the finger so that it can be seen.
                slotAt(down.position)?.takeIf { sewn == null && sewing.where(it) == null }?.let {
                    grab = cloth.patches[it].let { p -> Offset(p.bw * c / 2, p.bh * c / 2 + c) }; heldAt = down.position - grab; held = it; sound.tok(.12f)
                }
                while (true) {
                    val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                    if (!far && (change.position - down.position).getDistance() > viewConfiguration.touchSlop) {
                        far = true
                        // A sewn patch comes off only when it is pulled, and stays under the finger where it was touched.
                        if (sewn != null) onCloth(sewn)?.let { grab = down.position - it; heldAt = it; if (sewing.lift(sewn)) { held = sewn; changed(false) } }
                    }
                    if (held >= 0) heldAt = change.position - grab
                    change.consume()
                    if (!change.pressed) break
                }
                val i = held; held = -1
                // Only a patch that was really dragged is sewn: one that was just touched goes back where it came from.
                if (i >= 0) { if (far) { val (x, y) = under(heldAt); if (sewing.place(i, x, y)) changed(true) else sound.tok(.2f) } }
                // A tap on a sewn patch sends it back to the basket.
                else if (sewn != null && !far && sewing.lift(sewn)) changed(false)
            }
        }) {
            time; version
            board(cloth, origin, c)
            for ((i, p) in cloth.patches.withIndex()) if (i != held) onCloth(i)?.let { patch(p, it, c) } ?: patch(p, inBasket(i), small)
            if (held >= 0) {
                val (x, y) = under(heldAt); val p = cloth.patches[held]
                if (sewing.fits(held, x, y)) patch(p, origin + Offset(x * c, y * c), c, alpha = .3f)
                patch(p, heldAt, c, lifted = true)
            }
            if (glow > .01f) drawRect(Color(0xFFFFE9B0).copy(alpha = .13f * glow), origin, Size(cloth.w * c, cloth.h * c))
            for (f in flies) { val a = (f.life * 3).coerceAtMost(1f) * (.5f + .5f * sin(time * 4f + f.beat)); drawCircle(Color(0xFFFFD98A).copy(alpha = .25f * a), f.size * 3.2f, f.at); drawCircle(Color(0xFFFFF6DC).copy(alpha = a), f.size, f.at) }
        }
        Row(Modifier.fillMaxWidth().height(60.dp).padding(start = 20.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("${cloth.number}번째 보자기", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = weave.ink)
            Text(weave.name, Modifier.weight(1f).padding(start = 10.dp), color = weave.ink)
            Tool(if (soundOn) Icons.AutoMirrored.Outlined.VolumeUp else Icons.AutoMirrored.Outlined.VolumeOff, if (soundOn) "소리 끄기" else "소리 켜기", weave.ink, setSound)
            Tool(Icons.Outlined.GridView, "지은 보자기 보기", weave.ink, album)
        }
        if (!finished) Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(60.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(if (cloth.number < 3) "조각을 끌어다 빈 천을 채워 주세요" else if (cloth.number < 6) "놓은 조각을 톡 누르면 바구니로 돌아가요" else "", Modifier.weight(1f).padding(start = 4.dp), color = weave.ink)
            Tool(Icons.Outlined.Refresh, "모두 바구니로", weave.ink) { if (sewing.sewn > 0) { sewing.clear(); changed(false) } }
            Tool(Icons.Outlined.Lightbulb, "한 장 놓아 주기", weave.ink) { if (sewing.hint()) changed(true) }
        }
        AnimatedVisibility(finished, Modifier.align(if (wide) Alignment.CenterEnd else Alignment.BottomCenter).fillMaxWidth(if (wide) .42f else 1f), enter = slideInVertically { it / 2 } + fadeIn()) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(24.dp)) {
                Text("조각 ${n}장으로\n보자기를 지었어요", color = weave.ink, fontSize = 30.sp, lineHeight = 40.sp, fontWeight = FontWeight.Bold)
                Text(WORDS[cloth.number % WORDS.size], Modifier.padding(top = 8.dp, bottom = 20.dp), color = weave.ink, fontSize = 16.sp)
                Button(next, Modifier.widthIn(max = 360.dp).fillMaxWidth().height(56.dp), shape = RoundedCornerShape(28.dp), colors = ButtonDefaults.buttonColors(weave.ink, weave.ground)) { Text("다음 보자기로", fontSize = 17.sp, fontWeight = FontWeight.Bold) }
            }
        }
    }
}

@Composable
private fun Tool(icon: ImageVector, name: String, ink: Color, onClick: () -> Unit) = IconButton(onClick) { Icon(icon, name, tint = ink) }

@Composable
private fun Album(done: Int, hour: Weave, back: () -> Unit) {
    BackHandler(onBack = back)
    LazyVerticalGrid(GridCells.Adaptive(150.dp), Modifier.fillMaxSize(), contentPadding = WindowInsets.safeDrawing.add(WindowInsets(16.dp, 0.dp, 16.dp, 24.dp)).asPaddingValues(), verticalArrangement = Arrangement.spacedBy(10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(Modifier.padding(bottom = 8.dp)) {
                IconButton(back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "뒤로", tint = hour.ink) }
                Text(if (done == 0) "아직 지은 보자기가\n없어요" else "곱게 지은 보자기\n${done}장", fontSize = 28.sp, lineHeight = 37.sp, fontWeight = FontWeight.Bold, color = hour.ink)
            }
        }
        items(done) { k ->
            val i = done - k
            // Drawn once and off the main thread, so that scrolling only moves pictures.
            val card by produceState<Pair<Cloth, ImageBitmap>?>(null, i) { value = withContext(Dispatchers.Default) { Cloth(i).let { it to portrait(it) } } }
            val light = card?.first?.weave ?: hour
            Column(Modifier.clip(RoundedCornerShape(20.dp)).background(if (card == null) hour.ink.copy(alpha = .08f) else lerpGround(light))) {
                Canvas(Modifier.fillMaxWidth().aspectRatio(1f).semantics { contentDescription = "${i}번째 보자기" }) {
                    card?.let { drawImage(it.second, dstSize = IntSize(size.width.toInt(), size.height.toInt()), filterQuality = FilterQuality.Medium) }
                }
                Text("${i}번째 · ${light.name}", Modifier.padding(start = 14.dp, bottom = 12.dp), color = if (card == null) hour.ink else light.ink, fontSize = 14.sp)
            }
        }
    }
}

/** A card is a little apart from the page it lies on, also when both have the same light. */
private fun lerpGround(hour: Weave) = androidx.compose.ui.graphics.lerp(hour.ground, hour.ink, .07f)
