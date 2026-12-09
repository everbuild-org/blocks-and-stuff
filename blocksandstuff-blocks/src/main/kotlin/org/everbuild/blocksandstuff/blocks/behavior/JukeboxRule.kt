package org.everbuild.blocksandstuff.blocks.behavior

import net.minestom.server.MinecraftServer
import net.minestom.server.component.DataComponents
import net.minestom.server.coordinate.Point
import net.minestom.server.entity.GameMode
import net.minestom.server.entity.PlayerHand
import net.minestom.server.instance.Instance
import net.minestom.server.instance.block.Block
import net.minestom.server.instance.block.BlockFace
import net.minestom.server.instance.block.BlockTags
import net.minestom.server.item.ItemStack
import net.minestom.server.network.packet.server.play.WorldEventPacket
import net.minestom.server.tag.Tag
import net.minestom.server.utils.PacketSendingUtils
import net.minestom.server.worldevent.WorldEvent
import org.everbuild.blocksandstuff.common.blockinventory.BlockInventoryHolder
import org.everbuild.blocksandstuff.common.blockinventory.PhysicalInventory
import org.everbuild.blocksandstuff.common.item.DroppedItemFactory
import org.everbuild.blocksandstuff.redstone.RedstoneRegistrations
import org.everbuild.twaddle.stacked_behaviour.Rule
import org.everbuild.twaddle.stacked_behaviour.RuleResult
import org.everbuild.twaddle.stacked_behaviour_block.ruleset.BlockRulesetEditor
import org.everbuild.twaddle.stacked_behaviour_block.type.DestroyActivityContext
import org.everbuild.twaddle.stacked_behaviour_block.type.InteractionActivityContext
import org.everbuild.twaddle.stacked_behaviour_block.type.TickActivityContext
import org.everbuild.twaddle.stacked_behaviour_block.type.destroy
import org.everbuild.twaddle.stacked_behaviour_block.type.interact
import org.everbuild.twaddle.stacked_behaviour_block.type.tick
import kotlin.math.ceil

private val JUKEBOX_RECORD_TAG: Tag<ItemStack> = Tag.ItemStack("RecordItem")
private val PLAYLIST_POSITION: Tag<Int> = Tag.Integer("playlist_position")
private val SONG_END_TICK = Tag.Long("blocksandstuff:jukebox_song_end")

internal fun jukeboxPlaying(instance: Instance, block: Block): Boolean =
    (block.getTag(SONG_END_TICK) ?: Long.MIN_VALUE) > instance.worldAge

internal fun jukeboxComparatorOutput(block: Block): Int {
    val songKey = block.getTag(JUKEBOX_RECORD_TAG)?.get(DataComponents.JUKEBOX_PLAYABLE) ?: return 0
    return MinecraftServer.getJukeboxSongRegistry().get(songKey)?.comparatorOutput() ?: 0
}

val JUKEBOX_RULE: Rule<InteractionActivityContext> =
    Rule("blocksandstuff:jukebox") { ctx ->
        val instance = ctx.instance
        val position = ctx.blockPosition
        val block = instance.getBlock(position)
        val stored = block.getTag(JUKEBOX_RECORD_TAG)
        val held = if (ctx.hand == PlayerHand.MAIN) ctx.player.itemInMainHand else ctx.player.itemInOffHand
        val heldSong = held.get(DataComponents.JUKEBOX_PLAYABLE)
        val playlist = playlistInventory(instance, position)

        if (heldSong != null && (stored == null || playlist == null)) {
            if (MinecraftServer.getJukeboxSongRegistry().get(heldSong) == null) return@Rule RuleResult.Next
            if (stored != null) {
                sendJukeboxEvent(instance, position, WorldEvent.SOUND_STOP_JUKEBOX_SONG)
                DroppedItemFactory.maybeDrop(instance, position, stored)
            }
            playRecord(instance, position, block, held.withAmount(1))
            if (ctx.player.gameMode != GameMode.CREATIVE) {
                val remainder = if (held.amount() == 1) ItemStack.AIR else held.withAmount(held.amount() - 1)
                if (ctx.hand == PlayerHand.MAIN) ctx.player.itemInMainHand = remainder else ctx.player.itemInOffHand = remainder
            }
            return@Rule RuleResult.Consume
        }

        if (stored == null || (!held.isAir && playlist == null)) return@Rule RuleResult.Next

        sendJukeboxEvent(instance, position, WorldEvent.SOUND_STOP_JUKEBOX_SONG)
        val dropPosition = if (playlist == null) position else position.add(0.0, 2.0, 0.0)
        DroppedItemFactory.maybeDrop(instance, dropPosition, stored)
        val empty = block.withTag(JUKEBOX_RECORD_TAG, null).withTag(SONG_END_TICK, null).withProperty("has_record", "false")
        instance.setBlock(position, empty, false)
        RedstoneRegistrations.notifyContainerChanged(instance, position)
        RuleResult.Consume
    }

internal val JUKEBOX_TICK_RULE: Rule<TickActivityContext> =
    Rule("blocksandstuff:jukebox_tick") { ctx ->
        val instance = ctx.instance
        val position = ctx.blockPosition
        val playlist = playlistInventory(instance, position)
        val state = ctx.block.withProperty("playlist_mode", (playlist != null).toString())
        if (state.getProperty("playlist_mode") != ctx.block.getProperty("playlist_mode")) {
            instance.setBlock(position, state, false)
        }
        val endTick = state.getTag(SONG_END_TICK)
        if (endTick != null) {
            if (instance.worldAge < endTick) return@Rule RuleResult.Next
            sendJukeboxEvent(instance, position, WorldEvent.SOUND_STOP_JUKEBOX_SONG)
            if (playlist == null) {
                instance.setBlock(position, state.withTag(SONG_END_TICK, null), false)
                RedstoneRegistrations.notifyContainerChanged(instance, position)
                return@Rule RuleResult.Next
            }
        }
        if (playlist != null) advancePlaylist(instance, position, state, playlist)
        RuleResult.Next
    }

private fun playlistInventory(instance: Instance, position: Point): PhysicalInventory? {
    val above = position.relative(BlockFace.TOP)
    val chest = instance.getBlock(above)
    if (!isJukeboxPlaylistContainer(chest)) return null
    return (chest.handler() as? BlockInventoryHolder)?.getInventory(instance, above)
}

internal fun isJukeboxPlaylistContainer(block: Block): Boolean =
    block.getProperty("type") == "single" &&
        block.handler() is BlockInventoryHolder &&
        Block.staticRegistry().getTag(BlockTags.JUKEBOX_CONTAINERS)?.contains(block) == true

private fun advancePlaylist(instance: Instance, position: Point, block: Block, playlist: PhysicalInventory) {
    val stored = block.getTag(JUKEBOX_RECORD_TAG)
    val size = playlist.archetype.size
    val current = (block.getTag(PLAYLIST_POSITION) ?: -1).coerceIn(-1, size)
    val songs = MinecraftServer.getJukeboxSongRegistry()
    for (offset in 1..size) {
        val slot = (current + offset) % size
        val candidate = playlist[slot]
        val key = candidate.get(DataComponents.JUKEBOX_PLAYABLE) ?: continue
        if (songs.get(key) == null || !playlist.canPlaceItem(slot, stored ?: ItemStack.AIR)) continue
        playlist.transact { set -> set(slot, stored) }
        playRecord(instance, position, block.withTag(PLAYLIST_POSITION, slot), candidate)
        return
    }

    if (stored != null) {
        playRecord(instance, position, block.withTag(PLAYLIST_POSITION, null), stored)
    } else if (block.getTag(PLAYLIST_POSITION) != null) {
        instance.setBlock(position, block.withTag(PLAYLIST_POSITION, null), false)
    }
}

private fun playRecord(instance: Instance, position: Point, block: Block, record: ItemStack) {
    val key = record.get(DataComponents.JUKEBOX_PLAYABLE) ?: return
    val registry = MinecraftServer.getJukeboxSongRegistry()
    val song = registry.get(key) ?: return
    val duration = ceil(song.lengthInSeconds() * 20).toLong() + 20
    instance.setBlock(
        position,
        block.withTag(JUKEBOX_RECORD_TAG, record)
            .withTag(SONG_END_TICK, instance.worldAge + duration)
            .withProperty("has_record", "true"),
        false,
    )
    sendJukeboxEvent(instance, position, WorldEvent.SOUND_PLAY_JUKEBOX_SONG, registry.getId(key))
    RedstoneRegistrations.notifyContainerChanged(instance, position)
}

val JUKEBOX_DESTROY_RULE: Rule<DestroyActivityContext> =
    Rule("blocksandstuff:jukebox_destroy") { ctx ->
        if (ctx.newBlock.key() == ctx.block.key()) return@Rule RuleResult.Next
        val stored = ctx.block.getTag(JUKEBOX_RECORD_TAG) ?: return@Rule RuleResult.Next

        sendJukeboxEvent(ctx.instance, ctx.blockPosition, WorldEvent.SOUND_STOP_JUKEBOX_SONG)
        DroppedItemFactory.maybeDrop(ctx.instance, ctx.blockPosition, stored)
        RuleResult.Next
    }

private fun sendJukeboxEvent(instance: Instance, position: Point, event: WorldEvent, data: Int = 0) {
    val viewers = instance.getChunkAt(position)?.viewers.orEmpty()
    PacketSendingUtils.sendGroupedPacket(viewers, WorldEventPacket(event.id(), position, data, false))
}

fun BlockRulesetEditor.addJukebox() {
    blocks(Block.JUKEBOX) {
        interact.append { install(JUKEBOX_RULE) }
        destroy.append { install(JUKEBOX_DESTROY_RULE) }
        tick.append { install(JUKEBOX_TICK_RULE) }
    }
}
