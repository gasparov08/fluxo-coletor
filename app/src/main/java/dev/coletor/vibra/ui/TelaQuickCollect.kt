package dev.coletor.vibra.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import dev.coletor.vibra.sensor.cmdt.Achado
import dev.coletor.vibra.sensor.cmdt.ClienteCmdt
import dev.coletor.vibra.sensor.cmdt.Cmdt
import kotlinx.coroutines.launch
import java.io.File

private fun permissoesBluetooth(): List<String> = buildList {
    if (Build.VERSION.SDK_INT >= 31) {
        add(Manifest.permission.BLUETOOTH_SCAN)
        add(Manifest.permission.BLUETOOTH_CONNECT)
    }
    add(Manifest.permission.ACCESS_COARSE_LOCATION)
    add(Manifest.permission.ACCESS_FINE_LOCATION)
}

private fun temPermissoes(ctx: Context) =
    permissoesBluetooth().all { ContextCompat.checkSelfPermission(ctx, it) == PackageManager.PERMISSION_GRANTED }

private fun localizacaoLigada(ctx: Context): Boolean =
    ctx.getSystemService(LocationManager::class.java)?.isLocationEnabled ?: true

fun pastaDeCapturas(ctx: Context): File =
    (ctx.getExternalFilesDir("capturas") ?: File(ctx.filesDir, "capturas")).apply { mkdirs() }

/**
 * Teste do SKF QuickCollect pelo Bluetooth do celular: procurar, conectar, medir e mandar a captura
 * (todos os bytes trocados) para conferir o protocolo.
 */
@Composable
fun TelaQuickCollect(cliente: ClienteCmdt, voltar: () -> Unit) {
    val ctx = LocalContext.current
    val escopo = rememberCoroutineScope()
    val linhas by cliente.linhas.collectAsState()
    val conectado by cliente.conectado.collectAsState()
    val ocupado by cliente.ocupado.collectAsState()
    val global by cliente.ultimoGlobal.collectAsState()
    val bateria by cliente.bateria.collectAsState()
    val info by cliente.info.collectAsState()
    var permitido by remember { mutableStateOf(temPermissoes(ctx)) }
    var achados by remember { mutableStateOf<List<Achado>>(emptyList()) }
    var procurando by remember { mutableStateOf(false) }
    val pedir = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        permitido = temPermissoes(ctx)
    }
    BackHandler { voltar() }

    fun compartilhar() {
        val zip = runCatching { cliente.ziparCaptura() }.getOrNull() ?: run {
            cliente.dizer("Ainda não há captura para mandar."); return
        }
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.arquivos", zip)
        val envio = Intent(Intent.ACTION_SEND).setType("application/zip")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .putExtra(Intent.EXTRA_SUBJECT, "Captura QuickCollect ${zip.nameWithoutExtension}")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        ctx.startActivity(Intent.createChooser(envio, "Mandar a captura"))
    }

    TelaColetor(
        titulo = "SKF QuickCollect",
        teclas = {
            Tecla("Voltar", aoTocar = voltar)
            Tecla("Mandar captura", habilitada = ocupado == null) { compartilhar() }
        },
    ) {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            when {
                !permitido -> {
                    Text("O app precisa de permissão de Bluetooth e de localização para achar o sensor.")
                    Button(onClick = { pedir.launch(permissoesBluetooth().toTypedArray()) }) { Text("Dar permissão") }
                }
                !cliente.bluetoothLigado -> {
                    Text("O Bluetooth do celular está desligado.", color = Cores.alerta)
                    Button(onClick = { ctx.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) }) { Text("Abrir Bluetooth") }
                    OutlinedButton(onClick = { permitido = temPermissoes(ctx) }) { Text("Já liguei") }
                }
                !conectado -> {
                    if (!localizacaoLigada(ctx)) {
                        Text("A Localização do celular está desligada. Sem ela o Android pode não mostrar o sensor na busca.", color = Cores.alerta)
                    }
                    Text("1. Ligue o sensor (LED verde piscando).\n2. Feche o app da SKF em outros celulares: o sensor aceita só uma conexão.")
                    Button(
                        enabled = !procurando && ocupado == null,
                        onClick = {
                            procurando = true
                            escopo.launch {
                                achados = runCatching { cliente.procurar() }.getOrElse {
                                    cliente.dizer("ERRO na busca: ${it.message}"); emptyList()
                                }
                                procurando = false
                            }
                        },
                    ) { Text(if (procurando) "Procurando..." else "Procurar sensor") }
                    if (ocupado != null) Text("Aguarde: $ocupado...", color = Cores.destaque)
                    achados.take(15).forEach { a ->
                        Row(
                            Modifier.fillMaxWidth().background(if (a.ehCmdt) Cores.barra else Cores.painel)
                                .clickable(enabled = ocupado == null) { cliente.conectar(a, pastaDeCapturas(ctx)) }
                                .padding(12.dp),
                        ) {
                            Column {
                                Text(a.nome ?: "(sem nome)", fontWeight = if (a.ehCmdt) FontWeight.Bold else FontWeight.Normal,
                                    color = if (a.ehCmdt) Cores.destaque else Cores.texto)
                                Text("${a.endereco} · sinal ${a.rssi} dBm" + if (a.ehCmdt) " · toque para conectar" else "",
                                    color = Cores.textoFraco, fontSize = 13.sp)
                            }
                        }
                    }
                }
                else -> {
                    Column(Modifier.fillMaxWidth().background(Cores.painel).padding(12.dp)) {
                        Text(cliente.nome ?: "Sensor", fontWeight = FontWeight.Bold, color = Cores.destaque)
                        Text("Modelo ${info["modelo"] ?: "?"} · bateria ${bateria ?: "?"}%", color = Cores.textoFraco)
                        global?.let { g ->
                            Text("%.2f mm/s   %.2f gE   %.1f °C".format(PT_BR, g.velocidade, g.envelope, g.temperatura),
                                fontSize = 22.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    if (ocupado != null) Text("Medindo: $ocupado...", color = Cores.destaque, fontWeight = FontWeight.Bold)
                    val livre = ocupado == null
                    Button(enabled = livre, modifier = Modifier.fillMaxWidth(), onClick = { cliente.acaoTesteCompleto() }) {
                        Text("Teste completo (sensor preso na máquina)")
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Tecla("Ao vivo 15 s", livre) { cliente.acaoAoVivo(15) }
                        Tecla("3 em 1", livre) { cliente.acaoTresEmUm() }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Tecla("Onda em g", livre) { cliente.acaoForma(25600, 2048, Cmdt.VISTA_AMBOS, Cmdt.UNIDADE_G) }
                        Tecla("Onda em mm/s", livre) { cliente.acaoForma(2560, 4096, Cmdt.VISTA_AMBOS, Cmdt.UNIDADE_MM_S) }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Tecla("Diagnóstico", livre) { cliente.acaoDiagnostico() }
                        Tecla("Desconectar") { cliente.desconectar() }
                    }
                }
            }
            Text("Registro", color = Cores.destaque, fontWeight = FontWeight.Bold)
            Column(Modifier.fillMaxWidth().background(Cores.painel).padding(8.dp).height(320.dp)
                .verticalScroll(rememberScrollState())) {
                linhas.asReversed().forEach {
                    Text(it, fontFamily = FontFamily.Monospace, fontSize = 11.sp,
                        color = if ("ERRO" in it || "FALHOU" in it) Cores.perigo else Cores.texto)
                }
            }
        }
    }
}
