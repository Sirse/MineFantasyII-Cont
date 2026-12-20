package minefantasy.mf2.network.packet;

import static minefantasy.mf2.gametest.Assert.*;

import java.util.Map;
import java.util.Random;

import net.minecraft.entity.monster.EntityZombie;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraftforge.common.util.FakePlayer;

import com.gtnewhorizons.horizonqa.api.GameTestHelper;
import com.gtnewhorizons.horizonqa.api.TestPos;
import com.gtnewhorizons.horizonqa.api.annotation.GameTest;
import com.gtnewhorizons.horizonqa.api.annotation.GameTestHolder;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import minefantasy.mf2.MineFantasyII;
import minefantasy.mf2.api.knowledge.InformationBase;
import minefantasy.mf2.api.knowledge.InformationList;
import minefantasy.mf2.api.knowledge.ResearchLogic;
import minefantasy.mf2.api.rpg.RPGElements;
import minefantasy.mf2.api.rpg.SkillList;
import minefantasy.mf2.api.stamina.StaminaBar;
import minefantasy.mf2.block.list.BlockListMF;
import minefantasy.mf2.block.tileentity.decor.TileEntityRack;
import minefantasy.mf2.entity.EntityCogwork;
import minefantasy.mf2.gametest.Modders;
import minefantasy.mf2.gametest.Overrides;
import minefantasy.mf2.item.list.ToolListMF;
import minefantasy.mf2.knowledge.KnowledgeListMF;
import minefantasy.mf2.mechanics.Dodging;

/**
 * Packets as a modified client would send them: truncated, garbage, or naming things the player cannot see or reach.
 * Each refusal is paired with the honest packet doing its job, so a handler that does nothing at all would not pass.
 */
@GameTestHolder("minefantasy2")
public class PacketAbuseTest {

    private PacketAbuseTest() {}

    private static FakePlayer player(GameTestHelper helper, int x, int y, int z) {
        FakePlayer player = Modders.fresh(helper, Modders.SMITH);
        later(player);
        player.inventory.clearInventory(null, -1);
        TestPos at = helper.absolute(x, y, z);
        player.setPositionAndRotation(at.x() + 0.5, at.y(), at.z() + 0.5, 0F, 0F);
        return player;
    }

    private static ByteBuf ints(int... values) {
        ByteBuf buf = Unpooled.buffer();
        for (int value : values) buf.writeInt(value);
        return buf;
    }

    /** Rate limit keys of the serverbound handlers. */
    private static final String[] COOLDOWNS = { "MF2_LastRackCmd", "MF2_LastExtReachAtk", "MF2_LastDodgeCmd",
            "MF2_LastResearchReq" };

    /**
     * As if the player's last packets were long ago. Set rather than removed: a test world may not have ticked yet, and
     * a missing key reads as tick 0, which is then still within the cooldown.
     */
    private static void later(FakePlayer player) {
        for (String key : COOLDOWNS) {
            player.getEntityData().setLong(key, player.worldObj.getTotalWorldTime() - 1000);
        }
    }

    // region garbage

    @GameTest
    public static void everyHandlerSurvivesGarbageFromAClient(GameTestHelper helper) {
        FakePlayer player = player(helper, 1, 1, 1);
        Random random = new Random(42);
        for (Map.Entry<String, PacketMF> entry : MineFantasyII.packetHandler.packetList.entrySet()) {
            ByteBuf[] payloads = { Unpooled.buffer(), Unpooled.wrappedBuffer(new byte[] { 1, 2, 3 }),
                    ints(Integer.MIN_VALUE, -1, Integer.MAX_VALUE, 255, 4, 0, 0, 0),
                    ints(-1, -1, -1, -1, -1, -1, -1, -1) };
            byte[] noise = new byte[64];
            for (int round = 0; round < 8; round++) {
                random.nextBytes(noise);
                // Each payload on its own: throttled, it would stop before the checks it is meant to reach
                later(player);
                check(entry.getKey(), entry.getValue(), Unpooled.wrappedBuffer(noise.clone()), player);
            }
            for (ByteBuf payload : payloads) {
                later(player);
                check(entry.getKey(), entry.getValue(), payload, player);
            }
        }
        helper.succeed();
    }

    private static void check(String channel, PacketMF handler, ByteBuf payload, FakePlayer player) {
        try {
            handler.process(payload, player);
        } catch (Throwable t) {
            fail(channel + " threw " + t + " on a malformed payload");
        }
    }

    // endregion

    // region rack

    @GameTest
    public static void aRackCommandActsOnlyOnARackWithinReach(GameTestHelper helper) {
        helper.setBlock(1, 1, 2, BlockListMF.rack_wood);
        helper.setBlock(3, 1, 2, Blocks.chest);
        TileEntityRack rack = helper.assertTileEntityPresent(TileEntityRack.class, 1, 1, 2);
        rack.setInventorySlotContents(0, new ItemStack(Items.iron_sword));
        TestPos at = helper.absolute(1, 1, 2);
        TestPos chest = helper.absolute(3, 1, 2);
        RackCommand handler = new RackCommand();
        FakePlayer player = player(helper, 1, 1, 1);

        handler.process(ints(at.x(), at.y(), at.z(), 4), player);
        later(player);
        handler.process(ints(at.x(), at.y(), at.z(), -1), player);
        later(player);
        handler.process(ints(chest.x(), chest.y(), chest.z(), 0), player);
        later(player);
        int farX = at.x() + 1_000_000, farZ = at.z() + 1_000_000;
        handler.process(ints(farX, at.y(), farZ, 0), player);
        later(player);
        assertFalse(
                "a packet loaded a far chunk",
                helper.getWorld().getChunkProvider().chunkExists(farX >> 4, farZ >> 4));
        assertNull("a refused packet took the sword", player.getHeldItem());

        // From across the room it is refused, from beside the rack it works
        player.setPosition(at.x() + 0.5, at.y(), at.z() + 20.5);
        handler.process(ints(at.x(), at.y(), at.z(), 0), player);
        later(player);
        assertNull("the sword was taken from 20 blocks away", player.getHeldItem());
        player.setPosition(at.x() + 0.5, at.y(), at.z() - 0.5);
        handler.process(ints(at.x(), at.y(), at.z(), 0), player);
        assertNotNull("the honest packet did nothing", player.getHeldItem());

        // A second packet in the same tick is throttled: the sword is not hung back
        handler.process(ints(at.x(), at.y(), at.z(), 0), player);
        assertNotNull("a packet in the same tick was not throttled", player.getHeldItem());
        assertNull(rack.getStackInSlot(0));
        helper.succeed();
    }

    // endregion

    // region extended reach

    private static EntityZombie zombie(GameTestHelper helper, int x, int y, int z) {
        EntityZombie zombie = new EntityZombie(helper.getWorld());
        TestPos at = helper.absolute(x, y, z);
        zombie.setPosition(at.x() + 0.5, at.y(), at.z() + 0.5);
        helper.getWorld().spawnEntityInWorld(zombie);
        return zombie;
    }

    @GameTest
    public static void aReachAttackLandsOnlyWithinTheWeaponsReachAndSight(GameTestHelper helper) {
        ExtendedReachPacket handler = new ExtendedReachPacket();
        FakePlayer player = player(helper, 1, 1, 1);
        player.setCurrentItemOrArmor(0, new ItemStack(ToolListMF.spearStone));

        EntityZombie far = zombie(helper, 1, 1, 11);
        handler.process(ints(far.getEntityId()), player);
        later(player);
        assertEquals("a zombie 10 blocks away was hit", far.getMaxHealth(), far.getHealth(), 0F);

        helper.setBlock(1, 1, 3, Blocks.stone);
        helper.setBlock(1, 2, 3, Blocks.stone);
        EntityZombie walled = zombie(helper, 1, 1, 5);
        handler.process(ints(walled.getEntityId()), player);
        later(player);
        assertEquals("a zombie behind a wall was hit", walled.getMaxHealth(), walled.getHealth(), 0F);
        helper.setBlock(1, 1, 3, Blocks.air);
        helper.setBlock(1, 2, 3, Blocks.air);

        player.setCurrentItemOrArmor(0, new ItemStack(Items.stick));
        handler.process(ints(walled.getEntityId()), player);
        later(player);
        assertEquals("a stick reached like a spear", walled.getMaxHealth(), walled.getHealth(), 0F);

        player.setCurrentItemOrArmor(0, new ItemStack(ToolListMF.spearStone));
        handler.process(ints(walled.getEntityId()), player);
        assertTrue("the honest reach attack missed", walled.getHealth() < walled.getMaxHealth());
        helper.succeed();
    }

    // endregion

    // region cogwork

    private static ByteBuf control(EntityCogwork suit, float forward) {
        ByteBuf buf = Unpooled.buffer();
        buf.writeInt(suit.getEntityId());
        buf.writeFloat(forward);
        buf.writeFloat(0F);
        buf.writeBoolean(false);
        return buf;
    }

    @GameTest
    public static void onlyTheRiderSteersACogwork(GameTestHelper helper) {
        CogworkControlPacket handler = new CogworkControlPacket();
        TestPos at = helper.absolute(3, 1, 3);
        EntityCogwork suit = new EntityCogwork(helper.getWorld(), at.x() + 0.5, at.y(), at.z() + 0.5);
        helper.getWorld().spawnEntityInWorld(suit);
        FakePlayer player = player(helper, 3, 1, 1);

        handler.process(control(suit, 1F), player);
        later(player);
        assertEquals("a bystander steered the suit", 0F, suit.getMoveForward(), 0F);

        // mountEntity needs a network connection a fake player does not have
        player.ridingEntity = suit;
        suit.riddenByEntity = player;
        handler.process(control(suit, Float.NaN), player);
        later(player);
        assertEquals("NaN reached the suit", 0F, suit.getMoveForward(), 0F);
        handler.process(control(suit, 50F), player);
        later(player);
        assertEquals("the rider's input was not clamped", 1F, suit.getMoveForward(), 0F);
        // A release arriving in the same tick as the press is the last state, and the client will not send it again
        handler.process(control(suit, 1F), player);
        handler.process(control(suit, 0F), player);
        assertEquals("the release in the same tick was dropped", 0F, suit.getMoveForward(), 0F);
        helper.succeed();
    }

    // endregion

    // region dodge

    /** Stands the player, then lifts them off the ground, as the server sees a jump through position packets. */
    /** A jump as the server sees one: standing, then a block up in the air, then back where it was. */
    private static void jump(FakePlayer player) {
        player.onGround = true;
        Dodging.trackDodgeWindow(player);
        player.setPosition(player.posX, player.posY + 1, player.posZ);
        player.onGround = false;
        Dodging.trackDodgeWindow(player);
        player.setPosition(player.posX, player.posY - 1, player.posZ);
    }

    private static boolean moved(FakePlayer player) {
        boolean moved = player.motionX != 0 || player.motionZ != 0;
        player.motionX = player.motionY = player.motionZ = 0;
        return moved;
    }

    @GameTest
    public static void aDodgeComesOnlyWithABlockAndAJumpOncePerJump(GameTestHelper helper) {
        try (Overrides overrides = new Overrides()
                .set(() -> StaminaBar.isSystemActive, v -> StaminaBar.isSystemActive = v, false)) {
            // A fresh test world has not ticked yet, and a stamp of tick 0 counts as none
            if (helper.getWorld().getTotalWorldTime() < 100) {
                helper.getWorld().getWorldInfo().incrementTotalWorldTime(100);
            }
            DodgeCommand handler = new DodgeCommand();
            // Ground the server can see under the player, as a real jump needs
            helper.setBlock(1, 0, 1, Blocks.stone);
            FakePlayer player = player(helper, 1, 1, 1);
            player.setCurrentItemOrArmor(0, new ItemStack(Items.iron_sword));
            player.setItemInUse(player.getHeldItem(), 72000);
            assertTrue("the fake player does not block", player.isBlocking());

            // The request beats the position packet: it waits for the server to see the jump
            player.onGround = true;
            Dodging.trackDodgeWindow(player);
            handler.process(ints(1), player);
            later(player);
            assertFalse("a dodge came while standing", moved(player));
            player.setPosition(player.posX, player.posY + 1, player.posZ);
            player.onGround = false;
            Dodging.trackDodgeWindow(player);
            player.setPosition(player.posX, player.posY - 1, player.posZ);
            assertTrue("a request a tick before the jump was dropped", moved(player));

            handler.process(ints(-1), player);
            later(player);
            assertFalse("one jump paid for two dodges", moved(player));

            player.stopUsingItem();
            jump(player);
            handler.process(ints(0), player);
            later(player);
            assertFalse("a dodge came without blocking", moved(player));
        }
        helper.succeed();
    }

    @GameTest
    public static void flippingOnGroundInPlaceOnTheFloorOpensNoDodge(GameTestHelper helper) {
        try (Overrides overrides = new Overrides()
                .set(() -> StaminaBar.isSystemActive, v -> StaminaBar.isSystemActive = v, false)) {
            if (helper.getWorld().getTotalWorldTime() < 100) {
                helper.getWorld().getWorldInfo().incrementTotalWorldTime(100);
            }
            DodgeCommand handler = new DodgeCommand();
            helper.setBlock(3, 0, 3, Blocks.stone);
            FakePlayer player = player(helper, 3, 1, 3);
            player.setCurrentItemOrArmor(0, new ItemStack(Items.iron_sword));
            player.setItemInUse(player.getHeldItem(), 72000);
            for (int i = 0; i < 4; i++) {
                player.onGround = true;
                Dodging.trackDodgeWindow(player);
                player.onGround = false;
                Dodging.trackDodgeWindow(player);
                handler.process(ints(1), player);
                later(player);
                assertFalse("a dodge came from a jump that never left the floor", moved(player));
            }
            jump(player);
            handler.process(ints(1), player);
            assertTrue("a real jump still dodges", moved(player));
        }
        helper.succeed();
    }

    @GameTest
    public static void flippingOnGroundInMidAirOpensNoDodge(GameTestHelper helper) {
        try (Overrides overrides = new Overrides()
                .set(() -> StaminaBar.isSystemActive, v -> StaminaBar.isSystemActive = v, false)) {
            if (helper.getWorld().getTotalWorldTime() < 100) {
                helper.getWorld().getWorldInfo().incrementTotalWorldTime(100);
            }
            DodgeCommand handler = new DodgeCommand();
            // High over air: nothing under the feet, whatever the client says
            FakePlayer player = player(helper, 2, 4, 2);
            player.setCurrentItemOrArmor(0, new ItemStack(Items.iron_sword));
            player.setItemInUse(player.getHeldItem(), 72000);
            for (int i = 0; i < 4; i++) {
                jump(player);
                handler.process(ints(1), player);
                later(player);
                assertFalse("a dodge came from a landing that never happened", moved(player));
            }
        }
        helper.succeed();
    }

    // endregion

    // region research

    /** The first research a new player could learn once what comes before it is learned, needing artefacts. */
    private static int researchNeedingArtefacts(FakePlayer player) {
        for (int id = 0; id < InformationList.knowledgeList.size(); id++) {
            InformationBase info = InformationList.knowledgeList.get(id);
            if (info.isPreUnlocked() || info.getPerk()
                    || info.getArtefactCount() == 0
                    || !info.hasSkillsUnlocked(player))
                continue;
            for (InformationBase parent = info.parentInfo; parent != null; parent = parent.parentInfo) {
                ResearchLogic.forceUnlock(player, parent);
            }
            if (ResearchLogic.canPurchase(player, info)) return id;
        }
        return -1;
    }

    @GameTest
    public static void staminaPerksRespectTheServerSwitchAndKeepProgress(GameTestHelper helper) {
        try (Overrides overrides = new Overrides()
                .set(() -> StaminaBar.isSystemActive, v -> StaminaBar.isSystemActive = v, false)) {
            FakePlayer smith = player(helper, 1, 1, 1);
            RPGElements.getSkill(smith, SkillList.combat.skillName).setInteger("level", 60);
            ResearchRequest request = new ResearchRequest();
            InformationBase fitness = KnowledgeListMF.fitness;
            InformationBase armour = KnowledgeListMF.armourpro;
            InformationBase combat = KnowledgeListMF.combat;
            ResearchLogic.setUnlocked(smith, fitness, false);
            ResearchLogic.setUnlocked(smith, armour, false);
            assertFalse(KnowledgeListMF.stamina.isEnabled(smith));
            assertSame(KnowledgeListMF.craftCrafters, combat.visibleParent(smith));
            assertTrue(ResearchLogic.hasInfoUnlocked(smith, combat));
            request.process(ints(fitness.ID), smith);
            later(smith);
            request.process(ints(armour.ID), smith);
            StaminaBar.isSystemActive = true;
            assertSame(KnowledgeListMF.stamina, combat.visibleParent(smith));
            assertFalse(ResearchLogic.hasInfoUnlocked(smith, fitness));
            assertFalse(ResearchLogic.hasInfoUnlocked(smith, armour));
            later(smith);
            request.process(ints(fitness.ID), smith);
            later(smith);
            request.process(ints(armour.ID), smith);
            assertTrue(ResearchLogic.hasInfoUnlocked(smith, armour));
            StaminaBar.isSystemActive = false;
            assertFalse(ResearchLogic.hasInfoUnlocked(smith, "fitness"));
            assertFalse(ResearchLogic.hasInfoUnlocked(smith, "armourpro"));
            assertSame(fitness, InformationList.knowledgeList.get(fitness.ID));
            StaminaBar.isSystemActive = true;
            assertTrue(ResearchLogic.hasInfoUnlocked(smith, fitness));
            assertTrue(ResearchLogic.hasInfoUnlocked(smith, armour));
        }
        helper.succeed();
    }

    /** Research that needs artefacts is bought by request only when the server allows research without them. */
    @GameTest
    public static void aResearchRequestBuysOnlyWhatTheServerAllows(GameTestHelper helper) {
        boolean easy = InformationBase.easyResearch;
        try {
            ResearchRequest handler = new ResearchRequest();
            InformationBase.easyResearch = false;
            FakePlayer player = player(helper, 1, 1, 1);
            int id = researchNeedingArtefacts(player);
            assertTrue("no research needs artefacts", id >= 0);
            InformationBase info = InformationList.knowledgeList.get(id);
            handler.process(ints(id), player);
            later(player);
            assertFalse("research needing artefacts was bought outright", ResearchLogic.hasInfoUnlocked(player, info));

            InformationBase.easyResearch = true;
            handler.process(ints(id), player);
            assertTrue("easy research was not bought", ResearchLogic.hasInfoUnlocked(player, info));
        } finally {
            InformationBase.easyResearch = easy;
        }
        helper.succeed();
    }

    // endregion
}
