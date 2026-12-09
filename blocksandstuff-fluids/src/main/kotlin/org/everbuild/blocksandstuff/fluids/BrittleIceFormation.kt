package org.everbuild.blocksandstuff.fluids

import net.minestom.server.coordinate.Point
import net.minestom.server.instance.Instance
import net.minestom.server.instance.block.Block
import net.minestom.server.utils.Direction

internal fun waterFreezesBesideBlueIce(instance: Instance, position: Point, block: Block): Boolean =
    block.compare(Block.WATER) && Direction.HORIZONTAL.any { direction ->
        val neighbor = position.add(direction.vec())
        instance.getChunkAt(neighbor) != null && instance.getBlock(neighbor).compare(Block.BLUE_ICE)
    }
