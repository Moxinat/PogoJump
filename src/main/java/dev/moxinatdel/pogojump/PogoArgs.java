package dev.moxinatdel.pogojump;

import com.hypixel.hytale.server.core.command.system.CommandManager;
import com.hypixel.hytale.server.core.command.system.CommandSender;
import com.hypixel.hytale.server.core.command.system.ParseResult;
import com.hypixel.hytale.server.core.command.system.arguments.types.SingleArgumentType;
import com.hypixel.hytale.server.core.command.system.suggestion.SuggestionResult;

import javax.annotation.Nonnull;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;

/**
 * 0.4.28: argument types with a suggestion list, so the game shows the choices in its Suggestions
 * box as you type (like /set's block list). The client asks the server for suggestions by argument
 * TYPE, so the list has to live on the type: a per-argument .suggest(...) is never asked.
 */
final class PogoArgs {
    private PogoArgs() { }

    private static final String NAME = "server.commands.parsing.argtype.string.name";
    private static final String USAGE = "server.commands.parsing.argtype.string.usage";

    /** A word argument whose suggestions come from `values` (asked again whenever the player types). */
    static SingleArgumentType<String> list(Function<CommandSender, Collection<String>> values) {
        return new SingleArgumentType<>(NAME, USAGE) {
            @Override public String parse(String input, ParseResult parseResult) { return input; }

            @Override public void suggest(@Nonnull CommandSender sender, @Nonnull String text, int typed,
                                          @Nonnull SuggestionResult result) {
                String t = text.trim().toLowerCase(Locale.ROOT);
                for (String v : values.apply(sender))
                    if (v.toLowerCase(Locale.ROOT).startsWith(t)) result.suggest(v);
            }

            @Override public int getSuggestionValueCount() {
                try { return Math.max(1, values.apply(null).size()); }
                catch (RuntimeException ex) { return 1; }
            }
        };
    }

    /** A fixed list of choices. */
    static SingleArgumentType<String> choices(String... values) {
        List<String> all = List.of(values);
        return list(sender -> all);
    }

    /** Tell everyone's game to fetch these lists again (after an arena or platform area is made or deleted). */
    static void refresh(SingleArgumentType<?>... types) {
        try {
            String[] ids = new String[types.length];
            for (int i = 0; i < types.length; i++) ids[i] = types[i].getSuggestionTypeId();
            CommandManager.get().broadcastArgCacheInvalidation(ids);
        } catch (RuntimeException ignored) { }
    }
}
