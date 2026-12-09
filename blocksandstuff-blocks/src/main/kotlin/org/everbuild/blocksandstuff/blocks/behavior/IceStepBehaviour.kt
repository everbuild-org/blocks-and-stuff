package org.everbuild.blocksandstuff.blocks.behavior

import net.kyori.adventure.sound.Sound
import net.minestom.server.MinecraftServer
import net.minestom.server.coordinate.BlockVec
import net.minestom.server.coordinate.Point
import net.minestom.server.entity.EntityType
import net.minestom.server.entity.EntityTypeTags
import net.minestom.server.entity.GameMode
import net.minestom.server.entity.LivingEntity
import net.minestom.server.entity.Player
import net.minestom.server.event.entity.EntityTickEvent
import net.minestom.server.instance.Instance
import net.minestom.server.instance.block.Block
import net.minestom.server.instance.block.BlockFace
import net.minestom.server.network.packet.server.play.WorldEventPacket
import net.minestom.server.registry.RegistryKey
import net.minestom.server.sound.SoundEvent
import net.minestom.server.tag.Tag
import net.minestom.server.timer.TaskSchedule
import net.minestom.server.utils.PacketSendingUtils
import net.minestom.server.worldevent.WorldEvent
import org.everbuild.blocksandstuff.redstone.VibrationBus
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.ceil

private val BRITTLE_ICE_COOLDOWNS =
    Tag.Transient<ConcurrentHashMap<BlockVec, Long>>("blocksandstuff:brittle_ice_cooldowns")
private const val BRITTLE_ICE_CRACK_INTERVAL = 24
private const val BLOCK_CHANGE_VIBRATION = 11
private const val BLOCK_DESTROY_VIBRATION = 12

internal object IceStepBehaviour {
    private data class AirbornePeak(val instance: Instance, val y: Double)

    private val airbornePeak = Tag.Transient<AirbornePeak>("blocksandstuff:ice_airborne_peak")
    private var registeredHandler: Any? = null

    fun enable(brittleIce: Boolean, icicles: Boolean) {
        val handler = MinecraftServer.getGlobalEventHandler()
        if (registeredHandler === handler) return
        registeredHandler = handler
        handler.addListener(EntityTickEvent::class.java) { event ->
            val entity = event.entity as? LivingEntity ?: return@addListener
            val instance = entity.instance ?: return@addListener
            if (entity is Player && (entity.isFlying || entity.gameMode == GameMode.SPECTATOR)) {
                if (icicles) entity.removeTag(airbornePeak)
                return@addListener
            }
            if (!entity.isOnGround) {
                if (icicles) {
                    val peak = entity.getTag(airbornePeak)
                    if (peak == null || peak.instance !== instance || entity.position.y() > peak.y) {
                        entity.setTag(airbornePeak, AirbornePeak(instance, entity.position.y()))
                    }
                }
                return@addListener
            }

            val feet = entity.position.sub(0.0, 0.001, 0.0)
            if (instance.getChunkAt(feet) == null) return@addListener
            val supportingBlock = instance.getBlock(feet)
            if (icicles) {
                val peak = entity.getTag(airbornePeak)
                if (peak != null) {
                    entity.removeTag(airbornePeak)
                    if (peak.instance === instance && supportingBlock.compare(Block.ICICLE) &&
                        supportingBlock.getProperty("vertical_direction") == "up" && supportingBlock.getProperty("thickness") == "tip"
                    ) {
                        val distance = peak.y - entity.position.y()
                        if (distance > 0) {
                            val damage = ceil((distance - 0.5) * 2).coerceAtLeast(0.0).toFloat()
                            if (damage > 0) entity.damage(RegistryKey.of("minecraft:stalagmite"), damage)
                        }
                    }
                }
            }
            if (brittleIce && supportingBlock.compare(Block.BRITTLE_ICE)) {
                stepOnBrittleIce(instance, BlockVec(feet.blockX(), feet.blockY(), feet.blockZ()), entity.entityType)
            }
        }
    }
}

internal fun stepOnBrittleIce(instance: Instance, position: Point, type: EntityType) {
    if (EntityType.staticRegistry().getTag(EntityTypeTags.DOES_NOT_BREAK_BRITTLE_ICE)?.contains(type) == true) return
    val current = instance.getBlock(position)
    val key = BlockVec(position.blockX(), position.blockY(), position.blockZ())
    if (!current.compare(Block.BRITTLE_ICE) ||
        (instance.getTag(BRITTLE_ICE_COOLDOWNS)?.get(key) ?: Long.MIN_VALUE) > instance.worldAge
    ) return
    if (!crackBrittleIce(instance, position, current)) return

    for (face in BlockFace.entries) {
        val adjacent = position.relative(face)
        if (instance.getChunkAt(adjacent) == null) continue
        val block = instance.getBlock(adjacent)
        if (block.compare(Block.BRITTLE_ICE)) crackBrittleIce(instance, adjacent, block)
    }
}

private fun crackBrittleIce(instance: Instance, position: Point, block: Block): Boolean {
    val age = block.getProperty("age")?.toIntOrNull() ?: return false
    val viewers = instance.getChunkAt(position)?.viewers.orEmpty()
    if (age >= 3) {
        instance.setBlock(position, Block.AIR)
        PacketSendingUtils.sendGroupedPacket(
            viewers,
            WorldEventPacket(WorldEvent.PARTICLES_AND_SOUND_DESTROY_BLOCK.id(), position, block.stateId(), false),
        )
        VibrationBus.emit(instance, position, BLOCK_DESTROY_VIBRATION)
        return true
    }

    instance.setBlock(
        position,
        block.withProperty("age", (age + 1).toString()),
        false,
    )
    scheduleBrittleIceCooldown(instance, position)
    if (age == 0) {
        PacketSendingUtils.sendGroupedPacket(
            viewers,
            WorldEventPacket(WorldEvent.PARTICLES_DESTROY_BLOCK.id(), position, block.stateId(), false),
        )
    }
    instance.playSound(Sound.sound(SoundEvent.BLOCK_BRITTLE_ICE_CRACK, Sound.Source.BLOCK, 1f, 1f), position)
    VibrationBus.emit(instance, position, BLOCK_CHANGE_VIBRATION)
    return false
}

private fun scheduleBrittleIceCooldown(instance: Instance, position: Point) {
    val cooldowns = instance.getTag(BRITTLE_ICE_COOLDOWNS) ?: synchronized(instance) {
        instance.getTag(BRITTLE_ICE_COOLDOWNS) ?: ConcurrentHashMap<BlockVec, Long>().also {
            instance.setTag(BRITTLE_ICE_COOLDOWNS, it)
        }
    }
    val key = BlockVec(position.blockX(), position.blockY(), position.blockZ())
    val expiresAt = instance.worldAge + BRITTLE_ICE_CRACK_INTERVAL
    if (cooldowns.compute(key) { _, existing -> existing?.takeIf { it > instance.worldAge } ?: expiresAt } != expiresAt) return
    instance.scheduler().scheduleTask(
        {
            cooldowns.remove(key, expiresAt)
            TaskSchedule.stop()
        },
        TaskSchedule.tick(BRITTLE_ICE_CRACK_INTERVAL),
    )
}
