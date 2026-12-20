# Ritmo

[Русский](README.md) · [English](README.en.md) · [Español](README.es.md) · [Deutsch](README.de.md) · [日本語](README.ja.md) · [Français](README.fr.md) · [Português](README.pt.md) · [Italiano](README.it.md)

Aplicativo Android para corrida e caminhada: frequência cardíaca por sensor Bluetooth, cadência pelo acelerômetro do telefone,
velocidade e ritmo por GPS, treinos intervalados com treinador de voz e metrônomo, histórico com mapa e gráficos,
exportação para GPX e FIT.

O aplicativo é totalmente local: sem contas, servidores, análises ou sincronização em nuvem.
Todos os treinos, configurações e gravações ficam no dispositivo.

- **Nome:** Ritmo
- **Pacote:** `com.example.pulse`
- **Versão:** 1.2.1 (versionCode 4)
- **Android mínimo:** 8.0 (API 26)
- **Android alvo:** 16 (API 36)
- **Idiomas da interface:** russo, inglês, espanhol, alemão, japonês, francês, português, italiano (Configurações → Idioma; idioma do sistema por padrão)

## Capturas de tela

| Monitor | Treinos |
|---|---|
| <img src="docs/screenshots/monitor.png" width="300" alt="Monitor"> | <img src="docs/screenshots/workouts.png" width="300" alt="Treinos"> |

| Histórico | Configurações |
|---|---|
| <img src="docs/screenshots/history.png" width="300" alt="Histórico"> | <img src="docs/screenshots/settings.png" width="300" alt="Configurações"> |

---

## Conteúdo

- [Recursos](#recursos)
- [Telas](#telas)
- [Requisitos do dispositivo](#requisitos-do-dispositivo)
- [Instalação](#instalação)
- [Compilação a partir do código-fonte](#compilação-a-partir-do-código-fonte)
- [Testes](#testes)
- [Início rápido](#início-rápido)
- [Permissões](#permissões)
- [Estrutura do projeto](#estrutura-do-projeto)
- [Arquitetura](#arquitetura)
- [Dados armazenados e formatos](#dados-armazenados-e-formatos)
- [Tecnologias](#tecnologias)
- [Privacidade](#privacidade)
- [Limitações](#limitações)
- [TODO](#todo)
- [Desenvolvimento](#desenvolvimento)
- [Licença](#licença)

---

## Recursos

### Sensores e medição

- **Cinta de frequência cardíaca Bluetooth LE** — perfil padrão Heart Rate Service (`0x180D`),
  medição (`0x2A37`). Qualquer cinta torácica, relógio ou sensor óptico compatível funciona.
- **Busca e conexão do sensor** nas configurações, com exibição de RSSI, tempos limite de varredura e conexão.
- **Reconexão automática** ao último sensor ao abrir o app, ao ativar o Bluetooth e durante o treino,
  com atraso crescente de 5 a 60 segundos.
- **Atualidade dos dados** contra leituras congeladas: frequência cardíaca e velocidade somem se não forem atualizadas
  por 10 segundos; uma correção GPS é considerada antiga após 5 segundos.
- **Cadência sem footpod** — pelo acelerômetro do telefone: detector de passos, cadência como mediana
  das durações de passada (dois passos) — robusta a intervalos alternados curtos/longos, passos perdidos e duplicados;
  redefinição após 3 segundos sem passos, suavização configurável e um valor suavizado separado de 10 segundos para o metrônomo.
- **Velocidade e ritmo por GPS** — estimativa a partir do deslocamento entre correções com precisão e velocidade Doppler,
  suavização e corte de parada (abaixo de 1,8 km/h a velocidade aparece como 0).
- **Distância pelo percurso, não pela integral de velocidade** — o caminho é somado pelos deslocamentos entre
  pontos GPS aceitos, com um limiar de ruído (~3 m, crescente com precisão pior) e rejeição de outliers.
  Pausas, retornos e perda de sinal não adicionam mais metros fantasmas, e o total corresponde ao comprimento do mesmo percurso em GPX.
  Sem GPS (esteira), a distância ainda usa a velocidade salva.
- **Controle de qualidade do GPS** — a gravação do percurso e da velocidade começa apenas após duas correções precisas consecutivas,
  para que um início impreciso não cause pico de velocidade nem metros extras. Após uma perda de sinal maior que o tempo configurado,
  percurso e velocidade não são escritos e um novo segmento é aberto no retorno do sinal: distância desconhecida nunca entra no total,
  enquanto frequência cardíaca, cadência e tempo continuam. Saltos de coordenadas impossíveis de alcançar na velocidade atual
  são tratados como falsificação e rejeitados até o GPS voltar a um local plausível. Um receptor congelado após longa parada
  é reconhecido como recuperação de sinal, não teletransporte.
- **Quebras honestas do percurso** — na perda de GPS, a linha do mapa, a coloração do histórico e GPX/FIT se dividem em segmentos separados
  em vez de conectar pontos através de distância desconhecida.
- **Comprimento médio da passada** — distância percorrida enquanto a cadência era conhecida dividida pelo número estimado de passos
  (cadência × tempo). Oculto abaixo de 20 m ou 20 passos para que o ruído não produza um «passo» de um quilômetro.
- **Velocidade máxima e velocidade média em movimento** — o resumo mostra a velocidade máxima da gravação e a velocidade média em movimento
  (paradas não a arrastam para baixo).
- **Temperatura do ar** — sensor de hardware `TYPE_AMBIENT_TEMPERATURE` primeiro, se presente e plausível;
  caso contrário, tempo atual do Open-Meteo por uma correção GPS precisa (dentro de 50 m). Exibida no cabeçalho do monitor
  e escrita em cada amostra; o histórico mostra a média.
- **Ganho/perda de elevação** — pelo barômetro (`TYPE_PRESSURE`) ou altitude GPS. Passos abaixo de 3 m são ignorados
  e saltos acima de 30 m são tratados como erro do sensor.

### Tela do monitor

- Mapa OpenStreetMap (osmdroid) com posição atual e percurso. O mapa pode ser movido e ampliado livremente;
  após mover, a centralização automática para e o botão no canto inferior direito retorna à posição.
- Frequência cardíaca, cadência, velocidade e ritmo em grandes blocos, cada um ocultável.
- Cabeçalho: estado do sensor cardíaco à esquerda, temperatura do ar à direita.
- Gráfico combinado das métricas do último minuto.
- Configurações de largura, transparência e cor da linha do percurso.
- **Escurecimento do mapa** (0–90%, padrão 35%): os blocos são atenuados enquanto a linha do percurso e o marcador permanecem brilhantes.
- Modo tela sempre ligada (`FLAG_KEEP_SCREEN_ON`) para corridas longas.
- Dicas de GPS no mapa: «Aguardando GPS…» ou «GPS desativado — ative a localização». Com precisão insuficiente ou coordenadas consideradas não confiáveis, o marcador de posição e a velocidade são ocultados.
- **Botão «Iniciar gravação»** na parte inferior: inicia imediatamente uma gravação livre — um bloco, um intervalo
  sem limite de tempo ou meta. A gravação abre na guia Treinos; durante a execução, o botão lê «Ir para o treino».

### Treinos

- Lista de planos; o botão **«Criar plano de treino»** fica fixo na parte inferior. Gravação livre sem plano começa no monitor.
- Construtor de planos: um treino consiste em **blocos** com contagem de repetições; um bloco consiste em **intervalos**.
  Uma linha compacta de bloco; a contagem muda com −/+ ou inserção manual (1–99).
- Um intervalo tem duração em segundos ou dura **até o botão ser pressionado**.
- Meta do intervalo por chips sob o rótulo «Meta»:
  - **zona de frequência cardíaca** (mín–máx bpm);
  - **ritmo** (mín–máx por quilômetro);
  - **velocidade** (mín–máx km/h);
  - **«Sem meta»**.
- Durante um intervalo, uma dica é exibida: «na zona», «acelere», «desacelere» ou
  «sem dados — conecte o sensor» (separadamente para frequência cardíaca, ritmo e velocidade).
- Anúncio de voz do início de cada intervalo e sua meta, incluindo o valor atual quando disponível:
  «Aquecimento. Frequência cardíaca atual 162, meta 130–135».
- **Contagem regressiva do fim do intervalo** em 1 hora, 30, 10, 5 e 2 minutos, 1 minuto, 30, 15, 10, 5 segundos
  e os últimos 4–1 segundos; aos 30 segundos, o próximo intervalo também é anunciado.
- Botões manuais **Pausar / Retomar**, **Terminar intervalo** e **Terminar treino**.
- **Pausa automática**: parada após 5 segundos parado (abaixo de 0,3 m/s), retomada após 2 segundos de movimento
  (acima de 1,0 m/s). Sem velocidade GPS, a cadência é usada, então a pausa automática funciona também sem receptor.
- **Metrônomo de cadência**: cliques na cadência alvo do intervalo com taxa limitada de mudança.
  Modos: «passo» (um por passo), «par de passos» (metade da frequência, mesmo pé), «dois tons»
  (a cada passo, pés esquerdo e direito soam diferente); padrão «passo».
- Proteção contra início acidental: se faltarem permissões de sensor/localização, o app avisa que
  a gravação será sem frequência cardíaca, cadência e percurso GPS.
- Confirmação de saída: salvar, sair sem salvar ou cancelar.
- Treinos curtos (<500 m) perguntam se devem ser salvos após o término; recusar é confirmado uma vez mais.
- A gravação sobrevive à morte do processo: amostras são anexadas a um diário em disco e restauradas na próxima abertura.
  O log bruto do acelerômetro é salvo com o treino para diagnóstico de cadência (exportação CSV do histórico).

### Treinador de voz

- Síntese de voz no idioma selecionado do app (TTS do Android) com categorias de volume separadas:
  dicas, quilômetros, outras mensagens, metrônomo.
- Frases configuráveis para acelerar, desacelerar e elogiar; várias variantes separadas por vírgulas são escolhidas aleatoriamente.
- Dicas fora da meta com configurações separadas: quando falar primeiro, intervalo de repetição, quando adicionar o valor atual
  e o limite da meta. Perto do limite, as dicas se repetem mais rápido: desvio <2% — o dobro da frequência,
  2–3% — 1,5× (porcentagem do limite mais próximo).
- Elogio por estar na zona: a cada 2 minutos na zona alvo, o treinador elogia e anuncia a média.
- **Anúncio de recuperação**: após ficar fora da meta por mais que um limite (configuração, padrão 40 s)
  e voltar à zona pelo tempo de confirmação (configuração, padrão 10 s), o treinador anuncia o valor atual.
- **Anúncios a cada quilômetro**: distância total, ritmo médio, frequência cardíaca média e marcas de recorde,
  cada um alternável. Números são falados por extenso (em russo com os casos corretos), em dígitos nos outros idiomas.
- Tratamento de dados de voz TTS ausentes para o idioma selecionado: explicação e botão de instalação.

### Histórico

- Lista de treinos salvos com data, nome, tempo, distância e médias.
- **Estatísticas** — um cartão no topo abre um resumo de todas as gravações: quilômetros totais, tempo e treinos,
  ritmo, velocidade, frequência cardíaca e cadência médios, distância média por treino. Mês e ano atuais comparados ao período anterior
  (variação de distância em porcentagem, variação de ritmo em s/km). Tabelas mensais e anuais; meses vazios são omitidos.
- Resumo detalhado: tempo, distância, ritmo e velocidade, frequência cardíaca, cadência, velocidade máxima, velocidade média em movimento,
  passada média, temperatura do ar, ganho e perda de elevação, parciais por quilômetro. Mapa no topo, cartões de métricas abaixo.
- **Elogio de recorde**: métricas são comparadas com treinos do mesmo tipo (ano, depois mês, depois semana);
  a primeira melhor métrica vence o cartão de elogio.
- Tempo em zonas de frequência cardíaca (por idade ou limites manuais).
- Gráficos de frequência cardíaca, cadência e velocidade com zoom por intervalo selecionado.
- **Percurso colorido por velocidade**: partes lentas em azul, rápidas em vermelho; legenda com o intervalo percentil 5–95.
- **Exportação GPX** com parâmetros selecionáveis (frequência cardíaca, cadência, temperatura, altitude, velocidade;
  coordenadas e hora sempre escritos) e **exportação FIT** (compatível com Garmin).
- **Exportação CSV do acelerômetro** de amostras brutas, quando salva.
- **Captura PNG do resumo** renderizada para a galeria (Android 10+: Imagens/Ritmo).
- Exclusão de gravações.

### Configurações

| Seção | O que é configurado |
| --- | --- |
| Sensores e GPS | Conexão do sensor cardíaco, taxa de gravação, suavização de cadência e velocidade, qualidade GPS |
| Treinador de voz | Voz, anúncios de intervalos, frequência e detalhes das dicas, frases, anúncios de quilômetros; dentro — «Volume» |
| Idioma | Sistema (automático) ou um dos 8 idiomas de interface/voz |
| Zonas de frequência cardíaca | Idade, fórmula de FC máxima, limites manuais das cinco zonas |
| Treino | Metrônomo de cadência no topo, pausa automática abaixo |
| Exibição | Linha do percurso (largura, transparência, cor) e Mapa (escurecimento com prévia) no topo, gráficos do monitor e tela sempre ligada abaixo |
| Sobre | Backup (completo/apenas configurações/apenas treinos; configurações de exportação GPX, importação de treino) no topo; versão, modo demo oculto, trabalho em segundo plano abaixo |

- **Zonas de frequência cardíaca**: FC máxima por `205.8 − 0.685 × idade`, cinco zonas de 50–60% a 90–100%.
  Limites manuais são validados (10 valores, 30–230 bpm, monotônicos).
- **Qualidade GPS**: alternância geral; precisão máxima para gravação (15/25/40 m), tempo limite de perda de sinal
  (10/15/30 s), velocidade mínima plausível de salto (30/50/80 km/h).
- **Modo demo sem sensor**: toque 10 vezes no cartão de versão em Sobre para desbloquear uma alternância que
  gera frequência cardíaca plausível (e cadência sem acelerômetro) para testes sem hardware.

### Confiabilidade

- Os motores vivem no escopo do aplicativo, não de uma tela: treino e conexão com o sensor sobrevivem
  à recriação da activity (rotação, deslize dos recentes).
- **Serviço em primeiro plano** com tipos `location` e `connectedDevice`, notificação e `WakeLock`
  durante o treino. A notificação atualiza a cada segundo (nome do treino, tempo,
  distância, número do intervalo) e contém botões Pausar/Retomar e Terminar.
- **Diário de gravação em disco** (`meta.json` + `samples.jsonl`) escrito linha a linha durante o treino.
  Se o processo for encerrado, na próxima abertura o diário vira uma gravação salva normal,
  e o app mostra um diálogo «Treino restaurado» com o nome e a hora de início.
- Escrita atômica de arquivos (arquivo temporário + `fsync` + renomear), então uma falha não deixa dados pela metade.
- Gravações danificadas são renomeadas para `*.json.corrupted` em vez de desaparecerem silenciosamente.
- A restauração de backup valida todos os dados primeiro e reverte em caso de falha.
- **Atualização automática**: na abertura a frio (builds de release), o app verifica o GitHub Releases; uma versão mais nova
  abre um diálogo com notas de lançamento, download do APK no app com progresso e depois o instalador do sistema.
  Uma versão dispensada não é oferecida novamente. Builds de debug pulam a verificação.

---

## Telas

| Tela | Finalidade |
| --- | --- |
| **Monitor** | Mapa (pan e centralização livres), frequência cardíaca, cadência, velocidade/ritmo atuais, gráficos do último minuto |
| **Treinos** | Lista de planos, criar/editar, compartilhar arquivo de plano, iniciar treino intervalado, dicas de meta, resumo final |
| **Histórico** | Estatísticas globais, gravações: resumo, parciais, zonas, gráficos, mapa, exportação GPX/FIT, captura na galeria |
| **Configurações** | Sensores, voz com volume, idioma, zonas, treino com metrônomo, exibição; backup em Sobre |

A navegação é uma barra inferior com quatro abas. Se faltarem permissões de Bluetooth/localização na abertura,
um diálogo com botões Permitir/Depois é exibido.

---

## Requisitos do dispositivo

- Android 8.0 (API 26) ou mais recente.
- **Bluetooth LE** é necessário para a cinta cardíaca (`required="true"` no manifesto):
  a loja não oferecerá o app em dispositivos sem BLE; o sideload ainda roda, apenas sem sensor.
- **GPS** é opcional no manifesto: sem ele, frequência cardíaca e cadência funcionam, mas não há ritmo, velocidade,
  percurso nem exportação GPX/FIT.
- **Acelerômetro** — para cadência; sem um, a cadência simplesmente não é calculada.
- Uma cinta cardíaca com o perfil Heart Rate Service. ANT+ e protocolos proprietários não são suportados.

---

## Instalação

### APK pronto

```bash
# Windows
adb install -r app\build\outputs\apk\debug\app-debug.apk

# Linux / macOS
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Depois abra o Ritmo, conceda as permissões e conecte a cinta em **Configurações → Sensores e GPS → Sensor cardíaco**.

### Compilação no Android Studio

1. Abra o diretório do projeto no Android Studio (Koala Feature Drop 2024.1.2 ou mais recente).
2. Aguarde a sincronização do Gradle — o SDK 36 será obtido automaticamente.
3. Execute a configuração `app` em um dispositivo Android 8.0+.

---

## Compilação a partir do código-fonte

### Requisitos

| Componente | Versão |
| --- | --- |
| JDK | 17 (obrigatório — `sourceCompatibility`/`jvmTarget` 17) |
| Android SDK Platform | 36 |
| Android Gradle Plugin | 8.5.2 |
| Gradle | 8.9 (via wrapper) |
| Kotlin | 2.0.20 |
| Compose BOM | 2024.09.02 |

### Linha de comando

```bash
# Caminho do Android SDK: arquivo local.properties ou variável ANDROID_HOME
# local.properties é criado pelo Android Studio automaticamente e não está no git

# Windows
gradlew.bat assembleDebug

# Linux / macOS
./gradlew assembleDebug
```

APK pronto: `app/build/outputs/apk/debug/app-debug.apk`.

Outros comandos úteis:

```bash
gradlew.bat assembleRelease     # build de release (R8 + shrink; assinatura de env KEYSTORE_*)
gradlew.bat installDebug        # compilar e instalar em um dispositivo conectado
gradlew.bat clean               # limpar artefatos
```

Builds de release: minificação R8 e encolhimento de recursos ativados (`app/proguard-rules.pro` não ofusca
classes do app — nomes de enums são usados em configurações salvas). A assinatura vem das variáveis de ambiente
`KEYSTORE_PATH`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD` (segredos de CI); sem elas, um APK não assinado é compilado.
O CI assina automaticamente quando o segredo `KEYSTORE_BASE64` está definido.

---

## Testes

O projeto tem 56 arquivos de teste e 521 testes JVM (`app/src/test`, JUnit 4 + Robolectric) mais 8 testes instrumentados
(`app/src/androidTest`). Eles cobrem lógica verificável sem dispositivo: distância do percurso,
filtro de qualidade GPS e quebras de segmento, detector de passos e suavização, estimativa de velocidade, parsing de frequência cardíaca,
zonas de frequência cardíaca, estatísticas e parciais (incluindo passada média e elevação), coloração do percurso por velocidade,
formato e regras de requisição de clima, formatos GPX/FIT, diário de gravação, backups, treinador de voz, metrônomo,
pausa automática, dicas, navegação de configurações e escolha de recorde para elogio. Código glue (motores, TTS, metrônomo, serviço em primeiro plano,
cliente BLE, ViewModels) é adicionalmente coberto por testes Robolectric no pacote `glue`;
a cobertura é reportada pelo Kover (`koverXmlReport`/`koverHtmlReport`): ~80% das linhas sem UI
(~40% com UI).

```bash
# todos os testes
gradlew.bat testDebugUnitTest

# uma classe
gradlew.bat testDebugUnitTest --tests "com.example.pulse.WorkoutStatsTest"

# um teste
gradlew.bat testDebugUnitTest --tests "com.example.pulse.WorkoutStatsTest.kilometerSplitFreezesAndNewKmStarts"
```

Relatório HTML: `app/build/reports/tests/testDebugUnitTest/index.html`.

Testes JVM usam a biblioteca real `org.json`, então nenhum emulador é necessário.

Testes instrumentados (`app/src/androidTest`, JUnit4 + `androidx.test` + teste de UI Compose) rodam em
emulador/dispositivo: `gradlew.bat connectedDebugAndroidTest`. Relatório:
`app/build/reports/androidTests/connected`.

---

## Início rápido

1. **Instale o app** e abra-o.
2. **Conceda as permissões** no diálogo inicial: Bluetooth e localização. Notificações podem ser concedidas depois.
3. **Conecte uma cinta cardíaca**: Configurações → Sensor cardíaco → Buscar sensores. Certifique-se de que a cinta está vestida e úmida,
   Bluetooth ligado. Escolha o dispositivo da lista.
4. **Confira o monitor**: guia Monitor. A linha de estado mostra o sensor, o mapa mostra o GPS;
   ao ar livre, aguarde alguns segundos: a gravação começa após duas correções GPS precisas consecutivas.
5. **Gravação rápida**: o botão Iniciar gravação na parte inferior do monitor inicia uma gravação livre.
6. **Crie um treino**: guia Treinos → Criar plano de treino na parte inferior → adicione blocos e intervalos.
7. **Inicie-o** com Iniciar: o app confirma se alguns sensores estão indisponíveis. Siga as dicas e a voz.
8. **Salve** a gravação após terminar e abra-a no Histórico: mapa, gráficos, zonas, exportação GPX/FIT, captura.
9. **Faça um backup**: Configurações → Sobre → Backup → Criar backup.

Dica: para gravação confiável em segundo plano, isente o app da otimização de bateria
(Configurações → Sobre → Adicionar às isenções de bateria) e permita notificações — sem elas, o
serviço em primeiro plano pode ser parado pelo sistema.

---

## Permissões

| Permissão | Por quê |
| --- | --- |
| `BLUETOOTH_SCAN`, `BLUETOOTH_CONNECT` (Android 12+) | Encontrar e conectar a cinta |
| `BLUETOOTH`, `BLUETOOTH_ADMIN` (antes do Android 12, `maxSdkVersion=30`) | O mesmo para versões antigas |
| `ACCESS_FINE_LOCATION` | Percurso GPS, velocidade e ritmo; também necessário para varredura BLE antes do Android 12 (`neverForLocation` para varreduras) |
| `ACCESS_COARSE_LOCATION` | Localização aproximada como reserva |
| `POST_NOTIFICATIONS` | Notificação persistente de treino |
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_LOCATION`, `FOREGROUND_SERVICE_CONNECTED_DEVICE` | Operação em segundo plano do treino |
| `REQUEST_INSTALL_PACKAGES` | Instalar uma atualização baixada (o instalador do sistema confirma) |
| `WAKE_LOCK` | Tela e processo acordados durante a gravação |
| `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` | Sugerir desativar a economia agressiva de bateria |
| `WRITE_EXTERNAL_STORAGE` (`maxSdkVersion=28`) | Salvar a captura PNG na galeria em Android antigo |
| `INTERNET`, `ACCESS_NETWORK_STATE` | Blocos do OpenStreetMap, temperatura do Open-Meteo, verificações/downloads de atualização |

Permissões são solicitadas quando necessárias: Bluetooth ao buscar um sensor, localização no primeiro
início de gravação, notificações ao iniciar o serviço de treino.

---

## Estrutura do projeto

```
rythm/
├── app/
│   ├── build.gradle.kts              # configuração do módulo, dependências
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml   # permissões, activity, serviço, FileProvider
│       │   ├── res/values*/strings.xml  # strings de UI em ru/en/es/de/ja/fr/pt/it
│       │   └── java/com/example/pulse/
│       │       ├── MainActivity.kt        # ponto de entrada, configuração osmdroid, encapsulamento de locale
│       │       ├── PulseApplication.kt    # singletons dos motores
│       │       ├── PulseEngine.kt         # frequência cardíaca, cadência, GPS, gráficos, demo
│       │       ├── WorkoutEngine.kt       # máquina de estados do treino intervalado, gravação
│       │       ├── PulseViewModel.kt      # estado do monitor/configurações
│       │       ├── WorkoutsViewModel.kt   # lista de planos, lançamento, backups
│       │       ├── HistoryViewModel.kt    # histórico, exportação GPX/FIT
│       │       ├── ble/                   # cliente BLE, parser Heart Rate, modelos
│       │       ├── cadence/               # detector de passos, rastreador, suavização
│       │       ├── location/              # velocidade GPS, estimador por deslocamento, suavização
│       │       ├── weather/               # temperatura atual do Open-Meteo
│       │       ├── workout/               # planos, estatísticas, gravação, zonas, exportação
│       │       ├── voice/                 # TTS, lógica de dicas, anúncios de quilômetros
│       │       ├── backup/                # formato ZIP de backup e gerenciador
│       │       ├── update/                # verificação de releases do GitHub e download do APK
│       │       ├── service/               # serviço em primeiro plano do treino
│       │       ├── settings/              # SharedPreferences e configurações, idioma do app
│       │       └── ui/                    # telas Compose, mapa, gráficos, tema
│       └── test/java/com/example/pulse/   # testes JVM incl. testes Robolectric glue
├── gradle/wrapper/                       # Gradle 8.9
├── build.gradle.kts                     # versões dos plugins
├── settings.gradle.kts                  # rootProject.name = "Pulse"
└── gradlew, gradlew.bat
```

---

## Arquitetura

- **Um módulo** `:app`, sem módulos de biblioteca, frameworks de DI ou bibliotecas de navegação.
- **Motores em escopo de aplicativo** (`PulseEngine`, `WorkoutEngine`) criados preguiçosamente em
  `PulseApplication` e mantendo estado em `StateFlow`. Telas os acessam via ViewModels, então a gravação
  não é interrompida pela recriação da UI.
- **ViewModels** finos: coletam Flows, lidam com ações do usuário, coordenam exportação/backups.
- **UI Compose** sem layouts XML: navegação é um `when` na guia selecionada, estado da tela sobrevive
  via `rememberSaveable` / `SaveableStateHolder`.
- **Armazenamento** — sem Room nem bancos de dados: `SharedPreferences` para configurações, arquivos JSON no diretório interno
  para planos e gravações.
- **Lógica pura extraída para classes sem Android** (`SpeedSmoother`, `CadenceSmoother`, `StepDetector`,
  `WorkoutStats`, `HrZones`, `GpxExport`, `FitExport`, `AutoPauseLogic`, `IntervalCountdownLogic`,
  `VoiceCoachLogic`, `InZonePraiseLogic`, `GoalRecoveryLogic`, `CadenceMetronomeLogic`,
  `KilometerAnnouncement`), coberta por testes JVM comuns. Modelos de frases localizadas são passados como parâmetros data-class com padrões em russo,
  então os padrões continuam funcionando nos testes.

---

## Dados armazenados e formatos

Todos os dados vivem no diretório interno do app (`filesDir`) e nunca são enviados para lugar algum.

### Gravações de treino

`filesDir/recordings/workout_<yyyyMMdd_HHmmss_SSS>.json`:

```json
{
  "workout": "Interval workout",
  "startedAt": 1730000000000,
  "finishedAt": 1730001800000,
  "periodMs": 1000,
  "samples": [
    { "t": 0, "hr": 96, "lat": 55.75, "lon": 37.62, "speedKmh": 9.4, "cadence": 164,
      "tempC": 18.5, "altM": 156.2, "ts": 1730000000000 }
  ]
}
```

- `t` — milissegundos desde o início do treino;
- `hr` — bpm; `cadence` — passos/min; `speedKmh` — km/h; `ts` — hora absoluta da amostra;
- `tempC` — temperatura do ar, °C: sensor do telefone ou Open-Meteo por GPS (uma vez na primeira correção precisa,
  depois a cada 15 minutos);
- `altM` — altitude, m: barômetro ou altitude GPS sem um;
- `lat`/`lon` — coordenadas (com GPS);
- campos ausentes são omitidos, não escritos como `null`; gravações antigas sem `cadence`/`tempC` ainda são lidas.

Ao lado de uma gravação fica `<nome>.accel.csv` — amostras brutas do acelerômetro (~50 Hz) para diagnóstico de cadência.
Não faz parte de backups; uma gravação sem ele permanece totalmente funcional.

### Diário de um treino não concluído

`filesDir/recordings/pending/<startedAtMillis>/`: `meta.json`, `samples.jsonl` (anexado por amostra,
com `fsync` periódico), `accel.csv`. Na abertura, tornam-se gravações normais; vazios são excluídos,
corrompidos são renomeados para `*.json.corrupted`.

### Planos de treino

`filesDir/workouts.json` — um array JSON de treinos com blocos e intervalos.
Tipos de meta: `hr` (bpm mín/máx), `pace` (s/km mín/máx), `speed` (km/h mín/máx).
Um intervalo sem `durationSeconds` dura até o botão ser pressionado. Planos importados são validados
semanticamente (blocos/intervalos não vazios, repetições 1..99, faixas de meta finitas e ordenadas) e rejeitados caso contrário.
Um plano de demonstração é criado na primeira abertura.

### Backup

Criado pelo diálogo de salvar do sistema; três tipos: completo, apenas configurações, apenas treinos.
O ZIP contém `manifest.json`, `settings.json`, `workouts.json` e `recordings/*.json`.
A composição é detectada pelos arquivos presentes, não apenas pelo campo `scope`. A restauração valida todo o JSON
primeiro, substitui planos/configurações se presentes, adiciona gravações do histórico (pulando arquivos de mesmo nome) e reverte em falha.
Limites de segurança: no máximo 5000 entradas e 128 MB descomprimidos, tetos por entrada
(manifest 64 KB, configurações 1 MB, planos 16 MB, gravação 32 MB), sem caminhos absolutos, `..` ou barras invertidas.
A restauração é bloqueada enquanto um treino está em execução.

### Exportação

- **GPX 1.1** — apenas com coordenadas. Coordenadas e hora sempre escritas; frequência cardíaca (`gpxtpx:hr`),
  cadência (`gpxtpx:cad`, em rpm), temperatura (`gpxtpx:atemp`), altitude (`ele`) e velocidade
  (`gpxtpx:spd`, m/s) são escolhidas em Configurações → Sobre → Backup → Exportação GPX.
- **FIT** — arquivo binário com cabeçalho válido (assinatura `.FIT`, CRC) e o conjunto básico de mensagens:
  `file_id`, eventos start/stop, `record` por amostra (timestamps estritamente crescentes), `lap` e `session`.
- **CSV** — amostras brutas do acelerômetro, quando salvas (~5–6 MB por hora).
- **Plano de treino (JSON)** — botão Compartilhar na lista de treinos; importado via Configurações → Sobre → Backup.
- **PNG** — captura do resumo salva na galeria via `MediaStore` (Android 10+: Imagens/Ritmo).

Arquivos de exportação são escritos em `cacheDir/exports/` com nomes sanitizados e compartilhados via `FileProvider`.

### Verificação de atualizações

Na abertura a frio (apenas builds de release), o app consulta `api.github.com/repos/Gavabkv/rythm/releases/latest`,
compara a tag com a versão instalada e, se mais nova e não dispensada antes, oferece download no app
do APK da release seguido pelo instalador do sistema.

---

## Tecnologias

- **Kotlin 2.0.20**, JDK 17, Gradle 8.9, AGP 8.5.2.
- **Jetpack Compose** + Material 3 (`compose-bom 2024.09.02`), `material-icons-extended`.
- **AndroidX**: `core-ktx`, `activity-compose`, `lifecycle-viewmodel-compose`,
  `lifecycle-runtime-compose`.
- **Coroutines / Flow**: `StateFlow` para estado, `SupervisorJob` para motores.
- **osmdroid 6.1.20** — mapa OpenStreetMap; blocos em cache em `cacheDir`.
- **Bluetooth LE / GATT** — cinta cardíaca.
- **SensorManager** — cadência por acelerômetro, elevação por barômetro, temperatura do ar.
- **HttpURLConnection + org.json** — temperatura do Open-Meteo e verificações de releases do GitHub.
- **LocationManager (GPS)** — velocidade, ritmo, percurso.
- **TextToSpeech** no idioma selecionado do app — treinador de voz.
- **SoundPool** — metrônomo de cadência.
- **SharedPreferences + org.json** — configurações e dados; sem Room, Retrofit ou Firebase.

---

## Privacidade

- Sem registro, contas, análises, anúncios ou rastreamento.
- Dados de treino, configurações e gravações nunca saem do dispositivo; a rede é usada apenas para
  blocos do OpenStreetMap, temperatura do Open-Meteo (coordenadas arredondadas para ~11 m, sem identificadores),
  e verificações/downloads de atualizações do GitHub.
- Backups e exportações são criados apenas por ação explícita do usuário, salvos onde o usuário escolher.
- Instalar dados de voz do idioma selecionado é feito pelo motor TTS do sistema a seu pedido.

---

## Limitações

- Apenas o **BLE Heart Rate Service** é suportado; sem ANT+ ou protocolos proprietários.
- **Uma** cinta cardíaca por vez.
- A cadência é calculada pelo **acelerômetro do telefone**: a precisão depende de como o telefone é carregado.
- O mapa precisa baixar blocos; o uso offline é limitado aos blocos em cache.
- Sem sincronização entre dispositivos nem contas em nuvem.
- **Temperatura do ar**: o sensor de hardware é raro (emuladores retornam lixo que é descartado),
  então o Open-Meteo geralmente é usado; é solicitado apenas em correção GPS precisa (dentro de 50 m),
  no máximo a cada 15 minutos; sem rede/GPS mostra «—».
- **Elevação**: sem barômetro, a altitude GPS é mais ruidosa; passos abaixo de 3 m são ignorados e
  saltos acima de 30 m descartados, então corridas planas mostram ganho próximo de zero em vez de valores exatos.
- A assinatura de release vem de variáveis de ambiente `KEYSTORE_*`; sem elas, o APK de release não é assinado.
  A minificação R8 roda em modo manter-classes-do-app (nomes de enums são usados em configurações salvas).
- A exportação FIT é escrita à mão com o conjunto básico de mensagens; campos opcionais estendidos não são escritos.
- Separadores decimais em números permanecem vírgulas em todos os idiomas (legíveis pelo TTS; intencional).
- Mudanças de idioma se aplicam à UI na próxima recriação da activity (imediatamente ao escolher nas configurações)
  e à síntese de voz imediatamente.

---

## TODO

Melhorias planejadas. Itens marcados como implementados precisam de verificação em dispositivo e testes.

---

## Desenvolvimento

### Estilo de código

- Kotlin, estilo oficial, indentação de 4 espaços.
- Strings voltadas ao usuário vivem em `res/values*/strings.xml` (8 locales); modelos de voz são
  data classes com padrões em russo, valores localizados construídos em `AppSettings` a partir de recursos.
- Lógica pesada e matemática vão para classes separadas sem `Context` — fáceis de testar.
- Nunca bloquear a thread principal: operações de arquivo em `Dispatchers.IO` ou um executor dedicado.
- Arquivos JSON são escritos apenas via `atomicWrite` (temporário + fsync + renomear).
- Comentários explicam o «porquê», não o «o quê».

### Adicionar um recurso pequeno

1. Lógica — em uma classe separada do seu pacote (`workout`, `location`, `voice`, ...) com entradas puras.
2. Teste — em `app/src/test/java/com/example/pulse`, JUnit 4 + `org.json`.
3. Estado — em `PulseEngine` / `WorkoutEngine` como `StateFlow` (se sobrevive a uma tela).
4. UI — em `com.example.pulse.ui`, coletando via `collectAsStateWithLifecycle`.
5. Novas strings — adicione chaves a todos os `values*/strings.xml` (manter conjuntos de chaves idênticos).

### Comandos úteis

```bash
gradlew.bat testDebugUnitTest      # testes
gradlew.bat lintDebug              # Android Lint
gradlew.bat assembleDebug          # APK de debug
gradlew.bat installDebug           # compilar e instalar em um dispositivo
```

### Depuração sem hardware

Ative o modo demo (Configurações → Sobre → toque na versão 10 vezes), depois «Modo demo sem sensor»:
a cinta real é desconectada e frequência cardíaca (e cadência sem acelerômetro) são geradas.
Sair do modo demo redefine os dados e tenta reconectar o sensor salvo.

---

## Licença

Publicado sob a [licença MIT](LICENSE).
