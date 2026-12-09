package org.everbuild.blocksandstuff.blocks.placement

import net.minestom.server.instance.block.Block
import net.minestom.server.instance.block.BlockFace
import net.minestom.server.instance.block.BlockTags
import net.minestom.server.instance.block.rule.BlockPlacementRule

class SnowPlacementRule(block: Block) : BlockPlacementRule(block) {
    override fun blockPlace(placementState: PlacementState): Block? {
        val bottomSupport = placementState.instance.getBlock(placementState.placePosition.add(0.0, -1.0, 0.0))
        val snow = placementState.instance.getBlock(placementState.placePosition)
        if (!supportsSnow(bottomSupport)) return null
        if (snow.compare(Block.SNOW)) {
            val snowLayer = snow.getProperty("layers")!!.toInt()
            return placementState.block().withProperty("layers", (snowLayer + 1).toString())
        }
        return placementState.block
    }

    override fun isSelfReplaceable(replacement: Replacement): Boolean {
        val snowLayers = replacement.block.getProperty("layers")?.toIntOrNull() ?: return false
        if (replacement.blockFace != BlockFace.TOP) return false
        if (snowLayers >= 8) return false
        if (replacement.block.compare(Block.SNOW)) {
            return true
        }
        return super.isSelfReplaceable(replacement)
    }

    override fun blockUpdate(updateState: UpdateState): Block {
        val bottomSupport = updateState.instance.getBlock(updateState.blockPosition.add(0.0, -1.0, 0.0))
        return if (supportsSnow(bottomSupport)) updateState.currentBlock else Block.AIR
    }

    private fun supportsSnow(support: Block): Boolean {
        val registry = Block.staticRegistry()
        if (registry.getTag(BlockTags.CANNOT_SUPPORT_SNOW_LAYER)?.contains(support) == true) return false
        if (registry.getTag(BlockTags.SUPPORT_OVERRIDE_SNOW_LAYER)?.contains(support) == true) return true
        return support.collisionShape().isFaceFull(BlockFace.TOP) ||
            (support.compare(Block.SNOW) && support.getProperty("layers") == "8")
    }
}
