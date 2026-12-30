# Cinematic Interactions Compat

Unofficial NeoForge compatibility addon for **Cinematic Interactions 0.18.30** on Minecraft 1.21.1 / NeoForge 21.1.x.

## Supported mods

- **Cinematic Interactions 0.18.30** — required.
- **Easy Magic** — enchanting-table rendering, enchantment clues and reroll interaction.
- **Easy Anvils** — anvil item rendering and scene outro.
- **Goety** — all three Dark Anvil damage stages (normal, chipped and damaged) use the Cinematic Interactions anvil scene; two input slots persist in the block and are rendered on top of the anvil.
- **Carved Wood** — crafting tables, crafters, lecterns, campfires and chiseled bookshelves.
- **Runes 1.3.2** — the Rune Crafting Altar is excluded from the generic crafting-table scene, so its own `RuneCraftingScreenHandler` and GUI open normally.
- **Vanilla Fletching Table** — excluded from the crafting-table scene because it has no crafting interface.
- **Every Compat** — generated Carved Wood chiseled-bookshelf variants and their book textures.
- **Quark** — modded furnaces.
- **Caverns & Chasms** — Bejeweled Anvil.
- **Amendments** — lectern compatibility.
- **Accessible Step 2.4.0+** — temporarily suppresses its custom step-height attribute while a Cinematic Interactions scene is active.
- **Combat Roll** — hides its cooldown HUD widget while a Cinematic Interactions station scene is active.
- **Animated Hearts 2.4.0+** — hides its custom heart HUD layer throughout Cinematic Interactions scenes.
- **Jade 15.11.0+** — hides the entire Jade tooltip overlay throughout the intro, interaction and outro phases.
- **Spatial GUI 1.13.2+** — compatibility for the internal scene screen and ALT free-look mouse capture; normal inventory and container screens remain handled by Spatial GUI.
- **EMI 1.1.24+ and TooManyRecipeViewers 0.9.0+** — keeps the Cinematic Interactions field guide populated with vanilla crafting-table recipes when using EMI through TMRV's JEI compatibility API.
- **Entity Model Features (EMF)** — pauses player CEM/resource-pack animations only while a player is seated at a Cinematic Interactions campfire, allowing the mod's seated pose to remain visible. Animations resume automatically when the campfire session ends.
- **CineCreate 0.1.1** — prevents duplicate station registration when it is installed alongside Create Cinematic Interactions 2.1.0. CineCreate keeps ownership of the overlapping Create hand crank and valve handles; the other Create Cinematic Interactions stations remain available.

All mods except Cinematic Interactions are optional. Install only the integrations you need. Compatibility is intended for Minecraft 1.21.1 and NeoForge 21.1.x.

### EMF campfire sitting pose

When EMF is installed, the addon registers an EMF pause condition for player models whose Cinematic Interactions station state is `CAMPFIRE`. This prevents Player Extension X Just Expressions and other EMF CEM animations from overriding the campfire's seated pose. The condition also covers other players rendered on the client. EMF is not disabled, non-player models and other station scenes are unaffected, and each player's CEM animations resume automatically when their campfire session ends. The integration uses EMF's optional pause-condition API and does not change resource-pack files or EMF settings.


### Campfire cooked food

During an active Cinematic Interactions campfire scene, completed campfire recipes stay in their original slots instead of being dropped as loose items. The cooked food remains visible on the campfire and can be clicked to take it into the player's hand (the cursor must be empty). Outside the campfire scene, vanilla campfire drops are unchanged. This works for both vanilla cooking ticks and Cinematic Interactions' stalled-slot cooking fallback.

### CineCreate coexistence

When CineCreate is installed, the compatibility addon skips both the common station registrations and the client scene registrations from Create Cinematic Interactions for `create:hand_crank` and Create valve handles. Cinematic Interactions allows only one add-on station per block, so CineCreate owns these overlapping scenes. Toolboxes, schematic stations, package ports, the redstone requester and the other non-overlapping Create Cinematic Interactions stations are still registered normally. Without CineCreate, no registrations are skipped.

### Auto-Jump and Accessible Step

During a Cinematic Interactions scene, the addon temporarily disables Minecraft's Auto-Jump and suppresses Accessible Step's custom step-height update. This prevents both movement-assistance systems from moving the player onto a workstation during the approach, interaction, or step-away animation. The original Auto-Jump setting is restored when the scene ends. Accessible Step's saved mode and height settings are not changed; its normal behavior resumes after the scene.

### Goety and Easy Anvils

Goety's Dark Anvil has its own `DarkAnvilMenu`, which extends Minecraft's `AnvilMenu`. The addon recognizes the normal, chipped and damaged Goety blocks as anvil stations, so Cinematic Interactions can use its native anvil scene.

Easy Anvils can remain installed alongside Goety. Its block conversion targets vanilla `AnvilBlock` implementations, while Goety's Dark Anvil is a separate `FallingBlock` implementation. The addon therefore preserves Goety's own menu, repair costs, damage stages and soul-powered repair behavior instead of replacing them with Easy Anvils' menu. The addon adds a persistent two-slot block inventory to the three Dark Anvil stages, keeps the items when the menu closes or the player leaves the world, and drops the stored items when the anvil is broken. The items use the same centered 3D anvil layout used by the Easy Anvils integration. Easy Anvils' repair rebalance is not applied to Goety's Dark Anvil.

### Combat Roll

When Combat Roll is installed, its cooldown indicator and keybind HUD are hidden during any active Cinematic Interactions scene. The rest of the Minecraft HUD remains visible, and Combat Roll's HUD returns when the scene ends.

### Animated Hearts and Jade

During every active Cinematic Interactions scene, the addon suppresses Animated Hearts' replacement health layer, including its AppleSkin health-restored layer, and cancels Jade's tooltip render pass. Jade's lingering tooltip and visibility state are cleared while the scene is active, preventing a stale tooltip from remaining visible or reappearing during the intro or outro. Both HUD integrations return after the scene has fully finished. Both mods are optional.

### Spatial GUI

With Spatial GUI 1.13.2 or newer installed, its screen renderer skips Cinematic Interactions' internal `SceneScreen`. While ALT free-look is active, the addon also prevents Spatial GUI from releasing the mouse. This preserves the hidden cursor and unrestricted 360-degree camera rotation without disabling Spatial GUI for normal inventories or containers.

### EMI and TooManyRecipeViewers

With EMI 1.1.24+ and TooManyRecipeViewers 0.9.0+ installed, the addon merges workstation-linked recipes read directly from EMI's recipe manager with the recipes already discovered by Cinematic Interactions through TMRV/JEI. This preserves modded categories visible to the original viewer even when they do not publish an EMI workstation ingredient, while also adding recipes created natively by EMI. The guide keeps its own book layout, shows crafting ingredients and outputs, and opens the corresponding EMI recipe when requested. The guide continues to use the recipe viewer adapter supplied by Cinematic Interactions; no standalone JEI installation is required for this setup. The addon guards EMI's item-stack deserializer against saved identifiers that are no longer present in the item registry. It also refreshes the field guide after each completed EMI recipe reload, so a temporary empty recipe manager cannot leave the guide showing a stale empty list.

## Build

Requirements: **64-bit Java 21** and an internet connection for the Gradle bootstrap/dependencies.

On Windows, run `build.bat` or:

```powershell
.\\gradlew.bat clean build
```

The JAR is created in:

```
build\\libs\\Cinematic Interactions-Compat-NeoForge-1.21.1-1.0.0.jar
```

Copy it to your Minecraft instance's `mods` folder together with Cinematic Interactions and any optional supported mods.

## License

MIT. See [LICENSE](LICENSE).

---

# Cinematic Interactions Compat (Русский)

Аддон совместимости для **Cinematic Interactions** на Minecraft 1.21.1 / NeoForge.

## Поддерживаемые моды

- **Cinematic Interactions 0.18.30** — обязательный мод.
- **Easy Magic** — отображение предметов на столе зачарования, подсказки зачарований и повторный выбор.
- **Easy Anvils** — отображение предметов на наковальне и анимация выхода.
- **Goety** — все три состояния тёмной наковальни (обычное, сколотое и повреждённое) используют сцену наковальни Cinematic Interactions; два входных слота сохраняются в блоке и отображаются на модели наковальни.
- **Carved Wood** — верстаки, сборщики, кафедры, костры и резные книжные полки.
- **Runes 1.3.2** — алтарь создания рун исключён из общей классификации верстака: Cinematic Interactions больше не подменяет его собственный `RuneCraftingScreenHandler` сценой обычного крафта.
- **Ванильный стол лучника** — исключён из сцены верстака, поскольку у него нет интерфейса крафта.
- **Every Compat** — созданные Every Compat варианты резных книжных полок Carved Wood и их текстуры книг.
- **Quark** — модифицированные печи.
- **Caverns & Chasms** — украшенная наковальня.
- **Amendments** — совместимость с кафедрами.
- **Accessible Step 2.4.0+** — временно отключает собственное повышение высоты шага на время сцены Cinematic Interactions.
- **Combat Roll** — скрытие индикатора перезарядки и клавиши переката на время активной сцены Cinematic Interactions.
- **Animated Hearts 2.4.0+** — скрытие кастомного слоя сердец на всём протяжении сцены Cinematic Interactions.
- **Jade 15.11.0+** — полное скрытие подсказки Jade на этапах приближения, взаимодействия и завершения сцены.
- **Spatial GUI 1.13.2+** — совместимость с внутренним экраном сцены и захватом мыши при свободном обзоре через ALT; обычные инвентари и контейнеры по-прежнему обрабатываются Spatial GUI.
- **EMI 1.1.24+ и TooManyRecipeViewers 0.9.0+** — отображение стандартных рецептов верстака в полевом справочнике Cinematic Interactions при использовании EMI через JEI-совместимый API TMRV.
- **Entity Model Features (EMF)** — временно приостанавливает CEM-анимации игрока из ресурспаков только во время посадки у костра Cinematic Interactions, чтобы отображалась правильная сидячая поза. После завершения сцены анимации автоматически возобновляются.
- **CineCreate 0.1.1** — предотвращает повторную регистрацию станций при совместной установке с Create Cinematic Interactions 2.1.0. Перекрывающиеся блоки Create — ручной кривошип и вентильные рукоятки — остаются за CineCreate; остальные станции Create Cinematic Interactions продолжают работать.

Все перечисленные моды, кроме Cinematic Interactions, необязательны. Устанавливайте только нужные интеграции. Runes 1.3.2 остаётся необязательным. Совместимость рассчитана на Minecraft 1.21.1 и NeoForge 21.1.x.

### Сидячая поза у костра и EMF

Если установлен EMF, аддон регистрирует условие приостановки CEM-анимаций для игроков, у которых Cinematic Interactions сообщает состояние станции `CAMPFIRE`. Благодаря этому Player Extension X Just Expressions и другие EMF-анимации модели игрока не перекрывают сидячую позу у костра. Исправление действует и на других игроков, отображаемых клиентом. Сам EMF не отключается, модели неигровых существ и остальные сцены не затрагиваются. После завершения сессии у костра CEM-анимации соответствующего игрока автоматически возобновляются. Используется необязательный API EMF для условий паузы; файлы ресурспака и настройки EMF не меняются.


### Готовая еда на костре

Во время активной сцены костра Cinematic Interactions приготовленные блюда остаются в своих слотах вместо выбрасывания на землю. Еда остаётся видимой на костре; её можно нажать, чтобы забрать в руку (рука/курсор должны быть пустыми). Вне сцены костра стандартное поведение ванильного костра не меняется. Исправление охватывает как обычное приготовление Minecraft, так и резервный механизм приготовления Cinematic Interactions при остановке прогресса.

### Совместимость с CineCreate

Если установлен CineCreate, аддон совместимости пропускает как общую регистрацию станций, так и регистрацию клиентских сцен `create:hand_crank` и вентильных рукояток Create со стороны Create Cinematic Interactions. Cinematic Interactions допускает только одну аддон-станцию на блок, поэтому эти пересекающиеся сцены остаются за CineCreate. Ящики для инструментов, станции схем, почтовые блоки, запросчик редстоуна и остальные непересекающиеся станции Create Cinematic Interactions регистрируются как обычно. Если CineCreate не установлен, регистрации не пропускаются.

### Автопрыжок и Accessible Step

Во время сцены Cinematic Interactions аддон временно отключает автопрыжок Minecraft и блокирует применение увеличенной высоты шага Accessible Step. Это не позволяет обоим механизмам перемещать игрока на рабочий блок во время приближения, взаимодействия и отхода от станции. Исходная настройка автопрыжка восстанавливается после сцены. Сохранённый режим и высота шага Accessible Step не изменяются; после завершения сцены мод продолжает работать с прежними настройками.

### Goety и Easy Anvils

У тёмной наковальни Goety собственное меню `DarkAnvilMenu`, наследующее ванильное `AnvilMenu`. Аддон распознаёт обычную, сколотую и повреждённую наковальни Goety как наковальни, поэтому Cinematic Interactions использует для них штатную сцену.

Easy Anvils можно устанавливать одновременно с Goety. Система замены блоков Easy Anvils предназначена для наследников ванильного `AnvilBlock`, а тёмная наковальня Goety реализована отдельным блоком на основе `FallingBlock`. Поэтому аддон сохраняет собственные меню, стоимость ремонта, стадии износа и восстановление за энергию душ Goety, не подменяя их меню Easy Anvils. Аддон добавляет собственное постоянное хранилище из двух слотов для всех трёх состояний тёмной наковальни: предметы остаются в блоке после закрытия меню и выхода из мира, а при разрушении наковальни выпадают. Для предметов используется такое же центральное 3D-расположение, как в интеграции Easy Anvils. Перебалансировка ремонта Easy Anvils на тёмную наковальню Goety не распространяется.

### Combat Roll

Если установлен Combat Roll, индикатор перекатов и подсказка клавиши скрываются на время любой активной сцены Cinematic Interactions. Остальные элементы HUD Minecraft остаются видимыми. После завершения сцены HUD Combat Roll возвращается.

### Animated Hearts и Jade

Во время любой активной сцены Cinematic Interactions аддон отключает собственный слой сердец Animated Hearts, включая слой восстановления здоровья AppleSkin, и полностью отменяет проход отрисовки подсказки Jade. Состояние отложенной подсказки Jade и её видимости очищается на время сцены: старый тултип не остаётся на экране и не появляется во время вступления или завершения анимации. Оба HUD-мода возвращаются после полного завершения сцены. Оба мода необязательны.

### Spatial GUI

При установленном Spatial GUI 1.13.2 или новее его система отображения не перехватывает внутренний `SceneScreen` Cinematic Interactions. Во время свободного обзора через ALT аддон также не позволяет Spatial GUI освобождать мышь. Курсор остаётся скрытым, а камера вращается на 360 градусов без ограничения краями экрана. Обычные инвентари и контейнеры продолжают работать через Spatial GUI.

### EMI и TooManyRecipeViewers

При установленных EMI 1.1.24+ и TooManyRecipeViewers 0.9.0+ аддон объединяет рецепты рабочих станций из менеджера EMI с рецептами, которые Cinematic Interactions уже нашёл через TMRV/JEI. Это сохраняет категории модов, доступные штатному просмотрщику, даже если они не публикуют рабочую станцию в EMI, и одновременно добавляет рецепты, созданные непосредственно EMI. Книга сохраняет своё оформление, показывает ингредиенты и результат крафта, а по нажатию открывает соответствующий рецепт EMI. Используется встроенный адаптер просмотрщика рецептов Cinematic Interactions через TMRV; отдельно устанавливать JEI для этой связки не требуется. Аддон защищает десериализатор предметов EMI от сохранённых идентификаторов, которых больше нет в реестре. Кроме того, после каждой завершённой перезагрузки рецептов EMI справочник обновляет список предметов и рецепты, поэтому временно пустой менеджер рецептов не оставляет пустой список до следующего открытия станции.

## Сборка

Требования: **64-битная Java 21** и подключение к интернету для загрузки Gradle и зависимостей.

В Windows запустите `build.bat` или выполните в PowerShell:

```powershell
.\\gradlew.bat clean build
```

Готовый JAR появится здесь:

```
build\\libs\\Cinematic Interactions-Compat-NeoForge-1.21.1-1.0.0.jar
```

Скопируйте его в папку `mods` вашего клиента Minecraft вместе с Cinematic Interactions и нужными дополнительными модами.

## Лицензия

MIT. См. [LICENSE](LICENSE).
