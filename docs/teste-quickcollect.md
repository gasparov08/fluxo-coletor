# Teste do SKF QuickCollect (CMDT 391) pelo celular

Objetivo: confirmar, com o sensor de verdade, que o protocolo Bluetooth que tiramos do app da SKF está certo. O app grava **todos os bytes** trocados com o sensor. Se algo não bater, é por essa captura que o código é corrigido.

A versão 0.6 do Fluxo Coletor foi testada só no PC, com dados sintéticos. Ela nunca conversou com um sensor real.

## Antes de ir

1. Instale o `apk/fluxo-coletor-0.6.apk` no celular. Mande o arquivo para você mesmo (WhatsApp, Drive) e abra no celular, ou baixe do GitHub logado na sua conta. O Android vai pedir para permitir a instalação de "fontes desconhecidas": permita só para esse app.
   - Se o celular já tem o Fluxo Coletor instalado deste PC (o Moto G8 Plus), a 0.6 instala por cima, sem perder a rota.
   - Em outro celular, se aparecer "conflito de assinatura", desinstale a versão antiga primeiro.
2. Abra o app, vá em **Sensores → SKF QuickCollect (Bluetooth)** e toque em **Dar permissão**. Aceite o Bluetooth e a localização. O Android exige a localização para fazer busca Bluetooth; o app não usa o GPS para nada.
3. Deixe o **Bluetooth** e a **Localização** do celular ligados.

## No escritório (uns 15 minutos)

1. **Ligue o sensor.** O LED de comunicação deve piscar em verde.
2. **Feche o app da SKF** em qualquer celular perto, ou desligue o Bluetooth dele. O sensor aceita uma conexão por vez.
3. **Procurar sensor.** O sensor aparece em destaque, com nome `CMDT-...`. Toque nele.
4. **Conectar.** O registro embaixo mostra modelo, firmware e bateria, e termina com `Pronto para medir.`
   - Se o Android pedir PIN ou pareamento, anote: pela análise ele não deveria pedir.
5. **Sensor parado na mesa:** toque em **Ao vivo 15 s**. A velocidade e o gE devem ficar perto de zero e a temperatura perto da ambiente.
6. **Sensor preso no mancal**, com a máquina rodando: toque em **Teste completo**. Ele faz diagnóstico, 10 s ao vivo, 3 em 1, forma de onda em g e em mm/s. Leva perto de 1 minuto. No fim aparece `TESTE COMPLETO: tudo OK` ou quantos passos falharam.
7. **Se der:** meça o mesmo ponto com o app da SKF (desconecte o nosso antes) e anote velocidade, gE e temperatura para comparar.
8. **Mandar captura:** a tecla de baixo gera um `.zip` e abre o compartilhar do Android. Mande para você por WhatsApp, e-mail ou Drive.

Mesmo que falhe na conexão ou no meio, **mande a captura**: ela mostra exatamente onde parou. Uma foto da tela do registro também ajuda.

## O que vem no .zip

| Arquivo | Conteúdo |
|---|---|
| `raw.jsonl` | Cada byte trocado com o sensor, com horário. Mesmo formato do teste em Python |
| `resumo.json` | Serviços Bluetooth, informações, diagnóstico, valores e erros |
| `ao_vivo.csv`, `3em1_*.csv`, `forma_de_onda*.csv`, `espectro*.csv` | Cada medição |

As capturas ficam no celular em `Android/data/dev.coletor.vibra/files/capturas`. O `resumo.json` tem o número de série do sensor: é do escritório, não precisa esconder entre nós, mas não vai para o repositório.

## Usar o sensor na rota

Depois de conectado, o QuickCollect aparece na lista de **Sensores**. Escolhendo ele, as medições de Rota, Fora de rota e Conformidade usam o sensor (forma de onda em g a 2560 Hz, que cobre a faixa de 10 a 1000 Hz da ISO 10816).

## Segurança

O app só escreve nas duas características de comando do sensor. Ele se recusa a escrever nos serviços de atualização de firmware (OTA) e só manda os comandos de controle 2 (desligar o timer de inatividade) e 79 (diagnóstico). Isso tem teste automático.
