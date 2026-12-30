package minefantasy.mf2.client;

import static minefantasy.mf2.gametest.Assert.*;

import net.minecraftforge.common.util.FakePlayer;

import com.gtnewhorizons.horizonqa.api.GameTestHelper;
import com.gtnewhorizons.horizonqa.api.annotation.GameTest;
import com.gtnewhorizons.horizonqa.api.annotation.GameTestHolder;

import minefantasy.mf2.api.knowledge.ResearchLogic;
import minefantasy.mf2.gametest.Modders;
import minefantasy.mf2.knowledge.KnowledgeListMF;

@GameTestHolder("minefantasy2")
public class ResearchHintTest {

    @GameTest
    public static void searchSkipsOnlyTheHintAndHoverStillRespectsProgress(GameTestHelper helper) {
        FakePlayer player = Modders.fresh(helper, Modders.NOVICE);
        String name = KnowledgeListMF.blackpowder.getUnlocalisedName();
        assertTrue(ResearchHint.visible(player, name));
        ResearchHint.duringSearch(() -> {
            assertFalse(ResearchHint.visible(player, name));
            ResearchHint.duringSearch(() -> assertFalse(ResearchHint.visible(player, name)));
            assertFalse(ResearchHint.visible(player, name));
        });
        assertTrue(ResearchHint.visible(player, name));
        ResearchLogic.forceUnlock(player, KnowledgeListMF.blackpowder);
        assertFalse(ResearchHint.visible(player, name));
        assertFalse(ResearchHint.visible(player, "unknown_research"));
        helper.succeed();
    }

    @GameTest
    public static void failedTooltipDoesNotHideLaterHints(GameTestHelper helper) {
        FakePlayer player = Modders.fresh(helper, Modders.NOVICE);
        RuntimeException failure = new IllegalStateException("tooltip");
        try {
            ResearchHint.duringSearch(() -> { throw failure; });
            throw new AssertionError("Search swallowed the tooltip failure");
        } catch (RuntimeException caught) {
            assertSame(failure, caught);
        }
        assertTrue(ResearchHint.visible(player, KnowledgeListMF.blackpowder.getUnlocalisedName()));
        helper.succeed();
    }
}
