package dev.coletor.vibra.sensor.cmdt

import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Uma sessão com o sensor gravada em arquivos, no mesmo formato do teste de campo em Python:
 * - raw.jsonl: todos os bytes trocados, com horário (a prova para validar o protocolo);
 * - resumo.json: informações, diagnóstico e valores medidos;
 * - CSVs de cada medição.
 */
class Captura(raiz: File) {
    val pasta: File = File(raiz, SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())).apply { mkdirs() }
    private val bruto = File(pasta, "raw.jsonl").bufferedWriter()
    private val t0 = System.nanoTime()
    private val usados = mutableMapOf<String, Int>()
    val resumo = linkedMapOf<String, Any?>()

    @Synchronized
    fun registrar(tipo: String, uuid: UUID, dados: ByteArray, nota: String = "") {
        val t = (System.nanoTime() - t0) / 1e9
        bruto.write(
            "{\"t\": ${"%.4f".format(Locale.US, t)}, \"kind\": \"$tipo\", \"uuid\": \"$uuid\", " +
                "\"len\": ${dados.size}, \"hex\": \"${dados.hex()}\", \"note\": ${json(nota)}}",
        )
        bruto.newLine()
        bruto.flush()
    }

    /** Nome livre na pasta: ao_vivo.csv, ao_vivo-2.csv, ... */
    @Synchronized
    fun nomeLivre(base: String, ext: String): String {
        val n = (usados[base] ?: 0) + 1
        usados[base] = n
        return if (n == 1) "$base.$ext" else "$base-$n.$ext"
    }

    fun csv(base: String, cabecalho: List<String>, linhas: List<List<Any?>>): File {
        val f = File(pasta, nomeLivre(base, "csv"))
        f.bufferedWriter().use { w ->
            w.write(cabecalho.joinToString(";")); w.newLine()
            linhas.forEach { l -> w.write(l.joinToString(";") { valorCsv(it) }); w.newLine() }
        }
        return f
    }

    @Synchronized
    fun salvarResumo() {
        File(pasta, "resumo.json").writeText(json(resumo, 0), Charsets.UTF_8)
    }

    @Synchronized
    fun fechar() {
        salvarResumo()
        runCatching { bruto.close() }
    }

    /** Junta a pasta inteira num .zip, para mandar por WhatsApp, e-mail ou Drive. */
    @Synchronized
    fun zipar(destino: File): File {
        bruto.flush()
        salvarResumo()
        destino.parentFile?.mkdirs()
        ZipOutputStream(destino.outputStream().buffered()).use { z ->
            pasta.listFiles()?.sortedBy { it.name }?.forEach { f ->
                z.putNextEntry(ZipEntry("${pasta.name}/${f.name}"))
                f.inputStream().use { it.copyTo(z) }
                z.closeEntry()
            }
        }
        return destino
    }

    companion object {
        private fun valorCsv(v: Any?): String = when (v) {
            null -> ""
            is Double -> "%.6g".format(Locale.US, v)
            is Float -> "%.6g".format(Locale.US, v)
            else -> v.toString()
        }

        /** JSON simples (Map, List, Pair, números, texto, booleano, nulo), sem depender do Android. */
        fun json(v: Any?, nivel: Int = -1): String {
            val (nl, ind, ind2) = if (nivel < 0) Triple("", "", "") else Triple("\n", "  ".repeat(nivel), "  ".repeat(nivel + 1))
            val prox = if (nivel < 0) -1 else nivel + 1
            return when (v) {
                null -> "null"
                is String -> "\"" + v.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n")
                    .replace("\r", "\\r").replace("\t", "\\t") + "\""
                is Boolean -> v.toString()
                is Double -> if (v.isFinite()) v.toString() else "null"
                is Float -> if (v.isFinite()) v.toString() else "null"
                is Number -> v.toString()
                is Pair<*, *> -> json(listOf(v.first, v.second), nivel)
                is Map<*, *> -> if (v.isEmpty()) "{}" else v.entries.joinToString(",$nl", "{$nl", "$nl$ind}") {
                    "$ind2${json(it.key.toString())}: ${json(it.value, prox)}"
                }
                is Iterable<*> -> {
                    val itens = v.toList()
                    if (itens.isEmpty()) "[]" else itens.joinToString(",$nl", "[$nl", "$nl$ind]") { "$ind2${json(it, prox)}" }
                }
                is DoubleArray -> json(v.toList(), nivel)
                is IntArray -> json(v.toList(), nivel)
                else -> json(v.toString())
            }
        }
    }
}
