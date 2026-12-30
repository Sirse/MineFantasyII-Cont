package minefantasy.mf2.api.knowledge;

import static minefantasy.mf2.gametest.Assert.*;

import net.minecraft.block.Block;
import net.minecraft.item.ItemStack;

import com.gtnewhorizons.horizonqa.api.GameTestHelper;
import com.gtnewhorizons.horizonqa.api.annotation.GameTest;
import com.gtnewhorizons.horizonqa.api.annotation.GameTestHolder;

import minefantasy.mf2.block.list.BlockListMF;
import minefantasy.mf2.gametest.Templates;

@GameTestHolder("minefantasy2")
public class BookStructureTest {

    private static void matches(GameTestHelper helper, BookStructure structure, int... sizes) {
        BookStructure.Model model = structure.load();
        assertEquals(sizes.length, model.height);
        int total = 0;
        for (int i = 1; i <= model.height; i++) {
            assertEquals(sizes[i - 1], model.layer(i).size());
            int count = 0;
            for (ItemStack item : model.materials(i)) count += item.stackSize;
            assertEquals(sizes[i - 1], count);
            for (BookStructure.Part part : model.layer(i)) {
                assertEquals(i - 1, part.y);
                helper.assertBlockPresent(part.block, part.x, part.y, part.z);
            }
            total += count;
        }
        assertEquals(total, model.layer(0).size());
    }

    @GameTest(template = Templates.BLAST_FURNACE)
    public static void blastFurnaceStartsWithCatcherAndHasTwoChambers(GameTestHelper helper) {
        matches(helper, BookStructure.BLAST, 1, 5, 5, 5);
        BookStructure.Model model = BookStructure.BLAST.load();
        assertSame(BlockListMF.crucible, model.layer(1).get(0).block);
        assertEquals(12, count(model, 0, BlockListMF.firebricks));
        assertEquals(2, count(model, 0, BlockListMF.blast_chamber));
        helper.succeed();
    }

    private static int count(BookStructure.Model model, int layer, Block block) {
        for (ItemStack stack : model.materials(layer)) {
            if (Block.getBlockFromItem(stack.getItem()) == block) return stack.stackSize;
        }
        return 0;
    }

    @GameTest(template = Templates.BIG_FURNACE)
    public static void bigFurnaceShowsHeaterFirstAndRoofLast(GameTestHelper helper) {
        matches(helper, BookStructure.FURNACE, 4, 4, 1);
        BookStructure.Model model = BookStructure.FURNACE.load();
        assertEquals(1, count(model, 1, BlockListMF.furnace_heater));
        assertEquals(1, count(model, 3, BlockListMF.firebricks));
        helper.succeed();
    }

    @GameTest(template = Templates.CRUCIBLE_COATED)
    public static void automaticCrucibleKeepsTheWallsAndReplacesOnlyThePot(GameTestHelper helper) {
        matches(helper, BookStructure.FIRECLAY, 1, 5);
        BookStructure.Model model = BookStructure.AUTOMATIC.load();
        assertEquals(4, count(model, 2, BlockListMF.firebricks));
        assertEquals(1, count(model, 2, BlockListMF.crucibleauto));
        assertEquals(0, count(model, 0, BlockListMF.crucibleadv));
        assertEquals(1, count(model, 1, BlockListMF.forge_metal));
        helper.succeed();
    }

    @GameTest(template = Templates.CRUCIBLE_STONE)
    public static void stoneCrucibleSitsOnItsForge(GameTestHelper helper) {
        matches(helper, BookStructure.STONE, 1, 1);
        helper.succeed();
    }

    @GameTest(template = Templates.COGWORK_FRAME)
    public static void stationAddsThreePostsUnderTheTestedLintel(GameTestHelper helper) {
        BookStructure.Model model = BookStructure.FRAME.load();
        assertEquals(13, count(model, 0, BlockListMF.frame_block));
        for (BookStructure.Part part : model.parts) {
            helper.assertBlockPresent(part.block, part.x, 0, part.z);
            assertTrue(part.y == 3 || part.x != 1 || part.z != 0);
        }
        assertEquals(4, model.layer(4).size());
        helper.succeed();
    }
}
