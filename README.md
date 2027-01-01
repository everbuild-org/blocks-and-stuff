<p style="text-align: center; margin-top: 40px;width: 100%;" align="center">
    <img src="./.github/blocksandstuff.png" style="width: 400px; margin: 0 auto;" />
    <p style="opacity: 90%;margin-top: -3px" align="center">Common Block & Fluid Implementations for Minestom</p>
</p>

---

<!-- TAG_REPLACEMENT -->
[![Supported Block Placement Rules](https://img.shields.io/badge/Supported_Block_Placement_Rules-100%25-green?style=for-the-badge)](TODO.md) [![Latest Version](https://img.shields.io/badge/Latest_Version-2.3.0--RELEASE-green?style=for-the-badge)](https://mvn.everbuild.org/#/public/org/everbuild/blocksandstuff)
<!-- /TAG_REPLACEMENT -->

This library provides a set of common implementations for blocks and fluids tailored for the Minestom framework. Its
purpose is to simplify and standardize the management of these entities in Minestom projects. By using this
library, developers can save time and focus on the unique aspects of their projects while relying on tested and reusable
components for core world functionalities.

### Key Features:

- **Blocks, Fluids & Recipes**: Easy-to-use APIs for enabling block placement, handlers, recipes, and fluid simulation for vanilla or custom blocks.
- **Efficiency**: Optimized solutions built to integrate seamlessly with the Minestom framework.
- **Flexibility**: Highly customizable implementations allowing developers to selectively include only the features they need.

See the sections below for installation instructions, versioning details, and contribution guidelines.

# Table of Contents

- [Installation & Usage](#installation--usage)
- [Versioning](#versioning)
- [Contributing](#contributing)
- [License](#license)

# Installation & Usage

Blocks-and-Stuff is split into five modules:
- `blocksandstuff-common` contains common APIs for blocksandstuff and your own code to communicate
- `blocksandstuff-blocks` contains block implementations, both placement and interaction
- `blocksandstuff-redstone` contains the event-driven redstone engine and vanilla components.
- `blocksandstuff-fluids` contains fluid implementations.
- `blocksandstuff-recipes` contains recipe implementations, although without the actual recipes themselves.

The latest version is always published to our maven repository at [mvn.everbuild.org](https://mvn.everbuild.org/#/public/org/everbuild/blocksandstuff). On the page of the maven repository, you can check the latest version and inclusion information.

After including the module you want to use:

## Common API
> Artifact: `org.everbuild.blocksandstuff:blocksandstuff-common`

There are four parts to the common API:

**Dropped Items**: Implement the `DroppedItemFactory` and register it with
```kt
DroppedItemFactory.current = yourFactory
```
to customize item dropping behavior. The default implementation is `DefaultDroppedItemFactory`.

**Tags**: Some block placement rules require tags that are not present in vanilla. Sometimes, you may want to change these tags. For this, you may override the `blocksandstuff/block/<your-tag>.json` files in your resources. See [some default tags](blocksandstuff-blocks/src/main/resources/blocksandstuff/block) as an example.

**Instance Options**: Want to customize game-rules and similar options? Use the `InstanceOptions` class to set them:
```kt
val options = InstanceOptionsProvider.getForInstance(instance)
options.randomTickSpeed = 10
```

**Block Inventory**: The `BlockInventory` class is a convenient way to manage block inventories. Define a `BlockInventoryArchetype` and attach to a `BlockHandler` using the `BlockInventoryHolder`-interface. See furnaces as [an](blocksandstuff-recipes/src/main/kotlin/org/everbuild/blocksandstuff/recipes/smelting/FurnaceArchetype.kt) [example](blocksandstuff-recipes/src/main/kotlin/org/everbuild/blocksandstuff/recipes/smelting/AbstractSmeltingHandler.kt).

## Blocks API
> Artifact: `org.everbuild.blocksandstuff:blocksandstuff-blocks`

Use the following code-snippet to initialize all implemented vanilla behaviour:
```kt
// Register all default block placement rules
BlockPlacementRuleRegistrations.registerDefault()

// Register all default block behaviors
BlockBehaviorRuleRegistrations.registerDefault()

// Register container block handlers
ContainerRegistrations.registerDefault()

// Pick-Block behaviour
PlayerPickBlockHandler.enable()
```

You can exclude blocks by putting a list of them as parameters to the `registerDefault` methods. You can also only register specific handlers using the `register` methods.

Random ticking is provided by Twaddle's `twaddle-random-ticking` module, not by this library.
`BlockBehaviorRuleRegistrations.registerDefault()` installs the global random-tick node and keeps
`InstanceOptions.randomTickSpeed` in sync with Minestom. If you register behaviour groups manually via `register(...)`,
call `BlockBehaviorRuleRegistrations.registerRandomTickingGlobally()` yourself.

## Redstone API
> Artifact: `org.everbuild.blocksandstuff:blocksandstuff-redstone`

Register the vanilla redstone components and enable the per-instance simulator:
```kt
RedstoneRegistrations.registry.registerVanillaComponents()
RedstoneRegistrations.enable()
```

## Fluids API
> Artifact: `org.everbuild.blocksandstuff:blocksandstuff-fluids`

> [!WARNING]
> The fluid API is not stable, very slow, and will be changed in the future. As a discouragement, no docs are provided as of now.

# Recipes API
> Artifact: `org.everbuild.blocksandstuff:blocksandstuff-recipes`

## Upgrade an existing server

1. Keep your recipe JSON and its `recipeNamespace(...)` registration. You don't need to move the files or set up Twaddle yourself.
2. Remove `fuels.json` and any `fuelNamespace(...)` or `fuelNamespaces` configuration. [Migrate custom fuels](#migrate-custom-fuels) to item components.
3. If you already manage recipes through Twaddle, [pass your own definitions](#recipes-you-load-yourself) instead of asking BAS to load the same files.

## Choose where recipes come from

BAS registers recipes at startup. Vanilla fuels work without a vanilla datapack, but BAS only registers the recipes you supply.

| Your recipes are in… | Use |
| --- | --- |
| Your project's resources | [`recipeNamespace(...)`](#recipes-bundled-with-your-server) |
| A folder or ZIP on disk | [`recipeSource(...)`](#recipes-in-a-folder-or-zip) |
| A registry your application loads | [`recipeDefinitions(...)`](#recipes-you-load-yourself) |

### Recipes bundled with your server

Put JSON under `src/main/resources/data/<namespace>/recipe/` and register the namespace. Nested directories work too. See the [example recipes](testserver/src/main/resources/data/everbuild/recipe).

```kt
RecipeRegistrations {
    recipeNamespace("everbuild")
}
```

```java
RecipeRegistrations.builder()
    .recipeNamespace("everbuild")
    .apply();
```

### Recipes in a folder or ZIP

Point `FolderSource` at the directory containing `data/`, such as `recipe-pack/data/everbuild/recipe/`. For a ZIP with the same layout, use `ZipSource(Path.of("recipes.zip"))`. Neither needs `pack.mcmeta`.

```java
import java.nio.file.Path;
import org.everbuild.twaddle.data_driven.resource.FolderSource;

RecipeRegistrations.builder()
    .recipeSource(new FolderSource(Path.of("recipe-pack")))
    .apply();
```

In Kotlin, call `recipeSource(FolderSource(Path.of("recipe-pack")))` inside `RecipeRegistrations { … }`.

### Recipes you load yourself

If your application already uses [Twaddle's data-driven loader](https://twaddle.asorda.net/modules/data-driven/), create and load your own `DataDriven<RecipeModel>` and bind it directly. BAS provides the path pattern and JSON loader:

```java
var recipes = new DataDriven<RecipeModel>();
var sources = DataSources.create(builder -> builder.addRegistry(recipes, registry ->
    registry.addFolder(RecipeLoader.getRecipePattern(), Path.of("recipe-pack"), RecipeLoader.dataLoader())
));

RecipeRegistrations.builder()
    .recipeDefinitions(recipes)
    .apply();

var result = sources.reloadBlocking();
if (!result.getSuccessful()) {
    throw new IllegalStateException("Could not load recipes: " + result.getDiagnostics());
}
```

In Kotlin, use `recipeDefinitions(recipes)`. If your recipes refer to custom items, pass your `ItemController` to `RecipeLoader.dataLoader(controller)`.

Binding a `DataDriven<RecipeModel>` reads its current snapshot during `apply()` and automatically applies every later successful snapshot publication. The supplier overload, `recipeDefinitions(() -> recipes.snapshot().getEntries())`, and the manual `reload()` method remain available for standalone setups. BAS re-evaluates supplied definitions on each `apply()` and `reload()`.

Call `reload()` on a `RecipeRegistrations` instance to re-evaluate its configured sources and definitions and replace the recipes that instance registered. Feature handlers are not registered again.

```kotlin
val registrations = RecipeRegistrations.builder()
    .recipeSource(FolderSource(Path.of("recipe-pack")))
registrations.apply()
// after changing recipe files:
registrations.reload()
```

Reload behavior:

- A failed source load, invalid/replaced recipe, or registration conflict leaves the previous recipe set intact; rolling back a failed replacement restores the prior recipes.
- A recipe file that fails to decode keeps its previously registered definition.
- Recipe replacement is serialized. Connected clients receive fresh recipe declarations and a full recipe book replacement; changed or removed recipes get new display IDs, while unchanged recipes keep their existing IDs.
- Active smelting operations keep their fuel burn but reset cooking progress when their recipe changes or disappears.
- Recipes registered independently of BAS are never removed or replaced.

### Combining recipe sources

BAS reads classpath recipes first, then explicit sources in the order you add them, then caller-supplied definitions. The last definition for a namespaced key wins. If you call `recipeNamespace(...)`, those namespaces filter all three. Without it, BAS skips classpath discovery and accepts any namespace from explicit sources and caller-supplied definitions.

BAS skips files it can't decode when it manages the loading. Set `-Dblocksandstuff.recipes.showErrors=true` to see which files were skipped.

## Migrate custom fuels

Vanilla fuel needs no replacement for `fuels.json`; BAS resolves the built-in burn times from the item's `minecraft:cooking_fuel` reference. For each old custom fuel entry, put its `burn_time` value on the item stack when you create it:

```kt
import net.minestom.server.component.DataComponents
import net.minestom.server.item.ItemStack
import net.minestom.server.item.Material
import net.minestom.server.item.component.CookingFuel

val customFuel = ItemStack.of(Material.PAPER)
    .with(DataComponents.COOKING_FUEL, CookingFuel(400, 1f))
```

If custom fuel stacks already exist in saved inventories, add the same component when you migrate those items, preserving their amount and other data.

### Override named fuel burn times

If you load integer providers with [Twaddle's datapack primitives](https://twaddle.asorda.net/modules/datapack-primitives/), initialize your provider registry yourself and pass a lookup at startup. For a `DataDriven<NumberProviderDeclaration<Int>>` named `cookingProviders`:

```kt
import org.everbuild.blocksandstuff.recipes.api.BurnTimeResolver

RecipeRegistrations {
    recipeNamespace("everbuild")
    burnTimeResolver(BurnTimeResolver.fromProviders(cookingProviders::get))
}
```

```java
RecipeRegistrations.builder()
    .recipeNamespace("everbuild")
    .burnTimeResolver(BurnTimeResolver.fromProviders(cookingProviders::get))
    .apply();
```

The furnace calls your lookup on each refuel, so `DataDriven::get` sees provider reloads. A provider such as `minecraft:cooking/time_coal` returns the final duration in ticks for that furnace. A missing provider falls back to the built-in map; zero disables that fuel. Literal durations bypass the lookup. Pass a context factory to `fromProviders` if your providers need more than the instance's environment attributes.

## Other registration options

Use `addRegistration(...)` or `removeRegistration(...)` to choose which handlers BAS installs. Set `itemController(...)` for custom items in BAS-managed recipes and `stashController(...)` to customize where returned items go.

# Versioning

We're using Semantic Versioning for this project:
- **MAJOR version**: Incremented for incompatible API changes.
- **MINOR version**: Incremented for new features introduced in a backward-compatible manner.
- **PATCH version**: Incremented for backward-compatible bug fixes.
  For versions prior to `1.0.0`, the rules above are considered more flexible. Breaking changes may be introduced in
  minor versions, so it is important to keep this in mind when using pre-production versions of the library.

# Contributing

We welcome contributions to this project! If you'd like to help improve the library, follow these steps to get started:

### Steps to Contribute

1. **Fork the Repository**: Start by forking the repository to your own GitHub account.
2. **Clone the Repository**: Clone your forked repository to your local machine:
   ```bash
   git clone https://github.com/<your-username>/repository-name.git
   ```
3. **Create a Branch**: Work on a new branch specific to your feature or bug fix:
   ```bash
   git checkout -b feature-or-fix-name
   ```
4. **Write Clear Commit Messages**: Make sure your commit messages are clear and concise. We're trying to adhere to
   the [conventional commits specification](https://www.conventionalcommits.org/en/v1.0.0/)
5. **Conforming to Guidelines**: Ensure that your code follows the existing style and structure of the repository.
   Adhere to any guidelines defined in the project.
6. **Run Tests**: Before submitting a pull request, ensure your changes do not break existing functionality by running
   the tests (if applicable).
7. **Submit a Pull Request**: Push your branch to your forked repository and create a pull request against the main
   branch of this project. Please describe your intent clearly here.

### Code of Conduct

Please make sure you read and adhere to our [Code of Conduct](CODE_OF_CONDUCT.md) when contributing.

### Suggestions and Issues

If you have ideas for improvements or encounter a bug, feel free to open an issue in the issue tracker or [contact us via
discord](https://dc.asorda.net).

We appreciate your contributions, and thank you for making this library better!

# License

This project is licensed under the [MIT License](LICENSE).

This means you are free to use, modify, and distribute the library in your own projects, whether they are private or
commercial, provided that you include a copy of the MIT license.

For more detailed information, please refer to the [LICENSE](LICENSE) file in the repository.

- - -

If you use and/or appreciate this library, we'd appreciate it if you could quickly star it. Also, we'd love to see what you
build with it! Please reach out to us if you have any questions or feedback.
