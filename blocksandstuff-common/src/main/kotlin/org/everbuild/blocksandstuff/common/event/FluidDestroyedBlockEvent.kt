package org.everbuild.blocksandstuff.common.event

import net.minestom.server.coordinate.BlockVec
import net.minestom.server.event.trait.BlockEvent
import net.minestom.server.event.trait.InstanceEvent
import net.minestom.server.instance.Instance
import net.minestom.server.instance.block.Block

/** Fired after a flowing fluid destroys a non-fluid block. */
class FluidDestroyedBlockEvent(
    private val instance: Instance,
    private val position: BlockVec,
    private val destroyedBlock: Block,
) : BlockEvent, InstanceEvent {
    override fun getInstance(): Instance = instance
    override fun getBlockPosition(): BlockVec = position
    override fun getBlock(): Block = destroyedBlock
}
