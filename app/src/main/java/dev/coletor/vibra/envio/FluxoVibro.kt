package dev.coletor.vibra.envio

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * Cliente HTTP do Fluxo Vibro. Pelo cabo USB, `adb reverse tcp:8000 tcp:8000` faz o
 * `http://127.0.0.1:8000` do celular chegar ao Fluxo Vibro rodando no PC.
 */
class FluxoVibro(servidor: String, private val token: String = "") {
    private val base = servidor.trimEnd('/')

    suspend fun hierarquias(): String = pedir("GET", "/api/hierarquias")

    suspend fun rota(hierarquiaId: Long): String = pedir("GET", "/api/celular/rota/$hierarquiaId")

    suspend fun descarregar(corpo: String): String = pedir("POST", "/api/celular/descarregar", corpo)

    private suspend fun pedir(metodo: String, caminho: String, corpo: String? = null): String =
        withContext(Dispatchers.IO) {
            val c = URL(base + caminho).openConnection() as HttpURLConnection
            try {
                c.requestMethod = metodo
                c.connectTimeout = 5_000
                c.readTimeout = 30_000
                c.setRequestProperty("Accept", "application/json")
                if (token.isNotBlank()) c.setRequestProperty("X-Token", token)
                if (corpo != null) {
                    c.doOutput = true
                    c.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    c.outputStream.use { it.write(corpo.toByteArray(Charsets.UTF_8)) }
                }
                val codigo = c.responseCode
                val texto = (if (codigo in 200..299) c.inputStream else c.errorStream)
                    ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                if (codigo !in 200..299) throw IOException("Fluxo Vibro respondeu $codigo: ${texto.take(200)}")
                texto
            } finally {
                c.disconnect()
            }
        }
}
