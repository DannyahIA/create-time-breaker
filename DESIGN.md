# Create: Time Breaker — design

Addon do Create sobre dobrar o tempo com força rotacional. Inspiração livre em Quantum Break (sem usar nomes ou visuais do jogo).

## Base física

Máquinas do tempo teóricas em forma de anel:

- **Ronald Mallett**: luz circulando num anel arrasta o espaço-tempo junto (frame dragging).
- **Amos Ori**: vácuo em forma de rosca cercado de matéria.
- **Frank Tipler** (cilindro girando) foi a primeira ideia, trocada pelo anel por ser mais interessante de construir.
- **Alcubierre** (bolha de dobra) é a base do motor de navio e do futuro motor de dobra.

## A máquina: anel acelerador

### Fase A: túnel acelerador (implementado)

O anel é um tubo de feixe que o jogador passa ao longo de um túnel, como num acelerador de verdade.

| Peça | Função |
|---|---|
| Tubo do Feixe | Funciona como os canos de fluido do Create: liga em qualquer vizinho (inclusive em cima e embaixo), faz curva sozinho e uma ponta solta fica aberta em linha reta. Reto, usa o modelo do cano de vidro do Create; com curva, as peças de cotovelo do cano de cobre. Tem ajudante de colocação para estender trechos retos. |
| Dipolo | Ímã de curvatura. Encapsula qualquer tubo (reto ou curva) mantendo as aberturas; a chave inglesa num lado abre ou fecha aquele lado, como os canos encapsulados do Create. |
| Quadrupolo | Ímã de foco. Encapsula um tubo reto horizontal. |
| Cavidade RF | Acelera o feixe. Encapsula um tubo reto horizontal e recebe um eixo vertical (por cima ou por baixo). 8 SU por RPM. |
| Injetor | Controlador do anel, de fora, virado para qualquer peça. Desenha o feixe dentro dos tubos. |
| Núcleo Temporal | Fase B. Gaiola dentro do anel que segura um mini buraco negro alimentado pelo feixe. |
| Emissor de Contenção | Fase B. Em pares opostos em volta do núcleo, movido a eixo; segura o buraco negro. |

Encapsular é clicar com o item no tubo; agachar com a chave inglesa tira a carcaça e devolve o item. Tem uma cena de Ponder ("Montando um Anel Acelerador") para as peças.

### Regras do anel (implementadas)

- O injetor segue o feixe a partir da peça na frente dele, sempre saindo pela abertura por onde não entrou. O anel fecha quando volta ao começo com cada vizinho abrindo para a peça anterior.
- Cada peça do anel tem exatamente duas aberturas. Tubos que se juntam em três ou mais direções viram **ramificação**, e o injetor aponta onde.
- O anel fica num único nível Y (um desvio para cima ou para baixo é reportado).
- Entre 12 e 1024 peças. Como os tubos fazem curva sozinhos, o anel pode ter qualquer formato, inclusive redondo (em escada).
- **Curvas**: toda curva precisa de um dipolo a no máximo 2 peças de distância ao longo do anel. Um anel redondo pede um dipolo a cada poucas peças, não um em cada degrau.
- **Foco**: no máximo 12 peças seguidas sem quadrupolo; senão o injetor aponta onde o feixe se espalha.
- **Cavidades RF**: o campo de cada uma é a velocidade do eixo (zero se a rede estiver sobrecarregada), com sinal pelo sentido de giro. As que giram ao contrário da maioria empurram o feixe para trás. **Sincronia de fase** = cavidade mais lenta / mais rápida; o campo total é multiplicado por ela. Uma cavidade parada zera o anel.
- **Campo total** = (campo a favor − campo contra) × sincronia.
- Os óculos no injetor mostram estado, problema com posição, diâmetro, cavidades, sincronia, cavidades invertidas e campo.
- Com parte do anel em chunk descarregado, o injetor não muda nada até tudo carregar.
- O feixe é desenhado por um renderizador do injetor: uma linha de luz no centro dos tubos, com os cantos da escada arredondados (algoritmo de Chaikin) para um anel em escada parecer redondo, e uma cabeça brilhante dando voltas, mais rápida quanto mais energia. Azul sem efeito, verde no nível 1, laranja com faíscas na zona instável, roxo no Dia Zero.

### Fase B: núcleo de buraco negro (etapa 1 implementada)

O núcleo segura um mini buraco negro. As relações são as reais, em escala de jogo (código em `content/core/BlackHole.java`):

- **Raio de Schwarzschild** rₛ = 2GM/c², aqui 0,2 bloco por unidade de massa.
- **Sombra** de 2,598 rₛ (luz que passa mais perto cai), **esfera de fótons** em 1,5 rₛ, **borda interna do disco** (órbita estável mais interna, ISCO) em 3 rₛ.
- **Radiação Hawking**: perde massa a K/M² por tick, então sozinho um buraco de massa M dura M³/3K. Com K = 1/60000: uma semente de 0,125 some em ~2 s, um buraco de 1 de massa dura ~17 min, um de 3 dura horas.
- **Alimentação pelo feixe**: um feixe no Dia Zero alimenta 1 de massa em 30 s; mais fraco, proporcionalmente menos; abaixo do nível 1, nada.
- **Massa crítica** √(K/alimentação): só acima dela a alimentação vence a evaporação. O equilíbrio é instável, como na física real: o buraco precisa ser semeado acima da crítica (1,25×) para crescer, e se o feixe enfraquecer abaixo do que a massa precisa, ele encolhe cada vez mais rápido até evaporar num **clarão de Hawking**. No Dia Zero a crítica é 0,1; no começo do nível 1, ~0,22.
- **Acender**: só com contenção funcionando e o feixe no nível 1 ou acima.

**Contenção** (código em `content/core/Containment.java`): buracos negros carregados (Reissner–Nordström) podem ser segurados eletromagneticamente, mas só com forças equilibradas.
- **Emissor de Contenção**: bloco cinético com eixo atrás (como o Motor do Create), frente virada para o núcleo, a até 4 blocos, sem nada no meio. 4 SU por RPM.
- Os emissores funcionam em **pares opostos**; cada eixo segura o que o emissor mais lento do par aguenta. Um par a 256 RPM segura 1 de massa; três pares, 3. Emissor sobrecarregado não segura nada.
- O campo desvia a alimentação que passa da capacidade, então o buraco para de crescer nela.
- **Rompimento**: se a capacidade ficar abaixo da massa por 2 s, ou se o núcleo for quebrado com um buraco dentro, ele se solta. Um buraco solto **cai**, como cairia de verdade: atravessa a matéria engolindo um poço até algo inquebrável (rocha-mãe) ou o fundo do mundo, puxa entidades (força ∝ M/r²), fere quem chega na sombra e engole itens. Some num clarão de Hawking lá embaixo.

**Viagem ao Dia Zero**: precisa de pelo menos 1 de massa no buraco (logo, pelo menos um par de emissores a 256 RPM) e o feixe no Dia Zero. A viagem tira 1 de massa.

**Visual sem shader** (`BlackHoleRenderer`): esfera preta com o tamanho da sombra (2,598 rₛ, que é como um buraco de Schwarzschild aparece de qualquer distância), anel de fótons sempre virado para a câmera, disco de acreção de 3 rₛ a 5 rₛ com temperatura ∝ r^(−3/4) e órbitas ∝ r^(−3/2) (o interior gira mais rápido). Os dois aros agora são as bobinas de contenção, logo fora do disco; aparecem só com contenção ligada. O núcleo virou uma gaiola aberta para o buraco aparecer lá dentro.

Os óculos no núcleo mostram a contenção (capacidade e cada par), a massa e a capacidade, rₛ e sombra, aviso de contenção fraca, quanto tempo ele dura sem alimentação e se já dá para viajar.

### Etapa 2: lente gravitacional (implementada)

Shader de pós-processamento (`assets/timebreaker/shaders/program/lensing.fsh`) aplicado depois do mundo e antes da mão:

- Para cada pixel, calcula o parâmetro de impacto x = b / rₛ a partir da distância ao centro do buraco na tela.
- **Dentro de 12 rₛ** integra a geodésica nula exata (equação de Binet, u'' = −u + 1,5u², RK4); **fora**, usa a série de deflexão fraca de quarta ordem (Keeton & Petters 2005): 2/x + 15π/(16x²) + 16/(3x³) + 3465π/(1024x⁴).
- **Equação da lente** para fundo distante: o pixel em θ mostra o que está em θ − α(b); se der negativo, vem do lado oposto (anel de Einstein).
- **Sombra**: x < 3√3/2 ≈ 2,598 fica preto.
- Só distorce o que está **atrás** do buraco (compara com o buffer de profundidade); o que está na frente, como a metade da frente do disco, passa intacto. A metade de trás do disco é desviada por cima e por baixo da sombra.
- Some suavemente até 80 rₛ.
- A mesma conta existe em Java (`LensingMath`) e os GameTests a conferem: concorda com a série de campo fraco longe do buraco, cresce até o anel de fótons, e as duas formas batem onde o shader troca de uma para a outra.
- Só o buraco de maior tamanho aparente na tela recebe a lente; os outros ficam com o visual geométrico.
- Com um shaderpack do Iris/Oculus ativo, ou com `gravitationalLensing = false` na configuração de cliente, volta o visual da etapa 1.
- Limitações de lente em tela: só desvia o que já está renderizado na tela, então perto das bordas a imagem desviada estica.

Próximas etapas: shader de lente gravitacional (a conta da demonstração rodando no jogo), a máquina do tempo de Morris–Thorne–Yurtsever (Δt = ∫(1 − 1/γ) dt), a esfera dos aros como área de efeito com as animações de fora e de dentro, e depois levar a área, a Âncora e os controles.

### Feixe (implementado)

Constantes em `Beam.java`. Números provisórios, a balancear.

- **Redstone no injetor** injeta e acelera o feixe. Sem sinal, o feixe é descartado com segurança (perde 5% por tick além da radiação).
- **Ganho por tick** = campo útil × 0,0011. **Perda por tick** (radiação síncrotron) = 4,135·10⁻⁶ × energia² / diâmetro.
- O feixe se estabiliza onde ganho = perda: **energia máxima = √(266 × campo útil × diâmetro)**.
- **Campo útil** = campo total limitado a 64 por peça (uma cavidade RF a 256 RPM para cada 4 peças). Mais cavidades que isso não ajudam.
- Como o campo útil cresce com o número de segmentos, a energia máxima cresce mais ou menos linearmente com o tamanho do anel.

Faixas:

1. **Sem efeito** (< 1500).
2. **Nível 1, rebobinar** (1500 a 4500): volta a área dentro do anel ao estado de alguns minutos atrás. Ver "Rebobinar" abaixo.
3. **Zona instável** (4500 a 7000): enquanto injetado, o feixe precisa ganhar pelo menos 0,5 por tick. Se ficar 5 segundos abaixo disso (anel fraco demais ou cavidades sobrecarregadas), o feixe **escapa** do anel: explosão sonora e faíscas, sem dano a blocos. As fraturas temporais vão nascer daí. Cortar a redstone a tempo salva o feixe.
4. **Nível 2, Dia Zero** (≥ 7000): viagem para o mundo intocado. *Ainda não implementado.*

Perder o anel (quebrar um segmento, tirar o injetor) com o feixe acima de 4500 também faz o feixe escapar. Abaixo disso, ele só se apaga.

Tamanhos aproximados de anéis quadrados (4 × diâmetro − 4 peças), com cavidades RF a 256 RPM cobrindo tudo (rebalanceado para o Dia Zero sair com ~30 de diâmetro):

| Diâmetro | Energia máxima | Resultado |
|---|---|---|
| 17 (64 peças, 12 cavidades a 64 RPM) | ~1860 | Nível 1 |
| 17 no máximo | ~4300 | Nível 1 alto |
| 24 | ~6100 | Trava na zona instável e escapa |
| 28 | ~7200 | Ainda trava (não acelera o bastante no topo da zona) |
| 30 | ~7700 | Atravessa até o Dia Zero (29 cavidades, ~59k SU) |
| 40 | ~10300 | Dia Zero com folga (39 cavidades, ~80k SU) |

Os óculos dizem o que falta para o próximo nível: quanto campo útil é preciso (e quanto o anel tem), ou que o anel é pequeno demais mesmo no máximo.

Os óculos no injetor mostram energia atual e máxima, a faixa, a estabilidade na zona instável e avisam quando o anel não consegue atravessá-la. No cliente, o feixe aparece como partículas correndo sobre o anel: brancas, faíscas na zona instável e roxas no Dia Zero.

### Rebobinar (implementado)

Código em `content/rewind`.

- **Área**: todas as colunas dentro do anel (sem as colunas do próprio anel), de meio diâmetro abaixo a meio diâmetro acima dele (entre 4 e 16 blocos para cada lado). Limitada a 64³ blocos; anéis maiores mostram "área grande demais para gravar".
- **Gravação**: enquanto o anel está fechado e tem campo, o injetor tira um snapshot da área a cada 30 segundos e guarda os últimos 10 (5 minutos). Cada snapshot guarda o estado de cada bloco (2 bytes por bloco) e os dados dos block entities (baús, fornalhas etc.).
- **Descarregador Temporal**: bloco novo, encostado no injetor. Um pulso de redstone gasta o feixe inteiro e volta a área para o snapshot mais antigo dentro do alcance. Ele não conduz redstone, então a alavanca dele não liga a injeção.
- **Alcance**: 30 segundos no início do Nível 1, crescendo até 5 minutos no começo da zona instável (e 5 minutos daí para cima).
- **Imunes**: a própria máquina (tag `timebreaker:rewind_immune`, que modpacks podem estender), as máquinas giratórias do Create (não dá para reconstruir as redes cinéticas a partir de dados antigos) e blocos inquebráveis.
- **O futuro apagado**: depois de rebobinar, os snapshots do momento restaurado em diante são descartados.
- **Falhas**: sem energia suficiente, sem histórico, histórico antigo demais para o alcance ou área não carregada. O descarregador faz um clique de falha e os óculos mostram o motivo.

Limitações conhecidas (v1):

- O histórico fica só na memória. Some ao descarregar o chunk ou reiniciar o servidor, e recomeça quando o anel muda.
- Entidades (mobs, itens no chão, jogadores) não voltam no tempo. Um bloco restaurado em cima de um jogador pode prendê-lo.
- Baús que não existiam no snapshot derrubam o conteúdo quando somem.
- **Duplicação**: rebobinar restaura blocos e baús, mas não o inventário do jogador. Dá para minerar, rebobinar e minerar de novo. O custo é a energia do feixe (um anel de Nível 1 com cavidades RF girando). Decidir se isso é aceitável ou se precisa de regra extra, por exemplo uma recarga ou restaurar só blocos destruídos.

## Dia Zero (implementado)

Código em `content/travel`; dimensão em `data/timebreaker/dimension/day_zero.json`.

- **Dimensão** `timebreaker:day_zero`: mesmo gerador, biomas e seed do Overworld, então o terreno, as vilas e os minérios são os originais. O tempo fica parado no amanhecer do primeiro dia (`fixed_time: 0`), o que também deixa a superfície sem monstros.
- **Núcleo Temporal**: bloco colocado dentro de um anel (até 16 blocos acima ou abaixo dele). Usado com a mão vazia, com carga total e o feixe no Dia Zero, leva o jogador para o mesmo X/Z no Dia Zero, em cima do terreno.
- **Cordão**: a viagem dura de 30 segundos (feixe em 7000) a 5 minutos (feixe em 9000 ou mais). A barra de ação mostra a contagem. O jogador volta para cima da câmara quando:
  - o tempo acaba;
  - o feixe cai abaixo do Dia Zero (corte da redstone, cavidades sobrecarregadas);
  - ele segura Shift por 3 segundos.
- **Preso no passado**: se a máquina falhar (o feixe escapa do anel ou o injetor é removido), o cordão arrebenta e o jogador fica no Dia Zero. Uma câmara construída no Dia Zero, com um anel próprio no Dia Zero, leva de volta ao Overworld, sem cordão. Morrer também traz de volta, pelo respawn normal.
- Com o chunk do injetor descarregado (ninguém perto da máquina), nada pode acontecer com ela, então só o relógio conta.
- O cordão fica salvo nos dados do jogador e sobrevive a sair e voltar do jogo.

Limitações conhecidas (v1):

- Só o jogador que usou a câmara viaja; mobs e itens ficam.
- A chegada é no topo do terreno, que pode ser água ou árvore.
- O servidor de GameTest não carrega dimensões de datapack, então a viagem em si não tem teste automático. As regras do cordão são testadas direto (`TemporalTravel.decide`).

### Paradoxos

- **Envelhecimento**: o que é deixado no passado aparece no presente envelhecido (muda vira árvore, cobre oxida, baú enterrado muda de conteúdo).
- **Causalidade**: minerar no passado um bloco que ainda existe no presente faz ele sumir do presente também. Só dá lucro voltar a áreas já mineradas.

## Fraturas temporais

O risco do mod (equivalente à poluição ou ao reator derretendo). Sobrecarga durante uma viagem abre uma fratura: mobs congelados, água parada, blocos piscando entre estados, máquinas repetindo os últimos segundos. Contida com estabilizadores.

## Motor temporal de navio (Create Aeronautics)

Endgame. A máquina vai junto com o jogador, então não existe contador nem risco de ficar preso.

- O motor cria uma **bolha** em volta de si. Dentro dela nada muda.
- Blocos fora da bolha **regridem**: o mod lê as receitas ao contrário (vidro → areia, tábuas → toras, ferro → ferro bruto). Funciona sozinho com blocos de qualquer mod.
- Nem tudo é perda: cobre oxidado volta a ser cobre novo.
- Salto fundo: blocos fora da bolha colocados depois da data de destino somem.
- Custo da bolha cresce com o volume (raio³), então não dá para só usar o máximo.
- **Motor de dobra** (tier posterior): a mesma bolha, mas comprimindo espaço em vez de tempo.

## Progressão

1. Instrumentos e material denso.
2. Máquinas de tempo locais: campo de congelamento (defesa), acelerador temporal, rebobinador.
3. Anel acelerador e viagem ao Dia Zero.
4. Motor temporal de navio.

## Stack técnica

- Minecraft 1.21.1, NeoForge 21.1.x, Create 6.0.11 (com Registrate, Ponder e Flywheel).
- Create Aeronautics e Sable rodam em NeoForge 1.21.1. Não há documentação oficial de API do Sable para addons; se faltar, inspecionar o jar.
- Gradle 9.8.2 (roda no Java 26 do ambiente de desenvolvimento). O mod compila com Java 21, baixado automaticamente pelo toolchain do Gradle.

## Roteiro

- [x] Projeto base com Create como dependência
- [x] Dínamo cronal: bloco que consome rotação e gera campo (substituído pela cavidade RF na Fase A)
- [x] Eletroímã e detecção do anel pelo injetor (com GameTests)
- [x] Feixe: energia, aceleração e zona instável (com GameTests)
- [x] Nível 1: rebobinar a área (com GameTests)
- [x] Dimensão Dia Zero
- [x] Câmara, viagem e cordão (regras com GameTests)
- [x] Fase A: túnel acelerador com tubo, dipolos, quadrupolos, cavidades RF, feixe renderizado e Ponder (com GameTests)
- [x] Fase A.2: tubos como canos de fluido, anéis redondos, dipolo como encapsulamento (com GameTests)
- [x] Fase B: núcleo temporal com carga, partículas e dois aros (com GameTests)
- [x] Etapa 1: física do buraco negro (massa, Hawking, contenção, rompimento) e visual sem shader (com GameTests)
- [x] Etapa 2: shader de lente gravitacional (matemática com GameTests)
- [ ] Etapa 3: máquina do tempo de Morris–Thorne–Yurtsever, área dos aros, animações
- [ ] Etapa 4: levar a área, Âncora e controles
- [ ] Fase C: ecos e rebobinar animado
- [ ] Paradoxos: envelhecimento e causalidade
- [ ] Fraturas
- [ ] Motor de navio (depende do Sable)

## Em aberto

- Texturas e modelos próprios (hoje as peças do anel usam texturas do Create: cano de vidro, carcaças de cobre, andesito e latão).
- Balanceamento de todos os números.
- Ponder scenes para cada máquina.
