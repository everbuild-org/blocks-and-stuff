package org.everbuild.blocksandstuff.blocks.placement

import net.minestom.server.coordinate.Point
import net.minestom.server.instance.Instance
import net.minestom.server.instance.block.Block
import net.minestom.server.instance.block.BlockFace
import net.minestom.server.instance.block.BlockTags
import net.minestom.server.instance.block.rule.BlockPlacementRule
import org.everbuild.blocksandstuff.blocks.behavior.fallIcicles
import org.everbuild.blocksandstuff.common.item.DroppedItemFactory

class IciclePlacementRule(block: Block) : BlockPlacementRule(block) {
    override fun blockPlace(placementState: PlacementState): Block? {
        val preferred = placementState.playerPosition?.let {
            if (it.pitch() < 0) BlockFace.BOTTOM else BlockFace.TOP
        } ?: if (placementState.blockFace == BlockFace.BOTTOM) BlockFace.BOTTOM else BlockFace.TOP
        val world = placementState.instance
        val position = placementState.placePosition
        val tip = listOf(preferred, preferred.oppositeFace).firstOrNull { hasSupport(world, position, it) } ?: return null
        val replaced = world.getBlock(position)
        return placementState.block.withProperties(
            mapOf(
                "vertical_direction" to tip.stateDirection,
                "thickness" to icicleThickness(world, position, tip, !placementState.isPlayerShifting),
                "attached" to (!world.getBlock(position.relative(tip.oppositeFace)).compare(Block.ICICLE)).toString(),
                "waterlogged" to (replaced.compare(Block.WATER) && replaced.getProperty("level") == "0").toString(),
            ),
        )
    }

    override fun blockUpdate(updateState: UpdateState): Block {
        val state = updateState.currentBlock
        if (updateState.fromFace != BlockFace.TOP && updateState.fromFace != BlockFace.BOTTOM) return state
        val world = updateState.instance
        val position = updateState.blockPosition
        val tip = if (state.getProperty("vertical_direction") == "down") BlockFace.BOTTOM else BlockFace.TOP
        if (!hasSupport(world, position, tip)) {
            if (tip == BlockFace.BOTTOM && world is Instance) {
                world.scheduler().scheduleNextTick {
                    val current = world.getBlock(position)
                    if (current.compare(Block.ICICLE) && current.getProperty("vertical_direction") == "down" &&
                        !hasSupport(world, position, BlockFace.BOTTOM)
                    ) {
                        fallIcicles(world, position)
                    }
                }
                return state
            }
            DroppedItemFactory.maybeDrop(updateState)
            return if (state.getProperty("waterlogged") == "true") Block.WATER else Block.AIR
        }
        return state.withProperty(
            "thickness",
            icicleThickness(world, position, tip, state.getProperty("thickness") == "tip_merge"),
        )
    }

    private fun hasSupport(world: Block.Getter, position: Point, tip: BlockFace): Boolean {
        val support = world.getBlock(position.relative(tip.oppositeFace))
        return support.collisionShape().isFaceFull(tip) ||
            (support.compare(Block.ICICLE) && support.getProperty("vertical_direction") == tip.stateDirection)
    }
}

private val BlockFace.stateDirection: String get() = if (this == BlockFace.BOTTOM) "down" else "up"

internal fun icicleThickness(world: Block.Getter, position: Point, tip: BlockFace, mergeTips: Boolean): String {
    val front = world.getBlock(position.relative(tip))
    if (front.compare(Block.ICICLE) && front.getProperty("vertical_direction") != tip.stateDirection) {
        return if (mergeTips || front.getProperty("thickness") == "tip_merge") "tip_merge" else "tip"
    }

    val speleothems = Block.staticRegistry().getTag(BlockTags.SPELEOTHEMS)
    val frontThickness = front.getProperty("thickness")
    if (frontThickness == null || speleothems?.contains(front) != true ||
        front.getProperty("vertical_direction") != tip.stateDirection
    ) return "tip"
    if (frontThickness == "tip" || frontThickness == "tip_merge") return "frustum"

    val back = world.getBlock(position.relative(tip.oppositeFace))
    return if (speleothems.contains(back) && back.getProperty("vertical_direction") == tip.stateDirection) "middle" else "base"
}
