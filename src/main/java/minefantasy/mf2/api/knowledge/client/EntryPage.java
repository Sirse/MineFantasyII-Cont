package minefantasy.mf2.api.knowledge.client;

import java.util.List;

import net.minecraft.client.gui.GuiScreen;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
public abstract class EntryPage {

    public static final int universalBookImageWidth = 178;
    public static final int universalBookImageHeight = 227;

    public abstract void render(GuiScreen parent, int x, int y, float f, int posX, int posY, boolean onTick);

    public abstract void preRender(GuiScreen parent, int x, int y, float f, int posX, int posY, boolean onTick);

    /**
     * The tooltip for what is under the mouse, as it was last drawn; null for none. The screen draws it last, over both
     * pages and everything else, kept inside the book.
     */
    public List<String> getTooltip() {
        return null;
    }

    /** Consume the wheel only when the page has a control under the pointer. */
    public boolean mouseWheel(int mx, int my, int direction) {
        return false;
    }

    /** A click on the page, where it was last drawn; true when the page took it. */
    public boolean mouseClicked(int mx, int my, int button) {
        return false;
    }
}
