package io.github.loaflover.ballpark;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.mojang.brigadier.CommandDispatcher;
import dev.ryanhcode.sable.physics.config.block_properties.BlockStateConditionSet;
import dev.ryanhcode.sable.physics.config.block_properties.PhysicsBlockPropertiesDefinition;
import dev.ryanhcode.sable.physics.config.block_properties.PhysicsBlockPropertiesDefinitionLoader;
import dev.ryanhcode.sable.physics.config.block_properties.PhysicsBlockPropertyHelper;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;
import java.util.Set;
import java.util.TreeMap;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Mod("ballpark_weights")
public final class Ballpark {
    public static final Logger LOG = LoggerFactory.getLogger("Ballpark Weights");
    private static final ResourceLocation MASS = ResourceLocation.fromNamespaceAndPath("sable", "mass");
    private static final double[] STEPS = {0.25, 0.5, 1, 2, 4};
    /** Made by, or looked after by, the people who chose the weights: what they left alone is left alone here too. */
    private static final String DEFAULT_SKIP = "minecraft,create,sable,simulated,aeronautics,offroad";

    private record Estimate(double weight, double doubled, Material material, double volume, boolean hollow) {
    }

    private static final Set<String> skip = new HashSet<>();
    private static final Map<Block, Estimate> estimates = new java.util.IdentityHashMap<>();
    private static final Set<Block> chosen = new HashSet<>();

    public Ballpark() {
        loadConfig(FMLPaths.CONFIGDIR.get().resolve("ballpark_weights.properties"));
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent e) -> commands(e.getDispatcher()));
    }

    private static void loadConfig(Path file) {
        Properties p = new Properties();
        try {
            if (Files.exists(file)) {
                try (var r = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                    p.load(r);
                }
            } else {
                Files.createDirectories(file.getParent());
                Files.write(file, List.of("# Mods whose blocks Ballpark Weights leaves alone, by id, separated by commas.",
                        "# A single block works too, for example: somemod:big_engine", "skip=" + DEFAULT_SKIP), StandardCharsets.UTF_8);
            }
        } catch (IOException | IllegalArgumentException e) {
            LOG.warn("Could not use {}, using defaults", file, e);
        }
        for (String s : p.getProperty("skip", DEFAULT_SKIP).split(",")) if (!s.isBlank()) skip.add(s.trim());
    }

    // ---- estimating ----

    public static void fillGaps(PhysicsBlockPropertiesDefinitionLoader loader) {
        long start = System.nanoTime();
        boolean first = estimates.isEmpty();
        chosen.clear();
        for (PhysicsBlockPropertiesDefinition d : loader.getDefinitions()) {
            if (setsWeight(d)) blocks(d.selector()).forEach(chosen::add);
        }
        estimates.clear();
        for (Block block : BuiltInRegistries.BLOCK) {
            ResourceLocation id = BuiltInRegistries.BLOCK.getKey(block);
            if (chosen.contains(block) || skip.contains(id.getNamespace()) || skip.contains(id.toString())) continue;
            Estimate e = estimate(block);
            if (e == null) continue;
            estimates.put(block, e);
            PhysicsBlockPropertiesDefinitionLoader.applyToBlocks(definition(id, e));
        }
        if (first) {
            LOG.info("Estimated the weight of {} blocks in {} ms; {} blocks already had one.", estimates.size(),
                    (System.nanoTime() - start) / 1_000_000, chosen.size());
        }
    }

    private static boolean setsWeight(PhysicsBlockPropertiesDefinition d) {
        return d.properties().containsKey(MASS)
                || d.overrides().map(o -> o.values().stream().anyMatch(v -> v.containsKey(MASS))).orElse(false);
    }

    private static List<Block> blocks(ExtraCodecs.TagOrElementLocation selector) {
        List<Block> out = new ArrayList<>();
        if (selector.tag()) {
            BuiltInRegistries.BLOCK.getTag(TagKey.create(Registries.BLOCK, selector.id())).ifPresent(t -> t.forEach(h -> out.add(h.value())));
        } else {
            BuiltInRegistries.BLOCK.getOptional(selector.id()).ifPresent(out::add);
        }
        return out;
    }

    /** Returns null for blocks nothing can bump into, which Sable gives no weight anyway. */
    private static Estimate estimate(Block block) {
        BlockState state = block.defaultBlockState();
        double volume;
        try {
            volume = 0;
            for (AABB box : state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).toAabbs()) {
                volume += box.getXsize() * box.getYsize() * box.getZsize();
            }
        } catch (RuntimeException e) {
            // Some blocks need a real world to know their shape.
            volume = 1;
        }
        if (volume <= 0) return null;
        volume = Math.min(volume, 1);
        Material material = Material.of(state);
        boolean hollow = Material.hollow(state);
        double full = material.weight * (hollow ? 0.5 : 1);
        boolean slab = block instanceof SlabBlock;
        return new Estimate(snap(full * volume), slab ? snap(full * volume * 2) : 0, material, volume, hollow);
    }

    /** Nearest of Sable's own steps, so estimates look like the weights people chose. */
    private static double snap(double weight) {
        double best = STEPS[0];
        for (double s : STEPS) if (Math.abs(Math.log(weight / s)) < Math.abs(Math.log(weight / best))) best = s;
        return best;
    }

    private static PhysicsBlockPropertiesDefinition definition(ResourceLocation id, Estimate e) {
        Optional<Map<BlockStateConditionSet, Map<ResourceLocation, Object>>> overrides = e.doubled == 0 ? Optional.empty()
                : Optional.of(Map.of(BlockStateConditionSet.parse("type=double").getOrThrow(), Map.of(MASS, e.doubled)));
        return new PhysicsBlockPropertiesDefinition(new ExtraCodecs.TagOrElementLocation(id, false), 1000, Map.of(MASS, e.weight), overrides);
    }

    // ---- commands ----

    private static void commands(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("ballpark").requires(s -> s.hasPermission(2))
                .then(Commands.literal("inspect").executes(c -> {
                    HitResult hit = c.getSource().getPlayerOrException().pick(20, 0, false);
                    if (!(hit instanceof BlockHitResult b) || hit.getType() != HitResult.Type.BLOCK) {
                        c.getSource().sendFailure(Component.literal("Look at a block first."));
                        return 0;
                    }
                    return inspect(c.getSource(), b.getBlockPos());
                }).then(Commands.argument("pos", BlockPosArgument.blockPos())
                        .executes(c -> inspect(c.getSource(), BlockPosArgument.getLoadedBlockPos(c, "pos")))))
                .then(Commands.literal("report").executes(c -> report(c.getSource())))
                .then(Commands.literal("export").executes(c -> export(c.getSource()))));
    }

    private static int inspect(CommandSourceStack source, BlockPos pos) {
        BlockState state = source.getLevel().getBlockState(pos);
        Block block = state.getBlock();
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(block);
        double mass = PhysicsBlockPropertyHelper.getMass(source.getLevel(), pos, state);
        Estimate e = estimates.get(block);
        String why = e != null ? "estimated: " + e.material.name().toLowerCase(java.util.Locale.ROOT) + ", " + Math.round(e.volume * 100)
                + "% of a block" + (e.hollow ? ", hollow" : "")
                : chosen.contains(block) ? "chosen by Sable, the mod or a data pack" : "no weight set, so Sable's default";
        StringBuilder text = new StringBuilder(id + " weighs " + mass + " (" + why + "). To compare:");
        Block[] known = {Blocks.WHITE_WOOL, Blocks.OAK_PLANKS, Blocks.STONE, Blocks.IRON_BLOCK};
        String[] names = {" wool ", ", oak planks ", ", stone ", ", iron block "};
        for (int i = 0; i < known.length; i++) {
            text.append(names[i]).append(PhysicsBlockPropertyHelper.getMass(source.getLevel(), pos, known[i].defaultBlockState()));
        }
        source.sendSuccess(() -> Component.literal(text.append('.').toString()), false);
        return 1;
    }

    private static int report(CommandSourceStack source) {
        Map<String, int[]> mods = new TreeMap<>();
        for (Block b : chosen) mods.computeIfAbsent(BuiltInRegistries.BLOCK.getKey(b).getNamespace(), k -> new int[2])[0]++;
        for (Block b : estimates.keySet()) mods.computeIfAbsent(BuiltInRegistries.BLOCK.getKey(b).getNamespace(), k -> new int[2])[1]++;
        StringBuilder text = new StringBuilder("Estimated " + estimates.size() + " blocks:");
        mods.entrySet().stream().filter(m -> m.getValue()[1] > 0)
                .sorted(Comparator.comparingInt((Map.Entry<String, int[]> m) -> m.getValue()[1]).reversed())
                .forEach(m -> text.append("\n").append(m.getKey()).append(": ").append(m.getValue()[1]).append(" estimated, ")
                        .append(m.getValue()[0]).append(" already set"));
        source.sendSuccess(() -> Component.literal(text.toString()), false);
        return estimates.size();
    }

    /** Writes the estimates as a normal data pack, for people who want to correct them by hand. */
    private static int export(CommandSourceStack source) {
        Path root = FMLPaths.GAMEDIR.get().resolve("ballpark-export");
        try {
            Path data = root.resolve("data/ballpark_weights/physics_block_properties");
            Files.createDirectories(data);
            Files.writeString(root.resolve("pack.mcmeta"), "{\"pack\":{\"pack_format\":48,\"description\":\"Weights estimated by Ballpark Weights\"}}\n");
            var gson = new GsonBuilder().setPrettyPrinting().create();
            for (Map.Entry<Block, Estimate> entry : estimates.entrySet()) {
                ResourceLocation id = BuiltInRegistries.BLOCK.getKey(entry.getKey());
                JsonObject o = new JsonObject();
                o.addProperty("selector", id.toString());
                JsonObject props = new JsonObject();
                props.addProperty("sable:mass", entry.getValue().weight);
                o.add("properties", props);
                if (entry.getValue().doubled != 0) {
                    JsonObject twice = new JsonObject();
                    twice.addProperty("sable:mass", entry.getValue().doubled);
                    JsonObject overrides = new JsonObject();
                    overrides.add("type=double", twice);
                    o.add("overrides", overrides);
                }
                Path file = data.resolve(id.getNamespace()).resolve(id.getPath() + ".json");
                Files.createDirectories(file.getParent());
                Files.writeString(file, gson.toJson(o));
            }
        } catch (IOException e) {
            LOG.warn("Could not write {}", root, e);
            source.sendFailure(Component.literal("Could not write the data pack, see the log."));
            return 0;
        }
        source.sendSuccess(() -> Component.literal("Wrote " + estimates.size() + " weights to the folder ballpark-export."), true);
        return estimates.size();
    }
}
