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

- **Raio de Schwarzschild** rₛ = 2GM/c², aqui 0,5 bloco por unidade de massa (era 0,2 antes do vaso).
- **Sombra** de 2,598 rₛ (luz que passa mais perto cai), **esfera de fótons** em 1,5 rₛ, **borda interna do disco** (órbita estável mais interna, ISCO) em 3 rₛ.
- **Radiação Hawking**: perde massa a K/M² por tick, então sozinho um buraco de massa M dura M³/3K. Com K = 1/60000: uma semente de 0,125 some em ~2 s, um buraco de 1 de massa dura ~17 min, um de 3 dura horas.
- **Alimentação pelo feixe**: um feixe no Dia Zero alimenta 1 de massa em 30 s; mais fraco, proporcionalmente menos; abaixo do nível 1, nada.
- **Massa crítica** √(K/alimentação): só acima dela a alimentação vence a evaporação. O equilíbrio é instável, como na física real: o buraco precisa ser semeado acima da crítica (1,25×) para crescer, e se o feixe enfraquecer abaixo do que a massa precisa, ele encolhe cada vez mais rápido até evaporar num **clarão de Hawking**. No Dia Zero a crítica é 0,1; no começo do nível 1, ~0,22.
- **Acender**: só com contenção funcionando e o feixe no nível 1 ou acima.
- **Acreção de Bondi**: no ar livre o buraco engole o ar à taxa Ṁ ∝ ρM², contra a perda de Hawking ∝ 1/M². As duas se igualam em **0,5 de massa**: abaixo disso o buraco ainda evapora, acima o ar vence e ele cresce sozinho, sem o feixe, até passar da contenção e se soltar. No vácuo (ρ = 0) não há acreção.
- **Limite de Eddington**: a acreção não passa de Ṁ ∝ M, porque a luz do gás esquentando na queda empurra o resto do gás para fora. A partir de 0,625 de massa é esse limite que vale, então o crescimento é exponencial e lento: a massa multiplica por e a cada **5 minutos** (o tempo de Salpeter).

**Contenção** (código em `content/core/Containment.java`): só um buraco negro carregado (Reissner–Nordström) pode ser empurrado por um campo, e só fica parado onde as forças se equilibram.
- **Emissor de Contenção**: bloco cinético com eixo atrás (como o Motor do Create), frente virada para o núcleo, a até 16 blocos, sem nada no meio. Dispara um **feixe de elétrons** no buraco, que repõe a carga que ele perde por produção de pares e empurra essa carga. 4 SU por RPM.
- Os emissores funcionam em **pares opostos**; cada eixo segura o que o emissor mais lento do par aguenta. Um par a 128 RPM segura 1 de massa; três pares a 256, 6. Emissor sobrecarregado não segura nada.
- **Espaço**: a órbita estável mais interna do buraco (3 rₛ) não pode alcançar o emissor mais próximo nem a parede do vaso; mais perto, as forças de maré arrancariam o bloco. A capacidade é o menor entre o que os emissores seguram e o que cabe no espaço.
- O injetor só alimenta até a capacidade, então o buraco para de crescer nela. O ar engolido não tem como ser recusado.
- **Ponto de ruptura**: acima da capacidade o buraco fica **sob tensão**, mas os feixes ainda o seguram até 110% dela. Passou disso por 2 s, ele **se solta** (ver Rompimento). Um buraco cheio com o vaso vazando leva ~30 s para chegar lá: tempo para tapar o vazamento.

**Viagem ao Dia Zero**: precisa de um buraco **estelar** (pelo menos 1 de massa, logo pelo menos um par de emissores a 128 RPM e um vaso, já que acima de 0,5 o ar o faria crescer sozinho) e o feixe no Dia Zero. A viagem tira 1 de massa.

**Visual sem shader** (`BlackHoleRenderer`): esfera preta com o tamanho da sombra (2,598 rₛ, que é como um buraco de Schwarzschild aparece de qualquer distância), anel de fótons sempre virado para a câmera, disco de acreção de 3 rₛ a 5 rₛ com temperatura ∝ r^(−3/4) e órbitas ∝ r^(−3/2) (o interior gira mais rápido). O disco para antes da parede do vaso. O núcleo é uma gaiola aberta para o buraco aparecer lá dentro.

Os óculos no núcleo mostram o vaso (selado, vazando e onde, ou ausente), a contenção (capacidade, cada par e se o espaço limita), o tier, a massa e a capacidade, rₛ e sombra, o raio do campo temporal, aviso de que o buraco está engolindo o ar, aviso de contenção fraca, quanto tempo ele dura sem alimentação e se já dá para viajar.

### Rompimento que cresce devagar (implementado)

Quando os feixes cedem, o buraco **se solta**, mas não cai: ele é carregado, e o campo magnético do anel o prende no lugar, como uma partícula numa armadilha de Penning. Solto:
- **cresce sozinho** com o ar que houver (Bondi, limitado por Eddington: ×e a cada 5 min), sem o feixe para alimentá-lo nem regulá-lo;
- **engole o que está em volta aos poucos**: a cada tick, 6 blocos ao acaso dentro da sombra + 0,5 bloco somem, então a destruição se espalha como uma mancha, como a escuridão do Dimensional Doors. Cada bloco soma 0,0001 de massa. Inquebráveis e a própria gaiola do núcleo ficam;
- **puxa** tudo em volta (ver Gravidade); com o vaso quebrado, ninguém está protegido;
- treme no centro da armadilha, os feixes de carga não o alcançam mais e os aros ficam laranja.

Como acaba:
- **Recaptura**: assim que a contenção volta a segurar a massa dele (mais RPM nos emissores, vaso refeito e maior), ele volta ao normal. Como ele cresce, quanto antes melhor; com mais de 6 de massa nenhuma contenção segura.
- **Derrubar**: o campo do anel segura até 1 de massa por 1000 de energia do feixe. Se o feixe parar (corte da redstone, injetor removido) ou o buraco passar desse limite, ele **cai**: atravessa a matéria engolindo um poço até algo inquebrável (rocha-mãe) ou o fundo do mundo, puxando e engolindo o que estiver perto, e some num clarão de Hawking lá embaixo. Parar o feixe cedo é a válvula de emergência: o poço sai mais estreito.
- Quebrar o núcleo com um buraco dentro também o derruba.
- Viagens ficam bloqueadas enquanto ele estiver solto.

### Etapa 3: máquina do tempo de Morris–Thorne–Yurtsever (implementada)

Código em `content/core/Wormhole.java` e `content/travel/TimeMachine.java`.

**A física.** Um buraco negro preso no núcleo segura aberto um buraco de minhoca. Uma boca fica parada no núcleo e a outra é levada pelo feixe em volta do anel. Pelo paradoxo dos gêmeos, a boca que anda envelhece menos, e as duas se separam no tempo por **Δt = ∫(1 − 1/γ) dt** (Morris, Thorne e Yurtsever, 1988; o Thorne é o consultor científico do *Interestelar*).
- **γ do feixe**: a energia do feixe é lida como a energia cinética de cada próton em MeV, então γ = 1 + E/938,272. No Nível 1 (1500) γ ≈ 2,6, e a boca ganha 0,62 s de distância por segundo; no Dia Zero (7000) γ ≈ 8,5, e ganha 0,88 s por segundo.
- **Proteção cronológica** (Hawking e Thorne): a distância só cresce enquanto a máquina roda, então nada volta a antes de o buraco de minhoca abrir. Se o buraco negro some (evapora, se solta ou cai), o buraco de minhoca colapsa, e a distância e a gravação vão junto.
- O **Dia Zero** continua sendo outro ramo (um universo irmão com a mesma seed), alcançado pelo buraco negro e não por essa máquina.

**A área.** O núcleo grava no diário temporal (fase C) a **esfera do campo temporal**, a que os três aros marcam, com o raio do campo na capacidade da contenção, sem limite de tamanho. Guarda até 5 min, como o anel. Mudar a capacidade muda a área e recomeça a gravação.

**O salto.** Com um buraco negro preso num núcleo dentro do anel, o Descarregador Temporal passa a mandar a esfera para trás, em vez de rebobinar o interior do anel. O salto alcança a gravação mais antiga dentro da distância entre as bocas e gasta essa distância. Sem buraco no núcleo, o rebobinar do Nível 1 continua como antes.
1. **Partida (10 s).** O poço do campo se aprofunda.
   - **De fora**, um horizonte cresce sobre a esfera, com a lente gravitacional em volta, até ela sumir por completo.
   - **De dentro**, os relógios desaceleram em relação ao lado de fora. O céu corre cada vez mais rápido, até ~400 vezes no fim (o planeta de Miller), e a luz que chega de fora fica azulada.
2. **Timelapse ao contrário.** Um clarão, e o campo toca o diário de trás para frente, cerca de 10 vezes mais rápido, com partículas de portal invertido: blocos se desmontam, mobs e jogadores andam de ré.
   - **De fora**, o horizonte encolhe revelando a área já no passado.
   - **De dentro**, o céu volta até a hora certa.
3. Só o céu deste cliente é mexido: o tempo do servidor segue normal e retoma no fim.

O que o rebobinar não toca continua igual: máquinas, a tag `rewind_immune`, o vidro e os emissores, e as peças giratórias do Create.

**Óculos.**
- No **núcleo**: a distância entre as bocas e o γ, até onde uma descarga chega e quanto está gravado, a fase do salto e o último salto.
- No **injetor**: avisam que o buraco de minhoca de um núcleo está aberto.

### Singularidade descontrolada (esboço)

**Quando um buraco não para mais de crescer.** Ele cresce sozinho sempre que a acreção vence a radiação Hawking, ou seja, acima da massa de Bondi do meio em volta: M_B = (K / (B·ρ))^(1/4).
- No **ar**: 0,5 de massa (o número que o jogo já usa).
- Na **rocha**, ~2000 vezes mais densa: 0,5 / 2000^(1/4) ≈ **0,075**. Na prática, qualquer buraco que pare dentro da terra.
- Acima disso, com matéria em volta, ele nunca mais para: o limite de Eddington só deixa o crescimento lento (×e a cada 5 min), não o detém.

Hoje o buraco que cai some num clarão ao bater na rocha-mãe. Isso é um **atalho de jogo, não física**: um buraco acima da massa de Bondi pararia ali e continuaria comendo.

**Como seria em jogo:** ao parar na rocha-mãe (ou em qualquer lugar), um buraco abaixo de 0,5 evapora devagar, como faria de verdade (dura no máximo ~2 min). Acima disso, vira uma **singularidade descontrolada** e come uma esfera cada vez maior:

| Tempo depois de parar | Massa (partindo de 2) | Raio comido |
|---|---|---|
| 5 min | 5,4 | ~8 blocos |
| 15 min | 40 | ~53 blocos |
| 30 min | 800 | ~1000 blocos |

- O escalonamento é exponencial: se ninguém fizer nada, ela come o mundo. Fica atrás de uma opção de servidor (ligada / desligada / raio máximo).
- **Sugar os blocos ao redor**, como o míssil de antimatéria / buraco negro do ICBM (o mod antigo). Em vez de sumir no lugar, os blocos dentro do alcance de maré se soltam como blocos caindo (entidades), giram em espiral e são puxados para o buraco. Aí se vê o mundo sendo arrancado e sugado. Física: as forças de maré (∝ M/r³) vencem a coesão do bloco antes de a gravidade o engolir; o alcance de "arrancar" é maior que o de engolir. Limitar quantos blocos voam ao mesmo tempo, para não pesar.
- Para comparação, na física real o mesmo buraco dentro da Terra levaria mais que a idade do universo para comê-la (Giddings & Mangano, 2008), porque o tempo de Salpeter real é de ~45 milhões de anos; o jogo comprime isso em 5 minutos.

**Como conter depois** (ideias, todas com base física):
1. **Matar de fome**: um vaso de vácuo em volta corta a acreção. Ela para de crescer, mas só evapora em M³/3K (60 h para uma de 6), então isso só ganha tempo.
2. **Lançar para o espaço**: ela é carregada, então um campo elétrico a empurra. Uma coluna de emissores em volta dela funciona como **canhão de massa**, acelerando-a para cima até passar do limite de construção e sair do mundo. É um desafio de engenharia bem Create: precisa de força em todos os estágios ao mesmo tempo.
3. **Drenar pelo processo de Penrose**: um buraco girando (Kerr) perde até 29% da massa quando se extrai a energia de rotação dele, jogando matéria na ergosfera de modo que parte escape com mais energia do que entrou. Um **Extrator de Penrose** encolheria o buraco gerando muita força rotacional. Seria a fonte de energia de fim de jogo do mod.
4. **Bomba de buraco negro** (Press & Teukolsky, 1972): um espelho em volta de um buraco girando amplifica ondas a cada reflexão. É a mesma família do Penrose, mas perigosa se o espelho aguentar demais.
5. **Despejar no tempo**: com a viagem de área (etapa 3), levar a esfera que contém o buraco para o Dia Zero. Isso só muda o problema de lugar, a não ser que o destino seja um passado sem matéria em volta.

### Vaso, aros e tiers (implementado)

**Vaso de vácuo** (código em `content/core/Vessel.java`): uma casca fechada de **Vidro de Contenção** em volta do núcleo, com os emissores embutidos na parede (tag `timebreaker:vessel_walls`).
- O vidro é **safira sintética**, o material das janelas de vácuo de verdade: transparente e com a resistência a explosões da obsidiana. Precisa de picareta de ferro.
- **Detecção**: a partir do núcleo, inunda tudo que não é parede. Se a inundação passa de 16 blocos do núcleo em qualquer direção, a casca tem um buraco, e os óculos apontam onde: o bloco do caminho de fuga com parede dos dois lados (uma vidraça faltando) ou, se não houver, o primeiro ao lado de uma parede.
- **Selado**: o buraco engole o pouco ar de dentro e fica no vácuo, sem acreção de Bondi. O raio interno (distância até a parede mais próxima) limita o tamanho do buraco pela regra do espaço.
- **Proteção**: o que puxa quem está fora é o ar correndo para dentro do buraco e a gravidade de perto. Atrás do vidro não há ar correndo, e a parede segura, então **ninguém fora do vaso é puxado**. Quem estiver dentro continua sendo.
- Varredura a cada 2 s; o vidro é imune ao rebobinar.
- **Painel**: com o vaso fechado, o núcleo fica fora de alcance (e perto demais do buraco). Usar qualquer vidro do vaso com a mão vazia aciona o núcleo lá dentro. A volta do Dia Zero é no ponto de onde o jogador partiu, e não mais em cima da câmara, que agora fica dentro do vaso.

**Tiers** (`BlackHole.Tier`), com os nomes das classes reais:

| Tier | Massa | rₛ (blocos) | Sombra (diâmetro) | Campo temporal (raio) |
|---|---|---|---|---|
| I Micro | < 0,25 | < 0,125 | < 0,65 | < 1,3 |
| II Primordial | 0,25 a 1 | 0,125 a 0,5 | 0,65 a 2,6 | 1,3 a 5,1 |
| III Estelar | 1 a 2,5 | 0,5 a 1,25 | 2,6 a 6,5 | 5,1 a 12,8 |
| IV Intermediário | 2,5 a 4,5 | 1,25 a 2,25 | 6,5 a 11,7 | 12,8 a 23 |
| V Supermassivo | 4,5 a 6 | 2,25 a 3 | 11,7 a 15,6 | 23 a 31 |

- O teto de 6 vem dos três pares de emissores a 256 RPM. Um buraco de 6 precisa de 9 blocos de espaço (3 rₛ), ou seja, um vaso de pelo menos 19 de largura.
- O disco esfria com a massa, T ∝ M^(−1/4): o micro queima branco-azulado e o supermassivo brilha laranja.
- Viajar ao Dia Zero pede o tier III.

**Três aros = campo temporal**: marcam a esfera onde os relógios andam 5% mais devagar que longe do buraco. Da dilatação gravitacional 1 − √(1 − rₛ/r) = ε sai r = rₛ / (2ε − ε²) ≈ 10,26 rₛ, quatro vezes a sombra. Cada aro gira em torno de um eixo próprio, como uma esfera armilar, e juntos varrem a esfera que a viagem vai levar junto (etapa 3). O raio abre suavemente quando o buraco cresce. Os feixes de carga dos emissores aparecem como raios azuis até o buraco.

**Gravidade** (`Gravity.java`): aceleração de Newton a = GM/r², que com rₛ = 2GM/c² vira a = (c²/2)·rₛ/r²; em jogo, 1·rₛ/r² blocos/tick², com teto de 0,2 e alcance até onde cai para 0,004 (≈16·√rₛ blocos). Dentro de 2 rₛ, a órbita marginalmente ligada, quem cai do repouso não tem mais como escapar: criaturas são despedaçadas pelas marés na hora, itens e projéteis somem, e jogadores entram na **espaguetificação**. Vale para o núcleo (respeitando o vaso), para o buraco solto e para o que cai. Jogadores se movem no próprio cliente, então a atração sobre o jogador é aplicada lá; o servidor puxa o resto e decide quem foi capturado. Jogadores no criativo e espectadores não são puxados.

**Espaguetificação**: efeito de 5 s que prende o jogador (velocidade, pulo e gravidade zerados, sem cura por leite) e mostra a queda; no fim, dano `timebreaker:spaghettification`, que ignora armadura, efeitos e totem. Mensagem de morte própria.

**A queda vista de dentro** (`PlungeView` + o mesmo shader de lente com o uniform `Plunge`), seguindo as simulações de observadores caindo num buraco negro:
- a sombra cresce a partir do centro da tela até tomar tudo, com o céu espremido num anel brilhante em volta (a própria lente);
- a luz que cai junto chega com **desvio para o azul**;
- as **marés** esticam a imagem ao longo da queda e a apertam na transversal;
- **aberração**: o campo de visão abre e o mundo à frente se junta no centro; a câmera gira devagar;
- no fim, tudo apaga.
Sem o shader (shaderpack ou configuração), a tela azula e escurece.

### Etapa 2: lente gravitacional (implementada, refeita como traçador de geodésicas)

Shader de pós-processamento (`assets/timebreaker/shaders/program/lensing.fsh`) aplicado depois do mundo e antes da mão. Na primeira versão ele só deslocava a imagem; agora faz o que as simulações fazem (Luminet 1979, o DNGR do *Interestelar*): segue o fóton de cada pixel de volta pela geodésica.

- **Raio do pixel**: reconstruído no mundo a partir do buffer de profundidade e da inversa da projeção. Nada depende de onde o buraco está na tela.
- **Traçado** (pixels a menos de ~14 rₛ do buraco): a órbita do fóton fica no plano do raio e do buraco, onde a equação de Binet, U'' = −U + 1,5U² com U = rₛ/r, é integrada por RK4 sobre o ângulo da órbita. A cada passo:
  - passou do horizonte: preto (a **sombra** sai sozinha, com 2,598 rₛ);
  - cruzou o plano do disco entre 3 rₛ e a borda: soma a luz do disco e segue (o disco é semitransparente);
  - percorreu a distância da cena (pelo buffer de profundidade): achou o mundo, que aparece com o desvio que a luz dele acumulou;
  - saiu para longe: a luz vem da direção de saída, tirada da imagem, ou da cor do céu e da neblina quando essa direção está fora da tela;
  - fóton que fica girando na esfera de fótons nunca sai: preto.
- **Disco de acreção procedural**, desenhado pelo próprio traçador:
  - temperatura de Shakura–Sunyaev, T ∝ r^(−3/4)(1 − √(r_in/r))^(1/4), com pico em 49/36 r_in;
  - órbita kepleriana a √(rₛ/2(r − rₛ)) da velocidade da luz; **Doppler relativístico**, com o lado que vem na sua direção azulado e mais brilhante (∝ g³) e o que se afasta avermelhado;
  - **desvio gravitacional para o vermelho**, √(1 − rₛ/r);
  - faixas de turbulência cisalhadas pelas órbitas, mais rápidas por dentro;
  - discos de buracos maiores são mais frios (T ∝ M^(−1/4));
  - borda externa entre 4 e 8 rₛ, conforme o espaço no vaso.
  O anel de fótons e a imagem do disco arqueando por cima e por baixo da sombra aparecem sozinhos.
- **Fora da região traçada** o desvio é aplicado direto, com a **lente estendida**: o desvio de campo fraco integrado ao longo do caminho real, cada trecho pesado pela distância até a fonte:
  w = [√(b² + s²) − (b² − a·s)/√(b² + a²)] / 2(a + s),
  com a = distância até o ponto de maior aproximação e s = o que falta dali até a fonte. Com olho e fonte longe, vira a lente fina D_ls/D_s. Para o que está na frente do buraco, cai a zero. E continua suave com o olho ao lado do buraco: era aí que as duas versões anteriores mostravam a **costura**, porque cortavam o efeito onde o ponto de maior aproximação passava pelo olho.
- A deflexão total em campo fraco usa a série de quarta ordem (Keeton & Petters 2005): 2/x + 15π/(16x²) + 16/(3x³) + 3465π/(1024x⁴).
- `LensingMath` espelha a conta em Java, e os GameTests a conferem:
  - concorda com a série de campo fraco longe do buraco e cresce até o anel de fótons;
  - as duas formas batem na troca;
  - o peso do caminho vira a lente fina longe do buraco, some na frente dele e não salta quando o ponto de maior aproximação passa pelo olho.
- Só o buraco de maior tamanho aparente recebe o traçado; os outros ficam com o visual geométrico (esfera, disco e anel).
- Com um shaderpack do Iris/Oculus ativo, ou com `gravitationalLensing = false` na configuração de cliente, volta o visual geométrico.
- Limitação: a luz só pode vir do que já está na tela; fora dela entra a cor do céu.
- A queda no buraco continua com a versão estilizada em tela, com o buraco à frente.
- **Aros**: feixes de energia dobrados em anel, desenhados como o feixe do sinalizador: núcleo com a textura do feixe correndo ao longo do anel, dentro de uma luva translúcida, ambos na cor do feixe e com luz própria (`FieldHoops`).

### Expansão do campo: Regulador de Campo (implementado)

O raio dos aros é onde os relógios andam ε mais devagar: R = rₛ / (2ε − ε²) ≈ rₛ/2ε. Hoje ε é fixo em 5%, e o campo fica em ~10 rₛ (no máximo ~31 blocos). Para crescer o campo sem crescer o buraco, a alavanca física é **medir dilatações menores**: com um relógio melhor, a máquina "segura" o espaço-tempo até mais longe. Relógios ópticos reais detectam dilatação gravitacional de 10⁻¹⁸, a de levantar o relógio 1 cm do chão.

**Regulador de Campo** (`FieldRegulatorBlock`, `FieldClock`): um bloco embutido na parede do vaso, como os emissores (conta como parede, tag `vessel_walls`), com um relógio de referência. O campo vai até onde a dilatação iguala a precisão do relógio.
- Encaixa-se o relógio usando-o no regulador; agachado com a mão vazia, ele sai. Quebrar o regulador devolve o relógio.
- O relógio só funciona com o **eixo atrás girando** e a rede sem sobrecarga (2 SU por RPM). Parado, vale o relógio do próprio núcleo.
- Cada relógio pede um **tier mínimo** de buraco, porque abaixo dele o sinal do campo àquela distância some no ruído do relógio. O núcleo usa o relógio mais fino que trava. Os óculos avisam quando há um relógio melhor encaixado que ainda não trava.
- Raio limitado pela opção de servidor `maxFieldRadius`, com padrão de **256 blocos** (vai de 16 a 4096).
- Relógios são itens: Cronômetro de Latão, Oscilador de Quartzo Rosa, Relógio de Césio, Relógio Óptico de Rede. Ainda sem receitas, como o resto do mod.

| Relógio | ε | Raio | Raio máximo (6 de massa) | Pede |
|---|---|---|---|---|
| Interno (sem regulador) | 5% | 10 rₛ | 31 | — |
| Cronômetro de latão | 1% | 50 rₛ | 150 | Tier II |
| Oscilador de quartzo rosa | 0,25% | 200 rₛ | 600 | Tier III |
| Relógio atômico de césio | 0,05% | 1000 rₛ | 3000 | Tier IV |
| Relógio óptico de rede | 0,01% | 5000 rₛ | 15000 | Tier V |

O limite antigo de 39 blocos caiu com o diário temporal (fase C): a gravação custa o quanto muda, não o tamanho do campo, então os saltos alcançam o campo inteiro.

### Vidro conectado e leitura de fora (implementados)

- O **Vidro de Contenção** usa as texturas conectadas do Create (tipo `OMNIDIRECTIONAL`): vidros vizinhos viram uma janela só, com moldura apenas na borda de fora. A folha de 8×8 peças é gerada por script, no layout que o Create espera (lido da folha do vidro emoldurado dele), mas com o nosso desenho.
- **Óculos em qualquer vidro** de um vaso selado mostram o painel do núcleo lá dentro (`IProxyHoveringInformation` do Create). Isso dá para ler o buraco de fora, mesmo nos tiers grandes.

### Display Link (implementado)

O Display Link do Create lê a máquina (`content/display`, registradas em `TBDisplaySources`):

- **No injetor**:
  - **Anel Acelerador**: um resumo em linhas, com o estado do anel (fechado e quantos segmentos, ou onde quebra), o feixe e o pico que ele alcança, o nível e quanto da área está gravado.
  - **Energia do Feixe**: uma linha, para tubos Nixie e painéis. Barra de progresso, porcentagem do pico do anel, a energia ou o pico.
- **No núcleo, ou em qualquer vidro do vaso selado em volta dele**, como os óculos:
  - **Núcleo Temporal**: tier e massa do buraco (ou que não há, ou que está solto), quanto a contenção segura, o raio do campo e o buraco de minhoca, ou o salto em andamento.
  - **Buraco Negro**: uma linha. Barra ou porcentagem da contenção, a massa, o raio de Schwarzschild ou o raio do campo.

### Desligamento pelo acelerador (implementado)

Um buraco negro não "desliga": dá para segurá-lo, encolhê-lo ou levá-lo embora. O desligamento é feito pelo próprio anel, reduzindo o acelerador. Mexe com RPM, SU e mais peças de multibloco:

1. **Baixar as cavidades RF**: menos RPM, menos campo, e o feixe para de subir.
2. **Cavidades de Recuperação** (`RecoveryCavityBlock`) vão num tubo reto, como as RF, e tiram energia de volta do feixe, como um linac de recuperação de energia (ERL) de verdade. A velocidade no painel de valor (−256 a 256 RPM) diz quanto puxam: demanda = |RPM| × 0,0011 por tick. O que recebem volta para a rede do Create como **SU**, 4 SU por RPM, na proporção do que conseguem receber.
3. **Drenagem pelo buraco de minhoca**: quando as recuperadoras pedem mais do que as RF dão (já somada a radiação), o anel cobre a diferença com a massa do buraco. Ela atravessa para a boca que viaja no feixe (Frolov e Novikov). Uma massa vale 675 de energia de feixe. Enquanto drena, o núcleo não é alimentado.
4. **Portas de Luz** (`LightPortBlock`) vão no lado de um dipolo, fora do anel e viradas para fora. Os ímãs de curva são onde um síncrotron solta luz, e cada porta deixa o anel soltar mais: o limite é 0,02 + 0,3 × portas de energia por tick. Uma massa estelar sai em ~28 s por quatro portas; sem nenhuma, em ~28 min. A luz sai de cada porta como um feixe branco de 48 blocos, mais grosso quanto mais perto do limite.
5. **Fim**: quando a massa acaba, o buraco termina num clarão Hawking.

Balanço do feixe por tick: E += ganho + suprido − perda − recuperado, onde suprido = mín(falta, limite das portas, massa × 675) e falta = demanda + perda − ganho.

- Se as RF dão mais do que se pede, o feixe sobe, as recuperadoras recuperam e o buraco não é tocado.
- Se as recuperadoras pedem mais do que as portas deixam sair, o feixe cai até apagar. Aí o canal fecha, a drenagem para e o buraco continua preso: parar no meio é seguro.
- O ritmo fica com o jogador: velocidade das recuperadoras e número de portas.

As cavidades (RF e de recuperação) agora ficam **de pé** (eixo vertical, ligado por cima ou por baixo) ou **deitadas** (eixo horizontal, atravessado no feixe). Colocadas pelo lado ficam deitadas, e a chave inglesa alterna.

Óculos: no injetor, recuperadoras, portas e drenagem máxima em massa/min; na recuperadora, quanto do pedido ela recebe; no núcleo, a taxa de drenagem e o tempo até esvaziar.

Mais uma camada de segurança: um **volante** nos emissores, que segura o buraco por alguns segundos se a rotação cair, dando tempo de reagir. Hoje só existe a margem de 110% sobre a capacidade.

**Gravímetro** (proposta): um instrumento para pôr em qualquer lugar fora do vaso. Ele mede a aceleração gravitacional e a distância até o buraco e calcula a massa por M = a·r²/G, como os gravímetros supercondutores de verdade. Daí tira rₛ, tier e campo, e serve de fonte para o Display Link do Create e para comparadores.

Próxima etapa: as eras (ver a etapa 4).

### Visual próprio do acelerador (implementado)

As peças do anel, o injetor, o descarregador, o núcleo, os emissores e o regulador têm pixel art e modelos próprios, desenhados para parecer do Create sem reaproveitar as texturas dele. A primeira versão (aço inox, ímãs vermelho e azul, brilho neon) ficou com cara de Mekanism. A atual segue o vocabulário do Create:

- **Materiais**: as paletas do Create (andesito cinza-esverdeado, latão que escurece para o vermelho, cobre salmão, madeira escura, vidro azul-claro) e rebites no lugar de ruído.
- **Carcaças**: moldura chanfrada em volta de um painel recuado de tábuas, com vigas nas doze arestas.
- **Tubo de feixe**: como os canos do Create, os trechos se emendam lisos, com uma janela de vidro por bloco que mostra o interior escuro (elemento invertido, o mesmo truque do cano de vidro do Create). Os aros de latão ficam nas pontas das peças que o tubo atravessa.
- **Peças**:
  - dipolo: eletroímã em moldura de andesito, com o enrolamento de cobre aparecendo entre as vigas;
  - quadrupolo: moldura de latão com uma bobina de cobre em cada um dos quatro lados;
  - cavidade RF: caixa octogonal de cobre com faixas de latão;
  - cavidade de recuperação: de latão com faixas de cobre e uma costura de cristal acesa;
  - porta de luz: escotilha de latão com lente;
  - injetor e regulador: carcaça de latão;
  - emissor: carcaça de andesito com cano de cobre;
  - núcleo: gaiola de latão com cantos de cristal.
- **Brilho**: só os cristais de energia temporal (violeta, lapidados como o quartzo rosa do Create) e as lentes, por `neoforge_data` com luz 15.
- **Orientação**: peças em forma de tubo são modeladas na vertical, para a textura correr igual nos quatro lados, e os blockstates as deitam (x=90, depois y).

Ferramentas:

- `tools/models/blocks.py` gera as texturas de `textures/block/accel/`, os modelos, os blockstates e os modelos de item.
- `tools/models/preview.py` desenha os blocos em isométrico a partir dos próprios blockstates, com z-buffer, para ver sem abrir o jogo. Com a pasta de assets do Create como segundo argumento, põe máquinas dele ao lado para comparar.
- `tools/models/check.py` confere blockstates e modelos com as regras do carregador do jogo (limites dos elementos, faces, texturas resolvidas, uma variante para cada combinação de estado).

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

- **Área**: todas as colunas dentro do anel (sem as colunas do próprio anel), de meio diâmetro abaixo a meio diâmetro acima dele (entre 4 e 16 blocos para cada lado). Sem limite de tamanho.
- **Gravação**: enquanto o anel está fechado, a área fica registrada no diário temporal (fase C), que guarda os últimos 5 minutos (configurável em `historyMinutes`).
- **Descarregador Temporal**: bloco novo, encostado no injetor. Um pulso de redstone gasta o feixe inteiro e toca a área de trás para frente, até onde o alcance e o histórico deixam. Ele não conduz redstone, então a alavanca dele não liga a injeção.
- **Alcance**: 30 segundos no início do Nível 1, crescendo até 5 minutos no começo da zona instável (e 5 minutos daí para cima).
- **Imunes**: a própria máquina (tag `timebreaker:rewind_immune`, que modpacks podem estender), as máquinas giratórias do Create (não dá para reconstruir as redes cinéticas a partir de dados antigos) e blocos inquebráveis.
- **O futuro apagado**: depois de rebobinar, o que o diário anotou dentro da área entre o alvo e o momento do rebobinar é apagado.
- **Falhas**: sem energia suficiente, sem histórico (menos de 1 s gravado) ou um rebobinar já em andamento. O descarregador faz um clique de falha e os óculos mostram o motivo.

As limitações da primeira versão (histórico só na memória, entidades que não voltavam, baús que derrubavam o conteúdo e a duplicação pelo inventário) foram resolvidas pelo diário temporal: quem está dentro volta com o inventário de antes.

### Fase C: diário temporal, timelapse e os dois modos de voltar (implementada)

Inspirado no Flash: correr para trás no tempo e ver tudo voltar. Muda a base da gravação e acrescenta um segundo modo.

**Diário em vez de fotos.** A gravação deixa de tirar uma foto da área a cada 30 s e passa a anotar o que muda, num diário por dimensão (`TimeJournal`), salvo em disco com o mundo:
- **Blocos**: cada mudança (posição, estado antigo, dados do block entity antigo, tick), capturada por mixin em `LevelChunk.setBlockState`. Pega tudo: jogador, água, pistão, explosão. O custo depende de quanto muda, não do tamanho da área, então o limite de 39 blocos cai.
- **Baús e outros block entities**: quando mudam por dentro (mixin em `setChanged`), o conteúdo anterior é anotado a cada 5 s.
- **Entidades**: trilha de posição a cada 2 ticks; quem nasce e quem morre ou some (com os dados, para voltar vivo); o estado de cada uma a cada 5 s.
- **Jogadores**: trilha, inventário, vida, fome e experiência.
- As áreas gravadas ficam registradas no diário, então a gravação continua mesmo com o chunk da máquina descarregado. Uma área só volta até o momento em que começou a ser gravada sem interrupção.

**Timelapse.** Voltar toca o diário de trás para frente, acelerado (10 vezes, configurável em `rewindSpeed`, de 2 a 30 s): os blocos se desmontam na ordem inversa, os mobs andam de ré, quem morreu levanta, quem nasceu some. Os mobs ficam sem IA enquanto voltam. As posições são interpoladas entre amostras seguidas, para o movimento não andar aos saltos (a 20 vezes, a primeira versão pulava).

**Modo 1: rebobinar a área** (Nível 1 e salto da etapa 3). Tudo dentro da área volta, inclusive mobs, itens no chão e os jogadores lá dentro, com o inventário. Isso acaba com a duplicação de antes.

**Modo 2: voltar no tempo** (o do Flash). O contrário: o mundo em volta do núcleo volta, e o campo temporal fica como uma bolha no presente. Quem está dentro chega ao passado com tudo e lembrando.
- **Como**: a chave inglesa vira o Descarregador Temporal para "voltar no tempo" (cristal azul). Precisa de um buraco negro preso num núcleo dentro do anel; sem ele, a descarga falha. O salto tem as mesmas fases da etapa 3 (partida e timelapse).
- **O mundo**: um núcleo com buraco negro grava todos os chunks num raio em volta dele (`travelRadiusChunks`, padrão 8, e sempre pelo menos o campo inteiro), do fundo ao topo do mundo. É essa região, menos a bolha, que volta.
- **O inventário do viajante nunca muda.**
- **Paradoxo**: o que o próprio viajante fez dentro da janela continua feito. Os blocos que ele minerou ou colocou, os mobs que ele matou, os itens que pegou ou jogou e os baús que abriu não voltam; onde ele mexeu num bloco, o que veio antes da mudança dele também fica. O resto do mundo volta. Assim ninguém duplica nada nem perde o que carrega.
  - O diário sabe quem fez cada mudança: a de um bloco, pelo jogador que agiu naquele tick a até 8 blocos (clique, quebra, uso de item); a de uma entidade, por quem pegou, jogou ou matou; a de um baú, por quem o abriu.
- **Custo**: 1 massa estelar a cada 10 mil mudanças desfeitas, tirada do buraco no começo do timelapse. Uma viagem pode gastar no máximo 90% do buraco; se pedir mais, a descarga falha.
- Outros jogadores na região voltam junto (`rewindOtherPlayers` desliga).
- **Ecos**: cada viajante deixa um eco, uma entidade com a pele dele, translúcida como um jogador invisível visto de perto, que refaz o caminho daqueles minutos em tempo real e some no fim. Não colide, não leva dano e não é salvo.

Imunes, como antes: a própria máquina (`rewind_immune`), as peças giratórias do Create e as contraptions.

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

### Duas formas de viajar (planejado)

O cordão de até 5 minutos é provisório: não faz sentido o jogador ir e voltar só porque o tempo acabou. A viagem passa a ter duas formas:

1. **Viagem de área** (implementada, etapa 4): os três aros do buraco negro delimitam uma esfera, e tudo dentro dela vai junto para o Dia Zero.
2. **Viagem pessoal com Armadura Sintonizada**: o jogador constrói uma armadura sintonizada com a máquina do tempo. Com ela, ele pode ir ao Dia Zero e voltar. Quem vai sem ela fica preso lá, e só sai construindo uma máquina no Dia Zero ou morrendo.

### Etapa 4: viagem de área com a dobra (implementada)

Código em `content/travel` (`FoldTransfer`, `FoldEntity`, `FoldCheck`).

- **Como**: a chave inglesa leva o Descarregador Temporal ao terceiro modo, cristal dourado (a primeira aurora). Uma descarga dobra o campo inteiro do núcleo para o mesmo lugar no outro mundo: do presente para o Dia Zero, ou do Dia Zero de volta para casa.
- **Precisa de**: o feixe no Dia Zero, um buraco estelar (a dobra gasta 1 massa, como a viagem pessoal) e **os aros envolvendo a máquina inteira**: cada peça do anel, o injetor, o descarregador, o núcleo, os emissores e os cantos do vaso. Se alguma fica fora, a descarga falha e os óculos do injetor mostram onde. O campo da dobra vai até `maxFoldRadius` (padrão 64 blocos).
- **A dobra**, como o salto para o hiperespaço:
  1. **Partida** (10 s): o horizonte cresce sobre a esfera até cobri-la, como na etapa 3. O outro mundo já começa a carregar (e, num passado intocado, a gerar) em volta.
  2. **Travessia**, escondida atrás do horizonte: a esfera é lida de uma vez e assentada no outro mundo em lotes de 40 mil blocos por tick, com os dados dos block entities. As máquinas giratórias do Create chegam sem a rede antiga e se ligam à que encontram. O que já havia no lugar de chegada é tomado pela esfera. Depois, tudo o que se move vai junto, no mesmo lugar, jogadores inclusive. Por último, a esfera é esvaziada onde estava.
  3. **Colapso**: o horizonte cai sobre si mesmo até virar um ponto, a esfera descendo pela garganta do buraco de minhoca. Clarão, estrondo e onda de choque. **Fica uma cratera esférica.**
  4. **Chegada**: no outro mundo, um ponto de luz no lugar do núcleo se abre até o tamanho da esfera e some, revelando a área. Quem atravessou vê a luz por dentro e a tela clareia.
- A máquina vai junto, então a volta é ligá-la de novo lá: feixe no Dia Zero e outra massa estelar. Os dois lados do buraco de minhoca ficaram em mundos diferentes, então ele recomeça do zero na chegada. Sem cordão: quem foi com a área volta com ela.
- O servidor de GameTest não carrega o Dia Zero, então a transferência é testada dentro de um mundo só, deslocada para cima.
- **Eras** (depois): a máquina de Morris–Thorne–Yurtsever só alcança tempos depois de existir. Ela grava cópias dos chunks em volta (por exemplo, uma por dia de jogo) numa dimensão do passado, e a viagem escolhe a era. O Dia Zero continua sendo a era 0, o mundo pela seed.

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
- [x] Vaso, aros e tiers: buraco negro maior, tiers, vaso de vácuo de vidro de contenção, feixes de carga, três aros, atração e queda no buraco (com GameTests)
- [x] Rompimento que cresce devagar: limite de Eddington, ponto de ruptura, buraco solto preso pelo campo do anel, recaptura e queda (com GameTests)
- [x] Pacote de Ponder: montagem simples, Nível 1 (anel de 17 rebobinando uma árvore), Nível 2 (anel redondo de 56 com dipolos nas curvas e quadrupolos a cada 6 a 8 peças), contenção e vaso, tiers e rompimento. Esquemáticos gerados por `tools/ponder/schematics.py`; textos em inglês extraídos das cenas e em português mantidos por `tools/ponder/lang.py`
- [ ] Singularidade descontrolada: buraco que para acima da massa de Bondi não some mais e come uma esfera crescente (opção de servidor); contenção por fome, canhão de massa ou Extrator de Penrose
- [x] Etapa 3: máquina do tempo de Morris–Thorne–Yurtsever, área dos aros, animações (com GameTests)
- [x] Revisão visual: traçador de geodésicas com disco procedural (Doppler e desvio gravitacional), lente estendida sem costura, aros como feixes de energia
- [x] Regulador de Campo: expansão dos aros por relógios de precisão, ligada aos tiers (com GameTests)
- [x] Vidro de contenção com texturas conectadas; óculos no vidro leem o núcleo
- [x] Desligamento pelo acelerador: cavidades de recuperação (SU de volta), portas de luz, drenagem pelo buraco de minhoca, cavidades deitadas (com GameTests)
- [x] Visual próprio do acelerador: pixel art e modelos 3D gerados por script, com prévia isométrica e validador
- [ ] Volante nos emissores: segura o buraco alguns segundos se a rotação cair (proposta)
- [ ] Gravímetro: medir o buraco de fora, com Display Link e comparador (proposta)
- [x] Etapa 4: viagem de área com a dobra, cratera e volta (com GameTests)
- [ ] Eras: cópias do mundo em volta da máquina, para escolher a que tempo a dobra leva
- [ ] Armadura Sintonizada: viagem pessoal de ida e volta ao Dia Zero; sem ela, o jogador fica preso lá (substitui o cordão de 5 minutos)
- [ ] Medidor do anel: bloco no estilo do stressômetro do Create, que observa a tubulação e mede o raio do acelerador e do feixe
- [x] Display Link: anel e energia do feixe no injetor; núcleo e buraco negro no núcleo e no vidro do vaso (com GameTests)
- [ ] Integração com o Create: comparadores e o resto das peças de informação do Create funcionando com os blocos novos
- [x] Fase C.1: diário temporal (blocos, block entities, entidades e jogadores, em disco), timelapse e modo 1 (área), sem limite de tamanho (com GameTests)
- [x] Fase C.2: modo 2 (viajante, com paradoxo e custo) e ecos (com GameTests)
- [ ] Paradoxos: envelhecimento e causalidade
- [ ] Fraturas
- [ ] Motor de navio (depende do Sable)

## Em aberto

- Conferir no jogo os modelos novos do acelerador (por enquanto validados só por script e pela prévia isométrica).
- Balanceamento de todos os números.
- Ponder: faltam cenas da viagem ao Dia Zero, do salto pelo buraco de minhoca (etapa 3), do desligamento pelo acelerador e da etapa 4.
