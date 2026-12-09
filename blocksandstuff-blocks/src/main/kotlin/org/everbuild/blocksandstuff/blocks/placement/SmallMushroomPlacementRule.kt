package org.everbuild.blocksandstuff.blocks.placement

import net.minestom.server.collision.ShapeImpl
import net.minestom.server.instance.block.Block
import net.minestom.server.instance.block.BlockFace
import net.minestom.server.instance.block.rule.BlockPlacementRule
import org.everbuild.blocksandstuff.common.item.DroppedItemFactory

class SmallMushroomPlacementRule(block: Block) : BlockPlacementRule(block) {
    override fun blockPlace(placementState: PlacementState): Block? =
        placementState.block.takeIf {
            supportsSmallMushroom(placementState.instance.getBlock(placementState.placePosition.relative(BlockFace.BOTTOM)))
        }

    override fun blockUpdate(updateState: UpdateState): Block {
        val support = updateState.instance.getBlock(updateState.blockPosition.relative(BlockFace.BOTTOM))
        if (supportsSmallMushroom(support)) return updateState.currentBlock
        DroppedItemFactory.maybeDrop(updateState)
        return Block.AIR
    }
}

internal fun supportsSmallMushroom(block: Block): Boolean {
    val shape = block.collisionShape()
    if (shape.isFaceFull(BlockFace.TOP)) return true
    return (shape as? ShapeImpl)?.boundingBoxes()?.any {
        it.maxY() >= 1.0 && it.minX() <= 7.0 / 16 && it.maxX() >= 9.0 / 16 &&
            it.minZ() <= 7.0 / 16 && it.maxZ() >= 9.0 / 16
    } == true
}
