package br.com.vm.impressoralive

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.app.DownloadManager
import android.content.Intent
import android.os.Environment
import android.net.Uri as AndroidUri
import android.provider.Settings
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import org.json.JSONObject
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipInputStream
import android.speech.tts.TextToSpeech
import android.media.AudioManager
import android.media.ToneGenerator
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.URL
import androidx.compose.runtime.DisposableEffect
import java.text.SimpleDateFormat
import java.util.*

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { VMTheme { PrinterHome() } }
    }
}

data class PrintJob(val name: String, val type: String, val time: String, val photo: Uri? = null, val image: Bitmap? = null, val photoUrl: String? = null, val detail: String? = null, val emoji: String? = null)

@Composable
fun VMTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Color(0xFF00D9FF),
            secondary = Color(0xFFFF3D9A),
            background = Color(0xFF080B14),
            surface = Color(0xFF111827)
        ),
        content = content
    )
}

@Composable
fun PrinterHome() {
    var jobs by remember {
        mutableStateOf(listOf(
            PrintJob("Maria Silva", "NOVO SEGUIDOR", "07:21"),
            PrintJob("João Santos", "CURTIU A LIVE", "07:20"),
            PrintJob("Ana Souza", "PRESENTE", "07:18")
        ))
    }
    var printing by remember { mutableStateOf(false) }
    var paperCount by remember { mutableIntStateOf(3) }
    val prefsContext = LocalContext.current
    val prefs = remember { prefsContext.getSharedPreferences("vm-impressora", android.content.Context.MODE_PRIVATE) }
    var username by remember { mutableStateOf(prefs.getString("username", "@vilson_vibes") ?: "@vilson_vibes") }
    var bridgeUrl by remember { mutableStateOf(prefs.getString("bridgeUrl", "wss://vm-impressora-live.onrender.com/") ?: "wss://vm-impressora-live.onrender.com/") }
    var connectionStatus by remember { mutableStateOf("DESLIGADO") }
    val bridgeClient = remember { TikTokBridgeClient() }
    var voiceThanks by remember { mutableStateOf(prefs.getBoolean("voiceThanks", true)) }
    val context = LocalContext.current
    var ttsReady by remember { mutableStateOf(false) }
    val tts = remember {
        TextToSpeech(context) { status -> ttsReady = status == TextToSpeech.SUCCESS }
    }
    LaunchedEffect(ttsReady) {
        if (ttsReady) {
            tts.language = Locale("pt", "BR")
            tts.setSpeechRate(1.05f)
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            bridgeClient.disconnect()
            tts.stop()
            tts.shutdown()
        }
    }
    val speakThanks: (String) -> Unit = { phrase ->
        if (voiceThanks && ttsReady) {
            tts.speak(phrase, TextToSpeech.QUEUE_ADD, null, "vm-thanks")
        }
    }
    var lastLikePrintMs by remember { mutableStateOf(0L) }
    var participants by remember { mutableStateOf<Map<String, Int>>(emptyMap()) }
    var sessionFollowers by remember { mutableIntStateOf(0) }
    var raffleWinner by remember { mutableStateOf<String?>(null) }
    var palavraCategoria by remember { mutableStateOf("") }
    var palavraSecreta by remember { mutableStateOf("") }
    var palavraVencedor by remember { mutableStateOf<String?>(null) }
    val palavrasJogo = remember { listOf(
        "animal" to "tigre", "animal" to "elefante", "animal" to "borboleta", "animal" to "tartaruga",
        "fruta" to "banana", "fruta" to "abacaxi", "fruta" to "morango", "fruta" to "melancia",
        "esporte" to "futebol", "esporte" to "natação", "esporte" to "vôlei", "esporte" to "corrida",
        "profissão" to "eletricista", "profissão" to "professor", "profissão" to "bombeiro",
        "natureza" to "cachoeira", "natureza" to "montanha", "natureza" to "floresta"
    ) }
    fun novaPalavra() {
        val (cat, pal) = palavrasJogo.random()
        palavraCategoria = cat; palavraSecreta = pal; palavraVencedor = null
        PrinterState.update("Jogo da Palavra", "ADIVINHE A PALAVRA", "Categoria: $cat • ${pal.length} letras • comente seu palpite!", "🎮", null)
        speakThanks("Jogo da palavra! Categoria $cat, com ${pal.length} letras. Comentem o palpite!")
    }
    fun somImpressora() {
        runCatching {
            val tone = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 70)
            tone.startTone(ToneGenerator.TONE_PROP_BEEP, 180)
        }
    }
    var foodSuggestions by remember {
        mutableStateOf<List<String>>(prefs.getStringSet("foodSuggestions", emptySet<String>())?.sorted() ?: emptyList())
    }
    val addJobRef = remember { mutableStateOf<(String, String, String?, String?, String?) -> Unit>({ _, _, _, _, _ -> }) }
    val handleEventRef = remember { mutableStateOf<(String, String, String, String) -> Unit>({ _, _, _, _ -> }) }
    var simulando by remember { mutableStateOf(false) }
    var simulacaoProgresso by remember { mutableIntStateOf(0) }
    val handleEvent: (String, String, String, String) -> Unit = handleEvent@{ user, kind, detail, avatar ->
            val label = when (kind) {
                "follow" -> "NOVO SEGUIDOR"
                "gift" -> "PRESENTE: $detail"
                "like" -> "CURTIU A LIVE"
                "comment" -> "COMENTÁRIO: $detail"
                "member" -> "ENTROU NA LIVE"
                "share" -> "COMPARTILHOU"
                else -> kind.uppercase()
            }
            if (kind == "like") {
                val nowMs = System.currentTimeMillis()
                if (nowMs - lastLikePrintMs < 10000) return@handleEvent
                lastLikePrintMs = nowMs
            }
            participants = participants + (user to ((participants[user] ?: 0) + 1))
            if (kind == "follow") sessionFollowers++
            if (kind == "comment" && palavraSecreta.isNotBlank() && palavraVencedor == null &&
                detail.trim().lowercase() == palavraSecreta.lowercase()) {
                palavraVencedor = user
                participants = participants + (user to ((participants[user] ?: 0) + 10))
                PrinterState.update(user, "ACERTOU A PALAVRA!", "Parabéns, $user! A palavra era ${palavraSecreta.uppercase()} (+10 pontos no ranking) 🏆", "🏆", avatar)
                speakThanks("Parabéns, $user! Você acertou a palavra ${palavraSecreta} e ganhou dez pontos!")
                somImpressora()
            }
            val food = if (kind == "comment") HealthyFoods.findInComment(detail) else null
            if (food != null) {
                addJobRef.value(
                    "$user comentou: ${food.name}",
                    "ALIMENTO SAUDÁVEL",
                    avatar,
                    "${food.emoji} ${food.name}\nVitaminas: ${food.vitamins}\nImportante para: ${food.bodyPart}\n${food.benefit}",
                    food.emoji
                )
                speakThanks("${food.name}! Tem ${food.vitamins}. É importante para ${food.bodyPart.lowercase()}.")
            } else if (kind == "comment" && detail.trim().split(Regex("\\s+")).size <= 3 && detail.isNotBlank() && !CommentFilter.isGreeting(detail)) {
                val suggestion = detail.trim().lowercase()
                val updated = ((prefs.getStringSet("foodSuggestions", emptySet()) ?: emptySet()) + suggestion).distinct().sorted()
                foodSuggestions = updated
                prefs.edit().putStringSet("foodSuggestions", updated.toSet()).apply()
                addJobRef.value(
                    "$user comentou: ${detail.trim()}",
                    "SUGESTÃO RECEBIDA",
                    avatar,
                    "Obrigado pela participação, $user!\n\"$suggestion\" ainda não está na lista.\nGuardamos como sugestão para a próxima atualização. 🌱",
                    "🌱"
                )
                speakThanks("Obrigado pela participação, $user! Guardamos sua sugestão para a próxima atualização.")
            } else {
                addJobRef.value(user, label, avatar, null, null)
            }
            when (kind) {
                "follow" -> speakThanks("Obrigado, $user, por seguir! Seja bem-vindo à LIVE!")
                "gift" -> speakThanks("Obrigado pelo presente, $user! Você é demais!")
                "share" -> speakThanks("Obrigado por compartilhar a LIVE, $user!")
                "member" -> speakThanks("Bem-vindo à LIVE, $user!")
            }
    }
    handleEventRef.value = handleEvent
    val connectLive: () -> Unit = {
        connectionStatus = "CONECTANDO"
        bridgeClient.connect(bridgeUrl, username, { connectionStatus = it }, handleEvent)
    }

    val scope = rememberCoroutineScope()
    val simularLive: () -> Unit = {
        if (!simulando) {
            simulando = true
            simulacaoProgresso = 0
            scope.launch {
                val nomes = listOf("Ana","Bruno","Carla","Diego","Elisa","Felipe","Gabi","Heitor","Igor","Julia","Kaique","Larissa","Marcos","Nina","Otavio","Paula","Rafael","Sofia","Thiago","Valentina")
                val alimentos = listOf("banana","maçã","cenoura","abacate","laranja","brócolis","morango","aveia")
                speakThanks("Simulação local iniciada. Cem seguidores fictícios entrando, sem tocar na sua conta do TikTok.")
                for (i in 1..100) {
                    if (!simulando) break
                    val nome = nomes[(i - 1) % nomes.size] + (100 + i)
                    when (i % 5) {
                        0 -> handleEventRef.value(nome, "gift", "Rosa 🌹", "")
                        1 -> handleEventRef.value(nome, "follow", "", "")
                        2 -> handleEventRef.value(nome, "member", "", "")
                        3 -> handleEventRef.value(nome, "comment", alimentos[i % alimentos.size], "")
                        else -> handleEventRef.value(nome, "like", "", "")
                    }
                    simulacaoProgresso = i
                    delay(1400)
                }
                simulando = false
                if (simulacaoProgresso >= 100) speakThanks("Simulação concluída! Cem interações fictícias impressas.")
            }
        } else {
            simulando = false
        }
    }
    var showSettings by remember { mutableStateOf(false) }

    val addJob: (String, String, String?, String?, String?) -> Unit = { name, type, avatar, detail, emoji ->
        PrinterState.update(name, type, detail, emoji, avatar?.takeIf { it.isNotBlank() })
        jobs = (listOf(PrintJob(name, type, now(), photoUrl = avatar?.takeIf { it.isNotBlank() }, detail = detail, emoji = emoji)) + jobs).take(100)
        paperCount++
        printing = true
    }
    addJobRef.value = addJob
    LaunchedEffect(Unit) { connectLive() }
    var updateStatus by remember { mutableStateOf("") }
    val checkUpdate: () -> Unit = {
        updateStatus = "Procurando atualização no GitHub..."
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val json = JSONObject(URL("https://raw.githubusercontent.com/vilsonmeira/VM-Impressora-LIVE/main/version.json").readText())
                    json.getInt("versionCode") to json.getString("versionName")
                }.getOrNull()
            }
            val currentCode = runCatching {
                context.packageManager.getPackageInfo(context.packageName, 0).longVersionCode.toInt()
            }.getOrDefault(0)
            when {
                result == null -> updateStatus = "Não consegui verificar agora. Tente de novo com internet."
                result.first <= currentCode -> updateStatus = "Você já está na versão mais nova (${result.second})."
                else -> {
                    updateStatus = "Nova atualização ${result.second} disponível! Baixando direto do GitHub..."
                    val apkFile = withContext(Dispatchers.IO) {
                        runCatching {
                            val dir = File(context.getExternalFilesDir(null), "updates").apply { mkdirs() }
                            val zipUrl = URL("https://nightly.link/vilsonmeira/VM-Impressora-LIVE/workflows/android-build/main/VM-Impressora-LIVE-debug.zip")
                            var found: File? = null
                            ZipInputStream(zipUrl.openStream()).use { zip ->
                                var entry = zip.nextEntry
                                while (entry != null) {
                                    if (entry.name.endsWith(".apk")) {
                                        val out = File(dir, "VM-Impressora-LIVE-${result.second}.apk")
                                        FileOutputStream(out).use { zip.copyTo(it) }
                                        found = out
                                        break
                                    }
                                    entry = zip.nextEntry
                                }
                            }
                            found
                        }.getOrNull()
                    }
                    if (apkFile != null && apkFile.exists()) {
                        updateStatus = "Atualização ${result.second} baixada. Toque em Instalar."
                        val uri = FileProvider.getUriForFile(context, "br.com.vm.impressoralive.fileprovider", apkFile)
                        val intent = Intent(Intent.ACTION_VIEW).apply {
                            setDataAndType(uri, "application/vnd.android.package-archive")
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        context.startActivity(intent)
                    } else {
                        updateStatus = "A atualização ${result.second} existe, mas o download falhou. Tente de novo."
                    }
                }
            }
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            jobs = (listOf(PrintJob("Foto personalizada", "IMPRESSÃO MANUAL", now(), uri)) + jobs).take(100)
            paperCount++
            printing = true
        }
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicturePreview()) { bitmap ->
        if (bitmap != null) {
            jobs = (listOf(PrintJob("Foto da câmera", "IMPRESSÃO PELA CÂMERA", now(), image = bitmap)) + jobs).take(100)
            paperCount++
            printing = true
        }
    }
    LaunchedEffect(printing) {
        if (printing) {
            delay(2300)
            printing = false
        }
    }
    val infinite = rememberInfiniteTransition(label = "paper")
    val paperOffset by infinite.animateFloat(
        initialValue = 0f,
        targetValue = if (printing) 20f else 0f,
        animationSpec = infiniteRepeatable(tween(650, easing = LinearEasing), RepeatMode.Reverse),
        label = "paperOffset"
    )

    if (showSettings) {
        AlertDialog(
            onDismissRequest = { showSettings = false },
            title = { Text("Configurações da LIVE") },
            text = {
                Column {
                    OutlinedTextField(
                        value = username,
                        onValueChange = { username = it; prefs.edit().putString("username", it).apply() },
                        label = { Text("Seu usuário do TikTok (@)") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = bridgeUrl,
                        onValueChange = { bridgeUrl = it; prefs.edit().putString("bridgeUrl", it).apply() },
                        label = { Text("Endereço da ponte WebSocket") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    Spacer(Modifier.height(8.dp))
                    Text("Status: $connectionStatus", fontSize = 12.sp)
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(onClick = { checkUpdate() }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Default.SystemUpdate, null)
                        Spacer(Modifier.width(6.dp))
                        Text("ATUALIZAR APLICATIVO")
                    }
                    if (updateStatus.isNotBlank()) {
                        Text(updateStatus, fontSize = 11.sp)
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        if (foodSuggestions.isEmpty()) "Sugestões de alimentos: nenhuma ainda."
                        else "Sugestões para a próxima atualização (${foodSuggestions.size}): " + foodSuggestions.joinToString(", "),
                        fontSize = 11.sp
                    )
                    Text(
                        "A ponte lê sua LIVE e manda os eventos com a foto de quem seguiu, curtiu, comentou ou mandou presente.",
                        fontSize = 11.sp
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    connectLive()
                    showSettings = false
                }) { Text("CONECTAR LIVE") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        bridgeClient.disconnect()
                        connectionStatus = "DESLIGADO"
                    }) { Text("DESCONECTAR") }
                    TextButton(onClick = { showSettings = false }) { Text("FECHAR") }
                }
            }
        )
    }

    Scaffold(containerColor = Color(0xFF080B14)) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("VM", color = Color(0xFF00D9FF), fontSize = 14.sp, fontWeight = FontWeight.Black)
                        Text("IMPRESSORA LIVE", color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.ExtraBold)
                        Text("Sua LIVE vira lembrança impressa", color = Color.LightGray, fontSize = 12.sp)
                        val appVersion = remember {
                            runCatching {
                                context.packageManager.getPackageInfo(context.packageName, 0).versionName
                            }.getOrNull() ?: "1.1.1"
                        }
                        Text(
                            "Versão atual: $appVersion",
                            color = Color(0xFF00D9FF),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .padding(top = 4.dp)
                                .background(Color(0xFF141D2C), RoundedCornerShape(8.dp))
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                    IconButton(onClick = { showSettings = !showSettings }) {
                        Icon(Icons.Default.Settings, "Configurações", tint = Color.White)
                    }
                }
            }
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(9.dp).background(Color(0xFF32E875), CircleShape))
                    Spacer(Modifier.width(7.dp))
                    Text("TIKTOK: $connectionStatus", color = if (connectionStatus.contains("CONECT") || connectionStatus == "live_connected") Color(0xFF32E875) else Color(0xFFFFD166), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.weight(1f))
                    Text("TikTok LIVE", color = Color(0xFFFF4A9B), fontWeight = FontWeight.Bold)
                }
            }
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.RecordVoiceOver, null, tint = Color(0xFF00D9FF), modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Agradecimento por voz", color = Color.White, fontSize = 13.sp, modifier = Modifier.weight(1f))
                    Switch(checked = voiceThanks, onCheckedChange = { voiceThanks = it; prefs.edit().putBoolean("voiceThanks", it).apply() })
                }
                Text("A impressora fala o nome de quem seguir, mandar presente, compartilhar ou entrar na LIVE.", color = Color.LightGray, fontSize = 10.sp)
            }
            item {
                Button(
                    onClick = {
                        if (Settings.canDrawOverlays(context)) {
                            context.startService(Intent(context, OverlayService::class.java))
                            updateStatus = "Janela flutuante ligada. Abra o TikTok e entre ao vivo; arraste a impressora para o canto que quiser."
                        } else {
                            updateStatus = "Permita 'exibir sobre outros apps' para a impressora flutuar sobre a LIVE."
                            context.startActivity(
                                Intent(
                                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                    AndroidUri.parse("package:" + context.packageName)
                                )
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF3D9A)),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Default.PictureInPictureAlt, null)
                    Spacer(Modifier.width(6.dp))
                    Text("JANELA FLUTUANTE SOBRE A LIVE", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
                if (updateStatus.isNotBlank()) {
                    Text(updateStatus, color = Color.LightGray, fontSize = 11.sp)
                }
            }
            item { PrinterMachine(printing, paperOffset, jobs.firstOrNull()) }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    StatCard("IMPRESSÕES", paperCount.toString(), Modifier.weight(1f))
                    StatCard("NA FILA", jobs.size.toString(), Modifier.weight(1f))
                    StatCard("STATUS", if (printing) "IMPRIMINDO" else "PRONTA", Modifier.weight(1f))
                }
            }
            item {
                Text("MODO 1 • IMPRESSÃO INDEPENDENTE", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Text("Teste sem TikTok: use os exemplos ou envie uma foto da galeria. Na LIVE, quem comentar um alimento saudável imprime o formulário com vitaminas e a parte do corpo.", color = Color.LightGray, fontSize = 11.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DemoButton("Seguir", Icons.Default.PersonAdd, Modifier.weight(1f)) {
                        addJob("Novo seguidor", "NOVO SEGUIDOR", null, null, null); speakThanks("Obrigado por seguir! Seja bem-vindo à LIVE!")
                    }
                    DemoButton("Curtir", Icons.Default.Favorite, Modifier.weight(1f)) {
                        addJob("Fã da LIVE", "CURTIU A LIVE", null, null, null)
                    }
                    DemoButton("Presente", Icons.Default.CardGiftcard, Modifier.weight(1f)) {
                        addJob("Presente recebido", "PRESENTE", null, null, null); speakThanks("Obrigado pelo presente! Você é demais!")
                    }
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { picker.launch("image/*") },
                        modifier = Modifier.weight(1f).height(52.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00BFEA)),
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(8.dp)
                    ) {
                        Icon(Icons.Default.AddPhotoAlternate, null, tint = Color(0xFF06111A))
                        Spacer(Modifier.width(5.dp))
                        Text("GALERIA", color = Color(0xFF06111A), fontWeight = FontWeight.Bold, fontSize = 11.sp)
                    }
                    OutlinedButton(
                        onClick = { camera.launch(null) },
                        modifier = Modifier.weight(1f).height(52.dp),
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(8.dp)
                    ) {
                        Icon(Icons.Default.PhotoCamera, null)
                        Spacer(Modifier.width(5.dp))
                        Text("CÂMERA", fontWeight = FontWeight.Bold, fontSize = 11.sp)
                    }
                }
                Text("MODO 2 • CÂMERA DO CELULAR — tire uma foto e envie para a impressora virtual.", color = Color.LightGray, fontSize = 10.sp)
            }
            item {
                Text("INTERAÇÃO DA LIVE", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Text("Meta de novos seguidores nesta LIVE: $sessionFollowers de 100", color = Color.LightGray, fontSize = 11.sp)
                LinearProgressIndicator(
                    progress = { (sessionFollowers.coerceAtMost(100)) / 100f },
                    modifier = Modifier.fillMaxWidth().height(10.dp),
                    color = Color(0xFF32E875)
                )
                Spacer(Modifier.height(8.dp))
                val top = participants.entries.sortedByDescending { it.value }.take(5)
                if (top.isEmpty()) {
                    Text("Ranking: aguardando participantes. Quem seguir, comentar, curtir ou mandar presente entra no ranking.", color = Color.LightGray, fontSize = 11.sp)
                } else {
                    Text("🏆 Ranking da LIVE", color = Color(0xFFFFD166), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    top.forEachIndexed { index, entry ->
                        Text("${index + 1}º ${entry.key} — ${entry.value} interações", color = Color.White, fontSize = 12.sp)
                    }
                }
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = {
                        val names = participants.keys.toList()
                        if (names.isEmpty()) {
                            raffleWinner = null
                            updateStatus = "Sorteio: ainda não há participantes nesta LIVE."
                        } else {
                            val winner = names.random()
                            raffleWinner = winner
                            PrinterState.update(winner, "GANHADOR DO SORTEIO", "Parabéns, $winner! Você ganhou o sorteio da LIVE! 🎉", "🎉", null)
                            speakThanks("E o ganhador do sorteio é... $winner! Parabéns!")
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFFD166)),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Default.Celebration, null, tint = Color(0xFF06111A))
                    Spacer(Modifier.width(6.dp))
                    Text("SORTEAR PARTICIPANTE", color = Color(0xFF06111A), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
                if (raffleWinner != null) {
                    Text("🎉 Ganhador: $raffleWinner", color = Color(0xFF32E875), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
                Spacer(Modifier.height(10.dp))
                Text("🎮 Jogo da Palavra", color = Color(0xFF00D9FF), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                Text(
                    when {
                        palavraSecreta.isBlank() -> "Sorteie uma palavra e peça palpites nos comentários. Quem acertar ganha +10 pontos no ranking."
                        palavraVencedor != null -> "🏆 $palavraVencedor acertou: ${palavraSecreta.uppercase()} (categoria $palavraCategoria)"
                        else -> "Categoria: $palavraCategoria • ${palavraSecreta.length} letras • aguardando palpite nos comentários..."
                    },
                    color = Color.LightGray, fontSize = 11.sp
                )
                Button(
                    onClick = { novaPalavra() },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00A8CC)),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text(if (palavraSecreta.isBlank()) "COMEÇAR JOGO DA PALAVRA" else "NOVA PALAVRA", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            }
            item {
                Text("SIMULAÇÃO LOCAL (sem TikTok)", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Text("100 seguidores fictícios entrando alternado: seguir, entrar, comentar alimento, curtir e presente. Acontece só neste aparelho, não toca na sua conta nem viola regra nenhuma.", color = Color.LightGray, fontSize = 11.sp)
                if (simulando || simulacaoProgresso > 0) {
                    Text("Simulação: $simulacaoProgresso de 100", color = Color(0xFF32E875), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    LinearProgressIndicator(progress = { simulacaoProgresso / 100f }, modifier = Modifier.fillMaxWidth().height(10.dp), color = Color(0xFF32E875))
                }
                Button(
                    onClick = { simularLive() },
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = if (simulando) Color(0xFFB00020) else Color(0xFF7B2D8E)),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text(if (simulando) "PARAR SIMULAÇÃO" else "🎬 SIMULAR LIVE COM 100 SEGUIDORES", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            }
            item { Text("FILA DE IMPRESSÃO", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp) }
            items(jobs) { job ->
                Row(
                    Modifier.fillMaxWidth().background(Color(0xFF141D2C), RoundedCornerShape(14.dp)).padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(Modifier.size(42.dp).background(Color(0xFF24354A), CircleShape), contentAlignment = Alignment.Center) {
                        Icon(
                            when (job.type) {
                                "PRESENTE" -> Icons.Default.CardGiftcard
                                "CURTIU A LIVE" -> Icons.Default.Favorite
                                else -> Icons.Default.PersonAdd
                            },
                            null,
                            tint = Color(0xFF00D9FF)
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(job.name, color = Color.White, fontWeight = FontWeight.Bold)
                        Text(job.type, color = Color(0xFF00D9FF), fontSize = 10.sp)
                    }
                    Text(job.time, color = Color.LightGray, fontSize = 11.sp)
                }
            }
            item {
                Text("MODO 3 • TIKTOK LIVE — conecte a ponte nas configurações para imprimir comentários, curtidas, presentes e novos seguidores.", color = Color.LightGray, fontSize = 10.sp)
            }
            item {
                Text(
                    "VM Soluções Digitais • Versão 1.4.0 • simulação 100 seguidores",
                    color = Color.Gray,
                    fontSize = 10.sp,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp)
                )
            }
        }
    }
}

fun addPhotoJob(
    uri: Uri,
    updateJobs: (List<PrintJob>) -> Unit,
    updateCount: (Int) -> Unit,
    count: Int,
    startPrinting: () -> Unit
) {
    updateJobs(listOf(PrintJob("Foto personalizada", "IMPRESSÃO MANUAL", now(), uri)))
    updateCount(count + 1)
    startPrinting()
}

@Composable
fun PrinterMachine(printing: Boolean, paperOffset: Float, job: PrintJob?) {
    val context = LocalContext.current
    val localBitmap = remember(job?.photo, job?.image) {
        job?.image ?: job?.photo?.let { uri ->
            runCatching {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
                var sample = 1
                while (bounds.outWidth / sample > 900 || bounds.outHeight / sample > 900) sample *= 2
                val opts = BitmapFactory.Options().apply { inSampleSize = sample }
                context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
            }.getOrNull()
        }
    }
    val remoteBitmap by produceState<Bitmap?>(initialValue = null, job?.photoUrl) {
        value = job?.photoUrl?.let { url ->
            withContext(Dispatchers.IO) {
                runCatching {
                    URL(url).openStream().use { BitmapFactory.decodeStream(it) }
                }.getOrNull()
            }
        }
    }
    val bitmap = localBitmap ?: remoteBitmap
    Column(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(Brush.verticalGradient(listOf(Color(0xFF25354A), Color(0xFF101725))))
            .border(1.dp, Color(0xFF00BFEA).copy(alpha = .55f), RoundedCornerShape(22.dp))
            .padding(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("LIVE • VM PRINT", color = Color(0xFF00D9FF), fontWeight = FontWeight.Black, fontSize = 12.sp)
            Text(
                if (printing) "● IMPRIMINDO" else "● ONLINE",
                color = if (printing) Color(0xFFFFD166) else Color(0xFF32E875),
                fontSize = 10.sp
            )
        }
        Spacer(Modifier.height(14.dp))
        Box(
            Modifier.fillMaxWidth().height(115.dp).clip(RoundedCornerShape(14.dp))
                .background(Brush.horizontalGradient(listOf(Color(0xFF39495C), Color(0xFF172333), Color(0xFF39495C)))),
            contentAlignment = Alignment.Center
        ) {
            Box(
                Modifier.fillMaxWidth(.78f).height(72.dp).background(Color(0xFF05080D), RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                Text("VM  •  ◉ LIVE", color = Color(0xFF00D9FF), fontSize = 20.sp, fontWeight = FontWeight.Black)
            }
        }
        Column(
            Modifier.fillMaxWidth(.82f).offset(y = paperOffset.dp)
                .background(Color(0xFFFFFDF5), RoundedCornerShape(bottomStart = 8.dp, bottomEnd = 8.dp))
                .padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("OBRIGADO!", color = Color(0xFF172A72), fontWeight = FontWeight.Black, fontSize = 18.sp)
            if (bitmap != null) {
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = "Foto de quem interagiu na LIVE",
                    modifier = Modifier.size(84.dp).clip(CircleShape),
                    contentScale = ContentScale.Crop
                )
            }
            if (job?.emoji != null) {
                Text(job.emoji, fontSize = 44.sp)
            }
            Text(job?.name ?: "Sua foto aparece aqui", color = Color(0xFF20283D), fontWeight = FontWeight.Bold, fontSize = 13.sp)
            if (job?.detail != null) {
                Text(job.detail, color = Color(0xFF20283D), fontSize = 11.sp, lineHeight = 15.sp)
            }
            Text(job?.type ?: "CURTA • SIGA • COMPARTILHE", color = Color(0xFFEC3188), fontSize = 9.sp, fontWeight = FontWeight.Bold)
            Text("♥  VM IMPRESSORA LIVE  ♥", color = Color(0xFF2557C7), fontSize = 9.sp)
        }
        Spacer(Modifier.height(12.dp))
        Text(if (printing) "A folha está avançando..." else "Aguardando próxima interação", color = Color.LightGray, fontSize = 11.sp)
    }
}

@Composable
fun StatCard(label: String, value: String, modifier: Modifier) {
    Column(modifier.background(Color(0xFF141D2C), RoundedCornerShape(12.dp)).padding(10.dp)) {
        Text(label, color = Color.LightGray, fontSize = 8.sp, fontWeight = FontWeight.Bold)
        Text(value, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
    }
}

@Composable
fun DemoButton(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, modifier: Modifier, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, modifier = modifier.height(46.dp), contentPadding = PaddingValues(4.dp)) {
        Icon(icon, null, modifier = Modifier.size(15.dp))
        Spacer(Modifier.width(4.dp))
        Text(label, fontSize = 10.sp)
    }
}

fun now(): String = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
