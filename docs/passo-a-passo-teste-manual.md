# Passo a passo: criar, carregar, coletar e descarregar uma rota no celular

Roteiro para o Lucas fazer sozinho o ciclo completo: criar a rota no Fluxo Vibro, carregar no
Moto G8 Plus, coletar com o sensor simulado, descarregar e conferir no painel. Leva uns 20 minutos.

> **Use o Fluxo Vibro de teste** (porta 8010, banco separado). Assim nada do que você criar
> aqui se mistura com os dados dos clientes.

---

## Parte 1. Preparar o PC (uma vez por sessão)

**1.1 Subir o Fluxo Vibro de teste.** Abra um PowerShell e rode, um por vez:

```powershell
cd "C:\Users\lucas\Documents\projetos\ferramentas\fluxo vibro"
```

```powershell
$env:FLUXOVIBRO_BANCO = "dados\teste-celular\teste-celular.db"; $env:FLUXOVIBRO_PORTA_INGESTAO = "9110"; .\.venv\Scripts\python.exe -m fluxovibro servidor --porta 8010
```

Deixe essa janela aberta. Quando aparecer `Uvicorn running on http://127.0.0.1:8010`, está pronto.

> Se der erro de porta em uso, o servidor de teste já está rodando: pule para o 1.2.

**1.2 Abrir o painel** no navegador: http://127.0.0.1:8010

**1.3 Ligar o celular no cabo** (tela desbloqueada) e, num **segundo** PowerShell:

```powershell
adb devices
```

Tem que aparecer uma linha terminando em `device` (o Moto G8 Plus). Depois:

```powershell
adb reverse tcp:8000 tcp:8010
```

Isso faz o endereço `http://127.0.0.1:8000` do celular chegar ao Fluxo Vibro de teste do PC. Precisa
repetir toda vez que desligar e ligar o cabo.

---

## Parte 2. Criar a rota no Fluxo Vibro (painel)

**2.1 Nova hierarquia:** menu **Arquivo → Novo…**. Nome: `Minha Planta`. Confirme. As outras
hierarquias fecham e a nova abre na árvore à esquerda.

**2.2 Um conjunto:** botão direito em `Minha Planta` → **Inserir item…**
- Nome: `Caldeiraria`
- Tipo: **Conjunto (agrupa máquinas: setor, área, linha)**
- Deixe **Ativar coleta de dados** marcado.

**2.3 Duas máquinas:** botão direito em `Caldeiraria` → **Inserir item…**
- Nome: `Ventilador 01`, Tipo: **Máquina (recebe os pontos)**.
- Repita para `Ventilador 02`.

**2.4 Pontos:** botão direito em `Ventilador 01` → **Inserir ponto…**
- Na seleção do tipo de ponto, escolha uma aplicação de **velocidade**, com **Unidades = mm/s**.
  (O celular hoje mede pontos em **mm/s** ou **g**. Pontos em gE ficam fora da rota do celular, com
  aviso.)
- Abrem as propriedades do ponto. Em **Geral**: Nome `MLA H`, deixe **Ativar coleta de dados**
  marcado.
- Na aba **Alarme**: **Alerta** `4,5` e **Perigo** `7,1` (mm/s). Salve.
- Crie também `MLA V` e `MLOA H` do mesmo jeito.
- Faça o mesmo no `Ventilador 02` (pode usar outros limites, ex. alerta 2,8 e perigo 4,5).

> Confira: clicando em `Minha Planta`, a árvore mostra Caldeiraria → Ventilador 01 e 02 → pontos.

---

## Parte 3. Carregar a rota no celular

**3.1** Abra o app **Coletor Vibra** no celular.

**3.2** Confira o servidor: **CONFIGURAÇÃO** → "Servidor do Fluxo Vibro" = `http://127.0.0.1:8000`.
Volte (botão Voltar do Android).

**3.3** **ROTA → Carregar**. Aparece a lista de hierarquias do Fluxo Vibro. Toque em
**Minha Planta · 6 pontos**.

> Se já houver medições não descarregadas, o app avisa que elas serão apagadas.

**3.4** Aparece "Rota "Minha Planta" carregada: 6 pontos". Toque **OK**. A lista mostra
Caldeiraria → Ventilador 01 / 02 → pontos, todos com bolinha cinza (não medidos).

**Se der "Não foi possível falar com o Fluxo Vibro":** o servidor da parte 1.1 não está rodando, ou
falta o `adb reverse` da parte 1.3.

---

## Parte 4. Coletar (com o sensor simulado)

O sensor simulado gera uma vibração com a velocidade que você escolher. É assim que você testa os
alarmes sem máquina.

**4.1 Ajustar o sensor:** volte ao menu → **SENSORES**. O "Sensor simulado" já é o sensor em uso
(bolinha verde). Arraste **Velocidade** para uns **2 mm/s**. Volte.

**4.2 Medir os primeiros pontos:** **ROTA → Próximo**. Abre o ponto 1/6 (`MLA H` do Ventilador 01).
- Toque **Medir**. Em uns 2 segundos aparece o valor (~2,00 mm/s), a bolinha **verde** e "Normal",
  com o espectro embaixo.
- **Próximo → Medir** para `MLA V` e `MLOA H`.

**4.3 Provocar um alerta:** menu → **SENSORES** → Velocidade em uns **5 mm/s** → volte → **ROTA →
Próximo** → **Medir**. Com limites 4,5 / 7,1 o ponto fica **amarelo (Alerta)**.

**4.4 Provocar um perigo:** Velocidade em uns **9 mm/s** → mede o próximo ponto → **vermelho
(Perigo)**.

**4.5 Teste da memória:** feche o app de verdade (botão de apps recentes → arraste o Coletor Vibra
para fora). Abra de novo → **ROTA**. As medições têm que continuar lá ("x de 6 coletados · x a
descarregar").

---

## Parte 5. Descarregar

**5.1** Na lista da rota, toque **Descarregar**. Aparece "x medição(ões) descarregada(s) no Fluxo
Vibro". Toque **OK**.

**5.2** Cada ponto descarregado ganha um **✓** e o topo fica "0 a descarregar".

**5.3** Tocar Descarregar de novo não manda nada repetido (a tecla fica apagada).

---

## Parte 6. Conferir no Fluxo Vibro

No painel (http://127.0.0.1:8010), atualize a página (F5) e abra `Minha Planta`:

- [ ] A árvore mostra as cores de alarme: o ponto em alerta, o ventilador e a planta em amarelo
      (ou vermelho, se houver perigo).
- [ ] Clicando em `Ventilador 01`: o resumo da última coleta com o valor de cada ponto, os limites e
      a data.
- [ ] Clicando num ponto: aba **Tendência** com a medição, aba **Espectro** com o pico na frequência
      do sensor simulado (29,5 Hz, ou a que você escolheu em Sensores).
- [ ] O valor no painel bate com o valor que o celular mostrou.

---

## Parte 7. Repetir a coleta (segunda volta da rota)

Para ter tendência com mais de um ponto: no celular, **ROTA → Carregar → Minha Planta** de novo
(isso limpa a coleta anterior, que já foi descarregada), meça com outras velocidades e descarregue.
No painel, a aba **Tendência** passa a mostrar a evolução.

---

## Problemas comuns

| Sintoma | O que fazer |
|---|---|
| "Não foi possível falar com o Fluxo Vibro" | Servidor (1.1) rodando? `adb reverse tcp:8000 tcp:8010` depois de ligar o cabo? |
| A hierarquia não aparece no Carregar | Ela foi criada no Fluxo Vibro **de teste** (porta 8010)? |
| "nenhum ponto em mm/s ou g" | Os pontos estão em gE ou outra unidade; crie pontos em mm/s ou g |
| Ponto fica sempre verde | Confira os limites na aba Alarme do ponto e carregue a rota de novo |
| Descarregar apagado | Não há medição pendente, ou a rota é a de demonstração (que não veio do Fluxo Vibro) |

## Depois deste teste

Com a sua rota "Minha Planta" coletada, o próximo passo é a ponte com o @ptitude: exportar o
`.MAB` pelo Fluxo Vibro (**Arquivo → Exportar arquivo .MAB…**) e tentar importar no @ptitude.
