package org.everbuild.blocksandstuff.recipes.loader

import net.kyori.adventure.key.Key
import net.minestom.server.MinecraftServer.getRecipeManager
import net.minestom.server.recipe.Recipe
import org.everbuild.blocksandstuff.recipes.RecipeFactory
import org.everbuild.blocksandstuff.recipes.SerializationFactory
import org.everbuild.blocksandstuff.recipes.api.ItemController
import org.everbuild.twaddle.data_driven.DataDriven
import org.everbuild.twaddle.data_driven.loading.DataLoader
import org.everbuild.twaddle.data_driven.pattern.PackFolderPattern
import org.everbuild.twaddle.data_driven.pattern.ResourcePattern
import org.everbuild.twaddle.data_driven.resource.DataSource
import org.everbuild.twaddle.data_driven.source.DataSources
import org.slf4j.LoggerFactory

object RecipeLoader {
    private val logger = LoggerFactory.getLogger(RecipeLoader::class.java)

    /** Maps recipe file paths under `data/<namespace>/recipe/` to their namespaced keys. */
    @get:JvmStatic
    val recipePattern: ResourcePattern = PackFolderPattern().resource("recipe", ".json")

    var showErrors: Boolean = System.getProperty("blocksandstuff.recipes.showErrors")?.toBoolean() ?: false

    /** Decodes BAS recipe JSON for callers that manage their own Twaddle registry. */
    @JvmStatic
    @JvmOverloads
    fun dataLoader(itemController: ItemController = RecipeFactory.itemController): DataLoader<RecipeModel> {
        val json = SerializationFactory.json(itemController)
        return DataLoader { resource ->
            try {
                json.decodeFromString<RecipeModel>(resource.text())
            } catch (failure: Exception) {
                throw IllegalArgumentException("${resource.origin}: ${failure.message}", failure)
            }
        }
    }

    fun loadAllRecipes(namespace: String) {
        loadRecipes(setOf(namespace), emptyList()).forEach(getRecipeManager()::addRecipe)
    }

    internal data class RecipeDefinitionLoadResult(
        val definitions: Map<Key, RecipeModel>,
        val failedKeys: Set<Key>,
    )

    internal fun loadRecipes(
        namespaces: Set<String>,
        sources: List<DataSource>,
        supplied: Map<Key, RecipeModel> = emptyMap(),
    ): List<Recipe> {
        val definitions = loadRecipeDefinitions(namespaces, sources).definitions.toMutableMap()
        supplied.forEach { (key, recipe) ->
            if (namespaces.isEmpty() || key.namespace() in namespaces) definitions[key] = recipe
        }
        return definitions.values.map(RecipeFactory::create)
    }

    internal fun loadRecipeDefinitions(
        namespaces: Set<String>,
        sources: List<DataSource>,
    ): RecipeDefinitionLoadResult {
        if (namespaces.isEmpty() && sources.isEmpty()) return RecipeDefinitionLoadResult(emptyMap(), emptySet())

        val pattern = object : ResourcePattern {
            override fun key(path: String) = recipePattern.key(path)
                ?.takeIf { namespaces.isEmpty() || it.namespace() in namespaces }
        }
        val recipes = DataDriven<Result<RecipeModel>>()
        val decoder = dataLoader()
        val loader = DataLoader { resource ->
            try {
                Result.success(decoder.load(resource))
            } catch (failure: IllegalArgumentException) {
                Result.failure(failure)
            }
        }
        val coordinator = DataSources {
            recipes via {
                if (namespaces.isNotEmpty()) addClasspath(pattern, RecipeLoader::class, loader)
                sources.forEach { addSource(it, pattern, loader) }
            }
        }
        val result = coordinator.reloadBlocking()
        check(result.successful) {
            result.diagnostics.joinToString("\n") { it.message }
        }
        result.diagnostics.forEach { logger.debug(it.message) }

        var failures = 0
        val failedKeys = mutableSetOf<Key>()
        val definitions = buildMap {
            recipes.snapshot().entries.forEach { (key, recipe) ->
                val definition = recipe.getOrElse {
                    failures++
                    failedKeys += key
                    if (showErrors) logger.warn("Could not load recipe $key from ${it.message}")
                    return@forEach
                }
                put(key, definition)
            }
        }
        if (failures > 0 && !showErrors) {
            logger.warn(
                "Could not load $failures recipes. " +
                    "Set the system property 'blocksandstuff.recipes.showErrors=true' for details."
            )
        }
        return RecipeDefinitionLoadResult(definitions, failedKeys)
    }
}
