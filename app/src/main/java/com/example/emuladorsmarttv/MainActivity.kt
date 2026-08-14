/*
 * CineTV — Aplicación para Smart TV
 * Aplicación Unidad III · Caso de estudio: servicio de entretenimiento en el hogar
 *
 * Contenido de la aplicación:
 *   · Diseño pensado para la resolución del televisor (1920 x 1080, 16:9)
 *   · Navegación entre pantallas con el D-pad del control remoto
 *   · Protector de pantalla que entra solo tras 45 segundos sin actividad
 *   · Nombre y derechos de autor siempre visibles
 *   · Fecha y hora en vivo en la barra superior
 *   · Reproductor de música (audio generado en tiempo real)
 *   · Videojuego original: CINETRIS
 *   · Reproductor de video con controles completos
 *
 * Alumno: Luis Joel Gómez Herrera – 9 A
 * Universidad Tecnológica de Puebla
 */

package com.example.emuladorsmarttv

import android.content.Context
import android.content.ContextWrapper
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Nombre de la aplicación y aviso de derechos, visibles en pantalla. */
const val NOMBRE_APP = "CineTV"
const val DERECHOS = "© 2026 Luis Joel Gómez Herrera · UTP · Todos los derechos reservados"

/** Segundos de inactividad antes de que entre el protector de pantalla. */
private const val SEGUNDOS_PARA_PROTECTOR = 5

/** Secciones de la aplicación; cada una es una pantalla distinta. */
enum class Seccion(val titulo: String, val icono: ImageVector) {
    INICIO("Inicio", Icons.Default.LiveTv),
    VIDEO("Películas", Icons.Default.Videocam),
    MUSICA("Música", Icons.Default.MusicNote),
    JUEGO("Cinetris", Icons.Default.SportsEsports)
}

/**
 * Estado de navegación de la aplicación. Vive fuera de la función composable
 * para que la actividad pueda consultarlo al recibir el botón ATRÁS del
 * control remoto, y a la vez Compose lo observa y redibuja la pantalla.
 */
val seccionActual = mutableStateOf(Seccion.INICIO)
val protectorActual = mutableStateOf(false)

class MainActivity : ComponentActivity() {

    override fun dispatchKeyEvent(evento: KeyEvent): Boolean {
        // dispatchKeyEvent es el primer punto por el que pasan las teclas del
        // control remoto, antes que cualquier vista o que el gesto de retroceso
        // del sistema; por eso el ATRÁS se atiende aquí.
        if (evento.keyCode == KeyEvent.KEYCODE_BACK && evento.action == KeyEvent.ACTION_DOWN) {
            if (protectorActual.value) {          // quita el protector de pantalla
                protectorActual.value = false
                return true
            }
            if (seccionActual.value != Seccion.INICIO) {   // vuelve al catálogo
                seccionActual.value = Seccion.INICIO
                return true
            }
            // En el catálogo ATRÁS no hace nada: la aplicación no se cierra
            // sola. Para salir se usa el botón INICIO del control remoto.
            return true
        }
        return super.dispatchKeyEvent(evento)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                AppCineTV()
            }
        }
    }
}

/* ─────────────────────────────────────────────────────────────────────────
 *  Clima — se consulta a Open-Meteo, sin necesidad de registrarse ni de llave
 * ───────────────────────────────────────────────────────────────────────── */

/** Datos del clima que se muestran en la barra superior. */
data class ClimaTv(val temperatura: Int, val emoji: String, val descripcion: String)

object ClimaApi {
    // Coordenadas de Puebla, México
    private const val URL_CLIMA =
        "https://api.open-meteo.com/v1/forecast?latitude=19.0414&longitude=-98.2063" +
            "&current=temperature_2m,weather_code"

    /** Traduce el código del servicio a un emoji y una descripción. */
    private fun interpretar(codigo: Int): Pair<String, String> = when (codigo) {
        0 -> "☀️" to "Despejado"
        1, 2 -> "🌤️" to "Poco nublado"
        3 -> "☁️" to "Nublado"
        in 45..48 -> "🌫️" to "Neblina"
        in 51..67 -> "🌧️" to "Lluvia"
        in 71..77 -> "❄️" to "Nieve"
        in 80..82 -> "🌦️" to "Chubascos"
        else -> "⛈️" to "Tormenta"
    }

    /** Devuelve el clima actual, o null si no hay conexión. */
    suspend fun obtener(): ClimaTv? = withContext(Dispatchers.IO) {
        try {
            val conexion = (java.net.URL(URL_CLIMA).openConnection()
                as java.net.HttpURLConnection).apply {
                connectTimeout = 10000
                readTimeout = 10000
            }
            val respuesta = conexion.inputStream.bufferedReader().use { it.readText() }
            conexion.disconnect()
            val actual = org.json.JSONObject(respuesta).getJSONObject("current")
            val (emoji, texto) = interpretar(actual.getInt("weather_code"))
            ClimaTv(actual.getDouble("temperature_2m").toInt(), emoji, texto)
        } catch (_: Exception) {
            null
        }
    }
}

/**
 * Localiza la actividad a partir del contexto de Compose. Es necesario
 * recorrer los envoltorios porque LocalContext no siempre es la actividad.
 */
fun Context.buscarActividad(): MainActivity? {
    var contexto = this
    while (contexto is ContextWrapper) {
        if (contexto is MainActivity) return contexto
        contexto = contexto.baseContext
    }
    return null
}

/**
 * Contenedor principal. Administra la navegación entre pantallas y el
 * protector de pantalla, y mantiene visibles el nombre, la fecha y la hora.
 */
@Composable
fun AppCineTV() {
    // La sección y el protector se guardan fuera del composable para que el
    // botón ATRÁS, que atiende la actividad, pueda modificarlos.
    var seccion by seccionActual
    var protectorActivo by protectorActual
    var ultimaActividad by remember { mutableLongStateOf(System.currentTimeMillis()) }

    // Vigila la inactividad: si nadie toca el control, entra el protector.
    LaunchedEffect(protectorActivo) {
        while (!protectorActivo) {
            delay(1000)
            val inactivo = (System.currentTimeMillis() - ultimaActividad) / 1000
            if (inactivo >= SEGUNDOS_PARA_PROTECTOR) protectorActivo = true
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF0D1B2A), Color(0xFF000000))))
            .onPreviewKeyEvent { evento ->
                if (evento.type == KeyEventType.KeyDown) {
                    ultimaActividad = System.currentTimeMillis()
                    // Cualquier tecla quita el protector y no llega a la pantalla
                    if (protectorActivo) {
                        protectorActivo = false
                        return@onPreviewKeyEvent true
                    }
                    // Atajos directos a cada sección con los números del control
                    when (evento.key) {
                        Key.One   -> { seccion = Seccion.INICIO; return@onPreviewKeyEvent true }
                        Key.Two   -> { seccion = Seccion.VIDEO;  return@onPreviewKeyEvent true }
                        Key.Three -> { seccion = Seccion.MUSICA; return@onPreviewKeyEvent true }
                        Key.Four  -> { seccion = Seccion.JUEGO;  return@onPreviewKeyEvent true }
                        else -> {}
                    }
                }
                false
            }
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // La barra superior solo se muestra en el catálogo; las demás
            // pantallas usan todo el alto, como debe ser en un televisor.
            if (seccion == Seccion.INICIO) {
                BarraSuperior(seccion) { seccion = it }
            }

            Box(modifier = Modifier.weight(1f)) {
                when (seccion) {
                    Seccion.INICIO -> CatalogoCineTV()
                    Seccion.VIDEO  -> PantallaVideo { seccion = Seccion.INICIO }
                    Seccion.MUSICA -> PantallaMusica { seccion = Seccion.INICIO }
                    Seccion.JUEGO  -> PantallaCinetris { seccion = Seccion.INICIO }
                }
            }

            if (seccion == Seccion.INICIO) {
                Text(
                    text = DERECHOS,
                    color = Color(0xFF55606E),
                    fontSize = 12.sp,
                    modifier = Modifier.fillMaxWidth().padding(start = 48.dp, bottom = 10.dp)
                )
            }
        }

        if (protectorActivo) ProtectorPantalla()
    }
}

/* ─────────────────────────────────────────────────────────────────────────
 *  Barra superior: nombre de la app, secciones, fecha y hora
 * ───────────────────────────────────────────────────────────────────────── */

@Composable
fun BarraSuperior(actual: Seccion, alCambiar: (Seccion) -> Unit) {
    val fechaHora = relojEnVivo()

    // Clima de Puebla: se consulta al abrir y se refresca cada 15 minutos
    var clima by remember { mutableStateOf<ClimaTv?>(null) }
    LaunchedEffect(Unit) {
        while (true) {
            clima = ClimaApi.obtener()
            delay(15 * 60 * 1000L)
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 40.dp, end = 32.dp, top = 20.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Default.LiveTv, null, tint = Color(0xFFE63946), modifier = Modifier.size(36.dp))
        Spacer(Modifier.width(12.dp))
        Text(NOMBRE_APP, color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold)

        Spacer(Modifier.width(28.dp))

        // Pestañas de navegación; se recorren con el D-pad
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            // "Inicio" no se muestra: el catálogo es la pantalla base y se
            // vuelve a ella con el botón ATRÁS del control.
            Seccion.entries.filter { it != Seccion.INICIO }.forEach { s ->
                PestanaSeccion(seccion = s, activa = s == actual) { alCambiar(s) }
            }
        }

        Spacer(Modifier.weight(1f))

        // Clima actual de Puebla (compacto, para que quepa junto a la hora)
        clima?.let { c ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color(0xFF161E29))
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text(c.emoji, fontSize = 17.sp)
                Column {
                    Text("${c.temperatura}°C", color = Color.White, fontSize = 15.sp,
                        fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                    Text("Puebla · ${c.descripcion}", color = Color(0xFF8D99AE),
                        fontSize = 10.sp, maxLines = 1, softWrap = false)
                }
            }
            Spacer(Modifier.width(16.dp))
        }

        // Fecha y hora en vivo. Se fija maxLines para que no se partan en
        // varias líneas cuando el clima ocupa espacio en la barra.
        Column(horizontalAlignment = Alignment.End) {
            Text(fechaHora.second, color = Color.White, fontSize = 26.sp,
                fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
            Text(fechaHora.first, color = Color(0xFF8D99AE), fontSize = 13.sp,
                maxLines = 1, softWrap = false)
        }
    }
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 48.dp)
            .height(1.dp).background(Color(0xFF1D2430))
    ) {}
}

/** Pestaña enfocable de la barra superior. */
@Composable
private fun PestanaSeccion(seccion: Seccion, activa: Boolean, alPulsar: () -> Unit) {
    var enfocada by remember { mutableStateOf(false) }
    val fondo by animateColorAsState(
        when {
            enfocada -> Color.White
            activa   -> Color(0xFF23303F)
            else     -> Color(0xFF141A22)
        }, label = "fondo"
    )
    val texto = when {
        enfocada -> Color(0xFF0D1B2A)
        activa   -> Color.White
        else     -> Color(0xFF8D99AE)
    }
    val escala by animateFloatAsState(if (enfocada) 1.08f else 1f, label = "escala")

    Row(
        modifier = Modifier
            .scale(escala)
            .clip(RoundedCornerShape(22.dp))
            .background(fondo)
            .onFocusChanged { enfocada = it.isFocused }
            .focusable()
            .onPreviewKeyEvent { e ->
                if (e.type == KeyEventType.KeyDown &&
                    (e.key == Key.Enter || e.key == Key.DirectionCenter || e.key == Key.NumPadEnter)
                ) { alPulsar(); true } else false
            }
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Icon(seccion.icono, null, tint = texto, modifier = Modifier.size(18.dp))
        Text(seccion.titulo, color = texto, fontSize = 16.sp,
            fontWeight = if (activa || enfocada) FontWeight.Bold else FontWeight.Normal)
    }
}

/** Devuelve la fecha larga y la hora, actualizadas cada segundo. */
@Composable
fun relojEnVivo(): Pair<String, String> {
    var valor by remember { mutableStateOf(fechaYHora()) }
    LaunchedEffect(Unit) {
        while (true) { valor = fechaYHora(); delay(1000) }
    }
    return valor
}

private fun fechaYHora(): Pair<String, String> {
    val ahora = Date()
    val fecha = SimpleDateFormat("EEEE d 'de' MMMM", Locale("es", "MX"))
        .format(ahora).replaceFirstChar { it.uppercase() }
    val hora = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(ahora)
    return fecha to hora
}

/* ─────────────────────────────────────────────────────────────────────────
 *  Protector de pantalla
 * ───────────────────────────────────────────────────────────────────────── */

/**
 * Protector de pantalla: fondo negro con la hora, la fecha y el logotipo
 * rebotando por la pantalla, más el aviso de derechos. Se quita con
 * cualquier tecla del control remoto.
 */
@Composable
fun ProtectorPantalla() {
    val (fecha, hora) = relojEnVivo()

    BoxWithConstraints(
        modifier = Modifier.fillMaxSize().background(Color.Black),
        contentAlignment = Alignment.Center
    ) {
        // Límites reales de la pantalla, para que el logotipo rebote dentro
        val limiteX = (maxWidth.value - 150f).coerceAtLeast(10f)
        val limiteY = (maxHeight.value - 60f).coerceAtLeast(10f)

        var x by remember { mutableStateOf(40f) }
        var y by remember { mutableStateOf(30f) }
        var dx by remember { mutableStateOf(1.6f) }
        var dy by remember { mutableStateOf(1.1f) }

        // El logotipo rebota contra los bordes, como los protectores clásicos
        LaunchedEffect(limiteX, limiteY) {
            while (true) {
                delay(30)
                x += dx; y += dy
                if (x <= 0f || x >= limiteX) { dx = -dx; x = x.coerceIn(0f, limiteX) }
                if (y <= 0f || y >= limiteY) { dy = -dy; y = y.coerceIn(0f, limiteY) }
            }
        }
        // Reloj grande al centro
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(hora, color = Color.White, fontSize = 120.sp, fontWeight = FontWeight.Black)
            Text(fecha, color = Color(0xFF8D99AE), fontSize = 24.sp)
            Spacer(Modifier.height(26.dp))
            Text("Pulsa cualquier tecla del control para volver",
                color = Color(0xFF3F4854), fontSize = 15.sp)
        }

        // Logotipo flotante
        Row(
            modifier = Modifier
                .offset(x = x.dp, y = y.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0xFFE63946).copy(alpha = 0.90f))
                .padding(horizontal = 18.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(Icons.Default.LiveTv, null, tint = Color.White, modifier = Modifier.size(24.dp))
            Text(NOMBRE_APP, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Black)
        }

        // Derechos de autor en el protector
        Text(
            DERECHOS,
            color = Color(0xFF2A313C),
            fontSize = 13.sp,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 26.dp)
        )
    }
}

/* ─────────────────────────────────────────────────────────────────────────
 *  Catálogo (pantalla de inicio)
 * ───────────────────────────────────────────────────────────────────────── */

data class Pelicula(
    val titulo: String,
    val genero: String,
    val calificacion: String,
    val color: Color
)

val estrenos = listOf(
    Pelicula("Horizonte Rojo", "Ciencia ficción", "4.8", Color(0xFFB5451B)),
    Pelicula("La Última Cumbre", "Aventura", "4.6", Color(0xFF1B6CA8)),
    Pelicula("Código Nocturno", "Suspenso", "4.7", Color(0xFF3A2E6E)),
    Pelicula("Mar Adentro 2", "Drama", "4.3", Color(0xFF0F7B6C)),
    Pelicula("Velocidad Cero", "Acción", "4.5", Color(0xFF8E2A4E)),
    Pelicula("El Bosque Gris", "Misterio", "4.4", Color(0xFF4A5D23))
)

val populares = listOf(
    Pelicula("Ciudad de Neón", "Acción", "4.9", Color(0xFF6A1FB0)),
    Pelicula("Risas en Familia", "Comedia", "4.2", Color(0xFFB07C1F)),
    Pelicula("Órbita Lunar", "Documental", "4.8", Color(0xFF1F5FB0)),
    Pelicula("El Gran Torneo", "Deportes", "4.1", Color(0xFF1FA83C)),
    Pelicula("Sombras del Ayer", "Terror", "4.6", Color(0xFF5C1F1F)),
    Pelicula("Melodía Infinita", "Musical", "4.4", Color(0xFFB01F6E))
)

@Composable
fun CatalogoCineTV() {
    var seleccionada by remember { mutableStateOf(estrenos.first()) }

    // El foco entra directo a la primera película, para que el control remoto
    // pueda navegar en cuanto se abre el catálogo.
    val primeraTarjeta = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(350)
        runCatching { primeraTarjeta.requestFocus() }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        item { HeroSection(seleccionada) }
        item {
            FilaPeliculas("Estrenos", estrenos, primeraTarjeta) { seleccionada = it }
        }
        item {
            FilaPeliculas("Populares en CineTV", populares) { seleccionada = it }
        }
        item { Spacer(Modifier.height(10.dp)) }
    }
}

@Composable
fun HeroSection(pelicula: Pelicula) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 48.dp, vertical = 8.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(
                Brush.horizontalGradient(
                    listOf(pelicula.color, pelicula.color.copy(alpha = 0.35f))
                )
            )
            .padding(26.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(pelicula.titulo, color = Color.White, fontSize = 38.sp,
                fontWeight = FontWeight.ExtraBold)
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Star, null, tint = Color(0xFFFFD166),
                    modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(6.dp))
                Text("${pelicula.calificacion} · ${pelicula.genero} · 2026",
                    color = Color.White.copy(alpha = 0.9f), fontSize = 17.sp)
            }
        }
        Icon(
            Icons.Default.PlayArrow, "Reproducir", tint = Color.White,
            modifier = Modifier
                .size(60.dp)
                .background(Color.White.copy(alpha = 0.2f), RoundedCornerShape(50))
                .padding(8.dp)
        )
    }
}

@Composable
fun FilaPeliculas(
    titulo: String,
    peliculas: List<Pelicula>,
    focoInicial: FocusRequester? = null,
    alEnfocar: (Pelicula) -> Unit
) {
    Column {
        Text(titulo, color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(start = 48.dp, bottom = 10.dp))
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(20.dp),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 48.dp)
        ) {
            itemsIndexed(peliculas) { indice, pelicula ->
                TarjetaPelicula(
                    pelicula = pelicula,
                    foco = if (indice == 0) focoInicial else null,
                    alEnfocar = alEnfocar
                )
            }
        }
    }
}

@Composable
fun TarjetaPelicula(
    pelicula: Pelicula,
    foco: FocusRequester? = null,
    alEnfocar: (Pelicula) -> Unit
) {
    var enfocada by remember { mutableStateOf(false) }
    val escala by animateFloatAsState(if (enfocada) 1.1f else 1f, label = "escala")
    val borde by animateColorAsState(
        if (enfocada) Color.White else Color.Transparent, label = "borde"
    )

    Column(
        modifier = Modifier
            .width(200.dp)
            .scale(escala)
            .onFocusChanged {
                enfocada = it.isFocused
                if (it.isFocused) alEnfocar(pelicula)
            }
            .let { m -> if (foco != null) m.focusRequester(foco) else m }
            .focusable()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(112.dp)
                .clip(RoundedCornerShape(12.dp))
                .border(3.dp, borde, RoundedCornerShape(12.dp))
                .background(
                    Brush.verticalGradient(
                        listOf(pelicula.color, pelicula.color.copy(alpha = 0.5f))
                    )
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Default.PlayArrow, null,
                tint = Color.White.copy(alpha = if (enfocada) 1f else 0.6f),
                modifier = Modifier.size(40.dp))
        }
        Spacer(Modifier.height(8.dp))
        Text(pelicula.titulo, color = if (enfocada) Color.White else Color(0xFFB9C2CE),
            fontSize = 16.sp, fontWeight = if (enfocada) FontWeight.Bold else FontWeight.Normal)
        Text(pelicula.genero, color = Color(0xFF8D99AE), fontSize = 13.sp)
    }
}
