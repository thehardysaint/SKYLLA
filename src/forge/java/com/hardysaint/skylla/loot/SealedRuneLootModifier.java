package com.hardysaint.skylla.loot;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraftforge.common.loot.IGlobalLootModifier;
import net.minecraftforge.common.loot.LootModifier;
import net.minecraftforge.common.loot.LootTableIdCondition;
import org.jetbrains.annotations.NotNull;

/**
 * Global loot modifier appending at most one datapack-rolled Sealed Rune to matching loot tables.
 * Conditions in {@code data/skylla/loot_modifiers/sealed_rune.json} can further restrict injection
 * (for example to dungeon chests only); table matching and odds live in {@code skylla/loot/*.json}.
 */
public final class SealedRuneLootModifier extends LootModifier {
    public static final Codec<SealedRuneLootModifier> CODEC = RecordCodecBuilder.create(
            inst -> codecStart(inst).apply(inst, SealedRuneLootModifier::new));

    public SealedRuneLootModifier(final LootItemCondition[] conditionsIn) {
        super(conditionsIn);
    }

    @Override
    protected @NotNull ObjectArrayList<ItemStack> doApply(
            final ObjectArrayList<ItemStack> generatedLoot,
            final LootContext context) {
        ResourceLocation tableId = context.getQueriedLootTableId();
        if (tableId == null || LootTableIdCondition.UNKNOWN_LOOT_TABLE.equals(tableId)) {
            return generatedLoot;
        }
        ItemStack tome = RuneLootService.rollTomeForTable(tableId, context.getRandom());
        if (!tome.isEmpty()) {
            generatedLoot.add(tome);
        }
        return generatedLoot;
    }

    @Override
    public Codec<? extends IGlobalLootModifier> codec() {
        return SkyllaLootModifiers.SEALED_RUNE_LOOT.get();
    }
}
