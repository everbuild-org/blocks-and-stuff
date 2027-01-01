package org.everbuild.blocksandstuff.recipes.loader

import net.minestom.server.MinecraftServer
import net.minestom.server.item.ItemStack
import net.minestom.server.item.Material
import org.everbuild.blocksandstuff.recipes.RecipeRegistrations
import org.everbuild.blocksandstuff.recipes.initRecipeServer
import org.everbuild.blocksandstuff.recipes.smelting.furnace.FurnaceRecipe
import org.everbuild.twaddle.data_driven.DataDriven
import org.everbuild.twaddle.data_driven.resource.FolderSource
import org.everbuild.twaddle.data_driven.resource.ZipSource
import org.everbuild.twaddle.data_driven.source.DataSources
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class RecipeLoaderTest {
    @Test
    fun `existing classpath recipes still load without a vanilla datapack`() {
        initRecipeServer()
        RecipeRegistrations.builder()
            .disableRegistrations()
            .recipeNamespace("bas_recipe_test")
            .apply()

        val recipe = MinecraftServer.getRecipeManager().recipes.filterIsInstance<FurnaceRecipe>().single()
        assertTrue(recipe.matches(ItemStack.of(Material.RAW_IRON)))
        assertEquals(ItemStack.of(Material.IRON_INGOT), recipe.result)
    }

    @Test
    fun `caller managed definitions override recipes with the same classpath key`(@TempDir pack: Path) {
        initRecipeServer()
        val override = pack.resolve("data/bas_recipe_test/recipe/iron.json")
        val excluded = pack.resolve("data/another_namespace/recipe/iron.json")
        Files.createDirectories(override.parent)
        Files.createDirectories(excluded.parent)
        Files.writeString(override, smeltingRecipe("gold_ingot"))
        Files.writeString(excluded, smeltingRecipe("copper_ingot"))

        val definitions = DataDriven<RecipeModel>()
        val result = DataSources {
            definitions via { addFolder(RecipeLoader.recipePattern, pack, RecipeLoader.dataLoader()) }
        }.reloadBlocking()
        assertTrue(result.successful)
        assertEquals(2, definitions.snapshot().entries.size)

        RecipeRegistrations.builder()
            .disableRegistrations()
            .recipeNamespace("bas_recipe_test")
            .recipeDefinitions { definitions.snapshot().entries }
            .apply()

        val recipe = MinecraftServer.getRecipeManager().recipes.filterIsInstance<FurnaceRecipe>().single()
        assertTrue(recipe.matches(ItemStack.of(Material.RAW_IRON)))
        assertEquals(ItemStack.of(Material.GOLD_INGOT), recipe.result)
    }

    @Test
    fun `later recipe sources override a nested recipe by its namespaced path`(@TempDir packs: Path) {
        initRecipeServer()
        val folder = packs.resolve("base")
        val path = "data/fixture/recipe/metals/iron.json"
        val base = folder.resolve(path)
        Files.createDirectories(base.parent)
        Files.writeString(base, smeltingRecipe("iron_ingot"))
        Files.writeString(base.resolveSibling("unsupported.json"), """{"type":"minecraft:unsupported"}""")

        val zip = packs.resolve("override.zip")
        ZipOutputStream(Files.newOutputStream(zip)).use { output ->
            output.putNextEntry(ZipEntry(path))
            output.write(smeltingRecipe("gold_ingot").toByteArray())
            output.closeEntry()
        }

        RecipeRegistrations.builder()
            .disableRegistrations()
            .recipeSource(FolderSource(folder))
            .recipeSource(ZipSource(zip))
            .apply()

        val recipe = MinecraftServer.getRecipeManager().recipes.filterIsInstance<FurnaceRecipe>().single()
        assertTrue(recipe.matches(ItemStack.of(Material.RAW_IRON)))
        assertEquals(ItemStack.of(Material.GOLD_INGOT), recipe.result)
    }

    @Test
    fun `reload replaces recipes from changed sources`(@TempDir pack: Path) {
        initRecipeServer()
        val recipeFile = pack.resolve("data/reload_test/recipe/iron.json")
        Files.createDirectories(recipeFile.parent)
        Files.writeString(recipeFile, smeltingRecipe("gold_ingot"))

        val registrations = RecipeRegistrations.builder()
            .disableRegistrations()
            .recipeSource(FolderSource(pack))
        registrations.apply()

        val initial = MinecraftServer.getRecipeManager().recipes.filterIsInstance<FurnaceRecipe>().single()
        assertEquals(ItemStack.of(Material.GOLD_INGOT), initial.result)

        Files.writeString(recipeFile, smeltingRecipe("copper_ingot"))
        registrations.reload()

        val reloaded = MinecraftServer.getRecipeManager().recipes.filterIsInstance<FurnaceRecipe>().single()
        assertTrue(reloaded.matches(ItemStack.of(Material.RAW_IRON)))
        assertEquals(ItemStack.of(Material.COPPER_INGOT), reloaded.result)
    }

    private fun smeltingRecipe(result: String) = """
        {
          "type": "minecraft:smelting",
          "ingredient": "minecraft:raw_iron",
          "result": {"id": "minecraft:$result"},
          "cookingtime": 200
        }
    """.trimIndent()
}
