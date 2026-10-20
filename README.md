# Create: Time Breaker

Addon do [Create](https://github.com/Creators-of-Create/Create) para Minecraft 1.21.1 (NeoForge): um acelerador de partículas movido a rotação que dobra o tempo. Veja o [design](DESIGN.md).

## Rodando

```
./gradlew runClient
```

A primeira execução baixa o Gradle, um JDK 21 e o Minecraft, então demora alguns minutos.

Os GameTests (detecção do anel, ativação pelo injetor) rodam num servidor sem janela, que fecha sozinho no fim:

```
./gradlew runGameTestServer
```

O projeto precisa ficar num caminho curto (por exemplo `C:\Users\<você>\Documents\Projetos\create-time-breaker`). Em caminhos muito longos o Windows impede o NeoForge de rodar os processos de setup.
