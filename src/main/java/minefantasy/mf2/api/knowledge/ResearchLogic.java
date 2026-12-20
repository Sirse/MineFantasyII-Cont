package minefantasy.mf2.api.knowledge;

import java.util.Locale;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import minefantasy.mf2.MineFantasyII;
import minefantasy.mf2.api.helpers.PlayerTagData;
import minefantasy.mf2.network.packet.KnowledgePacket;

public class ResearchLogic {

    public static final String DISABLED = "MF2_DisabledResearch";
    public static final String KnowledgeNBT = "Knowledge";
    public static int knowledgelyr = 0;

    public static boolean canPurchase(EntityPlayer player, InformationBase base) {
        if (base.isPreUnlocked() || !canUnlockInfo(player, base)) {
            return false;
        }
        NBTTagCompound nbt = getNBT(player);
        if (!nbt.hasKey("Research_" + base.getUnlocalisedName())) {
            return true;
        }
        return false;
    }

    public static void forceUnlock(EntityPlayer player, InformationBase base) {
        setUnlocked(player, base, true);
    }

    /** Unlocks the research, or forgets it so it can be unlocked again. */
    public static void setUnlocked(EntityPlayer player, InformationBase base, boolean unlocked) {
        NBTTagCompound nbt = getNBT(player);
        if (unlocked) {
            nbt.setBoolean("Research_" + base.getUnlocalisedName(), true);
        } else {
            nbt.removeTag("Research_" + base.getUnlocalisedName());
        }
    }

    public static boolean tryUnlock(EntityPlayer player, InformationBase base) {
        if (base.isPreUnlocked() || !canUnlockInfo(player, base)) {
            return false;
        }
        NBTTagCompound nbt = getNBT(player);
        if (!nbt.hasKey("Research_" + base.getUnlocalisedName())) {
            nbt.setBoolean("Research_" + base.getUnlocalisedName(), true);
            return true;
        }
        return false;
    }

    public static boolean hasInfoUnlocked(EntityPlayer player, InformationBase base) {
        if (!base.isEnabled(player)) return false;
        if (base.isPreUnlocked()) return canUnlockInfo(player, base);

        NBTTagCompound nbt = getNBT(player);
        String basename = base.getUnlocalisedName();
        if (nbt.hasKey("Research_" + basename)) {
            return nbt.getBoolean("Research_" + basename);
        }
        return false;
    }

    public static boolean hasInfoUnlocked(EntityPlayer player, String basename) {
        InformationBase base = getResearch(basename);
        if (base != null) {
            return hasInfoUnlocked(player, base);
        }
        return true;
    }

    public static boolean hasInfoUnlocked(EntityPlayer player, String[] basenames) {
        for (String basename : basenames) {
            InformationBase base = InformationList.nameMap.get(basename);
            if (base != null) {
                if (!hasInfoUnlocked(player, base)) {
                    return false;
                }
            }
        }
        return true;
    }

    private static NBTTagCompound getNBT(EntityPlayer player) {
        NBTTagCompound persistant = PlayerTagData.getPersistedData(player);
        if (!persistant.hasKey(KnowledgeNBT)) {
            NBTTagCompound tag = new NBTTagCompound();
            tag.setInteger("Layer", knowledgelyr);
            persistant.setTag(KnowledgeNBT, tag);
        }
        NBTTagCompound load = persistant.getCompoundTag(KnowledgeNBT);
        if (load.getInteger("Layer") != knowledgelyr) {
            persistant.removeTag(KnowledgeNBT);

            load = new NBTTagCompound();
            load.setInteger("Layer", knowledgelyr);
            persistant.setTag(KnowledgeNBT, load);
        }
        return load;
    }

    /**
     * Returns true if the parent has been unlocked, or there is no parent
     */
    public static boolean canUnlockInfo(EntityPlayer player, InformationBase base) {
        if (!base.isEnabled(player)) return false;
        InformationBase parent = base.visibleParent(player);
        return parent == null || hasInfoUnlocked(player, parent);
    }

    @SideOnly(Side.CLIENT)
    public static int func_150874_c(EntityPlayer player, InformationBase base) {
        if (hasInfoUnlocked(player, base)) {
            return 0;
        } else {
            int i = 0;

            for (InformationBase knowledge1 = base.visibleParent(player); knowledge1 != null
                    && !hasInfoUnlocked(player, knowledge1); ++i) {
                knowledge1 = knowledge1.visibleParent(player);
            }
            return i;
        }
    }

    public static void syncData(EntityPlayer player) {
        if (!player.worldObj.isRemote && player instanceof EntityPlayerMP) {
            MineFantasyII.packetHandler
                    .sendPacketToPlayer(new KnowledgePacket(player).generatePacket(), (EntityPlayerMP) player);
        }
    }

    public static InformationBase getResearch(String researchName) {
        return InformationList.nameMap.get(researchName.toLowerCase(Locale.ROOT));
    }

    public static int getArtefactCount(String research, EntityPlayer user) {
        NBTTagCompound nbt = getNBT(user);
        return nbt.getInteger("ArtefactCount-" + research);
    }

    public static void setArtefactCount(String research, EntityPlayer user, int count) {
        NBTTagCompound nbt = getNBT(user);
        nbt.setInteger("ArtefactCount-" + research, count);
    }

    public static int addArtefact(String research, EntityPlayer user) {
        int count = getArtefactCount(research, user);
        ++count;
        setArtefactCount(research, user, count);
        return count;
    }

    public static void addArtefactUsed(EntityPlayer user, InformationBase base, ItemStack item) {
        NBTTagCompound nbt = getNBT(user);
        nbt.setBoolean(getKeyName(item, base), true);
    }

    public static boolean alreadyUsedArtefact(EntityPlayer user, InformationBase base, ItemStack item) {
        NBTTagCompound nbt = getNBT(user);
        if (nbt.hasKey(getKeyName(item, base))) {
            return true;
        }
        return false;
    }

    private static String getKeyName(ItemStack item, InformationBase base) {
        return "research_" + base.getUnlocalisedName() + "_" + item.getUnlocalizedName() + "_" + item.getItemDamage();
    }
}
