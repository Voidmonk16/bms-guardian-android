package com.bmsguardian.app.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bmsguardian.app.ble.GattManager
import com.bmsguardian.app.util.BmsDeviceFilter
import java.util.concurrent.TimeUnit

// ─── Indian flag colours ──────────────────────────────────────────────────────
private val IndiaOrange = Color(0xFFFF9933)
private val IndiaWhite  = Color(0xFFFFFFFF)
private val IndiaGreen  = Color(0xFF138808)
private val IndiaNavy   = Color(0xFF000080)

// ─── Language strings ─────────────────────────────────────────────────────────
private val strings = mapOf(
    "en" to mapOf(
        "subtitle" to "E-Rickshaw Battery Protection",
        "status_protected" to "🛡️  Vehicle Protected",
        "status_scanning" to "🔍  Scanning...",
        "status_reconnecting" to "⚡  Reconnecting...",
        "status_not_protected" to "⭕  Not Protected",
        "status_bluetooth_off" to "📵  Bluetooth Off",
        "status_attack" to "🚨  Attack Detected!",
        "btn_start" to "Start Protection",
        "btn_enable_bt" to "Enable BT & Start",
        "btn_stop" to "Stop",
        "btn_battery" to "Battery Optimization Setup",
        "info" to "BMS Guardian holds your battery's Bluetooth channel open, blocking attackers from connecting and disabling your vehicle.",
        "bt_off_warning" to "📶 Bluetooth is off. Tap Start to enable it.",
        "attack_warning" to "Unexpected connection detected! Check your vehicle.",
        "device" to "Device",
        "connected_for" to "Connected for",
        "manufacturer" to "Type",
        "guidance_channel_lock_title" to "⚡ Channel Lock Active",
        "guidance_channel_lock_body" to "Your BMS does not support hardware passwords. BMS Guardian is holding the Bluetooth channel to block attackers. Keep this app running at all times.",
        "guidance_jbd_title" to "🔒 Extra Protection Available",
        "guidance_jbd_body" to "Your BMS supports a permanent hardware password. Setting one in the official Xiaoxiang BMS app will block attackers even when BMS Guardian is not running.",
        "guidance_jbd_btn" to "Open Xiaoxiang App",
    ),
    "hi" to mapOf(
        "subtitle" to "ई-रिक्शा बैटरी सुरक्षा",
        "status_protected" to "🛡️  वाहन सुरक्षित है",
        "status_scanning" to "🔍  खोज जारी है...",
        "status_reconnecting" to "⚡  फिर से जोड़ा जा रहा है...",
        "status_not_protected" to "⭕  सुरक्षित नहीं",
        "status_bluetooth_off" to "📵  ब्लूटूथ बंद है",
        "status_attack" to "🚨  हमला पकड़ा गया!",
        "btn_start" to "सुरक्षा शुरू करें",
        "btn_enable_bt" to "ब्लूटूथ चालू करें और शुरू करें",
        "btn_stop" to "बंद करें",
        "btn_battery" to "बैटरी सेटिंग सेटअप",
        "info" to "BMS गार्जियन आपकी बैटरी का ब्लूटूथ चैनल खुला रखता है, जिससे हमलावर कनेक्ट नहीं कर पाते।",
        "bt_off_warning" to "📶 ब्लूटूथ बंद है। शुरू करें दबाएं।",
        "attack_warning" to "अनजान कनेक्शन मिला! अपना वाहन जांचें।",
        "device" to "डिवाइस",
        "connected_for" to "जुड़े हुए",
        "manufacturer" to "प्रकार",
        "guidance_channel_lock_title" to "⚡ चैनल लॉक सक्रिय",
        "guidance_channel_lock_body" to "आपका BMS हार्डवेयर पासवर्ड सपोर्ट नहीं करता। BMS गार्जियन ब्लूटूथ चैनल पकड़े हुए है। इसे हमेशा चालू रखें।",
        "guidance_jbd_title" to "🔒 अतिरिक्त सुरक्षा उपलब्ध है",
        "guidance_jbd_body" to "आपका BMS हार्डवेयर पासवर्ड सपोर्ट करता है। Xiaoxiang BMS ऐप में पासवर्ड लगाएं — इससे BMS गार्जियन बंद होने पर भी सुरक्षा रहेगी।",
        "guidance_jbd_btn" to "Xiaoxiang ऐप खोलें",
    ),
    "bn" to mapOf(
        "subtitle" to "ই-রিকশা ব্যাটারি সুরক্ষা",
        "status_protected" to "🛡️  যানবাহন সুরক্ষিত",
        "status_scanning" to "🔍  খোঁজা হচ্ছে...",
        "status_reconnecting" to "⚡  পুনরায় সংযোগ হচ্ছে...",
        "status_not_protected" to "⭕  সুরক্ষিত নয়",
        "status_bluetooth_off" to "📵  ব্লুটুথ বন্ধ",
        "status_attack" to "🚨  আক্রমণ সনাক্ত!",
        "btn_start" to "সুরক্ষা শুরু করুন",
        "btn_enable_bt" to "ব্লুটুথ চালু করুন ও শুরু করুন",
        "btn_stop" to "বন্ধ করুন",
        "btn_battery" to "ব্যাটারি সেটিং সেটআপ",
        "info" to "BMS গার্ডিয়ান আপনার ব্যাটারির ব্লুটুথ চ্যানেল ধরে রাখে, যাতে আক্রমণকারী সংযোগ করতে না পারে।",
        "bt_off_warning" to "📶 ব্লুটুথ বন্ধ আছে। শুরু করুন চাপুন।",
        "attack_warning" to "অজানা সংযোগ পাওয়া গেছে! আপনার যানবাহন পরীক্ষা করুন।",
        "device" to "ডিভাইস",
        "connected_for" to "সংযুক্ত",
        "manufacturer" to "ধরন",
        "guidance_channel_lock_title" to "⚡ চ্যানেল লক সক্রিয়",
        "guidance_channel_lock_body" to "আপনার BMS হার্ডওয়্যার পাসওয়ার্ড সমর্থন করে না। BMS গার্ডিয়ান ব্লুটুথ চ্যানেল ধরে রেখেছে। সবসময় চালু রাখুন।",
        "guidance_jbd_title" to "🔒 অতিরিক্ত সুরক্ষা পাওয়া যাচ্ছে",
        "guidance_jbd_body" to "আপনার BMS হার্ডওয়্যার পাসওয়ার্ড সমর্থন করে। Xiaoxiang BMS অ্যাপে পাসওয়ার্ড দিন — BMS গার্ডিয়ান বন্ধ থাকলেও সুরক্ষিত থাকবেন।",
        "guidance_jbd_btn" to "Xiaoxiang অ্যাপ খুলুন",
    )
)

private val languageNames = mapOf(
    "en" to "English",
    "hi" to "हिंदी",
    "bn" to "বাংলা"
)

private const val XIAOXIANG_PLAY_URL =
    "https://play.google.com/store/apps/details?id=com.grabwire.bms"

private fun formatDuration(ms: Long): String {
    val minutes = TimeUnit.MILLISECONDS.toMinutes(ms)
    val hours = TimeUnit.MILLISECONDS.toHours(ms)
    return when {
        hours >= 1 -> "${hours}h ${minutes % 60}m"
        minutes >= 1 -> "${minutes}m"
        else -> "<1m"
    }
}

private fun manufacturerDisplayName(manufacturer: BmsDeviceFilter.BmsManufacturer?): String? {
    return when (manufacturer) {
        BmsDeviceFilter.BmsManufacturer.CHANNEL_LOCK_ONLY -> "Daly / Grenergy / Generic"
        BmsDeviceFilter.BmsManufacturer.JBD -> "JBD / Overkill Solar"
        BmsDeviceFilter.BmsManufacturer.UNKNOWN -> null
        null -> null
    }
}

@Composable
fun TricolourAccent(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(3.dp)
            .clip(RoundedCornerShape(2.dp))
    ) {
        Box(modifier = Modifier.weight(1f).height(3.dp).background(IndiaOrange))
        Box(modifier = Modifier.weight(1f).height(3.dp).background(IndiaWhite.copy(alpha = 0.85f)))
        Box(modifier = Modifier.weight(1f).height(3.dp).background(IndiaGreen))
    }
}

@Composable
fun HomeScreen(
    connectionState: GattManager.ConnectionState,
    connectedDeviceName: String?,
    connectedDeviceMac: String?,
    attackDetected: Boolean,
    bluetoothEnabled: Boolean,
    isMultiConnectionModule: Boolean,
    selectedLanguage: String,
    detectedManufacturer: BmsDeviceFilter.BmsManufacturer?,
    connectionTimestamp: Long?,
    onLanguageSelected: (String) -> Unit,
    onStartProtection: () -> Unit,
    onStopProtection: () -> Unit,
    onSetupBatteryOptimization: () -> Unit
) {
    val lang = strings[selectedLanguage] ?: strings["en"]!!
    val uriHandler = LocalUriHandler.current

    val backgroundColor by animateColorAsState(
        targetValue = when {
            attackDetected -> Color(0xFF2A0000)
            connectionState == GattManager.ConnectionState.CONNECTED -> Color(0xFF061A06)
            else -> Color(0xFF07071A)
        },
        animationSpec = tween(600),
        label = "background"
    )

    val bgGradient = Brush.verticalGradient(
        colors = listOf(
            backgroundColor,
            backgroundColor.copy(alpha = 0.85f),
            Color(0xFF000000).copy(alpha = 0.6f)
        )
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(brush = bgGradient)
            .padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {

        // ── Header ───────────────────────────────────────────────────────────
        Column(modifier = Modifier.fillMaxWidth()) {
            Spacer(modifier = Modifier.height(40.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .background(IndiaNavy, CircleShape)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            "BMS Guardian",
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                    Text(
                        lang["subtitle"]!!,
                        fontSize = 11.sp,
                        color = Color(0xFF9E9E9E)
                    )
                }
                LanguageSwitcher(
                    selectedLanguage = selectedLanguage,
                    onLanguageSelected = onLanguageSelected
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            TricolourAccent()
        }

        // ── Status Orb ───────────────────────────────────────────────────────
        StatusOrb(
            connectionState = connectionState,
            attackDetected = attackDetected,
            bluetoothEnabled = bluetoothEnabled
        )

        // ── Bottom cards + buttons ───────────────────────────────────────────
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {

            // Manufacturer guidance
            if (connectionState == GattManager.ConnectionState.CONNECTED &&
                detectedManufacturer != null && !attackDetected
            ) {
                ManufacturerGuidanceCard(
                    manufacturer = detectedManufacturer,
                    lang = lang,
                    onXiaoxiangClick = {
                        try { uriHandler.openUri(XIAOXIANG_PLAY_URL) } catch (_: Exception) {}
                    }
                )
            }

            // Multi-connection warning
            if (isMultiConnectionModule && connectionState == GattManager.ConnectionState.CONNECTED) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF2D1B00))
                ) {
                    Text(
                        modifier = Modifier.padding(14.dp),
                        text = "⚠️ Your BMS module supports multiple connections. Channel lock may not fully block attackers. Hardware dongle strongly recommended.",
                        fontSize = 12.sp,
                        color = Color(0xFFFFB74D),
                        lineHeight = 18.sp
                    )
                }
            }

            // Bluetooth off warning
            if (!bluetoothEnabled) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF2A1000))
                ) {
                    Text(
                        modifier = Modifier.padding(14.dp),
                        text = lang["bt_off_warning"]!!,
                        fontSize = 13.sp,
                        color = Color(0xFFFF9800),
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            // Status card
            val statusBorderColor = when {
                !bluetoothEnabled -> Color(0xFFFF9800)
                attackDetected -> Color(0xFFFF5252)
                connectionState == GattManager.ConnectionState.CONNECTED -> IndiaGreen
                connectionState == GattManager.ConnectionState.RECONNECTING -> Color(0xFFFF9800)
                else -> Color(0xFF3A3A5A)
            }

            Row(modifier = Modifier.fillMaxWidth()) {
                Box(
                    modifier = Modifier
                        .width(4.dp)
                        .height(if (connectedDeviceName != null) 90.dp else 56.dp)
                        .clip(RoundedCornerShape(topStart = 16.dp, bottomStart = 16.dp))
                        .background(statusBorderColor)
                )
                Card(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(
                        topStart = 0.dp, bottomStart = 0.dp,
                        topEnd = 16.dp, bottomEnd = 16.dp
                    ),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF12122A))
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = when {
                                !bluetoothEnabled -> lang["status_bluetooth_off"]!!
                                attackDetected -> lang["status_attack"]!!
                                connectionState == GattManager.ConnectionState.CONNECTED -> lang["status_protected"]!!
                                connectionState == GattManager.ConnectionState.CONNECTING -> lang["status_scanning"]!!
                                connectionState == GattManager.ConnectionState.RECONNECTING -> lang["status_reconnecting"]!!
                                else -> lang["status_not_protected"]!!
                            },
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = statusBorderColor
                        )

                        if (connectedDeviceName != null) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                "${lang["device"]}: $connectedDeviceName",
                                fontSize = 12.sp,
                                color = Color(0xFFB0B0C8)
                            )
                            val mfgName = manufacturerDisplayName(detectedManufacturer)
                            if (mfgName != null)
                                Text(
                                    "${lang["manufacturer"]}: $mfgName",
                                    fontSize = 12.sp,
                                    color = Color(0xFF7A7A9A)
                                )
                        }

                        if (connectionTimestamp != null &&
                            connectionState == GattManager.ConnectionState.CONNECTED
                        ) {
                            Spacer(modifier = Modifier.height(4.dp))
                            val elapsed = System.currentTimeMillis() - connectionTimestamp
                            Text(
                                "${lang["connected_for"]}: ${formatDuration(elapsed)}",
                                fontSize = 11.sp,
                                color = IndiaGreen.copy(alpha = 0.8f)
                            )
                        }

                        if (attackDetected) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = lang["attack_warning"]!!,
                                fontSize = 12.sp,
                                color = Color(0xFFFF5252),
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }

            // Info card
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF0E0E22))
            ) {
                Text(
                    modifier = Modifier.padding(14.dp),
                    text = lang["info"]!!,
                    fontSize = 11.sp,
                    color = Color(0xFF6E6E8E),
                    textAlign = TextAlign.Start,
                    lineHeight = 17.sp
                )
            }

            // Start / Stop
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onStartProtection,
                    modifier = Modifier.weight(1f),
                    enabled = connectionState == GattManager.ConnectionState.DISCONNECTED,
                    colors = ButtonDefaults.buttonColors(containerColor = IndiaGreen),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(
                        if (!bluetoothEnabled) lang["btn_enable_bt"]!! else lang["btn_start"]!!,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = Color.White
                    )
                }
                Button(
                    onClick = onStopProtection,
                    modifier = Modifier.weight(1f),
                    enabled = connectionState != GattManager.ConnectionState.DISCONNECTED,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFB71C1C)),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(
                        lang["btn_stop"]!!,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
            }

            // Battery setup
            Button(
                onClick = onSetupBatteryOptimization,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = IndiaNavy),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(
                    lang["btn_battery"]!!,
                    fontWeight = FontWeight.Medium,
                    fontSize = 13.sp,
                    color = Color.White
                )
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
fun ManufacturerGuidanceCard(
    manufacturer: BmsDeviceFilter.BmsManufacturer,
    lang: Map<String, String>,
    onXiaoxiangClick: () -> Unit
) {
    when (manufacturer) {
        BmsDeviceFilter.BmsManufacturer.CHANNEL_LOCK_ONLY -> {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF0D2137))
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        lang["guidance_channel_lock_title"]!!,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF64B5F6)
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        lang["guidance_channel_lock_body"]!!,
                        fontSize = 12.sp,
                        color = Color(0xFF90CAF9),
                        lineHeight = 18.sp
                    )
                }
            }
        }

        BmsDeviceFilter.BmsManufacturer.JBD -> {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF0A2E0A))
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        lang["guidance_jbd_title"]!!,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = IndiaGreen
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        lang["guidance_jbd_body"]!!,
                        fontSize = 12.sp,
                        color = Color(0xFFA5D6A7),
                        lineHeight = 18.sp
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = onXiaoxiangClick,
                        colors = ButtonDefaults.buttonColors(containerColor = IndiaGreen),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(
                            lang["guidance_jbd_btn"]!!,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }
            }
        }

        BmsDeviceFilter.BmsManufacturer.UNKNOWN -> {}
    }
}

@Composable
fun LanguageSwitcher(
    selectedLanguage: String,
    onLanguageSelected: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }

    Box {
        Card(
            modifier = Modifier.clickable { expanded = true },
            shape = RoundedCornerShape(8.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF12122A))
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(modifier = Modifier.size(5.dp).background(IndiaOrange, CircleShape))
                Box(modifier = Modifier.size(5.dp).background(IndiaWhite.copy(alpha = 0.7f), CircleShape))
                Box(modifier = Modifier.size(5.dp).background(IndiaGreen, CircleShape))
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = languageNames[selectedLanguage] ?: "EN",
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            languageNames.forEach { (code, name) ->
                DropdownMenuItem(
                    text = { Text(name) },
                    onClick = {
                        onLanguageSelected(code)
                        expanded = false
                    }
                )
            }
        }
    }
}

@Composable
fun StatusOrb(
    connectionState: GattManager.ConnectionState,
    attackDetected: Boolean,
    bluetoothEnabled: Boolean
) {
    val infiniteTransition = rememberInfiniteTransition(label = "orb")
    val scale by infiniteTransition.animateFloat(
        initialValue = 0.95f,
        targetValue = 1.05f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200),
            repeatMode = RepeatMode.Reverse
        ),
        label = "scale"
    )

    val orbColor = when {
        !bluetoothEnabled -> Color(0xFF424242)
        attackDetected -> Color(0xFFFF5252)
        connectionState == GattManager.ConnectionState.CONNECTED -> IndiaGreen
        connectionState == GattManager.ConnectionState.RECONNECTING -> IndiaOrange
        connectionState == GattManager.ConnectionState.CONNECTING -> Color(0xFF2196F3)
        else -> Color(0xFF2A2A4A)
    }

    val shouldPulse = connectionState == GattManager.ConnectionState.CONNECTED && !attackDetected

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(180.dp)
            .scale(if (shouldPulse) scale else 1f)
    ) {
        Box(
            modifier = Modifier
                .size(180.dp)
                .background(orbColor.copy(alpha = 0.10f), CircleShape)
        )
        Box(
            modifier = Modifier
                .size(140.dp)
                .background(orbColor.copy(alpha = 0.20f), CircleShape)
        )
        Box(
            modifier = Modifier
                .size(100.dp)
                .background(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            orbColor.copy(alpha = 1f),
                            orbColor.copy(alpha = 0.75f)
                        )
                    ),
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = when {
                    !bluetoothEnabled -> "📵"
                    attackDetected -> "🚨"
                    connectionState == GattManager.ConnectionState.CONNECTED -> "🛡️"
                    connectionState == GattManager.ConnectionState.CONNECTING -> "🔍"
                    connectionState == GattManager.ConnectionState.RECONNECTING -> "⚡"
                    else -> "○"
                },
                fontSize = 36.sp
            )
        }
    }
}