package dev.moxinat.pogojump.input;

import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.protocol.Packet;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.command.system.CommandContext;
import com.hypixel.hytale.server.core.command.system.basecommands.AbstractPlayerCommand;
import com.hypixel.hytale.server.core.io.adapter.PlayerPacketFilter;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import javax.annotation.Nonnull;
import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

/** Opt-in read-only packet trace; never modifies or cancels packets. */
public final class PogoPacketDebug implements PlayerPacketFilter {
    private static final long DURATION_NANOS = TimeUnit.SECONDS.toNanos(20);
    private static final int MAX_LINES = 1500;
    private static final int MAX_FIELDS = 256;
    private final Map<UUID, Trace> traces = new ConcurrentHashMap<>();

    private static final class Trace {
        final long start = System.nanoTime();
        final String label;
        final Map<String, Map<String, String>> previous = new HashMap<>();
        final Map<String, Integer> counts = new TreeMap<>();
        int lines;
        Trace(UUID id) { label = id.toString().substring(0, 8); }
        void log(String message) { System.out.println("[PogoPackets " + label + "] " + message); }
        void finish(String reason) { log("END (" + reason + "), packet counts: " + counts); }
    }

    boolean toggle(UUID id) {
        Trace old = traces.remove(id);
        if (old != null) {
            synchronized (old) { old.finish("manual stop"); }
            if (System.nanoTime() - old.start < DURATION_NANOS && old.lines < MAX_LINES) return false;
        }
        Trace trace = new Trace(id);
        traces.put(id, trace);
        trace.log("START 20s; movement field changes, gameplay packet details, all other packet names.");
        return true;
    }

    public void clear() { traces.clear(); }

    @Override
    public boolean test(@Nonnull PlayerRef player, @Nonnull Packet packet) {
        UUID id = player.getUuid();
        Trace trace = traces.get(id);
        if (trace == null) return false;
        synchronized (trace) {
            if (traces.get(id) != trace) return false;
            long elapsed = System.nanoTime() - trace.start;
            if (elapsed >= DURATION_NANOS || trace.lines >= MAX_LINES) {
                if (traces.remove(id, trace)) trace.finish("time/line limit");
                return false;
            }
            String name = packet.getClass().getSimpleName();
            trace.counts.merge(name, 1, Integer::sum);
            boolean movement = name.equals("MountMovement") || name.equals("ClientMovement");
            boolean details = movement || name.equals("SyncInteractionChains")
                || name.equals("MouseInteraction") || name.equals("SetActiveSlot");
            String prefix = (elapsed / 1_000_000L) + "ms " + name;
            if (!details) {
                trace.log(prefix);
                trace.lines++;
                return false;
            }
            Map<String, String> fields = new TreeMap<>();
            flatten(packet, "", fields, 0);
            Map<String, String> before = trace.previous.put(name, fields);
            if (movement && before != null) {
                var changes = new ArrayList<String>();
                for (var entry : fields.entrySet()) {
                    if (!entry.getValue().equals(before.get(entry.getKey()))) {
                        changes.add(entry.getKey() + "=" + entry.getValue());
                    }
                }
                for (String key : before.keySet()) {
                    if (!fields.containsKey(key)) changes.add(key + "=<absent>");
                }
                if (changes.isEmpty()) return false;
                trace.log(prefix + " changed: " + String.join(", ", changes));
            } else {
                trace.log(prefix + " " + fields);
            }
            trace.lines++;
        }
        return false;
    }

    private static void flatten(Object value, String path, Map<String, String> fields, int depth) {
        if (fields.size() >= MAX_FIELDS) return;
        if (value == null) { fields.put(path, "null"); return; }
        Class<?> cls = value.getClass();
        if (value instanceof Number || value instanceof Boolean || value instanceof Character
                || value instanceof Enum<?>) {
            fields.put(path, String.valueOf(value));
            return;
        }
        if (value instanceof CharSequence) { fields.put(path, "<string>"); return; }
        if (depth >= 6) { fields.put(path, "<" + cls.getSimpleName() + ">"); return; }
        if (cls.isArray()) {
            int length = Array.getLength(value);
            fields.put(path + ".length", Integer.toString(length));
            for (int i = 0; i < Math.min(length, 16); i++) {
                flatten(Array.get(value, i), path + "[" + i + "]", fields, depth + 1);
            }
            return;
        }
        if (!cls.getPackageName().startsWith("com.hypixel.hytale.protocol")) {
            fields.put(path, "<" + cls.getSimpleName() + ">");
            return;
        }
        for (Field field : cls.getFields()) {
            if (Modifier.isStatic(field.getModifiers())) continue;
            String child = path.isEmpty() ? field.getName() : path + "." + field.getName();
            try {
                flatten(field.get(value), child, fields, depth + 1);
            } catch (IllegalAccessException | RuntimeException ignored) {
                fields.put(child, "<unavailable>");
            }
        }
    }

    public static final class ToggleCommand extends AbstractPlayerCommand {
        private final PogoPacketDebug debug;
        public ToggleCommand(PogoPacketDebug debug) {
            super("pogopackets", "Toggle a 20 second incoming packet trace in the server console");
            this.debug = debug;
        }
        @Override
        protected void execute(@Nonnull CommandContext context, @Nonnull Store<EntityStore> store,
            @Nonnull Ref<EntityStore> ref, @Nonnull PlayerRef player, @Nonnull World world) {
            boolean enabled = debug.toggle(player.getUuid());
            context.sendMessage(Message.raw(enabled
                ? "[PogoPackets] Recording for 20 seconds. Check server console. Run again to stop."
                : "[PogoPackets] Stopped. Check server console."));
        }
    }
}
