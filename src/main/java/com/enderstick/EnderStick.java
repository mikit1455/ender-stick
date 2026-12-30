package com.enderstick;

import java.util.List;
import java.util.Set;

import com.enderstick.mixin.LivingEntityAccessor;
import net.minecraft.component.ComponentMap;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnGroup;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.component.ComponentType;
import net.minecraft.component.type.PotionContentsComponent;
import net.minecraft.component.type.ItemEnchantmentsComponent;
import net.minecraft.item.ToolMaterial;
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
    public static Item PICKAXE;
    public static Item AXE;
    /** Зелья, наложенные на палку: первые 5 это режим Potion, следующие 5 режим Potion II. */
    public static ComponentType<List<PotionContentsComponent>> POTIONS;
    /** Размер бура: 0 = 1x1, 1 = 2x2, 2 = 3x3. */
    public static ComponentType<Integer> DRILL;

    public static Item SWORD;
    public static Item SPEAR;
    public static Item SHOVEL;
    public static Item HOE;
    public static Item BOW;
    public static Item CROSSBOW;
    public static Item TRIDENT;
    public static EntityType<ThrownTridentEntity> THROWN;

    /** Всё эндер оружие, кроме палки. */
    public static boolean isTool(ItemStack stack) {
        return stack.getItem() instanceof Ability;
    }

    public static boolean isEnder(ItemStack stack) {
        return stack.isOf(ITEM) || isTool(stack);
    }

    private static Item tool(String name, java.util.function.Function<Item.Settings, Item.Settings> type,
                             java.util.function.Function<Item.Settings, Item> factory) {
        RegistryKey<Item> key = RegistryKey.of(RegistryKeys.ITEM, Identifier.of(ID, name));
        Item.Settings settings = type.apply(new Item.Settings().registryKey(key)).maxDamage(2000).enchantable(22);
        return Registry.register(Registries.ITEM, key, factory.apply(settings));
    }

    /** Копьё берёт свойства удара у алмазного копья. */
    private static Item.Settings spear(Item.Settings settings) {
        ComponentMap vanilla = Items.DIAMOND_SPEAR.getComponents();
        Set<String> wanted = Set.of("piercing_weapon", "swing_animation", "attack_range",
                "minimum_attack_charge", "attribute_modifiers", "use_effects");
        for (ComponentType<?> type : vanilla.getTypes()) {
            Identifier id = Registries.DATA_COMPONENT_TYPE.getId(type);
            if (id != null && wanted.contains(id.getPath())) copy(settings, type, vanilla);
        }
        return settings;
    }

    private static <T> void copy(Item.Settings settings, ComponentType<T> type, ComponentMap from) {
        settings.component(type, from.get(type));
    }

    @Override
    public void onInitialize() {
        MODES = Registry.register(Registries.DATA_COMPONENT_TYPE, Identifier.of(ID, "modes"),
                ComponentType.<Integer>builder().codec(Codec.INT).packetCodec(PacketCodecs.VAR_INT).build());
        SELECTED = Registry.register(Registries.DATA_COMPONENT_TYPE, Identifier.of(ID, "selected"),
                ComponentType.<Integer>builder().codec(Codec.INT).packetCodec(PacketCodecs.VAR_INT).build());

        POTIONS = Registry.register(Registries.DATA_COMPONENT_TYPE, Identifier.of(ID, "potions"),
                ComponentType.<List<PotionContentsComponent>>builder()
                        .codec(PotionContentsComponent.CODEC.listOf())
                        .packetCodec(PotionContentsComponent.PACKET_CODEC.collect(PacketCodecs.toList()))
                        .build());
        DRILL = Registry.register(Registries.DATA_COMPONENT_TYPE, Identifier.of(ID, "drill"),
                ComponentType.<Integer>builder().codec(Codec.INT).packetCodec(PacketCodecs.VAR_INT).build());

        PICKAXE = tool("ender_pickaxe", t -> t.pickaxe(ToolMaterial.DIAMOND, 1.0f, -2.8f),
                t -> new EnderToolItem(t, "ORE"));
        AXE = tool("ender_axe", t -> t.axe(ToolMaterial.DIAMOND, 5.0f, -3.0f), t -> new EnderToolItem(t, "TREE"));
        SHOVEL = tool("ender_shovel", t -> t.shovel(ToolMaterial.DIAMOND, 1.5f, -3.0f),
                t -> new EnderToolItem(t, "TREASURE"));
        HOE = tool("ender_hoe", t -> t.hoe(ToolMaterial.DIAMOND, -3.0f, 0.0f), EnderHoeItem::new);
        SWORD = tool("ender_sword", t -> t.sword(ToolMaterial.DIAMOND, 3.0f, -2.4f)
                .attributeModifiers(EnderSwordItem.stats(6.0)), EnderSwordItem::new);
        SPEAR = tool("ender_spear", EnderStick::spear, EnderSpearItem::new);
        BOW = tool("ender_bow", t -> t, EnderBowItem::new);
        CROSSBOW = tool("ender_crossbow", t -> t, EnderCrossbowItem::new);
        TRIDENT = tool("ender_trident", t -> t.attributeModifiers(EnderSwordItem.stats(8.0)), EnderTridentItem::new);

        RegistryKey<EntityType<?>> thrownKey =
                RegistryKey.of(RegistryKeys.ENTITY_TYPE, Identifier.of(ID, "thrown_trident"));
        THROWN = Registry.register(Registries.ENTITY_TYPE, thrownKey, EntityType.Builder
                .<ThrownTridentEntity>create(ThrownTridentEntity::new, SpawnGroup.MISC)
                .dimensions(0.5f, 0.5f)
                .maxTrackingRange(8)
                .trackingTickInterval(2)
                .build(thrownKey));

        ItemGroupEvents.modifyEntriesEvent(ItemGroups.TOOLS).register(entries -> {
            entries.add(PICKAXE);
            entries.add(AXE);
            entries.add(SHOVEL);
            entries.add(HOE);
        });
        ItemGroupEvents.modifyEntriesEvent(ItemGroups.COMBAT).register(entries -> {
            entries.add(SWORD);
            entries.add(SPEAR);
            entries.add(BOW);
            entries.add(CROSSBOW);
            entries.add(TRIDENT);
        });
        OreMarkers.register();
        Highlights.register();
        Arrows.register();

        // меч в режиме Loot: с шансом 50% добыча выпадает ещё раз
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (entity instanceof PlayerEntity || !(source.getAttacker() instanceof PlayerEntity player)) return;
            ItemStack weapon = player.getMainHandStack();
            if (weapon.isOf(SWORD) && Ability.selected(weapon, EnderSwordItem.MODES.length) == 0
                    && entity.getEntityWorld() instanceof ServerWorld world && world.getRandom().nextBoolean()) {
                ((LivingEntityAccessor) entity).enderstick$dropLoot(world, source, true);
            }
        });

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

    /** Уровни складываются. */
    public static ItemEnchantmentsComponent sum(ItemEnchantmentsComponent base, ItemEnchantmentsComponent added) {
        ItemEnchantmentsComponent.Builder builder = new ItemEnchantmentsComponent.Builder(base);
        for (var entry : added.getEnchantmentEntries()) {
            var enchantment = entry.getKey();
            if (banned(enchantment)) continue;
            boolean single = enchantment.value().getMaxLevel() == 1 && !enchantment.matchesKey(Enchantments.MULTISHOT);
            int total = builder.getLevel(enchantment) + entry.getIntValue();
            builder.set(enchantment, Math.min(single ? 1 : MAX_LEVEL, total));
        }
        return builder.build();
    }

    /** Дополнительные уровни опыта на столе зачарований. */
    public static final int TABLE_XP = 10;

    /** Сколько всего лазурита берёт стол: 6, 12 или 18. */
    public static int lapis(int slot) {
        return (slot + 1) * 6;
    }

    /** Доплата опыта: чем выше уровни и чем их больше, тем дороже. */
    public static int surcharge(ItemStack stack) {
        int squares = 0;
        int count = 0;
        for (var entry : stack.getEnchantments().getEnchantmentEntries()) {
            squares += entry.getIntValue() * entry.getIntValue();
            count++;
        }
        int cost = squares / 30 + count;
        return isTool(stack) ? cost / 2 : cost; // инструментам дешевле
    }
}
