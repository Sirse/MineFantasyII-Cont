package minefantasy.mf2.client;

import net.minecraft.entity.player.EntityPlayer;

import minefantasy.mf2.api.knowledge.InformationBase;
import minefantasy.mf2.api.knowledge.ResearchLogic;

/** Creative search reads every tooltip line, including hints about the player rather than the item. */
public final class ResearchHint {

    private static final ThreadLocal<Boolean> SEARCHING = new ThreadLocal<>();

    private ResearchHint() {}

    public static void duringSearch(Runnable search) {
        if (SEARCHING.get() != null) {
            search.run();
            return;
        }
        SEARCHING.set(true);
        try {
            search.run();
        } finally {
            SEARCHING.remove();
        }
    }

    static boolean visible(EntityPlayer player, String name) {
        if (SEARCHING.get() != null) return false;
        InformationBase entry = ResearchLogic.getResearch(name);
        return entry != null && entry.isEnabled(player) && !ResearchLogic.hasInfoUnlocked(player, entry);
    }
}
