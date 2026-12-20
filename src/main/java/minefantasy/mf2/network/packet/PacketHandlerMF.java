package minefantasy.mf2.network.packet;

import java.util.Hashtable;
import java.util.Map;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.network.NetHandlerPlayServer;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.network.FMLEventChannel;
import cpw.mods.fml.common.network.FMLNetworkEvent;
import cpw.mods.fml.common.network.NetworkRegistry;
import cpw.mods.fml.common.network.internal.FMLProxyPacket;
import io.netty.buffer.ByteBuf;
import minefantasy.mf2.MineFantasyII;
import minefantasy.mf2.api.helpers.PlayerModeHelper;
import minefantasy.mf2.util.MFLogUtil;

public class PacketHandlerMF {

    private static final long PACKET_ERROR_LOG_INTERVAL_MS = 5000L;

    public Map<String, PacketMF> packetList = new Hashtable<String, PacketMF>();
    public Map<String, FMLEventChannel> channels = new Hashtable<String, FMLEventChannel>();

    public PacketHandlerMF() {
        packetList.put(StaminaPacket.packetName, new StaminaPacket());
        packetList.put(ParryPacket.packetName, new ParryPacket());
        packetList.put(HitSoundPacket.packetName, new HitSoundPacket());
        packetList.put(StationStatePacket.packetName, new StationStatePacket());
        packetList.put(KnowledgePacket.packetName, new KnowledgePacket());
        packetList.put(ResearchRequest.packetName, new ResearchRequest());
        packetList.put(SkillPacket.packetName, new SkillPacket());
        packetList.put(LevelupPacket.packetName, new LevelupPacket());
        packetList.put(DodgeCommand.packetName, new DodgeCommand());
        packetList.put(RackCommand.packetName, new RackCommand());
        packetList.put(CogworkControlPacket.packetName, new CogworkControlPacket());
        packetList.put(ExtendedReachPacket.packetName, new ExtendedReachPacket());
        packetList.put(BlastPacket.packetName, new BlastPacket());
    }

    @SubscribeEvent
    public void onServerPacket(FMLNetworkEvent.ServerCustomPacketEvent event) {
        PacketMF handler = packetList.get(event.packet.channel());
        if (handler == null) {
            return;
        }
        dispatchServerbound(handler, event.packet.payload(), ((NetHandlerPlayServer) event.handler).playerEntity);
    }

    /**
     * The single entry for serverbound packets: every one of them is an action request, and a spectator may only watch.
     * Et Futurum lets spectators open inventories to look in, and drops their clicks on slots itself; requests through
     * here change nothing.
     */
    public void dispatchServerbound(PacketMF handler, ByteBuf payload, EntityPlayerMP player) {
        if (PlayerModeHelper.isSpectator(player)) {
            return;
        }
        try {
            handler.process(payload, player);
        } catch (Throwable t) {
            logPacketError(handler.getChannel(), "SERVERBOUND", player, t);
        }
    }

    @SubscribeEvent
    public void onClientPacket(FMLNetworkEvent.ClientCustomPacketEvent event) {
        PacketMF handler = packetList.get(event.packet.channel());
        if (handler == null) {
            return;
        }
        try {
            handler.process(event.packet.payload(), MineFantasyII.proxy.getClientPlayer());
        } catch (Throwable t) {
            logPacketError(event.packet.channel(), "CLIENTBOUND", MineFantasyII.proxy.getClientPlayer(), t);
        }
    }

    private void logPacketError(String channel, String side, EntityPlayer player, Throwable t) {
        String playerInfo = "null";
        if (player != null) {
            playerInfo = player.getCommandSenderName() + "[" + player.getEntityId() + "]";
        }
        String key = side + "|" + channel + "|" + t.getClass().getName();
        MFLogUtil.errorThrottled(
                "packet|" + key,
                PACKET_ERROR_LOG_INTERVAL_MS,
                t,
                "Packet handling failed: channel={}, side={}, player={}",
                channel,
                side,
                playerInfo);
    }

    public void sendPacketToPlayer(FMLProxyPacket packet, EntityPlayerMP player) {
        // A stand-in player can have a play handler without a Netty channel. FML dereferences both.
        NetHandlerPlayServer handler = player.playerNetServerHandler;
        if (handler == null || handler.netManager == null || !handler.netManager.isChannelOpen()) return;
        channels.get(packet.channel()).sendTo(packet, player);
    }

    public void sendPacketToServer(FMLProxyPacket packet) {
        channels.get(packet.channel()).sendToServer(packet);
    }

    public void sendPacketAround(Entity entity, double range, FMLProxyPacket packet) {
        channels.get(packet.channel()).sendToAllAround(
                packet,
                new NetworkRegistry.TargetPoint(entity.dimension, entity.posX, entity.posY, entity.posZ, range));
    }

    public void sendPacketToAll(FMLProxyPacket packet) {
        channels.get(packet.channel()).sendToAll(packet);
    }
}
