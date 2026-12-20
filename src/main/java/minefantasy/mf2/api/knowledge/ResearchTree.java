package minefantasy.mf2.api.knowledge;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.minecraft.entity.player.EntityPlayer;

/** A book's visible entries in registration order. Never remove disabled entries from the shared registry. */
public final class ResearchTree {

    private final List<InformationBase> all;
    private final List<List<InformationBase>> pages = new ArrayList<>();

    public ResearchTree(EntityPlayer player) {
        all = enabled(player, InformationList.knowledgeList);
        List<InformationBase> basics = new ArrayList<>();
        for (InformationBase entry : all) {
            if (!InformationPage.isInfoInPages(entry)) basics.add(entry);
        }
        pages.add(Collections.unmodifiableList(basics));
        int count = InformationPage.getInfoPages().size();
        for (int i = 0; i < count; i++) {
            pages.add(enabled(player, InformationPage.getInfoPage(i).getInfoList()));
        }
    }

    private static List<InformationBase> enabled(EntityPlayer player, List<InformationBase> entries) {
        List<InformationBase> visible = new ArrayList<>();
        for (InformationBase entry : entries) {
            if (entry.isEnabled(player)) visible.add(entry);
        }
        return Collections.unmodifiableList(visible);
    }

    public List<InformationBase> all() {
        return all;
    }

    /** The book numbers the basics page -1, then the registered categories from zero. */
    public List<InformationBase> page(int index) {
        return pages.get(index + 1);
    }
}
