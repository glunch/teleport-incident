package glunch.tpincident;

import com.mojang.serialization.Codec;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

import java.util.ArrayList;
import java.util.List;

final class IncidentStore extends SavedData {
    static final Codec<IncidentStore> CODEC = Incident.CODEC.listOf().fieldOf("incidents")
        .xmap(IncidentStore::new, store -> List.copyOf(store.events)).codec();
    static final SavedDataType<IncidentStore> TYPE = new SavedDataType<>(
        Identifier.fromNamespaceAndPath("tpincident", "events"),
        () -> new IncidentStore(List.of()), CODEC, null);

    private final List<Incident> events;

    private IncidentStore(List<Incident> events) {
        this.events = new ArrayList<>(events);
    }

    void add(Incident incident) {
        events.add(incident);
        setDirty();
    }

    int size() { return events.size(); }

    void tick(ServerLevel level, long now) {
        var it = events.iterator();
        while (it.hasNext()) {
            Incident incident = it.next();
            if (incident.tick(level, now)) {
                it.remove();
                setDirty();
            } else if (incident.active()) {
                setDirty();
            }
        }
    }
}
