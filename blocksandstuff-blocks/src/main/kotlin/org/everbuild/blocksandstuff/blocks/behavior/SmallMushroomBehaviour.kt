package org.everbuild.blocksandstuff.blocks.behavior

import net.minestom.server.coordinate.Point
import net.minestom.server.instance.Instance
import net.minestom.server.instance.block.Block
import net.minestom.server.instance.block.BlockFace
import net.minestom.server.instance.block.BlockTags
import org.everbuild.blocksandstuff.blocks.placement.supportsSmallMushroom
import org.everbuild.twaddle.stacked_behaviour.Rule
import org.everbuild.twaddle.stacked_behaviour.RuleResult
import org.everbuild.twaddle.stacked_behaviour_block.ruleset.BlockRulesetEditor
import org.everbuild.twaddle.stacked_behaviour_block.type.RandomTickActivityContext
import org.everbuild.twaddle.stacked_behaviour_block.type.randomTick
import kotlin.random.Random

private val MUSHROOM_SPREAD_RULE = Rule<RandomTickActivityContext>("blocksandstuff:small_mushroom_spread") { ctx ->
    if (Random.nextInt(25) != 0) return@Rule RuleResult.Next
    val instance = ctx.instance
    val origin = ctx.blockPosition
    var count = 0
    for (x in -4..4) for (y in -1..1) for (z in -4..4) {
        val candidate = origin.add(x.toDouble(), y.toDouble(), z.toDouble())
        if (instance.getChunkAt(candidate) == null) continue
        val block = instance.getBlock(candidate)
        if (block.compare(ctx.block) && ++count >= 5) return@Rule RuleResult.Next
    }

    var anchor: Point = origin
    repeat(4) {
        val candidate = mushroomOffset(anchor)
        if (canSpreadMushroom(instance, candidate)) anchor = candidate
    }
    val target = mushroomOffset(anchor)
    if (canSpreadMushroom(instance, target)) instance.setBlock(target, ctx.block)
    RuleResult.Next
}

private fun mushroomOffset(position: Point): Point =
    position.add(Random.nextInt(-1, 2).toDouble(), (Random.nextInt(2) - Random.nextInt(2)).toDouble(), Random.nextInt(-1, 2).toDouble())

internal fun canSpreadMushroom(instance: Instance, position: Point): Boolean {
    if (instance.getChunkAt(position) == null || !instance.getBlock(position).air()) return false
    val support = instance.getBlock(position.relative(BlockFace.BOTTOM))
    if (Block.staticRegistry().getTag(BlockTags.OVERRIDES_MUSHROOM_LIGHT_REQUIREMENT)?.contains(support) == true) return true
    val x = position.blockX()
    val y = position.blockY()
    val z = position.blockZ()
    return maxOf(instance.getBlockLight(x, y, z), instance.getSkyLight(x, y, z)) < 13 && supportsSmallMushroom(support)
}

internal fun BlockRulesetEditor.addSmallMushrooms() {
    blocks(Block.RED_MUSHROOM, Block.BROWN_MUSHROOM) {
        randomTick.append { install(MUSHROOM_SPREAD_RULE) }
    }
}
