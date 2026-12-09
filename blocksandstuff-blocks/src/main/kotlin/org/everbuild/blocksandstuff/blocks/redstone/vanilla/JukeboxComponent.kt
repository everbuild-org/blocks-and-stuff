package org.everbuild.blocksandstuff.blocks.redstone.vanilla

import net.minestom.server.instance.block.BlockFace
import org.everbuild.blocksandstuff.blocks.behavior.jukeboxPlaying
import org.everbuild.blocksandstuff.redstone.Emit
import org.everbuild.blocksandstuff.redstone.REDSTONE_MAX_POWER
import org.everbuild.blocksandstuff.redstone.ReadContext
import org.everbuild.blocksandstuff.redstone.RedstoneComponent

internal class JukeboxComponent : RedstoneComponent {
    override fun emit(ctx: ReadContext, face: BlockFace): Emit =
        if (jukeboxPlaying(ctx.instance, ctx.block())) Emit(REDSTONE_MAX_POWER, 0) else Emit.ZERO
}
