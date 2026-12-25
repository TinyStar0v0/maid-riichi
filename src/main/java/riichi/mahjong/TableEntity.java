package riichi.mahjong;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.network.PacketDistributor;
import org.slf4j.Logger;
import riichi.mahjong.rules.*;

final class TableEntity extends BlockEntity {
    private record Key(ResourceKey<Level> dim,BlockPos pos) {}
    private record Viewer(long token, boolean config) {}
    private record Pref(boolean sort,boolean noCalls,boolean discardSound,boolean tsumogiriColor) {}
    private record Member(UUID id,Component name,UUID mount) {
        boolean bot(){return id==null;}
        boolean maid(){return mount!=null;}
        boolean human(){return id!=null&&mount==null;}
    }
    private static final SecureRandom RANDOM=new SecureRandom();
    private static final Gson RECORD_JSON=new GsonBuilder().disableHtmlEscaping().create();
    private static final Gson RULES_JSON=new GsonBuilder().disableHtmlEscaping().setPrettyPrinting().create();
    private static final Logger LOGGER=LogUtils.getLogger();
    private static final Map<MinecraftServer,Tables> SERVER=new WeakHashMap<>();
    private static final class Tables {
        final Map<Key,Room> rooms=new HashMap<>(); final Map<UUID,Key> seated=new HashMap<>(); final Map<UUID,Key> configuring=new HashMap<>();long token;
    }
    private static final class Room {
        final Map<Integer,Member> players=new TreeMap<>();final Map<UUID,Viewer> viewers=new HashMap<>();
        boolean isBot(int i){return players.get(i).bot();}
        boolean isMaid(int i){return players.get(i).maid();}
        int occupied(){int mask=0;for(int i:players.keySet())mask|=1<<i;return mask;}
        UUID northStarter;
        Game game; TenhouRecord record; final Map<Integer,Game.Hints> hints=new HashMap<>();long hintRevision=-1;
        Game.Hints hints(int i,List<Game.Action> actions){
            if(hintRevision!=game.revision()){hints.clear();hintRevision=game.revision();}
            return hints.computeIfAbsent(i,k->game.hints(i,actions));
        }
        long revision,seenRevision=-1,botAt,announcedRiichi;
        // Seated-human seats that pressed 下一局 during the current result window (keyed by game deadline).
        final Set<Integer> skipVotes=new HashSet<>();long skipDeadline=-1;
        int index(UUID id){for(var e:players.entrySet())if(id.equals(e.getValue().id))return e.getKey();return -1;}
    }
    private static Pref preferences(ServerPlayer p){
        CompoundTag persisted=p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        return new Pref(!persisted.contains("RiichiAutoSort")||persisted.getBoolean("RiichiAutoSort"),persisted.getBoolean("RiichiNoCalls"),
            !persisted.contains("RiichiDiscardSound")||persisted.getBoolean("RiichiDiscardSound"),
            !persisted.contains("RiichiTsumogiriColor")||persisted.getBoolean("RiichiTsumogiriColor"));
    }
    private static void preferences(ServerPlayer p,Pref pref){
        CompoundTag persisted=p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        persisted.putBoolean("RiichiAutoSort",pref.sort);persisted.putBoolean("RiichiNoCalls",pref.noCalls);
        persisted.putBoolean("RiichiDiscardSound",pref.discardSound);persisted.putBoolean("RiichiTsumogiriColor",pref.tsumogiriColor);
        p.getPersistentData().put(Player.PERSISTED_NBT_TAG,persisted);
    }
    boolean full(){return getBlockState().getValue(TableBlock.PART)!=0;}
    private RuleSet rules=RuleSet.defaults(4);
    private UUID owner;
    private boolean privacy=true, maidPractice, exportRecord;
    private BotDifficulty standalone=BotDifficulty.OFF;
    private BotDifficulty difficulty(){return BotDifficulty.effective(MaidSupport.loaded(),maidPractice,standalone);}
    TableEntity(BlockPos pos,BlockState state){super(Mahjong.TABLE_ENTITY.get(),pos,state);}
    void owner(UUID user){owner=user;setChanged();}
    private boolean manager(ServerPlayer p){return p.hasPermissions(2)||p.getUUID().equals(owner);}
    private boolean hasWrench(ServerPlayer p){return p.getMainHandItem().is(Mahjong.WRENCH.get())||p.getOffhandItem().is(Mahjong.WRENCH.get());}
    private static Tables tables(ServerLevel l){return SERVER.computeIfAbsent(l.getServer(),s->new Tables());}
    private Key key(ServerLevel l){return new Key(l.dimension(),worldPosition);}
    private boolean near(ServerPlayer p,ServerLevel l){return p.serverLevel()==l&&p.isAlive()&&p.distanceToSqr(worldPosition.getX()+.5,worldPosition.getY()+.5,worldPosition.getZ()+.5)<=TableAudioFiles.RANGE_SQUARED;}
    @Override protected void saveAdditional(CompoundTag tag,HolderLookup.Provider lookup){super.saveAdditional(tag,lookup);if(owner!=null)tag.putUUID("Owner",owner);tag.putIntArray("TableRules",settings());tag.putBoolean("HideHands",privacy);tag.putBoolean("Practice",maidPractice);tag.putInt("BotDifficulty",standalone.id);tag.putBoolean("ExportGameRecord",exportRecord);}
    @Override protected void loadAdditional(CompoundTag tag,HolderLookup.Provider lookup){
        super.loadAdditional(tag,lookup);owner=tag.hasUUID("Owner")?tag.getUUID("Owner"):null;
        privacy=!tag.contains("HideHands")||tag.getBoolean("HideHands");maidPractice=tag.getBoolean("Practice");
        standalone=tag.contains("BotDifficulty",Tag.TAG_INT)?BotDifficulty.fromId(tag.getInt("BotDifficulty")):
            maidPractice?BotDifficulty.DEBUG:BotDifficulty.OFF;
        var a=tag.getIntArray("TableRules");try{rules=a.length==6?new RuleSet(a[0],a[1],a[2],a[3],a[4],a[5]):RuleSet.defaults(4);}catch(IllegalArgumentException ignored){rules=RuleSet.defaults(4);}
        exportRecord=rules.seats()==4&&tag.getBoolean("ExportGameRecord");
    }
    private int facing(ServerPlayer p){
        return SeatLayout.facingSide(p.getX()-worldPosition.getX()-.5,p.getZ()-worldPosition.getZ()-.5);
    }
    private int[] settings(){return new int[]{rules.seats(),rules.match(),rules.reds(),rules.minimum(),rules.initial(),rules.seconds()};}
    void open(ServerPlayer p,boolean config){
        ServerLevel l=p.serverLevel();if(!near(p,l))return;
        if(!full()){message(p,"legacy_table");return;}
        if(config&&!manager(p)){message(p,"rules_permission");return;}
        Tables table=tables(l);Key k=key(l);Room r=table.rooms.computeIfAbsent(k,z->new Room());
        if(config&&r.game!=null){message(p,"rules_locked");return;}
        UUID id=p.getUUID();Viewer v=r.viewers.computeIfAbsent(id,z->new Viewer(++table.token,false));
        if(config){
            Key previous=table.configuring.put(id,k);
            if(previous!=null&&!previous.equals(k)){Room old=table.rooms.get(previous);if(old!=null){Viewer oldV=old.viewers.get(id);if(oldV!=null)old.viewers.put(id,new Viewer(oldV.token,false));}}
            v=new Viewer(v.token,true);r.viewers.put(id,v);
        }
        send(l,p,r,v,config,false);
    }
    private static void message(ServerPlayer p,String key){p.displayClientMessage(TableText.tr("message."+key),true);}
    private void close(Tables t,Key k,Room r,ServerPlayer p,Viewer v){
        UUID id=p.getUUID();r.viewers.remove(id);t.configuring.remove(id,k);
        CompoundTag d=new CompoundTag();d.putLong("pos",worldPosition.asLong());d.putString("dimension",p.serverLevel().dimension().location().toString());d.putLong("token",v.token);d.putBoolean("close",true);PacketDistributor.sendToPlayer(p,new Wire.View(d));
    }
    void request(ServerPlayer p,Wire.Request q){
        ServerLevel l=p.serverLevel();Tables t=tables(l);Key k=key(l);Room r=t.rooms.get(k);if(r==null||!full()||!near(p,l))return;
        UUID id=p.getUUID();Viewer v=r.viewers.get(id);if(v==null||v.token!=q.token())return;
        if(q.op()==Wire.CLOSE){
            if(v.config){t.configuring.remove(id,k);r.viewers.put(id,new Viewer(v.token,false));send(l,p,r,r.viewers.get(id),false,false);}return;
        }
        if(p.isSpectator())return;
        if(!v.config&&q.op()==Wire.PREF&&q.arg()==Wire.TSUMOGIRI_COLOR_PREF){
            // Personal cosmetics have no dependency on the current hand/turn revision.
            Pref pref=preferences(p);
            preferences(p,new Pref(pref.sort,pref.noCalls,pref.discardSound,!pref.tsumogiriColor));
            send(l,p,r,v,false,false);return;
        }
        if(r.game!=null&&r.game.phase()!=Game.Phase.FINAL&&l.getGameTime()>=r.game.deadline()){
            r.game.tick(l.getGameTime());changed(r,l.getGameTime());broadcast(l,t,k,r);return;
        }
        if(q.revision()!=r.revision){send(l,p,r,v,false,false);return;}
        if(v.config){
            if(q.op()!=Wire.SAVE||r.game!=null||!manager(p)||!hasWrench(p))return;
            try{
                RuleSet set=new RuleSet(q.players(),q.match(),q.reds(),q.min(),q.points(),q.seconds());
                if(set.seats()!=rules.seats()&&!r.players.isEmpty()){message(p,"seats_must_be_empty");return;}
                boolean export=set.seats()==4&&(q.flags()&Wire.EXPORT_RECORD_FLAG)!=0;
                if(export)try{RecordArchive.prepare(FMLPaths.GAMEDIR.get());}
                catch(IOException|SecurityException e){LOGGER.warn("Could not prepare the riichi game record directory",e);message(p,"record_archive_failed");return;}
                rules=set;privacy=(q.flags()&1)!=0;
                exportRecord=export;
                if(MaidSupport.loaded())maidPractice=(q.flags()&2)!=0;
                else standalone=BotDifficulty.fromId((q.flags()>>>2)&7);
                setChanged();writeRulesFile(l);message(p,"rules_saved");broadcast(l,t,k,r);send(l,p,r,v,false,true);
            }catch(IllegalArgumentException ignored){message(p,"rules_invalid");}
            return;
        }
        int i=r.index(id);
        switch(q.op()){
            case Wire.JOIN -> {
                if(r.game!=null||i>=0||r.players.size()>=rules.seats())return;
                int slot=SeatLayout.joinSlot(p.getX()-worldPosition.getX()-.5,p.getZ()-worldPosition.getZ()-.5,rules.seats(),r.occupied());
                if(slot<0)return;
                if(t.seated.putIfAbsent(id,k)!=null){message(p,"already_seated");return;}
                r.players.put(slot,new Member(id,Component.literal(p.getGameProfile().getName()),null));
            }
            case Wire.LEAVE -> {if(i<0||r.game!=null)return;r.players.remove(i);t.seated.remove(id,k);}
            case Wire.START -> {
                TableLobby.Start start=readiness(l,r).start(i>=0,facing(p));
                if(start==TableLobby.Start.NONE){send(l,p,r,v,false,false);return;}
                r.northStarter=start==TableLobby.Start.NORTH_VIEWER?id:null;
                if(difficulty().fillsSeats()&&start==TableLobby.Start.SEATED)for(int j=0;j<rules.seats();j++)r.players.putIfAbsent(j,new Member(null,Component.empty(),null));
                List<String> names=new ArrayList<>(4);
                if(exportRecord&&rules.seats()==4)for(int j=0;j<4;j++){
                    var member=r.players.get(j);names.add(member.bot()?"AI "+(j+1):member.name.getString());
                }
                r.record=names.isEmpty()?null:new TenhouRecord(rules,names);
                r.game=new Game(rules,RANDOM,l.getGameTime(),r.record);r.announcedRiichi=0;r.hints.clear();r.hintRevision=-1;
                for(int j=0;j<r.players.size();j++)if(r.players.get(j).human()){
                    ServerPlayer participant=l.getServer().getPlayerList().getPlayer(r.players.get(j).id);
                    Pref pref=preferences(participant);r.game.preferences(j,pref.sort,pref.noCalls,l.getGameTime());
                }
                changed(r,l.getGameTime());
            }
            case Wire.PLAY -> {
                if(i<0||r.game==null)return;var list=r.game.actions(i);Game.Phase before=r.game.phase();
                if(q.arg()<0||q.arg()>=list.size())return;
                var chosen=list.get(q.arg());
                // With more than one real player, 下一局 is a vote: it only skips once every human seat has pressed it.
                if(before==Game.Phase.RESULT&&chosen.move()==Game.Move.NEXT&&!humanSkip(r,i)){broadcast(l,t,k,r);return;}
                if(!r.game.act(i,chosen,r.game.revision(),l.getGameTime()))return;
                changed(r,l.getGameTime());
                // Other seats’ offered actions stay unchanged until the response window resolves.
                if(before==Game.Phase.REPLY&&r.game.phase()==Game.Phase.REPLY){updateViewers(l,t,k,r);return;}
            }
            case Wire.REORDER -> {
                if(i<0||r.game==null||q.arg()<0||q.arg()>0x0d0d||!r.game.reorder(i,q.arg()>>>8,q.arg()&255))return;
                r.seenRevision=r.game.revision();
            }
            case Wire.PREF -> {
                Pref pref=preferences(p);
                if(q.arg()==Wire.DISCARD_SOUND_PREF){
                    preferences(p,new Pref(pref.sort,pref.noCalls,!pref.discardSound,pref.tsumogiriColor));
                    send(l,p,r,v,false,false);return;
                }
                if(q.arg()==0)pref=new Pref(!pref.sort,pref.noCalls,pref.discardSound,pref.tsumogiriColor);
                else if(q.arg()==1)pref=new Pref(pref.sort,!pref.noCalls,pref.discardSound,pref.tsumogiriColor);else return;
                preferences(p,pref);
                if(i>=0&&r.game!=null){r.game.preferences(i,pref.sort,pref.noCalls,l.getGameTime());changed(r,l.getGameTime());}
            }
            case Wire.RESET -> {
                if(!canClear(p,r,i))return;
                clearSeats(l,t,k,r);r.game=null;r.record=null;
            }
            default -> {return;}
        }
        broadcast(l,t,k,r);
    }
    private boolean canClear(ServerPlayer p,Room r,int i){
        return !p.isSpectator()&&r.game!=null&&r.game.phase()==Game.Phase.FINAL
            &&(i>=0||manager(p)||p.getUUID().equals(r.northStarter));
    }
    // ---- Per-table local rule files (config/maid_riichi/tables/<world>/<dim>_<x>_<y>_<z>.json) ----
    private transient boolean rulesFileOk;
    /** Save-folder name; keeps two singleplayer worlds with identical coordinates apart. */
    private String levelFolder(ServerLevel l){
        try{return l.getServer().getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString();}
        catch(RuntimeException e){return "unknown";}
    }
    private Path rulesFile(ServerLevel l){
        String dim=l.dimension().location().toString().replace(':','_').replace('/','_');
        return FMLPaths.GAMEDIR.get().resolve("config").resolve("maid_riichi").resolve("tables").resolve(levelFolder(l))
            .resolve(dim+"_"+worldPosition.getX()+"_"+worldPosition.getY()+"_"+worldPosition.getZ()+".json");
    }
    private void writeRulesFile(ServerLevel l){
        try{
            Path f=rulesFile(l);
            Files.createDirectories(f.getParent());
            JsonObject json=new JsonObject();
            json.addProperty("world",levelFolder(l));
            json.addProperty("dimension",l.dimension().location().toString());
            JsonArray at=new JsonArray();at.add(worldPosition.getX());at.add(worldPosition.getY());at.add(worldPosition.getZ());
            json.add("pos",at);
            json.addProperty("players",rules.seats());json.addProperty("match",rules.match());
            json.addProperty("redFives",rules.reds());json.addProperty("minimumHan",rules.minimum());
            json.addProperty("initialPoints",rules.initial());json.addProperty("thinkSeconds",rules.seconds());
            json.addProperty("hideHands",privacy);json.addProperty("botDifficulty",difficulty().key);
            json.addProperty("savedAt",Instant.now().toString());
            Files.writeString(f,RULES_JSON.toJson(json)+System.lineSeparator(),StandardCharsets.UTF_8);
            rulesFileOk=true;
        }catch(IOException|SecurityException e){LOGGER.warn("Could not write the maid_riichi table rules file",e);}
    }
    private void deleteRulesFile(ServerLevel l){
        try{Files.deleteIfExists(rulesFile(l));}
        catch(IOException|SecurityException e){LOGGER.warn("Could not delete the maid_riichi table rules file",e);}
        rulesFileOk=false;
    }
    private static int humanSeats(Room r){int n=0;for(var m:r.players.values())if(m!=null&&m.human())n++;return n;}
    /** True when the result screen may advance: single real players skip at once, otherwise all humans must vote. */
    private boolean humanSkip(Room r,int seat){
        long key=r.game.deadline();
        if(r.skipDeadline!=key){r.skipDeadline=key;r.skipVotes.clear();}
        if(humanSeats(r)<=1){r.skipVotes.clear();return true;}
        r.skipVotes.add(seat); // Pressing again is a no-op; the vote only counts once.
        return r.skipVotes.size()>=humanSeats(r);
    }
    void forceEnd(ServerPlayer p){
        ServerLevel l=p.serverLevel();
        if(p.isSpectator()||!full()||!near(p,l)||!p.isShiftKeyDown()||!hasWrench(p))return;
        Tables t=SERVER.get(l.getServer());Key k=key(l);Room r=t==null?null:t.rooms.get(k);
        if(!manager(p)&&!(r!=null&&(p.getUUID().equals(r.northStarter)||difficulty()==BotDifficulty.DEBUG&&r.index(p.getUUID())>=0))){message(p,"end_permission");return;}
        if(r==null||r.game==null){message(p,"no_match_to_end");return;}
        clearSeats(l,t,k,r);r.game=null;r.record=null;broadcast(l,t,k,r);message(p,"match_ended");
    }
    private boolean northStarterPresent(ServerLevel l,Room r){
        if(r.northStarter==null)return false;
        ServerPlayer p=l.getServer().getPlayerList().getPlayer(r.northStarter);
        return p!=null&&!p.isSpectator()&&near(p,l);
    }
    private boolean onlineNear(ServerLevel l,Member m){
        if(m.bot())return true;
        if(m.maid())return MaidSupport.hasRider(l,m.mount,m.id);
        ServerPlayer p=l.getServer().getPlayerList().getPlayer(m.id);
        return p!=null&&!p.isSpectator()&&near(p,l);
    }
    boolean canSeatMaid(ServerLevel l,BlockPos stool,UUID id){
        if(!full()||stool.getY()!=worldPosition.getY())return false;
        int i=SeatLayout.seat(stool.getX()-worldPosition.getX(),stool.getZ()-worldPosition.getZ(),rules.seats());
        if(i<0)return false;
        Tables t=SERVER.get(l.getServer());if(t==null)return true;
        Room r=t.rooms.get(key(l));
        return !t.seated.containsKey(id)&&(r==null||r.game==null&&!r.players.containsKey(i));
    }
    boolean seatMaid(ServerLevel l,BlockPos stool,UUID id,Component name,UUID mount){
        if(!canSeatMaid(l,stool,id))return false;
        Tables t=tables(l);Key k=key(l);Room r=t.rooms.computeIfAbsent(k,z->new Room());
        int i=SeatLayout.seat(stool.getX()-worldPosition.getX(),stool.getZ()-worldPosition.getZ(),rules.seats());
        t.seated.put(id,k);r.players.put(i,new Member(id,name.copy(),mount));broadcast(l,t,k,r);return true;
    }
    boolean ownsMaidSeat(ServerLevel l,UUID maid,UUID mount){
        Tables t=SERVER.get(l.getServer());Room r=t==null?null:t.rooms.get(key(l));
        if(r==null)return false;
        Member m=r.players.get(r.index(maid));return m!=null&&mount.equals(m.mount);
    }
    boolean holdsMaidDuringMatch(ServerLevel l,UUID maid,UUID mount){
        Tables t=SERVER.get(l.getServer());Room r=t==null?null:t.rooms.get(key(l));
        return r!=null&&r.game!=null&&r.game.phase()!=Game.Phase.FINAL&&ownsMaidSeat(l,maid,mount);
    }
    void maidLeft(ServerLevel l,UUID mount){
        Tables t=SERVER.get(l.getServer());Key k=key(l);Room r=t==null?null:t.rooms.get(k);
        if(r==null||r.game!=null)return; // Do not replace or reassign dealt hands mid-match.
        for(var it=r.players.values().iterator();it.hasNext();){
            Member m=it.next();if(!mount.equals(m.mount))continue;
            it.remove();t.seated.remove(m.id,k);broadcast(l,t,k,r);return;
        }
    }
    private void clearSeats(ServerLevel l,Tables t,Key k,Room r){
        for(var m:List.copyOf(r.players.values())){
            if(m.id!=null)t.seated.remove(m.id,k);
            if(m.maid())MaidSupport.releaseMount(l,m.mount);
        }
        r.players.clear();r.northStarter=null;
    }
    private TableLobby.Readiness readiness(ServerLevel l,Room r){
        int humans=0,maids=0;
        boolean allPresent=r.game==null;
        if(allPresent)for(Member member:r.players.values()){
            if(member.human())humans++;
            if(member.maid())maids++;
            allPresent&=onlineNear(l,member);
        }
        return TableLobby.assess(rules.seats(),difficulty().fillsSeats(),r.players.size(),humans,maids,allPresent);
    }
    private static void changed(Room r,long now){r.seenRevision=r.game.revision();r.botAt=now+12;}
    void tick(ServerLevel l){
        if(!full())return;
        long time=l.getGameTime();
        // Guarantee a rules file exists for tables placed before this feature (and after file loss).
        if(!rulesFileOk&&time%200==0)writeRulesFile(l);
        Key k=key(l);Tables t=SERVER.get(l.getServer());Room r=t==null?null:t.rooms.get(k);
        if(time%10==0){
            var nearby=l.getPlayers(p->near(p,l));
            if(!nearby.isEmpty()){
                if(t==null)t=tables(l);if(r==null)r=t.rooms.computeIfAbsent(k,z->new Room());
                for(ServerPlayer p:nearby)if(!r.viewers.containsKey(p.getUUID())){
                    Viewer v=new Viewer(++t.token,false);r.viewers.put(p.getUUID(),v);send(l,p,r,v,false,false);
                }
            }
        }
        if(r==null)return;
        if(r.game!=null){
            var before=r.game.phase();
            if(time>=r.botAt&&time<r.game.deadline()&&(r.game.maidStep(r::isMaid,time)||r.game.botStep(r::isBot,difficulty(),time))){
                changed(r,time);
                if(before==Game.Phase.REPLY&&r.game.phase()==Game.Phase.REPLY)updateViewers(l,t,k,r);else broadcast(l,t,k,r);
                return;
            }
            r.game.tick(time);if(r.seenRevision!=r.game.revision()){changed(r,time);broadcast(l,t,k,r);return;}
        }
        if(time%10!=0)return;
        if(r.game==null){
            boolean changed=false;
            for(var it=r.players.values().iterator();it.hasNext();){var m=it.next();if(!onlineNear(l,m)){it.remove();t.seated.remove(m.id,k);changed=true;}}
            if(changed)r.revision++;
        }
        if(r.game!=null&&r.game.phase()==Game.Phase.FINAL&&time>=r.game.deadline()+20*60L&&!northStarterPresent(l,r)&&r.players.values().stream().noneMatch(m->m.human()&&onlineNear(l,m))){clearSeats(l,t,k,r);r.game=null;r.record=null;r.revision++;}
        updateViewers(l,t,k,r);
        if(r.game==null&&r.players.isEmpty()&&r.viewers.isEmpty())t.rooms.remove(k);
    }
    void remove(ServerLevel l){deleteRulesFile(l);Tables t=SERVER.get(l.getServer());if(t==null)return;Key k=key(l);Room r=t.rooms.remove(k);if(r==null)return;
        clearSeats(l,t,k,r);for(var e:List.copyOf(r.viewers.entrySet())){var p=l.getServer().getPlayerList().getPlayer(e.getKey());if(p!=null)close(t,k,r,p,e.getValue());else t.configuring.remove(e.getKey(),k);}
    }
    private void broadcast(ServerLevel l,Tables t,Key k,Room r){r.revision++;updateViewers(l,t,k,r);}
    private void updateViewers(ServerLevel l,Tables t,Key k,Room r){
        if(r.record!=null&&r.game!=null&&r.game.phase()==Game.Phase.FINAL){
            var record=r.record;r.record=null; // Terminal transition only; nobody can export an active match.
            Instant ended=Instant.now();
            try{RecordArchive.write(FMLPaths.GAMEDIR.get(),ended,RECORD_JSON.toJson(record.document(r.game,ended))+"\n");}
            catch(IOException|RuntimeException e){
                LOGGER.warn("Could not finish archiving the riichi game record",e);
                for(ServerPlayer p:l.getPlayers(p->near(p,l)))message(p,"record_archive_failed");
            }
        }
        Game.RiichiNotice notice=r.game==null?null:r.game.riichiNotice();
        if(notice!=null&&notice.sequence()>r.announcedRiichi){
            r.announcedRiichi=notice.sequence();
            var message=TableText.tr(notice.doubleRiichi()?"message.double_riichi_declared":"message.riichi_declared",namedSeat(r,notice.wind()))
                .withStyle(net.minecraft.ChatFormatting.GOLD);
            var cue=voiceCue(l,TableVoice.declaration(notice.doubleRiichi()));
            for(ServerPlayer player:l.getPlayers(p->near(p,l))){
                player.sendSystemMessage(message);
                PacketDistributor.sendToPlayer(player,cue);
            }
        }
        if(r.game!=null)announceTableActions(l,r,r.game.drainTableNotices());
        for(var e:List.copyOf(r.viewers.entrySet())){
            var p=l.getServer().getPlayerList().getPlayer(e.getKey());var v=e.getValue();
            if(p==null){r.viewers.remove(e.getKey());t.configuring.remove(e.getKey(),k);}
            else if(!near(p,l)){close(t,k,r,p,v);}
            else send(l,p,r,v,false,false);
        }
    }
    private Component namedSeat(Room room,int wind){
        int index=TablePresentation.seatForWind(wind,room.game.dealer(),rules.seats());
        var member=room.players.get(index);
        Component name=member==null?null:member.bot()?TableText.tr(difficulty()==BotDifficulty.DEBUG?"lobby.practice_bot":"lobby.bot",index+1):
            member.maid()?TableText.tr("lobby.maid",member.name):member.name;
        return TableText.namedSeat(wind,name);
    }
    private void announceTableActions(ServerLevel l,Room room,List<Game.TableNotice> events){
        if(events.isEmpty())return;
        var nearby=l.getPlayers(p->near(p,l));
        var played=EnumSet.noneOf(TableVoice.class); // Multiple simultaneous ron messages share one voice cue.
        for(var event:events){
            String action=event.move().name().toLowerCase(Locale.ROOT);
            TableVoice voice=TableVoice.action(event.move());
            var chat=TableText.tr("message.table_action",namedSeat(room,event.wind()),TableText.tr("action."+action))
                .withStyle(net.minecraft.ChatFormatting.GOLD);
            var cue=played.add(voice)?voiceCue(l,voice):null;
            for(ServerPlayer player:nearby){
                player.sendSystemMessage(chat);
                if(cue!=null)PacketDistributor.sendToPlayer(player,cue);
            }
        }
    }
    private Wire.Cue voiceCue(ServerLevel level,TableVoice voice){
        return new Wire.Cue(worldPosition,level.dimension().location().toString(),voice.key());
    }
    private static int[] ints(List<Integer> a){return a.stream().mapToInt(Integer::intValue).toArray();}
    private static CompoundTag hint(Game.WaitHint h){
        var t=new CompoundTag();t.putBoolean("furiten",h.furiten());t.putBoolean("silentRon",h.silentRon());
        t.putIntArray("tiles",h.tiles().stream().mapToInt(w->w.tile()*8+w.remaining()).toArray());return t;
    }
    private void send(ServerLevel l,ServerPlayer p,Room r,Viewer v,boolean open,boolean saved){
        UUID id=p.getUUID();int self=r.index(id); Game g=r.game;
        CompoundTag d=new CompoundTag();d.putLong("pos",worldPosition.asLong());d.putLong("token",v.token);d.putLong("revision",r.revision);d.putBoolean("open",open);d.putBoolean("saved",saved);d.putBoolean("config",v.config);d.putIntArray("rules",settings());d.putInt("self",self);d.putBoolean("manage",manager(p));
        var readiness=readiness(l,r);
        if(v.config)d.putBoolean("exportRecord",exportRecord);
        boolean controls=!v.config&&!p.isSpectator();
        d.putBoolean("ready",controls&&readiness.seatedStart());
        d.putBoolean("maidReady",controls&&readiness.maidStart());
        d.putBoolean("clear",controls&&canClear(p,r,self));
        d.putInt("seatedCount",r.players.size());d.putBoolean("privacy",privacy);d.putBoolean("maidLoaded",MaidSupport.loaded());d.putInt("botDifficulty",difficulty().id);Pref pref=preferences(p);d.putBoolean("autoSort",pref.sort);d.putBoolean("noCalls",pref.noCalls);d.putBoolean("discardSound",pref.discardSound);d.putString("dimension",l.dimension().location().toString());
        d.putBoolean("tsumogiriColor",pref.tsumogiriColor);
        ListTag players=new ListTag();
        for(int i=0;i<rules.seats();i++){
            Member m=r.players.get(i);CompoundTag s=new CompoundTag();
            if(m==null){players.add(s);continue;}
            s.putString("name",m.human()?m.name.getString():"");
            if(m.maid())s.putString("maidName",Component.Serializer.toJson(m.name,l.registryAccess()));
            if(m.bot()){s.putInt("botSeat",i+1);s.putBoolean("debugBot",difficulty()==BotDifficulty.DEBUG);}
            s.putBoolean("online",onlineNear(l,m));
            if(g!=null){
                var seat=g.seat(i);s.putInt("points",seat.points());s.putInt("kita",seat.kita());s.putInt("riichi",seat.riichi());
                s.putBoolean("stick",seat.stick());s.putInt("riverRiichi",seat.riverRiichi());
                var river=seat.riverDiscards();int[] faces=new int[river.size()];byte[] origins=new byte[river.size()];
                for(int j=0;j<river.size();j++){
                    var discard=river.get(j);faces[j]=discard.tile();origins[j]=(byte)(discard.tsumogiri()?1:0);
                }
                s.putIntArray("river",faces);s.putByteArray("riverTsumogiri",origins);
                s.putInt("handSize",seat.handSize());s.putInt("draw",seat.drawIndex());
                if(g.result()!=null&&g.result().exhaustive()){
                    s.putBoolean("tenpai",g.result().reveals(i));
                    if(g.result().reveals(i))s.putIntArray("faces",ints(TablePresentation.laidOutHand(g,self,i,privacy)));
                }else if(self<0&&!privacy)s.putIntArray("faces",ints(TablePresentation.laidOutHand(g,self,i,privacy)));
                ListTag ms=new ListTag();var melds=seat.melds();var calls=seat.calls();
                for(int j=0;j<melds.size();j++){
                    List<TablePresentation.PlacedTile> tiles=TablePresentation.meld(melds.get(j),calls.get(j),i,rules.seats());
                    ms.add(new IntArrayTag(tiles.stream().mapToInt(t->(t.face()+1)|(t.sideways()?64:0)|(t.stacked()?128:0)).toArray()));
                }
                s.put("melds",ms);
            }
            players.add(s);
        }
        d.put("players",players);
        if(g!=null){
            d.putString("phase",g.phase().name());d.putInt("dealer",g.dealer());d.putInt("turn",g.turn());d.putInt("wind",g.wind());d.putInt("handNumber",g.handNumber());d.putInt("honba",g.honba());d.putInt("sticks",g.sticks());d.putInt("wallCount",g.liveCount());d.putInt("rinshanUsed",g.rinshanUsed());d.putInt("offered",g.offered());d.putInt("source",g.source());d.putBoolean("robbing",g.robbing());
            d.putLong("discardSequence",g.discardSequence());
            if(g.latestDiscard()!=null){
                var discard=g.latestDiscard();
                d.putInt("lastSeat",discard.seat());d.putInt("lastTile",discard.tile());d.putBoolean("lastTsumogiri",discard.tsumogiri());
            }
            if(g.result()!=null&&g.result().exhaustive())d.putBoolean("exhaustive",true);
            d.putInt("time",(int)Math.clamp(g.deadline()-l.getGameTime(),0,3600));d.putIntArray("dora",ints(g.dora()));
            if(self>=0){
                d.putIntArray("hand",ints(TablePresentation.laidOutHand(g,self,self,privacy)));d.putInt("draw",g.seat(self).drawIndex());
                List<Game.Action> actions=g.actions(self);Game.Hints h=r.hints(self,actions);
                d.put("wait",hint(h.current()));var discards=new ListTag();for(var discard:h.discards()){
                    var tag=hint(discard.waitHint());tag.putInt("index",discard.index());tag.putBoolean("riichi",discard.riichi());discards.add(tag);
                }
                d.put("discardHints",discards);
                ListTag moves=new ListTag();for(var a:actions){CompoundTag action=new CompoundTag();action.putString("kind",a.move().name());action.putInt("index",a.index());action.putIntArray("meldPreview",ints(g.meldPreview(self,a)));moves.add(action);}d.put("moves",moves);
            }
            if(g.result()!=null){var result=g.result();d.putString("result",result.outcome().name());
                ListTag scores=new ListTag();for(var score:result.wins()){
                    var row=new CompoundTag();row.putInt("seat",score.seat());row.putInt("han",score.score().han());row.putInt("fu",score.score().fu());
                    row.putInt("yakuman",score.score().yakuman());row.putString("limit",score.score().limit());
                    row.putString("payment",score.payment());
                    var yaku=new ListTag();for(var award:score.yaku()){
                        var tag=new CompoundTag();tag.putString("id",award.id());tag.putInt("value",award.value());tag.putInt("tile",award.tile());yaku.add(tag);
                    }row.put("yaku",yaku);
                    scores.add(row);
                }
                d.put("scores",scores);d.putIntArray("delta",ints(result.delta()));d.putIntArray("ura",ints(result.ura()));d.putBoolean("repeat",result.repeat());if(g.phase()==Game.Phase.FINAL)d.putIntArray("rank",ints(g.rank()));
                if(g.phase()==Game.Phase.RESULT){d.putInt("skipVoted",r.skipDeadline==g.deadline()?r.skipVotes.size():0);d.putInt("skipHuman",humanSeats(r));}}
        }
        PacketDistributor.sendToPlayer(p,new Wire.View(d));
    }
}
