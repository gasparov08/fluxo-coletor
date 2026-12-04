# Fluxo Coletor (app Android)

Coletor de vibração para Android, com jeito de coletor portátil: menu com Rota, Fora de rota,
Sensores, Conformidade e Configuração. Carrega a rota do **Fluxo Vibro**, coleta ponto a ponto,
guarda tudo no celular e descarrega de volta no Fluxo Vibro.

## Compilar e instalar

```powershell
$env:JAVA_HOME = "C:\Users\lucas\Tools\jdk\jdk-21.0.12.1+1"
.\gradlew.bat testDebugUnitTest assembleDebug
adb install -r app\build\outputs\apk\debug\app-debug.apk
```

Kotlin 2.4, Compose, AGP 9.5, compileSdk 37.2, **minSdk 29** (Android 10). Testes no PC: sinal
(FFT, RMS, velocidade), zonas ISO 10816-3, alarme de ponto, rota, JSON e sensor simulado.

## Sensores

| Sensor | Para quê |
|---|---|
| **Sensor simulado** (padrão) | Sinal sintético com velocidade e frequência ajustáveis em Sensores. Serve para testar rota e alarmes sem máquina |
| Acelerômetro do celular | ~416 Hz no Moto G8 Plus; só para desenvolver, não mede vibração de máquina |
| **SKF QuickCollect CMDT 391** (0.6) | Por Bluetooth. Procurar, conectar, ao vivo, 3 em 1, forma de onda, diagnóstico e captura de todos os bytes. Ainda não testado com o sensor real: roteiro em [`docs/teste-quickcollect.md`](docs/teste-quickcollect.md) |
| (próximo) Sensor próprio | Por Bluetooth |

## Conexão com o Fluxo Vibro (automática)

O app acha o Fluxo Vibro sozinho ao tocar em **Carregar** ou **Descarregar**, nesta ordem:
1. o último endereço que funcionou (fica guardado em Configuração);
2. o cabo USB (`http://127.0.0.1:8010` ou `:8000`, se houver `adb reverse`);
3. a rede Wi-Fi do celular: pergunta `/api/celular/ola` nas portas 8010 e 8000 de todos os
   endereços da faixa (x.x.x.1 a x.x.x.254). Leva poucos segundos.

Para funcionar pelo Wi-Fi, o celular precisa estar na mesma rede do PC e o Fluxo Vibro precisa
estar aberto para a rede (`--host 0.0.0.0`). No PC do Lucas isso já está pronto: o atalho
"Fluxo Vibro (celular)" na pasta Inicializar do Windows abre `servidor-celular-oculto.vbs`, que
roda `servidor-celular.cmd` (banco de teste, porta 8010, sem janela, log em
`dados	este-celular\servidor.log`). Testado em 01/12/2026 sem cabo: o app achou
`http://192.168.1.104:8010` sozinho (`docs\wifi-conectado.png`).

Coletar: **Rota → Carregar** → escolher a hierarquia → **Próximo → Medir → Próximo…** →
**Descarregar**. **Apagar rota do celular** (na tela da Rota, com confirmação) limpa a rota e
as leituras do aparelho; avisa se ainda houver leituras não descarregadas. As medições vão para os pontos de origem (origem "celular"); reenviar não
duplica; o ✓ marca o que já foi.

### Fluxo Vibro de teste (sem mexer nos dados dos clientes)

```powershell
cd "C:\Users\lucas\Documents\projetos\ferramentas\fluxo vibro"
$env:FLUXOVIBRO_BANCO = "dados\teste-celular\teste-celular.db"
$env:FLUXOVIBRO_PORTA_INGESTAO = "9110"
.\.venv\Scripts\python.exe -m fluxovibro servidor --porta 8010
```

O banco de teste tem a "Planta Teste Celular": 3 máquinas × 3 pontos em mm/s, alerta 4,5 e perigo
7,1. O painel fica em http://127.0.0.1:8010.

## Testado em 01/12/2026 (Moto G8 Plus, Android 10, pelo cabo)

Rota carregada do Fluxo Vibro de teste (9 pontos); 3 pontos a 2,0 mm/s (normal) e 1 a 5,39 mm/s
(alerta) com o sensor simulado; app fechado à força e reaberto com as 4 medições guardadas;
descarga de 4 medições, gravadas nos pontos certos, com o alarme propagado até a planta no Fluxo
Vibro. Prints em `docs\ciclo-*.png`.

## Ainda não feito

- Bluetooth (busca de sensores, QuickCollect, sensor próprio).
- Notas codificadas e rotação por ponto.
- Ponte com o @ptitude (via `.MAB` do Fluxo Vibro).
