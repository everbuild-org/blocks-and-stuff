package org.everbuild.blocksandstuff.blocks.placement

import net.minestom.server.coordinate.Point
import net.minestom.server.instance.block.Block
import net.minestom.server.instance.block.BlockFace
import net.minestom.server.instance.block.rule.BlockPlacementRule
import org.everbuild.blocksandstuff.blocks.behavior.isJukeboxPlaylistContainer

class JukeboxPlacementRule(block: Block) : BlockPlacementRule(block) {
    override fun blockPlace(placementState: PlacementState): Block =
        withPlaylistMode(placementState.instance, placementState.placePosition, placementState.block)

    override fun blockUpdate(updateState: UpdateState): Block =
        withPlaylistMode(updateState.instance, updateState.blockPosition, updateState.currentBlock)

    private fun withPlaylistMode(world: Block.Getter, pos: Point, state: Block): Block =
        state.withProperty("playlist_mode", isJukeboxPlaylistContainer(world.getBlock(pos.relative(BlockFace.TOP))).toString())
}
