package org.everbuild.blocksandstuff.blocks.placement

import net.kyori.adventure.key.Key
import net.minestom.server.coordinate.Point
import net.minestom.server.instance.block.Block
import net.minestom.server.instance.block.BlockFace
import net.minestom.server.registry.HolderSet
import org.everbuild.blocksandstuff.blocks.placement.common.AbstractConnectingBlockPlacementRule
import org.everbuild.blocksandstuff.common.tag.BlockTags

class VerticalSlimBlockPlacementRule(block: Block) : AbstractConnectingBlockPlacementRule(block) {
    private val walls = tagManager.getTag(Key.key("minecraft:walls"))!!
    private val glassPanes = BlockTags.getTaggedWith("blocksandstuff:glass_panes")
    private val canConnect = HolderSet.direct(
        glassPanes.toList()
                + walls.toList()
                + listOf(Block.IRON_BARS)
    )

    override fun canConnect(instance: Block.Getter, pos: Point, blockFace: BlockFace): Boolean {
        val instanceBlock = instance.getBlock(pos)
        val isFaceFull = instanceBlock.collisionShape().isFaceFull(blockFace)
        return !cannotConnect.contains(Block.staticRegistry(), instanceBlock) && isFaceFull || canConnect.contains(Block.staticRegistry(), instanceBlock) || instanceBlock.key() == this.block.key()
    }
}