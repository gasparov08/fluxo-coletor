package dev.coletor.vibra

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import dev.coletor.vibra.coleta.Coletor
import dev.coletor.vibra.sensor.AcelerometroDoCelular
import dev.coletor.vibra.sensor.QuickCollect
import dev.coletor.vibra.sensor.cmdt.ClienteCmdt
import dev.coletor.vibra.sensor.SensorSimulado
import dev.coletor.vibra.ui.Ajustes
import dev.coletor.vibra.ui.App

class MainActivity : ComponentActivity() {
    private val quickCollect by lazy { ClienteCmdt(applicationContext) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val fontes = listOf(SensorSimulado(), AcelerometroDoCelular(this), QuickCollect(quickCollect))
        val coletor = Coletor(filesDir)
        val ajustes = Ajustes(getSharedPreferences("ajustes", MODE_PRIVATE))
        setContent { App(fontes, coletor, ajustes) }
    }

    override fun onDestroy() {
        if (isFinishing) quickCollect.desconectar()
        super.onDestroy()
    }
}
