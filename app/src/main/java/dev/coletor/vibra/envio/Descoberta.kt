package dev.coletor.vibra.envio

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.URL

/**
 * Acha o Fluxo Vibro sem o operador digitar endereço: tenta o último servidor que funcionou,
 * depois o cabo USB (127.0.0.1, com adb reverse) e por fim varre a rede Wi-Fi do celular
 * (a faixa x.x.x.1 a x.x.x.254) perguntando /api/celular/ola nas portas conhecidas.
 */
object Descoberta {
    val PORTAS = listOf(8010, 8000)

    /** Responde se em [servidor] há um Fluxo Vibro. */
    suspend fun responde(servidor: String, tempoMs: Int = 1_500): Boolean = withContext(Dispatchers.IO) {
        try {
            val c = URL(servidor.trimEnd('/') + "/api/celular/ola").openConnection() as HttpURLConnection
            try {
                c.connectTimeout = tempoMs
                c.readTimeout = tempoMs
                c.responseCode == 200 && c.inputStream.bufferedReader().use { it.readText() }.contains("fluxovibro")
            } finally {
                c.disconnect()
            }
        } catch (_: Exception) {
            false
        }
    }

    /** Endereço do Fluxo Vibro, ou null se não achou. [atual] é testado primeiro. */
    suspend fun procurar(atual: String?): String? {
        val diretos = buildList {
            if (!atual.isNullOrBlank()) add(atual.trimEnd('/'))
            PORTAS.forEach { add("http://127.0.0.1:$it") }
        }.distinct()
        for (s in diretos) if (responde(s)) return s
        return varrerRede()
    }

    /** IPv4 privados do celular (o do Wi-Fi), como "192.168.1.37". */
    fun enderecosLocais(): List<String> =
        NetworkInterface.getNetworkInterfaces().toList()
            .filter { it.isUp && !it.isLoopback }
            .flatMap { it.inetAddresses.toList() }
            .filterIsInstance<Inet4Address>()
            .filter { it.isSiteLocalAddress }
            .mapNotNull { it.hostAddress }

    /** Candidatos da mesma faixa /24, do mais provável (.1 a .254, sem o próprio celular). */
    fun candidatos(proprio: String): List<String> {
        val partes = proprio.split(".")
        if (partes.size != 4) return emptyList()
        val prefixo = partes.take(3).joinToString(".")
        return (1..254).map { "$prefixo.$it" }.filter { it != proprio }
    }

    private suspend fun varrerRede(): String? = coroutineScope {
        val limite = Semaphore(48)
        val alvos = enderecosLocais().flatMap { candidatos(it) }.distinct()
            .flatMap { ip -> PORTAS.map { "http://$ip:$it" } }
        val achados = alvos.map { s ->
            async(Dispatchers.IO) { limite.withPermit { if (responde(s, 700)) s else null } }
        }.awaitAll()
        achados.firstOrNull { it != null }
    }
}
