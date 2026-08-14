/*
 * CINETRIS — videojuego original para Smart TV
 * Aplicación Unidad III · Caso de estudio CineTV
 *
 * Es un juego de piezas que caen, pero con tres mecánicas propias que lo
 * separan del Tetris clásico:
 *
 *   1. CLAQUETA (bomba): cada 4 líneas completadas aparece una pieza especial
 *      de una sola celda que, al aterrizar, revienta todo en un radio de 3x3.
 *   2. ESCENA COMPLETA: completar 2 o más líneas de una sola vez otorga un
 *      bono de "escena" y multiplica los puntos.
 *   3. ROLLO DE PELÍCULA: la barra lateral muestra la película que se está
 *      "filmando"; cada 10 líneas se termina una película y sube el nivel.
 *
 * Se maneja por completo con el D-pad del control remoto:
 *   ← →  mover      ↑  rotar      ↓  bajar rápido
 *   ENTER/CENTRO  soltar de golpe        MENÚ/BACK  pausar
 *
 * Alumno: Luis Joel Gómez Herrera – 9 A
 */

package com.example.emuladorsmarttv

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.Text
import kotlinx.coroutines.delay
import kotlin.random.Random

/* ─────────────────────────────────────────────────────────────────────────
 *  Modelo del juego
 * ───────────────────────────────────────────────────────────────────────── */

/** Ancho del tablero en celdas. */
private const val COLS = 10

/** Alto del tablero en celdas. */
private const val FILAS = 20

/** Cada cuántas líneas aparece la pieza claqueta (bomba). */
private const val LINEAS_POR_CLAQUETA = 4

/** Cada cuántas líneas se termina una "película" y sube el nivel. */
private const val LINEAS_POR_PELICULA = 10

/** Nombres de las películas que se van "filmando" conforme se avanza. */
private val peliculasEnRodaje = listOf(
    "Horizonte Rojo", "La Última Cumbre", "Código Nocturno",
    "Mar Adentro 2", "Ciudad de Neón", "Órbita Lunar"
)

/**
 * Una pieza del juego.
 *
 * @param celdas posiciones (fila, columna) ocupadas, relativas al pivote.
 * @param color  color con el que se dibuja.
 * @param esClaqueta true si es la pieza especial que explota al aterrizar.
 */
private data class Pieza(
    val celdas: List<Pair<Int, Int>>,
    val color: Color,
    val esClaqueta: Boolean = false
) {
    /** Devuelve la pieza girada 90° a la derecha. */
    fun rotada(): Pieza =
        if (esClaqueta) this
        else copy(celdas = celdas.map { (f, c) -> c to -f })

    /** Desplaza la pieza tantas filas y columnas. */
    fun movida(df: Int, dc: Int): Pieza =
        copy(celdas = celdas.map { (f, c) -> (f + df) to (c + dc) })
}

// Las siete piezas clásicas, con la paleta de CineTV.
private val piezasBase = listOf(
    // I
    Pieza(listOf(0 to -1, 0 to 0, 0 to 1, 0 to 2), Color(0xFF29C7D6)),
    // O
    Pieza(listOf(0 to 0, 0 to 1, 1 to 0, 1 to 1), Color(0xFFF2C744)),
    // T
    Pieza(listOf(0 to -1, 0 to 0, 0 to 1, 1 to 0), Color(0xFFB05CE6)),
    // S
    Pieza(listOf(0 to 0, 0 to 1, 1 to -1, 1 to 0), Color(0xFF4FD177)),
    // Z
    Pieza(listOf(0 to -1, 0 to 0, 1 to 0, 1 to 1), Color(0xFFE8544A)),
    // J
    Pieza(listOf(0 to -1, 1 to -1, 1 to 0, 1 to 1), Color(0xFF4A7BE8)),
    // L
    Pieza(listOf(0 to 1, 1 to -1, 1 to 0, 1 to 1), Color(0xFFE88C36))
)

/** Pieza especial: una sola celda que explota en un área de 3x3. */
private val piezaClaqueta = Pieza(listOf(0 to 0), Color(0xFFFFFFFF), esClaqueta = true)

/* ─────────────────────────────────────────────────────────────────────────
 *  Pantalla del juego
 * ───────────────────────────────────────────────────────────────────────── */

@Composable
fun PantallaCinetris(alSalir: () -> Unit = {}) {
    // Tablero: null = celda vacía; un color = celda ocupada.
    // Se guarda como estado inmutable: cada jugada crea un tablero nuevo, así
    // Compose siempre detecta el cambio y vuelve a dibujar.
    var tablero by remember {
        mutableStateOf(List(FILAS) { List<Color?>(COLS) { null } })
    }

    var actual      by remember { mutableStateOf(nuevaPieza(false)) }
    var siguiente   by remember { mutableStateOf(nuevaPieza(false)) }
    var filaPieza   by remember { mutableIntStateOf(0) }
    var colPieza    by remember { mutableIntStateOf(COLS / 2) }

    var puntos      by remember { mutableIntStateOf(0) }
    var lineas      by remember { mutableIntStateOf(0) }
    var nivel       by remember { mutableIntStateOf(1) }
    var pausado     by remember { mutableStateOf(false) }
    var fin         by remember { mutableStateOf(false) }
    var aviso       by remember { mutableStateOf("") }       // "¡ESCENA COMPLETA!" etc.
    var lineasParaClaqueta by remember { mutableIntStateOf(LINEAS_POR_CLAQUETA) }

    val foco = remember { FocusRequester() }

    /** ¿La pieza cabe en esa posición del tablero? */
    fun cabe(p: Pieza, f: Int, c: Int): Boolean = p.celdas.all { (df, dc) ->
        val ff = f + df
        val cc = c + dc
        cc in 0 until COLS && ff < FILAS && (ff < 0 || tablero[ff][cc] == null)
    }

    /**
     * Fija la pieza en el tablero, resuelve la explosión de la claqueta,
     * borra las líneas completas y saca la pieza siguiente.
     */
    fun asentar() {
        // Copia editable del tablero
        val nuevo = tablero.map { it.toMutableList() }.toMutableList()

        if (actual.esClaqueta) {
            // La claqueta revienta todo en un área de 3x3
            for (ff in (filaPieza - 1)..(filaPieza + 1))
                for (cc in (colPieza - 1)..(colPieza + 1))
                    if (ff in 0 until FILAS && cc in 0 until COLS) nuevo[ff][cc] = null
            puntos += 120
            aviso = "¡CLAQUETA!"
        } else {
            actual.celdas.forEach { (df, dc) ->
                val ff = filaPieza + df
                val cc = colPieza + dc
                if (ff in 0 until FILAS && cc in 0 until COLS) nuevo[ff][cc] = actual.color
            }
        }

        // Las filas llenas desaparecen y las de arriba bajan
        val restantes = nuevo.filterNot { fila -> fila.all { it != null } }
        val borradas = FILAS - restantes.size
        if (borradas > 0) {
            puntos += when (borradas) {
                1 -> 100 * nivel
                2 -> 300 * nivel
                3 -> 600 * nivel
                else -> 1200 * nivel
            }
            if (borradas >= 2)
                aviso = if (borradas >= 4) "¡PELÍCULA ÉPICA!" else "¡ESCENA COMPLETA! x$borradas"
            lineas += borradas
            lineasParaClaqueta -= borradas
            nivel = 1 + lineas / LINEAS_POR_PELICULA
        }
        tablero = List(borradas) { List<Color?>(COLS) { null } } + restantes.map { it.toList() }

        // La siguiente pieza es la claqueta si ya tocan suficientes líneas
        val tocaClaqueta = lineasParaClaqueta <= 0
        if (tocaClaqueta) lineasParaClaqueta = LINEAS_POR_CLAQUETA

        actual = siguiente
        siguiente = nuevaPieza(tocaClaqueta)
        filaPieza = 0
        colPieza = COLS / 2
        if (!cabe(actual, filaPieza, colPieza)) fin = true
    }

    /** Intenta bajar la pieza una fila; si no puede, la asienta. */
    fun bajar() {
        if (cabe(actual, filaPieza + 1, colPieza)) filaPieza++
        else asentar()
    }

    // Caída automática: se acelera con el nivel
    LaunchedEffect(nivel, pausado, fin) {
        while (!pausado && !fin) {
            delay((620L - (nivel - 1) * 55L).coerceAtLeast(120L))
            bajar()
        }
    }

    // El aviso ("¡ESCENA COMPLETA!") se borra solo
    LaunchedEffect(aviso) {
        if (aviso.isNotEmpty()) { delay(1400); aviso = "" }
    }

    LaunchedEffect(Unit) { foco.requestFocus() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF07090D))
            .focusRequester(foco)
            .focusable()
            .onPreviewKeyEvent { evento ->
                if (evento.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (evento.key) {
                    Key.DirectionLeft -> {
                        if (!pausado && !fin && cabe(actual, filaPieza, colPieza - 1)) colPieza--
                        true
                    }
                    Key.DirectionRight -> {
                        if (!pausado && !fin && cabe(actual, filaPieza, colPieza + 1)) colPieza++
                        true
                    }
                    Key.DirectionDown -> {
                        if (!pausado && !fin) { bajar(); puntos += 1 }
                        true
                    }
                    Key.DirectionUp -> {
                        if (!pausado && !fin) {
                            val girada = actual.rotada()
                            // "Patada": si al girar choca, se intenta a un lado
                            val desplazamientos = listOf(0, -1, 1, -2, 2)
                            for (d in desplazamientos) {
                                if (cabe(girada, filaPieza, colPieza + d)) {
                                    actual = girada; colPieza += d; break
                                }
                            }
                        }
                        true
                    }
                    Key.Enter, Key.DirectionCenter, Key.NumPadEnter -> {
                        if (fin) {
                            // Reiniciar la partida
                            tablero = List(FILAS) { List<Color?>(COLS) { null } }
                            puntos = 0; lineas = 0; nivel = 1; fin = false
                            lineasParaClaqueta = LINEAS_POR_CLAQUETA
                            actual = nuevaPieza(false); siguiente = nuevaPieza(false)
                            filaPieza = 0; colPieza = COLS / 2
                        } else if (!pausado) {
                            // Soltar de golpe
                            var caidas = 0
                            while (cabe(actual, filaPieza + 1, colPieza)) { filaPieza++; caidas++ }
                            puntos += caidas * 2
                            asentar()
                        }
                        true
                    }
                    Key.Menu, Key.Spacebar -> { if (!fin) pausado = !pausado; true }
                    Key.Back, Key.Escape -> { alSalir(); true }
                    else -> false
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = 60.dp, vertical = 24.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            // ── Panel izquierdo: identidad y controles ───────────────────
            Column(
                modifier = Modifier.width(300.dp).fillMaxHeight(),
                verticalArrangement = Arrangement.Center
            ) {
                Text("CINETRIS", color = Color(0xFFD3F250), fontSize = 44.sp,
                    fontWeight = FontWeight.Black, letterSpacing = 3.sp)
                Text("Videojuego original de CineTV", color = Color(0xFF8D99AE), fontSize = 15.sp)
                Spacer(Modifier.height(26.dp))

                Marcador("PUNTOS", "$puntos", Color.White, 34)
                Spacer(Modifier.height(12.dp))
                Row {
                    Marcador("LÍNEAS", "$lineas", Color(0xFF29C7D6), 24)
                    Spacer(Modifier.width(28.dp))
                    Marcador("NIVEL", "$nivel", Color(0xFFF2C744), 24)
                }
                Spacer(Modifier.height(20.dp))
                Text("RODANDO AHORA", color = Color(0xFF6B7280), fontSize = 12.sp,
                    fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                Text(peliculasEnRodaje[(lineas / LINEAS_POR_PELICULA) % peliculasEnRodaje.size],
                    color = Color(0xFFD3F250), fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Text("Claqueta en $lineasParaClaqueta línea(s)", color = Color(0xFF8D99AE), fontSize = 13.sp)

                Spacer(Modifier.height(26.dp))
                Text("CONTROL REMOTO", color = Color(0xFF6B7280), fontSize = 12.sp,
                    fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                Text("◀ ▶  mover     ▲  girar     ▼  bajar", color = Color(0xFFB9C2CE), fontSize = 13.sp)
                Text("CENTRO  soltar de golpe", color = Color(0xFFB9C2CE), fontSize = 13.sp)
                Text("MENÚ  pausa     ATRÁS  salir", color = Color(0xFFB9C2CE), fontSize = 13.sp)
            }

            Spacer(Modifier.width(40.dp))

            // ── Tablero ──────────────────────────────────────────────────
            TableroCinetris(
                tablero = tablero,
                pieza = actual,
                filaPieza = filaPieza,
                colPieza = colPieza,
                puedeBajar = { f, c -> cabe(actual, f, c) },
            )

            Spacer(Modifier.width(40.dp))

            // ── Panel derecho: siguiente pieza y estado ──────────────────
            Column(
                modifier = Modifier.width(260.dp).fillMaxHeight(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("SIGUIENTE", color = Color(0xFF6B7280), fontSize = 13.sp,
                    fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                Spacer(Modifier.height(10.dp))
                Box(
                    modifier = Modifier.size(150.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF11151C))
                        .border(1.dp, Color(0xFF232936), RoundedCornerShape(14.dp)),
                    contentAlignment = Alignment.Center
                ) { VistaPieza(siguiente) }

                Spacer(Modifier.height(26.dp))
                if (siguiente.esClaqueta) {
                    Text("🎬 ¡CLAQUETA!", color = Color.White, fontSize = 18.sp,
                        fontWeight = FontWeight.Black, textAlign = TextAlign.Center)
                    Text("Explota un área de 3x3", color = Color(0xFF8D99AE), fontSize = 12.sp,
                        textAlign = TextAlign.Center)
                }
                if (aviso.isNotEmpty()) {
                    Spacer(Modifier.height(16.dp))
                    Text(aviso, color = Color(0xFFD3F250), fontSize = 20.sp,
                        fontWeight = FontWeight.Black, textAlign = TextAlign.Center)
                }
            }
        }

        // ── Capas de pausa y fin de partida ──────────────────────────────
        if (pausado) CapaMensaje("PAUSA", "Pulsa MENÚ para continuar")
        if (fin) CapaMensaje("FIN DE LA FUNCIÓN", "$puntos puntos · $lineas líneas\nPulsa CENTRO para volver a jugar")
    }
}

/** Genera una pieza nueva: la claqueta especial o una de las siete clásicas. */
private fun nuevaPieza(claqueta: Boolean): Pieza =
    if (claqueta) piezaClaqueta else piezasBase[Random.nextInt(piezasBase.size)]

/** Marcador con su etiqueta, usado en el panel lateral. */
@Composable
private fun Marcador(etiqueta: String, valor: String, color: Color, tamano: Int) {
    Column {
        Text(etiqueta, color = Color(0xFF6B7280), fontSize = 12.sp,
            fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
        Text(valor, color = color, fontSize = tamano.sp, fontWeight = FontWeight.Black)
    }
}

/** Dibuja el tablero, la pieza que cae y su sombra guía. */
@Composable
private fun TableroCinetris(
    tablero: List<List<Color?>>,
    pieza: Pieza,
    filaPieza: Int,
    colPieza: Int,
    puedeBajar: (Int, Int) -> Boolean,
) {
    val alto = 660.dp
    val ancho = alto * COLS / FILAS

    Box(
        modifier = Modifier
            .width(ancho).height(alto)
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF0C1017))
            .border(2.dp, Color(0xFF232936), RoundedCornerShape(10.dp))
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val celda = size.width / COLS

            // Cuadrícula de fondo
            for (f in 0..FILAS) drawLine(Color(0xFF161B24),
                Offset(0f, f * celda), Offset(size.width, f * celda), 1f)
            for (c in 0..COLS) drawLine(Color(0xFF161B24),
                Offset(c * celda, 0f), Offset(c * celda, size.height), 1f)

            fun bloque(f: Int, c: Int, color: Color, alfa: Float = 1f) {
                if (f < 0) return
                val margen = celda * 0.06f
                drawRoundRect(
                    color = color.copy(alpha = alfa),
                    topLeft = Offset(c * celda + margen, f * celda + margen),
                    size = Size(celda - margen * 2, celda - margen * 2),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(celda * 0.18f)
                )
            }

            // Piezas ya asentadas
            for (f in 0 until FILAS) for (c in 0 until COLS) {
                tablero[f][c]?.let { bloque(f, c, it) }
            }

            // Sombra: dónde caería la pieza
            var fSombra = filaPieza
            while (puedeBajar(fSombra + 1, colPieza)) fSombra++
            pieza.celdas.forEach { (df, dc) -> bloque(fSombra + df, colPieza + dc, pieza.color, 0.22f) }

            // Pieza en movimiento
            pieza.celdas.forEach { (df, dc) -> bloque(filaPieza + df, colPieza + dc, pieza.color) }
        }
    }
}

/** Vista pequeña de la pieza siguiente. */
@Composable
private fun VistaPieza(pieza: Pieza) {
    Canvas(modifier = Modifier.size(110.dp)) {
        val celda = size.width / 5
        val filas = pieza.celdas.map { it.first }
        val cols  = pieza.celdas.map { it.second }
        val despF = (filas.minOrNull() ?: 0)
        val despC = (cols.minOrNull() ?: 0)
        val altoP = (filas.maxOrNull() ?: 0) - despF + 1
        val anchoP = (cols.maxOrNull() ?: 0) - despC + 1
        val offX = (5 - anchoP) / 2f
        val offY = (5 - altoP) / 2f

        pieza.celdas.forEach { (f, c) ->
            val margen = celda * 0.07f
            drawRoundRect(
                color = pieza.color,
                topLeft = Offset((c - despC + offX) * celda + margen, (f - despF + offY) * celda + margen),
                size = Size(celda - margen * 2, celda - margen * 2),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(celda * 0.18f)
            )
        }
    }
}

/** Capa oscura con un mensaje grande (pausa o fin de partida). */
@Composable
private fun CapaMensaje(titulo: String, detalle: String) {
    val alfa by animateFloatAsState(0.86f, tween(220), label = "alfa")
    Box(
        modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = alfa)),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(titulo, color = Color(0xFFD3F250), fontSize = 54.sp, fontWeight = FontWeight.Black)
            Spacer(Modifier.height(14.dp))
            Text(detalle, color = Color(0xFFB9C2CE), fontSize = 20.sp, textAlign = TextAlign.Center)
        }
    }
}
