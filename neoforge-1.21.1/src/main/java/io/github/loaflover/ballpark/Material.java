package io.github.loaflover.ballpark;

import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;

/** What a block seems to be made of. The numbers are the weight of a full solid block, on Sable's own scale. */
enum Material {
    FLUFF(0.25), WOOD(0.5), GLASS(0.5), EARTH(1), STONE(2), METAL(2);

    final double weight;

    Material(double weight) {
        this.weight = weight;
    }

    static Material of(BlockState state) {
        String sound = state.getSoundType().getStepSound().getLocation().getPath();
        if (state.getBlock() instanceof LeavesBlock || state.is(BlockTags.WOOL) || state.is(BlockTags.LEAVES)) return FLUFF;
        if (has(sound, "wool", "grass", "leaves", "vine", "moss", "snow", "azalea", "roots", "sponge", "crop", "lily", "honey", "slime", "scaffolding")
                && !state.is(BlockTags.MINEABLE_WITH_PICKAXE) && !state.is(BlockTags.MINEABLE_WITH_SHOVEL)) return FLUFF;
        // What a block breaks like says more than its tool: many metal blocks carry the wood tag as well.
        if (has(sound, "metal", "copper", "netherite", "anvil", "chain", "lantern", "iron")) return METAL;
        if (has(sound, "glass", "amethyst")) return GLASS;
        if (has(sound, "wood", "bamboo", "ladder", "stem", "bookshelf", "hanging_sign")) return WOOD;
        if (has(sound, "gravel", "sand", "mud", "soul", "grass", "snow", "dirt", "clay", "nylium", "bone")) return EARTH;
        if (state.is(BlockTags.MINEABLE_WITH_PICKAXE)) return STONE;
        if (state.is(BlockTags.MINEABLE_WITH_AXE)) return WOOD;
        if (state.is(BlockTags.MINEABLE_WITH_SHOVEL)) return EARTH;
        return state.getSoundType() == SoundType.STONE ? EARTH : FLUFF;
    }

    /** Machines, chests and the like are mostly empty inside. */
    static boolean hollow(BlockState state) {
        return state.getBlock() instanceof EntityBlock;
    }

    private static boolean has(String sound, String... words) {
        for (String w : words) if (sound.contains(w)) return true;
        return false;
    }
}
