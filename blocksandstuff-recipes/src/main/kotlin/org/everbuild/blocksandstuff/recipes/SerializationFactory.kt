package org.everbuild.blocksandstuff.recipes

import kotlinx.serialization.json.Json
import kotlinx.serialization.modules.SerializersModule
import org.everbuild.blocksandstuff.recipes.api.ItemController
import org.everbuild.blocksandstuff.recipes.impl.ItemControllerImpl
import org.everbuild.blocksandstuff.recipes.serializer.ingredient.IngredientItemStackSerializer
import org.everbuild.blocksandstuff.recipes.serializer.ingredient.IngredientMaterialSerializer
import org.everbuild.blocksandstuff.recipes.serializer.ingredient.IngredientTagSerializer
import org.everbuild.blocksandstuff.recipes.serializer.ingredient.RecipeIngredient
import org.everbuild.blocksandstuff.recipes.serializer.ingredient.RecipeIngredientSerializer
import org.everbuild.blocksandstuff.recipes.serializer.stack.ItemStackRecipeResult
import org.everbuild.blocksandstuff.recipes.serializer.stack.ItemStackResultSerializer

object SerializationFactory {

    fun json(itemController: ItemController = ItemControllerImpl): Json {
        return Json {
            ignoreUnknownKeys = true
            serializersModule = SerializersModule {
                contextual(
                    ItemStackRecipeResult::class,
                    ItemStackResultSerializer(itemController)
                )
                contextual(
                    RecipeIngredient.MaterialItem::class,
                    IngredientMaterialSerializer(itemController)
                )
                contextual(
                    RecipeIngredient.Tag::class,
                    IngredientTagSerializer(itemController)
                )
                contextual(
                    RecipeIngredient.Stack::class,
                    IngredientItemStackSerializer(itemController)
                )
                contextual(
                    RecipeIngredient::class,
                    RecipeIngredientSerializer(itemController)
                )
            }
        }
    }
}
