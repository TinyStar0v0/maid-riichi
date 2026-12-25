package riichi.mahjong;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.*;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.locale.Language;
import net.minecraft.ChatFormatting;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import riichi.mahjong.rules.SeatLayout;
import riichi.mahjong.rules.TablePresentation;
import riichi.mahjong.rules.TableFootprint;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.*;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;
import static riichi.mahjong.rules.BoardGeometry.*;

final class WorldTableClient {
    static final KeyMapping FUNCTIONS=new KeyMapping("key."+Mahjong.ID+".functions",InputConstants.Type.KEYSYM,GLFW.GLFW_KEY_M,"key.categories."+Mahjong.ID);
    static final KeyMapping HUD_LAYOUT=new KeyMapping("key."+Mahjong.ID+".hud_layout",InputConstants.Type.KEYSYM,GLFW.GLFW_KEY_H,"key.categories."+Mahjong.ID);
    private static final Map<BlockPos,Snapshot> TABLES=new HashMap<>();
    private static net.minecraft.client.multiplayer.ClientLevel lastLevel;
    private static Drag drag;
    private static BlockPos menu;
    private static boolean leftCaptured;
    record Drag(BlockPos pos,int from,int[] hand,long since) {}
    record Aimed(Snapshot snapshot,TableScene.Hit hit){}
    static final class Snapshot {
        CompoundTag d;
        TableScene built;
        String alert="";
        boolean riichi;
        int orientation=-1;
        Language language;
        long clockSample;
        void sampleClock(long now){clockSample=now;}
        int secondsLeft(long now){
            long ticks=Math.max(0,d.getInt("time")-Math.max(0,now-clockSample));return (int)((ticks+19)/20);
        }
        Snapshot(CompoundTag d){this.d=d;}
        BlockPos pos(){return BlockPos.of(d.getLong("pos"));}
        int side(){
            var player=Minecraft.getInstance().player;
            if(player==null)return 0;
            var p=pos();double x=player.getX()-p.getX()-.5,z=player.getZ()-p.getZ()-.5;
            return SeatLayout.facingSide(x,z);
        }
        TableScene scene(){
            if(Minecraft.getInstance().player==null)return null;
            int side=side();
            Language current=Language.getInstance();
            if(built==null||side!=orientation||current!=language){built=new TableScene(d,side,pos().equals(menu),riichi);orientation=side;language=current;}
            return built;
        }
        void update(CompoundTag next){
            if(!next.getString("phase").equals(d.getString("phase"))||next.getInt("turn")!=d.getInt("turn")||!next.getList("moves",Tag.TAG_COMPOUND).equals(d.getList("moves",Tag.TAG_COMPOUND)))riichi=false;
            if(next.getLong("revision")!=d.getLong("revision")||!next.getList("moves",Tag.TAG_COMPOUND).equals(d.getList("moves",Tag.TAG_COMPOUND))||next.getBoolean("autoSort")!=d.getBoolean("autoSort")||next.getBoolean("noCalls")!=d.getBoolean("noCalls")||next.getBoolean("discardSound")!=d.getBoolean("discardSound")||next.getBoolean("ready")!=d.getBoolean("ready")||next.getBoolean("maidReady")!=d.getBoolean("maidReady")||next.getBoolean("clear")!=d.getBoolean("clear")
                ||next.getBoolean("tsumogiriColor")!=d.getBoolean("tsumogiriColor")
                ||!next.getList("players",Tag.TAG_COMPOUND).equals(d.getList("players",Tag.TAG_COMPOUND)))built=null;
            d=next;
        }
    }
    private static void refresh(Minecraft mc){
        if(mc.level!=lastLevel){TableAudioClient.reset(mc);TABLES.clear();menu=null;drag=null;leftCaptured=false;lastLevel=mc.level;}
    }
    static Snapshot snapshot(BlockPos pos){return TABLES.get(pos);}
    static void receive(Wire.View payload){
        Minecraft mc=Minecraft.getInstance();refresh(mc);CompoundTag d=payload.data();
        if(d==null||mc.player==null||mc.level==null)return;
        BlockPos pos=BlockPos.of(d.getLong("pos"));long token=d.getLong("token");
        if(!mc.level.dimension().location().toString().equals(d.getString("dimension")))return;
        if(d.getBoolean("close")){
            Snapshot old=TABLES.get(pos);
            if(old!=null&&old.d.getLong("token")==token){
                TABLES.remove(pos);if(pos.equals(menu))menu=null;if(drag!=null&&pos.equals(drag.pos))drag=null;
            }
            if(mc.screen instanceof TableScreen s&&s.token()==token)s.serverClose();return;
        }
        Snapshot s=TABLES.get(pos);
        boolean subscribed=s!=null&&s.d.getLong("token")==token;
        if(subscribed){
            long prev=s.d.getLong("discardSequence"),current=d.getLong("discardSequence");
            if(TablePresentation.discardCue(true,d.getBoolean("discardSound"),prev,current)){
                mc.level.playLocalSound(pos.getX()+.5,pos.getY()+TableFootprint.TABLE_HEIGHT+.04,pos.getZ()+.5,
                    SoundEvents.DECORATED_POT_HIT,SoundSource.BLOCKS,.65f,1.28f,false);
            }
            s.update(d);
        }else{s=new Snapshot(d);TABLES.put(pos,s);}
        s.sampleClock(mc.level.getGameTime());
        if(d.getBoolean("config")){
            if(d.getBoolean("open")){drag=null;mc.setScreen(new TableScreen(d));}
            else if(mc.screen instanceof TableScreen screen&&screen.token()==token)screen.update(d);
        }
        alert(mc,s);
    }
    private static void alert(Minecraft mc,Snapshot s){
        var moves=s.d.getList("moves",Tag.TAG_COMPOUND);var names=new LinkedHashSet<String>();
        for(int i=0;i<moves.size();i++){
            String kind=moves.getCompound(i).getString("kind");
            switch(kind){case "CHI","PON","RON","TSUMO"->names.add(kind);case "OPEN_KAN","CLOSED_KAN","ADD_KAN"->names.add("KAN");default->{}}
        }
        String signature=names.isEmpty()?"":s.d.getString("phase")+":"+s.d.getInt("source")+":"+s.d.getInt("offered")+":"+String.join(",",names);
        if(!signature.isEmpty()&&!signature.equals(s.alert)){
            mc.player.playSound(SoundEvents.NOTE_BLOCK_PLING.value(),.83f,names.contains("RON")?1.55f:1.20f);
            mc.player.displayClientMessage(TableText.tr("message.action_available",String.join(" / ",names.stream().map(ClientTableText::action).toList())).withStyle(ChatFormatting.GOLD),true);
        }
        s.alert=signature;
    }
    static void tick(ClientTickEvent.Post ignored){
        Minecraft mc=Minecraft.getInstance();refresh(mc);
        if(mc.level==null||mc.player==null){TableAudioClient.update(mc,null);return;}
        TableAudioClient.update(mc,nearbyMusic(mc));
        while(HUD_LAYOUT.consumeClick())if(mc.screen==null){
            drag=null;
            mc.setScreen(new HudLayoutScreen());
        }
        if(mc.screen!=null){drag=null;while(FUNCTIONS.consumeClick()){}return;}
        var candidates=TABLES.values().iterator();while(candidates.hasNext()){
            var s=candidates.next();if(mc.player.distanceToSqr(Vec3.atCenterOf(s.pos()))>100||!mc.level.hasChunkAt(s.pos()))candidates.remove();
        }
        while(FUNCTIONS.consumeClick()){
            var focused=aim(mc);BlockPos pos=focused!=null?focused.snapshot.pos():aimedTable(mc);
            if(pos==null)pos=TABLES.keySet().stream().filter(k->mc.player.distanceToSqr(Vec3.atCenterOf(k))<=25).min(Comparator.comparingDouble(k->mc.player.distanceToSqr(Vec3.atCenterOf(k)))).orElse(null);
            if(pos==null)continue;
            BlockPos old=menu;menu=pos.equals(menu)?null:pos;
            if(old!=null&&snapshot(old)!=null)snapshot(old).built=null;
            if(snapshot(pos)!=null)snapshot(pos).built=null;
        }
    }
    private static BlockPos nearbyMusic(Minecraft mc){
        if(!mc.player.isAlive())return null;
        BlockPos result=null;double best=TableAudioFiles.RANGE_SQUARED;
        for(var s:TABLES.values()){
            String phase=s.d.getString("phase");
            if(!phase.equals("TURN")&&!phase.equals("REPLY")&&!phase.equals("RESULT"))continue;
            BlockPos pos=s.pos();double distance=mc.player.distanceToSqr(Vec3.atCenterOf(pos));
            if(distance>=best||!mc.level.hasChunkAt(pos))continue;
            var state=mc.level.getBlockState(pos);
            if(!state.is(Mahjong.TABLE.get())||state.getValue(TableBlock.PART)==0)continue;
            best=distance;result=pos;
        }
        return result;
    }
    private static BlockPos aimedTable(Minecraft mc){
        if(mc.hitResult instanceof BlockHitResult b&&b.getType()==HitResult.Type.BLOCK){
            var state=mc.level.getBlockState(b.getBlockPos());
            if(state.getBlock()==Mahjong.TABLE.get())return TableBlock.anchor(b.getBlockPos(),state);
        }
        return null;
    }
    static boolean available(Minecraft mc){return mc.screen==null&&mc.player!=null&&mc.level!=null&&mc.player.isAlive()&&mc.options.getCameraType().isFirstPerson();}
    private static V vec(Vec3 p){return new V(p.x,p.y,p.z);}
    private static V relative(Vec3 eye,BlockPos p){return new V(eye.x-p.getX()-.5,eye.y-p.getY()-TableFootprint.PLAY_HEIGHT,eye.z-p.getZ()-.5);}
    private static double reach(Minecraft mc,Vec3 eye){
        double max=mc.player.blockInteractionRange();
        if(mc.hitResult!=null&&mc.hitResult.getType()!=HitResult.Type.MISS)max=Math.min(max,eye.distanceTo(mc.hitResult.getLocation())+.015);
        return max;
    }
    static Aimed aim(Minecraft mc){
        if(!available(mc))return null;
        Vec3 eye=mc.player.getEyePosition();V dir=vec(mc.player.getViewVector(1));double best=reach(mc,eye);
        Aimed aimed=null;
        for(var s:TABLES.values()){
            var pos=s.pos();if(mc.player.distanceToSqr(Vec3.atCenterOf(pos))>64||!mc.level.hasChunkAt(pos))continue;
            var raw=mc.level.getBlockState(pos);if(raw.getBlock()!=Mahjong.TABLE.get()||raw.getValue(TableBlock.PART)==0)continue;
            var scene=s.scene();if(scene==null)continue;
            var hit=scene.pick(relative(eye,pos),dir,best);
            if(hit!=null){aimed=new Aimed(s,hit);best=hit.distance();}
        }
        return aimed;
    }
    static Snapshot activeSeat(Minecraft mc){
        return TABLES.values().stream().filter(s->s.d.getInt("self")>=0&&!s.d.getString("phase").isEmpty()&&mc.level.hasChunkAt(s.pos())
             &&mc.player.distanceToSqr(Vec3.atCenterOf(s.pos()))<=64)
             .min(Comparator.comparingDouble(s->mc.player.distanceToSqr(Vec3.atCenterOf(s.pos())))).orElse(null);
    }
    static Snapshot watchedTable(Minecraft mc,Aimed aimed){
        if(aimed!=null&&!aimed.snapshot.d.getString("phase").isEmpty())return aimed.snapshot;
        return TABLES.values().stream().filter(s->!s.d.getString("phase").isEmpty()&&mc.level.hasChunkAt(s.pos())
                &&mc.player.distanceToSqr(Vec3.atCenterOf(s.pos()))<=25)
            .min(Comparator.comparingDouble(s->mc.player.distanceToSqr(Vec3.atCenterOf(s.pos())))).orElse(null);
    }
    static TableScene.Hit renderFocus(BlockPos pos,TableScene scene){
        Minecraft mc=Minecraft.getInstance();if(!available(mc))return null;
        Vec3 eye=mc.player.getEyePosition();return scene.pick(relative(eye,pos),vec(mc.player.getViewVector(1)),reach(mc,eye));
    }
    static int dragging(BlockPos pos){return drag!=null&&pos.equals(drag.pos)&&System.nanoTime()-drag.since>=200_000_000?drag.from:-1;}
    static void mouse(InputEvent.MouseButton.Pre event){
        Minecraft mc=Minecraft.getInstance();refresh(mc);
        int button=event.getButton(),action=event.getAction();
        if(button==GLFW.GLFW_MOUSE_BUTTON_LEFT&&action==GLFW.GLFW_RELEASE&&leftCaptured){
            leftCaptured=false;var holding=drag;drag=null;event.setCanceled(true);
            var target=aim(mc);
            if(holding!=null&&target!=null&&holding.pos.equals(target.snapshot.pos())&&System.nanoTime()-holding.since>=200_000_000
                 &&Arrays.equals(holding.hand,target.snapshot.d.getIntArray("hand"))&&isRow(target.snapshot,target.hit.hand())&&target.hit.hand()!=holding.from)
                send(target.snapshot,Wire.REORDER,(holding.from<<8)|target.hit.hand());
            return;
        }
        // 潜行+空手右键牌桌：打开只读桌规页。放在 available() 之前，第三人称同样可用；
        // 规则数值本就随 view 快照同步给附近玩家，无需服务端往返，非桌主/非 OP 也能查看。
        if(button==GLFW.GLFW_MOUSE_BUTTON_RIGHT&&action==GLFW.GLFW_PRESS&&mc.screen==null&&mc.player!=null&&mc.level!=null
            &&mc.player.isShiftKeyDown()&&mc.player.getMainHandItem().isEmpty()&&mc.player.getOffhandItem().isEmpty()
            &&mc.hitResult instanceof BlockHitResult bh&&bh.getType()==HitResult.Type.BLOCK&&mc.level.hasChunkAt(bh.getBlockPos())
            &&mc.level.getBlockState(bh.getBlockPos()).is(Mahjong.TABLE.get())){
            var s=snapshot(TableBlock.anchor(bh.getBlockPos(),mc.level.getBlockState(bh.getBlockPos())));
            if(s!=null){event.setCanceled(true);mc.setScreen(new RulesScreen(s.d));return;}
        }
        if(!available(mc)||mc.player.isSpectator()||action!=GLFW.GLFW_PRESS)return;
        if(button==GLFW.GLFW_MOUSE_BUTTON_RIGHT&&(mc.player.getMainHandItem().is(Mahjong.WRENCH.get())||mc.player.getOffhandItem().is(Mahjong.WRENCH.get())))return;
        if(button==GLFW.GLFW_MOUSE_BUTTON_RIGHT&&mc.hitResult instanceof BlockHitResult block
                &&block.getType()==HitResult.Type.BLOCK&&mc.level.getBlockState(block.getBlockPos()).is(Mahjong.STOOL.get()))return;
        var target=aim(mc);if(target==null)return;
        if(button==GLFW.GLFW_MOUSE_BUTTON_LEFT&&target.hit.hand()>=0){
            event.setCanceled(true);leftCaptured=true;
            if(isRow(target.snapshot,target.hit.hand()))drag=new Drag(target.snapshot.pos(),target.hit.hand(),target.snapshot.d.getIntArray("hand"),System.nanoTime());
        }else if(button==GLFW.GLFW_MOUSE_BUTTON_RIGHT){
            if(target.hit.button()==null&&target.hit.hand()<0)return;
            event.setCanceled(true);if(drag!=null)return;
            Snapshot s=target.snapshot;var b=target.hit.button();
            if(b!=null){
                if(b.op()==Wire.ARM){s.riichi=!s.riichi;s.built=null;return;}
                send(s,b.op(),b.arg());
            }else {
                var moves=s.d.getList("moves",Tag.TAG_COMPOUND);
                for(int i=0;i<moves.size();i++){
                    var move=moves.getCompound(i);
                    if(move.getInt("index")==target.hit.hand()&&move.getString("kind").equals(s.riichi?"RIICHI":"DISCARD")){send(s,Wire.PLAY,i);return;}
                }
            }
        }
    }
    private static boolean isRow(Snapshot s,int i){return i>=0&&i<s.d.getIntArray("hand").length&&i!=s.d.getInt("draw");}
    private static void send(Snapshot s,int op,int arg){PacketDistributor.sendToServer(new Wire.Request(s.pos(),s.d.getLong("token"),s.d.getLong("revision"),op,arg,0,0,0,0,0,0,0));}
}
