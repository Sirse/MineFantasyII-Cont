package minefantasy.mf2.api.knowledge.client;

import java.util.List;

import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.renderer.RenderBlocks;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.item.ItemStack;
import net.minecraft.util.MathHelper;
import net.minecraft.util.StatCollector;

import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import minefantasy.mf2.api.knowledge.BookStructure;
import minefantasy.mf2.api.knowledge.BookStructure.Part;
import minefantasy.mf2.block.crafting.BlockFrame;
import minefantasy.mf2.block.refining.BlockBigFurnace;

/** A rotatable assembly drawing with a materials list for the visible blocks. */
@SideOnly(Side.CLIENT)
public final class EntryPageStructure extends EntryPageItems {

    private static final int INK = EntryPageText.INK;
    private static final int FAINT = 0x795D3C;
    private static final int RULE = 0x60503020;
    private final BookStructure.Model model;
    private final String title;
    private final RenderBlocks renderer = new RenderBlocks();
    private List<Part> parts;
    private List<ItemStack> materials;
    private int layer;
    private int centre, top, lastX, lastY;
    private boolean dragging;
    private float yaw = 150, pitch = 28;

    public EntryPageStructure(BookStructure structure, String title) {
        this(structure, title, 0);
    }

    public EntryPageStructure(BookStructure structure, String title, int start) {
        this.title = title;
        model = structure.load();
        select(start);
    }

    private void select(int number) {
        layer = Math.floorMod(number, model.height + 1);
        parts = model.layer(layer);
        materials = model.materials(layer);
    }

    private boolean overModel(int x, int y) {
        return Math.abs(x - centre) < 70 && y >= top + 32 && y < top + 142;
    }

    @Override
    public boolean mouseWheel(int x, int y, int direction) {
        if (!overModel(x, y)) return false;
        select(layer + direction);
        return true;
    }

    @Override
    public boolean mouseClicked(int x, int y, int button) {
        if (button != 0) return false;
        if (overModel(x, y)) {
            dragging = true;
            lastX = x;
            lastY = y;
            return true;
        }
        if (Math.abs(x - centre) > 65 || y < top + 142 || y >= top + 158) return false;
        select(Math.abs(x - centre) < 42 ? 0 : layer + (x < centre ? -1 : 1));
        return true;
    }

    @Override
    public void preRender(GuiScreen parent, int mx, int my, float f, int x, int y, boolean tick) {
        centre = x + universalBookImageWidth / 2;
        top = y;
        clearHover();
        if (!Mouse.isButtonDown(0)) dragging = false;
        if (dragging) {
            yaw += (mx - lastX) * 1.8F;
            pitch = MathHelper.clamp_float(pitch + (my - lastY), 5, 90);
            lastX = mx;
            lastY = my;
        }
    }

    private void label(String text, int x, int y, int colour) {
        mc.fontRenderer.drawString(text, x - mc.fontRenderer.getStringWidth(text) / 2, y, colour);
    }

    @Override
    public void render(GuiScreen parent, int mx, int my, float f, int x, int y, boolean tick) {
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        label(StatCollector.translateToLocal(title), centre, y + 18, INK);
        Gui.drawRect(centre - 65, y + 29, centre + 65, y + 30, RULE);
        drawModel();
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        Gui.drawRect(centre - 65, y + 141, centre + 65, y + 142, RULE);
        String counter = layer == 0 ? StatCollector.translateToLocal("knowledge.structure.all")
                : StatCollector.translateToLocalFormatted("knowledge.structure.layer", layer, model.height);
        label(counter, centre, y + 146, INK);
        for (int side : new int[] { -1, 1 }) {
            boolean hover = (mx - centre) * side >= 42 && Math.abs(mx - centre) <= 65 && my >= y + 142 && my < y + 158;
            label(side < 0 ? "<" : ">", centre + side * 54, y + 146, hover ? 0xB4770E : INK);
        }
        int left = centre - (materials.size() - 1) * 13 - 8;
        for (ItemStack item : materials) {
            drawItem(item, left, y + 162, mx, my);
            left += 26;
        }
        label(StatCollector.translateToLocal("knowledge.structure.drag"), centre, y + 186, FAINT);
    }

    private void drawModel() {
        int height = layer == 0 ? model.height : 1;
        double diagonal = Math.hypot(model.width, model.depth);
        double scale = Math.min(132 / diagonal, 104 / Math.hypot(diagonal, height));
        GL11.glPushAttrib(
                GL11.GL_ENABLE_BIT | GL11.GL_DEPTH_BUFFER_BIT
                        | GL11.GL_LIGHTING_BIT
                        | GL11.GL_COLOR_BUFFER_BIT
                        | GL11.GL_CURRENT_BIT);
        GL11.glPushMatrix();
        try {
            GL11.glEnable(GL11.GL_DEPTH_TEST);
            GL11.glDepthMask(true);
            GL11.glEnable(GL11.GL_NORMALIZE);
            RenderHelper.enableGUIStandardItemLighting();
            GL11.glTranslated(centre, top + 86, 80);
            GL11.glScaled(scale, -scale, scale);
            GL11.glRotatef(pitch, 1, 0, 0);
            GL11.glRotatef(yaw, 0, 1, 0);
            GL11.glTranslated((1 - model.width) * 0.5, (1 - height) * 0.5, (1 - model.depth) * 0.5);
            if (layer != 0) drawFootprint();
            for (Part part : parts) {
                GL11.glPushMatrix();
                try {
                    GL11.glTranslatef(part.x, layer == 0 ? part.y : 0, part.z);
                    mc.getTextureManager().bindTexture(TextureMap.locationBlocksTexture);
                    GL11.glColor4f(1, 1, 1, 1);
                    // The inventory model faces west. The furnace template opens to the north.
                    if (part.block instanceof BlockBigFurnace) GL11.glRotatef(-90, 0, 1, 0);
                    if (part.block instanceof BlockFrame) connectFrame(part);
                    renderer.renderBlockAsItem(part.block, part.meta, 1);
                } finally {
                    GL11.glPopMatrix();
                }
            }
        } finally {
            GL11.glPopMatrix();
            GL11.glPopAttrib();
        }
    }

    /** Keep empty cells legible even when the selected layer contains a single block. */
    private void drawFootprint() {
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_CURRENT_BIT | GL11.GL_DEPTH_BUFFER_BIT);
        try {
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glDepthMask(false);
            GL11.glColor4f(0.55F, 0.44F, 0.30F, 1F);
            Tessellator lines = Tessellator.instance;
            lines.startDrawing(GL11.GL_LINES);
            for (int x = 0; x <= model.width; x++) {
                lines.addVertex(x - 0.5, -0.5, -0.5);
                lines.addVertex(x - 0.5, -0.5, model.depth - 0.5);
            }
            for (int z = 0; z <= model.depth; z++) {
                lines.addVertex(-0.5, -0.5, z - 0.5);
                lines.addVertex(model.width - 0.5, -0.5, z - 0.5);
            }
            lines.draw();
        } finally {
            GL11.glPopAttrib();
        }
    }

    /** Inventory frames are short cubes. Extend their ends to meet visible neighbours. */
    private void connectFrame(Part origin) {
        int dx = 0, dy = 0, dz = 0, nx = 0, ny = 0, nz = 0;
        for (Part p : parts) {
            int x = p.x - origin.x, y = p.y - origin.y, z = p.z - origin.z;
            if (Math.abs(x) + Math.abs(y) + Math.abs(z) != 1) continue;
            dx += x;
            dy += y;
            dz += z;
            nx += Math.abs(x);
            ny += Math.abs(y);
            nz += Math.abs(z);
        }
        float reach = BlockFrame.offset;
        GL11.glTranslatef(dx * reach / 2, dy * reach / 2, dz * reach / 2);
        float extension = reach / (1 - 2 * reach);
        GL11.glScalef(1 + nx * extension, 1 + ny * extension, 1 + nz * extension);
    }
}
