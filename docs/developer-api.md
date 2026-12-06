# MFCL 开发 API / Legacy Accessor（实验版 v2）

对应 [issue #1](https://github.com/gengyoubo/ModernForgeConnectLoader/issues/1) 的第一阶段实现。目标是让现代附属模组访问**已经由 MFCL 启动的原始旧模组**，不修改、重打包或把旧 Minecraft 类放进现代类路径。

## 当前范围

| 能力 | 本版状态 |
| --- | --- |
| 独立 Java 17 API JAR，无 Minecraft / Forge 编译依赖 | 已实现 |
| 运行时就绪回调、实际加载的 mod ID、关闭失效 | 已实现 |
| 现代附属声明旧前置、大小写 ID / 版本 / 来源查询 | 已实现，MFCL 0.1.4 起；见 [旧版前置](legacy-dependencies.md) |
| MLA 精确签名的方法、字段、构造器访问，描述符可推断，接口返回值自动代理包装 | 已实现 |
| 旧物品 / 方块注册表查询 | 已实现，只读；不绕过注册屏障添加内容 |
| ItemStack 和旧 NBT 的复制 / 快照 | 已实现，保留原始 1.7.10 SNBT |
| 现代 ItemStack 双向转换 | 已实现，复用严格的游戏数据转换 |
| 已绑定的现代世界双向查询 | 已实现，检查拥有线程及世界卸载 |
| 附属适配库注册命名转换器 | 已实现，禁止覆盖已有转换器 |
| 通用动态物品绘制和玩家状态钩子（宿主适配 SPI） | 已实现，TC4 实现按需安装 |
| 诊断历史及 `/mfclapi` 命令 | 已实现 |
| 能力探测 `LegacyRuntime.features()` / `supports(...)` | 已实现，v2；见下文 |
| 穿戴来源、饰品 tick 与写回 `LegacyEquipment`；持久玩家 `withPlayer` / `withClientPlayer` | 已实现，v2；javadoc 写明线程与锁 |
| 旧数组 / JDK 集合 / `instanceof` `LegacyValues`；`Object` 形参接受 String 与装箱值 | 已实现，v2；见下文 |
| 玩家、任意实体、任意现代 NBT 的通用双向转换 | 部分：玩家经 `withPlayer`，物品经 `LegacyMappings`；其余待实现 |
| 宿主事件转发到旧事件总线 | 部分：`LegacyEvents.Kind` 五类玩家事件，v2；其余事件可用 MLA 自行 post |
| 网络协议自动转换 | 待实现 |
| Thaumcraft 等模组专属 API 适配库 | 后续独立实现，不放入 MFCL 核心 |
| 调用点重定向 | 受限实现：`LegacyRedirects`（经 `LegacyRedirectProvider`，旧类加载前），v2 |
| MLA 使用 MCP 名、省略描述符 | 已实现，v4；`MLA_MCP_NAMES` / `MLA_SIGNATURE_SEARCH`，见下文 |
| `@LegacyType(type = EntityPlayer.class)` class 字面量 | 已实现，v4；编译期需 `mfcl.direct` 插件（或同名脚本）生成的类名存根 |
| Mixin 注入 | 不在本版 MLA 范围内 |
| 直通类：附属代码真正 `import` 旧类，经宿主接口调用 `LegacyRuntime.direct` | 实验原型，v4；见 [直通类](direct-classes.md) |

本 API 仍为实验版；`MfclApi.API_VERSION = 6` 表示当前契约版本，不能理解为 issue 全部完成。可用运行时功能应先用 `runtime.supports(LegacyFeatures.X)` 探测，不要靠捕获 `UnsupportedOperationException`。当前宿主验收使用 Forge 1.20.1 客户端及其集成服务器，不代表所有旧模组或独立专用服务器均已兼容。

v3 的 `LegacyStackAdapters` 允许模组在宿主物品与旧版物品之间注册双向适配器，供物品映射、旧版库存和渲染快照使用。适配器必须只处理自己的物品，在旧版 NBT 中保存可识别的标记及恢复宿主物品所需的数据，且在回写时合并旧版逻辑修改。回调可能嵌套，不能再次处理自己生成的带标记结果。使用前检测 `LegacyFeatures.HOST_STACK_ADAPTERS`；客户端和服务器都要安装同一适配器。

## 虚拟引用

`VirtualReference<T>` 是 MFCL API 提供的 Java 接口。兼容库可把它声明为 `public static final` 字段，并通过 `find()` 的实现把旧内容映射为现代对象。扩展模组在运行时读取库的字段。`find()` 在值不可用时返回空，`get()` 要求值存在。兼容库负责选择查找时机及数据源，例如用现代世界的注册表查找动态条目。

## TC4 专用逻辑的归属

按照当前拆分计划，MFCL 核心提供机制，模组兼容层提供具体知识、扫描和渲染规则：

| 当前功能 | 归属 / 本轮处理 | 后续边界 |
| --- | --- | --- |
| `ThaumcraftKnowledge` | 位于 `compat.thaumcraft`；由可选 `ThaumcraftAdapter` 通过 `LegacyPlayerState.Hooks` 安装。核心玩家保存、加载和物品使用已取消对该实现的直接调用 | TC Modern Lib 兼容实现层逐步迁出；当前仍随 MFCL 打包 |
| `ItemThaumometer.doScan()` 专用处理 | 已迁至 `compat.thaumcraft.ThaumcraftScanner`。核心只通过通用 `LegacyHeldScanners.Scanner` 按旧物品键找到扫描器，并在服务端调用其 `complete` 重新确认目标 | TC4 适配层可随 TC Modern Lib 迁出 MFCL |
| `PacketScannedToServer` 特殊捕获 | 已迁至 TC4 扫描器的 `completion` 判断；`LegacyPackets.captureScan` 只接受当前扫描器声明的完成请求。TC4 研究 / 要素 / 已扫描状态同步改由 `LegacyPlayerState.Hooks.synchronize` 发送 | 通用网络桥完成后可替换宿主扫描消息 |
| 透镜特定动态渲染 | `LegacyItemRenderer` 只调用通用 `LegacyDynamicItems.Renderer`；TC4 适配层选择透镜 / 显示上下文，并处理不可映射目标的回退 | 可在独立 TC4 客户端适配库安装相同实现 |

`LegacyDynamicItems` 在每帧按旧物品键和旧显示上下文选择 renderer，返回捕获的几何和文字，空结果继续使用已冻结模型。不同 ID 的 renderer 同时认领同一个物品上下文会明确报冲突。通用 `LiveLegacyItemCapture` 提供真实世界 / 玩家上下文下的原始第一人称捕获，不包含 TC4 物品 ID；捕获结束恢复临时相机和装备进度。

`LegacyPlayerState` 在原始 NBT 序列化前后调用适配器钩子。世界作用域按逆序恢复，部分进入失败也回滚已进入的作用域，避免集成服务器的知识状态泄漏到客户端。没有 TC4 的旧运行时不会安装这些知识和动态渲染实现。

`LegacyHeldScanners` 以同样方式工作：同一旧物品被两个扫描器认领时明确报错；没有扫描器的物品在使用 tick 中发出任何旧服务端包都会失败，而不是被静默忽略。

这些 `bridge` SPI 面向 MFCL 宿主适配层，尚未放入独立 API JAR；不要把它们误认为已稳定的外部 TC Modern Lib API。

## 编译与依赖

仓库根目录执行：

```powershell
.\gradlew.bat apiJar apiSourcesJar compileApiExample
```

产物为 `build/libs/mfcl-0.1.0-api.jar` 和 `mfcl-0.1.0-api-sources.jar`。完整 MFCL JAR 内也包含同一份 API。

附属模组使用 `compileOnly`，**不要把 API 打包进自己的 JAR**：

```groovy
dependencies {
    compileOnly files('libs/mfcl-0.1.0-api.jar')
}
```

也可执行 `publishDeveloperApiPublicationToMavenRepository`，发布到本仓库 `mcmodsrepo` 的坐标为 `github.com.gengyoubo.mfcl:mfcl-api:0.1.0`，POM 不引入旧 Minecraft、Forge 或旧模组依赖。此仓库尚未发布到公共 Maven 服务。

运行游戏时安装完整 MFCL，并按现有运行时约定准备原始旧模组及旧运行时。在现代附属模组的 `mods.toml` 声明对 `mfcl` 的必需依赖。旧 Forge / Minecraft JAR 不能作为现代附属模组的普通 `implementation` 或 `runtimeOnly` 依赖。

需要原始 Thaumcraft 等旧前置时，另用 `[[mfclDependencies.<现代modId>]]` 声明，MFCL 会检查实际加载结果和版本。普通现代 Forge 依赖表无法匹配隔离域内的旧 ID。`MfclApi.isModLoaded("Thaumcraft")`、`mod(...)`、`loadedMods()` 提供独立元数据查询；声明格式和生命周期见 [旧版前置](legacy-dependencies.md)。

`examples/legacy-accessor/src/example/LegacyAddon.java` 是可编译示例，`compileApiExample` 的类路径**只有 API 输出**，证明示例不需要引用任何一个版本的 Minecraft 类。

## 生命周期

在现代附属模组构造器调用示例的 `LegacyAddon.initialize()`，或注册自己的回调：

```java
AutoCloseable subscription = MfclApi.whenReady(runtime -> {
    if (!runtime.loadedMods().contains("Thaumcraft")) return;
    // 此处建立专属适配器 / 查询旧注册表。
});
```

旧 FML 成功启动、现代内容注册完成后，MFCL 在 `FMLCommonSetupEvent.enqueueWork` 发布 API。提前订阅的回调执行一次；已经就绪时同步执行在订阅者线程。关闭订阅可取消尚未触发的回调。单个附属模组的回调异常会记录日志和诊断，不阻止其他回调。

`MfclApi.runtime()` 在发布前、没有旧运行时、启动失败或运行时关闭后返回空。只有独立 API JAR 而没有完整 MFCL provider 时，查询为空、订阅返回空操作句柄。不要在静态初始化中假定已经启动，也不要阻塞模组加载线程等待 API。

就绪回调不是世界事件；此时可能还没有世界或玩家。游戏修改应放到对应逻辑服务器 / 客户端拥有线程。MLA 的串行执行及上下文类加载器切换**不等于**自动切换游戏线程。

## MLA：按旧签名访问

```java
@LegacyType("net.minecraft.item.ItemStack")
public interface OldStack {
    @LegacyMethod(name = "func_77946_l") // 描述符由返回的 @LegacyType 接口推断
    OldStack copy();

    @LegacyField(name = "field_77994_a") // 描述符由 getter / setter 的 Java 类型推断
    int count();

    @LegacyField(name = "field_77994_a")
    void count(int count);
}

LegacyObject value = runtime.stack(new LegacyStack("minecraft:diamond", 0, 2, ""));
OldStack stack = runtime.accessor(OldStack.class, value);
OldStack copied = stack.copy(); // 旧对象自动包装成 OldStack 代理
stack.count(1); // 不影响 copied
```

接口必须是 `public`，并显式声明 `@LegacyType`。抽象方法必须且只能声明一种成员注解；可使用 Java 默认方法组合调用。

- `@LegacyMethod` 指定名称和 `isStatic`；`descriptor` 可省略。省略时先按 Java 签名推断（基本类型、`String`、装箱类型、`Object`、`@LegacyType` 接口及其数组），旧类恰有该签名就用它；否则（例如含 `LegacyObject` 参数或返回值，或 `Object` 对应旧版的具体类）在继承链里找名称、静态性和参数个数一致、类型都能对上的**唯一**方法（`LegacyFeatures.MLA_SIGNATURE_SEARCH`）。`LegacyObject` / `Object` 可对应任意引用类型。有多个重载都能对上时绑定失败，错误信息列出各候选的描述符，填上其中一个即可。静态成员使用 `runtime.accessor(Contract.class)`。
- `@LegacyField` 的零参数方法读取字段；单参数、返回 `void` 的方法写字段，禁止写 `final` 字段。`descriptor` 省略时使用字段本身的类型，再与 getter 返回类型或 setter 参数类型做同样的兼容检查。
- `@LegacyConstructor(descriptor = "(I)V")` 调用目标类构造器；描述符省略时先按 Java 参数推断，找不到再找参数能对上的唯一构造器。API 方法可以返回 `LegacyObject` 或标注 `@LegacyType` 的接口。
- **名称**可以写 SRG 名（`func_82169_q`）、MCP 名（`getCurrentArmor`）或未混淆模组代码的原名（`addArcaneCraftingRecipe`）。MCP 名需要 `LegacyFeatures.MLA_MCP_NAMES`：MFCL 启动时把固定哈希的 `mcp_stable-12-1.7.10` 名称表（`fields.csv` / `methods.csv`）从 Forge maven 下载到运行时目录，只下载一次，不重建已准备好的运行时；离线首次启动或 `-Dmfcl.autoPrepareRuntime=false` 时该能力缺席，SRG 名照常可用。`mcp_stable-12` 没有命名的成员仍须写 `func_` / `field_` 名。

```java
@LegacyType("net.minecraft.entity.player.EntityPlayer")
public interface Player {
    @LegacyMethod(name = "getCurrentArmor") LegacyObject armor(int slot); // 无需描述符
}
@LegacyType("net.minecraft.item.ItemStack")
public interface Stack {
    @LegacyMethod(name = "getDisplayName") String name();
    @LegacyField(name = "stackSize") int count();
}
```
- 当抽象方法的参数或返回值是标注 `@LegacyType` 的接口时，MFCL 自动在旧对象与代理之间转换：参数代理会解包成旧对象，返回的旧对象会包装成代理。代理的接收者共享原引用的线程与生命周期约束。
- 可定位非公开成员、继承方法和字段。成员不存在、重载签名错误、静态/实例声明不符、接收对象类型错误、描述符无法推断，会在绑定阶段失败。

**用 class 字面量指定目标类**：`@LegacyType(type = EntityPlayer.class)` 与 `@LegacyType("net.minecraft.entity.player.EntityPlayer")` 等价，二者必须且只能写一个。运行时只读取类名，宿主不会加载这个旧类；宿主恰好有同名类（例如 `net.minecraft.client.Minecraft`）时，名字相同，结果也一样。编译期需要旧类出现在现代源集的类路径上：`mfcl.direct` 插件生成**只有类名、没有任何成员**的存根 JAR（原版加 `mods` 中的模组），追加到 `names` 所列源集（默认 `['main']`）编译类路径的**末尾**，因此同名时现代类优先；宿主代码误用旧成员（如 `player.getCurrentArmor(3)`）会直接编译失败，而不是到运行时才出错。

```groovy
plugins {
    id 'mfcl.direct' version '1.2.0'
}
mfclDirect {
    runtime = file('run/mfcl/runtime/1.7.10')
    mods    = fileTree('run/mods') { include 'Thaumcraft-*.jar' }
    names   = ['main']   // 默认值；这些源集可以写 @LegacyType(type = ...)
}
```

不能引入插件仓库时，仍可 `apply from: 'gradle/mfcl-direct.gradle'`，用同样的 `ext.mfclDirect` 配置键；见 [直通类](direct-classes.md)。

```java
import net.minecraft.entity.player.EntityPlayer;   // 只来自存根，只能用于 .class

@LegacyType(type = EntityPlayer.class)
public interface Player {
    @LegacyMethod(name = "getCurrentArmor") LegacyObject armor(int slot);
}
```

名称属于 1.7.10：SRG 名、1.7.10 的 MCP 名或模组自己的名称。不要用现代 Mojang 映射名称，也不要把同名旧类当成现代类。`@LegacyType` 的类名本来就是 1.7.10 的类名（`net.minecraft.entity.player.EntityPlayer`），不需要转换。`@LegacyType` 目标必须属于隔离旧域，不能借此访问宿主或 JDK 类型。

参数和返回值允许精确匹配的基本类型、`String`、装箱类型、`Object`、`LegacyObject`、标注 `@LegacyType` 的接口，以及这些类型的数组。任意旧类 / Java 集合用 `LegacyObject` 持有，再绑定旧域的具体 accessor；现代 Minecraft 类和原始旧 Minecraft 类不能直接出现在签名中。数组跨界时复制，引用元素包装成 opaque handle 或对应接口代理。

**`Object` 形参（`LegacyFeatures.MLA_OBJECT_ARGUMENTS`）**：旧形参或旧数组元素类型能接受该值时（`expected.isInstance(value)`），`String`、`Character`、`Boolean`、`Number` 装箱值原样传入；`LegacyObject` / 接口代理照旧解包成旧对象；其他宿主对象一律拒绝（`Legacy reference required`），不会被原样塞进旧域。规则对 `@LegacyMethod`、`@LegacyConstructor`、`LegacyValues.set` / `newList` / `put` 等一致。返回 `Object` 时 String / 装箱值原样返回，其余包装成 `LegacyObject`。

`LegacyObject` 没有 `unwrap()`。MFCL 检查引用来自当前运行时，拒绝伪造 / 跨运行时引用。运行时关闭后，旧 accessor 的实际调用和转换都失败。MLA 不提供注入、重定向、覆盖旧方法，也不是隔离不可信附属代码的安全沙箱。

## 示例：注册 TC4 奥术 / 坩埚 / 注魔配方

```java
@LegacyType("thaumcraft.api.ThaumcraftApi")
public interface Recipes {
    // 含 LegacyObject 参数，必须显式写 descriptor；Object[] 本身可以推断。
    @LegacyMethod(name = "addArcaneCraftingRecipe", isStatic = true,
        descriptor = "(Ljava/lang/String;Lnet/minecraft/item/ItemStack;Lthaumcraft/api/aspects/AspectList;[Ljava/lang/Object;)Lthaumcraft/api/crafting/ShapedArcaneRecipe;")
    LegacyObject arcane(String research, LegacyObject result, LegacyObject aspects, Object[] recipe);

    @LegacyMethod(name = "addCrucibleRecipe", isStatic = true,
        descriptor = "(Ljava/lang/String;Lnet/minecraft/item/ItemStack;Ljava/lang/Object;Lthaumcraft/api/aspects/AspectList;)Lthaumcraft/api/crafting/CrucibleRecipe;")
    LegacyObject crucible(String research, LegacyObject result, Object catalyst, LegacyObject aspects);
}

Recipes recipes = runtime.accessor(Recipes.class);
// 图案行与矿物词典名是 String，键是 Character，材料是 ItemStack 引用：
recipes.arcane("MYADDON_GLASS", result, aspects, new Object[]{"G G", " I ", "G G", 'G', "blockGlass", 'I', ironStack});
recipes.crucible("MYADDON_COAL", result, "oreCoal", aspects); // 催化剂可以是矿物词典名，也可以是 ItemStack 引用
```

旧方法收到真正的 `Object[]`（可变参数）和原样的 `String` / `Character`，原版构造器自己展开矿物词典。注魔的 `ItemStack[]` 形参可直接传 `LegacyObject[]`。集成服务器与客户端共用同一个旧运行时，单人游戏只需注册一次。

## 能力探测与旧值（v2）

`runtime.features()` 返回 `LegacyFeatures` 常量；某能力被报告时对应成员保证不抛 `UnsupportedOperationException`。能力缺失可能是本版 MFCL 没有，也可能是旧前置（如 Baubles）未加载。

`runtime.values()`（`LegacyValues`）补充 MLA 契约表达不了的操作：

- 数组（`mla.arrays`）：`length` / `get` / `set` 原地读写；`newArray("net.minecraft.item.ItemStack", n)` 在旧域新建数组，元素类型可写基本类型名、旧域类名或 JVM 数组名；`array(type, elements...)` 新建并填充。需要把同一个旧数组交给多个旧方法、或元素类型无法从形参推出时使用。
- 集合（`mla.collections`）：`list` / `map` / `size` 返回不可变快照；`mla.collections.mutable` 另有 `newList` / `newMap` / `add` / `remove` / `removeIf` / `put` / `removeKey` / `removeEntries` / `clear`，可用于删除原版配方。旧集合非线程安全，在拥有线程调用。
- 类型（`mla.instance`）：`isInstance(value, "baubles.api.IBauble")`、`as(value, Contract.class)`、`same(a, b)`（引用不驻留，`==` 无法判断同一旧对象）。

## 注册表、快照与转换

```java
Optional<LegacyObject> item = runtime.find(LegacyRuntime.Registry.ITEM, "minecraft:diamond");
Set<String> blocks = runtime.registryKeys(LegacyRuntime.Registry.BLOCK);
LegacyStack snapshot = runtime.snapshot(value);
```

查询保留原始命名大小写，例如 `Thaumcraft:ItemEssence`。缺失的旧方块返回空，避免旧默认注册表把未知 ID 当成空气。查询不注册新物品 / 方块，现代映射仍使用原有注册屏障。

`LegacyStack` 是独立值：旧 ID、metadata、数量、原始 SNBT。`runtime.stack` 创建旧堆的副本，`snapshot` 读取快照；SNBT 中旧 indexed-list 语法不能交给现代 `TagParser` 解析。它不是任意现代 `CompoundTag` 的通用转换器。

现代附属模组可以使用自己依赖的现代类型：

```java
LegacyObject old = runtime.mappings()
    .toLegacy(LegacyMappings.ITEM_STACK, modernStack).orElseThrow();
ItemStack copy = runtime.mappings()
    .toHost(LegacyMappings.ITEM_STACK, old, ItemStack.class).orElseThrow();
```

**只有宿主才有的物品**（`LegacyFeatures.HOST_REPRESENTATIONS` / `host-representations.nbt`）：`hostRepresentations().item(id)` 返回只读旧身份后，该宿主物品的每个堆进入旧代码（背包、合成格、注魔基座、`ITEM_STACK` 转换）都映射到这同一个键和 metadata，所以原版配方以该身份为材料时 `matches` 成立；数量和完整宿主 NBT 保存在保留旧标签 `mfcl_host` 中，配方产出该身份时写回宿主得到原物品（含数量、NBT）。只有要求 NBT 完全相等的原版匹配会看到 `mfcl_host`。从未请求过身份的宿主物品没有旧形式，不能出现在配方里。

物品转换在两个方向复制。空堆返回空；没有等价旧物品或包含尚未映射的现代额外 NBT 时明确失败，不会用渲染占位或删除标签冒充成功。

`LegacyMappings.WORLD` 对应现代 `Level` 与已存在的旧 World facade。它不创建、加载或调度世界；未绑定的世界返回空。借出的世界引用及其 MLA 调用派生的引用都检查原线程和绑定是否仍有效；服务端引用不能拿到渲染线程用，卸载后也不能继续调用。反向转换保留同一个现代世界身份。

专属适配库可注册自己的转换：

```java
AutoCloseable registration = runtime.mappings().register(
    "myaddon:domain_value", DomainValue.class,
    host -> adapter.makeLegacyValue(host),
    old -> adapter.readLegacyValue(old));
```

适配器通过 MLA / 现有命名转换器产生和读取引用，不接触内部 raw 对象。空返回值表示没有对应表示。注册不允许覆盖已有键，关闭注册句柄可移除本次转换器。列表通过 `supported()` 查询；缺失转换器、错误宿主类型或错误运行时引用会明确失败。

## 预览场景（`LegacyFeatures.SCENES`，仅客户端）

`runtime.scenes().create()` 返回一个私有的离线旧版世界，用来在配方查看器、提示框、手册里画原版方块。场景不属于任何宿主或旧维度：不 tick、不存档、不进服务端；所有成员只能在客户端线程调用，用完 `close()`。

```java
LegacyScene scene = runtime.scenes().create();
scene.setBlock(0, 0, 0, "Thaumcraft:blockMetalDevice", 0);
// 让原版代码在场景里运行，例如多方块成型；期间 World.isRemote 为 false，音效 / 粒子 / 数据包被丢弃。
scene.withWorld(world -> { wandManager.formInfusionAltar(world, x, y, z); return null; });
// 每帧：当前 PoseStack 下 1 单位 = 1 格，满亮度。
scene.render(poseStack, bufferSource, partialTick, yaw, pitch);
```

- `setBlock` 精确放置，不触发放置回调和邻居更新；方块在该 metadata 有 TileEntity 时同时创建新的原版 TileEntity。
- 静态方块几何用原版方块渲染器按场景内邻居捕获，场景改变后才重建；TESR 每帧捕获，`yaw` / `pitch` 决定朝向相机的原版效果（节点等）。渲染后旧版视角全局状态交还当前宿主世界。
- `minecraft` 命名空间的方块用宿主模型绘制；流体不绘制。
- 单个方块或 TileEntity 渲染失败时跳过，在场景改变前只记录一次 `SCENE_RENDER` 诊断。

## 诊断和验收

运行 `/mfclapi`（权限等级 2）查看 API 版本、实际旧 mod ID、支持的转换器、旧注册表数量和最近 5 条 API 故障。`runtime.diagnostics()` 保留最近 64 条结构化故障；`LegacyAccessException.code()` 区分 `MLA_BIND`、`MLA_INVOKE`、`REGISTRY`、`STACK_IMPORT`、`STACK_EXPORT`、`MAPPING_IMPORT`、`MAPPING_EXPORT`。原始异常作为 cause 保留以便定位调用路径。

测试覆盖隔离域同名类、重载 / 继承 / 私有成员、final 保护、数组、错误描述符、跨运行时 / 伪造引用、线程和生命周期、就绪回调、诊断容量，以及真实 1.7.10 ItemStack / 注册表 / 原始 NBT。客户端 `-PmfclApiSmokeTest` 验收独立 API ServiceLoader、真实现代堆转换、客户端和集成服务器世界身份、跨线程拒绝及卸载失效，报告写入游戏目录 `logs/mfcl/api-smoke.json`。

并行运行游戏时，应使用独立的 Gradle 输出及 project cache，避免覆盖正在运行的开发类。独立依赖工具的配置、验证和来源记录见 [Legacy Dependency Resolver](../tools/legacy-dependency-resolver/README.md)。
# 专用实体宿主

`LegacyRuntime.entityHosts()` 提供 `LegacyEntityHosts`（先检查 `LegacyFeatures.ENTITY_HOSTS`）。扩展模组应在 `MfclApi.whenReady` 注册精确的旧版实体二进制类名；工厂只在服务端运行，返回尚未加入世界的现代 `Entity`，也可以返回 `null` 使用 MFCL 的普通旧版实体宿主。

```java
MfclApi.whenReady(runtime -> {
    if (!runtime.supports(LegacyFeatures.ENTITY_HOSTS)) return;
    runtime.entityHosts().register("example.old.EntityCreature", (world, original) -> {
        // MY_ENTITY 是扩展模组自己注册、带属性和渲染器的现代 EntityType。
        return MY_ENTITY.get().create((ServerLevel) world);
    });
});
```

MFCL 将旧实体的位置、朝向和速度复制给新宿主，并建立双方的身份和查询关系。工厂中的 `original` 仅在回调内有效；之后可以在宿主所在服务端线程上调用 `original(host)` 获取当前绑定。调用 `sync(host)` 将宿主的位置、速度、朝向及生命值写回旧实体，适合由现代实体负责 AI 的情况。旧实体的 AI 不会自动执行。

扩展模组负责注册现代实体类型、属性和渲染器，以及实现自己的 AI、伤害、掉落和网络同步。要跨存档保留旧实体，宿主保存时存储 `save(host)` 返回的字节数组和原始类名，重新加载后在服务端世界可用时调用 `restore(host, className, bytes)`。客户端渲染需要旧实体时，由扩展模组自行同步并恢复客户端所需的数据；这个 API 目前不提供客户端旧实体绑定。工厂在旧实体生成及 MFCL 旧实体刷怪笼模板生成时调用；已有的普通宿主不会自动替换。

关闭注册句柄只影响后续生成；对相同类的重复注册会失败。不要在工厂中添加实体到世界、保留工厂借用的 `LegacyObject`，或从其他线程访问游戏实体。
