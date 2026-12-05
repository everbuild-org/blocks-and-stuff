package org.everbuild.blocksandstuff.blocks.behavior

import net.minestom.server.MinecraftServer
import net.minestom.server.coordinate.Pos
import net.minestom.server.entity.Player
import net.minestom.server.entity.PlayerHand
import net.minestom.server.instance.Instance
import net.minestom.server.instance.block.Block
import net.minestom.server.instance.block.BlockFace
import net.minestom.server.instance.block.BlockHandler
import net.minestom.server.item.ItemStack
import net.minestom.server.item.Material
import org.everbuild.blocksandstuff.common.item.DroppedItemFactory
import org.everbuild.blocksandstuff.blocks.util.readBlockEntityItems
import org.everbuild.blocksandstuff.blocks.util.withBlockEntityItems
import org.everbuild.twaddle.stacked_behaviour_block.type.DestroyActivityContext
import org.everbuild.twaddle.stacked_behaviour_block.type.InteractionActivityContext
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock

class NewBehavioursTest {
    private lateinit var instance: Instance
    private val position = Pos(8.0, 64.0, 8.0)

    @BeforeEach
    fun setup() {
        MinecraftServer.init()
        DroppedItemFactory.doDropItems = false
        instance = MinecraftServer.getInstanceManager().createInstanceContainer()
        instance.loadChunk(0, 0).join()
    }

    @AfterEach
    fun teardown() {
        DroppedItemFactory.doDropItems = true
        MinecraftServer.stopCleanly()
    }

    private fun player(
        item: Material = Material.AIR,
        gameMode: net.minestom.server.entity.GameMode = net.minestom.server.entity.GameMode.CREATIVE,
    ): Player =
        mock {
            on { this.gameMode } doReturn gameMode
            on { itemInMainHand } doReturn ItemStack.of(item)
            on { position } doReturn position
        }

    private fun interaction(
        block: Block,
        player: Player,
    ): InteractionActivityContext = InteractionActivityContext(block, instance, BlockFace.TOP, position.asBlockVec(), net.minestom.server.coordinate.Vec(0.8, 0.8, 0.8), player, PlayerHand.MAIN)

    @Test
    fun pumpkinCarvingRespectsPlayerFacing() {
        instance.setBlock(position, Block.PUMPKIN)
        val player = player(Material.SHEARS)

        PUMPKIN_CARVE_RULE.evaluate(interaction(Block.PUMPKIN, player))

        Assertions.assertEquals("north", instance.getBlock(position).getProperty("facing"))
    }

    @Test
    fun endPortalFrameAcceptsEyeOfEnder() {
        instance.setBlock(position, Block.END_PORTAL_FRAME)
        val player = player(Material.ENDER_EYE)

        END_PORTAL_FRAME_RULE.evaluate(interaction(Block.END_PORTAL_FRAME, player))

        Assertions.assertEquals("true", instance.getBlock(position).getProperty("eye"))
    }

    @Test
    fun chiseledBookshelfStoresBooks() {
        instance.setBlock(position, Block.CHISELED_BOOKSHELF)
        val player = player(Material.BOOK)

        CHISELED_BOOKSHELF_RULE.evaluate(interaction(Block.CHISELED_BOOKSHELF, player))
        CHISELED_BOOKSHELF_RULE.evaluate(interaction(Block.CHISELED_BOOKSHELF, player))

        val block = instance.getBlock(position)
        Assertions.assertEquals("true", block.getProperty("slot_0_occupied"))
        Assertions.assertEquals("true", block.getProperty("slot_1_occupied"))
        Assertions.assertEquals(2, block.readBlockEntityItemCount())
    }

    @Test
    fun chiseledBookshelfStoresEnchantedBooks() {
        instance.setBlock(position, Block.CHISELED_BOOKSHELF)
        val book =
            ItemStack.of(Material.ENCHANTED_BOOK).with(
                net.minestom.server.component.DataComponents.STORED_ENCHANTMENTS,
                net.minestom.server.item.component.EnchantmentList(
                    net.minestom.server.registry.RegistryKey.of("silk_touch"),
                    1,
                ),
            )
        val player = mock<Player> {
            on { gameMode } doReturn net.minestom.server.entity.GameMode.CREATIVE
            on { itemInMainHand } doReturn book
            on { position } doReturn position
        }

        CHISELED_BOOKSHELF_RULE.evaluate(interaction(Block.CHISELED_BOOKSHELF, player))

        Assertions.assertEquals(1, instance.getBlock(position).readBlockEntityItemCount())
    }

    @Test
    fun shelfSwapsWithHeldItem() {
        instance.setBlock(position, Block.OAK_SHELF.withProperty("facing", "north"))
        val inventory = net.minestom.server.inventory.PlayerInventory()
        val player =
            mock<Player> {
                on { gameMode } doReturn net.minestom.server.entity.GameMode.SURVIVAL
                on { getInventory() } doReturn inventory
                on { getHeldSlot() } doReturn 0
                on { position } doReturn position
            }
        inventory.setItemStack(0, ItemStack.of(Material.STONE, 2))
        val context =
            InteractionActivityContext(
                Block.OAK_SHELF,
                instance,
                BlockFace.NORTH,
                position.asBlockVec(),
                net.minestom.server.coordinate.Vec(0.2, 0.5, 0.0),
                player,
                PlayerHand.MAIN,
            )

        SHELF_RULE.evaluate(context)
        Assertions.assertEquals(1, instance.getBlock(position).readBlockEntityItemCount())
        Assertions.assertTrue(inventory.getItemStack(0).isAir)

        SHELF_RULE.evaluate(context)
        Assertions.assertEquals(0, instance.getBlock(position).readBlockEntityItemCount())
        Assertions.assertEquals(Material.STONE, inventory.getItemStack(0).material())
    }

    @Test
    fun shelfPickupUsesLookedAtSlot() {
        instance.setBlock(position, Block.OAK_SHELF.withProperty("facing", "north"))
        val inventory = net.minestom.server.inventory.PlayerInventory()
        val player =
            mock<Player> {
                on { gameMode } doReturn net.minestom.server.entity.GameMode.SURVIVAL
                on { getInventory() } doReturn inventory
                on { getHeldSlot() } doReturn 0
                on { position } doReturn position
            }
        inventory.setItemStack(0, ItemStack.of(Material.STONE, 2))

        fun clickOn(x: Double) {
            SHELF_RULE.evaluate(
                InteractionActivityContext(
                    Block.OAK_SHELF,
                    instance,
                    BlockFace.NORTH,
                    position.asBlockVec(),
                    net.minestom.server.coordinate.Vec(x, 0.5, 0.5),
                    player,
                    PlayerHand.MAIN,
                ),
            )
        }

        clickOn(0.1)
        Assertions.assertEquals(setOf(2), instance.getBlock(position).readBlockEntityItems().keys)
        Assertions.assertTrue(inventory.getItemStack(0).isAir)

        clickOn(0.1)
        Assertions.assertTrue(instance.getBlock(position).readBlockEntityItems().isEmpty())
        Assertions.assertEquals(Material.STONE, inventory.getItemStack(0).material())
    }

    @Test
    fun poweredConnectedShelvesSwapTheMatchingHotbarRange() {
        val leftShelfPosition = position.add(1.0, 0.0, 0.0)
        val shelf = Block.OAK_SHELF.withProperty("facing", "north").withProperty("powered", "true")
        instance.setBlock(
            leftShelfPosition,
            shelf.withProperty("side_chain", "left").withBlockEntityItems(
                mapOf(
                    0 to ItemStack.of(Material.DIRT),
                    1 to ItemStack.of(Material.DIAMOND),
                    2 to ItemStack.of(Material.GOLD_INGOT),
                ),
            ),
        )
        instance.setBlock(
            position,
            shelf.withProperty("side_chain", "right").withBlockEntityItems(
                mapOf(
                    0 to ItemStack.of(Material.APPLE),
                    1 to ItemStack.of(Material.STONE),
                    2 to ItemStack.of(Material.TORCH),
                ),
            ),
        )

        val inventory = net.minestom.server.inventory.PlayerInventory()
        for (slot in 0..8) inventory.setItemStack(slot, ItemStack.of(Material.STICK, slot + 1))
        val player =
            mock<Player> {
                on { gameMode } doReturn net.minestom.server.entity.GameMode.SURVIVAL
                on { getInventory() } doReturn inventory
                on { getHeldSlot() } doReturn 0
                on { position } doReturn position
            }
        val context =
            InteractionActivityContext(
                instance.getBlock(position),
                instance,
                BlockFace.NORTH,
                position.asBlockVec(),
                net.minestom.server.coordinate.Vec(0.2, 0.5, 0.0),
                player,
                PlayerHand.MAIN,
            )

        SHELF_RULE.evaluate(context)

        Assertions.assertEquals(Material.STICK, inventory.getItemStack(0).material())
        Assertions.assertEquals(Material.STICK, inventory.getItemStack(2).material())
        Assertions.assertEquals(Material.DIRT, inventory.getItemStack(3).material())
        Assertions.assertEquals(Material.DIAMOND, inventory.getItemStack(4).material())
        Assertions.assertEquals(Material.GOLD_INGOT, inventory.getItemStack(5).material())
        Assertions.assertEquals(Material.APPLE, inventory.getItemStack(6).material())
        Assertions.assertEquals(Material.STONE, inventory.getItemStack(7).material())
        Assertions.assertEquals(Material.TORCH, inventory.getItemStack(8).material())
        Assertions.assertEquals(Material.STICK, instance.getBlock(leftShelfPosition).readBlockEntityItems().getValue(0).material())
        Assertions.assertEquals(Material.STICK, instance.getBlock(position).readBlockEntityItems().getValue(2).material())
    }

    @Test
    fun poweredThreeShelfGroupSwapsTheWholeHotbar() {
        val leftShelfPosition = position.add(1.0, 0.0, 0.0)
        val rightShelfPosition = position.add(-1.0, 0.0, 0.0)
        val shelf = Block.OAK_SHELF.withProperty("facing", "north").withProperty("powered", "true")
        instance.setBlock(
            leftShelfPosition,
            shelf.withProperty("side_chain", "left").withBlockEntityItems(
                mapOf(0 to ItemStack.of(Material.DIRT), 1 to ItemStack.of(Material.DIAMOND), 2 to ItemStack.of(Material.GOLD_INGOT)),
            ),
        )
        instance.setBlock(
            position,
            shelf.withProperty("side_chain", "center").withBlockEntityItems(
                mapOf(0 to ItemStack.of(Material.APPLE), 1 to ItemStack.of(Material.STONE), 2 to ItemStack.of(Material.TORCH)),
            ),
        )
        instance.setBlock(
            rightShelfPosition,
            shelf.withProperty("side_chain", "right").withBlockEntityItems(
                mapOf(0 to ItemStack.of(Material.STICK), 1 to ItemStack.of(Material.EMERALD), 2 to ItemStack.of(Material.IRON_INGOT)),
            ),
        )

        val inventory = net.minestom.server.inventory.PlayerInventory()
        for (slot in 0..8) inventory.setItemStack(slot, ItemStack.of(Material.COBBLESTONE, slot + 1))
        val player =
            mock<Player> {
                on { gameMode } doReturn net.minestom.server.entity.GameMode.SURVIVAL
                on { getInventory() } doReturn inventory
                on { getHeldSlot() } doReturn 0
                on { position } doReturn position
            }
        val context =
            InteractionActivityContext(
                instance.getBlock(position),
                instance,
                BlockFace.NORTH,
                position.asBlockVec(),
                net.minestom.server.coordinate.Vec(0.2, 0.5, 0.0),
                player,
                PlayerHand.MAIN,
            )

        SHELF_RULE.evaluate(context)

        Assertions.assertEquals(
            listOf(Material.DIRT, Material.DIAMOND, Material.GOLD_INGOT, Material.APPLE, Material.STONE, Material.TORCH, Material.STICK, Material.EMERALD, Material.IRON_INGOT),
            (0..8).map { inventory.getItemStack(it).material() },
        )
    }

    @Test
    fun cushionUseIsNotConsumedByAnvilWorkstation() {
        val cushion = ItemStack.of(requireNotNull(Material.fromKey("minecraft:black_cushion")))
        val player =
            mock<Player> {
                on { gameMode } doReturn net.minestom.server.entity.GameMode.SURVIVAL
                on { itemInMainHand } doReturn cushion
                on { getItemInHand(PlayerHand.MAIN) } doReturn cushion
                on { position } doReturn position
            }

        val result = WORKSTATION_INTERACT_RULE.evaluate(interaction(Block.ANVIL, player))

        Assertions.assertEquals(org.everbuild.twaddle.stacked_behaviour.RuleResult.Next, result)
    }

    @Test
    fun potentSulfurOverLavaBecomesContinuous() {
        val handler = PotentSulfurHandler()
        instance.setBlock(position, Block.POTENT_SULFUR.withHandler(handler))
        instance.setBlock(position.add(0.0, -1.0, 0.0), Block.LAVA)
        instance.setBlock(position.add(0.0, 1.0, 0.0), Block.WATER)

        handler.tick(BlockHandler.Tick(instance.getBlock(position), instance, position.asBlockVec()))

        Assertions.assertEquals("continuous", instance.getBlock(position).getProperty("potent_sulfur_state"))
    }

    @Test
    fun potentSulfurOverMagmaCycles() {
        val handler = PotentSulfurHandler()
        instance.setBlock(position, Block.POTENT_SULFUR.withHandler(handler))
        instance.setBlock(position.add(0.0, -1.0, 0.0), Block.MAGMA_BLOCK)
        instance.setBlock(position.add(0.0, 1.0, 0.0), Block.WATER)

        var sawErupting = false
        var stopped = false
        repeat(2000) {
            handler.tick(BlockHandler.Tick(instance.getBlock(position), instance, position.asBlockVec()))
            val state = instance.getBlock(position).getProperty("potent_sulfur_state")
            if (state == "erupting") sawErupting = true
            if (sawErupting && state == "dormant") stopped = true
        }

        Assertions.assertTrue(sawErupting, "geyser should erupt")
        Assertions.assertTrue(stopped, "geyser should return to dormant")
    }

    @Test
    fun dragonEggBreakTeleports() {
        instance.setBlock(position, Block.DRAGON_EGG)

        val result = DRAGON_EGG_BREAK_TELEPORT_RULE.evaluate(
            DestroyActivityContext(
                Block.DRAGON_EGG,
                Block.AIR,
                instance,
                position.asBlockVec(),
                player(gameMode = net.minestom.server.entity.GameMode.SURVIVAL),
            ),
        )

        Assertions.assertEquals(org.everbuild.twaddle.stacked_behaviour.RuleResult.Consume, result)
        Assertions.assertTrue(instance.getBlock(position).air())
        // <@AI_UNREVIEWED>
        val fell =
            instance.entities.filterIsInstance<org.everbuild.blocksandstuff.blocks.util.FallingBlock>().any { entity ->
                val landing = entity.position
                entity.block.compare(Block.DRAGON_EGG) &&
                    landing.blockX() - position.blockX() in -7..7 &&
                    landing.blockY() - position.blockY() in -3..3 &&
                    landing.blockZ() - position.blockZ() in -7..7
            }
        // </<@AI_UNREVIEWED>
        var found = fell
        for (dx in -7..7) {
            for (dy in -3..3) {
                for (dz in -7..7) {
                    if (instance.getBlock(position.add(dx.toDouble(), dy.toDouble(), dz.toDouble())).compare(Block.DRAGON_EGG)) found = true
                }
            }
        }
        Assertions.assertTrue(found, "dragon egg should teleport nearby")
    }

    @Test
    fun dragonEggCannotBeBrokenInSurvivalWhenTeleportHasNoDestination() {
        for (dx in -7..7) {
            for (dy in -3..3) {
                for (dz in -7..7) {
                    instance.setBlock(position.add(dx.toDouble(), dy.toDouble(), dz.toDouble()), Block.STONE)
                }
            }
        }
        instance.setBlock(position, Block.DRAGON_EGG)

        val result =
            DRAGON_EGG_BREAK_TELEPORT_RULE.evaluate(
                DestroyActivityContext(
                    Block.DRAGON_EGG,
                    Block.AIR,
                    instance,
                    position.asBlockVec(),
                    player(gameMode = net.minestom.server.entity.GameMode.SURVIVAL),
                ),
            )

        Assertions.assertEquals(org.everbuild.twaddle.stacked_behaviour.RuleResult.Consume, result)
        Assertions.assertTrue(instance.getBlock(position).compare(Block.DRAGON_EGG))
    }

    @Test
    fun dragonEggFallsWhenSupportRemoved() {
        org.everbuild.blocksandstuff.blocks.BlockPlacementRuleRegistrations.registerDefault()
        instance.setBlock(position.add(0.0, -1.0, 0.0), Block.STONE)
        instance.setBlock(position, Block.DRAGON_EGG)

        instance.setBlock(position.add(0.0, -1.0, 0.0), Block.AIR)

        Assertions.assertTrue(instance.getBlock(position).air(), "dragon egg should start falling")
    }

    @Test
    fun bonemealNyliumCreatesPatch() {
        for (dx in -3..3) {
            for (dz in -3..3) {
                instance.setBlock(position.add(dx.toDouble(), -1.0, dz.toDouble()), Block.NETHERRACK)
            }
        }
        instance.setBlock(position, Block.CRIMSON_NYLIUM)

        NYLIUM_BONE_MEAL_RULE.evaluate(interaction(Block.CRIMSON_NYLIUM, player(Material.BONE_MEAL)))

        var flora = 0
        for (dx in -3..3) {
            for (dy in -1..2) {
                for (dz in -3..3) {
                    val block = instance.getBlock(position.add(dx.toDouble(), dy.toDouble(), dz.toDouble()))
                    if (block.compare(Block.CRIMSON_ROOTS) || block.compare(Block.CRIMSON_FUNGUS) || block.compare(Block.NETHER_SPROUTS)) flora++
                }
            }
        }
        Assertions.assertTrue(flora > 0, "expected a crimson flora patch")
    }

    @Test
    fun bonemealMossSpreads() {
        for (dx in -3..3) {
            for (dz in -3..3) {
                instance.setBlock(position.add(dx.toDouble(), -1.0, dz.toDouble()), Block.STONE)
            }
        }
        instance.setBlock(position, Block.MOSS_BLOCK)

        MOSS_BONE_MEAL_RULE.evaluate(interaction(Block.MOSS_BLOCK, player(Material.BONE_MEAL)))

        val spread =
            (-3..3).sumOf { dx ->
                (-3..3).count { dz -> instance.getBlock(position.add(dx.toDouble(), -1.0, dz.toDouble())).compare(Block.MOSS_BLOCK) }
            }
        Assertions.assertTrue(spread > 0, "expected moss to spread")
    }

    @Test
    fun bonemealRedShrubSpreadsShrubs() {
        for (dx in -3..3) {
            for (dz in -3..3) {
                instance.setBlock(position.add(dx.toDouble(), -1.0, dz.toDouble()), Block.SAND)
            }
        }
        instance.setBlock(position, Block.RED_SHRUB)

        RED_SHRUB_BONE_MEAL_RULE.evaluate(interaction(Block.RED_SHRUB, player(Material.BONE_MEAL)))

        val shrubs =
            (-3..3).sumOf { dx ->
                (-3..3).count { dz -> instance.getBlock(position.add(dx.toDouble(), 0.0, dz.toDouble())).compare(Block.RED_SHRUB) }
            }
        Assertions.assertTrue(shrubs > 1, "expected additional red shrubs")
    }

    @Test
    fun fungusGrowsHugeFungus() {
        instance.setBlock(position, Block.CRIMSON_FUNGUS)
        instance.setBlock(position.add(0.0, -1.0, 0.0), Block.CRIMSON_NYLIUM)
        val player = player(Material.BONE_MEAL)

        repeat(100) {
            FUNGUS_GROWTH_RULE.evaluate(interaction(instance.getBlock(position), player))
            if (instance.getBlock(position).compare(Block.CRIMSON_STEM)) return@repeat
        }

        Assertions.assertTrue(instance.getBlock(position).compare(Block.CRIMSON_STEM), "expected a huge crimson fungus stem")
    }

    @Test
    fun fungusDoesNotGrowOnDirt() {
        instance.setBlock(position, Block.CRIMSON_FUNGUS)
        instance.setBlock(position.add(0.0, -1.0, 0.0), Block.GRASS_BLOCK)
        val player = player(Material.BONE_MEAL)

        repeat(100) {
            FUNGUS_GROWTH_RULE.evaluate(interaction(instance.getBlock(position), player))
        }

        Assertions.assertTrue(instance.getBlock(position).compare(Block.CRIMSON_FUNGUS))
    }

    private fun Block.readBlockEntityItemCount(): Int = readBlockEntityItems().size
}
