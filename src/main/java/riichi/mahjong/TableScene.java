package riichi.mahjong;

import java.util.*;
import net.minecraft.nbt.*;
import net.minecraft.client.Minecraft;
import static riichi.mahjong.ClientTableText.*;
import riichi.mahjong.rules.SeatLayout;
import riichi.mahjong.rules.BotDifficulty;
import riichi.mahjong.rules.TablePresentation;
import riichi.mahjong.rules.TableLobby;
import static riichi.mahjong.rules.BoardGeometry.*;

/** Turns a sanitized table snapshot into visible geometry. No client rule simulation. */
final class TableScene {
    record Plate(int side,V at,String label,int color,double scale,double maxWidth,int background,boolean upright) {}
    record Button(Box box,String label,int op,int arg,boolean alert) {}
    record RiverTile(int seat,boolean tsumogiri) {}
    private record Control(String label,int op,int arg,boolean alert,boolean upright,int[] faces) {
        Control(String label,int op,int arg,boolean alert){this(label,op,arg,alert,false,new int[0]);}
    }
    static final int FELT=38,WOOD=39,METAL=40,GREEN=41,WHITE=42,RED=43,DARK=44;
    final List<Box> boxes=new ArrayList<>();
    final List<Plate> plates=new ArrayList<>();
    final Map<Box,Button> buttonHits=new IdentityHashMap<>();
    final Set<Box> alerts=new HashSet<>();
    final Set<Box> tintedDiscards=Collections.newSetFromMap(new IdentityHashMap<>());
    // Own hand tiles that cannot be discarded to declare riichi while the riichi picker is armed.
    final Set<Box> dimmed=Collections.newSetFromMap(new IdentityHashMap<>());
    private final Map<Box,RiverTile> riverTiles=new IdentityHashMap<>();
    TableScene(CompoundTag state,int facing,boolean menu,boolean riichiArmed){
        int self=state.getInt("self"),dealer=state.getInt("dealer"),n=state.getIntArray("rules")[0];
        String phase=state.getString("phase");var players=state.getList("players",Tag.TAG_COMPOUND);
        if(phase.isEmpty()){
            int occupied=state.getInt("seatedCount");
            for(int i=0;i<n;i++){
                int side=side(i,n);
                label(side,0,.008,1.09,players.getCompound(i).contains("name")?name(players.getCompound(i)):t("lobby.empty",direction(side)),0xffecd8a4,.010);
            }
            String title=t(n==3?"lobby.sanma":"lobby.yonma");
            if(BotDifficulty.fromId(state.getInt("botDifficulty"))==BotDifficulty.DEBUG)title=t("lobby.debug",title);
            label(facing,0,.011,.44,title,0xffffe3ac,.012);
            label(facing,0,.010,.60,t("lobby.seated",occupied,n),0xffe8e1ce,.010);
            boolean playableSide=SeatLayout.hasSide(facing,n);
            var start=new TableLobby.Readiness(state.getBoolean("ready"),state.getBoolean("maidReady")).start(self>=0,facing);
            label(facing,0,.010,.72,self>=0?t("lobby.go_to_side",direction(side(self,n))):t(playableSide?"lobby.right_click":state.getBoolean("maidLoaded")?"lobby.north_view":"lobby.north_spectator"),0xffd1ead4,.008);
            if(menu)settings(state,facing);
            else {
                if(self>=0||playableSide&&occupied<n)button(facing,-.25,.052,1.20,t(self>=0?"lobby.leave":"lobby.join"),self>=0?Wire.LEAVE:Wire.JOIN,0,false);
                if(start==TableLobby.Start.NORTH_VIEWER)button(facing,0,.052,1.20,t("lobby.start_maid"),Wire.START,0,true);
                else if(start==TableLobby.Start.SEATED)button(facing,.25,.052,1.20,t("lobby.start"),Wire.START,0,true);
                else if(self>=0)label(facing,.25,.014,1.20,t("lobby.waiting"),0xffc6d7cb,.008);
            }
            return;
        }
        box(0,.004,0,.513,.033,.513,0,METAL);
        box(0,.037,0,.485,.006,.485,0,DARK);
        // Hand indices whose discard can declare riichi (used to grey the rest while armed).
        Set<Integer> riichiable=new HashSet<>();
        if(riichiArmed&&self>=0)for(var tag:state.getList("discardHints",Tag.TAG_COMPOUND))
            if(tag instanceof CompoundTag c&&c.getBoolean("riichi"))riichiable.add(c.getInt("index"));
        var dora=Arrays.stream(state.getIntArray("dora")).boxed().toList();
        for(var tile:TablePresentation.wall(n,state.getInt("wallCount"),state.getInt("rinshanUsed"),dora)){
            Box piece=wall(tile.slot(),n,dealer,tile.face());
            if(tile.dead()){
                var at=piece.at();
                if(tile.slot()%2==0)boxes.add(new Box(new V(at.x(),.001,at.z()),W,L*.05,L+.021,piece.rotation(),METAL,false,-1));
                piece=new Box(at.plus(new V(0,.004,0)),piece.w(),piece.h(),piece.l(),piece.rotation(),piece.face(),false,-1);
            }
            boxes.add(piece);
        }
        for(int i=0;i<players.size();i++){
            CompoundTag p=players.getCompound(i);int side=side(i,n);
            if(p.getBoolean("stick")){
                box(0,.002,.279,.226,.017,.025,side,WHITE);
                box(0,.02,.279,.032,.003,.021,side,RED);
            }
            var river=p.getIntArray("river");var origins=p.getByteArray("riverTsumogiri");
            int reach=state.getInt("source")==i&&!state.getBoolean("robbing")?river.length-1:-1;
            for(int k=0;k<river.length;k++){
                int riichi=p.getInt("riverRiichi");
                Box piece=river(k,river.length,reach,riichi,side,river[k]);
                if(k==reach){
                    V at=piece.at();boxes.add(new Box(new V(at.x(),RIVER_Y,at.z()),piece.w()+.007,RIVER_MARKER_HEIGHT,piece.l()+.007,piece.rotation(),RED,false,-1));
                }
                boxes.add(piece);
                if(k<origins.length){
                    boolean tsumogiri=origins[k]==1;
                    riverTiles.put(piece,new RiverTile(i,tsumogiri));
                    if(tsumogiri&&state.getBoolean("tsumogiriColor"))tintedDiscards.add(piece);
                }
            }
            if(state.getInt("source")==i&&state.getBoolean("robbing"))boxes.add(tile(.39,0,.80,side,state.getInt("offered"),false,true,-1));
            boolean exhaustive=state.getBoolean("exhaustive");
            int[] hand=exhaustive?p.getIntArray("faces"):i==self?state.getIntArray("hand"):p.getIntArray("faces");
            int drawn=p.getInt("draw");
            for(int j=0;j<p.getInt("handSize");j++){
                Box handTile=hand(side,j,drawn==j,j<hand.length?hand[j]:-1,i==self&&!exhaustive,exhaustive||self<0&&hand.length>0);
                if(i==self&&riichiArmed&&!riichiable.contains(j))dimmed.add(handTile);
                boxes.add(handTile);
            }
            if(exhaustive)label(side,-.54,.013,1.374-EDGE_INSET,t(p.getBoolean("tenpai")?"result.tenpai_reveal":"result.noten_hidden"),p.getBoolean("tenpai")?0xffffdf96:0xffbac8be,.0082);
            double right=MELD_RIGHT;var melds=p.getList("melds",Tag.TAG_INT_ARRAY);
            for(int j=0;j<melds.size();j++)if(melds.get(j) instanceof IntArrayTag meld){
                int[] metadata=meld.getAsIntArray();
                for(int k=metadata.length-1;k>=0;k--){
                    int visual=metadata[k];boolean sideways=(visual&64)!=0,stacked=(visual&128)!=0;
                    if(stacked)continue;double width=meldWidth(sideways);
                    int face=(visual&63)-1;
                    boxes.add(meldTile(right,side,face,sideways,false));
                    if(k+1<metadata.length&&(metadata[k+1]&128)!=0)boxes.add(meldTile(right,side,(metadata[k+1]&63)-1,true,true));
                    right-=width+MELD_GAP;
                }
                right-=MELD_GROUP_GAP;
            }
            for(int j=0;j<p.getInt("kita");j++)boxes.add(tile(1.139-j*WALL_STEP,0,.764,side,30,false,false,-1));
        }
        limitedLabel(facing,0,.052,.027,t("format.round",wind(state.getInt("wind")),state.getInt("handNumber"),state.getInt("honba")),0xffffdfa0,.007,.47);
        limitedLabel(facing,0,.052,.093,t("format.wall",state.getInt("wallCount"),state.getInt("sticks")),0xffb8d9c8,.0052,.47);
        boolean ended=phase.equals("RESULT")||phase.equals("FINAL");
        if(ended){
            int[] delta=state.getIntArray("delta"),rank=state.getIntArray("rank"),ura=state.getIntArray("ura");
            var scores=state.getList("scores",Tag.TAG_COMPOUND);
            box(0,.149,RESULT_BOARD_Z,2.30,1.10,RESULT_BOARD_DEPTH,facing,DARK);
            resultText(facing,-.425,state.getBoolean("repeat")?t("result.repeat",outcome(state)):outcome(state),0xffffd992,.014);
            for(int j=0;j<players.size();j++){
                int i=rank.length==players.size()?rank[j]:j;
                resultText(facing,-.282+.091*j,(rank.length>0?(j+1)+". ":"")+t("format.result_seat",seatWind(i,dealer,n),name(players.getCompound(i)),players.getCompound(i).getInt("points"),(delta[i]>=0?"+":"")+delta[i]),0xffe6eddd,.0084);
            }
            double next=.125, bottom=ura.length>0?.925:1.020;
            if(!scores.isEmpty()){
                var rows=new ArrayList<List<String>>();int lineCount=0;
                for(int i=0;i<scores.size();i++){
                    List<String> lines=wrapYaku(scores.getCompound(i).getList("yaku",Tag.TAG_COMPOUND));
                    rows.add(lines);lineCount+=lines.size();
                }
                double band=.158,gap=Math.min(.107,(bottom-next-scores.size()*band)/Math.max(1,lineCount));
                for(int i=0;i<scores.size();i++){
                    var score=scores.getCompound(i);
                    resultText(facing,next,t("format.win",seatWind(score.getInt("seat"),dealer,n),win(score),score.getString("payment")),0xffffdc91,.019);
                    next+=.113;
                    for(String line:rows.get(i)){
                        resultText(facing,next,line,0xffe2e9dc,Math.min(.0096,gap/10));next+=gap;
                    }
                    next+=.045;
                }
            }else if(state.getBoolean("exhaustive")){
                for(int i=0;i<players.size();i++)if(players.getCompound(i).getBoolean("tenpai")){
                    resultText(facing,next,t("result.ready_seat",seatWind(i,dealer,n)),0xffe2e9dc,.0096);next+=.102;
                }
            }
            if(ura.length>0){
                plates.add(new Plate(facing,rot(new V(-.39,.232,.204),facing),t("yaku.ura_dora"),0xffe6d2a6,.009,.46,0,true));
                for(int i=0;i<ura.length;i++)boxes.add(tile(-.085+.105*i,.166,.253,facing,ura[i],true,false,-1));
            }
            if(phase.equals("RESULT")&&self>=0)controls(facing,List.of(new Control(t("action.next"),Wire.PLAY,0,true)));
            if(phase.equals("FINAL")&&state.getBoolean("clear"))controls(facing,List.of(new Control(t("lobby.clear"),Wire.RESET,0,true)));
            return;
        }
        // Incoming calls retain the rail even if the personal menu was left open.
        var actions=new ArrayList<Control>();
        if(self>=0){
            var moves=state.getList("moves",Tag.TAG_COMPOUND);boolean hasRiichi=false;
            for(int i=0;i<moves.size();i++){
                var move=moves.getCompound(i);String kind=move.getString("kind");
                if(kind.equals("DISCARD"))continue;
                if(kind.equals("RIICHI")){hasRiichi=true;continue;}
                boolean upright=phase.equals("REPLY")||switch(kind){case "CHI","PON","OPEN_KAN","CLOSED_KAN","ADD_KAN","RON","TSUMO"->true;default->false;};
                actions.add(new Control(action(kind),Wire.PLAY,i,!kind.equals("PASS"),upright,move.getIntArray("meldPreview")));
            }
            if(hasRiichi)actions.add(new Control(t(riichiArmed?"action.cancel_riichi":"action.choose_riichi"),Wire.ARM,0,true));
        }
        boolean hasCall=actions.stream().anyMatch(Control::upright);
        if(!menu||hasCall)controls(facing,actions);
        if(menu)settings(state,facing);
    }
    private static List<String> wrapYaku(ListTag yaku){
        var lines=new ArrayList<String>();String line="";
        var font=Minecraft.getInstance().font;
        for(int i=0;i<yaku.size();i++){
            String name=award(yaku.getCompound(i));
            String joined=line.isEmpty()?name:t("format.list",line,name);
            if(!line.isEmpty()&&font.width(joined)>215){lines.add(line);line=name;}
            else line=joined;
        }
        if(!line.isEmpty())lines.add(line);
        return lines;
    }
    private void resultText(int side,double row,String text,int color,double scale){
        double y=1.146-(row+.425)*.66;
        plates.add(new Plate(side,rot(new V(0,y,RESULT_BOARD_Z+RESULT_BOARD_DEPTH/2+.005),side),text,color,scale*.76,2.16,0,true));
    }
    private void settings(CompoundTag s,int side){
        var settings=new ArrayList<>(List.of(
            new Control(t("pref.auto_sort",t(s.getBoolean("autoSort")?"common.on":"common.off")),Wire.PREF,0,false),
            new Control(t("pref.no_calls",t(s.getBoolean("noCalls")?"common.on":"common.off")),Wire.PREF,1,false),
            new Control(t("pref.discard_sound",t(s.getBoolean("discardSound")?"common.on":"common.off")),Wire.PREF,Wire.DISCARD_SOUND_PREF,false),
            new Control(t("pref.tsumogiri_color",t(s.getBoolean("tsumogiriColor")?"common.on":"common.off")),Wire.PREF,Wire.TSUMOGIRI_COLOR_PREF,false)));
        for(int i=0;i<settings.size();i++){
            Control c=settings.get(i);addButton(side,menuControl(side,i,settings.size()),c.label,c.op,c.arg,c.alert,false);
        }
    }
    private void controls(int side,List<Control> list){
        for(int i=0;i<list.size();i++){
            Control c=list.get(i);
            Box b=c.upright?uprightControl(side,i,list.size(),c.alert):actionControl(side,i,list.size(),c.alert);
            if(c.faces.length==0)addButton(side,b,c.label,c.op,c.arg,c.alert,c.upright);
            else addMeldButton(side,b,c);
        }
    }
    private void label(int side,double x,double y,double z,String text,int color,double scale){limitedLabel(side,x,y,z,text,color,scale,2.15);}
    private void limitedLabel(int side,double x,double y,double z,String text,int color,double scale,double width){plates.add(new Plate(side,rot(new V(x,y,z),side),text,color,scale,width,0,false));}
    private void button(int side,double x,double y,double z,String label,int op,int arg,boolean alert){
        addButton(side,new Box(rot(new V(x,y,z),side),.443,.034,.153,side,alert?RED:METAL,false,-1),label,op,arg,alert,false);
    }
    private Button registerButton(Box b,String label,int op,int arg,boolean alert){
        var button=new Button(b,label,op,arg,alert);
        buttonHits.put(b,button);boxes.add(b);if(alert)alerts.add(b);
        return button;
    }
    private void addMeldButton(int side,Box b,Control c){
        Button button=registerButton(b,c.label,c.op,c.arg,c.alert);
        V labelAt=b.at().plus(rot(new V(0,b.h()-.026,b.l()/2+.004),side));
        plates.add(new Plate(side,labelAt,c.label,0xffffe4b2,.0065,b.w()-.025,0,true));
        for(int i=0;i<c.faces.length;i++){
            Box icon=callTileIcon(b,i,c.faces.length,c.faces[i]);
            buttonHits.put(icon,button);boxes.add(icon);
        }
    }
    private void addButton(int side,Box b,String label,int op,int arg,boolean alert,boolean upright){
        registerButton(b,label,op,arg,alert);
        V offset=upright?rot(new V(0,b.h()/2,b.l()/2+.004),side):new V(0,b.h()+.004,0);
        plates.add(new Plate(side,b.at().plus(offset),label,alert?0xffffe4b2:0xffeff9e9,upright?.010:.0068,b.w()-.026,0,upright));
    }
    record Hit(int hand,Button button,int face,double distance,RiverTile river) {}
    Hit pick(V origin,V ray,double reach){
        Box nearest=null;double best=reach+1e-5;
        for(Box box:boxes){double t=box.hit(origin,ray);if(t<best){nearest=box;best=t;}}
        if(nearest==null)return null;
        Button button=buttonHits.get(nearest);
        if(button!=null)return new Hit(-1,button,-1,best,null);
        int face=nearest.face()>=0&&nearest.face()<38?nearest.face():-1;
        return face<0&&nearest.hand()<0?null:new Hit(nearest.hand(),null,face,best,riverTiles.get(nearest));
    }

    private void box(double x,double y,double z,double w,double h,double l,int side,int material){
        boxes.add(new Box(rot(new V(x,y,z),side),w,h,l,side,material,false,-1));
    }
}
