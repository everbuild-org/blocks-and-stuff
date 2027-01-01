package org.everbuild.blocksandstuff.recipes

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import net.kyori.adventure.key.Key
import net.minestom.server.MinecraftServer
import net.minestom.server.event.player.PlayerSpawnEvent
import net.minestom.server.instance.block.BlockManager
import net.minestom.server.network.packet.client.play.ClientClickWindowButtonPacket
import net.minestom.server.network.packet.server.CachedPacket
import net.minestom.server.recipe.Recipe
import net.minestom.server.recipe.RecipeManager
import org.everbuild.blocksandstuff.recipes.api.BurnTimeResolver
import org.everbuild.blocksandstuff.recipes.api.ItemController
import org.everbuild.blocksandstuff.recipes.api.StashController
import org.everbuild.blocksandstuff.recipes.cartography.CartographyTableHandler
import org.everbuild.blocksandstuff.recipes.grid.CraftingTableHandler
import org.everbuild.blocksandstuff.recipes.grid.PlayerInventoryCraftingGridService
import org.everbuild.blocksandstuff.recipes.loom.LoomHandler
import org.everbuild.blocksandstuff.recipes.loader.RecipeLoader
import org.everbuild.blocksandstuff.recipes.loader.RecipeModel
import org.everbuild.blocksandstuff.recipes.smelting.blast_furnace.BlastFurnaceHandler
import org.everbuild.blocksandstuff.recipes.smelting.furnace.FurnaceHandler
import org.everbuild.blocksandstuff.recipes.smelting.smoker.SmokerHandler
import org.everbuild.blocksandstuff.recipes.smithing.SmithingTableHandler
import org.everbuild.blocksandstuff.recipes.stonecutting.StonecutterHandler
import org.everbuild.blocksandstuff.recipes.util.InventoryButtonClickListener
import org.everbuild.twaddle.data_driven.DataDriven
import org.everbuild.twaddle.data_driven.resource.DataSource
import org.slf4j.LoggerFactory
import java.util.function.Supplier

class RecipeRegistrations {
    private val logger = LoggerFactory.getLogger(RecipeRegistrations::class.java)

    val recipeNamespaces = mutableListOf<String>()
    private val recipeSources = mutableListOf<DataSource>()
    private var recipeDefinitions: Supplier<out Map<Key, RecipeModel>>? = null
    private var boundRecipeRegistry: DataDriven<RecipeModel>? = null
    private var observerJob: Job? = null
    private var observerScope: CoroutineScope? = null
    private var lastObservedRevision: Long = -1L
    private var loadedDefinitions: Map<Key, RecipeModel> = emptyMap()
    private var loadedRecipes: Map<Key, Recipe> = emptyMap()
    private val recipeLock = Any()

    val registrations = FeatureRegistration.entries.toMutableList()

    var itemController: ItemController? = null
    var stashController: StashController? = null
    private var burnTimeResolver: BurnTimeResolver? = null

    /**
     * Adds a Twaddle source for JSON files under `data/<namespace>/recipe/`.
     * Later sources override earlier recipes with the same key.
     * When recipe namespaces are configured, they also filter these sources.
     */
    fun recipeSource(source: DataSource): RecipeRegistrations {
        recipeSources.add(source)
        return this
    }

    fun recipeNamespace(namespace: String): RecipeRegistrations {
        recipeNamespaces.add(namespace)
        return this
    }

    /**
     * Supplies caller-managed recipe definitions, read during [apply] and re-read on [reload].
     * Supplied definitions override file-backed recipes with the same key and respect the configured namespace filter.
     */
    fun recipeDefinitions(definitions: Supplier<out Map<Key, RecipeModel>>): RecipeRegistrations {
        stopObserver()
        boundRecipeRegistry = null
        recipeDefinitions = definitions
        return this
    }

    /**
     * Binds a Twaddle registry directly. The current snapshot is read during [apply], and every later
     * successful snapshot publication replaces the recipes managed by this registration instance.
     * Supplied definitions override file-backed recipes with the same key and respect the namespace filter.
     */
    fun recipeDefinitions(registry: DataDriven<RecipeModel>): RecipeRegistrations {
        if (boundRecipeRegistry !== registry) {
            stopObserver()
            lastObservedRevision = -1L
        }
        boundRecipeRegistry = registry
        recipeDefinitions = null
        return this
    }

    fun addRegistration(registration: FeatureRegistration): RecipeRegistrations {
        registrations.add(registration)
        return this
    }

    fun removeRegistration(registration: FeatureRegistration): RecipeRegistrations {
        registrations.remove(registration)
        return this
    }

    fun disableRegistrations(): RecipeRegistrations {
        registrations.clear()
        return this
    }

    fun itemController(controller: ItemController): RecipeRegistrations {
        itemController = controller
        return this
    }

    fun stashController(controller: StashController): RecipeRegistrations {
        stashController = controller
        return this
    }

    /** Supplies an optional override for named fuel burn times in BAS's smelting handlers. */
    fun burnTimeResolver(resolver: BurnTimeResolver): RecipeRegistrations {
        burnTimeResolver = resolver
        return this
    }

    fun apply() {
        itemController?.let { RecipeFactory.itemController = it }
        stashController?.let { RecipeFactory.stashController = it }

        synchronized(recipeLock) {
            val registry = boundRecipeRegistry
            val initialSnapshot = registry?.snapshot()
            val supplied = initialSnapshot?.entries ?: recipeDefinitions?.get().orEmpty()
            replaceRecipesLocked(supplied, initialSnapshot?.revision)
            if (registry != null) {
                startObserverLocked(registry, initialSnapshot?.revision ?: -1L)
            }
        }

        val blocks = MinecraftServer.getBlockManager()
        val resolver = burnTimeResolver
        registrations.forEach {
            if (it == FeatureRegistration.SMELTING && resolver != null) {
                registerSmelting(blocks, resolver)
            } else {
                it.applicator(blocks)
            }
        }

        MinecraftServer.getPacketListenerManager().setPlayListener(
            ClientClickWindowButtonPacket::class.java,
            InventoryButtonClickListener::inventoryButtonClickListener
        )

        logger.info("Registered ${registrations.size} recipe features, ${recipeNamespaces.size} recipe namespaces, and ${recipeSources.size} additional recipe sources.")
    }

    /**
     * Re-evaluates the configured recipe sources and definitions, replacing the recipes
     * previously registered by this instance. Feature handlers are not registered again.
     *
     * Replacement is serialized by an internal lock. Loading/decoding failures preserve existing
     * recipes, and a failed registration update rolls back to the previous recipe set. Recipe
     * removals and additions are applied under the lock, then connected clients receive updated
     * recipe declarations and a full recipe book replacement. Display IDs of changed or removed
     * recipes are invalidated; unchanged recipes keep their existing IDs.
     */
    fun reload() {
        itemController?.let { RecipeFactory.itemController = it }
        stashController?.let { RecipeFactory.stashController = it }
        synchronized(recipeLock) {
            val registry = boundRecipeRegistry
            val snapshot = registry?.snapshot()
            val supplied = snapshot?.entries ?: recipeDefinitions?.get().orEmpty()
            replaceRecipesLocked(supplied, snapshot?.revision)
            logger.info("Reloaded ${loadedRecipes.size} recipes.")
        }
    }

    private fun replaceRecipesLocked(
        supplied: Map<Key, RecipeModel>,
        registryRevision: Long?,
    ) {
        val namespaces = recipeNamespaces.toSet()
        val loadResult = RecipeLoader.loadRecipeDefinitions(namespaces, recipeSources)
        val previousModels = loadedDefinitions
        val previousRecipes = loadedRecipes
        val filteredSupplied = if (namespaces.isEmpty()) {
            supplied
        } else {
            supplied.filterKeys { it.namespace() in namespaces }
        }

        val effectiveModels = LinkedHashMap<Key, RecipeModel>()
        effectiveModels.putAll(loadResult.definitions)
        for (failedKey in loadResult.failedKeys) {
            if (failedKey in filteredSupplied) continue
            val previousModel = previousModels[failedKey] ?: continue
            effectiveModels[failedKey] = previousModel
            logger.warn("Keeping previously registered recipe $failedKey because reloading it failed.")
        }
        effectiveModels.putAll(filteredSupplied)

        val resolvedModels = LinkedHashMap<Key, RecipeModel>()
        val resolvedRecipes = LinkedHashMap<Key, Recipe>()
        for ((key, model) in effectiveModels) {
            val previousRecipe = previousRecipes[key]
            val previousModel = previousModels[key]
            if (previousRecipe != null && previousModel == model) {
                resolvedModels[key] = previousModel
                resolvedRecipes[key] = previousRecipe
                continue
            }
            try {
                val recipe = RecipeFactory.create(model)
                resolvedModels[key] = model
                resolvedRecipes[key] = recipe
            } catch (failure: Exception) {
                if (previousRecipe != null && previousModel != null) {
                    logger.warn("Keeping previously registered recipe $key because creating its replacement failed.", failure)
                    resolvedModels[key] = previousModel
                    resolvedRecipes[key] = previousRecipe
                } else {
                    logger.warn("Skipping recipe $key because creating it failed.", failure)
                }
            }
        }

        val manager = MinecraftServer.getRecipeManager()
        val removedRecipes = previousRecipes.filter { (key, oldRecipe) -> resolvedRecipes[key] !== oldRecipe }
        val addedRecipes = resolvedRecipes.filter { (key, newRecipe) -> previousRecipes[key] !== newRecipe }
        val externalRecipes = manager.recipes.toSet() - removedRecipes.values.toSet()
        val seenNewRecipes = HashSet<Recipe>()
        for ((key, recipe) in addedRecipes) {
            check(seenNewRecipes.add(recipe)) { "Recipe $key duplicates another recipe in the same reload." }
            check(!externalRecipes.contains(recipe)) { "Recipe $key conflicts with an already registered recipe." }
        }

        val removed = mutableListOf<Recipe>()
        val added = mutableListOf<Recipe>()
        try {
            for (recipe in removedRecipes.values) {
                manager.removeRecipe(recipe)
                removed += recipe
            }
            for (recipe in addedRecipes.values) {
                manager.addRecipe(recipe)
                added += recipe
            }
        } catch (failure: Throwable) {
            added.forEach(manager::removeRecipe)
            removed.forEach(manager::addRecipe)
            throw failure
        }

        loadedDefinitions = resolvedModels
        loadedRecipes = resolvedRecipes
        registryRevision?.let { lastObservedRevision = maxOf(lastObservedRevision, it) }
        if (removed.isNotEmpty() || added.isNotEmpty()) {
            syncRecipeClients(manager)
        }
        logger.info("Applied ${resolvedRecipes.size} recipes (${removed.size} removed, ${added.size} added).")
    }

    private fun startObserverLocked(
        registry: DataDriven<RecipeModel>,
        initialRevision: Long,
    ) {
        observerJob?.cancel()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        observerScope = scope
        observerJob = scope.launch {
            registry.snapshots.collect { snapshot ->
                if (snapshot.revision <= initialRevision) {
                    return@collect
                }
                try {
                    synchronized(recipeLock) {
                        if (snapshot.revision <= lastObservedRevision) return@synchronized
                        replaceRecipesLocked(snapshot.entries, snapshot.revision)
                    }
                } catch (failure: Exception) {
                    logger.error(
                        "Failed to apply recipe snapshot revision ${snapshot.revision}; keeping the previous recipes.",
                        failure,
                    )
                }
            }
        }
    }

    private fun stopObserver() {
        observerJob?.cancel()
        observerJob = null
        observerScope?.cancel()
        observerScope = null
    }

    private fun syncRecipeClients(manager: RecipeManager) {
        val declareRecipes = manager.getDeclareRecipesPacket()
        (declareRecipes as? CachedPacket)?.invalidate()
        val players = MinecraftServer.getConnectionManager().onlinePlayers
        for (player in players) {
            player.sendPacket(declareRecipes)
            player.sendPacket(manager.createRecipeBookResetPacket(player))
        }
        logger.debug("Synchronized recipes with ${players.size} online players.")
    }

    companion object {
        private fun registerSmelting(blocks: BlockManager, resolver: BurnTimeResolver?) {
            blocks.registerHandler("minecraft:furnace") { FurnaceHandler(resolver) }
            blocks.registerHandler("minecraft:blast_furnace") { BlastFurnaceHandler(resolver) }
            blocks.registerHandler("minecraft:smoker") { SmokerHandler(resolver) }
        }

        @JvmStatic
        fun builder() = RecipeRegistrations()

        operator fun invoke(builder: RecipeRegistrations.() -> Unit) {
            val reg = RecipeRegistrations()
            reg.builder()
            reg.apply()
        }

        enum class FeatureRegistration(val applicator: (blocks: BlockManager) -> Unit) {
            CRAFTING({ blocks ->
                MinecraftServer.getGlobalEventHandler().addListener(
                    PlayerSpawnEvent::class.java
                ) {
                    PlayerInventoryCraftingGridService(it.player)
                }

                blocks.registerHandler("minecraft:crafting_table", ::CraftingTableHandler)
            }),
            SMITHING({ blocks ->
                blocks.registerHandler("minecraft:smithing_table", ::SmithingTableHandler)
            }),
            SMELTING({ blocks -> registerSmelting(blocks, null) }),
            STONECUTTING({ blocks ->
                blocks.registerHandler("minecraft:stonecutter", ::StonecutterHandler)
            }),
            LOOM({ blocks ->
                blocks.registerHandler("minecraft:loom", ::LoomHandler)
            }),
            CARTOGRAPHY({ blocks ->
                blocks.registerHandler("minecraft:cartography_table", ::CartographyTableHandler)
            })
        }
    }
}
