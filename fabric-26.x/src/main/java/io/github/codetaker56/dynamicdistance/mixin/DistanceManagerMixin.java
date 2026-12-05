package io.github.codetaker56.dynamicdistance.mixin;

import io.github.codetaker56.dynamicdistance.DynamicDistance;
import io.github.codetaker56.dynamicdistance.SimulationTicketController;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.objects.ObjectSet;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ChunkLevel;
import net.minecraft.server.level.DistanceManager;
import net.minecraft.server.level.FullChunkStatus;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.Ticket;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.TicketStorage;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

@Mixin(DistanceManager.class)
public abstract class DistanceManagerMixin implements SimulationTicketController {
    @Shadow @Final private Long2ObjectMap<ObjectSet<ServerPlayer>> playersPerChunk;
    @Shadow @Final private TicketStorage ticketStorage;
    @Shadow private int getPlayerTicketLevel() { throw new AssertionError(); }

    @Inject(method = {"addPlayer", "removePlayer"}, at = @At("RETURN"))
    private void dynamicdistance$membershipChanged(SectionPos section, ServerPlayer player, CallbackInfo ci) {
        dynamicdistance$refreshSimulationTicket(section.chunk().pack());
    }

    @Inject(method = "updateSimulationDistance", at = @At("RETURN"))
    private void dynamicdistance$globalDistanceChanged(int distance, CallbackInfo ci) {
        // Vanilla just replaced every player simulation ticket with the new global level.
        for (long chunk : playersPerChunk.keySet()) {
            dynamicdistance$refreshSimulationTicket(chunk);
        }
    }

    @Override
    public void dynamicdistance$refreshSimulationTicket(long chunk) {
        ObjectSet<ServerPlayer> players = playersPerChunk.get(chunk);
        int strongestLevel = Integer.MAX_VALUE;
        if (players != null) {
            int base = ChunkLevel.byStatus(FullChunkStatus.ENTITY_TICKING);
            for (ServerPlayer member : players) {
                Integer applied = DynamicDistance.service().appliedSimulationDistance(member);
                int level = applied == null ? getPlayerTicketLevel() : Math.max(0, base - applied);
                strongestLevel = Math.min(strongestLevel, level);
            }
        }
        // TicketStorage merges by (type, level). Keep one strongest player ticket per occupied chunk.
        // Snapshot the list before editing it. Add the desired level first to avoid a transient gap.
        List<Ticket> existing = List.copyOf(ticketStorage.getTickets(chunk));
        if (players != null && !players.isEmpty()) {
            int requiredLevel = strongestLevel;
            boolean alreadyPresent = existing.stream().anyMatch(ticket ->
                    ticket.getType() == TicketType.PLAYER_SIMULATION && ticket.getTicketLevel() == requiredLevel);
            if (!alreadyPresent) {
                ticketStorage.addTicket(chunk, new Ticket(TicketType.PLAYER_SIMULATION, requiredLevel));
            }
        }
        for (Ticket ticket : existing) {
            if (ticket.getType() == TicketType.PLAYER_SIMULATION && ticket.getTicketLevel() != strongestLevel) {
                ticketStorage.removeTicket(chunk, ticket);
            }
        }
    }
}
