package minefantasy.mf2.api.knowledge;

import static minefantasy.mf2.gametest.Assert.*;

import net.minecraft.init.Items;
import net.minecraftforge.common.util.FakePlayer;

import com.gtnewhorizons.horizonqa.api.GameTestHelper;
import com.gtnewhorizons.horizonqa.api.annotation.GameTest;
import com.gtnewhorizons.horizonqa.api.annotation.GameTestHolder;

import minefantasy.mf2.api.rpg.RPGElements;
import minefantasy.mf2.api.rpg.SkillList;
import minefantasy.mf2.api.stamina.StaminaBar;
import minefantasy.mf2.gametest.Modders;
import minefantasy.mf2.knowledge.KnowledgeListMF;

/**
 * An entry's standing tells apart what can be learned right now from what only looks within reach: one a skill short,
 * one studied at a research table, one whose parent is not known.
 */
@GameTestHolder("minefantasy2")
public class ResearchAvailabilityTest {

    private ResearchAvailabilityTest() {}

    /** An entry of the test's own, not registered, so no book or player already holds it. */
    private static InformationBase entry(String name, int artefacts, InformationBase parent) {
        return new InformationBase("availability_test_" + name, 0, 0, artefacts, Items.book, parent);
    }

    @GameTest
    public static void bookFiltersBothBasicsAndMasteryWithoutRemovingEntries(GameTestHelper helper) {
        FakePlayer player = Modders.fresh(helper, Modders.NOVICE);
        boolean stamina = StaminaBar.isSystemActive;
        try {
            int mastery = InformationPage.getInfoPages().size() - 1;
            while (mastery >= 0 && InformationPage.getInfoPage(mastery) != KnowledgeListMF.mastery) mastery--;
            assertTrue(mastery >= 0);
            StaminaBar.isSystemActive = false;
            ResearchTree hidden = new ResearchTree(player);
            assertFalse(hidden.page(-1).contains(KnowledgeListMF.stamina));
            assertTrue(hidden.page(-1).contains(KnowledgeListMF.combat));
            assertFalse(hidden.page(mastery).contains(KnowledgeListMF.fitness));
            assertFalse(hidden.page(mastery).contains(KnowledgeListMF.armourpro));
            assertFalse(hidden.all().contains(KnowledgeListMF.fitness));
            StaminaBar.isSystemActive = true;
            ResearchTree shown = new ResearchTree(player);
            assertTrue(shown.page(-1).contains(KnowledgeListMF.stamina));
            assertTrue(shown.page(mastery).contains(KnowledgeListMF.fitness));
            assertTrue(shown.page(mastery).contains(KnowledgeListMF.armourpro));
            assertEquals(hidden.all().size() + 3, shown.all().size());
        } finally {
            StaminaBar.isSystemActive = stamina;
        }
        helper.succeed();
    }

    @GameTest
    public static void hiddenAncestorsDoNotBypassTheFirstVisibleRequirement(GameTestHelper helper) {
        FakePlayer player = Modders.fresh(helper, Modders.NOVICE);
        InformationBase root = entry("root", 0, null);
        InformationBase hidden = entry("hidden", 0, root).enabledWhen(() -> false);
        InformationBase middle = entry("middle", 0, hidden).enabledWhen(() -> false);
        InformationBase leaf = entry("leaf", 0, middle);
        assertSame(root, leaf.visibleParent(player));
        assertFalse(leaf.onPurchase(player));
        assertTrue(root.onPurchase(player));
        assertFalse(hidden.onPurchase(player));
        assertEquals(ResearchAvailability.LOCKED, ResearchAvailability.of(player, hidden));
        assertEquals(ResearchAvailability.BUYABLE, ResearchAvailability.of(player, leaf));
        assertTrue(leaf.onPurchase(player));
        assertFalse(leaf.onPurchase(player));
        assertSame(middle, leaf.parentInfo);
        helper.succeed();
    }

    @GameTest
    public static void anEntryWithAKnownParentAndNoNeedsCanBeBought(GameTestHelper helper) {
        FakePlayer player = Modders.fresh(helper, Modders.NOVICE);
        InformationBase parent = entry("parent", 0, null);
        InformationBase child = entry("child", 0, parent);

        assertEquals(ResearchAvailability.BUYABLE, ResearchAvailability.of(player, parent));
        assertEquals(ResearchAvailability.LOCKED, ResearchAvailability.of(player, child));
        ResearchLogic.forceUnlock(player, parent);
        assertEquals(ResearchAvailability.KNOWN, ResearchAvailability.of(player, parent));
        assertEquals(ResearchAvailability.BUYABLE, ResearchAvailability.of(player, child));
        helper.succeed();
    }

    @GameTest
    public static void anEntryStudiedAtATableIsNotOneToBuy(GameTestHelper helper) {
        FakePlayer player = Modders.fresh(helper, Modders.NOVICE);
        boolean easy = InformationBase.easyResearch;
        InformationBase.easyResearch = false;
        try {
            ResearchAvailability state = ResearchAvailability.of(player, entry("table", 2, null));
            assertEquals(ResearchAvailability.AT_TABLE, state);
            assertTrue("a table entry counts as out of reach", state.isReachable());
        } finally {
            InformationBase.easyResearch = easy;
        }
        helper.succeed();
    }

    @GameTest
    public static void anEntryASkillShortIsNotOneToBuy(GameTestHelper helper) {
        if (!RPGElements.isSystemActive) {
            // Without skills there is nothing to fall short of
            helper.succeed();
            return;
        }
        FakePlayer player = Modders.fresh(helper, Modders.NOVICE);
        InformationBase entry = entry("skill", 0, null).addSkill(SkillList.artisanry, 1000);
        assertEquals(ResearchAvailability.NEEDS_SKILL, ResearchAvailability.of(player, entry));
        helper.succeed();
    }
}
