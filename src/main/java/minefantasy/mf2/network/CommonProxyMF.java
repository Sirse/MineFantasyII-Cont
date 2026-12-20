package minefantasy.mf2.network;

import java.util.Random;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;
import net.minecraft.world.WorldSettings;
import net.minecraftforge.common.MinecraftForge;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Loader;
import cpw.mods.fml.common.network.IGuiHandler;
import cpw.mods.fml.common.registry.GameRegistry;
import minefantasy.mf2.api.archery.AmmoMechanicsMF;
import minefantasy.mf2.api.refine.ISmokeHandler;
import minefantasy.mf2.api.refine.SmokeMechanics;
import minefantasy.mf2.block.tileentity.*;
import minefantasy.mf2.block.tileentity.StationReturns;
import minefantasy.mf2.block.tileentity.blastfurnace.TileEntityBlastFC;
import minefantasy.mf2.block.tileentity.blastfurnace.TileEntityBlastFH;
import minefantasy.mf2.block.tileentity.decor.TileEntityAmmoBox;
import minefantasy.mf2.block.tileentity.decor.TileEntityRack;
import minefantasy.mf2.block.tileentity.decor.TileEntityTrough;
import minefantasy.mf2.config.ConfigIntegration;
import minefantasy.mf2.container.*;
import minefantasy.mf2.entity.EntitySmoke;
import minefantasy.mf2.entity.list.EntityListMF;
import minefantasy.mf2.hunger.HungerSystemMF;
import minefantasy.mf2.integration.CustomStone;
import minefantasy.mf2.integration.minetweaker.MTCompat;
import minefantasy.mf2.item.archery.ArrowFireFlint;
import minefantasy.mf2.item.archery.ArrowFirerMF;
import minefantasy.mf2.mechanics.*;
import minefantasy.mf2.mechanics.BlockEvents;
import minefantasy.mf2.mechanics.LootEvents;

/**
 * @author Anonymous Productions
 */
public class CommonProxyMF implements IGuiHandler, ISmokeHandler {

    @Override
    public Object getClientGuiElement(int ID, EntityPlayer player, World world, int x, int y, int z) {
        return null;
    }

    @Override
    public Object getServerGuiElement(int ID, EntityPlayer player, World world, int x, int y, int z) {
        if (ID == 1 && x == 1) {
            ItemStack weapon = ContainerReload.weaponFor(player, y);
            return weapon == null ? null : new ContainerReload(player.inventory, weapon);
        } else if (ID == 0) {
            TileEntity tile = world.getTileEntity(x, y, z);
            if (tile == null) {
                return null;
            }

            if (tile instanceof TileEntityAnvilMF) {
                return new ContainerAnvilMF(player.inventory, (TileEntityAnvilMF) tile);
            }
            if (tile instanceof TileEntityCarpenterMF) {
                return new ContainerCarpenterMF(player.inventory, (TileEntityCarpenterMF) tile);
            }
            if (tile instanceof TileEntityKitchenBench) {
                return new ContainerKitchenBench(player.inventory, (TileEntityKitchenBench) tile);
            }
            if (tile instanceof TileEntityBombBench) {
                return new ContainerBombBench(player.inventory, (TileEntityBombBench) tile);
            }
            if (tile instanceof TileEntityBlastFH) {
                return new ContainerBlastHeater(player.inventory, (TileEntityBlastFH) tile);
            }
            if (tile instanceof TileEntityBlastFC) {
                return new ContainerBlastChamber(player.inventory, (TileEntityBlastFC) tile);
            }
            if (tile instanceof TileEntityCrucible) {
                return new ContainerCrucible(player.inventory, (TileEntityCrucible) tile);
            }
            if (tile instanceof TileEntityForge) {
                return new ContainerForge(player.inventory, (TileEntityForge) tile);
            }
            if (tile instanceof TileEntityResearch) {
                return new ContainerResearch(player.inventory, (TileEntityResearch) tile);
            }
            if (tile instanceof TileEntityBloomery) {
                return new ContainerBloomery(player.inventory, (TileEntityBloomery) tile);
            }
            if (tile instanceof TileEntityCrossbowBench) {
                return new ContainerCrossbowBench(player.inventory, (TileEntityCrossbowBench) tile);
            }
            if (tile instanceof TileEntityQuern) {
                return new ContainerQuern(player.inventory, (TileEntityQuern) tile);
            }
            if (tile instanceof TileEntityBigFurnace) {
                return new ContainerBigFurnace(player, (TileEntityBigFurnace) tile);
            }
        }
        return null;
    }

    public World getClientWorld() {
        return null;
    }

    public void registerMain() {
        AmmoMechanicsMF.addHandler(new ArrowFireFlint());
        AmmoMechanicsMF.addHandler(new ArrowFirerMF());
        registerTileEntities();
        SmokeMechanics.handler = this;
        if (Loader.isModLoaded("MineTweaker3") && ConfigIntegration.mtIntegration) {
            MTCompat.loadTweakers();
        }
    }

    protected void registerTileEntities() {
        GameRegistry.registerTileEntity(TileEntityAnvilMF.class, "MF_Anvil");
        GameRegistry.registerTileEntity(TileEntityCarpenterMF.class, "MF_CarpenterBench");
        GameRegistry.registerTileEntity(TileEntityKitchenBench.class, "MF_KitchenBench");
        GameRegistry.registerTileEntity(TileEntityBombBench.class, "MF_BombBench");
        GameRegistry.registerTileEntity(TileEntityCrossbowBench.class, "MF_CrossbowBench");
        GameRegistry.registerTileEntity(TileEntityBlastFC.class, "MF_BlastChamber");
        GameRegistry.registerTileEntity(TileEntityBlastFH.class, "MF_BlastHeater");
        GameRegistry.registerTileEntity(TileEntityCrucible.class, "MF_Crucible");
        GameRegistry.registerTileEntity(TileEntityChimney.class, "MF_Chimney");
        GameRegistry.registerTileEntity(TileEntityTanningRack.class, "MF_Tanner");
        GameRegistry.registerTileEntity(TileEntityForge.class, "MF_Forge");
        GameRegistry.registerTileEntity(TileEntityBellows.class, "MF_Bellows");
        GameRegistry.registerTileEntity(TileEntityResearch.class, "MF_Research");
        GameRegistry.registerTileEntity(TileEntityTrough.class, "MF_Trough");
        GameRegistry.registerTileEntity(TileEntityBombPress.class, "MF_BombPress");
        GameRegistry.registerTileEntity(TileEntityBloomery.class, "MF_Bloomery");
        GameRegistry.registerTileEntity(TileEntityQuern.class, "MF_Quern");
        GameRegistry.registerTileEntity(TileEntityFirepit.class, "MF_Firepit");
        GameRegistry.registerTileEntity(TileEntityRoast.class, "MF_SpitRoast");
        GameRegistry.registerTileEntity(TileEntityBigFurnace.class, "MF_BigFurnace");
        GameRegistry.registerTileEntity(TileEntityRack.class, "MF_Rack");
        GameRegistry.registerTileEntity(TileEntityAmmoBox.class, "MF_AmmoBox");
        GameRegistry.registerTileEntity(TileEntityWorldGenMarker.class, "MF_WorldGenFlag");
        GameRegistry.registerTileEntity(TileEntityComponent.class, "MF_ComponentTile");
        GameRegistry.registerTileEntity(TileEntityRoad.class, "MF_Road");
    }

    public void preInit() {}

    public void registerTickHandlers() {
        FMLCommonHandler.instance().bus().register(new PlayerTickHandlerMF());
        FMLCommonHandler.instance().bus().register(new StationReturns.Ticks());
        FMLCommonHandler.instance().bus().register(new HungerSystemMF());
        MinecraftForge.EVENT_BUS.register(new EventManagerMF());
        MinecraftForge.EVENT_BUS.register(new LootEvents());
        MinecraftForge.EVENT_BUS.register(new ProtectionEvents());
        MinecraftForge.EVENT_BUS.register(new BlockEvents());
        MinecraftForge.EVENT_BUS.register(new CombatMechanics());
        MinecraftForge.EVENT_BUS.register(new Parrying());
        MinecraftForge.EVENT_BUS.register(new Dodging());
        MinecraftForge.EVENT_BUS.register(new MobTactics());
        MinecraftForge.EVENT_BUS.register(new MonsterUpgrader());
        MinecraftForge.EVENT_BUS.register(new ArrowHandlerMF());
        MinecraftForge.EVENT_BUS.register(new HeavyHarvest());
    }

    public EntityPlayer getClientPlayer() {
        return null;
    }

    /** Draws a blast the server reported; only the client proxy draws anything. */
    public void showBlast(World world, double x, double y, double z, float radius, int filling, boolean upward,
            int fragments, float fragmentRange, long seed) {}

    /** Whether the local client player is in the given gametype; only the client proxy can know. */
    public boolean clientIsInGameType(WorldSettings.GameType type) {
        return false;
    }

    @Override
    public void spawnSmoke(World world, double x, double y, double z, int value) {
        if (world == null || world.isRemote) {
            return;
        }

        final Random random = world.rand;
        final int count = Math.min(Math.max(value, 0), 64);
        final float sprayRange = 0.005F;
        final float halfRange = sprayRange / 2F;
        final float height = 0.001F;

        for (int a = 0; a < count; a++) {
            float sprayX = (random.nextFloat() * sprayRange) - halfRange;
            float sprayZ = (random.nextFloat() * sprayRange) - halfRange;
            if (random.nextInt(2) == 0) {
                EntitySmoke smoke = new EntitySmoke(world, x, y - 0.5D, z, sprayX, height, sprayZ);
                world.spawnEntityInWorld(smoke);
            }
        }
    }

    public void postInit() {
        CustomStone.init();
        EntityListMF.register();
    }

}
