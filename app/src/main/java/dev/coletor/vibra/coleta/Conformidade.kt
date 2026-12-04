package dev.coletor.vibra.coleta

/**
 * Zonas de severidade de vibração, no modelo da ISO 10816-3 / ISO 20816-3
 * (velocidade RMS de 10 a 1000 Hz, máquinas industriais de 15 kW a 50 MW).
 *
 * A: máquina nova · B: operação contínua sem restrição · C: operação por tempo limitado
 * D: vibração capaz de causar dano.
 */
enum class Zona(val descricao: String) {
    A("Máquina nova ou recém-reparada"),
    B("Aceitável para operação contínua"),
    C("Tempo limitado: programar intervenção"),
    D("Severa: risco de dano"),
}

/** Classe da máquina, com os limites A/B, B/C e C/D em mm/s RMS. */
enum class ClasseMaquina(val rotulo: String, val limiteAB: Double, val limiteBC: Double, val limiteCD: Double) {
    GRUPO2_RIGIDA("Grupo 2 (15 a 300 kW), base rígida", 1.4, 2.8, 4.5),
    GRUPO2_FLEXIVEL("Grupo 2 (15 a 300 kW), base flexível", 2.3, 4.5, 7.1),
    GRUPO1_RIGIDA("Grupo 1 (acima de 300 kW), base rígida", 2.3, 4.5, 7.1),
    GRUPO1_FLEXIVEL("Grupo 1 (acima de 300 kW), base flexível", 3.5, 7.1, 11.0),
}

/** Zona em que cai uma velocidade RMS [mmS] para a [classe] dada. */
fun classificar(mmS: Double, classe: ClasseMaquina): Zona = when {
    mmS < classe.limiteAB -> Zona.A
    mmS < classe.limiteBC -> Zona.B
    mmS < classe.limiteCD -> Zona.C
    else -> Zona.D
}
