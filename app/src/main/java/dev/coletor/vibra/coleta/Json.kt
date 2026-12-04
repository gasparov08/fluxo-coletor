package dev.coletor.vibra.coleta

import org.json.JSONArray
import org.json.JSONObject

/** Conversões entre o formato JSON do Fluxo Vibro / arquivos locais e o modelo da rota. */
object Json {

    private fun JSONObject.doubleOuNull(chave: String): Double? =
        if (isNull(chave) || !has(chave)) null else getDouble(chave)

    /** Lê a resposta de GET /api/celular/rota/{id}. */
    fun rotaDoFluxo(texto: String, servidor: String): Rota {
        val o = JSONObject(texto)
        return montarRota(o.getString("nome"), itens(o), servidor, o.getLong("hierarquia_id"))
    }

    private fun itens(o: JSONObject): List<ItemDeRota> {
        val pontos = o.getJSONArray("pontos")
        return (0 until pontos.length()).map { i ->
            val p = pontos.getJSONObject(i)
            ItemDeRota(
                conjunto = p.optString("conjunto", ""),
                maquina = p.getString("maquina"),
                ponto = Ponto(
                    id = p.get("id").toString(),
                    nome = p.getString("nome"),
                    descricao = p.optString("descricao", ""),
                    alerta = p.doubleOuNull("alerta"),
                    perigo = p.doubleOuNull("perigo"),
                    unidade = p.optString("unidade", "mm/s"),
                ),
            )
        }
    }

    /** Rota para guardar no celular (mesmo formato do Fluxo Vibro, com a origem). */
    fun rotaParaArquivo(r: Rota): String {
        val pontos = JSONArray()
        r.pontos.forEach { pr ->
            pontos.put(
                JSONObject()
                    .put("id", pr.ponto.id).put("nome", pr.ponto.nome).put("descricao", pr.ponto.descricao)
                    .put("unidade", pr.ponto.unidade).put("maquina", pr.maquina.nome).put("conjunto", pr.conjunto.nome)
                    .put("alerta", pr.ponto.alerta ?: JSONObject.NULL).put("perigo", pr.ponto.perigo ?: JSONObject.NULL),
            )
        }
        return JSONObject()
            .put("nome", r.nome).put("origem", r.origem)
            .put("hierarquia_id", r.hierarquiaId ?: JSONObject.NULL)
            .put("pontos", pontos).toString()
    }

    fun rotaDoArquivo(texto: String): Rota {
        val o = JSONObject(texto)
        val hierarquia = if (o.isNull("hierarquia_id")) null else o.getLong("hierarquia_id")
        return montarRota(o.getString("nome"), itens(o), o.optString("origem", "demo"), hierarquia)
    }

    fun leiturasParaArquivo(leituras: Map<String, Leitura>): String {
        val o = JSONObject()
        leituras.forEach { (id, l) ->
            o.put(
                id,
                JSONObject().put("vel", l.velocidadeRms).put("acel", l.aceleracaoRms).put("instante", l.instante)
                    .put("origem", l.origem).put("taxa", l.taxa).put("enviada", l.enviada)
                    .put("onda", JSONArray().apply { l.onda.forEach { put(it) } }),
            )
        }
        return o.toString()
    }

    fun leiturasDoArquivo(texto: String): Map<String, Leitura> {
        val o = JSONObject(texto)
        return o.keys().asSequence().associateWith { id ->
            val l = o.getJSONObject(id)
            val onda = l.getJSONArray("onda")
            Leitura(
                velocidadeRms = l.getDouble("vel"),
                aceleracaoRms = l.getDouble("acel"),
                instante = l.getLong("instante"),
                origem = l.getString("origem"),
                onda = DoubleArray(onda.length()) { onda.getDouble(it) },
                taxa = l.getDouble("taxa"),
                enviada = l.getBoolean("enviada"),
            )
        }
    }

    /** Corpo de POST /api/celular/descarregar. */
    fun descarga(leituras: Map<String, Leitura>, operador: String): String {
        val medicoes = JSONArray()
        leituras.forEach { (id, l) ->
            medicoes.put(
                JSONObject().put("ponto_id", id.toLong()).put("ts", l.instante / 1000.0)
                    .put("taxa_amostragem", l.taxa).put("origem", l.origem)
                    .put("operador", operador.ifBlank { JSONObject.NULL })
                    .put("onda", JSONArray().apply { l.onda.forEach { put(it) } }),
            )
        }
        return JSONObject().put("medicoes", medicoes).toString()
    }

    /** Lê GET /api/hierarquias: lista de (id, nome, pontos). */
    fun hierarquias(texto: String): List<Triple<Long, String, Int>> {
        val a = JSONArray(texto)
        return (0 until a.length()).map { i ->
            val h = a.getJSONObject(i)
            Triple(h.getLong("id"), h.getString("nome"), h.optInt("pontos", 0))
        }
    }

    /** Resultado do descarregar: ids gravados ou repetidos (os dois contam como entregues). */
    fun entregues(texto: String): Pair<Set<String>, List<String>> {
        val r = JSONObject(texto).getJSONArray("resultados")
        val ok = mutableSetOf<String>()
        val erros = mutableListOf<String>()
        for (i in 0 until r.length()) {
            val item = r.getJSONObject(i)
            val id = item.get("ponto_id").toString()
            if (item.has("erro")) erros += "ponto $id: ${item.getString("erro")}" else ok += id
        }
        return ok to erros
    }
}
