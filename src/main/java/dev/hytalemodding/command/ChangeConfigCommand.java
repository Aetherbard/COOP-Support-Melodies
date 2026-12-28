package dev.hytalemodding.command;

import com.hypixel.hytale.codec.ExtraInfo;
import com.hypixel.hytale.logger.HytaleLogger;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.command.system.CommandContext;
import com.hypixel.hytale.server.core.command.system.arguments.system.RequiredArg;
import com.hypixel.hytale.server.core.command.system.arguments.types.ArgTypes;
import com.hypixel.hytale.server.core.command.system.basecommands.CommandBase;
import com.hypixel.hytale.server.core.util.Config;
import dev.hytalemodding.config.CoopSupportMelodiesConfig;
import org.bson.BsonBoolean;
import org.bson.BsonDocument;
import org.bson.BsonDouble;
import org.bson.BsonInt64;
import org.bson.BsonValue;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.List;
import java.util.logging.Level;

/**
 * Testing aid: changes one setting while the server runs, for example "/changeconfig SpeedBuff SpeedMultiplier 3".
 *
 * It turns the settings into JSON, changes one value and turns them back. Because it never names a setting itself,
 * any section or setting added to the config later works here without changes.
 * Hytale only lets operators and the server console use it, which is the default for commands.
 */
public class ChangeConfigCommand extends CommandBase {

    private static final HytaleLogger LOGGER = HytaleLogger.forEnclosingClass();

    private final RequiredArg<String> sectionArg =
        this.withRequiredArg("section", "Section of the settings file, such as SpeedBuff", ArgTypes.STRING);
    private final RequiredArg<String> settingArg =
        this.withRequiredArg("setting", "Setting in that section, such as SpeedMultiplier", ArgTypes.STRING);
    private final RequiredArg<String> valueArg =
        this.withRequiredArg("value", "The new value", ArgTypes.STRING);

    private final Config<CoopSupportMelodiesConfig> config;
    private final Runnable afterChange;

    /** @param afterChange runs after each change, for values that Hytale has to be told about */
    public ChangeConfigCommand(@Nonnull Config<CoopSupportMelodiesConfig> config, @Nonnull Runnable afterChange) {
        super("changeconfig", "Changes a COOP-Support-Melodies setting while the server is running");
        this.config = config;
        this.afterChange = afterChange;
    }

    // "synchronized" makes two people using the command at once take turns, so neither change is lost.
    @Override
    protected synchronized void executeSync(@Nonnull CommandContext context) {
        CoopSupportMelodiesConfig settings = config.get();
        BsonDocument json = CoopSupportMelodiesConfig.CODEC.encode(settings, new ExtraInfo());

        String section = findKey(json, sectionArg.get(context));
        if (section == null || !json.get(section).isDocument()) {
            List<String> sections = json.keySet().stream().filter(key -> json.get(key).isDocument()).toList();
            reply(context, "Unknown section. Choose from: " + String.join(", ", sections));
            return;
        }

        BsonDocument values = json.getDocument(section);
        String setting = findKey(values, settingArg.get(context));
        if (setting == null) {
            List<String> current = values.keySet().stream().map(key -> key + " = " + show(values.get(key))).toList();
            reply(context, "Unknown setting. " + section + " has: " + String.join(", ", current));
            return;
        }

        BsonValue oldValue = values.get(setting);
        BsonValue newValue = parse(valueArg.get(context), oldValue);
        if (newValue == null) {
            String expected = oldValue.isBoolean() ? "true or false"
                : oldValue.isInt64() ? "a whole number, 0 or higher" : "a number, 0 or higher";
            reply(context, setting + " must be " + expected + ". It is still " + show(oldValue));
            return;
        }

        values.put(setting, newValue);
        settings.copyFrom(CoopSupportMelodiesConfig.CODEC.decode(json, new ExtraInfo()));
        afterChange.run();
        config.save();

        String change = section + " " + setting + ": " + show(oldValue) + " -> " + show(newValue);
        reply(context, change);
        LOGGER.at(Level.INFO).log("%s changed %s", context.sender().getUsername(), change);
    }

    /** Finds a name without caring about capital letters, so "speedbuff" works too. */
    @Nullable
    private static String findKey(@Nonnull BsonDocument json, @Nonnull String name) {
        return json.keySet().stream().filter(key -> key.equalsIgnoreCase(name)).findFirst().orElse(null);
    }

    /** Reads the text as the same type as the old value. Returns null if it doesn't fit. */
    @Nullable
    private static BsonValue parse(@Nonnull String text, @Nonnull BsonValue oldValue) {
        if (oldValue.isBoolean()) {
            if (text.equalsIgnoreCase("true")) {
                return BsonBoolean.TRUE;
            }
            return text.equalsIgnoreCase("false") ? BsonBoolean.FALSE : null;
        }
        try {
            if (oldValue.isInt64()) {
                long number = Long.parseLong(text);
                return number >= 0 ? new BsonInt64(number) : null;
            }
            double number = Double.parseDouble(text);
            // isFinite rejects "NaN" and "Infinity", which Java would otherwise accept as numbers.
            return Double.isFinite(number) && number >= 0 ? new BsonDouble(number) : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    @Nonnull
    private static String show(@Nonnull BsonValue value) {
        if (value.isBoolean()) {
            return String.valueOf(value.asBoolean().getValue());
        }
        return value.isInt64() ? String.valueOf(value.asInt64().getValue()) : String.valueOf(value.asDouble().getValue());
    }

    private static void reply(@Nonnull CommandContext context, @Nonnull String text) {
        context.sendMessage(Message.raw("[COOP-Support-Melodies] " + text));
    }
}
