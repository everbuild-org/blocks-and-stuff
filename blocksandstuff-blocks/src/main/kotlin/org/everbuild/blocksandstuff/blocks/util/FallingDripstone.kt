package org.everbuild.blocksandstuff.blocks.util

import net.kyori.adventure.sound.Sound
import net.minestom.server.coordinate.BlockVec
import net.minestom.server.entity.Entity
import net.minestom.server.entity.EntityType
import net.minestom.server.entity.metadata.other.FallingBlockMeta
import net.minestom.server.instance.Instance
import net.minestom.server.instance.block.Block
import net.minestom.server.item.ItemStack
import net.minestom.server.sound.SoundEvent
import org.everbuild.blocksandstuff.common.item.DroppedItemFactory
import net.minestom.server.coordinate.Point
import net.minestom.server.entity.LivingEntity
import net.minestom.server.registry.RegistryKey
import kotlin.math.ceil

class FallingDripstone private constructor(
    private val block: Block,
    private val landingSound: SoundEvent = SoundEvent.BLOCK_POINTED_DRIPSTONE_LAND,
    private val damagePerBlock: Int = 0,
    private val startY: Double = 0.0,
) : Entity(EntityType.FALLING_BLOCK) {
    init {
        editEntityMeta(FallingBlockMeta::class.java) {
            it.block = block
        }
    }

    override fun tick(time: Long) {
        super.tick(time)
        if (block.compare(Block.ICICLE) && aliveTicks > 600) {
            remove()
            return
        }
        if (!isOnGround) return

        val instance = instance ?: return
        val landingPosition = position.asBlockVec()
        block.material()?.let {
            DroppedItemFactory.maybeDrop(instance, landingPosition, ItemStack.of(it))
        }
        instance.playSoundExcept(
            null,
            Sound.sound(landingSound, Sound.Source.BLOCK, 1.0f, 1.0f),
            position,
        )
        if (damagePerBlock > 0) {
            val distance = ceil(startY - position.y() - 1).coerceAtLeast(0.0)
            val damage = (distance * damagePerBlock).coerceAtMost(40.0).toFloat()
            if (damage > 0) {
                for (target in instance.getNearbyEntities(position, 2.0).filterIsInstance<LivingEntity>()) {
                    if (boundingBox.intersectBox(target.position.sub(position), target.boundingBox)) {
                        target.damage(RegistryKey.of("minecraft:falling_stalactite"), damage)
                    }
                }
            }
        }
        remove()
    }

    companion object {
        internal fun spawnIcicle(block: Block, instance: Instance, pos: Point, damagePerBlock: Int) =
            FallingDripstone(block, SoundEvent.BLOCK_ICICLE_LAND, damagePerBlock, pos.y()).also {
                it.setInstance(instance, pos.asPos().add(0.5, 0.0, 0.5))
            }

        fun spawn(
            block: Block,
            instance: Instance,
            pos: BlockVec,
        ) = FallingDripstone(block).also {
            it.setInstance(instance, pos.add(0.5, 0.0, 0.5))
        }
    }
}
