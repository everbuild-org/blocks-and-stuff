package org.everbuild.blocksandstuff.recipes

import net.kyori.adventure.key.Key
import net.minestom.server.MinecraftServer
import net.minestom.server.event.player.PlayerSpawnEvent
import net.minestom.server.instance.block.BlockManager
import net.minestom.server.network.packet.client.play.ClientClickWindowButtonPacket
import net.minestom.server.recipe.Recipe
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
import org.everbuild.twaddle.data_driven.resource.DataSource
import org.slf4j.LoggerFactory
import java.util.function.Supplier

class RecipeRegistrations {
    private val logger = LoggerFactory.getLogger(RecipeRegistrations::class.java)

    val recipeNamespaces = mutableListOf<String>()
    private val recipeSources = mutableListOf<DataSource>()
    private var recipeDefinitions: Supplier<out Map<Key, RecipeModel>>? = null
    private var loadedRecipes: List<Recipe> = emptyList()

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
        recipeDefinitions = definitions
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

        replaceRecipes()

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
     */
    fun reload() {
        itemController?.let { RecipeFactory.itemController = it }
        stashController?.let { RecipeFactory.stashController = it }
        replaceRecipes()
        logger.info("Reloaded ${loadedRecipes.size} recipes.")
    }

    private fun replaceRecipes() {
        val recipes = RecipeLoader.loadRecipes(
            recipeNamespaces.toSet(),
            recipeSources,
            recipeDefinitions?.get().orEmpty()
        )
        val manager = MinecraftServer.getRecipeManager()
        loadedRecipes.forEach(manager::removeRecipe)
        recipes.forEach(manager::addRecipe)
        loadedRecipes = recipes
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
