package minefantasy.mf2.network.packet;

import static minefantasy.mf2.gametest.Assert.*;

import net.minecraftforge.common.util.FakePlayer;

import com.gtnewhorizons.horizonqa.api.GameTestHelper;
import com.gtnewhorizons.horizonqa.api.annotation.GameTest;
import com.gtnewhorizons.horizonqa.api.annotation.GameTestHolder;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import minefantasy.mf2.api.knowledge.InformationBase;
import minefantasy.mf2.api.knowledge.InformationList;
import minefantasy.mf2.api.knowledge.ResearchLogic;
import minefantasy.mf2.api.stamina.StaminaBar;
import minefantasy.mf2.gametest.Modders;
import minefantasy.mf2.knowledge.KnowledgeListMF;

/** The client's research becomes what the server sent, locked entries included. */
@GameTestHolder("minefantasy2")
public class KnowledgePacketTest {

    private KnowledgePacketTest() {}

    private static InformationBase lockable() {
        for (InformationBase base : InformationList.knowledgeList) {
            if (base != null && !base.isPreUnlocked()) return base;
        }
        throw new AssertionError("no research that starts locked");
    }

    @GameTest
    public static void availabilitySyncIsAtomicAndAcceptsLegacyProgress(GameTestHelper helper) {
        FakePlayer player = Modders.fresh(helper, Modders.SMITH);
        InformationBase research = lockable();
        boolean stamina = StaminaBar.isSystemActive;
        try {
            StaminaBar.isSystemActive = false;
            ResearchLogic.setUnlocked(player, research, false);
            ByteBuf sent = Unpooled.buffer();
            new KnowledgePacket(player).write(sent);
            int size = InformationList.knowledgeList.size();
            assertEquals(size * 6, sent.readableBytes());
            ResearchLogic.forceUnlock(player, research);
            StaminaBar.isSystemActive = true;
            KnowledgePacket.apply(sent.slice(0, sent.readableBytes() - 1), player);
            assertTrue(ResearchLogic.hasInfoUnlocked(player, research));
            ByteBuf invalid = sent.copy();
            invalid.setByte(invalid.writerIndex() - 1, 2);
            KnowledgePacket.apply(invalid, player);
            assertTrue(ResearchLogic.hasInfoUnlocked(player, research));
            KnowledgePacket.apply(sent.duplicate(), player);
            byte[] disabled = player.getEntityData().getByteArray(ResearchLogic.DISABLED);
            assertEquals(1, (int) disabled[KnowledgeListMF.stamina.ID]);
            assertEquals(1, (int) disabled[KnowledgeListMF.fitness.ID]);
            assertEquals(1, (int) disabled[KnowledgeListMF.armourpro.ID]);
            assertEquals(0, (int) disabled[KnowledgeListMF.combat.ID]);
            assertTrue("the server must ignore client flags", KnowledgeListMF.stamina.isEnabled(player));
            assertFalse(ResearchLogic.hasInfoUnlocked(player, research));
            ResearchLogic.forceUnlock(player, research);
            KnowledgePacket.apply(sent.slice(0, size * 5), player);
            assertFalse(ResearchLogic.hasInfoUnlocked(player, research));
            assertEquals(0, player.getEntityData().getByteArray(ResearchLogic.DISABLED).length);
        } finally {
            StaminaBar.isSystemActive = stamina;
        }
        helper.succeed();
    }

    @GameTest
    public static void researchTheServerNoLongerHasIsLockedOnTheClient(GameTestHelper helper) {
        FakePlayer player = Modders.fresh(helper, Modders.SMITH);
        InformationBase research = lockable();
        ResearchLogic.setUnlocked(player, research, false);
        ByteBuf sent = Unpooled.buffer();
        new KnowledgePacket(player).write(sent);

        // The client still has it from before, say a reset on the server
        ResearchLogic.forceUnlock(player, research);
        KnowledgePacket.apply(sent, player);
        assertFalse("the client kept research the server locked", ResearchLogic.hasInfoUnlocked(player, research));

        ResearchLogic.forceUnlock(player, research);
        ByteBuf withIt = Unpooled.buffer();
        new KnowledgePacket(player).write(withIt);
        ResearchLogic.setUnlocked(player, research, false);
        KnowledgePacket.apply(withIt, player);
        assertTrue("the client did not take unlocked research", ResearchLogic.hasInfoUnlocked(player, research));
        helper.succeed();
    }
}
