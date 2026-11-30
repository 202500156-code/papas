package com.example.myapplication

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.ParagraphStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.myapplication.ui.theme.LocalReadwoodColors
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

// ============================================================================
// MOTOR DE FORMATO ENRIQUECIDO POR SELECCIÓN / CURSOR Y PÁRRAFOS (ESTILO WORD)
// ============================================================================

private data class CharFormat(
    val bold: Boolean = false,
    val italic: Boolean = false,
    val colorHex: String = "AUTO",
    val fontSizeSp: Int = 16
)

private data class ImagenCapituloItem(
    val id: String = UUID.randomUUID().toString(),
    val base64: String,
    val alturaDp: Int = 220
)

private data class DocumentoCapituloEditado(
    val textoPlano: String,
    val charFormats: List<CharFormat>,
    val paraAligns: List<String>,
    val fontSizeSp: Int,
    val imagenes: List<ImagenCapituloItem>
)

private fun obtenerRangosParrafos(texto: String): List<IntRange> {
    val rangos = mutableListOf<IntRange>()
    var inicio = 0
    for (i in texto.indices) {
        if (texto[i] == '\n') {
            rangos.add(inicio until i)
            inicio = i + 1
        }
    }
    rangos.add(inicio..texto.length)
    return rangos
}

private fun indiceParrafoEnCursor(texto: String, cursor: Int): Int {
    val pos = cursor.coerceIn(0, texto.length)
    var count = 0
    for (i in 0 until pos) {
        if (texto[i] == '\n') count++
    }
    return count
}

private fun sincronizarListaParrafos(texto: String, actual: List<String>, defaultAlign: String = "L"): List<String> {
    val totalParrafos = texto.count { it == '\n' } + 1
    if (actual.size == totalParrafos) return actual
    return List(totalParrafos) { idx -> actual.getOrElse(idx) { actual.lastOrNull() ?: defaultAlign } }
}

private fun parsearContenidoParaEditor(raw: String): DocumentoCapituloEditado {
    var cuerpo = raw
    var defaultSizeSp = 16
    var defaultAlign = "L"
    var defaultBold = false
    var defaultItalic = false
    var defaultColor = "AUTO"

    val regexStyle = Regex("""^\[STYLE:(\d+):([LCRJ]):(AUTO|#[0-9A-Fa-f]{6}):([01]):([01])\]\n?""")
    val matchLegacy = regexStyle.find(cuerpo)
    if (matchLegacy != null) {
        defaultSizeSp = (matchLegacy.groupValues[1].toIntOrNull() ?: 16).coerceIn(12, 28)
        defaultAlign = matchLegacy.groupValues[2]
        defaultColor = matchLegacy.groupValues[3]
        defaultBold = matchLegacy.groupValues[4] == "1"
        defaultItalic = matchLegacy.groupValues[5] == "1"
        cuerpo = cuerpo.removeRange(matchLegacy.range)
    }

    val regexSize = Regex("""^\[SIZE:(\d+)\]\n?""")
    val matchSize = regexSize.find(cuerpo)
    if (matchSize != null) {
        defaultSizeSp = (matchSize.groupValues[1].toIntOrNull() ?: 16).coerceIn(12, 28)
        cuerpo = cuerpo.removeRange(matchSize.range)
    }

    val imagenes = mutableListOf<ImagenCapituloItem>()
    val regexImg = Regex("""\[IMG:(\d+):([A-Za-z0-9+/=]+)\]""")
    cuerpo = regexImg.replace(cuerpo) { m ->
        val alto = (m.groupValues[1].toIntOrNull() ?: 220).coerceIn(100, 420)
        val b64 = m.groupValues[2]
        imagenes.add(ImagenCapituloItem(base64 = b64, alturaDp = alto))
        ""
    }.trimEnd('\n')

    val lineasRaw = cuerpo.split("\n")
    val textoBuilder = StringBuilder()
    val formatsList = mutableListOf<CharFormat>()
    val alignsList = mutableListOf<String>()

    val regexPara = Regex("""^\[P:([LCRJ])\]""")
    val regexFmt = Regex("""\[FMT:([01]):([01]):(AUTO|#[0-9A-Fa-f]{6})(?::(\d+))?\](.*?)\[/FMT\]""", RegexOption.DOT_MATCHES_ALL)

    val fmtDefault = CharFormat(defaultBold, defaultItalic, defaultColor, defaultSizeSp)

    lineasRaw.forEachIndexed { lineIdx, lineaRaw ->
        var linea = lineaRaw
        val matchP = regexPara.find(linea)
        val alignLinea = if (matchP != null) {
            linea = linea.removeRange(matchP.range)
            matchP.groupValues[1]
        } else {
            defaultAlign
        }
        alignsList.add(alignLinea)

        var lastIdx = 0
        for (m in regexFmt.findAll(linea)) {
            if (m.range.first > lastIdx) {
                val plain = linea.substring(lastIdx, m.range.first)
                textoBuilder.append(plain)
                repeat(plain.length) { formatsList.add(fmtDefault) }
            }
            val b = m.groupValues[1] == "1"
            val itl = m.groupValues[2] == "1"
            val col = m.groupValues[3]
            val sz = (m.groupValues[4].toIntOrNull() ?: defaultSizeSp).coerceIn(12, 28)
            val inner = m.groupValues[5]
            textoBuilder.append(inner)
            val fmtSpan = CharFormat(b, itl, col, sz)
            repeat(inner.length) { formatsList.add(fmtSpan) }
            lastIdx = m.range.last + 1
        }
        if (lastIdx < linea.length) {
            val plain = linea.substring(lastIdx)
            textoBuilder.append(plain)
            repeat(plain.length) { formatsList.add(fmtDefault) }
        }

        if (lineIdx < lineasRaw.lastIndex) {
            textoBuilder.append('\n')
            formatsList.add(fmtDefault)
        }
    }

    return DocumentoCapituloEditado(
        textoPlano = textoBuilder.toString(),
        charFormats = formatsList,
        paraAligns = alignsList,
        fontSizeSp = defaultSizeSp,
        imagenes = imagenes
    )
}

private fun serializarDocumentoCapitulo(
    textoPlano: String,
    charFormats: List<CharFormat>,
    paraAligns: List<String>,
    imagenes: List<ImagenCapituloItem>
): String {
    val sb = StringBuilder()

    val rangos = obtenerRangosParrafos(textoPlano)
    rangos.forEachIndexed { pIdx, rango ->
        val align = paraAligns.getOrElse(pIdx) { "L" }
        if (align != "L") {
            sb.append("[P:$align]")
        }

        var i = rango.first
        while (i < rango.last) {
            val fmtActual = charFormats.getOrElse(i) { CharFormat() }
            var j = i + 1
            while (j < rango.last && charFormats.getOrElse(j) { CharFormat() } == fmtActual) {
                j++
            }
            val segmento = textoPlano.substring(i, j)
            val esDefault = !fmtActual.bold &&
                    !fmtActual.italic &&
                    fmtActual.colorHex == "AUTO" &&
                    fmtActual.fontSizeSp == 16
            if (esDefault) {
                sb.append(segmento)
            } else {
                val b = if (fmtActual.bold) "1" else "0"
                val itl = if (fmtActual.italic) "1" else "0"
                sb.append("[FMT:$b:$itl:${fmtActual.colorHex}:${fmtActual.fontSizeSp}]$segmento[/FMT]")
            }
            i = j
        }

        if (pIdx < rangos.lastIndex) {
            sb.append('\n')
        }
    }

    imagenes.forEach { img ->
        if (sb.isNotEmpty() && !sb.endsWith("\n")) sb.append("\n\n")
        sb.append("[IMG:${img.alturaDp}:${img.base64}]\n")
    }

    return sb.toString().trimEnd()
}

private fun construirAnnotatedStringEnriquecido(
    texto: String,
    charFormats: List<CharFormat>,
    paraAligns: List<String>,
    defaultTextColor: Color,
    escalaTamano: Float = 1f
): AnnotatedString {
    return buildAnnotatedString {
        append(texto)

        val rangos = obtenerRangosParrafos(texto)
        rangos.forEachIndexed { pIdx, rango ->
            if (rango.first < rango.last) {
                val alignCode = paraAligns.getOrElse(pIdx) { "L" }
                val textAlign = when (alignCode) {
                    "C" -> TextAlign.Center
                    "R" -> TextAlign.End
                    "J" -> TextAlign.Justify
                    else -> TextAlign.Start
                }
                addStyle(
                    style = ParagraphStyle(textAlign = textAlign),
                    start = rango.first,
                    end = rango.last
                )
            }
        }

        var i = 0
        while (i < texto.length) {
            val fmt = charFormats.getOrElse(i) { CharFormat() }
            var j = i + 1
            while (j < texto.length && charFormats.getOrElse(j) { CharFormat() } == fmt) {
                j++
            }
            val colorSpan = if (fmt.colorHex != "AUTO") {
                parseHexColorSafe(fmt.colorHex, defaultTextColor)
            } else {
                defaultTextColor
            }
            val tamanoEfectivo = (fmt.fontSizeSp * escalaTamano).coerceIn(11f, 38f).sp
            addStyle(
                style = SpanStyle(
                    fontWeight = if (fmt.bold) FontWeight.Bold else FontWeight.Normal,
                    fontStyle = if (fmt.italic) FontStyle.Italic else FontStyle.Normal,
                    color = colorSpan,
                    fontSize = tamanoEfectivo
                ),
                start = i,
                end = j
            )
            i = j
        }
    }
}

private class RichTextVisualTransformation(
    private val charFormats: List<CharFormat>,
    private val paraAligns: List<String>,
    private val defaultTextColor: Color
) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val styled = construirAnnotatedStringEnriquecido(
            texto = text.text,
            charFormats = charFormats,
            paraAligns = paraAligns,
            defaultTextColor = defaultTextColor,
            escalaTamano = 1f
        )
        return TransformedText(styled, OffsetMapping.Identity)
    }
}

private fun actualizarFormatosAlEditarTexto(
    textoAnterior: String,
    textoNuevo: String,
    formatosAnteriores: List<CharFormat>,
    formatoActivoCursor: CharFormat
): List<CharFormat> {
    if (textoNuevo.isEmpty()) return emptyList()
    if (textoAnterior == textoNuevo && formatosAnteriores.size == textoNuevo.length) {
        return formatosAnteriores
    }

    var prefix = 0
    val minLen = minOf(textoAnterior.length, textoNuevo.length)
    while (prefix < minLen && textoAnterior[prefix] == textoNuevo[prefix]) {
        prefix++
    }

    var suffixOld = textoAnterior.length - 1
    var suffixNew = textoNuevo.length - 1
    while (suffixOld >= prefix && suffixNew >= prefix && textoAnterior[suffixOld] == textoNuevo[suffixNew]) {
        suffixOld--
        suffixNew--
    }

    val resultado = ArrayList<CharFormat>(textoNuevo.length)
    for (i in 0 until prefix) {
        resultado.add(formatosAnteriores.getOrElse(i) { formatoActivoCursor })
    }
    val insertados = (suffixNew - prefix + 1).coerceAtLeast(0)
    repeat(insertados) {
        resultado.add(formatoActivoCursor)
    }
    for (i in (suffixOld + 1) until textoAnterior.length) {
        resultado.add(formatosAnteriores.getOrElse(i) { formatoActivoCursor })
    }
    return resultado
}

private fun novelaTieneCapituloPendientePorSalir(novela: Novela, ahora: Long = System.currentTimeMillis()): Boolean {
    return novela.fechaPublicacionProgramada > ahora || novela.capitulos.any { it.esBorrador }
}

// ============================================================================
// PANTALLA PRINCIPAL DEL EDITOR
// ============================================================================

@Composable
fun EditorScreen(
    usuario: UsuarioPerfil,
    misNovelas: List<Novela>,
    novelaAEditar: Novela? = null,
    capituloInicialId: String? = null,
    onLimpiarEdicion: () -> Unit = {},
    onAbrirNovela: (Novela) -> Unit = {}
) {
    val colors = LocalReadwoodColors.current
    var novelaEditandoId by remember { mutableStateOf<String?>(novelaAEditar?.id) }
    var creandoNueva by remember { mutableStateOf(false) }
    var iniciarDirectoEnCapitulo by remember { mutableStateOf(novelaAEditar != null) }
    var mostrarSelectorNovelaCap by remember { mutableStateOf(false) }
    var eliminandoNovelaIds by remember { mutableStateOf(setOf<String>()) }

    LaunchedEffect(novelaAEditar?.id, capituloInicialId) {
        if (novelaAEditar != null) {
            novelaEditandoId = novelaAEditar.id
            iniciarDirectoEnCapitulo = true
            creandoNueva = false
        }
    }

    val novelaEditando = remember(misNovelas, novelaEditandoId, novelaAEditar) {
        misNovelas.find { it.id == novelaEditandoId }
            ?: novelaAEditar?.takeIf { it.id == novelaEditandoId }
    }

    if (mostrarSelectorNovelaCap) {
        AlertDialog(
            onDismissRequest = { mostrarSelectorNovelaCap = false },
            containerColor = colors.cardBg,
            title = {
                Text(
                    "Añadir Capítulo a Novela",
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.Bold,
                    color = colors.purple
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Elige la novela a la que deseas agregar un nuevo capítulo:",
                        fontSize = 13.sp,
                        color = colors.textMuted
                    )
                    val ahoraSel = System.currentTimeMillis()
                    misNovelas.forEach { nov ->
                        val tienePendiente = novelaTieneCapituloPendientePorSalir(nov, ahoraSel)
                        val puedeAgregar = !nov.estaTerminada && !tienePendiente
                        Surface(
                            color = colors.bg,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(0.8.dp, colors.border),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = puedeAgregar) {
                                    mostrarSelectorNovelaCap = false
                                    novelaEditandoId = nov.id
                                    iniciarDirectoEnCapitulo = true
                                }
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = nov.titulo,
                                    fontWeight = FontWeight.Bold,
                                    color = if (!puedeAgregar) colors.textMuted else colors.textDark,
                                    fontSize = 14.sp
                                )
                                Text(
                                    text = when {
                                        nov.estaTerminada ->
                                            "Obra terminada (cámbiala a En emisión para añadir capítulos)"
                                        nov.fechaPublicacionProgramada > ahoraSel -> {
                                            val fmt = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date(nov.fechaPublicacionProgramada))
                                            "Capítulo pendiente por salir ($fmt) — espera a que salga para escribir el siguiente"
                                        }
                                        tienePendiente ->
                                            "Tienes un capítulo borrador pendiente por publicar en esta novela"
                                        else ->
                                            "${nov.capitulos.size} capítulo(s)  •  ${nov.categoria}"
                                    },
                                    fontSize = 11.sp,
                                    color = if (!puedeAgregar) colors.textMuted else colors.purple
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { mostrarSelectorNovelaCap = false }) {
                    Text("Cancelar", color = colors.textMuted)
                }
            }
        )
    }

    if (creandoNueva || novelaEditando != null) {
        FlujoDosVentanasNovela(
            usuario = usuario,
            novelaInicial = novelaEditando,
            abrirDirectoEnCapitulo = iniciarDirectoEnCapitulo,
            capituloInicialId = capituloInicialId,
            onNovelaGuardada = { idGuardado ->
                creandoNueva = false
                novelaEditandoId = idGuardado
                iniciarDirectoEnCapitulo = false
                onLimpiarEdicion()
            },
            onNovelaPublicada = { novelaPublicada ->
                creandoNueva = false
                novelaEditandoId = null
                iniciarDirectoEnCapitulo = false
                onLimpiarEdicion()
                onAbrirNovela(novelaPublicada)
            },
            onCerrar = {
                creandoNueva = false
                novelaEditandoId = null
                iniciarDirectoEnCapitulo = false
                onLimpiarEdicion()
            }
        )
    } else {
        val ahora = System.currentTimeMillis()
        val publicacionesPendientes = remember(misNovelas) {
            misNovelas.filter { it.fechaPublicacionProgramada > ahora }
        }
        val novelasPendientes = remember(misNovelas) {
            misNovelas.filter { !it.esPublicada && it.fechaPublicacionProgramada <= ahora }
        }
        val novelasPublicadas = remember(misNovelas) {
            misNovelas.filter { it.esPublicada && it.fechaPublicacionProgramada <= ahora }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.bg)
                .padding(16.dp)
        ) {
            Text(
                text = "Panel de Escritor",
                fontFamily = FontFamily.Serif,
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold,
                color = colors.textDark
            )

            Spacer(modifier = Modifier.height(10.dp))

            Button(
                onClick = {
                    iniciarDirectoEnCapitulo = false
                    onLimpiarEdicion()
                    creandoNueva = true
                },
                colors = ButtonDefaults.buttonColors(containerColor = colors.purple),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp)
            ) {
                Icon(Icons.Outlined.Add, contentDescription = null, tint = Color.White)
                Spacer(modifier = Modifier.width(6.dp))
                Text("Nueva Novela", color = Color.White, fontWeight = FontWeight.Bold)
            }

            if (misNovelas.isNotEmpty()) {
                val hayNovelaDisponible = misNovelas.any { !it.estaTerminada && !novelaTieneCapituloPendientePorSalir(it, ahora) }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { mostrarSelectorNovelaCap = true },
                    enabled = hayNovelaDisponible,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                ) {
                    Icon(
                        Icons.Outlined.Edit,
                        contentDescription = null,
                        tint = if (hayNovelaDisponible) colors.purple else colors.textMuted,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (hayNovelaDisponible) {
                            "Agregar nuevo capítulo a novela existente"
                        } else {
                            "Sin novelas disponibles (terminadas o con capítulo pendiente)"
                        },
                        color = if (hayNovelaDisponible) colors.purple else colors.textMuted,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            if (misNovelas.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("Aún no has escrito ninguna novela.", color = colors.textMuted)
                }
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (publicacionesPendientes.isNotEmpty()) {
                        item(key = "sec_pub_pendiente") {
                            Text(
                                text = "Con programación pendiente (${publicacionesPendientes.size})",
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = colors.purple
                            )
                        }
                        items(publicacionesPendientes, key = { "prog_${it.id}" }) { nov ->
                            val etiquetaProg = if (nov.esPublicada) "Capítulo programado para" else "Estreno programado para"
                            TarjetaNovelaEditor(
                                nov = nov,
                                usuario = usuario,
                                subtituloEstado = "$etiquetaProg ${SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date(nov.fechaPublicacionProgramada))}  •  ${nov.capitulos.size} cap.",
                                borrandoEstaNovela = nov.id in eliminandoNovelaIds,
                                onAbrir = { onAbrirNovela(nov) },
                                onEditar = {
                                    iniciarDirectoEnCapitulo = false
                                    novelaEditandoId = nov.id
                                },
                                onEliminar = {
                                    eliminandoNovelaIds = eliminandoNovelaIds + nov.id
                                    FirestoreService.eliminarNovela(nov.id)
                                }
                            )
                        }
                    }

                    if (novelasPendientes.isNotEmpty()) {
                        item(key = "sec_nov_pendiente") {
                            Text(
                                text = "Novela pendiente (${novelasPendientes.size})",
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = colors.textMuted,
                                modifier = Modifier.padding(top = if (publicacionesPendientes.isNotEmpty()) 6.dp else 0.dp)
                            )
                        }
                        items(novelasPendientes, key = { "borr_${it.id}" }) { nov ->
                            TarjetaNovelaEditor(
                                nov = nov,
                                usuario = usuario,
                                subtituloEstado = "Novela pendiente (borrador)  •  ${nov.capitulos.size} cap.",
                                borrandoEstaNovela = nov.id in eliminandoNovelaIds,
                                onAbrir = { onAbrirNovela(nov) },
                                onEditar = {
                                    iniciarDirectoEnCapitulo = false
                                    novelaEditandoId = nov.id
                                },
                                onEliminar = {
                                    eliminandoNovelaIds = eliminandoNovelaIds + nov.id
                                    FirestoreService.eliminarNovela(nov.id)
                                }
                            )
                        }
                    }

                    if (novelasPublicadas.isNotEmpty()) {
                        item(key = "sec_nov_publicadas") {
                            Text(
                                text = "Publicadas (${novelasPublicadas.size})",
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = colors.textDark,
                                modifier = Modifier.padding(top = if (publicacionesPendientes.isNotEmpty() || novelasPendientes.isNotEmpty()) 6.dp else 0.dp)
                            )
                        }
                        items(novelasPublicadas, key = { "pub_${it.id}" }) { nov ->
                            val estadoObra = if (nov.estaTerminada) "Terminada" else "En emisión"
                            TarjetaNovelaEditor(
                                nov = nov,
                                usuario = usuario,
                                subtituloEstado = "Publicada  •  ${nov.capitulos.size} cap.  •  $estadoObra",
                                borrandoEstaNovela = nov.id in eliminandoNovelaIds,
                                onAbrir = { onAbrirNovela(nov) },
                                onEditar = {
                                    iniciarDirectoEnCapitulo = false
                                    novelaEditandoId = nov.id
                                },
                                onEliminar = {
                                    eliminandoNovelaIds = eliminandoNovelaIds + nov.id
                                    FirestoreService.eliminarNovela(nov.id)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TarjetaNovelaEditor(
    nov: Novela,
    usuario: UsuarioPerfil,
    subtituloEstado: String,
    borrandoEstaNovela: Boolean,
    onAbrir: () -> Unit,
    onEditar: () -> Unit,
    onEliminar: () -> Unit
) {
    val colors = LocalReadwoodColors.current
    val portadaBmp = remember(nov.portadaBase64) { ImageUtils.base64ToImageBitmap(nov.portadaBase64) }

    Surface(
        color = colors.cardBg,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(0.8.dp, colors.border),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = !borrandoEstaNovela) { onAbrir() }
    ) {
        Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            PortadaConTextoSuperpuesto(
                titulo = nov.titulo,
                autor = usuario.usuario,
                portadaBmp = portadaBmp,
                colorHex = nov.portadaColorHex,
                width = 56.dp,
                height = 82.dp,
                tituloSize = 9.sp,
                autorSize = 7.sp
            )

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    nov.titulo,
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    color = colors.textDark
                )
                Text(
                    text = subtituloEstado,
                    fontSize = 12.sp,
                    color = colors.purple
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "${nov.meGusta} me gusta  •  ${nov.vistas} lecturas  •  ${nov.totalComentarios} comentarios",
                    fontSize = 11.sp,
                    color = colors.textMuted,
                    fontWeight = FontWeight.Medium
                )
            }
            IconButton(
                enabled = !borrandoEstaNovela,
                onClick = onAbrir
            ) {
                Icon(Icons.Outlined.PlayArrow, contentDescription = "Abrir novela", tint = colors.purple)
            }
            IconButton(
                enabled = !borrandoEstaNovela,
                onClick = onEditar
            ) {
                Icon(Icons.Outlined.Edit, contentDescription = "Editar", tint = colors.purple)
            }
            if (!borrandoEstaNovela) {
                IconButton(onClick = onEliminar) {
                    Icon(Icons.Outlined.Delete, contentDescription = "Eliminar", tint = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

@Composable
fun PortadaConTextoSuperpuesto(
    titulo: String,
    autor: String,
    portadaBmp: androidx.compose.ui.graphics.ImageBitmap?,
    colorHex: String,
    width: androidx.compose.ui.unit.Dp,
    height: androidx.compose.ui.unit.Dp,
    tituloSize: androidx.compose.ui.unit.TextUnit = 13.sp,
    autorSize: androidx.compose.ui.unit.TextUnit = 10.sp
) {
    val colors = LocalReadwoodColors.current
    Box(
        modifier = Modifier
            .width(width)
            .height(height)
            .clip(RoundedCornerShape(8.dp))
            .background(parseHexColorSafe(colorHex, colors.purple))
    ) {
        if (portadaBmp != null) {
            Image(
                bitmap = portadaBmp,
                contentDescription = "Portada",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.55f)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Black.copy(alpha = 0.72f), Color.Transparent)
                        )
                    )
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .padding(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = titulo.ifBlank { "Sin título" },
                color = Color.White,
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.Bold,
                fontSize = tituloSize,
                textAlign = TextAlign.Center,
                maxLines = 2
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = autor,
                color = Color.White.copy(alpha = 0.9f),
                fontSize = autorSize,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                maxLines = 1
            )
        }
    }
}

private fun colorToHex6(color: Color): String {
    val rgb = color.toArgb() and 0xFFFFFF
    return String.format(Locale.US, "#%06X", rgb)
}

@Composable
private fun RuedaCromaticaSelector(
    colorInicial: Color,
    onColorSeleccionado: (String) -> Unit,
    onUsarAutomatico: () -> Unit
) {
    val colors = LocalReadwoodColors.current
    val hsvInicial = remember(colorInicial) {
        FloatArray(3).also { android.graphics.Color.colorToHSV(colorInicial.toArgb(), it) }
    }
    var hue by remember { mutableFloatStateOf(hsvInicial[0]) }
    var sat by remember { mutableFloatStateOf(hsvInicial[1].coerceAtLeast(0.5f)) }
    var value by remember { mutableFloatStateOf(hsvInicial[2].coerceAtLeast(0.35f)) }

    val colorActual = remember(hue, sat, value) { Color.hsv(hue, sat, value) }
    val hexActual = remember(colorActual) { colorToHex6(colorActual) }

    val arcoiris = remember {
        listOf(
            Color.Red,
            Color.Yellow,
            Color.Green,
            Color.Cyan,
            Color.Blue,
            Color.Magenta,
            Color.Red
        )
    }

    fun actualizarDesdeOffset(offset: Offset, width: Float, height: Float) {
        val cx = width / 2f
        val cy = height / 2f
        val radius = minOf(cx, cy)
        if (radius <= 0f) return
        val dx = offset.x - cx
        val dy = offset.y - cy
        val dist = hypot(dx, dy).coerceAtMost(radius)
        var angleDeg = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
        if (angleDeg < 0f) angleDeg += 360f
        hue = angleDeg % 360f
        sat = (dist / radius).coerceIn(0f, 1f)
        onColorSeleccionado(colorToHex6(Color.hsv(hue, sat, value)))
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(210.dp)
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        detectTapGestures { offset ->
                            actualizarDesdeOffset(offset, size.width.toFloat(), size.height.toFloat())
                        }
                    }
                    .pointerInput(Unit) {
                        detectDragGestures { change, _ ->
                            change.consume()
                            actualizarDesdeOffset(change.position, size.width.toFloat(), size.height.toFloat())
                        }
                    }
            ) {
                val radius = size.minDimension / 2f
                val center = Offset(size.width / 2f, size.height / 2f)

                drawCircle(
                    brush = Brush.sweepGradient(arcoiris, center = center),
                    radius = radius,
                    center = center
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color.White, Color.Transparent),
                        center = center,
                        radius = radius
                    ),
                    radius = radius,
                    center = center
                )
                if (value < 1f) {
                    drawCircle(
                        color = Color.Black.copy(alpha = 1f - value),
                        radius = radius,
                        center = center
                    )
                }

                val rad = Math.toRadians(hue.toDouble())
                val selectorDist = sat * radius
                val sx = center.x + (cos(rad) * selectorDist).toFloat()
                val sy = center.y + (sin(rad) * selectorDist).toFloat()

                drawCircle(
                    color = Color.White,
                    radius = 11.dp.toPx(),
                    center = Offset(sx, sy),
                    style = Stroke(width = 3.dp.toPx())
                )
                drawCircle(
                    color = Color.Black,
                    radius = 12.5.dp.toPx(),
                    center = Offset(sx, sy),
                    style = Stroke(width = 1.2.dp.toPx())
                )
            }
        }

        Column(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "Brillo / Oscuridad",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.textMuted
            )
            Slider(
                value = value,
                onValueChange = { nuevoVal ->
                    value = nuevoVal
                    onColorSeleccionado(colorToHex6(Color.hsv(hue, sat, value)))
                },
                valueRange = 0.12f..1f,
                colors = SliderDefaults.colors(
                    thumbColor = colorActual,
                    activeTrackColor = colorActual
                )
            )
        }

        Surface(
            shape = RoundedCornerShape(8.dp),
            color = colors.bg,
            border = BorderStroke(0.8.dp, colors.border),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(colorActual)
                        .border(1.5.dp, colors.textDark, CircleShape)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Vista previa de tinta ($hexActual)",
                        fontSize = 11.sp,
                        color = colors.textMuted
                    )
                    Text(
                        text = "Así se verá el texto de tu capítulo",
                        fontFamily = FontFamily.Serif,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = colorActual
                    )
                }
            }
        }

        TextButton(onClick = onUsarAutomatico) {
            Text(
                text = "Usar color automático del tema",
                fontSize = 12.sp,
                color = colors.purple,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FlujoDosVentanasNovela(
    usuario: UsuarioPerfil,
    novelaInicial: Novela?,
    abrirDirectoEnCapitulo: Boolean = false,
    capituloInicialId: String? = null,
    onNovelaGuardada: (String) -> Unit,
    onNovelaPublicada: (Novela) -> Unit,
    onCerrar: () -> Unit
) {
    val colors = LocalReadwoodColors.current
    val context = LocalContext.current

    val novelaIdPersistente = remember { novelaInicial?.id ?: UUID.randomUUID().toString() }
    var ventanaEscrituraCapitulo by remember { mutableStateOf(abrirDirectoEnCapitulo) }
    var capituloEditandoId by remember { mutableStateOf<String?>(capituloInicialId) }
    var mensajeAvisoLista by remember { mutableStateOf("") }

    var capituloABorrar by remember { mutableStateOf<Capitulo?>(null) }
    var borrandoCapituloId by remember { mutableStateOf<String?>(null) }

    var titulo by remember { mutableStateOf(novelaInicial?.titulo ?: "") }
    var sinopsis by remember { mutableStateOf(novelaInicial?.sinopsis ?: "") }

    val temasBase = listOf("Fantasía", "Romance", "Misterio", "Terror", "Ciencia Ficción", "Drama", "Aventura")
    var temasSeleccionados by remember {
        mutableStateOf(
            novelaInicial?.categoria?.split("/")?.map { it.trim() }?.filter { it.isNotEmpty() }
                ?: listOf("Fantasía")
        )
    }
    var nuevoTemaInput by remember { mutableStateOf("") }

    var etiquetas by remember { mutableStateOf(novelaInicial?.etiquetas ?: emptyList()) }
    var nuevaEtiquetaInput by remember { mutableStateOf("") }

    var portadaBase64 by remember { mutableStateOf(novelaInicial?.portadaBase64 ?: "") }
    var portadaColorHex by remember { mutableStateOf(novelaInicial?.portadaColorHex ?: "#6B3A50") }
    val estaTerminada = novelaInicial?.estaTerminada ?: false
    var mostrarConsentimientoArchivo by remember { mutableStateOf(false) }
    var fechaProgramadaMillis by remember {
        mutableStateOf(
            novelaInicial?.fechaPublicacionProgramada?.takeIf { it > System.currentTimeMillis() }
        )
    }

    val archivoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            portadaBase64 = ImageUtils.uriToCompressedBase64(context, uri, maxSide = 480)
        }
    }

    val capitulos = remember {
        mutableStateListOf<Capitulo>().apply {
            if (novelaInicial != null) addAll(novelaInicial.capitulos)
        }
    }

    val capInicialObj = remember(capituloInicialId, novelaInicial?.id) {
        novelaInicial?.capitulos?.find { it.id == capituloInicialId }
    }
    val docInicial = remember(capInicialObj?.id) {
        capInicialObj?.let { parsearContenidoParaEditor(it.contenido) }
    }

    var capTitulo by remember(capInicialObj?.id) { mutableStateOf(capInicialObj?.titulo ?: "") }
    var capTextField by remember(capInicialObj?.id) {
        val txt = docInicial?.textoPlano ?: ""
        mutableStateOf(TextFieldValue(text = txt, selection = TextRange(txt.length)))
    }
    var charFormats by remember(capInicialObj?.id) {
        mutableStateOf(docInicial?.charFormats ?: emptyList())
    }
    var paraAligns by remember(capInicialObj?.id) {
        mutableStateOf(docInicial?.paraAligns ?: listOf("L"))
    }
    val imagenesCapitulo = remember(capInicialObj?.id) {
        mutableStateListOf<ImagenCapituloItem>().apply {
            docInicial?.imagenes?.let { addAll(it) }
        }
    }

    var cursorBold by remember(capInicialObj?.id) { mutableStateOf(false) }
    var cursorItalic by remember(capInicialObj?.id) { mutableStateOf(false) }
    var cursorColorHex by remember(capInicialObj?.id) { mutableStateOf("AUTO") }
    var cursorSizeSp by remember(capInicialObj?.id) {
        mutableIntStateOf(docInicial?.charFormats?.lastOrNull()?.fontSizeSp ?: docInicial?.fontSizeSp ?: 16)
    }
    var mostrarRuedaColor by remember { mutableStateOf(false) }

    var guardando by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf("") }

    val imagenCapituloLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            val b64 = ImageUtils.uriToCompressedBase64(context, uri, maxSide = 480)
            if (b64.isNotEmpty()) {
                imagenesCapitulo.add(ImagenCapituloItem(base64 = b64, alturaDp = 220))
            }
        }
    }

    val hayCapituloPendientePorSalir = (fechaProgramadaMillis ?: 0L) > System.currentTimeMillis() ||
            capitulos.any { it.esBorrador }

    // Si intentan abrir directo para crear un capítulo nuevo pero ya hay uno pendiente por salir, regresamos a la lista
    LaunchedEffect(abrirDirectoEnCapitulo, capituloInicialId, hayCapituloPendientePorSalir) {
        if (abrirDirectoEnCapitulo && capituloInicialId == null && hayCapituloPendientePorSalir) {
            ventanaEscrituraCapitulo = false
            errorMsg = "Aún no sale el capítulo anterior. Espera a que se publique para escribir el siguiente."
        }
    }

    if (mostrarConsentimientoArchivo) {
        AlertDialog(
            onDismissRequest = { mostrarConsentimientoArchivo = false },
            containerColor = colors.cardBg,
            title = { Text("Acceso a Archivos", fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, color = colors.purple) },
            text = {
                Text(
                    "¿Deseas seleccionar una imagen de tu dispositivo para usarla como portada?",
                    color = colors.textDark,
                    fontSize = 14.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        mostrarConsentimientoArchivo = false
                        archivoLauncher.launch("image/*")
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.purple)
                ) { Text("Seleccionar imagen", color = Color.White) }
            },
            dismissButton = {
                TextButton(onClick = { mostrarConsentimientoArchivo = false }) { Text("Cancelar", color = colors.textMuted) }
            }
        )
    }

    if (capituloABorrar != null) {
        val targetCap = capituloABorrar!!
        val estaBorrando = borrandoCapituloId == targetCap.id
        AlertDialog(
            onDismissRequest = { if (!estaBorrando) capituloABorrar = null },
            containerColor = colors.cardBg,
            title = {
                Text(
                    text = "Eliminar capítulo",
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.Bold,
                    color = colors.textDark
                )
            },
            text = {
                Text(
                    text = "¿Seguro que deseas eliminar \"Capítulo ${targetCap.numero}: ${targetCap.titulo}\"? Esta acción no se puede deshacer.",
                    fontSize = 13.sp,
                    color = colors.textDark
                )
            },
            confirmButton = {
                Button(
                    enabled = !estaBorrando,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    shape = RoundedCornerShape(8.dp),
                    onClick = {
                        borrandoCapituloId = targetCap.id
                        val capsAnteriores = capitulos.toList()
                        capitulos.removeAll { it.id == targetCap.id }
                        val renumerados = capitulos.mapIndexed { idx, cap -> cap.copy(numero = idx + 1) }
                        capitulos.clear()
                        capitulos.addAll(renumerados)

                        val tienePublicados = capitulos.any { !it.esBorrador }
                        val siguePendiente = capitulos.any { it.esBorrador }
                        val nuevaFechaProg = if (siguePendiente) (fechaProgramadaMillis ?: 0L) else 0L
                        if (!siguePendiente) {
                            fechaProgramadaMillis = null
                        }

                        val novelaActualizada = Novela(
                            id = novelaIdPersistente,
                            titulo = ProfanityFilter.censurar(titulo.trim().ifBlank { novelaInicial?.titulo ?: "Sin título" }),
                            autor = usuario.usuario,
                            autorId = usuario.id,
                            sinopsis = ProfanityFilter.censurar(sinopsis.trim()),
                            categoria = temasSeleccionados.joinToString(" / "),
                            etiquetas = etiquetas,
                            portadaColorHex = portadaColorHex,
                            portadaBase64 = portadaBase64,
                            esPublicada = tienePublicados,
                            estaTerminada = estaTerminada,
                            fechaPublicacionProgramada = nuevaFechaProg,
                            corazones = novelaInicial?.corazones ?: 0,
                            meGusta = novelaInicial?.meGusta ?: 0,
                            noMeGusta = novelaInicial?.noMeGusta ?: 0,
                            vistas = novelaInicial?.vistas ?: 0,
                            totalComentarios = novelaInicial?.totalComentarios ?: 0,
                            capitulos = capitulos.toList()
                        )

                        FirestoreService.guardarNovela(
                            novela = novelaActualizada,
                            onSuccess = {
                                borrandoCapituloId = null
                                capituloABorrar = null
                                mensajeAvisoLista = "Capítulo eliminado correctamente."
                                onNovelaGuardada(novelaIdPersistente)
                            },
                            onFailure = {
                                capitulos.clear()
                                capitulos.addAll(capsAnteriores)
                                borrandoCapituloId = null
                                capituloABorrar = null
                                errorMsg = "Error al eliminar el capítulo en Firebase."
                            }
                        )
                    }
                ) {
                    Text(if (estaBorrando) "Eliminando..." else "Eliminar", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !estaBorrando,
                    onClick = { capituloABorrar = null }
                ) {
                    Text("Cancelar", color = colors.textMuted)
                }
            }
        )
    }

    if (!ventanaEscrituraCapitulo) {
        val portadaBmp = remember(portadaBase64) { ImageUtils.base64ToImageBitmap(portadaBase64) }
        val coloresDiseno = listOf("#6B3A50", "#2B4C65", "#3B5E47", "#7A442E", "#231F20")

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.bg)
                .padding(16.dp)
                .verticalScroll(rememberScrollState())
        ) {
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                TextButton(onClick = onCerrar) { Text("Volver", color = colors.purple, fontWeight = FontWeight.Bold) }
                Text("Configurar Novela y Portada", fontWeight = FontWeight.Bold, color = colors.textDark)
            }

            if (mensajeAvisoLista.isNotEmpty()) {
                Surface(
                    color = colors.purple.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(0.8.dp, colors.purple),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp)
                ) {
                    Text(
                        text = mensajeAvisoLista,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.purple,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            Surface(
                color = colors.cardBg,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(0.8.dp, colors.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Portada", fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, color = colors.purple, fontSize = 16.sp)
                    Spacer(modifier = Modifier.height(10.dp))

                    PortadaConTextoSuperpuesto(
                        titulo = titulo.ifBlank { "Tu Título Aquí" },
                        autor = usuario.usuario,
                        portadaBmp = portadaBmp,
                        colorHex = portadaColorHex,
                        width = 128.dp,
                        height = 186.dp,
                        tituloSize = 14.sp,
                        autorSize = 11.sp
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    if (portadaBase64.isEmpty()) {
                        Text("Color de portada:", fontSize = 12.sp, color = colors.textMuted)
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(vertical = 6.dp)) {
                            coloresDiseno.forEach { hex ->
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .background(parseHexColorSafe(hex, colors.purple))
                                        .border(if (portadaColorHex == hex) 2.dp else 0.dp, colors.textDark, CircleShape)
                                        .clickable {
                                            portadaColorHex = hex
                                        }
                                )
                            }
                        }
                    } else {
                        TextButton(onClick = { portadaBase64 = "" }) {
                            Text("Quitar imagen (usar color)", fontSize = 12.sp, color = MaterialTheme.colorScheme.error)
                        }
                    }

                    OutlinedButton(
                        onClick = { mostrarConsentimientoArchivo = true },
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            if (portadaBase64.isNotEmpty()) "Cambiar imagen de portada" else "Subir imagen desde el dispositivo",
                            color = colors.purple,
                            fontSize = 12.sp
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedTextField(
                value = titulo,
                onValueChange = { titulo = it; errorMsg = "" },
                label = { Text("Título de la novela") },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(8.dp))

            OutlinedTextField(
                value = sinopsis,
                onValueChange = { sinopsis = it },
                label = { Text("Sinopsis") },
                modifier = Modifier.fillMaxWidth(),
                minLines = 3
            )

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = "Temáticas: ${temasSeleccionados.joinToString(" / ")}",
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                color = colors.textDark
            )
            Spacer(modifier = Modifier.height(6.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(temasBase) { tema ->
                    val activo = temasSeleccionados.any { it.equals(tema, ignoreCase = true) }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (activo) colors.purple else colors.cardBg,
                        border = if (activo) null else BorderStroke(1.dp, colors.border),
                        modifier = Modifier.clickable {
                            temasSeleccionados = if (activo && temasSeleccionados.size > 1) {
                                temasSeleccionados.filterNot { it.equals(tema, ignoreCase = true) }
                            } else if (!activo) {
                                temasSeleccionados + tema
                            } else temasSeleccionados
                        }
                    ) {
                        Text(
                            text = tema,
                            fontSize = 12.sp,
                            color = if (activo) Color.White else colors.textDark,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = nuevoTemaInput,
                    onValueChange = { nuevoTemaInput = it },
                    placeholder = { Text("Agregar otra temática...", fontSize = 12.sp) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                OutlinedButton(
                    shape = RoundedCornerShape(8.dp),
                    onClick = {
                        val limpio = ProfanityFilter.censurar(nuevoTemaInput.trim())
                        if (limpio.isNotEmpty() && temasSeleccionados.none { it.equals(limpio, true) }) {
                            temasSeleccionados = temasSeleccionados + limpio
                            nuevoTemaInput = ""
                        }
                    }
                ) {
                    Text("Añadir", color = colors.purple)
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = "Etiquetas (Opcional)",
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                color = colors.textDark
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = nuevaEtiquetaInput,
                    onValueChange = { nuevaEtiquetaInput = it },
                    placeholder = { Text("Ej. enemigos a amantes, magia...", fontSize = 12.sp) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                OutlinedButton(
                    shape = RoundedCornerShape(8.dp),
                    onClick = {
                        val tagLimpia = ProfanityFilter.censurar(nuevaEtiquetaInput.trim().removePrefix("#"))
                        if (tagLimpia.isNotEmpty() && etiquetas.none { it.equals(tagLimpia, true) }) {
                            etiquetas = etiquetas + tagLimpia
                            nuevaEtiquetaInput = ""
                        }
                    }
                ) {
                    Text("Etiqueta", color = colors.purple)
                }
            }
            if (etiquetas.isNotEmpty()) {
                Spacer(modifier = Modifier.height(6.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(etiquetas) { tag ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = colors.cardBg,
                            border = BorderStroke(1.dp, colors.purple)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text("#$tag", fontSize = 12.sp, color = colors.purple)
                                Spacer(modifier = Modifier.width(4.dp))
                                Icon(
                                    Icons.Outlined.Close,
                                    contentDescription = "Quitar etiqueta",
                                    tint = colors.purple,
                                    modifier = Modifier
                                        .size(14.dp)
                                        .clickable { etiquetas = etiquetas - tag }
                                )
                            }
                        }
                    }
                }
            }

            if (capitulos.isNotEmpty()) {
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    "Capítulos existentes (toca para editar):",
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    color = colors.textDark
                )
                Spacer(modifier = Modifier.height(4.dp))
                capitulos.forEach { c ->
                    val estaBorrandoEste = borrandoCapituloId == c.id
                    Surface(
                        color = colors.cardBg,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(0.8.dp, colors.border),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 3.dp)
                            .clickable(enabled = !estaBorrandoEste) {
                                val docParsed = parsearContenidoParaEditor(c.contenido)
                                capituloEditandoId = c.id
                                capTitulo = c.titulo
                                capTextField = TextFieldValue(
                                    text = docParsed.textoPlano,
                                    selection = TextRange(docParsed.textoPlano.length)
                                )
                                charFormats = docParsed.charFormats
                                paraAligns = docParsed.paraAligns
                                imagenesCapitulo.clear()
                                imagenesCapitulo.addAll(docParsed.imagenes)
                                cursorBold = false
                                cursorItalic = false
                                cursorColorHex = "AUTO"
                                cursorSizeSp = docParsed.charFormats.lastOrNull()?.fontSizeSp ?: docParsed.fontSizeSp
                                errorMsg = ""
                                ventanaEscrituraCapitulo = true
                            }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "Cap. ${c.numero}: ${c.titulo}",
                                    fontSize = 13.sp,
                                    color = colors.textDark,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = if (c.esBorrador) "BORRADOR / PROGRAMADO" else "PUBLICADO",
                                    fontSize = 11.sp,
                                    color = colors.purple
                                )
                            }

                            if (!estaBorrandoEste) {
                                IconButton(
                                    onClick = { capituloABorrar = c },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Delete,
                                        contentDescription = "Eliminar capítulo",
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (errorMsg.isNotEmpty()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(errorMsg, color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
            }

            Spacer(modifier = Modifier.height(16.dp))

            val puedeEscribirNuevoCapitulo = !estaTerminada && !hayCapituloPendientePorSalir

            Button(
                onClick = {
                    if (titulo.isBlank()) {
                        errorMsg = "Primero escribe el título de tu novela."
                    } else if (hayCapituloPendientePorSalir) {
                        errorMsg = "Aún no sale el capítulo pendiente. Espera a que se publique para escribir el siguiente."
                    } else {
                        capituloEditandoId = null
                        capTitulo = ""
                        capTextField = TextFieldValue("")
                        charFormats = emptyList()
                        paraAligns = listOf("L")
                        imagenesCapitulo.clear()
                        cursorBold = false
                        cursorItalic = false
                        cursorColorHex = "AUTO"
                        cursorSizeSp = 16
                        errorMsg = ""
                        ventanaEscrituraCapitulo = true
                    }
                },
                enabled = puedeEscribirNuevoCapitulo,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (!puedeEscribirNuevoCapitulo) colors.textMuted else colors.purple
                ),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
            ) {
                Text(
                    text = when {
                        estaTerminada ->
                            "Obra Terminada (cambia a En emisión en el detalle para escribir)"
                        (fechaProgramadaMillis ?: 0L) > System.currentTimeMillis() -> {
                            val fmt = SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()).format(Date(fechaProgramadaMillis!!))
                            "Capítulo pendiente por salir ($fmt)"
                        }
                        hayCapituloPendientePorSalir ->
                            "Publica o elimina el capítulo pendiente antes de crear otro"
                        else ->
                            "Escribir nuevo capítulo"
                    },
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    } else {
        val volverACapitulos: () -> Unit = {
            if (novelaInicial != null) {
                onNovelaPublicada(novelaInicial)
            } else {
                ventanaEscrituraCapitulo = false
            }
        }

        BackHandler(enabled = !guardando) {
            volverACapitulos()
        }

        val selMin = minOf(capTextField.selection.start, capTextField.selection.end).coerceIn(0, capTextField.text.length)
        val selMax = maxOf(capTextField.selection.start, capTextField.selection.end).coerceIn(0, capTextField.text.length)
        val tieneSeleccion = selMin < selMax

        val boldActivo = if (tieneSeleccion) {
            (selMin until selMax).all { charFormats.getOrElse(it) { CharFormat() }.bold }
        } else {
            cursorBold
        }
        val italicActivo = if (tieneSeleccion) {
            (selMin until selMax).all { charFormats.getOrElse(it) { CharFormat() }.italic }
        } else {
            cursorItalic
        }
        val colorActivoHex = if (tieneSeleccion) {
            charFormats.getOrElse(selMin) { CharFormat() }.colorHex
        } else {
            cursorColorHex
        }
        val tamanoActivoSp = if (tieneSeleccion) {
            charFormats.getOrElse(selMin) { CharFormat() }.fontSizeSp
        } else {
            cursorSizeSp
        }

        val parrafoActualIdx = indiceParrafoEnCursor(capTextField.text, selMin)
        val alineacionParrafoActual = paraAligns.getOrElse(parrafoActualIdx) { "L" }

        val colorTintaActual = if (colorActivoHex == "AUTO") {
            colors.textDark
        } else {
            parseHexColorSafe(colorActivoHex, colors.textDark)
        }

        fun aplicarFormatoCaracter(
            nuevoBold: Boolean? = null,
            nuevoItalic: Boolean? = null,
            nuevoColorHex: String? = null,
            nuevoSizeSp: Int? = null
        ) {
            if (tieneSeleccion) {
                val copia = charFormats.toMutableList()
                while (copia.size < capTextField.text.length) copia.add(CharFormat())
                for (i in selMin until selMax) {
                    val prev = copia[i]
                    copia[i] = prev.copy(
                        bold = nuevoBold ?: prev.bold,
                        italic = nuevoItalic ?: prev.italic,
                        colorHex = nuevoColorHex ?: prev.colorHex,
                        fontSizeSp = nuevoSizeSp ?: prev.fontSizeSp
                    )
                }
                charFormats = copia
            } else {
                if (nuevoBold != null) cursorBold = nuevoBold
                if (nuevoItalic != null) cursorItalic = nuevoItalic
                if (nuevoColorHex != null) cursorColorHex = nuevoColorHex
                if (nuevoSizeSp != null) cursorSizeSp = nuevoSizeSp
            }
        }

        fun aplicarAlineacionParrafosSeleccionados(nuevaAlign: String) {
            val pInicio = indiceParrafoEnCursor(capTextField.text, selMin)
            val pFin = indiceParrafoEnCursor(capTextField.text, selMax)
            val sincronizados = sincronizarListaParrafos(capTextField.text, paraAligns).toMutableList()
            for (p in pInicio..pFin) {
                if (p in sincronizados.indices) {
                    sincronizados[p] = nuevaAlign
                }
            }
            paraAligns = sincronizados
        }

        if (mostrarRuedaColor) {
            AlertDialog(
                onDismissRequest = { mostrarRuedaColor = false },
                containerColor = colors.cardBg,
                title = {
                    Text(
                        "Color de tinta",
                        fontFamily = FontFamily.Serif,
                        fontWeight = FontWeight.Bold,
                        color = colors.textDark
                    )
                },
                text = {
                    RuedaCromaticaSelector(
                        colorInicial = colorTintaActual,
                        onColorSeleccionado = { nuevoHex ->
                            aplicarFormatoCaracter(nuevoColorHex = nuevoHex)
                        },
                        onUsarAutomatico = {
                            aplicarFormatoCaracter(nuevoColorHex = "AUTO")
                            mostrarRuedaColor = false
                        }
                    )
                },
                confirmButton = {
                    Button(
                        onClick = { mostrarRuedaColor = false },
                        colors = ButtonDefaults.buttonColors(containerColor = colors.purple),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text("Aplicar", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.bg)
                .padding(16.dp)
                .verticalScroll(rememberScrollState())
        ) {
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                TextButton(
                    enabled = !guardando,
                    onClick = volverACapitulos
                ) {
                    Text(
                        text = if (novelaInicial != null) "Volver a Capítulos" else "Volver a Portada y Datos",
                        color = colors.purple,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    if (capituloEditandoId != null) "Editando Capítulo" else "Capítulo ${capitulos.size + 1}",
                    fontWeight = FontWeight.Bold,
                    color = colors.textMuted
                )
            }

            Text(titulo, fontFamily = FontFamily.Serif, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = colors.textDark)
            Text("Autor: ${usuario.usuario}", fontSize = 12.sp, color = colors.purple)
            Spacer(modifier = Modifier.height(12.dp))

            OutlinedTextField(
                value = capTitulo,
                onValueChange = { capTitulo = it; errorMsg = "" },
                label = { Text("Nombre del capítulo") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(10.dp))

            Surface(
                shape = RoundedCornerShape(8.dp),
                color = colors.cardBg,
                border = BorderStroke(0.8.dp, colors.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = colors.bg,
                                border = BorderStroke(0.8.dp, colors.border),
                                modifier = Modifier
                                    .size(30.dp)
                                    .clickable {
                                        if (tamanoActivoSp > 12) {
                                            aplicarFormatoCaracter(nuevoSizeSp = tamanoActivoSp - 1)
                                        }
                                    }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text("A-", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = colors.textDark)
                                }
                            }
                            Text(
                                text = "${tamanoActivoSp}pt",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.textDark,
                                modifier = Modifier.padding(horizontal = 4.dp)
                            )
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = colors.bg,
                                border = BorderStroke(0.8.dp, colors.border),
                                modifier = Modifier
                                    .size(30.dp)
                                    .clickable {
                                        if (tamanoActivoSp < 28) {
                                            aplicarFormatoCaracter(nuevoSizeSp = tamanoActivoSp + 1)
                                        }
                                    }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text("A+", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = colors.textDark)
                                }
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = if (boldActivo) colors.purple else colors.bg,
                                border = BorderStroke(0.8.dp, if (boldActivo) colors.purple else colors.border),
                                modifier = Modifier
                                    .size(30.dp)
                                    .clickable { aplicarFormatoCaracter(nuevoBold = !boldActivo) }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        "B",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        color = if (boldActivo) Color.White else colors.textDark
                                    )
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = if (italicActivo) colors.purple else colors.bg,
                                border = BorderStroke(0.8.dp, if (italicActivo) colors.purple else colors.border),
                                modifier = Modifier
                                    .size(30.dp)
                                    .clickable { aplicarFormatoCaracter(nuevoItalic = !italicActivo) }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        "I",
                                        fontStyle = FontStyle.Italic,
                                        fontFamily = FontFamily.Serif,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        color = if (italicActivo) Color.White else colors.textDark
                                    )
                                }
                            }
                        }

                        OutlinedButton(
                            onClick = { imagenCapituloLauncher.launch("image/*") },
                            border = BorderStroke(1.dp, colors.purple),
                            shape = RoundedCornerShape(6.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            modifier = Modifier.height(30.dp)
                        ) {
                            Icon(Icons.Outlined.Add, contentDescription = null, tint = colors.purple, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(3.dp))
                            Text("Imagen", color = colors.purple, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            listOf("L" to "Izq", "C" to "Cen", "R" to "Der", "J" to "Just").forEach { (code, label) ->
                                val sel = alineacionParrafoActual == code
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = if (sel) colors.purple else colors.bg,
                                    border = BorderStroke(0.8.dp, if (sel) colors.purple else colors.border),
                                    modifier = Modifier.clickable { aplicarAlineacionParrafosSeleccionados(code) }
                                ) {
                                    Text(
                                        text = label,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (sel) Color.White else colors.textDark,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = colors.bg,
                            border = BorderStroke(0.8.dp, colors.purple),
                            modifier = Modifier.clickable { mostrarRuedaColor = true }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clip(CircleShape)
                                        .background(colorTintaActual)
                                        .border(1.dp, colors.textDark, CircleShape)
                                )
                                Text(
                                    text = if (colorActivoHex == "AUTO") "Color" else colorActivoHex,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.purple
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            val visualTransformation = remember(charFormats, paraAligns, colors.textDark) {
                RichTextVisualTransformation(
                    charFormats = charFormats,
                    paraAligns = paraAligns,
                    defaultTextColor = colors.textDark
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .combinedClickable(
                        onClick = {},
                        onLongClick = { imagenCapituloLauncher.launch("image/*") }
                    )
            ) {
                OutlinedTextField(
                    value = capTextField,
                    onValueChange = { nuevoVal ->
                        val textoAnterior = capTextField.text
                        val textoNuevo = nuevoVal.text
                        val fmtCursor = CharFormat(
                            bold = cursorBold,
                            italic = cursorItalic,
                            colorHex = cursorColorHex,
                            fontSizeSp = cursorSizeSp
                        )
                        charFormats = actualizarFormatosAlEditarTexto(
                            textoAnterior = textoAnterior,
                            textoNuevo = textoNuevo,
                            formatosAnteriores = charFormats,
                            formatoActivoCursor = fmtCursor
                        )
                        paraAligns = sincronizarListaParrafos(textoNuevo, paraAligns)

                        if (textoAnterior == textoNuevo && nuevoVal.selection.collapsed) {
                            val posRef = (nuevoVal.selection.start - 1).coerceAtLeast(0)
                            if (posRef < charFormats.size) {
                                val fmtEnPos = charFormats[posRef]
                                cursorBold = fmtEnPos.bold
                                cursorItalic = fmtEnPos.italic
                                cursorColorHex = fmtEnPos.colorHex
                                cursorSizeSp = fmtEnPos.fontSizeSp
                            }
                        }

                        capTextField = nuevoVal
                        errorMsg = ""
                    },
                    label = { Text("Escribe tu historia aquí...") },
                    visualTransformation = visualTransformation,
                    textStyle = TextStyle(
                        fontFamily = FontFamily.Serif,
                        fontSize = cursorSizeSp.sp,
                        lineHeight = (tamanoActivoSp + 8).sp,
                        color = colors.textDark
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 240.dp),
                    minLines = 10
                )
            }

            if (imagenesCapitulo.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "Imágenes en este capítulo (${imagenesCapitulo.size}):",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.purple
                )
                Spacer(modifier = Modifier.height(6.dp))

                imagenesCapitulo.forEachIndexed { idx, imgItem ->
                    val bmp = remember(imgItem.base64) { ImageUtils.base64ToImageBitmap(imgItem.base64) }

                    if (bmp != null) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = colors.cardBg,
                            border = BorderStroke(0.8.dp, colors.border),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp)
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Imagen ${idx + 1}  •  Altura: ${imgItem.alturaDp}dp",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.textDark
                                    )
                                    TextButton(
                                        onClick = { imagenesCapitulo.removeAt(idx) },
                                        contentPadding = PaddingValues(horizontal = 6.dp)
                                    ) {
                                        Text("Quitar", color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                                    }
                                }

                                Image(
                                    bitmap = bmp,
                                    contentDescription = "Imagen insertada",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(imgItem.alturaDp.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                )

                                Slider(
                                    value = imgItem.alturaDp.toFloat(),
                                    onValueChange = { nuevoAlto ->
                                        imagenesCapitulo[idx] = imgItem.copy(alturaDp = nuevoAlto.toInt())
                                    },
                                    valueRange = 100f..400f,
                                    colors = SliderDefaults.colors(
                                        thumbColor = colors.purple,
                                        activeTrackColor = colors.purple
                                    )
                                )
                            }
                        }
                    }
                }
            }

            if (errorMsg.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(errorMsg, color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
            }

            Spacer(modifier = Modifier.height(18.dp))

            val novelaYaPublicada = novelaInicial?.esPublicada == true
            val limiteTemporizadorEstaNovela = (novelaInicial?.fechaPublicacionProgramada ?: 0L)
                .takeIf { it > System.currentTimeMillis() } ?: 0L
            val estaNovelaTieneTemporizador = limiteTemporizadorEstaNovela > System.currentTimeMillis()

            fun guardarConEstado(publicarAhora: Boolean, fechaProg: Long = 0L) {
                if (capituloEditandoId == null && hayCapituloPendientePorSalir) {
                    errorMsg = "Aún no sale el capítulo pendiente. Espera a que se publique para escribir el siguiente."
                    return
                }
                if (capTitulo.isBlank() || (capTextField.text.isBlank() && imagenesCapitulo.isEmpty())) {
                    errorMsg = "Escribe el nombre y el contenido del capítulo antes de continuar."
                    return
                }
                guardando = true

                val textoCensurado = ProfanityFilter.censurar(capTextField.text)
                val formatosCensurados = actualizarFormatosAlEditarTexto(
                    textoAnterior = capTextField.text,
                    textoNuevo = textoCensurado,
                    formatosAnteriores = charFormats,
                    formatoActivoCursor = CharFormat()
                )
                val parrafosCensurados = sincronizarListaParrafos(textoCensurado, paraAligns)

                val contenidoSerializado = serializarDocumentoCapitulo(
                    textoPlano = textoCensurado,
                    charFormats = formatosCensurados,
                    paraAligns = parrafosCensurados,
                    imagenes = imagenesCapitulo.toList()
                )
                val tituloCapLimpio = ProfanityFilter.censurar(capTitulo.trim())

                if (capituloEditandoId != null) {
                    val idx = capitulos.indexOfFirst { it.id == capituloEditandoId }
                    if (idx != -1) {
                        capitulos[idx] = capitulos[idx].copy(
                            titulo = tituloCapLimpio,
                            contenido = contenidoSerializado,
                            esBorrador = !publicarAhora
                        )
                    }
                } else {
                    capitulos.add(
                        Capitulo(
                            id = UUID.randomUUID().toString(),
                            numero = capitulos.size + 1,
                            titulo = tituloCapLimpio,
                            contenido = contenidoSerializado,
                            esBorrador = !publicarAhora
                        )
                    )
                }

                val listaFinalCaps = capitulos.toList()
                val esPubPendiente = !publicarAhora && fechaProg > System.currentTimeMillis()
                val sigueConPendientes = listaFinalCaps.any { it.esBorrador }
                val novelaFinal = Novela(
                    id = novelaIdPersistente,
                    titulo = ProfanityFilter.censurar(titulo.trim()),
                    autor = usuario.usuario,
                    autorId = usuario.id,
                    sinopsis = ProfanityFilter.censurar(sinopsis.trim()),
                    categoria = temasSeleccionados.joinToString(" / "),
                    etiquetas = etiquetas,
                    portadaBase64 = portadaBase64,
                    portadaColorHex = portadaColorHex,
                    esPublicada = publicarAhora || listaFinalCaps.any { !it.esBorrador },
                    fechaPublicacionProgramada = if (publicarAhora) {
                        if (novelaYaPublicada && sigueConPendientes) limiteTemporizadorEstaNovela else 0L
                    } else {
                        fechaProg
                    },
                    estaTerminada = estaTerminada,
                    meGusta = novelaInicial?.meGusta ?: 0,
                    noMeGusta = novelaInicial?.noMeGusta ?: 0,
                    vistas = novelaInicial?.vistas ?: 0,
                    totalComentarios = novelaInicial?.totalComentarios ?: 0,
                    capitulos = listaFinalCaps
                )

                FirestoreService.guardarNovela(
                    novela = novelaFinal,
                    onSuccess = {
                        guardando = false
                        capituloEditandoId = null
                        capTitulo = ""
                        capTextField = TextFieldValue("")
                        charFormats = emptyList()
                        paraAligns = listOf("L")
                        imagenesCapitulo.clear()
                        ventanaEscrituraCapitulo = false

                        if (publicarAhora || novelaInicial != null) {
                            onNovelaPublicada(novelaFinal)
                        } else {
                            mensajeAvisoLista = if (esPubPendiente) {
                                "Publicación pendiente programada correctamente."
                            } else {
                                "Novela pendiente guardada correctamente."
                            }
                            onNovelaGuardada(novelaIdPersistente)
                        }
                    },
                    onFailure = {
                        guardando = false
                        errorMsg = "Error al guardar en Firebase"
                    }
                )
            }

            OutlinedButton(
                onClick = { guardarConEstado(publicarAhora = false, fechaProg = 0L) },
                enabled = !guardando,
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Text(
                    text = if (novelaYaPublicada) "Guardar capítulo como borrador" else "Guardar como novela pendiente",
                    color = colors.purple,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            OutlinedButton(
                onClick = {
                    if (capTitulo.isBlank() || (capTextField.text.isBlank() && imagenesCapitulo.isEmpty())) {
                        errorMsg = "Escribe el nombre y el contenido del capítulo antes de programar."
                        return@OutlinedButton
                    }
                    val cal = Calendar.getInstance()
                    val picker = android.app.DatePickerDialog(
                        context,
                        { _, year, month, day ->
                            android.app.TimePickerDialog(
                                context,
                                { _, hour, minute ->
                                    val elegida = Calendar.getInstance().apply {
                                        set(year, month, day, hour, minute, 0)
                                    }.timeInMillis
                                    if (elegida <= System.currentTimeMillis()) {
                                        errorMsg = "Elige una fecha y hora futura."
                                    } else if (estaNovelaTieneTemporizador && capituloEditandoId == null && elegida <= limiteTemporizadorEstaNovela) {
                                        val fmt = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date(limiteTemporizadorEstaNovela))
                                        errorMsg = "Esta novela ya tiene programación pendiente; debes elegir una fecha y hora posterior al $fmt."
                                    } else {
                                        fechaProgramadaMillis = elegida
                                        errorMsg = ""
                                        guardarConEstado(publicarAhora = false, fechaProg = elegida)
                                    }
                                },
                                cal.get(Calendar.HOUR_OF_DAY),
                                cal.get(Calendar.MINUTE),
                                true
                            ).show()
                        },
                        cal.get(Calendar.YEAR),
                        cal.get(Calendar.MONTH),
                        cal.get(Calendar.DAY_OF_MONTH)
                    )
                    picker.datePicker.minDate = System.currentTimeMillis() - 1000L
                    picker.show()
                },
                enabled = !guardando,
                border = BorderStroke(1.dp, colors.purple),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Icon(Icons.Outlined.DateRange, contentDescription = null, tint = colors.purple, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                val textoProg = when {
                    fechaProgramadaMillis != null && novelaYaPublicada ->
                        "Capítulo programado (${SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()).format(Date(fechaProgramadaMillis!!))})"
                    fechaProgramadaMillis != null ->
                        "Publicación pendiente (${SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()).format(Date(fechaProgramadaMillis!!))})"
                    novelaYaPublicada ->
                        "Programar publicación de capítulo"
                    else ->
                        "Programar publicación pendiente"
                }
                Text(textoProg, color = colors.purple, fontWeight = FontWeight.Bold)
            }

            Spacer(modifier = Modifier.height(10.dp))

            Button(
                onClick = { guardarConEstado(publicarAhora = true, fechaProg = 0L) },
                enabled = !guardando,
                colors = ButtonDefaults.buttonColors(containerColor = colors.purple),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Text(
                    text = when {
                        guardando -> "Publicando..."
                        novelaYaPublicada -> "Publicar capítulo"
                        estaNovelaTieneTemporizador -> "Publicar novela ahora (cancelar temporizador)"
                        else -> "Publicar novela"
                    },
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

// ============================================================================
// RENDERIZADOR PARA LECTURA (SIN ETIQUETAS CRUDAS Y CON PÁRRAFOS / TRAMOS REALES)
// ============================================================================

@Composable
fun ContenidoCapituloConImagenes(
    contenido: String,
    textColor: Color,
    fontSize: androidx.compose.ui.unit.TextUnit = 16.sp,
    lineHeight: androidx.compose.ui.unit.TextUnit = 26.sp,
    fontFamily: FontFamily = FontFamily.Serif
) {
    val doc = remember(contenido) { parsearContenidoParaEditor(contenido) }
    val escalaLector = (fontSize.value / 16f).coerceIn(0.75f, 1.75f)
    val maxSpEnTexto = remember(doc) {
        doc.charFormats.maxOfOrNull { it.fontSizeSp } ?: doc.fontSizeSp
    }
    val efectivoLineHeight = ((maxSpEnTexto * escalaLector) + 10f).sp

    val annotatedTexto = remember(doc, textColor, escalaLector) {
        construirAnnotatedStringEnriquecido(
            texto = doc.textoPlano,
            charFormats = doc.charFormats,
            paraAligns = doc.paraAligns,
            defaultTextColor = textColor,
            escalaTamano = escalaLector
        )
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (annotatedTexto.text.isNotEmpty()) {
            Text(
                text = annotatedTexto,
                color = textColor,
                fontSize = fontSize,
                lineHeight = efectivoLineHeight,
                fontFamily = fontFamily,
                modifier = Modifier.fillMaxWidth()
            )
        }

        doc.imagenes.forEach { img ->
            val bmp = remember(img.base64) { ImageUtils.base64ToImageBitmap(img.base64) }
            if (bmp != null) {
                Image(
                    bitmap = bmp,
                    contentDescription = "Ilustración del capítulo",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(img.alturaDp.dp)
                        .clip(RoundedCornerShape(10.dp))
                )
            }
        }
    }
}