package riichi.mahjong;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

final class Wire {
    static final int CLOSE=0, JOIN=1, LEAVE=2, START=3, PLAY=4, SAVE=5, RESET=6, REORDER=7, PREF=8, ARM=9;
    static final int DISCARD_SOUND_PREF=2, TSUMOGIRI_COLOR_PREF=3;
    static final int EXPORT_RECORD_FLAG=1<<5; // Bits 2–4 are the existing bot difficulty.
    static Consumer<View> render=p->{};
    static Consumer<Cue> audio=p->{};
    static void register(RegisterPayloadHandlersEvent ev){
        var reg=ev.registrar("14");
        reg.playToClient(View.TYPE,View.CODEC,(p,c)->render.accept(p));
        reg.playToClient(Cue.TYPE,Cue.CODEC,(p,c)->audio.accept(p));
        reg.playToServer(Request.TYPE,Request.CODEC,(p,c)->{if(c.player() instanceof ServerPlayer player&&player.serverLevel().hasChunkAt(p.pos())&&player.distanceToSqr(p.pos().getX()+.5,p.pos().getY()+.5,p.pos().getZ()+.5)<=64&&player.serverLevel().getBlockEntity(p.pos()) instanceof TableEntity table)table.request(player,p);});
    }
    record Cue(BlockPos pos,String dimension,String key) implements CustomPacketPayload {
        static final Type<Cue> TYPE=new Type<>(Mahjong.id("table_cue"));
        static final StreamCodec<RegistryFriendlyByteBuf,Cue> CODEC=StreamCodec.of(
            (b,p)->{b.writeBlockPos(p.pos);b.writeUtf(p.dimension,256);b.writeUtf(p.key,16);},
            b->new Cue(b.readBlockPos(),b.readUtf(256),b.readUtf(16)));
        public Type<Cue> type(){return TYPE;}
    }
    record View(CompoundTag data) implements CustomPacketPayload {
        static final Type<View> TYPE=new Type<>(Mahjong.id("view"));
        static final StreamCodec<RegistryFriendlyByteBuf,View> CODEC=StreamCodec.of((b,p)->b.writeNbt(p.data),b->new View(b.readNbt()));
        public Type<View> type(){return TYPE;}
    }
    record Request(BlockPos pos,long token,long revision,int op,int arg,int players,int match,int reds,int min,int points,int seconds,int flags) implements CustomPacketPayload {
        static final Type<Request> TYPE=new Type<>(Mahjong.id("request"));
        static final StreamCodec<RegistryFriendlyByteBuf,Request> CODEC=StreamCodec.of((b,p)->{b.writeBlockPos(p.pos);b.writeLong(p.token);b.writeLong(p.revision);b.writeVarInt(p.op);b.writeVarInt(p.arg);b.writeVarInt(p.players);b.writeVarInt(p.match);b.writeVarInt(p.reds);b.writeVarInt(p.min);b.writeVarInt(p.points);b.writeVarInt(p.seconds);b.writeVarInt(p.flags);},b->new Request(b.readBlockPos(),b.readLong(),b.readLong(),b.readVarInt(),b.readVarInt(),b.readVarInt(),b.readVarInt(),b.readVarInt(),b.readVarInt(),b.readVarInt(),b.readVarInt(),b.readVarInt()));
        public Type<Request> type(){return TYPE;}
    }
}
