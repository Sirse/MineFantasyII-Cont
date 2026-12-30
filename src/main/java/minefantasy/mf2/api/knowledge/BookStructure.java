package minefantasy.mf2.api.knowledge;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import net.minecraft.block.Block;
import net.minecraft.item.ItemStack;

import com.google.gson.Gson;

import minefantasy.mf2.block.list.BlockListMF;

/** The book reads the block palette and layers of a tested layout, never its tile data. */
public enum BookStructure {

    FURNACE("furnace/big"),
    BLAST("blast/furnace"),
    STONE("crucible/stone"),
    FIRECLAY("crucible/coated"),
    AUTOMATIC("crucible/coated"),
    FRAME("cogwork/frame");

    private final String path;

    BookStructure(String path) {
        this.path = path;
    }

    private static final class PaletteEntry {

        String name;
        int meta;
    }

    private static final class Template {

        int[] size;
        Map<String, PaletteEntry> palette;
        String[][] layers;
        Map<String, Map<String, int[]>> annotations;
    }

    public static final class Part {

        public final int x, y, z, meta;
        public final Block block;

        private Part(int x, int y, int z, Block block, int meta) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.block = block;
            this.meta = meta;
        }
    }

    public static final class Model {

        public final int width, height, depth;
        public final List<Part> parts;

        private Model(int width, int height, int depth, List<Part> parts) {
            this.width = width;
            this.height = height;
            this.depth = depth;
            this.parts = Collections.unmodifiableList(parts);
        }

        /** Zero shows the complete build. Numbered layers start at the foot of the structure. */
        public List<Part> layer(int number) {
            if (number == 0) return parts;
            if (number < 0 || number > height) throw new IllegalArgumentException("Invalid layer");
            List<Part> result = new ArrayList<>();
            for (Part part : parts) if (part.y == number - 1) result.add(part);
            return result;
        }

        public List<ItemStack> materials(int number) {
            List<ItemStack> items = new ArrayList<>();
            for (Part part : layer(number)) {
                ItemStack item = new ItemStack(part.block, 1, part.meta);
                boolean added = false;
                for (ItemStack existing : items) {
                    if (existing.isItemEqual(item)) {
                        existing.stackSize++;
                        added = true;
                        break;
                    }
                }
                if (!added) items.add(item);
            }
            return items;
        }
    }

    public Model load() {
        String resource = "/assets/minefantasy2/book/structures/" + path + ".json";
        Template template;
        try (InputStream input = BookStructure.class.getResourceAsStream(resource)) {
            if (input == null) throw new IllegalStateException("Missing " + resource);
            template = new Gson().fromJson(new InputStreamReader(input, StandardCharsets.UTF_8), Template.class);
        } catch (IOException e) {
            throw new IllegalStateException(resource, e);
        }
        List<Part> parts = new ArrayList<>();
        // The station test exercises just the lintel. Its three arms stand on three-block posts.
        int lift = this == FRAME ? 3 : 0;
        int[] station = this == FRAME ? template.annotations.get("labels").get("station") : null;
        for (int y = 0; y < template.size[1]; y++) {
            for (int z = 0; z < template.size[2]; z++) {
                String row = template.layers[y][z];
                for (int x = 0; x < template.size[0]; x++) {
                    if (row.charAt(x) == '.') continue;
                    PaletteEntry entry = template.palette.get(row.substring(x, x + 1));
                    if (!Block.blockRegistry.containsKey(entry.name)) throw new IllegalStateException(entry.name);
                    Block block = (Block) Block.blockRegistry.getObject(entry.name);
                    if (this == AUTOMATIC && block == BlockListMF.crucibleadv) block = BlockListMF.crucibleauto;
                    if (station != null && (x != station[0] || z != station[2])) {
                        for (int h = 0; h < lift; h++) parts.add(new Part(x, h, z, block, entry.meta));
                    }
                    parts.add(new Part(x, y + lift, z, block, entry.meta));
                }
            }
        }
        return new Model(template.size[0], template.size[1] + lift, template.size[2], parts);
    }
}
