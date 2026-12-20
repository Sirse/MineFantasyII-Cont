package minefantasy.mf2.network.packet;

import net.minecraft.entity.player.EntityPlayer;

import io.netty.buffer.ByteBuf;
import minefantasy.mf2.api.knowledge.InformationBase;
import minefantasy.mf2.api.knowledge.InformationList;
import minefantasy.mf2.api.knowledge.ResearchLogic;

public class KnowledgePacket extends PacketMF {

    public static final String packetName = "MF2_KnowledgeSync";
    private EntityPlayer user;

    public KnowledgePacket(EntityPlayer user) {
        this.user = user;
    }

    public KnowledgePacket() {}

    @Override
    public void process(ByteBuf packet, EntityPlayer player) {
        if (isServer(player)) {
            return;
        }
        apply(packet, player);
    }

    /**
     * Makes the player's research what the server sent, locking what it no longer has too. The whole packet is read
     * before anything changes, so a short one changes nothing.
     */
    static void apply(ByteBuf packet, EntityPlayer player) {
        int size = InformationList.knowledgeList.size();
        // Older servers only sent the five-byte progress records.
        int bytes = packet.readableBytes();
        if (bytes != size * 5 && bytes != size * 6) return;
        boolean[] unlocked = new boolean[size];
        int[] counts = new int[size];
        for (int i = 0; i < size; i++) {
            int flag = packet.readUnsignedByte();
            if (flag > 1) return;
            unlocked[i] = flag == 1;
            counts[i] = packet.readInt();
            if (counts[i] < 0) return;
        }
        byte[] disabled = new byte[packet.readableBytes()];
        packet.readBytes(disabled);
        for (byte flag : disabled) {
            if (flag != 0 && flag != 1) return;
        }
        player.getEntityData().setByteArray(ResearchLogic.DISABLED, disabled);
        for (int i = 0; i < size; i++) {
            InformationBase base = InformationList.knowledgeList.get(i);
            ResearchLogic.setArtefactCount(base.getUnlocalisedName(), player, counts[i]);
            ResearchLogic.setUnlocked(player, base, unlocked[i]);
        }
    }

    @Override
    public String getChannel() {
        return packetName;
    }

    @Override
    public void write(ByteBuf packet) {
        int size = InformationList.knowledgeList.size();

        for (int a = 0; a < size; a++) {
            InformationBase base = InformationList.knowledgeList.get(a);
            packet.writeBoolean(ResearchLogic.hasInfoUnlocked(user, base));
            packet.writeInt(ResearchLogic.getArtefactCount(base.getUnlocalisedName(), user));
        }
        for (InformationBase base : InformationList.knowledgeList) {
            packet.writeBoolean(!base.isEnabled(user));
        }
    }
}
