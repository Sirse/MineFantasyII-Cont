package minefantasy.mf2.api.knowledge.client;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.entity.RenderItem;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
public abstract class EntryPageItems extends EntryPage {

    protected static final RenderItem ITEMS = new RenderItem();
    protected final Minecraft mc = Minecraft.getMinecraft();
    private ItemStack hovered;

    protected final void clearHover() {
        hovered = null;
    }

    @Override
    @SuppressWarnings("unchecked")
    public List<String> getTooltip() {
        if (hovered == null) {
            return null;
        }
        List<String> lines = new ArrayList<String>();
        boolean first = true;
        for (String line : (List<String>) hovered.getTooltip(mc.thePlayer, false)) {
            lines.add(first ? line : EnumChatFormatting.GRAY + line);
            first = false;
        }
        return lines;
    }

    /** Draws an ingredient or product at the point, and remembers it for the tooltip when the mouse is over it. */
    protected final void drawItem(ItemStack stack, int x, int y, int mx, int my) {
        if (stack == null || stack.getItem() == null) {
            return;
        }
        stack = stack.copy();
        if (stack.getItemDamage() == Short.MAX_VALUE || stack.getItemDamage() == -1) {
            // A wildcard, any damage: show the plain item
            stack.setItemDamage(0);
        }
        if (mx >= x && mx < x + 16 && my >= y && my < y + 16) {
            hovered = stack;
        }
        renderStack(stack, x, y);
    }

    protected final void renderStack(ItemStack stack, int x, int y) {
        GL11.glPushMatrix();
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        RenderHelper.enableGUIStandardItemLighting();
        GL11.glEnable(GL12.GL_RESCALE_NORMAL);
        GL11.glEnable(GL11.GL_DEPTH_TEST);
        ITEMS.renderItemAndEffectIntoGUI(mc.fontRenderer, mc.getTextureManager(), stack, x, y);
        ITEMS.renderItemOverlayIntoGUI(mc.fontRenderer, mc.getTextureManager(), stack, x, y);
        RenderHelper.disableStandardItemLighting();
        GL11.glPopMatrix();
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glDisable(GL11.GL_DEPTH_TEST);
    }

}
