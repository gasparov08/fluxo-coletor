package dev.coletor.vibra.sensor

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/**
 * Adaptador do acelerômetro interno do celular.
 *
 * Serve só para desenvolver o app sem sensor externo: no Moto G8 Plus ele chega a ~416 Hz
 * (vê vibração até ~200 Hz), tem ruído alto e fica preso numa carcaça de plástico.
 * Nenhum laudo pode sair daqui.
 */
class AcelerometroDoCelular(context: Context) : FonteDeVibracao {

    private val gerente = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val sensor: Sensor = gerente.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        ?: error("este celular não tem acelerômetro")

    override val nome: String = "Acelerômetro do celular (${sensor.name})"

    override val taxaMaxima: Double =
        if (sensor.minDelay > 0) 1_000_000.0 / sensor.minDelay else 0.0

    override suspend fun capturar(quantidade: Int, eixo: Eixo): FormaDeOnda =
        suspendCancellableCoroutine { cont ->
            val valores = DoubleArray(quantidade)
            val tempos = LongArray(quantidade)
            var i = 0
            val indice = eixo.ordinal
            val ouvinte = object : SensorEventListener {
                override fun onSensorChanged(e: SensorEvent) {
                    if (i >= quantidade) return
                    valores[i] = e.values[indice].toDouble() / SensorManager.GRAVITY_EARTH  // m/s² -> g
                    tempos[i] = e.timestamp
                    i++
                    if (i == quantidade) {
                        gerente.unregisterListener(this)
                        // Taxa efetiva medida pelos carimbos de tempo (o Android não garante a pedida).
                        val duracaoNs = (tempos[quantidade - 1] - tempos[0]).coerceAtLeast(1)
                        val taxa = (quantidade - 1) * 1e9 / duracaoNs
                        if (cont.isActive) {
                            cont.resume(FormaDeOnda(valores, taxa, nome, System.currentTimeMillis()))
                        }
                    }
                }

                override fun onAccuracyChanged(s: Sensor?, precisao: Int) = Unit
            }
            // Período 0 = o mais rápido que o sensor aguenta.
            gerente.registerListener(ouvinte, sensor, 0)
            cont.invokeOnCancellation { gerente.unregisterListener(ouvinte) }
        }
}
