package com.enderstick;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.component.ComponentType;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.AttackRangeComponent;
import net.minecraft.component.type.AttributeModifierSlot;
import net.minecraft.component.type.AttributeModifiersComponent;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageTypes;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemGroups;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.registry.tag.DamageTypeTags;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Identifier;

import com.mojang.serialization.Codec;

public class EnderStick implements ModInitializer {
    public static final String ID = "enderstick";
    public static final int MAX_LEVEL = 30;

    public static final RegistryKey<Item> ITEM_KEY =
            RegistryKey.of(RegistryKeys.ITEM, Identifier.of(ID, "ender_stick"));

    /** Какие режимы открыты (битовая маска). */
    public static ComponentType<Integer> MODES;
    /** Какой режим выбран. */
    public static ComponentType<Integer> SELECTED;
    public static Item ITEM;

    @Override
    public void onInitialize() {
        MODES = Registry.register(Registries.DATA_COMPONENT_TYPE, Identifier.of(ID, "modes"),
                ComponentType.<Integer>builder().codec(Codec.INT).packetCodec(PacketCodecs.VAR_INT).build());
        SELECTED = Registry.register(Registries.DATA_COMPONENT_TYPE, Identifier.of(ID, "selected"),
                ComponentType.<Integer>builder().codec(Codec.INT).packetCodec(PacketCodecs.VAR_INT).build());

        AttributeModifiersComponent stats = AttributeModifiersComponent.builder()
                .add(EntityAttributes.ATTACK_DAMAGE, new EntityAttributeModifier(Item.BASE_ATTACK_DAMAGE_MODIFIER_ID,
                        4.0, EntityAttributeModifier.Operation.ADD_VALUE), AttributeModifierSlot.MAINHAND)
                .add(EntityAttributes.ATTACK_SPEED, new EntityAttributeModifier(Item.BASE_ATTACK_SPEED_MODIFIER_ID,
                        -2.8, EntityAttributeModifier.Operation.ADD_VALUE), AttributeModifierSlot.MAINHAND)
                .build();

        ITEM = Registry.register(Registries.ITEM, ITEM_KEY, new EnderStickItem(new Item.Settings()
                .registryKey(ITEM_KEY)
                .maxDamage(1000)
                .repairable(Items.END_ROD)
                .enchantable(22)
                .attributeModifiers(stats)
                .component(DataComponentTypes.ATTACK_RANGE,
                        new AttackRangeComponent(0.0f, 4.5f, 0.0f, 6.5f, 0.125f, 0.5f))));

        ItemGroupEvents.modifyEntriesEvent(ItemGroups.COMBAT).register(entries -> entries.add(ITEM));

        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
            if (!(entity instanceof PlayerEntity player)) return true;
            // после прыжка на заряде ветра падение не ранит
            if (source.isIn(DamageTypeTags.IS_FALL) && Cooldowns.isFallProtected(player)) return false;

            // отражение: урон не проходит, атакующий получает вдвое больше
            ItemStack active = player.getActiveItem();
            if (player.isUsingItem() && active.isOf(ITEM) && Mode.selected(active) == Mode.REFLECT
                    && !source.isOf(DamageTypes.THORNS)
                    && source.getAttacker() instanceof LivingEntity attacker && attacker != player
                    && player.getEntityWorld() instanceof ServerWorld world) {
                attacker.damage(world, player.getDamageSources().thorns(player), amount * 2.0f);
                world.playSoundFromEntity(null, player, SoundEvents.ITEM_TRIDENT_THROW.value(),
                        SoundCategory.PLAYERS, 1.0f, 1.6f);
                return false;
            }
            return true;
        });
    }

    /** Эти чары на палку не накладываются. */
    public static boolean banned(RegistryEntry<Enchantment> e) {
        return e.matchesKey(Enchantments.WIND_BURST) || e.matchesKey(Enchantments.SWEEPING_EDGE);
    }

    public static int level(ItemStack stack, RegistryKey<Enchantment> key) {
        for (var entry : stack.getEnchantments().getEnchantmentEntries()) {
            if (entry.getKey().matchesKey(key)) return entry.getIntValue();
        }
        return 0;
    }

    /** Доплата опыта: чем выше уровни и чем их больше, тем дороже. */
    public static int surcharge(ItemStack stack) {
        int squares = 0;
        int count = 0;
        for (var entry : stack.getEnchantments().getEnchantmentEntries()) {
            squares += entry.getIntValue() * entry.getIntValue();
            count++;
        }
        return squares / 30 + count;
    }
}
