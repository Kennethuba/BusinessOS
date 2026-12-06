package com.example.businessos.ui.warm

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Person
import com.example.businessos.ui.components.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.animation.core.Animatable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.businessos.ui.theme.Brass
import com.example.businessos.ui.theme.Burgundy
import com.example.businessos.ui.theme.DarkBackground
import com.example.businessos.ui.theme.TextPrimary
import com.example.businessos.ui.theme.TextSecondary
import com.example.businessos.ui.util.AppLanguageManager.tr

/** Opening screen: leather panel on top, cream sheet with the name and the two ways in. */
@Composable
fun WelcomeScreen(onNewUser: () -> Unit, onExistingUser: () -> Unit) {
    val appear = remember { Animatable(0f) }
    LaunchedEffect(Unit) { appear.animateTo(1f, androidx.compose.animation.core.tween(900)) }

    Box(Modifier.fillMaxSize().background(DarkBackground)) {
        // Leather desk panel (stands in for the photo)
        Box(
            Modifier.fillMaxWidth().fillMaxHeight(0.58f).background(
                Brush.linearGradient(listOf(Color(0xFF2B2420), Color(0xFF55443A), Color(0xFF2A211D)))
            )
        )
        // Cream sheet with a wavy top edge
        Canvas(Modifier.fillMaxSize()) {
            val top = size.height * 0.50f
            val path = Path().apply {
                moveTo(0f, top + 40f)
                cubicTo(size.width * 0.25f, top - 40f, size.width * 0.55f, top + 90f, size.width, top - 10f)
                lineTo(size.width, size.height); lineTo(0f, size.height); close()
            }
            drawPath(path, Color(0xFFF4ECDF))
        }
        Column(
            Modifier.fillMaxSize().padding(horizontal = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Bottom
        ) {
            Text(
                "Business\nIs", textAlign = TextAlign.Center, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold,
                fontSize = 52.sp, lineHeight = 56.sp, color = TextPrimary,
                modifier = Modifier.padding(bottom = 10.dp)
            )
            Text(
                tr("PEOPLE · WORK · PROGRESS", "WATU · KAZI · MAENDELEO"),
                fontSize = 13.sp, letterSpacing = 3.sp, color = TextSecondary, textAlign = TextAlign.Center
            )
            Button(
                onClick = onNewUser,
                modifier = Modifier.fillMaxWidth().height(58.dp).padding(top = 0.dp),
                shape = RoundedCornerShape(30.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Burgundy, contentColor = Color.White)
            ) {
                Icon(Icons.Default.Person, contentDescription = null, modifier = Modifier.size(20.dp))
                Text("  " + tr("New user", "Mtumiaji mpya"), fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            }
            Row(
                Modifier.padding(top = 18.dp, bottom = 56.dp).clickable { onExistingUser() }.padding(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(tr("Existing user", "Nina akaunti"), fontSize = 17.sp, color = TextPrimary)
                Icon(Icons.Default.ChevronRight, contentDescription = null, tint = TextPrimary)
            }
        }
    }
}
