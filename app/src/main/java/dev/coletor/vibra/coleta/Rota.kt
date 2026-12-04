package dev.coletor.vibra.coleta

/** Estado de alarme de uma medição de ponto. */
enum class Estado { NAO_MEDIDO, NORMAL, ALERTA, PERIGO }

/**
 * Um ponto de medição da rota.
 *
 * @property id identificador do ponto no Fluxo Vibro (ou da rota de demonstração)
 * @property unidade unidade do valor global: "mm/s" (velocidade RMS) ou "g" (aceleração RMS)
 * @property alerta limite de alerta do valor global, na unidade do ponto (null = sem limite)
 * @property perigo limite de perigo do valor global, na unidade do ponto (null = sem limite)
 */
data class Ponto(
    val id: String,
    val nome: String,
    val descricao: String,
    val alerta: Double?,
    val perigo: Double?,
    val unidade: String = "mm/s",
)

data class Maquina(val nome: String, val pontos: List<Ponto>)

data class Conjunto(val nome: String, val maquinas: List<Maquina>)

/**
 * A rota carregada no coletor.
 *
 * @property origem de onde veio: "demo" ou o endereço do Fluxo Vibro
 * @property hierarquiaId hierarquia do Fluxo Vibro (null na demonstração)
 */
data class Rota(
    val nome: String,
    val planta: String,
    val conjuntos: List<Conjunto>,
    val origem: String = "demo",
    val hierarquiaId: Long? = null,
) {
    /** Todos os pontos na ordem de coleta, com o caminho até eles. */
    val pontos: List<PontoNaRota> = conjuntos.flatMap { c ->
        c.maquinas.flatMap { m -> m.pontos.map { PontoNaRota(c, m, it) } }
    }
}

data class PontoNaRota(val conjunto: Conjunto, val maquina: Maquina, val ponto: Ponto) {
    val caminho: String get() = if (conjunto.nome.isBlank()) maquina.nome else "${conjunto.nome} > ${maquina.nome}"
}

/**
 * Resultado guardado de um ponto coletado, com a forma de onda para descarregar depois.
 *
 * @property onda aceleração em g
 * @property enviada já descarregada no Fluxo Vibro
 */
class Leitura(
    val velocidadeRms: Double,
    val aceleracaoRms: Double,
    val instante: Long,
    val origem: String,
    val onda: DoubleArray = DoubleArray(0),
    val taxa: Double = 0.0,
    val enviada: Boolean = false,
) {
    fun comoEnviada() = Leitura(velocidadeRms, aceleracaoRms, instante, origem, onda, taxa, true)
}

/** Valor global da leitura na unidade do ponto. */
fun valorGlobal(ponto: Ponto, leitura: Leitura): Double =
    if (ponto.unidade == "g") leitura.aceleracaoRms else leitura.velocidadeRms

/** Estado de alarme de uma leitura contra os limites do ponto. */
fun avaliar(ponto: Ponto, leitura: Leitura?): Estado {
    if (leitura == null) return Estado.NAO_MEDIDO
    val v = valorGlobal(ponto, leitura)
    return when {
        ponto.perigo != null && v >= ponto.perigo -> Estado.PERIGO
        ponto.alerta != null && v >= ponto.alerta -> Estado.ALERTA
        else -> Estado.NORMAL
    }
}

/**
 * Monta a rota a partir da lista plana de pontos (formato do Fluxo Vibro), agrupando por conjunto e
 * máquina e mantendo a ordem em que vieram.
 */
fun montarRota(nome: String, itens: List<ItemDeRota>, origem: String, hierarquiaId: Long?): Rota {
    val conjuntos = LinkedHashMap<String, LinkedHashMap<String, MutableList<Ponto>>>()
    for (i in itens) {
        conjuntos.getOrPut(i.conjunto) { LinkedHashMap() }.getOrPut(i.maquina) { mutableListOf() }.add(i.ponto)
    }
    return Rota(
        nome = nome,
        planta = nome,
        conjuntos = conjuntos.map { (c, maquinas) -> Conjunto(c, maquinas.map { (m, pts) -> Maquina(m, pts) }) },
        origem = origem,
        hierarquiaId = hierarquiaId,
    )
}

data class ItemDeRota(val conjunto: String, val maquina: String, val ponto: Ponto)

/** Rota de demonstração, para usar sem o Fluxo Vibro. */
fun rotaDemo(): Rota {
    fun pontos(prefixo: String) = listOf(
        Ponto("$prefixo-MLA-H", "MLA H", "Mancal lado acoplado, horizontal", 4.5, 7.1),
        Ponto("$prefixo-MLA-V", "MLA V", "Mancal lado acoplado, vertical", 4.5, 7.1),
        Ponto("$prefixo-MLOA-H", "MLOA H", "Mancal lado oposto ao acoplado, horizontal", 4.5, 7.1),
    )
    return Rota(
        nome = "ROTA DEMO",
        planta = "Planta demonstração",
        conjuntos = listOf(
            Conjunto(
                "Utilidades",
                listOf(Maquina("Bomba de água 01", pontos("BA01")), Maquina("Motor da bomba 01", pontos("MB01"))),
            ),
            Conjunto("Ar comprimido", listOf(Maquina("Compressor 01", pontos("CP01")))),
        ),
    )
}
