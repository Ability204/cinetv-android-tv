/*
 * Reproductor de música y reproductor de video de CineTV.
 * Aplicación Unidad III · Caso de estudio CineTV
 *
 * Ambos reproducen archivos reales incluidos en res/raw:
 *   · Música: tres piezas en formato AAC (.m4a) reproducidas con MediaPlayer.
 *   · Video : una película en H.264 (.mp4) reproducida con VideoView.
 *
 * Las piezas y la película se compusieron y renderizaron para este proyecto,
 * de modo que no se usa material con derechos de autor de terceros.
 *
 * Alumno: Luis Joel Gómez Herrera – 9 A
 */

package com.example.emuladorsmarttv

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaPlayer
import android.net.Uri
import android.widget.VideoView
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.random.Random

/* ═════════════════════════════════════════════════════════════════════════
 *  REPRODUCTOR DE MÚSICA — archivos .m4a reales con MediaPlayer
 * ═════════════════════════════════════════════════════════════════════════ */

/** Una pista del catálogo, con el recurso de audio que le corresponde. */
data class Cancion(
    val titulo: String,
    val artista: String,
    val color: Color,
    val recurso: Int
)

val cancionesCineTV = listOf(
    Cancion("Tema de CineTV", "Orquesta CineTV", Color(0xFFE63946), R.raw.tema_cinetv_pcm),
    Cancion("Persecución", "Beat Nocturno", Color(0xFF1F5FB0), R.raw.persecucion_pcm),
    Cancion("Amanecer", "Cuerdas del Mar", Color(0xFF0F7B6C), R.raw.amanecer_pcm)
)

/**
 * Reproductor de audio de la aplicación. Vive fuera de la interfaz para que
 * las recomposiciones de la pantalla no lo destruyan a media canción.
 */
object ReproductorMusica {
    private var pista: AudioTrack? = null
    private var hilo: Thread? = null
    @Volatile private var sonando = false
    @Volatile private var muestrasReproducidas = 0
    private var totalMuestras = 1
    private const val MUESTREO = 44100

    /**
     * Carga y reproduce en bucle un archivo WAV de res/raw usando AudioTrack.
     *
     * Se usa AudioTrack en lugar de MediaPlayer porque en el emulador de
     * Android TV el MediaPlayer se prepara correctamente pero nunca llega a
     * abrir la salida de audio (start() no falla, pero isPlaying queda en
     * false). AudioTrack escribe las muestras directamente y sí suena.
     */
    fun reproducirWav(contexto: android.content.Context, recurso: Int) {
        detener()

        val bytes = contexto.resources.openRawResource(recurso).use { it.readBytes() }
        // Un WAV PCM tiene 44 bytes de cabecera; el resto son las muestras
        val inicioDatos = 44
        totalMuestras = ((bytes.size - inicioDatos) / 2).coerceAtLeast(1)

        val tamanoBuffer = AudioTrack.getMinBufferSize(
            MUESTREO, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(MUESTREO)

        pista = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(MUESTREO)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(tamanoBuffer)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()

        pista?.play()
        sonando = true
        muestrasReproducidas = 0

        // Hilo que va entregando el audio; al terminar vuelve a empezar
        hilo = Thread {
            val trozo = 8192
            while (sonando) {
                var posicion = inicioDatos
                muestrasReproducidas = 0
                while (sonando && posicion < bytes.size) {
                    val cuantos = minOf(trozo, bytes.size - posicion)
                    val escritos = pista?.write(bytes, posicion, cuantos) ?: 0
                    if (escritos <= 0) break
                    posicion += escritos
                    muestrasReproducidas += escritos / 2
                }
            }
        }.also { it.start() }

        android.util.Log.i(
            "CineTV",
            "reproducirWav(): estado=${pista?.playState} muestras=$totalMuestras"
        )
    }

    /** Detiene la reproducción y libera el audio. */
    fun detener() {
        sonando = false
        runCatching { hilo?.join(400) }
        hilo = null
        runCatching { pista?.stop() }
        runCatching { pista?.release() }
        pista = null
        muestrasReproducidas = 0
    }

    fun pausarPista() { runCatching { pista?.pause() } }
    fun continuarPista() { runCatching { pista?.play() } }

    /** Posición actual en milisegundos. */
    fun posicionMs(): Int = (muestrasReproducidas.toLong() * 1000 / MUESTREO).toInt()

    /** Duración total en milisegundos. */
    fun duracionMs(): Int = (totalMuestras.toLong() * 1000 / MUESTREO).toInt().coerceAtLeast(1)

}

/** Pantalla del reproductor de música. */
@Composable
fun PantallaMusica(alSalir: () -> Unit = {}) {
    val contexto = LocalContext.current
    var indice by remember { mutableIntStateOf(0) }
    var reproduciendo by remember { mutableStateOf(false) }
    var posicion by remember { mutableIntStateOf(0) }
    var duracion by remember { mutableIntStateOf(1) }
    val foco = remember { FocusRequester() }
    val cancion = cancionesCineTV[indice]

    // Arranca o cambia la pista cuando el usuario le da reproducir
    LaunchedEffect(indice, reproduciendo) {
        if (reproduciendo) {
            ReproductorMusica.reproducirWav(contexto, cancion.recurso)
            duracion = ReproductorMusica.duracionMs()
        } else {
            ReproductorMusica.detener()
            posicion = 0
        }
    }

    // Al salir de la pantalla se detiene la música
    DisposableEffect(Unit) {
        onDispose { ReproductorMusica.detener() }
    }

    // Refresca la barra de avance
    LaunchedEffect(indice, reproduciendo) {
        while (reproduciendo) {
            posicion = ReproductorMusica.posicionMs()
            duracion = ReproductorMusica.duracionMs()
            delay(200)
        }
    }

    LaunchedEffect(Unit) { foco.requestFocus() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(listOf(cancion.color.copy(alpha = 0.28f), Color(0xFF07090D)))
            )
            .focusRequester(foco)
            .focusable()
            .onPreviewKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (e.key) {
                    Key.DirectionRight, Key.MediaNext, Key.DirectionDown -> {
                        indice = (indice + 1) % cancionesCineTV.size; posicion = 0; true
                    }
                    Key.DirectionLeft, Key.MediaPrevious, Key.DirectionUp -> {
                        indice = (indice - 1 + cancionesCineTV.size) % cancionesCineTV.size
                        posicion = 0; true
                    }
                    Key.Enter, Key.DirectionCenter, Key.NumPadEnter, Key.Spacebar -> {
                        reproduciendo = !reproduciendo; true
                    }
                    Key.Back, Key.Escape -> { reproduciendo = false; alSalir(); true }
                    else -> false
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = 70.dp, vertical = 30.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.width(420.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier.size(230.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(cancion.color, cancion.color.copy(alpha = 0.35f))
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.MusicNote, null, tint = Color.White,
                        modifier = Modifier.size(90.dp))
                }
                Spacer(Modifier.height(22.dp))
                Visualizador(activo = reproduciendo, color = cancion.color)
            }

            Spacer(Modifier.width(50.dp))

            Column(
                modifier = Modifier.weight(1f).fillMaxHeight(),
                verticalArrangement = Arrangement.Center
            ) {
                Text("REPRODUCTOR DE MÚSICA", color = Color(0xFF8D99AE), fontSize = 14.sp,
                    fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
                Spacer(Modifier.height(10.dp))
                Text(cancion.titulo, color = Color.White, fontSize = 40.sp,
                    fontWeight = FontWeight.Black)
                Text(cancion.artista, color = cancion.color, fontSize = 20.sp,
                    fontWeight = FontWeight.Medium)
                Spacer(Modifier.height(6.dp))
                Text("Pista ${indice + 1} de ${cancionesCineTV.size} · archivo AAC en res/raw",
                    color = Color(0xFF8D99AE), fontSize = 14.sp)

                Spacer(Modifier.height(18.dp))
                // Barra de avance con la posición real del reproductor
                Box(
                    modifier = Modifier.fillMaxWidth(0.86f).height(8.dp)
                        .clip(RoundedCornerShape(4.dp)).background(Color(0xFF232936))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth((posicion.toFloat() / duracion).coerceIn(0f, 1f))
                            .fillMaxHeight().background(cancion.color)
                    )
                }
                Spacer(Modifier.height(6.dp))
                Row(modifier = Modifier.fillMaxWidth(0.86f),
                    horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(tiempoMinSeg(posicion), color = Color(0xFFB9C2CE), fontSize = 13.sp)
                    Text(tiempoMinSeg(duracion), color = Color(0xFFB9C2CE), fontSize = 13.sp)
                }

                Spacer(Modifier.height(18.dp))
                Row(verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                    BotonRedondoTv(Icons.Default.SkipPrevious, 52)
                    BotonRedondoTv(
                        if (reproduciendo) Icons.Default.Pause else Icons.Default.PlayArrow,
                        76, cancion.color, Color.White
                    )
                    BotonRedondoTv(Icons.Default.SkipNext, 52)
                }
                Spacer(Modifier.height(14.dp))
                Text("◀ ▶ cambiar de canción     CENTRO reproducir o pausar     ATRÁS salir",
                    color = Color(0xFF6B7280), fontSize = 13.sp)

                Spacer(Modifier.height(20.dp))
                cancionesCineTV.forEachIndexed { i, c ->
                    val activa = i == indice
                    Row(
                        modifier = Modifier.fillMaxWidth(0.86f)
                            .padding(vertical = 3.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .background(if (activa) Color.White.copy(alpha = 0.10f) else Color.Transparent)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(modifier = Modifier.size(9.dp).clip(CircleShape)
                            .background(if (activa) c.color else Color(0xFF3A4150)))
                        Spacer(Modifier.width(12.dp))
                        Text(c.titulo, color = if (activa) Color.White else Color(0xFF8D99AE),
                            fontSize = 15.sp,
                            fontWeight = if (activa) FontWeight.Bold else FontWeight.Normal)
                        Spacer(Modifier.weight(1f))
                        Text(c.artista, color = Color(0xFF6B7280), fontSize = 13.sp)
                    }
                }
            }
        }
    }
}

/** Convierte milisegundos a m:ss. */
private fun tiempoMinSeg(ms: Int): String {
    val s = ms / 1000
    return "%d:%02d".format(s / 60, s % 60)
}

/** Barras que suben y bajan mientras suena la música. */
@Composable
private fun Visualizador(activo: Boolean, color: Color) {
    val transicion = rememberInfiniteTransition(label = "vis")
    val fase by transicion.animateFloat(
        initialValue = 0f, targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(1100, easing = LinearEasing), RepeatMode.Restart),
        label = "fase"
    )
    val semillas = remember { List(28) { Random.nextDouble(0.4, 1.6) } }

    Canvas(modifier = Modifier.fillMaxWidth().height(90.dp)) {
        val ancho = size.width / semillas.size
        semillas.forEachIndexed { i, s ->
            val altura = if (activo)
                (abs(sin(fase * s + i * 0.45)) * 0.85 + 0.15) * size.height
            else size.height * 0.06
            drawRoundRect(
                color = color.copy(alpha = if (activo) 0.92f else 0.30f),
                topLeft = Offset(i * ancho + ancho * 0.18f, (size.height - altura).toFloat()),
                size = Size(ancho * 0.64f, altura.toFloat()),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(ancho * 0.3f)
            )
        }
    }
}

/** Botón circular de los controles de reproducción. */
@Composable
private fun BotonRedondoTv(
    icono: androidx.compose.ui.graphics.vector.ImageVector,
    tamano: Int,
    fondo: Color = Color(0xFF1C2029),
    tinte: Color = Color(0xFFB9C2CE)
) {
    Box(
        modifier = Modifier.size(tamano.dp).clip(CircleShape).background(fondo),
        contentAlignment = Alignment.Center
    ) {
        Icon(icono, null, tint = tinte, modifier = Modifier.size((tamano * 0.5).dp))
    }
}

/* ═════════════════════════════════════════════════════════════════════════
 *  REPRODUCTOR DE VIDEO — archivos .mp4 reales con VideoView
 * ═════════════════════════════════════════════════════════════════════════ */

/** Una película del catálogo, con el archivo de video que le corresponde. */
data class Pelicula2(
    val titulo: String,
    val datos: String,
    val recurso: Int
)

val peliculasCineTV = listOf(
    Pelicula2("Mar Adentro 2", "Drama · 2026 · amanecer en el mar", R.raw.pelicula_cinetv),
    Pelicula2("Ciudad de Neón", "Acción · 2026 · noche lluviosa", R.raw.pelicula_neon)
)

/**
 * Reproduce la película "Mar Adentro 2" (res/raw/pelicula_cinetv.mp4) con un
 * VideoView, y superpone los controles manejados con el D-pad.
 */
@Composable
fun PantallaVideo(alSalir: () -> Unit = {}) {
    val contexto = LocalContext.current
    var reproductor by remember { mutableStateOf<VideoView?>(null) }
    var reproduciendo by remember { mutableStateOf(true) }
    var posicion by remember { mutableIntStateOf(0) }
    var duracion by remember { mutableIntStateOf(1) }
    var mostrarControles by remember { mutableStateOf(true) }
    var indicePelicula by remember { mutableIntStateOf(0) }
    val pelicula = peliculasCineTV[indicePelicula]
    val foco = remember { FocusRequester() }

    // Al cambiar de película se carga el otro archivo en el mismo reproductor
    LaunchedEffect(indicePelicula, reproductor) {
        reproductor?.let { vista ->
            runCatching {
                vista.setVideoURI(
                    Uri.parse("android.resource://${contexto.packageName}/${pelicula.recurso}")
                )
                vista.start()
                reproduciendo = true
                posicion = 0
            }
        }
    }

    // Sigue la posición real del video
    LaunchedEffect(reproductor, reproduciendo) {
        while (true) {
            reproductor?.let {
                posicion = runCatching { it.currentPosition }.getOrDefault(0)
                duracion = runCatching { it.duration }.getOrDefault(1).coerceAtLeast(1)
            }
            delay(300)
        }
    }
    // Los controles se ocultan solos
    LaunchedEffect(mostrarControles) {
        if (mostrarControles) { delay(4500); mostrarControles = false }
    }
    // Tras crear el VideoView hay que devolver el foco a Compose, o el
    // control remoto deja de responder en esta pantalla.
    LaunchedEffect(reproductor) {
        foco.requestFocus()
        delay(400)
        foco.requestFocus()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(foco)
            .focusable()
            .onPreviewKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                mostrarControles = true
                when (e.key) {
                    Key.Enter, Key.DirectionCenter, Key.NumPadEnter, Key.Spacebar -> {
                        reproductor?.let {
                            if (it.isPlaying) { it.pause(); reproduciendo = false }
                            else { it.start(); reproduciendo = true }
                        }
                        true
                    }
                    Key.DirectionRight, Key.MediaFastForward -> {
                        reproductor?.seekTo((posicion + 10_000).coerceAtMost(duracion - 500)); true
                    }
                    Key.DirectionLeft, Key.MediaRewind -> {
                        reproductor?.seekTo((posicion - 10_000).coerceAtLeast(0)); true
                    }
                    // Arriba y abajo cambian de película
                    Key.DirectionUp, Key.DirectionDown, Key.MediaNext -> {
                        indicePelicula = (indicePelicula + 1) % peliculasCineTV.size
                        true
                    }
                    // Al salir solo se pausa: llamar stopPlayback aquí dejaba el
                    // reproductor a medio cerrar y la pantalla se quedaba trabada.
                    Key.Back, Key.Escape -> {
                        runCatching { reproductor?.pause() }
                        alSalir()
                        true
                    }
                    else -> false
                }
            },
        contentAlignment = Alignment.Center
    ) {
        // El VideoView de Android reproduce el archivo mp4 incluido en la app.
        // onRelease libera la vista al salir de la pantalla, para que el
        // reproductor no quede ocupando la salida de video.
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            onRelease = { vista -> runCatching { vista.stopPlayback() } },
            factory = { ctx ->
                VideoView(ctx).apply {
                    // El VideoView no debe tomar el foco: si lo hace, se queda con
                    // las teclas del control y dejan de funcionar los controles y
                    // el botón ATRÁS de la aplicación.
                    isFocusable = false
                    isFocusableInTouchMode = false
                    setOnPreparedListener { mp ->
                        mp.isLooping = true
                        duracion = duration.coerceAtLeast(1)
                        start()
                    }
                    reproductor = this
                }
            }
        )

        if (mostrarControles) {
            Column(
                modifier = Modifier.fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Black.copy(alpha = 0.55f), Color.Transparent,
                                   Color.Black.copy(alpha = 0.78f))
                        )
                    )
                    .padding(horizontal = 70.dp, vertical = 36.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text("REPRODUCTOR DE VIDEO", color = Color(0xFF8D99AE), fontSize = 13.sp,
                        fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
                    Text(pelicula.titulo, color = Color.White, fontSize = 38.sp,
                        fontWeight = FontWeight.Black)
                    Text(
                        "${pelicula.datos}  ·  película ${indicePelicula + 1} de " +
                            "${peliculasCineTV.size}",
                        color = Color(0xFFB9C2CE), fontSize = 16.sp
                    )
                }

                Column {
                    Box(
                        modifier = Modifier.fillMaxWidth().height(8.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(Color.White.copy(alpha = 0.22f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth((posicion.toFloat() / duracion).coerceIn(0f, 1f))
                                .fillMaxHeight()
                                .background(Color(0xFFE63946))
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(tiempoMinSeg(posicion), color = Color.White, fontSize = 16.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(24.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            BotonRedondoTv(Icons.Default.Replay10, 54)
                            BotonRedondoTv(
                                if (reproduciendo) Icons.Default.Pause else Icons.Default.PlayArrow,
                                74, Color(0xFFE63946), Color.White
                            )
                            BotonRedondoTv(Icons.Default.Forward10, 54)
                        }
                        Text(tiempoMinSeg(duracion), color = Color.White, fontSize = 16.sp)
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("CENTRO pausar   ◀ ▶ ±10 s   ▲ ▼ cambiar de película   ATRÁS salir",
                        color = Color(0xFF9AA3AF), fontSize = 13.sp, textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth())
                }
            }
        }
    }
}
