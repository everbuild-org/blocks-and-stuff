package org.everbuild.blocksandstuff.recipes.smelting

import net.minestom.server.MinecraftServer
import net.minestom.server.coordinate.BlockVec
import net.minestom.server.instance.block.Block
import net.minestom.server.item.ItemStack
import net.minestom.server.item.Material
import org.everbuild.blocksandstuff.recipes.RecipeRegistrations
import org.everbuild.blocksandstuff.recipes.RecipeRegistrations.Companion.FeatureRegistration
import org.everbuild.blocksandstuff.recipes.api.BurnTimeResolver
import org.everbuild.blocksandstuff.recipes.initRecipeServer
import org.everbuild.blocksandstuff.recipes.smelting.FurnaceArchetype.Companion.SLOT_FUEL
import org.everbuild.twaddle.data_driven.DataDriven
import org.everbuild.twaddle.data_driven.loader.CodecLoader
import org.everbuild.twaddle.data_driven.resource.RawResource
import org.everbuild.twaddle.data_driven.source.DataSources
import org.everbuild.twaddle.datapack_primitives.DatapackPrimitives
import org.everbuild.twaddle.datapack_primitives.number_provider.NumberProviderDeclaration
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class BurnTimeResolverTest {
    @Test
    fun `registered furnaces use the current Twaddle snapshot and fall back for missing providers`() {
        initRecipeServer()
        val providers = DataDriven<NumberProviderDeclaration<Int>>()
        RecipeRegistrations.builder()
            .disableRegistrations()
            .addRegistration(FeatureRegistration.SMELTING)
            .burnTimeResolver(BurnTimeResolver.fromProviders(providers::get))
            .apply()

        val instance = MinecraftServer.getInstanceManager().createInstanceContainer()
        instance.loadChunk(0, 0).join()
        val position = BlockVec(0, 64, 0)
        instance.setBlock(position, Block.SMOKER)
        val handler = MinecraftServer.getBlockManager().getHandler("minecraft:smoker") as AbstractSmeltingHandler
        val inventory = handler.getInventory(instance, position)
        inventory.transact { set -> set(SLOT_FUEL, ItemStack.of(Material.COAL, 3)) }

        assertEquals(800, handler.takeFuel(instance, position))

        val codec = DatapackPrimitives.vanilla().intNumberProviderCodec
        val loader = CodecLoader(codec)
        fun publishCoalBurnTime(ticks: Int) {
            val provider = loader.load(RawResource("time_coal.json", "test", ticks.toString().toByteArray()))
            val result = DataSources {
                providers via { +("minecraft:cooking/time_coal" to provider) }
            }.reloadBlocking()
            assertTrue(result.successful)
        }

        publishCoalBurnTime(450)
        assertEquals(450, handler.takeFuel(instance, position))

        publishCoalBurnTime(0)
        assertEquals(0, handler.takeFuel(instance, position))
        assertEquals(ItemStack.of(Material.COAL), inventory[SLOT_FUEL])
    }
}
