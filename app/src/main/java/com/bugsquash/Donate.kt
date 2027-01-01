package com.bugsquash

import android.util.Log
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Text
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.common.BitMatrix
import com.google.zxing.qrcode.QRCodeWriter
import kotlinx.coroutines.delay

private const val QR_QUIET_MODULES = 2

private val BTC_ADDRESS = Regex("^(bc1[02-9ac-hj-np-z]{11,71}|[13][1-9A-HJ-NP-Za-km-z]{25,34})$")
private val ETH_ADDRESS = Regex("^0x[0-9a-fA-F]{40}$")

data class Wallet(val name: String, val scheme: String, val address: String) {
    val uri get() = "$scheme:$address"
}

fun walletsFromBuild(): List<Wallet> = listOfNotNull(
    wallet("Bitcoin", "bitcoin", "btc", BuildConfig.DONATE_BTC, BTC_ADDRESS),
    wallet("Ethereum", "ethereum", "eth", BuildConfig.DONATE_ETH, ETH_ADDRESS),
)

private fun wallet(name: String, scheme: String, key: String, address: String, format: Regex): Wallet? {
    val trimmed = address.trim()
    if (trimmed.isEmpty()) return null
    if (!format.matches(trimmed)) {
        Log.w("Donate", "bugsquash.donate.$key '$trimmed' is not a valid $name address, hiding it")
        return null
    }
    return Wallet(name, scheme, trimmed)
}

@Composable
fun DonateOverlay(wallets: List<Wallet>, onClose: () -> Unit) {
    var picked by remember { mutableIntStateOf(0) }
    var copied by remember { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current
    val wallet = wallets[picked]
    LaunchedEffect(copied) {
        if (!copied) return@LaunchedEffect
        delay(1800)
        copied = false
    }
    Scrim(maxWidth = 640.dp, dim = 0.85f) {
        Row(horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically) {
            QrCode(wallet.uri, Modifier.size(190.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("SUPPORT THE DEV", color = C.gold, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.4.sp)
                Text("Enjoying Bug Squash? Send any amount of crypto.", color = C.ink, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
                if (wallets.size > 1) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        wallets.forEachIndexed { i, w ->
                            ActionButton(w.name, color = if (i == picked) C.player else C.line, height = 34.dp) {
                                picked = i
                                copied = false
                            }
                        }
                    }
                } else {
                    Text(wallet.name, color = C.ink, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
                SelectionContainer {
                    Text(
                        wallet.address,
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(C.code)
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        color = C.ink, fontFamily = FontFamily.Monospace, fontSize = 12.sp,
                    )
                }
                Text("Only send ${wallet.name} to this address. Other coins or networks are lost.", color = C.muted, fontSize = 12.sp, lineHeight = 16.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ActionButton(if (copied) "Copied" else "Copy address", Modifier.weight(1f), color = if (copied) C.good else C.player, height = 42.dp) {
                        clipboard.setText(AnnotatedString(wallet.address))
                        copied = true
                    }
                    ActionButton("Close", Modifier.weight(1f), color = C.line, height = 42.dp, onClick = onClose)
                }
            }
        }
    }
}

@Composable
private fun QrCode(text: String, modifier: Modifier) {
    val matrix = remember(text) { qrMatrix(text) }
    Canvas(
        modifier
            .clip(RoundedCornerShape(10.dp))
            .background(Color.White),
    ) {
        val modules = matrix.width + QR_QUIET_MODULES * 2
        val cell = size.minDimension / modules
        for (y in 0 until matrix.height) {
            for (x in 0 until matrix.width) {
                if (!matrix[x, y]) continue
                drawRect(
                    Color.Black,
                    Offset((x + QR_QUIET_MODULES) * cell, (y + QR_QUIET_MODULES) * cell),
                    Size(cell + 0.5f, cell + 0.5f),
                )
            }
        }
    }
}

private fun qrMatrix(text: String): BitMatrix =
    QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0, mapOf(EncodeHintType.MARGIN to 0))
