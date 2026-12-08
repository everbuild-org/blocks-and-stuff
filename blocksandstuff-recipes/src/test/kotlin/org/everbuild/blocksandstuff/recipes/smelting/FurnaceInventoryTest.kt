package org.everbuild.blocksandstuff.recipes.smelting

import net.kyori.adventure.text.Component
import net.minestom.server.MinecraftServer
import net.minestom.server.component.DataComponents
import net.minestom.server.entity.Player
import net.minestom.server.event.EventDispatcher
import net.minestom.server.event.inventory.InventoryPreClickEvent
import net.minestom.server.inventory.InventoryType
import net.minestom.server.inventory.PlayerInventory
import net.minestom.server.inventory.click.Click
import net.minestom.server.item.ItemStack
import net.minestom.server.item.Material
import net.minestom.server.item.component.CookingFuel
import net.minestom.server.recipe.RecipeBookCategory
import net.minestom.server.tag.Tag
import org.everbuild.blocksandstuff.common.blockinventory.BlockInventory
import org.everbuild.blocksandstuff.common.blockinventory.BlockInventoryArchetype
import org.everbuild.blocksandstuff.common.blockinventory.PhysicalInventory
import org.everbuild.blocksandstuff.common.blockinventory.TagReader
import org.everbuild.blocksandstuff.recipes.ingredient
import org.everbuild.blocksandstuff.recipes.initRecipeServer
import org.everbuild.blocksandstuff.recipes.smelting.furnace.FurnaceRecipe
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever

class FurnaceInventoryTest {
    companion object {
        @JvmStatic
        @BeforeAll
        fun setup() = initRecipeServer()
    }

    private object TestArchetype : FurnaceArchetype(Component.text("Furnace"), InventoryType.FURNACE)

    private class FakeBackend(
        override val archetype: BlockInventoryArchetype,
    ) : PhysicalInventory {
        val items = Array(archetype.size) { ItemStack.AIR }

        override fun getItemStack(slot: Int): ItemStack = items[slot]

        override fun transact(action: (setter: (slot: Int, itemStack: ItemStack?) -> Unit) -> Unit) {
            action { slot, itemStack -> items[slot] = itemStack ?: ItemStack.AIR }
        }

        override fun getViewableInventory(): BlockInventory = error("not needed for these tests")

        override fun readTags(): TagReader =
            object : TagReader {
                override fun <T> getTag(tag: Tag<T>): T = error("not needed for these tests")
            }
    }

    private fun furnace(): FurnaceArchetype.InventoryImpl {
        val archetype = TestArchetype
        return archetype.InventoryImpl(FakeBackend(archetype))
    }

    private fun player(vararg items: Pair<Int, ItemStack>): Pair<Player, PlayerInventory> {
        val playerInventory = PlayerInventory()
        items.forEach { (slot, item) -> playerInventory.setItemStack(slot, item) }
        val player = mock<Player>()
        whenever(player.inventory).thenReturn(playerInventory)
        return player to playerInventory
    }

    @Test
    fun `taking the output with a matching cursor stack merges into the cursor`() {
        val inventory = furnace()
        inventory.setItemStack(FurnaceArchetype.SLOT_OUTPUT, ItemStack.of(Material.IRON_INGOT, 5))
        val (player, playerInventory) = player()
        playerInventory.cursorItem = ItemStack.of(Material.IRON_INGOT, 3)

        EventDispatcher.call(InventoryPreClickEvent(inventory, player, Click.Left(FurnaceArchetype.SLOT_OUTPUT)))

        assertEquals(8, playerInventory.cursorItem.amount(), "cursor must gain the output stack")
        assertTrue(inventory.getItemStack(FurnaceArchetype.SLOT_OUTPUT).isAir, "the output must be emptied")
    }

    @Test
    fun `taking the output with a different cursor stack does nothing`() {
        val inventory = furnace()
        inventory.setItemStack(FurnaceArchetype.SLOT_OUTPUT, ItemStack.of(Material.IRON_INGOT, 5))
        val (player, playerInventory) = player()
        playerInventory.cursorItem = ItemStack.of(Material.GOLD_INGOT, 3)

        EventDispatcher.call(InventoryPreClickEvent(inventory, player, Click.Left(FurnaceArchetype.SLOT_OUTPUT)))

        assertEquals(Material.GOLD_INGOT, playerInventory.cursorItem.material())
        assertEquals(3, playerInventory.cursorItem.amount())
        assertEquals(Material.IRON_INGOT, inventory.getItemStack(FurnaceArchetype.SLOT_OUTPUT).material())
        assertEquals(5, inventory.getItemStack(FurnaceArchetype.SLOT_OUTPUT).amount(), "output must remain untouched")
    }

    @Test
    fun `taking the output with an empty cursor picks up the whole stack`() {
        val inventory = furnace()
        inventory.setItemStack(FurnaceArchetype.SLOT_OUTPUT, ItemStack.of(Material.IRON_INGOT, 4))
        val (player, playerInventory) = player()

        EventDispatcher.call(InventoryPreClickEvent(inventory, player, Click.Left(FurnaceArchetype.SLOT_OUTPUT)))

        assertEquals(4, playerInventory.cursorItem.amount())
        assertTrue(inventory.getItemStack(FurnaceArchetype.SLOT_OUTPUT).isAir)
    }

    @Test
    fun `drags cannot fill the output slot`() {
        val inventory = furnace()
        inventory.setItemStack(FurnaceArchetype.SLOT_OUTPUT, ItemStack.of(Material.IRON_INGOT, 5))
        val (player, playerInventory) = player()
        playerInventory.cursorItem = ItemStack.of(Material.IRON_INGOT, 10)

        val event = InventoryPreClickEvent(inventory, player, Click.LeftDrag(listOf(0, FurnaceArchetype.SLOT_OUTPUT, 3)))
        EventDispatcher.call(event)

        val click = event.click
        assertTrue(click is Click.LeftDrag)
        assertFalse(
            (click as Click.LeftDrag).slots().contains(FurnaceArchetype.SLOT_OUTPUT),
            "the result slot must be dropped from the drag slot list",
        )
    }

    @Test
    fun `shift click routes fuel into the fuel slot`() {
        val inventory = furnace()
        val (player, playerInventory) = player(0 to ItemStack.of(Material.COAL, 4))

        val handled = inventory.shiftClick(player, inventory.size + 0, 0)

        assertTrue(handled)
        assertEquals(Material.COAL, inventory.getItemStack(FurnaceArchetype.SLOT_FUEL).material())
        assertEquals(4, inventory.getItemStack(FurnaceArchetype.SLOT_FUEL).amount())
        assertTrue(playerInventory.getItemStack(0).isAir)
    }

    @Test
    fun `shift click routes registered input into the input slot even if it is fuel`() {
        val inventory = furnace()
        val (player, playerInventory) = player(0 to ItemStack.of(Material.OAK_LOG, 3))
        val recipe = FurnaceRecipe(
            ingredient(Material.OAK_LOG),
            ItemStack.of(Material.CHARCOAL),
            0.15f,
            null,
            RecipeBookCategory.FURNACE_MISC,
            200,
        )
        val recipeManager = MinecraftServer.getRecipeManager()
        recipeManager.addRecipe(recipe)
        try {
            assertTrue(inventory.shiftClick(player, inventory.size, 0))
            assertEquals(ItemStack.of(Material.OAK_LOG, 3), inventory.getItemStack(FurnaceArchetype.SLOT_INPUT))
            assertTrue(inventory.getItemStack(FurnaceArchetype.SLOT_FUEL).isAir)
            assertTrue(playerInventory.getItemStack(0).isAir)
        } finally {
            recipeManager.removeRecipe(recipe)
        }
    }

    @Test
    fun `shift click moves unrelated items between the hotbar and main inventory`() {
        val inventory = furnace()
        val stack = ItemStack.of(Material.DIRT, 3)
        val (player, playerInventory) = player(0 to stack)

        assertTrue(inventory.shiftClick(player, inventory.size, 0))

        assertTrue(inventory.getItemStack(FurnaceArchetype.SLOT_INPUT).isAir)
        assertTrue(inventory.getItemStack(FurnaceArchetype.SLOT_FUEL).isAir)
        assertTrue(playerInventory.getItemStack(0).isAir)
        assertEquals(stack, playerInventory.getItemStack(9))
    }

    @Test
    fun `shift click routes custom cooking fuel into the fuel slot`() {
        val inventory = furnace()
        val stack = ItemStack.of(Material.PAPER, 3).with(DataComponents.COOKING_FUEL, CookingFuel(100, 1f))
        val (player, playerInventory) = player(0 to stack)

        assertTrue(inventory.shiftClick(player, inventory.size, 0))
        assertEquals(stack, inventory.getItemStack(FurnaceArchetype.SLOT_FUEL))
        assertTrue(playerInventory.getItemStack(0).isAir)
    }

    @Test
    fun `vanilla fuel burns without loading a fuel file`() {
        val inventory = FakeBackend(TestArchetype)
        inventory.items[FurnaceArchetype.SLOT_FUEL] = ItemStack.of(Material.COAL, 2)

        assertEquals(1600, useFuel(inventory))
        assertEquals(ItemStack.of(Material.COAL), inventory[FurnaceArchetype.SLOT_FUEL])
        assertEquals(800, burnTime(ItemStack.of(Material.COAL), InventoryType.BLAST_FURNACE))
        assertEquals(800, burnTime(ItemStack.of(Material.COAL), InventoryType.SMOKER))
    }

    @Test
    fun `only viable cooking fuel is consumed`() {
        val inventory = FakeBackend(TestArchetype)
        val paper = ItemStack.of(Material.PAPER)
        inventory.items[FurnaceArchetype.SLOT_FUEL] = paper
        assertEquals(0, useFuel(inventory))
        assertEquals(paper, inventory[FurnaceArchetype.SLOT_FUEL])

        inventory.items[FurnaceArchetype.SLOT_FUEL] = paper.with(DataComponents.COOKING_FUEL, CookingFuel(100, 1f))
        assertEquals(100, useFuel(inventory))
        assertTrue(inventory[FurnaceArchetype.SLOT_FUEL].isAir)
    }

    @Test
    fun `shift click moves the output into the player inventory`() {
        val inventory = furnace()
        inventory.setItemStack(FurnaceArchetype.SLOT_OUTPUT, ItemStack.of(Material.IRON_INGOT, 2))
        val (player, playerInventory) = player()

        val handled = inventory.shiftClick(player, FurnaceArchetype.SLOT_OUTPUT, 0)

        assertTrue(handled)
        assertTrue(inventory.getItemStack(FurnaceArchetype.SLOT_OUTPUT).isAir)
        assertEquals(2, playerInventory.itemStacks.sumOf { it.amount() })
    }
}
