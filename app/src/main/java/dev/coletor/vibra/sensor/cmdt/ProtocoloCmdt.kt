package dev.coletor.vibra.sensor.cmdt

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID

/**
 * Protocolo Bluetooth do SKF QuickCollect CMDT 390/391/391-Ex: constantes e conversão de bytes.
 *
 * Implementação própria a partir da especificação em skf-quickcollect/docs/03-protocolo-ble-cmdt391.md,
 * igual ao qc_protocol.py do teste de campo. Não depende do Android: os testes rodam no PC.
 */
object Cmdt {
    private fun uuid(s: String): UUID = UUID.fromString(s)

    val SVC_DADOS = uuid("3b573694-2f4c-4ce8-abce-49a4b318d36e")
    val CH_DADOS_CTRL = uuid("769f4efe-a9ca-4b56-9100-e4876bc86df5")   // escrita [cmd, valor]
    val CH_DADOS_STATUS = uuid("1f48dff6-d07f-4474-a33c-669e748641bb") // notify
    val CH_ASSINATURA = uuid("31464c47-6ec8-46c5-b624-4ff9855ebe13")   // notify
    val CH_FFT_3EM1 = uuid("02ac8fa7-e15c-42cf-9182-f287dc9968d7")     // notify
    val CH_GLOBAL = uuid("81b4a718-d051-4fed-b15c-62e46dd22502")       // notify (ao vivo)

    val SVC_CTRL = uuid("e7d69519-08e6-42f0-9516-eef3ba17a9b2")
    val CH_CTRL_CMD = uuid("4d698fd9-3721-4eff-a065-672452c784d6")     // escrita [cmd,0,0,0,0]
    val CH_CTRL_RESP = uuid("dc64922f-45f9-45b2-a431-57aa9837169c")    // notify

    val CH_SERIAL = uuid("00002a25-0000-1000-8000-00805f9b34fb")
    val CH_FW = uuid("00002a26-0000-1000-8000-00805f9b34fb")
    val CH_HW = uuid("00002a27-0000-1000-8000-00805f9b34fb")
    val CH_BATERIA = uuid("00002a19-0000-1000-8000-00805f9b34fb")
    val CCCD = uuid("00002902-0000-1000-8000-00805f9b34fb")

    /** Serviços de atualização de firmware: o app se recusa a escrever neles. */
    val SERVICOS_PROIBIDOS = setOf(
        uuid("0d98be10-4817-4188-b8f2-2af9391472e7"), // OTA MK24
        uuid("1d14d6ee-fd63-4fa1-bfa4-8f47b42119f0"), // OTA BGM113
    )
    val ESCREVIVEIS = setOf(CH_DADOS_CTRL, CH_CTRL_CMD)

    /** 2 = desliga o timer de inatividade, 79 = diagnóstico. Nenhum outro comando de controle. */
    val CONTROLE_PERMITIDO = setOf(2, 79)

    const val PREFIXO_NOME = "CMDT-"

    const val CMD_CAPTURA = 0      // 0 parar · 1 assinatura · 3 "3 em 1"
    const val CMD_TAXA = 1
    const val CMD_QUANTIDADE = 2
    const val CMD_AO_VIVO = 4      // 1 liga · 0 desliga
    const val CMD_BANDA_ENVELOPE = 5
    const val CMD_VISTA = 9
    const val CMD_UNIDADE = 10
    const val CMD_DETECCAO = 14
    const val CMD_JANELA = 18
    const val CMD_PASSA_ALTA = 19

    const val CAPTURA_PARAR = 0
    const val CAPTURA_ASSINATURA = 1
    const val CAPTURA_3EM1 = 3

    val TAXAS = intArrayOf(256, 1280, 2560, 5120, 12800, 25600)
    val QUANTIDADES = intArrayOf(256, 512, 1024, 2048, 4096, 8192)

    const val VISTA_TEMPO = 0
    const val VISTA_ESPECTRO = 1
    const val VISTA_AMBOS = 2

    const val UNIDADE_G = 0
    const val UNIDADE_MM_S = 1
    const val UNIDADE_GE = 2
    val NOME_UNIDADE = mapOf(UNIDADE_G to "g", UNIDADE_MM_S to "mm/s", UNIDADE_GE to "gE")

    val ICP = listOf(
        "sem cabo", "cabo sem sensor", "sensor externo OK",
        "circuito aberto", "curto-circuito", "tensão baixa",
    )

    /** Firmwares core até este número usam [1,0] como primeiro comando, em vez de [18,0]. */
    const val LIMITE_FW_ANTIGO = 47158

    const val TOTAL_3EM1 = 2460
    const val AMOSTRAS_BLOCO = 256
    const val BYTES_BLOCO = 8 + AMOSTRAS_BLOCO * 2 // 520

    fun comandoDados(cmd: Int, valor: Int) = byteArrayOf(cmd.toByte(), valor.toByte())

    fun comandoControle(cmd: Int): ByteArray {
        require(cmd in CONTROLE_PERMITIDO) { "comando de controle $cmd não permitido" }
        return byteArrayOf(cmd.toByte(), 0, 0, 0, 0)
    }

    fun serial(d: ByteArray): String =
        String(d.filter { it != 0.toByte() }.toByteArray(), Charsets.US_ASCII).trim().ifEmpty { "desconhecido" }

    /** (firmware, core). O core decide o primeiro comando. */
    fun firmware(d: ByteArray): Pair<Int, Int?> {
        val b = le(d)
        return b.getInt(0) to (if (d.size >= 8) b.getInt(4) else null)
    }

    fun modelo(d: ByteArray): String {
        val rev = String(d, Charsets.US_ASCII).trim('\u0000', ' ').toIntOrNull()
            ?: return "desconhecido (${d.hex()})"
        return when (rev) {
            5 -> "CMDT 391"
            6 -> "CMDT 391-Ex"
            else -> "CMDT 390 (rev $rev)"
        }
    }
}

internal fun le(d: ByteArray): ByteBuffer = ByteBuffer.wrap(d).order(ByteOrder.LITTLE_ENDIAN)

private fun Byte.u(): Int = toInt() and 0xFF

fun ByteArray.hex(): String = joinToString("") { "%02x".format(it.u()) }

/** Estado e configuração atual do sensor (notificação Data Status). */
data class StatusDados(
    val formaCapturando: Boolean,
    val formaPronta: Boolean,
    val tresEmUmCapturando: Boolean,
    val tresEmUmPronto: Boolean,
    val indiceTaxa: Int,
    val indiceQuantidade: Int,
    val aoVivo: Boolean,
    val icp: Int,
    val bandaEnvelope: Int,
    val vista: Int,
    val unidade: Int,
    val deteccao: Int? = null,
    val passaAlta: Int? = null,
    val janela: Int? = null,
    val bruto: String = "",
) {
    val taxa: Int? get() = Cmdt.TAXAS.getOrNull(indiceTaxa)
    val quantidade: Int? get() = Cmdt.QUANTIDADES.getOrNull(indiceQuantidade)

    /** Valor atual de um comando de configuração, para confirmar a escrita. */
    fun valorDe(cmd: Int): Int? = when (cmd) {
        Cmdt.CMD_TAXA -> indiceTaxa
        Cmdt.CMD_QUANTIDADE -> indiceQuantidade
        Cmdt.CMD_BANDA_ENVELOPE -> bandaEnvelope
        Cmdt.CMD_VISTA -> vista
        Cmdt.CMD_UNIDADE -> unidade
        Cmdt.CMD_DETECCAO -> deteccao
        Cmdt.CMD_PASSA_ALTA -> passaAlta
        Cmdt.CMD_JANELA -> janela
        else -> null
    }

    fun descrever(): String {
        val icpTxt = Cmdt.ICP.getOrNull(icp) ?: icp.toString()
        return "taxa=$taxa quantidade=$quantidade vista=$vista unidade=${Cmdt.NOME_UNIDADE[unidade] ?: unidade} " +
            "ao_vivo=$aoVivo forma(cap=$formaCapturando,pronta=$formaPronta) " +
            "3em1(cap=$tresEmUmCapturando,pronto=$tresEmUmPronto) icp='$icpTxt'"
    }

    companion object {
        fun de(d: ByteArray): StatusDados {
            require(d.size >= 4) { "Data Status curto: ${d.hex()}" }
            val b0 = d[0].u(); val b1 = d[1].u(); val b2 = d[2].u(); val b3 = d[3].u()
            val b6 = if (d.size > 6) d[6].u() else null
            return StatusDados(
                formaCapturando = b0 and 1 != 0, formaPronta = b0 and 2 != 0,
                tresEmUmCapturando = b0 and 4 != 0, tresEmUmPronto = b0 and 8 != 0,
                indiceTaxa = b1 and 0x07, indiceQuantidade = (b1 and 0x70) shr 4,
                aoVivo = b2 and 1 != 0, icp = (b2 and 0x38) shr 3,
                bandaEnvelope = b3 and 0x03, vista = (b3 and 0x0C) shr 2, unidade = (b3 and 0xF0) shr 4,
                deteccao = b6?.and(0x07), passaAlta = b6?.let { (it and 0x38) shr 3 },
                janela = b6?.let { (it and 0xC0) shr 6 },
                bruto = d.hex(),
            )
        }
    }
}

/** Leitura ao vivo: velocidade mm/s RMS, envelope gE e temperatura °C. */
data class Global(val velocidade: Double, val envelope: Double, val temperatura: Double, val sobrecarga: Boolean) {
    companion object {
        fun de(d: ByteArray): Global {
            require(d.size >= 12) { "Overall curto: ${d.hex()}" }
            val b = le(d)
            return Global(
                b.getFloat(0).toDouble(), b.getFloat(4).toDouble(), b.getFloat(8).toDouble(),
                d.size > 12 && d[12].u() and 2 != 0,
            )
        }
    }
}

/** Buffer que cresce, para juntar as notificações. */
class Acumulador {
    var dados = ByteArray(4096); private set
    var tamanho = 0; private set

    fun adicionar(c: ByteArray) {
        if (tamanho + c.size > dados.size) dados = dados.copyOf(maxOf(dados.size * 2, tamanho + c.size))
        System.arraycopy(c, 0, dados, tamanho, c.size)
        tamanho += c.size
    }

    fun buf(): ByteBuffer = ByteBuffer.wrap(dados, 0, tamanho).order(ByteOrder.LITTLE_ENDIAN)
}

class Espectro(val df: Double, val valores: DoubleArray, val escala: Double) {
    /** (frequência Hz, valor) do maior pico. */
    fun pico(): Pair<Double, Double> {
        val i = valores.indices.maxByOrNull { valores[it] } ?: 0
        return i * df to valores[i]
    }
}

class TresEmUm(val global: Global, val velocidade: Espectro, val envelope: Espectro)

/** Junta as notificações do "3 em 1". Funciona com pacotes de 20 bytes ou maiores. */
class MontadorTresEmUm {
    val acc = Acumulador()
    val progresso: Double get() = minOf(100.0, acc.tamanho * 100.0 / Cmdt.TOTAL_3EM1)

    fun alimentar(c: ByteArray): TresEmUm? {
        acc.adicionar(c)
        if (acc.tamanho < 20) return null
        val g = Global.de(acc.dados.copyOfRange(0, 20))
        val (vel, fimVel) = secao(20, 0) ?: return null
        val (env, _) = secao(fimVel, 1) ?: return null
        return TresEmUm(g, vel, env)
    }

    private fun secao(off: Int, tipo: Int): Pair<Espectro, Int>? {
        if (acc.tamanho < off + 20) return null
        val b = acc.buf()
        val t = acc.dados[off].u()
        require(t == tipo) { "cabeçalho inesperado em $off: tipo $t (esperado $tipo)" }
        val blocos = if (acc.dados[off + 1].u() == 2) 40 else 80
        val escala = b.getFloat(off + 8).toDouble()
        val bin0 = b.getShort(off + 12).toInt()
        val fim = off + 20 + blocos * 20
        if (acc.tamanho < fim) return null
        val n = blocos * 10
        val vals = DoubleArray(n + 1)
        vals[0] = bin0 * escala
        for (k in 0 until n) vals[k + 1] = (b.getShort(off + 20 + 2 * k).toInt() and 0xFFFF) * escala
        return Espectro(DF, vals, escala) to fim
    }

    companion object { const val DF = 2.5 }
}

class ResultadoAssinatura(
    val taxa: Int,
    val quantidade: Int,
    val unidade: String,
    val global: Double,
    val tempo: DoubleArray,
    val espectro: DoubleArray,
) {
    val dt: Double get() = 1.0 / taxa
    val df: Double get() = taxa.toDouble() / quantidade
}

fun blocosDeEspectro(quantidade: Int): Int = when (quantidade) {
    1024 -> 2; 2048 -> 4; 4096 -> 7; 8192 -> 13; else -> 1
}

/** Junta a forma de onda e/ou o espectro configurados ("signature"). */
class MontadorAssinatura(status: StatusDados) {
    val taxa: Int = status.taxa ?: error("configuração inválida no sensor: ${status.descrever()}")
    val quantidade: Int = status.quantidade ?: error("configuração inválida no sensor: ${status.descrever()}")
    val unidade: String = Cmdt.NOME_UNIDADE[status.unidade] ?: status.unidade.toString()
    val blocosTempo = if (status.vista == Cmdt.VISTA_TEMPO || status.vista == Cmdt.VISTA_AMBOS) quantidade / Cmdt.AMOSTRAS_BLOCO else 0
    val blocosEspectro = if (status.vista == Cmdt.VISTA_ESPECTRO || status.vista == Cmdt.VISTA_AMBOS) blocosDeEspectro(quantidade) else 0
    val acc = Acumulador()

    val bytesEsperados: Int get() = (blocosTempo + blocosEspectro) * Cmdt.BYTES_BLOCO
    val progresso: Double get() = minOf(100.0, acc.tamanho * 100.0 / bytesEsperados)

    /** Prazo para a captura chegar inteira, em ms. */
    fun prazoMs(): Long = ((maxOf(5.0, quantidade.toDouble() / taxa + bytesEsperados / 20 * 0.06) + 5.0) * 1000).toLong()

    fun alimentar(c: ByteArray): ResultadoAssinatura? {
        acc.adicionar(c)
        if (acc.tamanho < bytesEsperados) return null
        val b = acc.buf()
        val tempo = DoubleArray(blocosTempo * Cmdt.AMOSTRAS_BLOCO)
        val espectro = DoubleArray(blocosEspectro * Cmdt.AMOSTRAS_BLOCO)
        var global = 0.0
        for (idx in 0 until blocosTempo + blocosEspectro) {
            val off = idx * Cmdt.BYTES_BLOCO
            val escala = b.getFloat(off).toDouble()
            if (idx == 0) {
                // bytes 5..7 entram como os 3 bytes altos de um uint32 LE
                val bruto = (acc.dados[off + 5].u().toLong() shl 8) or (acc.dados[off + 6].u().toLong() shl 16) or
                    (acc.dados[off + 7].u().toLong() shl 24)
                global = escala * bruto
            }
            val (alvo, base) = if (idx < blocosTempo) tempo to idx * Cmdt.AMOSTRAS_BLOCO
            else espectro to (idx - blocosTempo) * Cmdt.AMOSTRAS_BLOCO
            for (k in 0 until Cmdt.AMOSTRAS_BLOCO) alvo[base + k] = b.getShort(off + 8 + 2 * k) * escala
        }
        val espCortado = if (espectro.isEmpty()) espectro
        else espectro.copyOf(minOf(espectro.size, (quantidade / 2.56 + 1).toInt()))
        return ResultadoAssinatura(taxa, quantidade, unidade, global, tempo, espCortado)
    }
}

/** Junta as 4 notificações do diagnóstico ([79,0,0,0,0]). */
class MontadorDiagnostico {
    val dados = linkedMapOf<String, Any>()

    fun alimentar(d: ByteArray): Map<String, Any>? {
        if (d.size < 4 || d[0].u() != 79) return null
        val b = le(d)
        when (d[1].u()) {
            0 -> if (d.size >= 20) {
                dados["rev_bgm113"] = b.getInt(4); dados["rev_mk24"] = b.getInt(8)
                dados["serial"] = b.getInt(12); dados["tempo_ligado"] = b.getInt(16)
            }
            1 -> if (d.size >= 20) {
                dados["bateria_pct"] = d[2].u(); dados["bateria_v"] = b.getFloat(4)
                dados["mult_acel"] = b.getFloat(8); dados["mult_vel"] = b.getFloat(12); dados["mult_env"] = b.getFloat(16)
            }
            2 -> if (d.size >= 16) {
                dados["temp_mk24"] = b.getFloat(4); dados["temp_ir_alvo"] = b.getFloat(8)
                dados["temp_ir_ambiente"] = b.getFloat(12)
            }
            3 -> if (d.size >= 20) {
                dados["mems_x"] = b.getFloat(4); dados["mems_y"] = b.getFloat(8); dados["mems_z"] = b.getFloat(12)
                dados["data_calibracao_bruta"] = b.getInt(16)
                return dados
            }
        }
        return null
    }
}
