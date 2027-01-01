package com.example.businessos.ui.workspace

import com.example.businessos.ui.theme.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import com.example.businessos.ui.components.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.businessos.data.local.entity.BusinessEntity
import com.example.businessos.ui.util.AppLanguageManager
import com.example.businessos.ui.theme.AmberAccent
import com.example.businessos.ui.theme.CardBackground
import com.example.businessos.ui.theme.CardBorder
import com.example.businessos.ui.theme.DarkBackground
import com.example.businessos.ui.theme.DarkBorder
import com.example.businessos.ui.theme.DarkSurface
import com.example.businessos.ui.theme.DarkSurfaceElevated
import com.example.businessos.ui.theme.StatusRed
import com.example.businessos.ui.theme.TealAccent
import com.example.businessos.ui.theme.TextMuted
import com.example.businessos.ui.theme.TextOnAccent
import com.example.businessos.ui.theme.TextPrimary
import com.example.businessos.ui.theme.TextSecondary

@Composable
fun WorkspaceSwitcherScreen(
    viewModel: WorkspaceViewModel,
    onAddBusiness: () -> Unit,
    onWorkspaceSelected: () -> Unit,
    onLogout: () -> Unit
) {
    val session by viewModel.session.collectAsState()
    val businesses by viewModel.businesses.collectAsState()
    val errorMessage by viewModel.errorMessage.collectAsState()

    Surface(modifier = Modifier.fillMaxSize(), color = DarkBackground) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 18.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("B", fontFamily = androidx.compose.ui.text.font.FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 40.sp, color = com.example.businessos.ui.theme.Burgundy)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(AppLanguageManager.tr("Your businesses", "Biashara zako"), style = MaterialTheme.typography.headlineMedium, color = TextPrimary)
                        Text(AppLanguageManager.tr("Choose a business to manage", "Chagua biashara ya kusimamia"), style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                    }
                    IconButton(onClick = { viewModel.logout(onLogout) }) {
                        Icon(Icons.Default.Logout, contentDescription = AppLanguageManager.tr("Sign out", "Toka"), tint = TextMuted)
                    }
                }
            }
            if (errorMessage != null) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = StatusRed.copy(alpha = 0.10f)),
                        border = BorderStroke(1.dp, StatusRed.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(errorMessage ?: "", color = StatusRed, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                            TextButton(onClick = { viewModel.clearError() }) { Text(AppLanguageManager.tr("Dismiss", "Funga"), color = Color.White) }
                        }
                    }
                }
            }
            items(businesses, key = { it.id }) { biz ->
                BusinessCard(
                    business = biz,
                    isSelected = biz.id == session?.activeBusinessId,
                    onClick = { viewModel.switchWorkspace(biz.id) { onWorkspaceSelected() } }
                )
            }
            item {
                // Add a business: same card style as the others
                com.example.businessos.ui.warm.WarmCard(Modifier.clickable { onAddBusiness() }) {
                    Row(Modifier.fillMaxWidth().padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                        com.example.businessos.ui.warm.RoundArrow(Icons.Default.Add)
                        Spacer(Modifier.width(14.dp))
                        Column {
                            Text(AppLanguageManager.tr("Add a business", "Ongeza biashara"), fontFamily = androidx.compose.ui.text.font.FontFamily.Serif, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, color = TextPrimary)
                            Text(AppLanguageManager.tr("Auto garage or leather shop", "Gereji au duka la ngozi"), color = TextSecondary, fontSize = 14.sp)
                        }
                    }
                }
            }
            item {
                // Locked "Coming soon" card
                Box(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(com.example.businessos.ui.theme.TanBanner).padding(vertical = 26.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Default.Lock, contentDescription = null, tint = com.example.businessos.ui.theme.LeatherBrown, modifier = Modifier.size(34.dp))
                        Spacer(Modifier.height(8.dp))
                        Text(AppLanguageManager.tr("Coming soon", "Inakuja hivi karibuni"), fontFamily = androidx.compose.ui.text.font.FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 22.sp, color = TextPrimary)
                        Text(AppLanguageManager.tr("More ways to grow your business.", "Njia zaidi za kukuza biashara yako."), color = TextSecondary, fontSize = 14.sp)
                    }
                }
            }
        }
    }
}

@Composable
fun BusinessCard(
    business: BusinessEntity,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val isGarage = business.isGarageEnabled && !business.isShopEnabled
    val barColor = if (isGarage) com.example.businessos.ui.theme.LeatherBrown else com.example.businessos.ui.theme.LeatherOrange
    val isPractice = business.isPracticeEnabled
    val tagline = if (isPractice) AppLanguageManager.tr("Your diary and your books.", "Ratiba yako na vitabu vyako.")
        else if (isGarage) AppLanguageManager.tr("Cars. Skills. A smoother day.", "Magari. Ujuzi. Siku nyepesi.")
        else AppLanguageManager.tr("From craft to customers.", "Kutoka ufundi hadi wateja.")
    val subline = if (isPractice) AppLanguageManager.tr("Every session accounted for.", "Kila kipindi kinahesabiwa.")
        else if (isGarage) AppLanguageManager.tr("Keep them moving.", "Yaendelee kutembea.")
        else AppLanguageManager.tr("Make it count.", "Fanya ihesabike.")
    com.example.businessos.ui.warm.WarmCard(Modifier.clickable { onClick() }) {
        Column {
            Row(
                Modifier.fillMaxWidth().background(barColor).padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(business.name, fontFamily = androidx.compose.ui.text.font.FontFamily.Serif, fontWeight = FontWeight.SemiBold, fontSize = 20.sp, color = com.example.businessos.ui.theme.CreamText, maxLines = 1)
                    Text(if (isPractice) AppLanguageManager.tr("Counselling practice", "Kliniki ya ushauri") else if (isGarage) AppLanguageManager.tr("Auto garage", "Gereji") else AppLanguageManager.tr("Leather shop", "Duka la ngozi"), fontSize = 13.sp, color = com.example.businessos.ui.theme.CreamText.copy(alpha = 0.8f))
                }
                com.example.businessos.ui.components.BusinessLogo(business.id, size = 36.dp)
            }
            Column(Modifier.padding(12.dp)) {
                com.example.businessos.ui.warm.LeatherPanel(Modifier.fillMaxWidth().height(110.dp), dark = isGarage) {
                    Icon(if (isGarage) Icons.Default.Build else Icons.Default.Storefront, contentDescription = null, tint = com.example.businessos.ui.theme.Brass.copy(alpha = 0.55f), modifier = Modifier.size(52.dp))
                }
                Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(tagline, color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                        Text(subline, color = TextSecondary, fontSize = 13.sp)
                        if (isSelected) Text(AppLanguageManager.tr("Open now", "Imefunguliwa"), color = com.example.businessos.ui.theme.Burgundy, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                    com.example.businessos.ui.warm.RoundArrow(Icons.Default.ChevronRight)
                }
            }
        }
    }
}

@Composable
internal fun ModuleChoiceRow(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(DarkSurfaceElevated)
            .clickable { onCheckedChange(!checked) }
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = CheckboxDefaults.colors(checkedColor = AmberAccent)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Column {
            Text(title, fontWeight = FontWeight.Bold, color = TextPrimary)
            Text(description, fontSize = 14.sp, color = TextSecondary)
        }
    }
}
