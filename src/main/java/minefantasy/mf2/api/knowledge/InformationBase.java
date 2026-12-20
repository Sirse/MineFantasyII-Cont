package minefantasy.mf2.api.knowledge;

import java.util.ArrayList;
import java.util.Locale;
import java.util.function.BooleanSupplier;

import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.stats.IStatStringFormat;
import net.minecraft.util.StatCollector;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import minefantasy.mf2.api.knowledge.client.EntryPage;
import minefantasy.mf2.api.rpg.RPGElements;
import minefantasy.mf2.api.rpg.Skill;

public class InformationBase {

    public static boolean easyResearch;
    public static boolean unlockAll;
    private static int nextID;
    public final int displayColumn;
    public final int displayRow;
    public final InformationBase parentInfo;
    public final ItemStack theItemStack;
    private final String description;
    private final String idName;
    public int ID = -1;
    private BooleanSupplier enabled;

    /** Keep the entry registered so saves and network IDs survive configuration changes. */
    public InformationBase enabledWhen(BooleanSupplier condition) {
        enabled = condition;
        return this;
    }

    public boolean isEnabled(EntityPlayer player) {
        if (enabled == null) return true;
        if (player.worldObj.isRemote && ID >= 0) {
            byte[] disabled = player.getEntityData().getByteArray(ResearchLogic.DISABLED);
            if (ID < disabled.length) return disabled[ID] == 0;
        }
        return enabled.getAsBoolean();
    }

    /** Bypass hidden nodes without changing the registered tree. */
    public InformationBase visibleParent(EntityPlayer player) {
        InformationBase parent = parentInfo;
        while (parent != null && !parent.isEnabled(player)) parent = parent.parentInfo;
        return parent;
    }

    public String[] requirements;
    /**
     * Returns the fully description of the achievement - ready to be displayed on screen.
     */
    public Object[] descriptValues;
    private boolean startedUnlocked = false;
    @SideOnly(Side.CLIENT)
    private IStatStringFormat statStringFormatter;
    private boolean isSpecial;
    private boolean isPerk;
    private ArrayList<SkillRequirement> skills = new ArrayList<>();
    private int artefactCount;
    private ArrayList<EntryPage> pages = new ArrayList<>();

    public InformationBase(String name, int x, int y, int artefacts, Item icon, InformationBase parent) {
        this(name, x, y, artefacts, new ItemStack(icon), parent);
    }

    public InformationBase(String name, int x, int y, int artefacts, Block icon, InformationBase parent) {
        this(name, x, y, artefacts, new ItemStack(icon), parent);
    }

    public InformationBase(String name, int x, int y, int artefacts, ItemStack icon, InformationBase parent) {
        this.idName = name;
        this.theItemStack = icon;
        this.description = "knowledge." + idName + ".desc";
        this.displayColumn = x;
        this.displayRow = y;

        if (x < InformationList.minDisplayColumn) {
            InformationList.minDisplayColumn = x;
        }

        if (y < InformationList.minDisplayRow) {
            InformationList.minDisplayRow = y;
        }

        if (x > InformationList.maxDisplayColumn) {
            InformationList.maxDisplayColumn = x;
        }

        if (y > InformationList.maxDisplayRow) {
            InformationList.maxDisplayRow = y;
        }
        this.parentInfo = parent;
        this.artefactCount = Math.max(0, artefacts);
    }

    public InformationBase addSkill(Skill skill, int level) {
        if (RPGElements.isSystemActive) {
            skills.add(new SkillRequirement(skill, level));
        }
        return this;
    }

    public InformationBase setUnlocked() {
        startedUnlocked = true;
        return this;
    }

    public InformationBase setPage(InformationPage page) {
        page.addInfo(this);
        return this;
    }

    /*
     * public IChatComponent func_150951_e() { IChatComponent ichatcomponent = super.func_150951_e();
     * ichatcomponent.getChatStyle().setColor(this.getSpecial() ? EnumChatFormatting.DARK_PURPLE :
     * EnumChatFormatting.GREEN); return ichatcomponent; } public InformationBase func_150953_b(Class statClass) {
     * return (InformationBase)super.func_150953_b(statClass); }
     */

    /**
     * Special achievements have a 'spiked' (on normal texture pack) frame, special achievements are the hardest ones to
     * achieve.
     */
    public InformationBase setSpecial() {
        this.isSpecial = true;
        return this;
    }

    public InformationBase setPerk() {
        this.isPerk = true;
        return this;
    }

    /**
     * Register the stat into StatList.
     */
    public InformationBase registerStat() {
        ID = nextID;
        nextID++;
        InformationList.knowledgeList.add(this);
        InformationList.nameMap.put(idName.toLowerCase(Locale.ROOT), this);
        return this;
    }

    public InformationBase setDescriptValues(Object... values) {
        descriptValues = values;
        return this;
    }

    /** What the entry is about, without the skills it needs. */
    @SideOnly(Side.CLIENT)
    public String getSummary() {
        String localised = StatCollector.translateToLocal(this.description);
        if (descriptValues != null && descriptValues.length > 0) {
            localised = StatCollector.translateToLocalFormatted(description, descriptValues);
        }
        return this.statStringFormatter != null ? this.statStringFormatter.formatString(localised) : localised;
    }

    /** What the entry is about, followed by the skills it needs. */
    @SideOnly(Side.CLIENT)
    public String getDescription() {
        String text = getSummary();

        if (RPGElements.isSystemActive) {
            String[] requirements = getRequiredSkills();
            if (requirements != null && requirements.length > 0) {
                text += "\n\n";
                for (String s : requirements) {
                    text += s + "\n";
                }
            }
        }
        return text;
    }

    @SideOnly(Side.CLIENT)
    public String getDisplayName() {
        String name = this.statStringFormatter != null
                ? this.statStringFormatter.formatString(StatCollector.translateToLocal("knowledge." + this.idName))
                : StatCollector.translateToLocal("knowledge." + this.idName);

        return name;
    }

    /**
     * Special achievements have a 'spiked' (on normal texture pack) frame, special achievements are the hardest ones to
     * achieve.
     */
    public boolean getSpecial() {
        return this.isSpecial;
    }

    public boolean getPerk() {
        return this.isPerk;
    }

    /**
     * Attempts to unlock this entry for the player.
     *
     * @return true only when something was actually unlocked, so callers can skip a pointless resync
     */
    public boolean onPurchase(EntityPlayer user) {
        if (!hasSkillsUnlocked(user) || !isEasy()) {
            return false;
        }

        // tryUnlock applies the same gate canPurchase used to test, so asking it once is enough
        boolean unlocked = ResearchLogic.tryUnlock(user, this);
        if (unlocked && !user.worldObj.isRemote) {
            user.worldObj.playSoundAtEntity(user, "minefantasy2:updateResearch", 1.0F, 1.0F);
            if (getPerk()) {
                user.worldObj.playSoundAtEntity(user, "random.levelup", 1.0F, 1.0F);
            }
        }
        return unlocked;
    }

    public boolean hasSkillsUnlocked(EntityPlayer player) {
        if (skills == null) return true;
        for (int id = 0; id < skills.size(); id++) {
            SkillRequirement requirement = skills.get(id);
            if (!requirement.isAvailable(player)) {
                return false;
            }
        }
        return true;
    }

    public String getUnlocalisedName() {
        return idName;
    }

    public void addPages(EntryPage... info) {
        for (EntryPage page : info) {
            pages.add(page);
        }
    }

    public ArrayList<EntryPage> getPages() {
        return pages;
    }

    public boolean isUnlocked(int id, EntityPlayer player) {
        if (this.skills != null) {
            return skills.get(id) != null && skills.get(id).isAvailable(player);
        }
        return true;
    }

    public String[] getRequiredSkills() {
        if (this.requirements == null) {
            requirements = new String[skills.size()];
            for (int id = 0; id < skills.size(); id++) {
                SkillRequirement requirement = skills.get(id);
                requirements[id] = StatCollector.translateToLocalFormatted(
                        "rpg.required",
                        requirement.level,
                        requirement.skill.getDisplayName());
            }
        }
        return requirements;
    }

    public boolean isPreUnlocked() {
        return !getPerk() && (unlockAll || startedUnlocked);
    }

    public int getArtefactCount() {
        return artefactCount;
    }

    public boolean isEasy() {
        return getPerk() || this.getArtefactCount() == 0 || easyResearch;
    }
}

class SkillRequirement {

    protected Skill skill;
    protected int level;

    SkillRequirement(Skill skill, int level) {
        this.skill = skill;
        this.level = level;
    }

    public boolean isAvailable(EntityPlayer player) {
        return RPGElements.hasLevel(player, skill, level);
    }
}
