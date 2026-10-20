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
| Tubo do Feixe | Tubo reto de vidro (o modelo do cano de vidro do Create). Só conduz em linha reta. Tem ajudante de colocação para estender em linha, como os eixos. |
| Dipolo | Ímã de curvatura: a única peça de canto. Abre para dois lados vizinhos; a chave inglesa no topo gira entre os quatro cantos. Ao ser colocado, se liga sozinho às peças vizinhas. |
| Quadrupolo | Ímã de foco. Encapsula um tubo (clique com o item no tubo). |
| Cavidade RF | Acelera o feixe. Encapsula um tubo e recebe um eixo vertical (por cima ou por baixo). 8 SU por RPM. |
| Injetor | Controlador do anel, de fora, virado para qualquer peça. Desenha o feixe dentro dos tubos. |
| Anéis giroscópicos | Fase B: contraptions em Mechanical Bearings em volta do núcleo. |
| Câmara | Estática no centro. O jogador entra aqui para viajar. |

Quadrupolos e cavidades encapsulam tubos mantendo a direção; agachar com a chave inglesa tira a carcaça e devolve o item. Tem uma cena de Ponder ("Montando um Anel Acelerador") para todas as peças.

### Regras do anel (implementadas)

- Cada peça tem duas aberturas horizontais. O injetor segue o feixe a partir da peça na frente dele, sempre saindo pela abertura por onde não entrou. O anel fecha quando volta ao começo com cada vizinho abrindo para a peça anterior.
- Por isso o anel é um polígono de trechos retos com dipolos nos cantos, num único nível Y.
- Entre 12 e 1024 peças.
- **Foco**: no máximo 12 peças seguidas sem quadrupolo; senão o injetor aponta onde o feixe se espalha.
- **Cavidades RF**: o campo de cada uma é a velocidade do eixo (zero se a rede estiver sobrecarregada), com sinal pelo sentido de giro. As que giram ao contrário da maioria empurram o feixe para trás. **Sincronia de fase** = cavidade mais lenta / mais rápida; o campo total é multiplicado por ela. Uma cavidade parada zera o anel.
- **Campo total** = (campo a favor − campo contra) × sincronia.
- Os óculos no injetor mostram estado, problema com posição, diâmetro, cavidades, sincronia, cavidades invertidas e campo.
- Com parte do anel em chunk descarregado, o injetor não muda nada até tudo carregar.
- O feixe é desenhado por um renderizador do injetor: uma linha de luz no centro dos tubos (visível pelas janelas de vidro) com uma cabeça brilhante dando voltas, mais rápida quanto mais energia. Azul sem efeito, verde no nível 1, laranja com faíscas na zona instável, roxo no Dia Zero.

### Feixe (implementado)

Constantes em `Beam.java`. Números provisórios, a balancear.

- **Redstone no injetor** injeta e acelera o feixe. Sem sinal, o feixe é descartado com segurança (perde 5% por tick além da radiação).
- **Ganho por tick** = campo útil × 0,0011. **Perda por tick** (radiação síncrotron) = 1,15·10⁻⁵ × energia² / diâmetro.
- O feixe se estabiliza onde ganho = perda: **energia máxima = √(95,65 × campo útil × diâmetro)**.
- **Campo útil** = campo total limitado a 64 por peça (uma cavidade RF a 256 RPM para cada 4 peças). Mais cavidades que isso não ajudam.
- Como o campo útil cresce com o número de segmentos, a energia máxima cresce mais ou menos linearmente com o tamanho do anel.

Faixas:

1. **Sem efeito** (< 1500).
2. **Nível 1, rebobinar** (1500 a 4500): volta a área dentro do anel ao estado de alguns minutos atrás. Ver "Rebobinar" abaixo.
3. **Zona instável** (4500 a 7000): enquanto injetado, o feixe precisa ganhar pelo menos 0,5 por tick. Se ficar 5 segundos abaixo disso (anel fraco demais ou cavidades sobrecarregadas), o feixe **escapa** do anel: explosão sonora e faíscas, sem dano a blocos. As fraturas temporais vão nascer daí. Cortar a redstone a tempo salva o feixe.
4. **Nível 2, Dia Zero** (≥ 7000): viagem para o mundo intocado. *Ainda não implementado.*

Perder o anel (quebrar um segmento, tirar o injetor) com o feixe acima de 4500 também faz o feixe escapar. Abaixo disso, ele só se apaga.

Tamanhos aproximados de anéis quadrados (4 × diâmetro − 4 peças), com cavidades RF a 256 RPM cobrindo tudo:

| Diâmetro | Energia máxima | Resultado |
|---|---|---|
| 24 | ~3700 | Nível 1 |
| 40 | ~6200 | Trava na zona instável e escapa |
| 48 | ~7400 | Atravessa até o Dia Zero (47 cavidades, ~96k SU) |
| 56 | ~8700 | Dia Zero com folga (55 cavidades, ~113k SU) |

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
- **Câmara Temporal**: bloco colocado dentro de um anel (até 16 blocos acima ou abaixo dele). Usada com a mão vazia, com o feixe no Dia Zero, leva o jogador para o mesmo X/Z no Dia Zero, em cima do terreno.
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
- [ ] Fase B: núcleo giroscópico com Mechanical Bearings
- [ ] Fase C: ecos e rebobinar animado
- [ ] Paradoxos: envelhecimento e causalidade
- [ ] Fraturas
- [ ] Motor de navio (depende do Sable)

## Em aberto

- Texturas e modelos próprios (hoje as peças do anel usam texturas do Create: cano de vidro, carcaças de cobre, andesito e latão).
- Balanceamento de todos os números.
- Ponder scenes para cada máquina.
