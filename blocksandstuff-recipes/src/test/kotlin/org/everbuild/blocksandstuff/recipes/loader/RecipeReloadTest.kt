package org.everbuild.blocksandstuff.recipes.loader

import net.minestom.server.MinecraftServer
import net.minestom.server.entity.Player
import net.minestom.server.item.ItemStack
import net.minestom.server.item.Material
import net.minestom.server.network.ConnectionState
import net.minestom.server.network.packet.server.CachedPacket
import net.minestom.server.network.packet.server.play.DeclareRecipesPacket
import net.minestom.server.recipe.RecipeBookCategory
import org.everbuild.blocksandstuff.recipes.RecipeRegistrations
import org.everbuild.blocksandstuff.recipes.ingredient
import org.everbuild.blocksandstuff.recipes.initRecipeServer
import org.everbuild.blocksandstuff.recipes.smelting.furnace.FurnaceRecipe
import org.everbuild.twaddle.data_driven.DataDriven
import org.everbuild.twaddle.data_driven.resource.FolderSource
import org.everbuild.twaddle.data_driven.source.DataSources
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import org.mockito.kotlin.mock
import java.nio.file.Files
import java.nio.file.Path

class RecipeReloadTest {
    @Test
    fun `bound data driven registry automatically replaces recipes on snapshot publication`(@TempDir pack: Path) {
        initRecipeServer()
        val recipeFile = pack.resolve("data/reload_data_driven/recipe/iron.json")
        Files.createDirectories(recipeFile.parent)
        Files.writeString(recipeFile, smeltingRecipe("gold_ingot"))

        val registry = DataDriven<RecipeModel>()
        val registrations = RecipeRegistrations.builder()
            .disableRegistrations()
            .recipeDefinitions(registry)
        registrations.apply()

        val sources = DataSources {
            registry via { addFolder(RecipeLoader.recipePattern, pack, RecipeLoader.dataLoader()) }
        }
        assertTrue(sources.reloadBlocking().successful)

        val initial = MinecraftServer.getRecipeManager().recipes.filterIsInstance<FurnaceRecipe>().single()
        assertEquals(ItemStack.of(Material.GOLD_INGOT), initial.result)

        Files.writeString(recipeFile, smeltingRecipe("copper_ingot"))
        assertTrue(sources.reloadBlocking().successful)

        val reloaded = MinecraftServer.getRecipeManager().recipes.filterIsInstance<FurnaceRecipe>().single()
        assertEquals(ItemStack.of(Material.COPPER_INGOT), reloaded.result)
    }

    @Test
    fun `decode failure preserves the previously registered recipe`(@TempDir pack: Path) {
        initRecipeServer()
        val recipeFile = pack.resolve("data/reload_failure/recipe/iron.json")
        Files.createDirectories(recipeFile.parent)
        Files.writeString(recipeFile, smeltingRecipe("gold_ingot"))

        val registrations = RecipeRegistrations.builder()
            .disableRegistrations()
            .recipeSource(FolderSource(pack))
        registrations.apply()

        val initial = MinecraftServer.getRecipeManager().recipes.filterIsInstance<FurnaceRecipe>().single()
        assertEquals(ItemStack.of(Material.GOLD_INGOT), initial.result)

        Files.writeString(recipeFile, """{"type":"minecraft:unsupported"}""")
        registrations.reload()

        val preserved = MinecraftServer.getRecipeManager().recipes.filterIsInstance<FurnaceRecipe>().single()
        assertTrue(preserved === initial)
        assertEquals(ItemStack.of(Material.GOLD_INGOT), preserved.result)
    }

    @Test
    fun `reload leaves independently registered recipes untouched`(@TempDir pack: Path) {
        initRecipeServer()
        val independent = FurnaceRecipe(
            ingredient(Material.RAW_GOLD),
            ItemStack.of(Material.GOLD_INGOT),
            0f,
            null,
            RecipeBookCategory.FURNACE_MISC,
            200,
        )
        val recipeManager = MinecraftServer.getRecipeManager()
        recipeManager.addRecipe(independent)
        val recipeFile = pack.resolve("data/reload_independent/recipe/iron.json")
        Files.createDirectories(recipeFile.parent)
        Files.writeString(recipeFile, smeltingRecipe("iron_ingot"))

        val registrations = RecipeRegistrations.builder()
            .disableRegistrations()
            .recipeSource(FolderSource(pack))
        registrations.apply()
        Files.writeString(recipeFile, smeltingRecipe("copper_ingot"))
        registrations.reload()

        assertTrue(independent in recipeManager.recipes)
        val reloaded = recipeManager.recipes
            .filterIsInstance<FurnaceRecipe>()
            .single { it !== independent }
        assertEquals(ItemStack.of(Material.COPPER_INGOT), reloaded.result)
    }

    @Test
    fun `changed recipes invalidate display ids and recipe declarations`(@TempDir pack: Path) {
        initRecipeServer()
        val recipeFile = pack.resolve("data/reload_client/recipe/iron.json")
        Files.createDirectories(recipeFile.parent)
        Files.writeString(recipeFile, craftingRecipe("gold_block"))

        val registrations = RecipeRegistrations.builder()
            .disableRegistrations()
            .recipeSource(FolderSource(pack))
        registrations.apply()
        val manager = MinecraftServer.getRecipeManager()
        val cachedDeclarations = manager.getDeclareRecipesPacket() as CachedPacket
        cachedDeclarations.packet(ConnectionState.PLAY)
        assertTrue(cachedDeclarations.isValid)
        val oldDisplayId = manager.createRecipeBookResetPacket(mock<Player>()).entries.single().displayId

        registrations.reload()
        assertTrue(cachedDeclarations.isValid)
        assertEquals(oldDisplayId, manager.createRecipeBookResetPacket(mock<Player>()).entries.single().displayId)

        Files.writeString(recipeFile, craftingRecipe("copper_block"))
        registrations.reload()

        assertFalse(cachedDeclarations.isValid)
        val newDisplayId = manager.createRecipeBookResetPacket(mock<Player>()).entries.single().displayId
        assertFalse(oldDisplayId == newDisplayId)
        assertNull(manager.getRecipeDisplay(oldDisplayId, null))
        assertNotNull(manager.getRecipeDisplay(newDisplayId, null))

        assertNotNull(cachedDeclarations.packet(ConnectionState.PLAY) as DeclareRecipesPacket)
        assertTrue(cachedDeclarations.isValid)
    }

    private fun craftingRecipe(result: String) = """
        {
          "type": "minecraft:crafting_shaped",
          "pattern": ["AA", "AA"],
          "key": {"A": "minecraft:oak_planks"},
          "result": {"id": "minecraft:$result"}
        }
    """.trimIndent()

    private fun smeltingRecipe(result: String) = """
        {
          "type": "minecraft:smelting",
          "ingredient": "minecraft:raw_iron",
          "result": {"id": "minecraft:$result"},
          "cookingtime": 200
        }
    """.trimIndent()
}
