package com.example.myapplication

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun SeparadorOrnamental(
    color: Color,
    modifier: Modifier = Modifier
) {
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(22.dp)
    ) {
        val w = size.width
        val h = size.height
        val cy = h / 2f
        val cx = w / 2f

        drawLine(
            color = color.copy(alpha = 0.45f),
            start = Offset(w * 0.08f, cy),
            end = Offset(cx - 28f, cy),
            strokeWidth = 1.5f
        )
        drawLine(
            color = color.copy(alpha = 0.45f),
            start = Offset(cx + 28f, cy),
            end = Offset(w * 0.92f, cy),
            strokeWidth = 1.5f
        )

        val rombo = Path().apply {
            moveTo(cx, cy - 7f)
            lineTo(cx + 10f, cy)
            lineTo(cx, cy + 7f)
            lineTo(cx - 10f, cy)
            close()
        }
        drawPath(path = rombo, color = color, style = Stroke(width = 2f))

        drawCircle(color = color, radius = 3f, center = Offset(cx - 18f, cy))
        drawCircle(color = color, radius = 3f, center = Offset(cx + 18f, cy))
    }
}

@Composable
fun EncabezadoOrnamental(
    genero: String,
    tituloNovela: String,
    tituloCapitulo: String,
    colorAcento: Color,
    colorTexto: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (genero.isNotBlank()) {
            Text(
                text = genero.uppercase(),
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.5.sp,
                color = colorAcento,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(4.dp))
        }
        Text(
            text = tituloNovela,
            fontFamily = FontFamily.Serif,
            fontSize = 14.sp,
            color = colorTexto.copy(alpha = 0.75f),
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = tituloCapitulo,
            fontFamily = FontFamily.Serif,
            fontWeight = FontWeight.Bold,
            fontSize = 22.sp,
            color = colorTexto,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(10.dp))
        SeparadorOrnamental(color = colorAcento)
    }
}

@Composable
fun TextoCapitularDecorado(
    contenido: String,
    colorAcento: Color,
    colorTexto: Color,
    tamanoTexto: Float = 16f
) {
    val regexImg = remember { Regex("""\[IMG:(\d+):([A-Za-z0-9+/=]+)\]""") }
    val bloques = remember(contenido) {
        val resultado = mutableListOf<Triple<Boolean, String, Int>>()
        var ultimoIndice = 0
        for (match in regexImg.findAll(contenido)) {
            if (match.range.first > ultimoIndice) {
                val textoPrevio = contenido.substring(ultimoIndice, match.range.first).trim()
                if (textoPrevio.isNotEmpty()) {
                    resultado.add(Triple(false, textoPrevio, 0))
                }
            }
            val alto = (match.groupValues[1].toIntOrNull() ?: 220).coerceIn(100, 420)
            val b64 = match.groupValues[2]
            resultado.add(Triple(true, b64, alto))
            ultimoIndice = match.range.last + 1
        }
        if (ultimoIndice < contenido.length) {
            val textoRestante = contenido.substring(ultimoIndice).trim()
            if (textoRestante.isNotEmpty()) {
                resultado.add(Triple(false, textoRestante, 0))
            }
        }
        resultado
    }

    var primerBloqueTextoMostrado = false

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        bloques.forEach { (esImagen, dato, altoDp) ->
            if (esImagen) {
                val bmp = remember(dato) { ImageUtils.base64ToImageBitmap(dato) }
                if (bmp != null) {
                    Image(
                        bitmap = bmp,
                        contentDescription = "Ilustración del capítulo",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(altoDp.dp)
                            .clip(RoundedCornerShape(10.dp))
                    )
                }
            } else {
                if (!primerBloqueTextoMostrado && dato.isNotEmpty()) {
                    primerBloqueTextoMostrado = true
                    val textoDecorado = buildAnnotatedString {
                        withStyle(
                            SpanStyle(
                                color = colorAcento,
                                fontSize = (tamanoTexto * 2.1f).sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Serif
                            )
                        ) {
                            append(dato.first().toString())
                        }
                        append(dato.drop(1))
                    }
                    Text(
                        text = textoDecorado,
                        color = colorTexto,
                        fontSize = tamanoTexto.sp,
                        lineHeight = (tamanoTexto * 1.6f).sp,
                        fontFamily = FontFamily.Serif
                    )
                } else {
                    Text(
                        text = dato,
                        color = colorTexto,
                        fontSize = tamanoTexto.sp,
                        lineHeight = (tamanoTexto * 1.6f).sp,
                        fontFamily = FontFamily.Serif
                    )
                }
            }
        }
    }
}