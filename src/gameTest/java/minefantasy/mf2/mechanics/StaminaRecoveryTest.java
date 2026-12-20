package minefantasy.mf2.mechanics;

import static minefantasy.mf2.gametest.Assert.*;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.network.NetworkManager;
import net.minecraft.server.MinecraftServer;

import com.gtnewhorizons.horizonqa.api.GameTestHelper;
import com.gtnewhorizons.horizonqa.api.annotation.GameTest;
import com.gtnewhorizons.horizonqa.api.annotation.GameTestHolder;

import cpw.mods.fml.common.network.internal.FMLProxyPacket;
import io.netty.buffer.Unpooled;
import io.netty.channel.embedded.EmbeddedChannel;
import minefantasy.mf2.MineFantasyII;
import minefantasy.mf2.api.stamina.StaminaBar;
import minefantasy.mf2.config.ConfigStamina;
import minefantasy.mf2.gametest.Players;
import minefantasy.mf2.network.packet.StaminaPacket;

/** Stamina run down to nothing comes back once the player rests: it does not stay down or keep falling (#13). */
@GameTestHolder("minefantasy2")
public class StaminaRecoveryTest {

    private StaminaRecoveryTest() {}

    @GameTest
    public static void staminaPacketsOnlyReachOpenConnections(GameTestHelper helper) {
        EntityPlayerMP player = Players.connected(helper, "Offline", null);
        int[] lookups = { 0 };
        FMLProxyPacket packet = new FMLProxyPacket(Unpooled.buffer(16).writeZero(16), StaminaPacket.packetName) {

            @Override
            public String channel() {
                lookups[0]++;
                return super.channel();
            }
        };
        MineFantasyII.packetHandler.sendPacketToPlayer(packet, player);
        assertEquals(0, lookups[0]);
        NetworkManager manager = new NetworkManager(false);
        EmbeddedChannel channel = new EmbeddedChannel(manager);
        try {
            new NetHandlerPlayServer(MinecraftServer.getServer(), manager, player);
            MineFantasyII.packetHandler.sendPacketToPlayer(packet, player);
            assertTrue(lookups[0] > 0);
        } finally {
            channel.finish();
        }
        int sent = lookups[0];
        MineFantasyII.packetHandler.sendPacketToPlayer(packet, player);
        assertEquals(sent, lookups[0]);
        helper.succeed();
    }

    @GameTest
    public static void spentStaminaComesBackAtRest(GameTestHelper helper) {
        EntityPlayerMP player = Players.connected(helper, "Tired", null);
        player.setSprinting(false);
        StaminaBar.setStaminaValue(player, 0F);
        // Spent on an action: the pause before it comes back
        StaminaBar.setIdleTime(player, 60F);
        float max = StaminaBar.getTotalMaxStamina(player);

        float last = 0F;
        int ticks = (ConfigStamina.fullRegenSeconds + 10) * 20 + 60;
        for (int tick = 0; tick < ticks; tick++) {
            StaminaMechanics.tickEntity(player);
            float now = StaminaBar.getStaminaValue(player);
            assertTrue("stamina fell at rest: " + last + " > " + now, now >= last);
            last = now;
        }
        assertEquals("stamina did not come back at rest", max, last, 0.01F);
        helper.succeed();
    }
}
