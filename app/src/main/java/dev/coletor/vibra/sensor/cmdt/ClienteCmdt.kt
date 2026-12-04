package dev.coletor.vibra.sensor.cmdt

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothStatusCodes
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.os.Build
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Collections
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlin.math.abs
import kotlin.math.sqrt

/** Um aparelho visto na busca Bluetooth. */
class Achado(val dispositivo: BluetoothDevice, val nome: String?, val rssi: Int) {
    val endereco: String get() = dispositivo.address
    val ehCmdt: Boolean get() = nome?.startsWith(Cmdt.PREFIXO_NOME) == true
}

/**
 * Conversa com o SKF QuickCollect pelo Bluetooth do celular, na mesma sequência do teste de campo
 * em Python (qc_test.py). Cada passo vai para o "console" ([linhas]) e cada byte para a [Captura].
 *
 * Segurança: só escreve nas duas características de comando, nunca nos serviços de firmware (OTA),
 * e só os comandos de controle 2 e 79.
 */
@SuppressLint("MissingPermission") // as permissões são pedidas pela tela antes de qualquer chamada
class ClienteCmdt(private val ctx: Context) {
    private val escopo = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val gerenciador = ctx.getSystemService(BluetoothManager::class.java)

    val linhas = MutableStateFlow<List<String>>(emptyList())
    val conectado = MutableStateFlow(false)
    val ocupado = MutableStateFlow<String?>(null)
    val ultimoGlobal = MutableStateFlow<Global?>(null)
    val bateria = MutableStateFlow<Int?>(null)
    val info = MutableStateFlow<Map<String, Any?>>(emptyMap())
    val pastaCaptura = MutableStateFlow<File?>(null)

    var nome: String? = null; private set
    private var coreFw: Int? = null
    @Volatile private var status: StatusDados? = null

    private var gatt: BluetoothGatt? = null
    private var captura: Captura? = null
    private val gattMutex = Mutex()
    private val usoMutex = Mutex()
    @Volatile private var pendente: CompletableDeferred<ByteArray?>? = null
    @Volatile private var conexao: CompletableDeferred<Boolean>? = null
    private var trabalho: Job? = null

    private val filaStatus = Channel<StatusDados>(Channel.UNLIMITED)
    private val filaGlobal = Channel<Global>(Channel.UNLIMITED)
    private val filaFft = Channel<ByteArray>(Channel.UNLIMITED)
    private val filaAssinatura = Channel<ByteArray>(Channel.UNLIMITED)
    private val filaControle = Channel<ByteArray>(Channel.UNLIMITED)

    val bluetoothLigado: Boolean get() = gerenciador?.adapter?.isEnabled == true

    fun dizer(s: String) {
        val h = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
        linhas.update { (it + "$h  $s").takeLast(400) }
    }

    // ------------------------------------------------------------------ busca

    suspend fun procurar(segundos: Int = 8): List<Achado> {
        val scanner = gerenciador?.adapter?.takeIf { it.isEnabled }?.bluetoothLeScanner
            ?: throw IOException("Bluetooth desligado")
        val achados = Collections.synchronizedMap(LinkedHashMap<String, Achado>())
        var falha: Int? = null
        val cb = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, r: ScanResult) {
                val n = r.scanRecord?.deviceName ?: runCatching { r.device.name }.getOrNull()
                achados[r.device.address] = Achado(r.device, n, r.rssi)
            }
            override fun onScanFailed(errorCode: Int) { falha = errorCode }
        }
        dizer("Procurando sensores por $segundos s...")
        scanner.startScan(null, ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build(), cb)
        try {
            delay(segundos * 1000L)
        } finally {
            runCatching { scanner.stopScan(cb) }
        }
        falha?.let { throw IOException("a busca falhou (código $it)") }
        val lista = synchronized(achados) { achados.values.toList() }
            .sortedWith(compareByDescending<Achado> { it.ehCmdt }.thenByDescending { it.nome != null }.thenByDescending { it.rssi })
        val cmdts = lista.count { it.ehCmdt }
        dizer("  $cmdts sensor(es) CMDT e ${lista.size - cmdts} outro(s) aparelho(s)")
        return lista
    }

    // ------------------------------------------------------------------ conexão

    /** Roda uma ação do usuário no escopo do cliente (sobrevive à troca de tela), uma por vez. */
    fun executar(rotulo: String, bloco: suspend () -> Unit) {
        if (ocupado.value != null) return
        ocupado.value = rotulo
        trabalho = escopo.launch {
            try {
                usoMutex.withLock { bloco() }
            } catch (t: Throwable) {
                dizer("ERRO em $rotulo: ${t.message ?: t}")
                captura?.resumo?.put("erro_${System.currentTimeMillis()}", "$rotulo: ${t.message ?: t}")
            } finally {
                captura?.salvarResumo()
                ocupado.value = null
            }
        }
    }

    fun conectar(achado: Achado, raizCapturas: File) = executar("conectar") {
        fecharGatt()
        val cap = Captura(raizCapturas).also { captura = it; pastaCaptura.value = it.pasta }
        nome = achado.nome
        cap.resumo["aparelho"] = mapOf("nome" to achado.nome, "endereco" to achado.endereco, "rssi" to achado.rssi)
        cap.resumo["celular"] = mapOf("modelo" to Build.MODEL, "android" to Build.VERSION.RELEASE, "sdk" to Build.VERSION.SDK_INT)
        dizer("Conectando em ${achado.nome ?: achado.endereco}...")
        var ok = false
        for (tentativa in 1..3) {
            val c = CompletableDeferred<Boolean>().also { conexao = it }
            gatt = achado.dispositivo.connectGatt(ctx, false, callback, BluetoothDevice.TRANSPORT_LE)
            ok = withTimeoutOrNull(15_000) { c.await() } ?: false
            if (ok) break
            fecharGatt()
            dizer("  não conectou (tentativa $tentativa)")
            delay(1500)
        }
        if (!ok) throw IOException("o sensor não aceitou a conexão. Ele está ligado e longe de outro celular?")
        conectado.value = true
        dizer("Conectado. Serviços: ${gatt?.services?.size ?: 0}")
        cap.resumo["gatt"] = gatt?.services?.map { s ->
            mapOf("servico" to s.uuid.toString(), "caracteristicas" to s.characteristics.map {
                mapOf("uuid" to it.uuid.toString(), "propriedades" to it.properties)
            })
        }
        if (acharCaracteristica(Cmdt.CH_DADOS_CTRL) == null) {
            dizer("  [aviso] este aparelho não tem o serviço de dados do CMDT")
        }
        lerInfo()
        preparar()
        // Se algo daqui falhar, a conexão continua: a captura dos bytes é justamente o que vai mostrar o porquê.
        runCatching { primeiroComando() }.onFailure { dizer("  [aviso] primeiro comando: ${it.message}") }
        if (acharCaracteristica(Cmdt.CH_CTRL_CMD) != null) {
            runCatching { controle(2, "desliga inatividade") }.onFailure { dizer("  [aviso] desliga inatividade: ${it.message}") }
        }
        dizer("Pronto para medir.")
    }

    fun desconectar() {
        trabalho?.cancel()
        fecharGatt()
        captura?.fechar()
        conectado.value = false
        ocupado.value = null
        dizer("Desconectado.")
    }

    private fun fecharGatt() {
        val g = gatt ?: return
        gatt = null
        runCatching { g.disconnect() }
        runCatching { g.close() }
        conectado.value = false
    }

    /** O .zip da captura atual, para compartilhar. */
    fun ziparCaptura(): File? {
        val cap = captura ?: return null
        return cap.zipar(File(ctx.cacheDir, "compartilhar/cmdt-${cap.pasta.name}.zip"))
    }

    // ------------------------------------------------------------------ ações da tela

    fun acaoDiagnostico() = executar("diagnóstico") { diagnostico() }
    fun acaoAoVivo(segundos: Int) = executar("ao vivo") { aoVivo(segundos) }
    fun acaoTresEmUm() = executar("3 em 1") { tresEmUm() }
    fun acaoForma(taxa: Int, quantidade: Int, vista: Int, unidade: Int) =
        executar("forma de onda") { formaDeOnda(taxa, quantidade, vista, unidade) }

    /** O mesmo que `qc_test.py all`, mais a forma de onda em mm/s. Cada passo segue mesmo se outro falhar. */
    fun acaoTesteCompleto() = executar("teste completo") {
        val passos: List<Pair<String, suspend () -> Unit>> = listOf(
            "diagnóstico" to { diagnostico() },
            "ao vivo 10 s" to { aoVivo(10) },
            "3 em 1" to { tresEmUm() },
            "forma de onda 25600 Hz g" to { formaDeOnda(25600, 2048, Cmdt.VISTA_AMBOS, Cmdt.UNIDADE_G) },
            "forma de onda 2560 Hz mm/s" to { formaDeOnda(2560, 4096, Cmdt.VISTA_AMBOS, Cmdt.UNIDADE_MM_S) },
        )
        var falhas = 0
        for ((rotulo, passo) in passos) {
            if (!conectado.value) throw IOException("conexão perdida")
            try {
                passo()
            } catch (t: Throwable) {
                if (t is kotlinx.coroutines.CancellationException && t !is TimeoutCancellationException) throw t
                falhas++
                dizer("FALHOU: $rotulo: ${t.message ?: t}")
            }
        }
        dizer(if (falhas == 0) "TESTE COMPLETO: tudo OK" else "TESTE COMPLETO: $falhas passo(s) com falha")
    }

    /** Usado pelo adaptador da rota: captura direta, uma por vez com as ações da tela. */
    suspend fun capturarParaRota(taxa: Int, quantidade: Int): ResultadoAssinatura {
        if (!conectado.value) throw IOException("QuickCollect não conectado. Conecte em Sensores.")
        if (ocupado.value != null) throw IOException("o sensor está ocupado com: ${ocupado.value}")
        return usoMutex.withLock { formaDeOnda(taxa, quantidade, Cmdt.VISTA_TEMPO, Cmdt.UNIDADE_G) }
    }

    // ------------------------------------------------------------------ sequência do protocolo

    private suspend fun lerInfo() {
        val m = linkedMapOf<String, Any?>("endereco" to gatt?.device?.address)
        suspend fun campo(nomeCampo: String, uuid: UUID, conv: (ByteArray) -> Any?) {
            m[nomeCampo] = try {
                conv(ler(uuid, nomeCampo))
            } catch (t: Throwable) {
                "erro: ${t.message}"
            }
        }
        campo("serial", Cmdt.CH_SERIAL) { Cmdt.serial(it) }
        campo("firmware", Cmdt.CH_FW) { Cmdt.firmware(it).also { fw -> coreFw = fw.second } }
        campo("modelo", Cmdt.CH_HW) { Cmdt.modelo(it) }
        campo("bateria_pct", Cmdt.CH_BATERIA) { (it.firstOrNull()?.toInt() ?: -1) and 0xFF }
        (m["bateria_pct"] as? Int)?.let { bateria.value = it }
        info.value = m
        captura?.resumo?.put("info", m)
        dizer("Modelo ${m["modelo"]} · firmware ${m["firmware"]} · bateria ${m["bateria_pct"]}%")
    }

    private suspend fun preparar() {
        val inscricoes = listOf(
            Cmdt.CH_DADOS_STATUS, Cmdt.CH_GLOBAL, Cmdt.CH_FFT_3EM1,
            Cmdt.CH_ASSINATURA, Cmdt.CH_CTRL_RESP, Cmdt.CH_BATERIA,
        )
        for (u in inscricoes) {
            try {
                ativarNotificacao(u)
            } catch (t: Throwable) {
                dizer("  [aviso] notificação em $u: ${t.message}")
            }
        }
        // status inicial (pode não ser legível)
        runCatching { ler(Cmdt.CH_DADOS_STATUS, "status inicial") }.getOrNull()?.let { tratarStatus(it) }
        status?.let { dizer("  status: ${it.descrever()}") }
    }

    private suspend fun primeiroComando() {
        if (coreFw != null && coreFw!! <= Cmdt.LIMITE_FW_ANTIGO) {
            enviar(Cmdt.CMD_TAXA, 0, "primeiro-comando (fw antigo)") { true }
        } else {
            enviar(Cmdt.CMD_JANELA, 0, "primeiro-comando") { true }
        }
    }

    private suspend fun enviar(
        cmd: Int, valor: Int, rotulo: String,
        confirma: ((StatusDados) -> Boolean)? = null,
    ): StatusDados {
        val pred = confirma ?: { st: StatusDados -> st.valorDe(cmd).let { it == null || it == valor } }
        for (tentativa in 1..TENTATIVAS) {
            filaStatus.esvaziar()
            escrever(Cmdt.CH_DADOS_CTRL, Cmdt.comandoDados(cmd, valor), "$rotulo try$tentativa")
            val st = esperarStatus(PRAZO_CMD_MS + if (tentativa > 1) 500 else 0, pred)
            if (st != null) return st
            dizer("  sem confirmação para [$cmd,$valor] ($rotulo), tentativa $tentativa")
        }
        throw IOException("o sensor não confirmou o comando [$cmd,$valor] $rotulo")
    }

    private suspend fun controle(cmd: Int, rotulo: String) =
        escrever(Cmdt.CH_CTRL_CMD, Cmdt.comandoControle(cmd), rotulo)

    private suspend fun diagnostico() {
        filaControle.esvaziar()
        val m = MontadorDiagnostico()
        controle(79, "diagnostico")
        val r = withTimeoutOrNull(5000) {
            var res: Map<String, Any>? = null
            while (res == null) res = m.alimentar(filaControle.receive())
            res
        } ?: m.dados.takeIf { it.isNotEmpty() }
        captura?.resumo?.put("diagnostico", r)
        if (r == null) dizer("Diagnóstico: sem resposta")
        else dizer("Diagnóstico: bateria ${r["bateria_pct"]}% (${fmt(r["bateria_v"])} V) · temp. interna ${fmt(r["temp_mk24"])} °C")
    }

    private suspend fun aoVivo(segundos: Int) {
        filaGlobal.esvaziar()
        enviar(Cmdt.CMD_AO_VIVO, 1, "ao vivo liga") { it.aoVivo }
        dizer("Ao vivo por $segundos s (velocidade mm/s RMS | envelope gE | temperatura °C)")
        val inicio = System.nanoTime()
        val linhasCsv = mutableListOf<List<Any?>>()
        try {
            withTimeoutOrNull(segundos * 1000L) {
                while (true) {
                    val g = filaGlobal.receive()
                    ultimoGlobal.value = g
                    linhasCsv += listOf((System.nanoTime() - inicio) / 1e9, g.velocidade, g.envelope, g.temperatura, g.sobrecarga)
                    dizer("  %.3f | %.3f | %.1f%s".format(PT, g.velocidade, g.envelope, g.temperatura, if (g.sobrecarga) "  SOBRECARGA" else ""))
                }
            }
        } finally {
            runCatching { enviar(Cmdt.CMD_AO_VIVO, 0, "ao vivo desliga") { !it.aoVivo } }
                .onFailure { dizer("  [aviso] não confirmou o desligamento do ao vivo") }
        }
        if (linhasCsv.isEmpty()) dizer("  nenhuma leitura recebida")
        captura?.csv("ao_vivo", listOf("t_s", "velocidade_mm_s", "envelope_gE", "temperatura_c", "sobrecarga"), linhasCsv)
        captura?.resumo?.put("ao_vivo_leituras_${System.currentTimeMillis()}", linhasCsv.size)
    }

    private suspend fun tresEmUm() {
        filaFft.esvaziar()
        val m = MontadorTresEmUm()
        enviar(Cmdt.CMD_CAPTURA, Cmdt.CAPTURA_3EM1, "inicia 3em1") { it.tresEmUmCapturando || it.tresEmUmPronto }
        dizer("3 em 1: deixe o sensor parado no ponto...")
        val r = withTimeoutOrNull(20_000) {
            var res: TresEmUm? = null
            while (res == null) res = m.alimentar(filaFft.receive())
            res
        } ?: throw IOException("3 em 1 incompleto: ${m.acc.tamanho} de ${Cmdt.TOTAL_3EM1} bytes")
        if (m.acc.tamanho != Cmdt.TOTAL_3EM1) dizer("  [aviso] recebidos ${m.acc.tamanho} bytes (esperado ${Cmdt.TOTAL_3EM1})")
        val (vf, vp) = r.velocidade.pico()
        val (ef, ep) = r.envelope.pico()
        ultimoGlobal.value = r.global
        dizer("3 em 1: %.3f mm/s RMS · %.3f gE · %.1f °C".format(PT, r.global.velocidade, r.global.envelope, r.global.temperatura))
        dizer("  pico velocidade %.3f mm/s em %.1f Hz · pico envelope %.3f gE em %.1f Hz".format(PT, vp, vf, ep, ef))
        captura?.csv("3em1_velocidade", listOf("freq_hz", "mm_s_rms"), r.velocidade.valores.mapIndexed { i, v -> listOf(i * r.velocidade.df, v) })
        captura?.csv("3em1_envelope", listOf("freq_hz", "gE"), r.envelope.valores.mapIndexed { i, v -> listOf(i * r.envelope.df, v) })
        captura?.resumo?.put("3em1_${System.currentTimeMillis()}", mapOf(
            "velocidade" to r.global.velocidade, "envelope" to r.global.envelope, "temperatura" to r.global.temperatura,
            "pico_velocidade" to listOf(vf, vp), "pico_envelope" to listOf(ef, ep), "bytes" to m.acc.tamanho,
        ))
    }

    private suspend fun formaDeOnda(taxa: Int, quantidade: Int, vista: Int, unidade: Int): ResultadoAssinatura {
        enviar(Cmdt.CMD_VISTA, vista, "vista")
        enviar(Cmdt.CMD_TAXA, Cmdt.TAXAS.indexOf(taxa), "taxa")
        enviar(Cmdt.CMD_QUANTIDADE, Cmdt.QUANTIDADES.indexOf(quantidade), "quantidade")
        enviar(Cmdt.CMD_UNIDADE, unidade, "unidade")
        val st = status ?: throw IOException("sem Data Status do sensor")
        dizer("  configuração no sensor: ${st.descrever()}")
        val m = MontadorAssinatura(st)
        filaAssinatura.esvaziar()
        enviar(Cmdt.CMD_CAPTURA, Cmdt.CAPTURA_ASSINATURA, "inicia assinatura") { it.formaCapturando || it.formaPronta }
        val un = Cmdt.NOME_UNIDADE[unidade]
        dizer("Forma de onda: $quantidade amostras a $taxa Hz em $un (esperando ${m.bytesEsperados} bytes)")
        val r = withTimeoutOrNull(m.prazoMs()) {
            var res: ResultadoAssinatura? = null
            while (res == null) res = m.alimentar(filaAssinatura.receive())
            res
        }
        if (r == null) {
            runCatching { enviar(Cmdt.CMD_CAPTURA, Cmdt.CAPTURA_PARAR, "parar") { !(it.formaCapturando || it.tresEmUmCapturando) } }
            throw IOException("forma de onda incompleta: ${m.acc.tamanho} de ${m.bytesEsperados} bytes")
        }
        val res = linkedMapOf<String, Any?>("taxa" to taxa, "quantidade" to quantidade, "unidade" to un, "global" to r.global)
        if (r.tempo.isNotEmpty()) {
            val rms = sqrt(r.tempo.sumOf { it * it } / r.tempo.size)
            val pico = r.tempo.maxOf { abs(it) }
            dizer("  tempo: ${r.tempo.size} amostras · RMS %.4f · pico %.4f %s".format(PT, rms, pico, un))
            captura?.csv("forma_de_onda", listOf("t_s", un ?: "valor"), r.tempo.mapIndexed { i, v -> listOf(i * r.dt, v) })
            res["rms_tempo"] = rms; res["pico_tempo"] = pico
        }
        if (r.espectro.isNotEmpty()) {
            val i = r.espectro.indices.maxBy { r.espectro[it] }
            dizer("  espectro: ${r.espectro.size} linhas · Δf %.3f Hz · pico %.4f em %.1f Hz".format(PT, r.df, r.espectro[i], i * r.df))
            captura?.csv("espectro", listOf("freq_hz", un ?: "valor"), r.espectro.mapIndexed { k, v -> listOf(k * r.df, v) })
            res["pico_espectro"] = listOf(i * r.df, r.espectro[i])
        }
        dizer("  global informado pelo sensor: %.4f".format(PT, r.global))
        captura?.resumo?.put("forma_${taxa}_${quantidade}_${un}_${System.currentTimeMillis()}", res)
        return r
    }

    // ------------------------------------------------------------------ GATT

    private fun acharCaracteristica(uuid: UUID): BluetoothGattCharacteristic? =
        gatt?.services?.firstNotNullOfOrNull { s -> s.getCharacteristic(uuid) }

    private suspend fun operacao(rotulo: String, inicio: (BluetoothGatt) -> Boolean): ByteArray? = gattMutex.withLock {
        val g = gatt ?: throw IOException("sem conexão com o sensor")
        val d = CompletableDeferred<ByteArray?>()
        pendente = d
        try {
            if (!inicio(g)) throw IOException("o Android recusou a operação: $rotulo")
            withTimeout(PRAZO_GATT_MS) { d.await() }
        } catch (e: TimeoutCancellationException) {
            throw IOException("sem resposta do sensor: $rotulo")
        } finally {
            pendente = null
        }
    }

    private suspend fun ler(uuid: UUID, rotulo: String): ByteArray {
        val ch = acharCaracteristica(uuid) ?: throw IOException("característica ausente: $rotulo")
        val v = operacao("ler $rotulo") { it.readCharacteristic(ch) } ?: ByteArray(0)
        captura?.registrar("read", uuid, v, rotulo)
        return v
    }

    private suspend fun escrever(uuid: UUID, dados: ByteArray, nota: String) {
        val ch = acharCaracteristica(uuid) ?: throw IOException("característica ausente: $uuid")
        if (uuid !in Cmdt.ESCREVIVEIS || ch.service.uuid in Cmdt.SERVICOS_PROIBIDOS) {
            throw SecurityException("escrita bloqueada em $uuid")
        }
        delay(ESPERA_ESCRITA_MS)
        captura?.registrar("write", uuid, dados, nota)
        val tipo = if (ch.properties and BluetoothGattCharacteristic.PROPERTY_WRITE != 0) {
            BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
        } else {
            BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
        }
        operacao("escrever $nota") { g ->
            if (Build.VERSION.SDK_INT >= 33) {
                g.writeCharacteristic(ch, dados, tipo) == BluetoothStatusCodes.SUCCESS
            } else {
                @Suppress("DEPRECATION")
                run { ch.writeType = tipo; ch.value = dados; g.writeCharacteristic(ch) }
            }
        }
    }

    private suspend fun ativarNotificacao(uuid: UUID) {
        val ch = acharCaracteristica(uuid) ?: run { dizer("  [aviso] característica ausente: $uuid"); return }
        if (ch.service.uuid in Cmdt.SERVICOS_PROIBIDOS) throw SecurityException("serviço de firmware: $uuid")
        val g = gatt ?: throw IOException("sem conexão")
        if (!g.setCharacteristicNotification(ch, true)) throw IOException("o Android recusou a notificação")
        val desc = ch.getDescriptor(Cmdt.CCCD) ?: return
        val valor = if (ch.properties and BluetoothGattCharacteristic.PROPERTY_NOTIFY != 0) {
            BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
        } else {
            BluetoothGattDescriptor.ENABLE_INDICATION_VALUE
        }
        captura?.registrar("write", Cmdt.CCCD, valor, "notificação $uuid")
        operacao("notificação $uuid") { gg ->
            if (Build.VERSION.SDK_INT >= 33) {
                gg.writeDescriptor(desc, valor) == BluetoothStatusCodes.SUCCESS
            } else {
                @Suppress("DEPRECATION")
                run { desc.value = valor; gg.writeDescriptor(desc) }
            }
        }
    }

    private fun tratarStatus(b: ByteArray) {
        val st = runCatching { StatusDados.de(b) }.getOrElse {
            dizer("  [aviso] Data Status inválido (${b.hex()})"); return
        }
        status = st
        filaStatus.trySend(st)
    }

    private fun notificacao(uuid: UUID, b: ByteArray) {
        captura?.registrar("notify", uuid, b)
        when (uuid) {
            Cmdt.CH_DADOS_STATUS -> tratarStatus(b)
            Cmdt.CH_GLOBAL -> runCatching { Global.de(b) }.onSuccess { filaGlobal.trySend(it) }
            Cmdt.CH_FFT_3EM1 -> filaFft.trySend(b)
            Cmdt.CH_ASSINATURA -> filaAssinatura.trySend(b)
            Cmdt.CH_CTRL_RESP -> filaControle.trySend(b)
            Cmdt.CH_BATERIA -> b.firstOrNull()?.let { bateria.value = it.toInt() and 0xFF }
        }
    }

    private val callback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(g: BluetoothGatt, st: Int, novo: Int) {
            if (g != gatt) return
            if (novo == BluetoothProfile.STATE_CONNECTED && st == BluetoothGatt.GATT_SUCCESS) {
                if (!g.discoverServices()) conexao?.complete(false)
            } else if (novo == BluetoothProfile.STATE_DISCONNECTED) {
                val estava = conectado.value
                conectado.value = false
                conexao?.complete(false)
                pendente?.completeExceptionally(IOException("o sensor desconectou (status $st)"))
                if (estava) {
                    dizer("O sensor desconectou (status $st).")
                    captura?.resumo?.put("desconectou_${System.currentTimeMillis()}", st)
                }
            }
        }

        override fun onServicesDiscovered(g: BluetoothGatt, st: Int) {
            conexao?.complete(st == BluetoothGatt.GATT_SUCCESS)
        }

        private fun lido(st: Int, v: ByteArray) {
            if (st == BluetoothGatt.GATT_SUCCESS) pendente?.complete(v)
            else pendente?.completeExceptionally(IOException("leitura recusada (status $st)"))
        }

        override fun onCharacteristicRead(g: BluetoothGatt, ch: BluetoothGattCharacteristic, v: ByteArray, st: Int) = lido(st, v.copyOf())

        @Deprecated("Android 12 ou anterior")
        override fun onCharacteristicRead(g: BluetoothGatt, ch: BluetoothGattCharacteristic, st: Int) {
            if (Build.VERSION.SDK_INT < 33) @Suppress("DEPRECATION") lido(st, ch.value?.copyOf() ?: ByteArray(0))
        }

        override fun onCharacteristicWrite(g: BluetoothGatt, ch: BluetoothGattCharacteristic, st: Int) {
            if (st == BluetoothGatt.GATT_SUCCESS) pendente?.complete(null)
            else pendente?.completeExceptionally(IOException("escrita recusada pelo sensor (status $st)"))
        }

        override fun onDescriptorWrite(g: BluetoothGatt, d: BluetoothGattDescriptor, st: Int) {
            if (st == BluetoothGatt.GATT_SUCCESS) pendente?.complete(null)
            else pendente?.completeExceptionally(IOException("notificação recusada (status $st)"))
        }

        override fun onCharacteristicChanged(g: BluetoothGatt, ch: BluetoothGattCharacteristic, v: ByteArray) =
            notificacao(ch.uuid, v.copyOf())

        @Deprecated("Android 12 ou anterior")
        override fun onCharacteristicChanged(g: BluetoothGatt, ch: BluetoothGattCharacteristic) {
            if (Build.VERSION.SDK_INT < 33) @Suppress("DEPRECATION") notificacao(ch.uuid, ch.value?.copyOf() ?: ByteArray(0))
        }
    }

    private suspend fun esperarStatus(prazoMs: Long, pred: (StatusDados) -> Boolean): StatusDados? =
        withTimeoutOrNull(prazoMs) {
            var achou: StatusDados? = null
            while (achou == null) {
                val st = filaStatus.receive()
                if (pred(st)) achou = st
            }
            achou
        }

    private fun <T> Channel<T>.esvaziar() {
        while (tryReceive().isSuccess) Unit
    }

    private fun fmt(v: Any?): String = when (v) {
        is Float -> "%.2f".format(PT, v)
        is Double -> "%.2f".format(PT, v)
        null -> "?"
        else -> v.toString()
    }

    private companion object {
        val PT: Locale = Locale.forLanguageTag("pt-BR")
        const val TENTATIVAS = 3
        const val PRAZO_CMD_MS = 700L
        const val PRAZO_GATT_MS = 5000L
        const val ESPERA_ESCRITA_MS = 125L
    }
}
