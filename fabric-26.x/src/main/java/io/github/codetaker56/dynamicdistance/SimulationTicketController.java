package io.github.codetaker56.dynamicdistance;

/** Recomputes a player simulation ticket in this dimension after a distance override changes. */
public interface SimulationTicketController {
    void dynamicdistance$refreshSimulationTicket(long chunk);
}
