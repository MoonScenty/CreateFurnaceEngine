package me.moonscenty.createfurnaceengine;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.ModConfigSpec;

public final class Config {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    private static final String DEFAULT_HEAT_SINK = "minecraft:copper_block";

    public static final ModConfigSpec.IntValue BASE_RPM = BUILDER
        .comment("Furnace Engine RPM when no heat sink is adjacent to the furnace")
        .defineInRange("baseRpm", 40, 1, 256);
    public static final ModConfigSpec.IntValue BASE_SU_PER_RPM = BUILDER
        .comment("Furnace Engine stress capacity per RPM when no heat sink is present")
        .defineInRange("baseSuPerRpm", 32, 1, 1024);
    public static final ModConfigSpec.ConfigValue<List<? extends String>> HEAT_SINK_BLOCKS = BUILDER
        .comment("Blocks recognized as heat sinks. Any one of them touching the furnace is enough.",
            "An entry is either a block id, or a block tag written with a leading '#'.",
            "Example: [\"minecraft:copper_block\", \"#c:storage_blocks/iron\"]",
            "Ids from mods that are not installed are ignored. An empty list disables heat sinks.")
        .defineListAllowEmpty("heatSinkBlocks", List.of(DEFAULT_HEAT_SINK),
            () -> DEFAULT_HEAT_SINK, Config::isHeatSinkEntry);
    public static final ModConfigSpec.IntValue HEAT_SINK_RPM = BUILDER
        .comment("Furnace Engine RPM when at least one heat sink is adjacent to the furnace")
        .defineInRange("heatSinkRpm", 32, 1, 256);
    public static final ModConfigSpec.IntValue HEAT_SINK_SU_PER_RPM = BUILDER
        .comment("Furnace Engine stress capacity per RPM when a heat sink is present")
        .defineInRange("heatSinkSuPerRpm", 32, 1, 1024);

    public static final ModConfigSpec SPEC = BUILDER.build();

    // Resolved form of HEAT_SINK_BLOCKS, rebuilt whenever that list is replaced.
    private static List<? extends String> resolvedFrom;
    private static Set<Block> heatSinkBlocks = Set.of();
    private static List<TagKey<Block>> heatSinkTags = List.of();

    private Config() {}

    /** Whether this block counts as a heat sink under the current config. */
    public static boolean isHeatSink(BlockState state) {
        resolve();
        if (heatSinkBlocks.contains(state.getBlock())) return true;
        for (TagKey<Block> tag : heatSinkTags)
            if (state.is(tag)) return true;
        return false;
    }

    // The entries cannot be turned into blocks while the spec is being built, since the registry is
    // still empty then, so the parse waits until something asks. ConfigValue#get hands back one
    // cached list until a reload swaps it, which makes the list itself the cache key: same
    // instance, same answer, and a reloaded config parses exactly once.
    private static void resolve() {
        List<? extends String> entries = HEAT_SINK_BLOCKS.get();
        if (entries == resolvedFrom) return;

        Set<Block> blocks = new HashSet<>();
        List<TagKey<Block>> tags = new ArrayList<>();
        for (String entry : entries) {
            if (entry.startsWith("#")) {
                ResourceLocation tagId = ResourceLocation.tryParse(entry.substring(1));
                // A tag nothing populates is not an error; it simply never matches.
                if (tagId != null) tags.add(TagKey.create(Registries.BLOCK, tagId));
                continue;
            }
            ResourceLocation blockId = ResourceLocation.tryParse(entry);
            // An id from a mod that is not installed is skipped rather than failing the whole list,
            // so one shared config can name blocks from several optional mods.
            if (blockId != null && BuiltInRegistries.BLOCK.containsKey(blockId))
                blocks.add(BuiltInRegistries.BLOCK.get(blockId));
        }

        heatSinkBlocks = blocks;
        heatSinkTags = tags;
        resolvedFrom = entries;
    }

    private static boolean isHeatSinkEntry(Object value) {
        if (!(value instanceof String entry)) return false;
        return ResourceLocation.tryParse(entry.startsWith("#") ? entry.substring(1) : entry) != null;
    }
}
