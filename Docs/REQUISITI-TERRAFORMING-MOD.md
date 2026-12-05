# Requisiti — Mod di terraforming per Minecraft 1.12.2 (addon Galacticraft + Extra-Planets)

> **Documento di specifica per agente IA di supporto allo sviluppo.**
> Versione 1.0 — 2026-12-04
> Stato: requisiti raccolti con l'autore, da completare nelle sezioni marcate `TBD`.

---

## 0. Istruzioni per l'agente IA

Leggi questo documento **interamente** prima di scrivere codice. Regole operative:

1. **Non inventare nomi di API di Galacticraft o Extra-Planets.** Entrambe le mod non hanno documentazione completa. Prima di usare una classe, un campo o un metodo di GC/EP, verificalo nel sorgente decompilato o su GitHub (Galacticraft è open source). Se non puoi verificarlo, segnalalo invece di tirare a indovinare.
2. **L'autore ha solide basi di programmazione (Java, C#) ma è la sua prima mod Forge.** Spiega le API Forge e le convenzioni del modding (registry, eventi, packet handler, capability, deferred registration in stile 1.12.2) quando le introduci la prima volta. Non spiegare la sintassi Java di base.
3. **Procedi per milestone** (sezione 14). Non tentare di implementare tutto in una volta. Ogni milestone deve compilare ed essere testabile in gioco.
4. **Le prestazioni non sono un dettaglio finale, sono un requisito.** Qualunque modifica massiva del mondo va messa in coda e distribuita su più tick (sezione 8). Una `setBlockState` con flag `3` dentro un ciclo su un chunk intero è da considerarsi un bug.
5. **Codice e commenti in inglese.** Stringhe di gioco localizzate in `en_us.lang` e `it_it.lang`.
6. Quando un valore numerico di bilanciamento non è specificato qui, proponilo come `@Config` modificabile, non come costante hardcoded.

---

## 1. Obiettivo del progetto

Mod Forge per **Minecraft 1.12.2**, addon di **Galacticraft 4** ed **Extra-Planets**, che permette di terraformare i pianeti in senso letterale: il giocatore costruisce impianti che alterano **atmosfera, temperatura, magnetosfera e attività del nucleo** del corpo celeste. Le alterazioni innescano conseguenze a catena — precipitazioni, formazione di mari e laghi, comparsa di vegetazione — fino a rendere il pianeta respirabile senza tuta.

Il punto distintivo rispetto al "Terraformer" già presente in Galacticraft (che crea una bolla locale di atmosfera e erba) è che qui si modifica **lo stato persistente del pianeta**, con un modello fisico-chimico semplificato, retroazioni e un punto di non ritorno.

---

## 2. Decisioni già prese

Tutte le voci seguenti sono state confermate dall'autore e **non vanno rimesse in discussione** senza una ragione tecnica forte.

| Ambito | Decisione |
|---|---|
| Versione | Minecraft 1.12.2, Forge (consigliato 14.23.5.2859+), Java 8 |
| Ambito del terraforming | **A fasi**: effetto locale a raggio attorno agli impianti, che diventa planetario superate determinate soglie |
| Corpi supportati nella v1 | **Luna, Marte, Venere** (gli altri in seguito, con parametri esterni al codice) |
| Energia | **Energia nativa Galacticraft (gJ), Forge Energy / RF, IC2 experimental (EU) e BuildCraft (MJ)**. IC2 e BuildCraft aggiunti il 2026-12-05 su richiesta dell'autore, perché presenti in ogni suo modpack 1.12.2; restano **dipendenze opzionali**, mai obbligatorie, e non compaiono nel classpath di compilazione (vedi 6.1: le fornisce la classe base di Galacticraft) |
| Durata obiettivo | **20-40 ore di gioco** per portare un pianeta da sterile a respirabile |
| Reversibilità | Il pianeta **regredisce** se gli impianti si fermano, **finché non si supera il punto di non ritorno**; oltre quello si autosostiene |
| Hardware di gioco | **Macchine singole** per ogni funzione + **versione multiblocco** di ciascuna, molto più efficiente e potente |
| Vita | **Solo vegetazione.** Nessuno spawn di fauna, nessun insediamento |
| Multiplayer | **Server-ready dall'inizio**, sincronizzazione client-server corretta |
| Variabili simulate | Atmosfera (pressione + composizione), temperatura media, magnetosfera + nucleo, acqua/umidità + copertura vegetale |
| Fonti d'acqua | **Combinate**: ghiaccio importato, impatti di comete/asteroidi ghiacciati, precipitazioni naturali |
| Resa visiva | **Molto spinta**: cielo, nebbia, nuvole, stelle che sbiadiscono, aurore, HUD/scanner |
| Gate di progressione | **Nessuno**: basta craftare. Il limite è il costo in risorse ed energia |
| Mixin / ASM | **Consentiti** dove necessario per agganciarsi a Galacticraft |
| Lingua | Codice e commenti in inglese; lang `en_us` + `it_it` |
| Rilascio | Non ancora deciso. Sviluppare **come se dovesse essere pubblicata** (config, traduzioni, compatibilità modpack) |

---

## 3. Stack tecnico

- **Minecraft** 1.12.2
- **Forge** 14.23.5.2859 o superiore
- **RetroFuturaGradle (RFG) 2.0.x** come build system, **non** ForgeGradle 2.3. ForgeGradle 2.3 richiede Gradle 4.x e JDK 8 anche per il processo Gradle, combinazione non più supportata dalle versioni recenti di IntelliJ (il supporto Gradle dell'IDE parte da 4.5.1). RFG permette Gradle 9.x su JDK moderno continuando a produrre un mod per 1.12.2
- Base consigliata: template **CleanroomMC/ForgeDevEnv**, con coremod e mixin già configurabili
- **Target di compilazione Java 8** per il gioco; il processo Gradle gira su JDK moderno (vedi il template per la versione esatta)
- **Mappings** stabili (`snapshot` o `stable_39`) — fissare e non cambiare in corsa
- **Galacticraft 4** per 1.12.2 — **verificato: Galacticraft Legacy 4.0.7** (CurseForge progetto `564236`, file `6364107`, `Galacticraft-1.12.2-4.0.7.jar`). Un unico jar che contiene tre mod distinte: `micdoodlecore` (coremod), `galacticraftcore` (Luna) e `galacticraftplanets` (**Marte e Venere**). Dichiarata in `gradle/scripts/dependencies.gradle` via `rfg.deobf('curse.maven:galacticraft-legacy-564236:6364107')` — RFG 2.0.x non usa `deobfCompile`, che è sintassi ForgeGradle. In `@Mod` servono **sia** `required-after:galacticraftcore` **sia** `required-after:galacticraftplanets`
- **Extra-Planets** per 1.12.2 — **verificato: 1.12.2-0.8.0** (progetto `241291`, file `5339029`), **dipendenza obbligatoria** (decisione dell'autore, 2026-12-04). Richiede **MJRLegendsLib 1.12.2-1.2.1** (progetto `284331`, file `3344068`), da dichiarare esplicitamente perché CurseMaven non porta metadati transitivi. Nota: tutti e tre i corpi della v1 (Luna, Marte, Venere) provengono da Galacticraft, non da EP; EP contribuisce il sistema radiazioni e armature termiche
- **Forge**: la versione di compilazione è **14.23.5.2847**, hardcoded in RFG 2.0.3 (`IMinecraftyExtension.getForgeVersion()` è un metodo `default` con uno `switch`, non una `Property`: non è configurabile). Il minimo a runtime è fissato alla stessa 2847, perché è quanto dichiara Galacticraft 4.0.7 stesso e alzarlo renderebbe TerraForge l'unico mod dello stack a rifiutare 2847. Recommended e latest correnti per 1.12.2 sono 14.23.5.2859 e 14.23.5.2864
- **Mixin per 1.12.2**: Forge non supporta Mixin nativamente prima della 1.17, quindi serve un caricatore di terze parti — **MixinBooter** come dipendenza a runtime, più la configurazione dell'annotation processor lato Gradle (il template RFG la prevede)
- **IDE**: IntelliJ IDEA 2026.3. Plugin **Minecraft Development** (JetBrains Marketplace) per le ispezioni Mixin, le mapping MCP e l'editor NBT. Se le funzioni Mixin non riconoscono il progetto, esiste un fork di MinecraftDev dedicato a RFG, installabile da repository di plugin personalizzato
- **JEI** come dipendenza opzionale per le ricette delle macchine
- **IndustrialCraft2 experimental** e **BuildCraft**: dipendenze **opzionali di sola compatibilità**, e solo a
  runtime. Non vanno dichiarate nel build, non vanno nominate nel codice e non vanno aggiunte alle `dependencies`
  di `@Mod`: la compatibilità energetica arriva per ereditarietà dalla classe base delle macchine di Galacticraft,
  che le dichiara già con `@Optional.Interface` (vedi 6.1). Per collaudarle in gioco basta metterle nella cartella
  `mods` di una istanza, senza toccare il workspace

> Nota per l'agente: la versione di Galacticraft per 1.12.2 e quella di Extra-Planets vanno **verificate** sui rispettivi repository/CurseForge prima di scrivere il `build.gradle`. Non assumere numeri di versione.

---

## 4. Modello di simulazione planetaria

### 4.1 Stato persistente per dimensione (`PlanetState`)

Un oggetto per dimensione, salvato in `WorldSavedData` sul **per-world storage** (`world.getPerWorldStorage()`), non sullo storage globale.

| Campo | Tipo | Unità / range | Note |
|---|---|---|---|
| `pressure` | double | kPa, 0-200 | **Derivato**: somma delle pressioni parziali |
| `gases` | EnumMap<Gas, Double> | kPa parziali | `O2`, `N2`, `CO2`, `CH4`, `AR`, `H2O`, `SO2`, `TRACE` |
| `temperature` | double | °C medi, -250 a +500 | Media planetaria di superficie |
| `magnetosphere` | double | 0-100 (% terrestre) | Decade senza alimentazione |
| `coreActivity` | double | 0-100 | Sale lentamente, decade molto lentamente |
| `waterCoverage` | double | 0-100 % | Frazione di superficie coperta d'acqua |
| `vegetationCoverage` | double | 0-100 % | Frazione coperta da vegetazione |
| `phase` | enum | F0-F6 | Fase corrente, vedi 4.4 |
| `terraformVersion` | int | — | Incrementato a ogni cambio di fase; usato per il catch-up dei chunk |
| `machineOutput` | transient | — | Contributo per tick degli impianti attivi, ricalcolato |

### 4.2 Valori derivati (ricalcolati, non salvati)

- **Effetto serra**: `greenhouse = k1 * log(1 + CO2_kPa) + k2 * log(1 + CH4_kPa * 25)`
- **Albedo**: diminuisce con `waterCoverage` e `vegetationCoverage`, aumenta con il ghiaccio superficiale → modificatore di temperatura
- **Temperatura di equilibrio**: `T_eq = T_base(corpo) + greenhouse - albedoPenalty + contributo impianti termici`. La temperatura reale tende a `T_eq` con inerzia (costante di tempo lunga, così il giocatore vede la transizione)
- **Tasso di perdita atmosferica**: `loss = lossBase(corpo) * (1 - magnetosphere/100) * (1 + max(0, (T - 0) / 200)) / gravity(corpo)`
  Pianeti piccoli e caldi senza magnetosfera perdono atmosfera rapidamente: è la ragione di gioco per cui la magnetosfera serve davvero
- **Radiazione superficiale**: `radiation = radBase(corpo) * (1 - magnetosphere/100) * (1 - min(1, pressure/100))` — si aggancia al sistema di radiazioni di Extra-Planets
- **Protezione dalla pressione non più necessaria**: vera se `pressure >= pressureSuitSafeKpa` (config, default **60 kPa**, cioè il minimo della banda di respirabilità). Quando è vera, il danno da pressione di Extra-Planets su quel corpo va annullato (questione aperta 10, risolta). Volutamente **separata** dalla respirabilità: su un pianeta a 70 kPa di sola CO₂ la tuta pressurizzata non serve più, la maschera sì
> **Verificato 2026-12-04 — il set di gas non mappa 1:1 su Galacticraft.** `EnumAtmosphericGas` di GC 4.0.7 contiene esattamente `NITROGEN`, `OXYGEN`, `CO2`, `WATER`, `METHANE`, `HYDROGEN`, `HELIUM`, `ARGON`. Mancano **`SO2`** (centrale per Venere) e **`TRACE`**. `GasType` va quindi definito come enum nostro, con una mappatura **parziale** verso `EnumAtmosphericGas` e due valori che non hanno controparte: `SO2` e `TRACE` esistono solo nel nostro modello e non vanno mai scritti nella `composition` di GC.

- **Respirabilità**: vera se `pressure` 60-120 kPa **e** `O2` parziale 16-30 kPa **e** `CO2` parziale < 1 kPa **e** `temperature` tra -20 e +50
- **Precipitazioni possibili**: `pressure > 55 kPa` **e** `0 < temperature < 45` **e** (`waterCoverage > 2` **o** `H2O` atmosferico > soglia)
- **Vegetazione sostenibile**: `pressure > 40 kPa` **e** `CO2 > 0.4 kPa` **e** `temperature` tra 0 e 45 **e** `waterCoverage > 4`

> **Verificato in gioco il 2026-12-05 (M3) — cinque formule di questa sezione sono state cambiate, e
> ciascuna perché misurata.** Le quattro variabili del modello sono retroazionate fra loro, quindi un
> coefficiente sbagliato non dà un numero sbagliato: dà un pianeta che si distrugge da solo in un modo
> che sul foglio non si vede. Tutte le modifiche sono in `PlanetSimulation`, con la misura che le ha
> imposte nel javadoc del metodo corrispondente.
>
> 1. **Temperatura: il modello è relativo allo stato F0, non assoluto.** `T_eq = T_base + greenhouse -
>    albedoPenalty` letto alla lettera fa esplodere Venere all'istante, perché i parametri spediti non
>    trattano `baseTemperature` come la temperatura senza effetto serra: Venere ha `baseTemperature = 460 °C`,
>    che **è già** la sua temperatura con effetto serra. Serra e albedo si applicano quindi come
>    **differenze rispetto allo stato iniziale del corpo**. Effetto collaterale desiderabile: un pianeta
>    intonso sta esattamente alla sua `baseTemperature` per costruzione, che è la regola di parità F0
>    seguita da M2.
> 2. **La sensibilità all'effetto serra è per corpo** (`greenhouseSensitivity` in `planets.json`, nuovo
>    campo, schema 2). Un `k1` globale è aritmeticamente impossibile: Venere parte da 8700 kPa di CO₂ e va
>    raffreddata di 440 °C, Marte parte da 0.6 kPa e va scaldata di 80, e passano entrambi per
>    `k * ln(1 + CO2)`. È anche la forma fisicamente onesta, perché il forcing scala con la costante solare
>    del corpo. Valori: Luna 1.6, Marte 1.0 (corpo di riferimento), Venere 2.3.
> 3. **La perdita atmosferica è una frazione, non un valore assoluto in kPa** (`atmosphericLossFraction`,
>    schema 3; il vecchio `atmosphericLossBase` è stato **rinominato** e non riscalato, perché è cambiato il
>    significato). Misurato: col valore assoluto spedito, Marte si spoglia di 40 kPa in tredici minuti reali
>    — più in fretta della costante di tempo della temperatura — quindi l'atmosfera iniettata sparisce prima
>    di aver scaldato qualcosa e il pianeta è immobile finché non esiste una magnetosfera. Come frazione la
>    perdita è un decadimento esponenziale: definisce una **pressione d'equilibrio** per ogni portata di
>    iniezione, invece di un muro. Inoltre **solo l'atmosfera aggiunta evapora**: ogni gas è protetto fino
>    alla sua pressione parziale iniziale, altrimenti un Marte intonso si spoglia della propria CO₂ nativa
>    in un quarto di minuto senza che nessuno l'abbia toccato.
> 4. **F6 richiede anche la respirabilità.** Le quattro clausole della sezione 4.3 non nominano né ossigeno
>    né temperatura: in prova un pianeta è passato **da F1 a F6** con 20 kPa di CO₂, un po' d'acqua e una
>    magnetosfera, e poiché F6 impone `irreversible` è rimasto **bloccato lì per sempre**, con la regressione
>    disattivata e l'etichetta "Stabile" su un mondo irrespirabile. F6 sta sopra F5 nella tabella 4.4, quindi
>    deve contenerne la condizione.
> 5. **La quarta clausola di F6 si misura sulla capacità del biosfera, non sul consumo netto di CO₂.**
>    "La produzione biologica di O₂ supera il tasso di perdita" letta come consumo netto diventa un'affermazione
>    sulla **scorta di carbonio rimasta**, che su ogni pianeta riuscito va a zero — la respirabilità impone
>    `CO2 < 1 kPa` — quindi il punto di non ritorno era raggiungibile solo in una finestra di pochi minuti ed
>    è stato mancato in una prova che pure arrivava a F5 con il 40% di vegetazione. Il carbonio **cicla**: una
>    foresta lo fissa e la sua decomposizione lo restituisce. La clausola chiede se la biosfera è grande
>    abbastanza da rimpiazzare ciò che sfugge, che è una proprietà della sua dimensione.

> **Due trappole del modello, chiuse, e la condizione che le tiene chiuse.** Entrambe sono state trovate
> facendo girare il modello, non ragionandoci sopra, ed entrambe erano il modello che distruggeva la propria
> condizione di successo.
>
> - **La pompa del carbonio non aveva equilibrio.** La vegetazione converte CO₂ in O₂ (sezione 4.3) e la
>   portava esattamente alla soglia sotto la quale la vegetazione muore, e poi la vegetazione moriva. Aggiunta
>   la **respirazione**: l'assorbimento netto si annulla linearmente avvicinandosi al minimo
>   (`biology.carbonDioxideTaperKpa`). E `vegetation.minCarbonDioxide` è scesa da 0.4 a **0.03 kPa**, perché
>   0.4 è dieci volte la CO₂ terrestre reale (0.042 kPa): con la respirabilità che la tappa a 1 kPa, il
>   corridoio in cui una pianta vive in aria respirabile era largo mezzo kilopascal.
> - **La retroazione del ghiaccio era in fuga.** Il guadagno dell'anello è
>   `iceAlbedoRise * albedoTemperatureSensitivity / (iceFreeTemperature - iceFullyFrozenTemperature)`.
>   Con la banda -10/+5 implicita nella specifica vale **1.87**: sopra 1 il pianeta è **bistabile**, ha un ramo
>   ghiacciato e uno temperato e niente in mezzo, e un Marte respirabile due gradi sopra il punto di
>   ribaltamento è crollato a -29 °C nel momento in cui la vegetazione gli ha convertito la CO₂ che lo teneva
>   su. Allargata la banda a **-40/+5**: guadagno 0.62, retroazione ancora fortemente autoacceleratoria (28 °C
>   di escursione) ma non più un precipizio. **TerraForge calcola questo guadagno all'avvio e avvisa se è ≥ 1**,
>   perché la bistabilità è una cosa legittima da volere e sovrascrivere di nascosto un valore scritto
>   dall'autore sarebbe peggio che dirgli cosa farà.

> **Verificato sulla Luna il 2026-12-05 — un terzo difetto e un vincolo strutturale.**
>
> - **Il taper della CO₂ non bastava: la pompa atterrava esattamente sulla soglia letale.**
>   `carbonUptake` usava `vegetation.minCarbonDioxide` come proprio pavimento, quindi tendeva
>   asintoticamente **al valore preciso** in cui `isVegetationSustainable()` diventa falsa (il test è
>   `co2 > minimo`, stretto). Il taper rallenta l'avvicinamento ma non sposta l'asintoto, e in virgola
>   mobile il valore ci atterra sopra: misurato `co2=0.030` contro un minimo di 0.03, dopo il quale la
>   vegetazione è passata da 57.45% a zero in quattro avanzate. Marte era sopravvissuto ai test
>   precedenti **solo per caso**: con acqua al 20% il suo tetto di vegetazione è 40%, la pompa è più
>   debole e la CO₂ si era fermata a 0.334. Con acqua al 30% il tetto sale a 60% e il difetto si
>   manifesta anche lì. Aggiunta `biology.carbonDioxideReserveKpa` (default **0.10 kPa**): la pompa si
>   ferma a `minimo + riserva`, quindi una biosfera matura si assesta a 0.116 kPa e **resta viva**.
>   Questa è la terza volta che il modello ha trovato un modo di distruggere la propria condizione di
>   successo, e come le altre due non si vedeva sulla carta.
> - **Sulla Luna il calore non può venire dalla CO₂.** Il corpo parte da -120 °C e ne serve +130. La
>   respirabilità tappa la CO₂ a 1 kPa, quindi il massimo che la CO₂ può valere è
>   `1.6 * 23 * ln(2)` ≈ **25 °C**: tutto il resto deve venire dal metano. Misurato: a regime la Luna
>   tiene 10.67 °C con `ch4=3.797` su 69.482 kPa, cioè **il 5.5% dell'atmosfera** — sopra il limite
>   inferiore di esplosività reale del metano in aria (5%) e in presenza di 20 kPa di ossigeno. È la
>   conseguenza onesta di `greenhouseMethaneCoefficient = 12`. **Portato a 18 il 2026-12-05, su
>   decisione dell'autore**, e le tre dosi ricalibrate di conseguenza: Marte 1.0 → **0.4**, Venere
>   0.1 → **0.05**, Luna 5.0 → **1.1**. Tutti e tre restano terraformabili fino a F6 e il metano a
>   regime scende sotto il punto di guardia: Luna `ch4=0.833` su 66.397 kPa (**1.25%** contro 5.5%),
>   Marte `ch4=0.346` su 72.344 (0.48% contro 1.3%), Venere `ch4=0.050` su 80.228 (0.06%).
>   **Il cambio non sposta F0**, perché la serra è calcolata come differenza rispetto a F0: parità
>   riverificata a -120.00 / -60.00 / 460.00 °C con `greenhouse +0.00` e perdita nulla. Il prezzo è
>   che il metano è ora un comando più nervoso, cosa che il Gas Injector di M4 deve rispettare.
> - **Vincolo strutturale: la Luna non è terraformabile senza una magnetosfera tenuta in piedi.**
>   `magnetosphereDecayPerStep = 0.002` significa 0.12 punti al minuto, cioè un campo al 95% svanito in
>   ~13 ore di gioco. Su Marte e Venere è tollerabile; sulla Luna no. Con una sola `advance 15000` il
>   campo scende 95 → 66.5, la perdita passa da 0.00025 a 0.00120 kPa/passo (**4.8×**), ogni avanzata si
>   mangia un quarto dell'atmosfera **metano compreso**, e il pianeta entra in spirale di congelamento:
>   misurato -10.96 °C di massimo, poi sotto i -40 °C dove `iceFraction` torna a 100% e l'albedo chiude
>   l'anello. Tenendo il campo fermo — come farebbe una macchina acceso — la perdita resta a 0.00031
>   kPa/passo e la Luna arriva a F6 senza difficoltà. **Conseguenza per M4**: sulla Luna il Magnetic
>   Field Generator non è una macchina fra le altre ma il prerequisito di tutto il resto, e deve poter
>   funzionare senza presidio. È anche una buona proprietà di design: è il corpo che dimostra perché le
>   macchine servono.

> **Il controllo di parità F0 ha trovato un quarto difetto, il 2026-12-05: la tuta a pressione era un
> pavimento e non una banda.** `pressureSuitUnnecessary` era `pressione >= pressureSuitSafeKpa`, e
> `9000 >= 60` è vero: su una **Venere intonsa** TerraForge annullava il danno da pressione di
> Extra-Planets, dove il pericolo non è troppa poca pressione ma troppa. Una violazione della parità
> F0 nascosta in piena vista — l'ha stampata `derived` con `suit NOT needed at 9000.000 kPa`, che è
> esattamente la ragione per cui quel comando esiste. Aggiunta
> `breathability.pressureSuitMaxKpa` (default **200 kPa**, ben sopra `maxPressure` perché la tuta
> resti inutile su tutta la banda respirabile), e la riga di `derived` ora stampa la banda e non la
> sola soglia. Verificato: Venere intonsa dice `suit needed at 9000.000 kPa (safe band 60.0 to
> 200.0)` e la radiazione resta a `x1.00`, cioè parità esatta su entrambi i pericoli.

> **Trappola operativa, non di codice: cambiare un default `@Config` non cambia un file di config esistente.**
> Forge legge il file e non sovrascrive mai un valore già presente; riscrive solo i commenti. Durante M3 due
> misure sono state sprecate su un `general.cfg` che conteneva ancora i vecchi default mentre il commento
> accanto descriveva i nuovi — lo stesso inciampo di `gasPresenceKpa` in M2. Dopo ogni cambio di default, in
> sviluppo il file va cancellato e rigenerato. Da tenere presente in M8, quando i default cambieranno in massa:
> per i giocatori che aggiornano, nessun valore nuovo arriverà da solo.

### 4.3 Retroazioni biologiche

Quando la vegetazione è sostenibile, cresce verso un massimo determinato da acqua e clima. La vegetazione consuma `CO2` e produce `O2` in proporzione a `vegetationCoverage`. Questa è la pompa che porta il pianeta alla respirabilità **senza** impianti: è il meccanismo che rende possibile il punto di non ritorno.

**Punto di non ritorno** (`phase = F6`, `irreversible = true`): raggiunto quando
`vegetationCoverage >= 25` **e** `waterCoverage >= 15` **e** `magnetosphere >= 40` **e** la produzione biologica di O₂ supera il tasso di perdita atmosferica.
Da quel momento la regressione è disattivata e gli impianti possono essere spenti.

### 4.4 Fasi

| Fase | Nome | Condizione d'ingresso | Effetti visibili e di gioco |
|---|---|---|---|
| F0 | Sterile | stato iniziale | Come il pianeta base di GC/EP |
| F1 | Pressurizzazione | `pressure > 10 kPa` | Nebbia leggera, cielo che inizia a schiarire, l'acqua piazzata non evapora più istantaneamente |
| F2 | Riscaldamento | `temperature > -20 °C` | Ghiaccio stabile in superficie, suono del vento, requisiti di armatura termica attenuati |
| F3 | Idrosfera | precipitazioni possibili | Nuvole, pioggia, i bacini iniziano a riempirsi, `waterCoverage` cresce |
| F4 | Biosfera | vegetazione sostenibile | Conversione del suolo, erba e alberi si diffondono, O₂ sale |
| F5 | Respirabile | condizione di respirabilità | Casco non più necessario, cielo azzurro, stelle sbiadite di giorno |
| F6 | Stabile | punto di non ritorno | Nessuna regressione, aurore ai poli se magnetosfera alta |

Le fasi sono **monotone crescenti** come `terraformVersion`, ma lo stato può regredire di fase (F5 → F4) prima di F6.

### 4.5 Cadenza di aggiornamento

Il tick di simulazione gira **ogni 20 tick** (1 s) per dimensione caricata, non ogni tick. Nessuna scansione del mondo in questa fase: solo matematica sullo stato.

---

## 5. Parametri iniziali dei corpi celesti

Valori di partenza da esporre in **file di configurazione esterno** (JSON in `config/`), così da aggiungere pianeti senza ricompilare. Quelli sotto sono proposte da bilanciare in gioco.

| Corpo | pressure | gas dominanti | temp | gravity | magnet. | core | difficoltà |
|---|---|---|---|---|---|---|---|
| **Luna** | ~0 kPa | — | -120 °C | 0.17 | 0 | 5 | Media: niente da cui partire, gravità bassa → perdita atmosferica alta, serve molta magnetosfera |
| **Marte** | 0.6 kPa | CO₂ | -60 °C | 0.38 | 0 | 15 | Facile: c'è già CO₂ per l'effetto serra e ghiaccio d'acqua nel sottosuolo |
| **Venere** | 9000 kPa (saturato) | CO₂, SO₂ | +460 °C | 0.90 | 0 | 60 | Difficile: il problema è **rimuovere** atmosfera e calore, non aggiungerli. Gli scrubber diventano la macchina principale |

> Venere inverte il gameplay: rende utile il ramo "assorbimento gas" delle macchine. Va mantenuto come contrasto progettuale. Per evitare numeri ingestibili, la pressione può essere rappresentata in scala logaritmica nell'interfaccia.

---

## 6. Macchine e multiblocchi

**Regola generale**: ogni funzione ha una **macchina singola** (blocco con GUI, bassa portata, costo energetico per unità alto) e una **versione multiblocco** (struttura grande, portata 4-8×, efficienza energetica molto migliore). Il multiblocco non è obbligatorio ma è l'unico modo realistico di terraformare un pianeta nelle 20-40 ore previste.

| # | Macchina singola | Multiblocco | Funzione |
|---|---|---|---|
| 1 | **Gas Injector** | **Atmospheric Injection Array** | Immette un gas in atmosfera consumando taniche di gas (importate da altri pianeti) o il prodotto del fusore di blocchi. Il giocatore seleziona il gas nella GUI |
| 2 | **Atmospheric Scrubber** | **Scrubber Tower** | Rimuove un gas dall'atmosfera, restituendolo in taniche. Essenziale su Venere |
| 3 | **Magnetic Field Generator** | **Planetary Dynamo Ring** | Alza `magnetosphere` finché alimentato. Il multiblocco è una grande struttura ad anello, molto esosa di energia |
| 4 | **Core Stimulator** | **Deep Core Resonator** | Alza `coreActivity`, che a sua volta sostiene la magnetosfera a costo energetico ridotto. Richiede costruzione in profondità (sotto una certa `y`) |
| 5 | **Thermal Regulator** | **Climate Control Complex** | Riscalda o raffredda direttamente. Costoso: va usato come correzione fine, non come motore principale (il motore è l'effetto serra) |
| 6 | **Ice Sublimator** | **Hydrosphere Vaporizer** | Converte blocchi di ghiaccio/acqua in `H2O` atmosferico → umidità e precipitazioni |
| 7 | **Block Fusion Unit** | **Mass Conversion Plant** | Scompone blocchi in gas: ghiaccio → H₂O/O₂, regolite → O₂ + scorie, sabbia, netherrack ecc. È la fonte "autarchica" di gas, alternativa all'importazione |
| 8 | — | **Comet Deflector Array** | Solo multiblocco. Chiama l'impatto di un asteroide ghiacciato: iniezione massiccia e istantanea di acqua e calore, con cratere e danni nell'area. Lungo cooldown, costo enorme |
| 9 | **Biosphere Seeder** | **Terraforming Nursery** | Converte il suolo (regolite → terra → erba) e semina vegetazione nel raggio d'azione; una volta in F4 la diffusione continua da sola |
| 10 | **Planetary Monitoring Station** | — | Legge e mostra tutte le statistiche del pianeta; alimenta l'HUD e lo scanner portatile |

### 6.1 Requisiti comuni alle macchine

- Accettano **gJ di Galacticraft**, **Forge Energy** (`CapabilityEnergy`), **EU di IC2 experimental** e **MJ di BuildCraft**

> **Verificato 2026-12-05 su `galacticraft-legacy-564236-6364107.jar` — non serve scrivere nessuna
> integrazione energetica.** Basta che i TileEntity delle macchine estendano
> `micdoodle8.mods.galacticraft.core.energy.tile.TileBaseElectricBlockWithInventory`
> (→ `TileBaseElectricBlock` → `TileBaseUniversalElectrical` → `EnergyStorageTile`). Lettura diretta della
> tabella delle interfacce del class file di `TileBaseUniversalElectrical`: dichiara già
> `ic2.api.energy.tile.IEnergySink`, `ic2.api.energy.tile.IEnergyAcceptor`, `buildcraft.api.mj.IMjReceiver`,
> `mekanism.api.energy.IStrictEnergyOutputter` e `mekanism.api.energy.IStrictEnergyAcceptor`, e implementa
> Forge Energy con `receiveEnergy`/`canConnectEnergy` più `hasCapability`/`getCapability`. Ereditando, le
> macchine di TerraForge accettano tutte queste correnti **senza una riga di codice**.
>
> Il meccanismo di opzionalità è di Galacticraft, non nostro: la classe porta
> `@net.minecraftforge.fml.common.Optional.InterfaceList`, con `modid` esatti `ic2`, `buildcraftenergy` e
> `mekanism`, e il `ModAPITransformer` di FML **rimuove** quelle interfacce al caricamento quando la mod
> corrispondente non c'è. Da qui due conseguenze vincolanti per noi:
> 1. **Il `build.gradle` di TerraForge non deve dichiarare né IC2 né BuildCraft**, nemmeno come API di sola
>    compilazione, e il codice non deve mai nominare un tipo `ic2.*` o `buildcraft.*`. Non servono guardie
>    `@Optional` nostre: non essendoci riferimenti, non c'è nulla da proteggere. Se un domani servisse toccare
>    quelle API direttamente, allora sì servirebbero `@Optional.Method` e la dipendenza `compileOnly`.
> 2. Le macchine **non vanno dichiarate in `@Mod(dependencies = ...)`** rispetto a IC2 e BuildCraft, perché
>    non sono dipendenze di TerraForge: la relazione è fra loro e Galacticraft.
>
> I **rapporti di conversione non sono nostri**: `EnergyConfigHandler` di Galacticraft espone già
> `IC2_RATIO`, `BC8_INTERNAL_RATIO`/`BC3_RATIO`, `RF_RATIO`, `MEKANISM_RATIO` più gli interruttori
> `disableIC2Input`/`disableIC2Output`, `disableBuildCraftInput`/`disableBuildCraftOutput`,
> `disableFEInput`/`disableFEOutput` e i corrispondenti RF e Mekanism, tutti nel file di config di GC.
> TerraForge **non deve duplicarli**: un secondo rapporto di conversione nella nostra config è una seconda
> copia della stessa verità, e il giocatore che cambia quello di GC si ritroverebbe le nostre macchine a
> convertire in modo diverso da tutte le altre dello stack. Per lo stesso motivo le GUI mostrano l'energia
> con `EnergyDisplayHelper` (`getEnergyDisplayIC2`, `getEnergyDisplayBC`, `getEnergyDisplayRF`,
> `getEnergyDisplayMek`), che rispetta l'unità scelta dal giocatore nella config di GC.
>
> Dettagli da ricordare quando si scriveranno le macchine (M4): `getSinkTier()` della classe base ritorna
> **3** (alta tensione IC2, 2048 EU/t) e va sovrascritto se una macchina deve accettarne una diversa;
> l'iscrizione alla rete energetica di IC2 è già gestita dalla base in `initiate()`/`initIC()` e
> `onChunkUnload()`/`invalidate()`, quindi non va rifatta; `powerHandlerBC` e `IC2surplusInGJ` sono campi
> della base e non vanno toccati.
- Hanno un **raggio d'azione** nelle fasi locali (prima dell'effetto planetario); il raggio è mostrato in GUI
- Il loro contributo allo stato planetario è registrato in un **registro degli impianti attivi** per dimensione, aggiornato su `onLoad`/`invalidate` del TileEntity, mai ricostruito scansionando il mondo
- Se un impianto si scarica o viene smontato, il suo contributo va rimosso **subito** (altrimenti il pianeta continua a migliorare a vuoto)
- GUI con: valore corrente del pianeta, contributo di questa macchina, consumo energetico, tempo stimato alla prossima soglia

### 6.2 Taniche di gas

Serve un item **canister di gas** con il tipo di gas e la quantità in NBT, riempibile dallo Scrubber e dal Block Fusion Unit, svuotabile nel Gas Injector. Verificare se conviene estendere il sistema di canister già presente in Galacticraft invece di crearne uno nuovo.

---

## 7. Integrazione con Galacticraft ed Extra-Planets

Questa è la parte **tecnicamente più rischiosa** del progetto. Va affrontata all'inizio, come milestone a sé: se non si riesce a rendere dinamica la respirabilità, l'intero concetto non funziona.

### 7.1 Punti d'aggancio da verificare nel sorgente

> **Stato: verificato il 2026-12-04** sui jar deobfuscati (GC Legacy 4.0.7, EP 0.8.0, mapping `stable_39`), compilando una classe di prova contro l'API reale. I nomi sotto sono confermati; tre voci della stesura originale erano sbagliate e sono corrette qui.

- `micdoodle8.mods.galacticraft.api.world.IGalacticraftWorldProvider` — l'interfaccia che espone `getCelestialBody()`. La classe base è `micdoodle8.mods.galacticraft.api.prefab.world.gen.WorldProviderSpace`. **`WorldProviderRealisticSpace` non esiste in GC**: è di Extra-Planets, in `com.mjr.extraplanets.api.prefabs.world`
- `micdoodle8.mods.galacticraft.api.galaxies.CelestialBody` — campo `atmosphere` **public**, più setter **public** `setAtmosphere(AtmosphereInfo)`
- `micdoodle8.mods.galacticraft.api.world.AtmosphereInfo` — i sei campi di stato sono `private final`, ma hanno tutti un accessor pubblico: `isBreathable()`, `hasPrecipitation()`, `isCorrosive()`, `thermalLevel()`, `windLevel()`, `relativeDensity()`, più `isGasPresent(EnumAtmosphericGas)` e `hasNoGases()`. Costruttore pubblico: `AtmosphereInfo(Boolean isBreathable, boolean hasPrecipitation, boolean isCorrosive, float thermalLevel, float windLevel, float density)` — nota che `isBreathable` è un `Boolean` **nullable**. Il campo `composition` è un `ArrayList<EnumAtmosphericGas>` **public e mutabile**. Non esiste alcun campo "moltiplicatore solare" su questo oggetto
- **`IAtmosphericGas` non esiste.** Il tipo corretto è `micdoodle8.mods.galacticraft.api.world.EnumAtmosphericGas` (vedi la nota in 4.1 sul set di gas)
- `micdoodle8.mods.galacticraft.core.util.OxygenUtil` — confermato, per il percorso del danno da soffocamento
- `WorldProvider#canSnowAt`, `#isRainingAt`, il controllo delle precipitazioni per dimensione
- Il sistema di **radiazione e armature termiche di Extra-Planets**: `com.mjr.extraplanets.api.world.ISolarRadiationWorld` e `com.mjr.extraplanets.api.item.IRadiationSuit`, da scalare su `radiation` e `temperature` calcolati


> **Verificato il 2026-12-04 (M2) — la mappa completa da `AtmosphereInfo` al gioco.** Letta dal bytecode di
> `WorldProviderSpace`, che è la classe base usata da Luna, Marte e Venere. **Ogni** metodo rilegge il campo a
> ogni chiamata e non mette nulla in cache, quindi sostituire l'oggetto ha effetto dal tick successivo:
>
> | Metodo del provider | Legge | Effetto di gioco |
> |---|---|---|
> | `hasBreathableAtmosphere()` | `isBreathable()` | **soffocamento e casco** (`GCPlayerHandler.checkOxygen`, per tick) |
> | `hasNoAtmosphere()` | `hasNoGases()` → `composition` vuota | apertura dei paracadute (le tre classi `EntityTierNRocket`) |
> | `shouldDisablePrecipitation()` | `!hasPrecipitation()` | pioggia e neve abilitate |
> | `shouldCorrodeArmor()` | `isCorrosive()` | corrosione dell'armatura |
> | `getThermalLevelModifier()` | `thermalLevel()` | danno da temperatura; `checkThermalStatus` somma i 4 slot `IItemThermal`, divide per 4 e prende il valore assoluto |
> | `getWindLevel()` | `windLevel()` | solo estetico: animazione delle bandiere (`ModelFlag`) |
> | `getSoundVolReductionAmount()` | `relativeDensity()` | 20.0 se ≤ 0, poi 1.0, poi 0.2 sopra 5 |
> | `getMeteorFrequency()` | `relativeDensity()` | 5.0 se ≤ 0 (piogge frequenti), altrimenti 100.0 |
> | `isGasPresent(gas)` | `composition` | un Oxygen Collector di GC funziona se `OXYGEN` è presente |
>
> **Valori con cui i tre corpi vengono spediti** — `AtmosphereInfo(breathable, precipitation, corrosive, thermal, wind, density)`:
> Luna `(false, false, false, 0.0, 0.0, 0.0)`, Marte `(false, false, false, -1.0, 0.3, 0.1)`, Venere `(false, true, true, 5.0, 0.3, 54.0)`.
> **Composizione dei gas**: i corpi la ricevono tramite `CelestialBody.atmosphereComponent(EnumAtmosphericGas)`,
> un metodo builder — **non** toccando la lista `composition`, quindi cercare mutazioni della lista non li trova.
> Luna: nessun gas (`hasNoAtmosphere()` vero, i paracadute non si aprono). Marte: `[CO2, ARGON, NITROGEN]`.
> Venere: `[CO2, NITROGEN]`. Di conseguenza `initialGases` in `planets.json` deve coprire almeno quei gas, anche
> solo in traccia, altrimenti prendendo noi il controllo dell'atmosfera quei gas scompaiono: `AtmosphereApplier`
> emette un warning all'avvio se la configurazione di un corpo è più povera di quella che GC gli assegna.
>
> **Due limiti da tenere presenti:**
> 1. `WorldProviderVenus` **sovrascrive** `shouldDisablePrecipitation()` con un `return false` fisso e implementa
>    `IWeatherProvider` con il proprio sistema di pioggia acida. Su Venere il nostro `hasPrecipitation` non ha
>    alcun effetto: va affrontato in M6, non con l'oggetto atmosfera.
> 2. `WorldProviderMoon` e `WorldProviderMars` non sovrascrivono **nessuno** di quei metodi, quindi su Luna e
>    Marte il controllo è totale.
>
> `AtmosphereInfo.isBreathable()` è null-safe: se il campo `Boolean` è `null` ricade su "ossigeno presente e CO₂
> assente". Noi passiamo sempre un valore esplicito, perché quella ricaduta dichiarerebbe irrespirabile un pianeta
> con 0.6 kPa di CO₂ per quanto buona sia il resto dell'aria, mentre la sezione 4.2 impone un tetto, non un divieto.

### 7.2 Strategia

1. Prima tentare con **eventi Forge, override del WorldProvider e API pubbliche**
2. Dove l'informazione è statica per corpo celeste, **mutare a runtime** l'oggetto atmosfera del `CelestialBody` in base al `PlanetState` — attenzione: è uno stato condiviso, va aggiornato **sia su server sia su client**, altrimenti il giocatore vede un pianeta respirabile e muore comunque (o viceversa)
3. **Mixin** dove i punti 1 e 2 non bastano. Ogni mixin va: isolato in un package dedicato, documentato con il motivo, e protetto da controlli di versione di GC in modo da fallire con un messaggio chiaro invece di crashare

> **Verificato 2026-12-04: il punto 2 basta, e il rischio di questa sezione è molto minore del previsto.** Poiché `CelestialBody.atmosphere` è public e `setAtmosphere(...)` è un setter public, la respirabilità dinamica si ottiene **costruendo un `AtmosphereInfo` nuovo dal `PlanetState` e sostituendo l'oggetto intero**. I campi `private final` non sono un ostacolo: non si modificano, si rimpiazza l'istanza. Questa strada è stata compilata con successo contro l'API reale e **non richiede né access transformer né mixin**. `use_mixins` resta quindi `false` in `gradle.properties` fino a che qualcosa lo imponga davvero. Resta valido e non verificato l'avvertimento sulla sincronizzazione client/server: l'oggetto è condiviso e va aggiornato su entrambi i lati.

> **Verificato il 2026-12-04 — radiazione e pressione di Extra-Planets sono un sistema a sé, che l'atmosfera di GC
> non tocca.** `MainHandlerServer.runChecks` è una catena di `instanceof` cablata sul provider:
> `WorldProviderRealisticSpace` (pianeti EP) usa `getPressureLevel()` e `getSolarRadiationLevel()`; per i pianeti GC
> ci sono rami espliciti per `WorldProviderMoon`, `WorldProviderMars`, `WorldProviderVenus`,
> `WorldProviderAsteroids` e `WorldProviderSpaceStation`, e un ramo finale a HashMap per gli altri addon.
> `checkRadiation(event, player, int livello, List<String> armature)` e `checkPressure(...)` richiedono una tuta EP
> valida da `Config.SPACE_SUIT_SUPPORTED_ARMOUR`. **Nessun punto di quel percorso legge `CelestialBody.atmosphere`**,
> quindi terraformare un pianeta non può da solo fermare quei danni: è il confine di M2, non un difetto.
>
> Per M4 le due leve sono molto diverse:
> - **Radiazione: pilotabile.** `Config.MARS_RADIATION_AMOUNT` e simili sono `public static int`, letti a ogni tick,
>   quindi si scrivono dalla simulazione come si fa con l'atmosfera (`radiation` della sezione 4.2). Attenzione: sono
>   campi di una config Forge, e un `ConfigChangedEvent` di EP li riscriverebbe — va riapplicato dopo il sync.
> - **Pressione: non configurabile.** Il livello passato a `checkPressure` per i pianeti GC è un **letterale nel
>   bytecode** (`bipush 90` per Marte, `100` per Venere), non un campo di config. Le uniche leve dichiarate sono i
>   booleani globali `Config.GC_PRESSURE` e `Config.PRESSURE`, che valgono per tutti i pianeti GC insieme.
>   La strada pulita non è toccarli né scrivere un mixin, ma **annullare il danno con un evento Forge**: EP infligge
>   il danno con `attackEntityFrom(DamageSourceEP.pressure, ...)`, quindi un handler su `LivingAttackEvent` può
>   cancellarlo per quel solo corpo quando il `PlanetState` dice che la pressione è sufficiente. Lo stesso approccio
>   vale per `DamageSourceEP.radiation` se si preferisce annullare invece di pilotare la config.

### 7.3 Compatibilità

- La bolla d'ossigeno locale di Galacticraft deve continuare a funzionare e a **sommarsi** all'atmosfera planetaria, non entrare in conflitto
- Il Terraformer originale di Galacticraft va lasciato funzionante; se possibile, farne un contributore minore al nuovo sistema

---

## 8. Trasformazione del mondo già generato

Il mondo è già generato: biomi, blocchi e acqua devono essere riscritti **retroattivamente**. Questo è il punto dove si rischia di distruggere le prestazioni.

### 8.1 Architettura obbligatoria

- **Coda persistente di lavoro** per dimensione (`TerraformTaskQueue`), salvata su disco e limitata nella dimensione
- Ogni chunk salva nei propri dati una `terraformVersion`. Quando un chunk viene caricato, se la sua versione è inferiore a quella del pianeta, viene **accodato** per il catch-up. Niente scansioni globali
- **Budget per tick** configurabile (es. default 512 operazioni su blocchi per tick per dimensione). Mai superarlo
- Le modifiche ai blocchi usano flag che **evitano gli aggiornamenti a cascata** (`2 | 16`), con relight e reinvio del chunk ai soli giocatori che lo stanno osservando

### 8.2 Biomi

I biomi di 1.12.2 sono un `byte[]` dentro il `Chunk`, deciso alla generazione. Per cambiarli: riscrivere l'array dei biomi del chunk, marcare il chunk come sporco e **reinviare il pacchetto di chunk** ai client che lo tracciano. Attenzione al limite di 256 ID bioma e alla necessità di registrare biomi "terraformati" propri della mod (es. `Mars Plains`, `Lunar Tundra`).

### 8.3 Acqua

- Livello del mare per pianeta, configurabile (es. `y = 48`)
- Riempimento tramite **flood fill per chunk** dei blocchi d'aria sotto il livello del mare, connessi a un bacino
- **Mai usare il flusso idrico vanilla** per allagare: l'acqua va piazzata come sorgente statica, senza tick di fluido. Il flusso vanilla su scala planetaria blocca il server
- `waterCoverage` cresce in base al volume effettivamente piazzato, non arbitrariamente
- Gli impatti di comete producono un cratere più un'iniezione locale di ghiaccio/acqua

### 8.4 Vegetazione

- Catena di conversione del suolo: regolite / terreno lunare GC → terra → erba
- Diffusione tramite handler sui **random tick** dei chunk caricati, con probabilità proporzionale allo scarto tra `vegetationCoverage` attuale e obiettivo
- Alberi piazzati sporadicamente con i generatori vanilla, con densità legata al bioma terraformato
- Nessuno spawn di fauna (fuori ambito)

---

## 9. Resa visiva e feedback

Requisito confermato: **molto spinta**.

- **Cielo**: `IRenderHandler` personalizzato per i pianeti supportati, che interpola tra il cielo di GC (nero, stelle piene) e un cielo atmosferico, in funzione di `pressure` e `phase`. Le stelle sbiadiscono di giorno dalla F5
- **Nebbia**: `EntityViewRenderEvent.FogColors` e `FogDensity`, legati a pressione e composizione (Venere giallastro, Marte rosato, pianeta terraformato azzurro)
- **Nuvole**: comparsa dalla F3
- **Precipitazioni**: pioggia/neve secondo temperatura, da F3
- **Aurore**: particelle/effetto visibile alle alte latitudini quando `magnetosphere > 50`
- **HUD**: barra o pannello compatto con pressione, O₂, temperatura, fase; richiede uno **scanner portatile** o una Monitoring Station nelle vicinanze — non deve essere sempre a schermo
- **Suoni ambientali**: vento che compare con la pressione
- **Notifiche di soglia**: messaggio in chat o toast al cambio di fase, con nome della fase

Tutto il rendering legge **esclusivamente** una copia client-side dello stato planetario (sezione 10). Nessun accesso a dati server dal codice client.

---

## 10. Multiplayer e sincronizzazione

Requisito: server-ready dall'inizio.

- `PlanetState` è **autoritativo sul server**
- Una copia ridotta e sola lettura è mantenuta sul client, aggiornata da pacchetti al: login, cambio di dimensione, cambio di fase, e periodicamente (max ogni 20 tick, solo se lo stato è cambiato oltre una soglia minima)
- Il canale di rete è un `SimpleNetworkWrapper` dedicato
- Le GUI delle macchine sincronizzano i propri dati con il consueto meccanismo dei `Container`, non con pacchetti ad hoc
- Nessun blocco del thread del server: le code di lavoro restano sul thread principale ma rispettano il budget per tick
- Comandi lato server per amministrazione e test: lettura dello stato, impostazione di una variabile, salto a una fase, svuotamento della coda. Soggetti a livello di permesso

---

## 11. Persistenza

- `PlanetState` → `WorldSavedData` sul per-world storage della dimensione
- `TerraformTaskQueue` → salvata con lo stesso meccanismo, con dimensione massima e politica di scarto documentata
- `terraformVersion` per chunk → dati di chunk della mod
- **Versioning dei dati**: ogni struttura salvata porta un numero di versione dello schema, con percorso di migrazione. Il mondo di prova dell'autore non va perso a ogni cambio di formato

---

## 12. Prestazioni e vincoli

- Tick di simulazione: 1/secondo per dimensione caricata
- Budget operazioni blocchi: configurabile, default prudente
- Nessuna iterazione su tutti i chunk caricati nel tick di simulazione
- Nessuna allocazione significativa nei percorsi di rendering per frame
- Il registro degli impianti attivi è mantenuto a eventi, mai ricostruito con scansioni
- Hardware di riferimento per i test: PC desktop di fascia media, 32 GB di RAM. Il server deve restare utilizzabile anche con più pianeti in terraforming contemporaneo

---

## 13. Struttura del progetto (proposta)

```
src/main/java/<package>/
  TerraformingMod.java          # @Mod, proxy, cicli di init
  config/                       # @Config + caricamento JSON dei corpi celesti
  planet/
    PlanetState.java            # stato + serializzazione NBT
    PlanetSimulation.java       # tick di simulazione, formule, fasi
    PlanetRegistry.java         # parametri per corpo celeste
    GasType.java
  machine/
    block/ tile/ container/ gui/
    multiblock/                 # rilevamento e validazione strutture
  world/
    TerraformTaskQueue.java
    BiomeTransformer.java
    WaterFiller.java
    VegetationSpreader.java
  compat/
    galacticraft/               # aggancio GC, mutazione atmosfera
    extraplanets/               # radiazione, armature termiche
    mixin/                      # mixin isolati e documentati
  network/
  client/
    render/ sky/ hud/
  command/
src/main/resources/
  assets/<modid>/lang/en_us.lang, it_it.lang
  mcmod.info, mixins.<modid>.json
```

---

## 14. Roadmap a milestone

| M | Obiettivo | Criterio di completamento |
|---|---|---|
| **M0** | Setup | ~~Workspace **RetroFuturaGradle 2.0.3** funzionante con GC ed EP come dipendenze, mod vuota che si carica in gioco~~ — **completata il 2026-12-04**: `./gradlew build` produce `terraforge-1.0.0.jar`, e un server dedicato avvia con 11 mod caricate e `[TerraForge]: TerraForge 1.0.0 loading` nel log. (La stesura originale diceva "ForgeGradle 2.3", in contraddizione con la sezione 3.) |
| **M1** | Stato planetario | ~~`PlanetState` persistente per Luna/Marte/Venere, comandi di lettura e modifica, sincronizzazione client. Nessuna macchina~~ — **completata il 2026-12-04.** Verificato su server dedicato: stato persistente nel per-world storage (riletto identico dopo riavvio del processo), 9 sottocomandi `/terraforge`, transizioni di fase F0→F5, regressione F5→F2 e blocco della regressione a F6. Parametri dei corpi in `config/terraforge/planets.json`. Il pannello sulla mappa celeste è **verificato a runtime il 2026-12-04**: si vede e si aggiorna dinamicamente su Marte, Venere e Luna, e non appare sui corpi non terraformabili. Nota tecnica: la prima versione disegnava ma era invisibile, perché la mappa celeste imposta la propria proiezione e il proprio depth state con chiamate `GL11` grezze, lasciando sfasata la cache che `GlStateManager` tiene dello stato del driver — una chiamata `GlStateManager` che dovrebbe correggere qualcosa viene inghiottita come no-op. Il pannello ora ricostruisce la proiezione delle GUI con `entityRenderer.setupOverlayRendering()` e imposta ogni stato due volte, grezzo e via `GlStateManager`. Vale per qualsiasi overlay futuro disegnato sopra una GUI di Galacticraft. |
| **M2** | Respirabilità dinamica | ~~**La milestone critica.** Impostando O₂ e pressione via comando, il giocatore può togliersi il casco su Marte e soffoca se li si riporta a zero~~ — **implementata il 2026-12-04, verificata a livello di API su server dedicato; resta da confermare in gioco con un giocatore in sopravvivenza.** `AtmosphereApplier` costruisce un `AtmosphereInfo` nuovo dal `PlanetState` e lo sostituisce sul `CelestialBody`: ogni tick sul server, e dall'handler di `PacketPlanetStates` sul client, che su server dedicato ha copie proprie di quegli oggetti statici. Gli oggetti originali vengono ripristinati allo stop del server e alla disconnessione del client, perché sono singleton statici che sopravvivono al mondo. **Parità a F0 verificata**: su Luna identica su ogni campo; su Marte e Venere `thermalLevel`, `windLevel`, `isCorrosive`, `isBreathable` e l'insieme dei gas coincidono esattamente con quelli spediti da GC. La `relativeDensity` differisce nel numero (Marte 0.0062 contro 0.1, Venere 88.82 contro 54) ma GC la confronta solo con le soglie 0 e 5, e ogni corpo ricade nello stesso intervallo, quindi il comportamento è identico. **Dinamica verificata**: su Marte con O₂ 21 kPa, N₂ 58 kPa e 12 °C la respirabilità passa a vera e GC concorda, il `thermalLevel` scende da -1.00 a 0.00 (armatura termica non più necessaria, fase F2 della sezione 4.4) e `OXYGEN` entra nella composizione; riportando O₂ a 0 torna tutto falso. Nuovo sottocomando `/terraforge atmosphere [corpo]` che mostra affiancati lo stato attuale di GC e quello originale, eseguibile su entrambi i lati per capire quale dei due dissente. Nota per il test in gioco: `checkOxygen` salta il controllo in creativa, quindi serve la sopravvivenza. |
| **M3** | Simulazione completa | ~~Temperatura con inerzia, effetto serra, albedo, magnetosfera, nucleo, perdita atmosferica, fasi F0-F6, regressione, punto di non ritorno, aggancio a radiazione e pressione di Extra-Planets. Ogni numero in config, ogni variabile leggibile e pilotabile da comando: **un pianeta va da F0 a F6 in creativa, senza una sola macchina**~~ — **completata il 2026-12-05**, verificata su server dedicato in otto sessioni successive. **Criterio soddisfatto**: partendo da Marte intonso, con soli comandi, il pianeta arriva a **F6** in un singolo `advance` e la vegetazione si costruisce da sola dallo 0 al 36.74%; `breathable true`, `precipitation true`, `vegetationSustainable true`, `pointOfNoReturn true`, e Galacticraft concorda (`simulation says breathable true; Galacticraft says true`, `thermal 0.00`, `density 0.7305`, composizione `[OXYGEN, NITROGEN, CO2, METHANE, ARGON]`). **F6 è davvero stabile**: su 30000 passi ulteriori pressione, vegetazione e magnetosfera restano identiche alla quinta cifra e il comando si fermava da sé con `advanced 0 of 15000 steps`, cioè gli impianti si possono spegnere come promette la sezione 4.3. **Parità F0 verificata sui tre corpi**: Luna -120.00 °C, Marte -60.00 °C, Venere 460.00 °C, perdita 0 e nessun passo applicato su un corpo intonso. Radiazione di Extra-Planets pilotata (Marte dal 100% all'1% del proprio valore spedito), pressione annullata sopra la soglia, danno da pressione cancellato per corpo. Due comandi nuovi: `/terraforge derived` mostra tutto ciò che il modello ricava e **dove sta andando** il pianeta, `/terraforge advance <passi>` riavvolge il tempo per collaudare in secondi ciò che in gioco prenderebbe una serata. Le cinque formule cambiate e le due trappole chiuse sono documentate in 4.2; i numeri restano da bilanciare in gioco, che è M8. **Verificata anche sulla Luna il 2026-12-05**, che è il corpo difficile: `initialGases` vuoto (quindi il 100% dell'atmosfera decade, mentre Marte ne ha 0.628 kPa protetti e Venere 9000), gravità 0.17 e `atmosphericLossFraction` doppia rispetto a Marte, cioè **4.5 volte la sua velocità di fuga**. Arriva a F6 con pressione 69.482 kPa, 10.67 °C, vegetazione 59.71% su un tetto di 60%, `o2=20.000 n2=45.569 co2=0.116 ch4=3.797`, Galacticraft concorde, e resta identica alla quinta cifra su 12000 passi ulteriori. La run ha trovato **un terzo difetto e un vincolo strutturale**, entrambi in 4.2 |
| **M4** | Macchine | Gas Injector, Atmospheric Scrubber, Monitoring Station e le restanti macchine singole, con GUI, raggio d'azione, registro degli impianti attivi ed energia (vedi 6.1). Nota da M3: la magnetosfera decade verso lo zero quando nulla la alimenta, quindi il Magnetic Field Generator non è una macchina fra le altre ma la condizione per cui qualsiasi atmosfera duri; e il Gas Injector deve dosare il **metano** con granularità fine, perché a fine partita è l'unica fonte di calore disponibile (la respirabilità impone `CO2 < 1 kPa`) |
| **M5** | Mondo che reagisce | Coda di lavoro, riscrittura biomi, riempimento d'acqua, diffusione vegetazione. Un pianeta diventa visibilmente verde |
| **M6** | Resa visiva | Cielo, nebbia, nuvole, precipitazioni, aurore, HUD, suoni |
| **M7** | Multiblocchi | Versione multiblocco di ogni macchina, Comet Deflector Array |
| **M8** | Rifinitura | Bilanciamento sulle 20-40 ore, config, traduzioni, compatibilità JEI, ottimizzazione, migrazione dati |

> **Ordine di M3 e M4 invertito il 2026-12-05, su decisione dell'autore.** La stesura originale metteva le
> macchine prima della simulazione completa. L'ordine è stato scambiato: prima si chiude il modello —
> tutte le variabili, le loro interazioni, i valori di bilanciamento e l'aggancio a Extra-Planets — e si
> collauda in creativa con i comandi; solo dopo si costruiscono le macchine. La ragione è che una macchina
> è, dal punto di vista della simulazione, soltanto una sorgente di contributo: scriverla prima che siano
> fissati il significato e la scala di ciò a cui contribuisce significa bilanciarla due volte e rischiare di
> cablare nelle macchine ipotesi che la simulazione poi smentisce. Il collaudo da comando, inoltre, isola i
> difetti del modello da quelli delle GUI, dell'energia e dei TileEntity, che sono una superficie d'errore
> molto più ampia. Conseguenza pratica: alla fine di M3 il mod è giocabile solo da operatore, e questo è
> previsto, non un difetto.

---

## 15. Fuori ambito

Da **non** implementare, nemmeno come extra:

- Spawn di fauna, villaggi, NPC
- Modifica della gravità o dei parametri orbitali
- Generazione di dimensioni o pianeti nuovi (si usano quelli di GC/EP)
- Terraforming inverso dell'Overworld
- Porting ad altre versioni di Minecraft
- Sistema di ricerca o albero tecnologico
- Gestione di claim e permessi per team

---

## 16. Questioni aperte (da completare con l'autore)

1. ~~**Nome della mod e `modid`** — serve prima di M0~~ — **risolto 2026-12-04: TerraForge**, `modid = terraforge`, package `com.alexiis.terraforge`
2. ~~**Versioni esatte** di Galacticraft 4 ed Extra-Planets in uso~~ — **risolto 2026-12-04**: GC Legacy 4.0.7, ExtraPlanets 1.12.2-0.8.0, MJRLegendsLib 1.12.2-1.2.1. Coordinate CurseForge esatte in sezione 3
3. ~~Extra-Planets è dipendenza **obbligatoria** o opzionale?~~ — **risolto 2026-12-04: obbligatoria.** Nota: l'ambito v1 funzionerebbe anche con il solo Galacticraft, perché Luna, Marte e Venere sono tutti corpi GC; EP è obbligatoria per scelta dell'autore, per poter usare radiazioni e armature termiche senza guardie `@Optional`
4. Altre mod presenti nell'ambiente di gioco dell'autore, da tenere in considerazione per la compatibilità
   — **parzialmente risolta 2026-12-05**: **IndustrialCraft2 experimental** e **BuildCraft** sono presenti in
   ogni modpack 1.12.2 dell'autore e le loro correnti vanno accettate dalle macchine (vedi la decisione in
   sezione 2 e il meccanismo in 6.1). Restano opzionali: il mod deve funzionare identico senza di loro.
   L'elenco completo delle altre mod resta da raccogliere
5. ~~Repository Git: sì/no, pubblico/privato, licenza~~ — **risolto 2026-12-04: sì, repository pubblico, licenza
   BSD 3-Clause.** `LICENSE` contiene la BSD 3-Clause con copyright Alexiis_Qt; la nota MIT del template
   CleanroomMC da cui nasce il workspace è conservata in `LICENSE-TemplateDevEnv`, come richiede quella licenza
   in caso di redistribuzione
6. Quale agente o strumento IA affiancherà lo sviluppo, e se lavorerà direttamente sul filesystem del progetto
7. Nomi definitivi in inglese delle macchine (quelli in sezione 6 sono proposte)
8. I biomi terraformati vanno registrati come biomi nuovi o si riusano quelli vanilla?
9. ~~**Visibilità dei pianeti non visitati**~~ — **risolto 2026-12-04: opzione b.** Lo stato di un corpo vive nel
   save data della sua dimensione, come impone la sezione 11; quindi finché quella dimensione non è stata caricata
   almeno una volta non esiste nulla da leggere. Delle due strade possibili — a) un indice a livello di server
   accanto allo storage per-dimensione; b) forzare il caricamento di tutti i corpi terraformabili all'avvio — è
   stata scelta la **b**, per non tenere due copie dello stesso dato autoritativo: due copie della stessa verità
   prima o poi divergono, e la sezione 11 stabilisce una sola sede per lo stato. Il costo accettato è un numero
   fisso di dimensioni caricate (tre in v1), costante e non crescente. Implementazione: `PlanetManager.preloadDimensions()`
   su `FMLServerStartedEvent` — dopo che il mondo esiste e prima che un giocatore possa connettersi, così il primo
   snapshot che il client riceve è già completo. Disattivabile con `simulation.preloadTerraformableDimensions = false`,
   e in quel caso il pannello della mappa mostra un segnaposto "nessun dato" per i corpi mai visitati.
10. ~~**La pressione di Extra-Planets va neutralizzata dal terraforming?**~~ (emersa durante la M2) —
    **risolta 2026-12-05: sì, va annullata** quando il pianeta raggiunge una pressione ragionevole,
    perché il contrario non avrebbe senso: un corpo con 80 kPa di atmosfera non è un vuoto, e pretendere
    la tuta pressurizzata là dove il giocatore può già respirare sarebbe una contraddizione visibile in gioco.
    Il livello di pressione per i pianeti GC è un letterale nel bytecode di EP (vedi la nota in 7.3) e l'unico
    interruttore dichiarato è globale per tutti i pianeti GC, quindi la config di EP non è la strada. Si annulla
    invece `DamageSourceEP.pressure` con un handler su `LivingAttackEvent`, **per quel singolo corpo** e solo
    quando il `PlanetState` lo giustifica: non tocca la config di EP, non richiede mixin, non ha effetto sui
    corpi non terraformabili. Soglia in config (`breathability.pressureSuitSafeKpa`, vedi 4.2), **non** legata
    alla respirabilità completa: la pressione cade prima dell'ossigeno, così esiste una finestra in cui al
    giocatore serve ancora la maschera ma non più la tuta. È un gradino di progressione desiderabile, non un
    effetto collaterale.
