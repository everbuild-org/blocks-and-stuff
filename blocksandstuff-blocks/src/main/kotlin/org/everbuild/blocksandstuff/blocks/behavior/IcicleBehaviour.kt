package org.everbuild.blocksandstuff.blocks.behavior

import net.minestom.server.coordinate.Point
import net.minestom.server.instance.Instance
import net.minestom.server.instance.block.Block
import net.minestom.server.instance.block.BlockFace
import net.minestom.server.instance.block.BlockTags
import net.minestom.server.world.attribute.EnvironmentAttribute
import org.everbuild.blocksandstuff.blocks.util.FallingDripstone
import org.everbuild.blocksandstuff.common.item.DroppedItemFactory
import org.everbuild.twaddle.stacked_behaviour.Rule
import org.everbuild.twaddle.stacked_behaviour.RuleResult
import org.everbuild.twaddle.stacked_behaviour_block.ruleset.BlockRulesetEditor
import org.everbuild.twaddle.stacked_behaviour_block.type.RandomTickActivityContext
import org.everbuild.twaddle.stacked_behaviour_block.type.randomTick
import kotlin.random.Random

private const val ICICLE_GROWTH_CHANCE = 0.011377778
private const val MAX_NATURAL_ICICLE_LENGTH = 5

internal val ICICLE_TICK_RULE = Rule<RandomTickActivityContext>("blocksandstuff:icicle") { ctx ->
    val instance = ctx.instance
    val position = ctx.blockPosition
    val hangsDown = ctx.block.getProperty("vertical_direction") == "down"
    val support = instance.getBlock(position.relative(if (hangsDown) BlockFace.TOP else BlockFace.BOTTOM))
    val isStart = !support.compare(Block.ICICLE)
    val melts = shouldMeltIcicle(instance, position)

    if (!isStart && melts) {
        val below = instance.getBlock(position.relative(BlockFace.BOTTOM))
        val isTip = ctx.block.getProperty("thickness") in setOf("tip", "tip_merge")
        if (hangsDown && (!isTip || below.air())) {
            fallIcicles(instance, position)
        } else {
            DroppedItemFactory.maybeDrop(instance, position, ctx.block)
            ctx.replaceBlock(if (ctx.block.getProperty("waterlogged") == "true") Block.WATER else Block.AIR)
        }
    } else if (isStart && hangsDown && !melts && support.compare(Block.PACKED_ICE) &&
        Random.nextDouble() < ICICLE_GROWTH_CHANCE
    ) {
        growIcicle(instance, position)
    }
    RuleResult.Next
}

private fun shouldMeltIcicle(instance: Instance, position: Point): Boolean {
    if (instance.getBlockLight(position.blockX(), position.blockY(), position.blockZ()) >= 5) return true
    if (instance.cachedDimensionType.attributes().entries()[EnvironmentAttribute.WATER_EVAPORATES]?.argument() == true) return true
    val meltingBlocks = Block.staticRegistry().getTag(BlockTags.MELTS_ICICLE_ABOVE) ?: return false
    return (1..2).any { depth -> meltingBlocks.contains(instance.getBlock(position.sub(0.0, depth.toDouble(), 0.0))) }
}

internal fun growIcicle(instance: Instance, start: Point) {
    for (length in 1 until MAX_NATURAL_ICICLE_LENGTH) {
        val segment = start.sub(0.0, (length - 1).toDouble(), 0.0)
        val state = instance.getBlock(segment)
        if (!state.compare(Block.ICICLE) || state.getProperty("vertical_direction") != "down") return
        if (state.getProperty("thickness") != "tip") continue
        val target = segment.relative(BlockFace.BOTTOM)
        if (state.getProperty("waterlogged") != "true" && instance.getBlock(target).air()) {
            instance.setBlock(target, Block.ICICLE.withProperties(mapOf("vertical_direction" to "down", "thickness" to "tip")))
        }
        return
    }
}

internal fun fallIcicles(instance: Instance, start: Point) {
    val column = ArrayList<Pair<Point, Block>>()
    var position = start
    while (position.blockY() >= instance.cachedDimensionType.minY()) {
        val block = instance.getBlock(position)
        if (!block.compare(Block.ICICLE) || block.getProperty("vertical_direction") != "down") break
        column.add(position to block)
        if (block.getProperty("thickness") in setOf("tip", "tip_merge")) break
        position = position.relative(BlockFace.BOTTOM)
    }
    for ((segment, state) in column.asReversed()) {
        instance.setBlock(segment, if (state.getProperty("waterlogged") == "true") Block.WATER else Block.AIR)
        val isTip = state.getProperty("thickness") in setOf("tip", "tip_merge")
        FallingDripstone.spawnIcicle(state, instance, segment, if (isTip) maxOf(6, column.size) else 0)
    }
}

internal fun BlockRulesetEditor.addIcicles() {
    blocks(Block.ICICLE) { randomTick.append { install(ICICLE_TICK_RULE) } }
}
