package minefantasy.mf2.balance;

import static minefantasy.mf2.gametest.Assert.assertEquals;
import static minefantasy.mf2.gametest.Assert.assertTrue;
import static minefantasy.mf2.item.list.CustomArmourListMF.*;
import static minefantasy.mf2.item.list.CustomToolListMF.*;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Collection;

import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.attributes.AttributeModifier;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.DamageSource;
import net.minecraft.world.EnumDifficulty;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.oredict.OreDictionary;

import minefantasy.mf2.api.crafting.GridRecipe;
import minefantasy.mf2.api.crafting.MFRecipes;
import minefantasy.mf2.api.crafting.Requirements;
import minefantasy.mf2.api.heating.Heatable;
import minefantasy.mf2.api.helpers.ArmourCalculator;
import minefantasy.mf2.api.helpers.TacticalManager;
import minefantasy.mf2.api.knowledge.ResearchLogic;
import minefantasy.mf2.api.material.CustomMaterial;
import minefantasy.mf2.api.stamina.StaminaBar;
import minefantasy.mf2.config.ConfigStamina;
import minefantasy.mf2.gametest.Overrides;
import minefantasy.mf2.gametest.TestItems;
import minefantasy.mf2.item.armour.ArmourSet;
import minefantasy.mf2.item.armour.ItemArmourMF;
import minefantasy.mf2.item.heatable.ItemHeated;
import minefantasy.mf2.item.list.ComponentListMF;
import minefantasy.mf2.item.weapon.ItemWeaponMF;
import minefantasy.mf2.knowledge.KnowledgeListMF;
import minefantasy.mf2.mechanics.StaminaMechanics;

final class BalanceExport {

    private static double absorption(FakePlayer player, DamageSource source) {
        double sum = 0;
        for (int i = 0; i < 4; i++) {
            ItemStack piece = player.getEquipmentInSlot(4 - i);
            ItemArmourMF item = (ItemArmourMF) piece.getItem();
            sum += item.getProperties(player, piece, source, 20, i).AbsorbRatio;
        }
        return sum;
    }

    static double attack(ItemStack stack) {
        String key = SharedMonsterAttributes.attackDamage.getAttributeUnlocalizedName();
        Collection<?> mods = stack.getAttributeModifiers().get(key);
        if (mods.size() != 1) throw new AssertionError("Unexpected attack modifiers: " + mods);
        return ((AttributeModifier) mods.iterator().next()).getAmount();
    }

    private static void row(BufferedWriter out, Object... fields) throws IOException {
        for (int i = 0; i < fields.length; i++) {
            if (i > 0) out.write(';');
            Object field = fields[i];
            if (field instanceof Number) {
                if (!Double.isFinite(((Number) field).doubleValue())) throw new AssertionError(field);
                out.write(field.toString().replace('.', ','));
            } else {
                out.write("\"" + field.toString().replace("\"", "\"\"") + "\"");
            }
        }
        out.newLine();
    }

    static void write(FakePlayer user, FakePlayer scholar, String path) throws IOException {
        ItemWeaponMF[] weapons = { standard_sword, standard_dagger, standard_waraxe, standard_mace, standard_spear,
                standard_katana, standard_greatsword, standard_battleaxe, standard_warhammer, standard_halbeard,
                standard_lance };
        ArmourSet[] suits = { scale, chain, splint, plate };
        StaminaBar.setIdleTime(user, 0);
        DamageSource melee = DamageSource.causePlayerDamage(user);
        int count = 0;
        try (BufferedWriter out = Files
                .newBufferedWriter(Paths.get(path, "standard.csv.tmp"), StandardCharsets.UTF_8)) {
            out.write('\ufeff');
            out.write(
                    "metal;wood;weapon;armour;tier;sharpness;hardness;flexibility;durability;density;resistance;"
                            + "craft_time_mod;attack_bonus;weapon_max_damage;armour_piece_max_damage;mass_kg;bulk;"
                            + "absorb_sword;absorb_anvil;absorb_cactus;absorb_own_weapon;magic_multiplier;"
                            + "stamina_hit;stamina_jump;stamina_sprint_tick;stamina_regen_tick");
            out.newLine();
            for (CustomMaterial metal : CustomMaterial.getList("metal")) {
                if (metal == TestItems.steel || metal == TestItems.bronze) continue;
                for (ArmourSet suit : suits) {
                    suit.equip(user, metal.name);
                    float mass = ArmourCalculator.setTotalWeightOfWorn(user, false);
                    float bulk = ArmourCalculator.getEquipmentBulk(user);
                    float magic = TacticalManager.resistMagic(user, DamageSource.magic);
                    user.setCurrentItemOrArmor(0, standard_sword.construct(metal.name, "OakWood"));
                    double sword = absorption(user, melee);
                    double blunt = absorption(user, DamageSource.anvil);
                    double pierce = absorption(user, DamageSource.cactus);
                    for (CustomMaterial wood : CustomMaterial.getList("wood")) {
                        if (wood == TestItems.oak) continue;
                        for (ItemWeaponMF weapon : weapons) {
                            ItemStack held = weapon.construct(metal.name, wood.name);
                            user.setCurrentItemOrArmor(0, held);
                            float sprint = StaminaMechanics.getActionDecay(user, true, null);
                            row(
                                    out,
                                    metal.name,
                                    wood.name,
                                    Item.itemRegistry.getNameForObject(weapon),
                                    suit.helmet.design.getName(),
                                    metal.tier,
                                    metal.sharpness,
                                    metal.hardness,
                                    metal.flexibility,
                                    metal.durability,
                                    metal.density,
                                    metal.resistance,
                                    metal.craftTimeModifier,
                                    attack(held),
                                    held.getMaxDamage(),
                                    user.getEquipmentInSlot(4).getMaxDamage(),
                                    mass,
                                    bulk,
                                    sword,
                                    blunt,
                                    pierce,
                                    absorption(user, melee),
                                    magic,
                                    StaminaMechanics.getHitCost(user, user),
                                    StaminaMechanics.getJumpDecay(user),
                                    sprint,
                                    StaminaMechanics.getRegenRate(user));
                            count++;
                        }
                    }
                }
            }
        }
        if (count == 0) throw new AssertionError("Empty equipment catalogue");
        try (BufferedWriter out = Files.newBufferedWriter(Paths.get(path, "stamina.csv.tmp"), StandardCharsets.UTF_8);
                BufferedWriter modes = Files
                        .newBufferedWriter(Paths.get(path, "modes.csv.tmp"), StandardCharsets.UTF_8)) {
            modes.write(
                    "\ufeffscenario;metal;wood;weapon;armour_metal;armour;mode;fitness;armour_pro;decay_cfg;c;"
                            + "weight_cfg;bulk_cfg;max_stamina;hit;jump;sprint_tick;regen_tick;climb_mod;full_hits;"
                            + "full_jumps;sprint_seconds;idle_ticks;refill_ticks");
            modes.newLine();
            out.write(
                    "\ufeffscenario;metal;wood;weapon;armour_metal;armour;mass_kg;weight_ratio;hit_current;hit_linear;"
                            + "jump;sprint_tick;regen_tick");
            out.newLine();
            for (CustomMaterial metal : CustomMaterial.getList("metal")) {
                if (metal == TestItems.steel || metal == TestItems.bronze) continue;
                scenarios(out, modes, user, metal, weapons, suits);
            }
            controls(modes, scholar);
        }
        try (BufferedWriter out = Files
                .newBufferedWriter(Paths.get(path, "difficulty.csv.tmp"), StandardCharsets.UTF_8)) {
            difficulty(out, user);
        }
        try (BufferedWriter out = Files
                .newBufferedWriter(Paths.get(path, "materials.csv.tmp"), StandardCharsets.UTF_8)) {
            materials(out, user);
        }
        try (BufferedWriter out = Files.newBufferedWriter(Paths.get(path, "density.csv.tmp"), StandardCharsets.UTF_8)) {
            out.write(
                    "\ufeffscenario;metal;wood;weapon;armour_metal;armour;density;mass_kg;bulk;speed_delta;hit;jump;sprint_tick;regen_tick;climb_mod;full_hits;refill_ticks;attack_bonus;bonus_per_stamina");
            out.newLine();
            for (String name : new String[] { "Void", "Titanium", "Mithril", "Mithium", "Ender" }) {
                CustomMaterial m = CustomMaterial.getMaterial(name);
                try (Overrides ignored = new Overrides().keep(() -> m.density, v -> m.density = v)) {
                    for (float d : new float[] { 1, 1.125F, 1.25F, 1.375F, 1.5F, 1.625F, 1.75F, 1.875F, 2, 2.25F, 2.5F,
                            2.75F, 3, 3.5F, 4 }) {
                        m.density = d;
                        scenarios(out, null, user, m, weapons, suits);
                    }
                }
            }
        } finally {
            ArmourCalculator.updateWeights(user);
        }
    }

    private static void scenarios(BufferedWriter out, BufferedWriter modes, FakePlayer user, CustomMaterial metal,
            ItemWeaponMF[] weapons, ArmourSet[] suits) throws IOException {
        stamina(out, modes, user, "bare", metal.name, "", null, weapons);
        stamina(out, modes, user, "fixed_armour", metal.name, "Steel", plate, weapons);
        for (ArmourSet suit : suits) {
            stamina(out, modes, user, "fixed_weapon", "Steel", metal.name, suit, standard_sword);
            stamina(out, modes, user, "matched", metal.name, metal.name, suit, weapons);
        }
    }

    private static GridRecipe.Match match(FakePlayer user, ItemStack part, String... pattern) {
        GridRecipe.Grid size = GridRecipe.Grid.ANVIL;
        InventoryCrafting grid = new InventoryCrafting(user.inventoryContainer, size.width, size.height);
        Heatable heat = Heatable.loadStats(part);
        if (heat != null) part = ItemHeated.createHotItem(part, heat.getWorkableStat(part) + 1);
        for (int y = 0; y < pattern.length; y++) for (int x = 0; x < pattern[y].length(); x++) {
            char c = pattern[y].charAt(x);
            if (c != ' ') grid.setInventorySlotContents(
                    y * size.width + x,
                    c == 'I' ? part.copy()
                            : c == 'P' ? ComponentListMF.plank.construct("OakWood")
                                    : new ItemStack(ComponentListMF.leather_strip));
        }
        GridRecipe.Found found = GridRecipe.find(MFRecipes.ANVIL, grid);
        return found == null ? null : found.getMatch();
    }

    private static void materials(BufferedWriter out, FakePlayer user) throws IOException {
        out.write(
                "\ufeffmaterial;type;tier;crafter_tier;anvil_tier;melting_point;density;hardness;durability;flexibility;sharpness;resistance;unbreakable;ingots;heatable;bar_sources;hammer_tier;harvest_level;sword_tool;sword_anvil;research;registered;novice_steel;weak_tool;weak_anvil");
        out.newLine();
        for (String type : new String[] { "metal", "wood", "leather" })
            for (CustomMaterial m : CustomMaterial.getList(type)) {
                if (m == TestItems.steel || m == TestItems.bronze || m == TestItems.oak) continue;
                boolean metal = type.equals("metal");
                int count = 0, hot = 0, bars = 0;
                GridRecipe.Match hammer = null, pick = null, sword = null;
                Requirements.Verdict verdict = null;
                if (metal) {
                    ItemStack bar = ComponentListMF.bar.createComm(m.name);
                    for (ItemStack ingot : OreDictionary.getOres("ingot" + m.name)) {
                        count++;
                        if (Heatable.canHeatItem(ingot)) hot++;
                        GridRecipe.Match result = match(user, ingot, "I");
                        if (result != null && result.getResult().getItem() == ComponentListMF.bar
                                && minefantasy.mf2.api.helpers.CustomToolHelper
                                        .getCustomPrimaryMaterial(result.getResult()) == m)
                            bars++;
                    }
                    hammer = match(user, bar, "I", "L", "P");
                    pick = match(user, bar, "L I", "PPI", "L I");
                    sword = match(user, bar, "LI  ", "PIII", "LI  ");
                    if (sword != null) {
                        assertTrue(sword.getResult().getItem() == standard_sword);
                        int steel = CustomMaterial.getMaterial("Steel").crafterTier;
                        verdict = new Requirements(
                                sword.getRecipe().getToolType(),
                                sword.getToolTier(),
                                sword.getStationTier(),
                                sword.getResearch()).check(Requirements.ANVIL, "hammer", steel, steel, user);
                    }
                }
                row(
                        out,
                        m.name,
                        type,
                        m.tier,
                        m.crafterTier,
                        m.crafterAnvilTier,
                        m.meltingPoint,
                        m.density,
                        m.hardness,
                        m.durability,
                        m.flexibility,
                        m.sharpness,
                        m.resistance,
                        m.isUnbrekable(),
                        metal ? count : "",
                        metal ? hot : "",
                        metal ? bars : "",
                        hammer == null ? "" : standard_hammer.getTier(hammer.getResult()),
                        pick == null ? "" : standard_pick.getHarvestLevel(pick.getResult(), "pickaxe"),
                        sword == null ? "" : sword.getToolTier(),
                        sword == null ? "" : sword.getStationTier(),
                        sword == null ? "" : sword.getResearch(),
                        sword == null ? "" : ResearchLogic.getResearch(sword.getResearch()) != null,
                        verdict == null ? "" : verdict.allows(),
                        verdict == null ? "" : verdict.isToolWeak(),
                        verdict == null ? "" : verdict.isStationWeak());
            }
    }

    static void difficulty(BufferedWriter out, FakePlayer user) throws IOException {
        plate.equip(user, "Steel");
        ArmourCalculator.updateWeights(user);
        user.setCurrentItemOrArmor(0, standard_sword.construct("Steel", "OakWood"));
        if (out != null) {
            out.write("\ufeffdifficulty;decay_cfg;c;player_decay;hit;jump;sprint_tick;climb_mod;half_c;scaled_linear");
            out.newLine();
        }
        try (Overrides ignored = new Overrides()
                .keep(() -> user.worldObj.difficultySetting, v -> user.worldObj.difficultySetting = v)
                .keep(() -> StaminaBar.decayModifierCfg, v -> StaminaBar.decayModifierCfg = v)
                .set(() -> StaminaBar.scaleDifficulty, v -> StaminaBar.scaleDifficulty = v, true)
                .set(() -> StaminaBar.configArmourWeightModifier, v -> StaminaBar.configArmourWeightModifier = v, 1F)
                .set(() -> ConfigStamina.weaponModifier, v -> ConfigStamina.weaponModifier = v, 1F)
                .set(() -> ConfigStamina.sprintModifier, v -> ConfigStamina.sprintModifier = v, 1F)) {
            for (EnumDifficulty difficulty : EnumDifficulty.values()) {
                user.worldObj.difficultySetting = difficulty;
                for (float cfg : new float[] { 0, .5F, 1, 2 }) {
                    StaminaBar.decayModifierCfg = cfg;
                    float c = StaminaBar.getDecayModifier(user.worldObj);
                    float decay = StaminaBar.getBaseDecayModifier(user, false, false);
                    double scaled = cfg * new double[] { .125, .1875, .25, .3125 }[difficulty.getDifficultyId()];
                    assertEquals(scaled, decay, 1e-6);
                    assertEquals(2 * scaled, c, 1e-6);
                    assertEquals(10 * scaled, StaminaBar.getClimbinbDecayModifier(user, true), 1e-6);
                    assertEquals(4 * decay, StaminaMechanics.getJumpDecay(user), 1e-6);
                    assertEquals(6.9696 * decay, StaminaMechanics.getHitCost(user, user), 2e-6);
                    assertEquals(.22 * decay, StaminaMechanics.getActionDecay(user, true, null), 1e-6);
                    if (out != null) row(
                            out,
                            difficulty.name(),
                            cfg,
                            c,
                            decay,
                            StaminaMechanics.getHitCost(user, user),
                            StaminaMechanics.getJumpDecay(user),
                            StaminaMechanics.getActionDecay(user, true, null),
                            StaminaBar.getClimbinbDecayModifier(user, true),
                            .5 * Math.max(c, 0),
                            scaled);
                }
                StaminaBar.scaleDifficulty = false;
                StaminaBar.decayModifierCfg = 1F;
                assertEquals(.25, StaminaBar.getBaseDecayModifier(user, false, false), 1e-6);
                StaminaBar.scaleDifficulty = true;
            }
        }
    }

    // The held-item multiplier includes the haft. The class coefficient cancels within a weapon type.
    static double weightRatio(FakePlayer user, ItemWeaponMF weapon, ItemStack held, ItemStack reference) {
        return (double) weapon.getDecayMod(user, held) / weapon.getDecayMod(user, reference);
    }

    private static void stamina(BufferedWriter out, BufferedWriter modes, FakePlayer user, String scenario,
            String metal, String armourMetal, ArmourSet suit, ItemWeaponMF... weapons) throws IOException {
        if (suit == null) {
            for (int slot = 1; slot <= 4; slot++) user.setCurrentItemOrArmor(slot, null);
        } else {
            suit.equip(user, armourMetal);
        }
        ArmourCalculator.updateWeights(user);
        for (ItemWeaponMF weapon : weapons) {
            ItemStack reference = weapon.construct("Steel", "OakWood");
            user.setCurrentItemOrArmor(0, reference);
            float base = StaminaMechanics.getHitCost(user, user);
            for (CustomMaterial wood : CustomMaterial.getList("wood")) {
                if (wood == TestItems.oak || ("fixed_weapon".equals(scenario) && !"OakWood".equals(wood.name)))
                    continue;
                ItemStack held = weapon.construct(metal, wood.name);
                user.setCurrentItemOrArmor(0, held);
                double ratio = weightRatio(user, weapon, held, reference);
                sample(out, modes, user, scenario, metal, wood.name, armourMetal, suit, ratio, base);
            }
        }
    }

    private static void sample(BufferedWriter out, BufferedWriter modes, FakePlayer user, String scenario, String metal,
            String wood, String armourMetal, ArmourSet suit, double ratio, float base) throws IOException {
        String id = Item.itemRegistry.getNameForObject(user.getHeldItem().getItem());
        String design = suit == null ? "" : suit.helmet.design.getName();
        float current = StaminaMechanics.getHitCost(user, user);
        double linear = base * ratio;
        assertEquals(linear, current, 1e-6 * Math.max(1, linear));
        float regen = StaminaMechanics.getRegenRate(user);
        float jump = StaminaMechanics.getJumpDecay(user);
        float sprint = StaminaMechanics.getActionDecay(user, true, null);
        if (out != null && modes != null) row(
                out,
                scenario,
                metal,
                wood,
                id,
                armourMetal,
                design,
                ArmourCalculator.getTotalWeightOfWorn(user, false),
                ratio,
                current,
                linear,
                jump,
                sprint,
                regen);

        double c = StaminaBar.getDecayModifier(user.worldObj);
        double max = StaminaBar.getTotalMaxStamina(user);
        double climb = StaminaBar.getClimbinbDecayModifier(user, true);
        boolean fitness = ResearchLogic.hasInfoUnlocked(user, "fitness");
        boolean pro = ResearchLogic.hasInfoUnlocked(user, "armourpro");
        StaminaMechanics.onAttack(user, user);
        double idle = Math.ceil(StaminaBar.getIdleTime(user));
        StaminaBar.setIdleTime(user, 0);
        StaminaBar.setStaminaValue(user, (float) max);
        if (modes == null) {
            double bonus = attack(user.getHeldItem());
            row(
                    out,
                    scenario,
                    metal,
                    wood,
                    id,
                    armourMetal,
                    design,
                    CustomMaterial.getMaterial(scenario.equals("fixed_weapon") ? armourMetal : metal).density,
                    ArmourCalculator.getTotalWeightOfWorn(user, false),
                    ArmourCalculator.getEquipmentBulk(user),
                    ArmourCalculator.getSpeedModForWeight(user),
                    current,
                    jump,
                    sprint,
                    regen,
                    climb,
                    current > 0 ? Math.floor(max / current) : "",
                    current == 0 ? 0 : regen > 0 ? idle + Math.ceil(Math.min(current, max) / regen) : "",
                    bonus,
                    current > 0 ? bonus / current : "");
            return;
        }
        for (String mode : MODES) {
            // Keep the original unnormalized C projection alongside the live player cost (0.5 * C).
            double factor = mode.equals("decay") || mode.equals("both") ? 2 : 1;
            double hit = (mode.equals("weight") || mode.equals("both") ? linear : current) * factor;
            row(
                    modes,
                    scenario,
                    metal,
                    wood,
                    id,
                    armourMetal,
                    design,
                    mode,
                    fitness,
                    pro,
                    StaminaBar.decayModifierCfg,
                    c,
                    StaminaBar.configArmourWeightModifier,
                    StaminaBar.configBulk,
                    max,
                    hit,
                    jump * factor,
                    sprint * factor,
                    regen,
                    climb,
                    hit > 0 ? Math.floor(max / hit) : "",
                    jump * factor > 0 ? Math.floor(max / (jump * factor)) : "",
                    sprint * factor > 0 ? max / (20 * sprint * factor) : "",
                    idle,
                    hit == 0 ? 0 : regen > 0 ? idle + Math.ceil(Math.min(hit, max) / regen) : "");
        }
    }

    private static final String[] MODES = { "current", "weight", "decay", "both" };

    static void controls(BufferedWriter out, FakePlayer user) throws IOException {
        plate.equip(user, "Steel");
        ArmourCalculator.updateWeights(user);
        ItemStack steel = standard_sword.construct("Steel", "OakWood");
        ItemStack light = standard_sword.construct("Void", "OakWood");
        try (Overrides ignored = new Overrides()
                .set(() -> StaminaBar.scaleDifficulty, v -> StaminaBar.scaleDifficulty = v, false)
                .set(() -> ConfigStamina.weaponModifier, v -> ConfigStamina.weaponModifier = v, 1F)
                .set(() -> ConfigStamina.sprintModifier, v -> ConfigStamina.sprintModifier = v, 1F)
                .set(() -> StaminaBar.configRegenModifier, v -> StaminaBar.configRegenModifier = v, 1F)
                .keep(() -> StaminaBar.decayModifierCfg, v -> StaminaBar.decayModifierCfg = v)
                .keep(() -> StaminaBar.configArmourWeightModifier, v -> StaminaBar.configArmourWeightModifier = v)
                .keep(() -> StaminaBar.configBulk, v -> StaminaBar.configBulk = v)) {
            double noviceRegen = 0;
            for (int level = 0; level <= 2; level++) {
                ResearchLogic.setUnlocked(user, KnowledgeListMF.fitness, level >= 1);
                ResearchLogic.setUnlocked(user, KnowledgeListMF.armourpro, level == 2);
                for (float[] cfg : new float[][] { { 1, 1, 1 }, { .5F, 1, 1 }, { 2, 1, 1 }, { 1, 0, 1 }, { 1, 2, 1 },
                        { 1, 1, 0 }, { 1, 1, 2 } }) {
                    StaminaBar.decayModifierCfg = cfg[0];
                    StaminaBar.configArmourWeightModifier = cfg[1];
                    StaminaBar.configBulk = cfg[2];
                    user.setCurrentItemOrArmor(0, steel);
                    float base = StaminaMechanics.getHitCost(user, user);
                    user.setCurrentItemOrArmor(0, light);
                    double c = .5 * cfg[0];
                    double decay = .5 * c * (level == 0 ? 1 : .75);
                    double penalty = cfg[1] * (level == 2 ? .5 : 1);
                    double worn = decay * (1 + penalty);
                    assertEquals(decay, StaminaBar.getBaseDecayModifier(user, false, false), 1e-6);
                    assertEquals(2 * worn, StaminaMechanics.getJumpDecay(user), 1e-6);
                    assertEquals(c * (1 + 4 * penalty), StaminaBar.getClimbinbDecayModifier(user, true), 1e-6);
                    assertEquals(1.9008 * worn, StaminaMechanics.getHitCost(user, user), 1e-6);
                    assertEquals(.06 * worn, StaminaMechanics.getActionDecay(user, true, null), 1e-6);
                    double regen = StaminaMechanics.getRegenRate(user);
                    if (level == 0 && cfg[2] == 1) noviceRegen = regen;
                    if (cfg[2] == 0 || (cfg[2] == 1 && level == 2)) {
                        assertTrue(regen > noviceRegen);
                    } else if (cfg[2] == 2 && level == 0) {
                        assertTrue(regen < noviceRegen);
                    }
                    double ratio = weightRatio(user, standard_sword, light, steel);
                    if (out != null) sample(null, out, user, "control", "Void", "OakWood", "Steel", plate, ratio, base);
                }
            }
        }
    }
}
