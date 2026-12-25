package riichi.mahjong;

import java.util.*;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import riichi.mahjong.rules.HudPlacement;
import riichi.mahjong.rules.HudPlacement.Bounds;
import riichi.mahjong.rules.TablePresentation;
import static riichi.mahjong.ClientTableText.*;

/** A non-interactive HUD; input and camera stay with the world. */
final class TableHud {
    private static final String BAR=" §8| §r";
    private static final int BACKGROUND=0xc415211e, PAD=5, LINE=11;
    private static final int ATLAS_W=384, ATLAS_H=320, FACE_W=48, FACE_H=64, ICON_W=15, ICON_H=20, ICON_GAP=3;
    private static final net.minecraft.resources.ResourceLocation FACE_ATLAS=Mahjong.id("textures/gui/tiles.png");
    record Score(String round,List<String> rows,int[] dora){}
    /** One status readout: wrapped text lines plus the tenpai waits drawn as tile faces with counts. */
    record Status(String text,int[] waits,String note){}
    record Panel(int width,int height,boolean score,List<FormattedCharSequence> lines,Score data,int[] waits,String note,float scale){
        Bounds bounds(GuiGraphics g,HudPreferences.Layout layout){
            int w=(int)Math.ceil(width*scale),h=(int)Math.ceil(height*scale);
            return HudPlacement.place(score?layout.score():layout.status(),g.guiWidth(),g.guiHeight(),w,h,
                score?8:(g.guiWidth()-w)/2,score?8:g.guiHeight()-h-68);
        }
        void paint(GuiGraphics g,Font font,Bounds at){
            var poses=g.pose();
            poses.pushPose();poses.translate(at.x(),at.y(),0);poses.scale(scale,scale,1);
            g.fill(0,0,width,height,BACKGROUND);
            if(score){
                g.drawString(font,data.round,PAD,PAD,0xffffdfa0,false);
                int y=PAD+LINE+2;
                for(int i=0;i<data.dora.length;i++){
                    int face=data.dora[i],x=PAD+i*(ICON_W+ICON_GAP);
                    g.blit(FACE_ATLAS,x,y,ICON_W,ICON_H,(face%8)*FACE_W,(face/8)*FACE_H,FACE_W,FACE_H,ATLAS_W,ATLAS_H);
                }
                y+=data.dora.length==0?0:ICON_H+3;
                for(int i=0;i<data.rows.size();i++){
                    g.drawString(font,data.rows.get(i),PAD,y, i==0?0xffff5555:0xffffffff,false);
                    y+=LINE;
                }
            }else{
                int y=PAD;
                for(var line:lines){
                    g.drawString(font,line,(width-font.width(line))/2,y,0xfff4eedf,false);y+=LINE;
                }
                if(waits.length>0){
                    var counts=new String[waits.length];
                    int x=(width-waitRowWidth(font,waits,counts,note))/2,label=y+(ICON_H-9)/2;
                    for(int i=0;i<waits.length;i++){
                        int face=waits[i]/8;
                        g.blit(FACE_ATLAS,x,y,ICON_W,ICON_H,(face%8)*FACE_W,(face/8)*FACE_H,FACE_W,FACE_H,ATLAS_W,ATLAS_H);
                        x+=ICON_W+2;
                        g.drawString(font,counts[i],x,label,0xfff4eedf,false);
                        x+=font.width(counts[i])+ICON_GAP;
                    }
                    if(!note.isEmpty())g.drawString(font,note,x,y+(ICON_H-9)/2,0xfff4eedf,false);
                }
            }
            poses.popPose();
        }
    }
    private TableHud() {}

    /** Width of the icon row: face + count per wait, plus the trailing marker (furiten). */
    private static int waitRowWidth(Font font,int[] waits,String[] counts,String note){
        int width=0;
        for(int i=0;i<waits.length;i++){
            counts[i]=t("format.wait_count",waits[i]%8);
            width+=ICON_W+2+font.width(counts[i])+ICON_GAP;
        }
        if(note.isEmpty())width=Math.max(0,width-ICON_GAP);else width+=font.width(" "+note);
        return width;
    }
    static void render(GuiGraphics graphics,DeltaTracker tick){
        Minecraft mc=Minecraft.getInstance();
        if(mc.options.hideGui||!WorldTableClient.available(mc))return;
        var s=WorldTableClient.activeSeat(mc);
        var aimed=WorldTableClient.aim(mc);
        boolean playing=s!=null;
        if(!playing)s=WorldTableClient.watchedTable(mc,aimed);
        if(s==null)return;
        var layout=HudPreferences.get();
        var score=scorePanel(graphics,mc.font,scoreData(s.d,mc.font,graphics.guiWidth()),layout.scoreSize());
        if(score!=null)score.paint(graphics,mc.font,score.bounds(graphics,layout));
        String phase=s.d.getString("phase");
        int seconds=s.secondsLeft(mc.level.getGameTime());
        String timer=switch(phase){
            case "TURN","REPLY"->t("hud.think_timer",seconds);
            case "RESULT"->t("hud.next_timer",seconds);
            default->"";
        };
        var hit=aimed!=null&&aimed.snapshot()==s?aimed.hit():null;
        String focus=riverFocus(s.d,hit);
        Status status=playing?seatStatus(s.d,hit,s.riichi,focus)
            :new Status(!focus.isEmpty()?focus:s.d.contains("lastTile")?lastDiscard(s.d):"",new int[0],"");
        String text=status.text();
        if(!timer.isEmpty())text=text.isEmpty()?timer:timer+BAR+text;
        if(!text.isEmpty()||status.waits().length>0){
            var panel=statusPanel(graphics,mc.font,text,status.waits(),status.note(),layout.statusSize());
            panel.paint(graphics,mc.font,panel.bounds(graphics,layout));
        }
    }

    private static Score scoreData(CompoundTag state,Font font,int screenWidth){
        var players=state.getList("players",Tag.TAG_COMPOUND);
        int[] points=new int[players.size()];
        for(int i=0;i<points.length;i++)points[i]=players.getCompound(i).getInt("points");
        int dealer=state.getInt("dealer");
        var rows=TablePresentation.scoreRows(dealer,points);
        if(rows.isEmpty())return null;
        var labels=new ArrayList<String>(rows.size());
        for(var row:rows){
            var player=players.getCompound(TablePresentation.seatForWind(row.wind(),dealer,players.size()));
            String name=name(player).replace('\n',' ').replace('\r',' ').replace("§","");
            String score=t("format.points",row.points());
            String empty=t("format.hud_seat_points",TableText.namedSeat(row.wind(),Component.empty()).getString(),score);
            int limit=Math.max(8,scoreWidth(screenWidth)-font.width(empty));
            if(font.width(name)>limit)name=font.plainSubstrByWidth(name,Math.max(0,limit-font.width("…")))+"…";
            var seat=TableText.namedSeat(row.wind(),name.isBlank()?null:Component.literal(name));
            labels.add(t("format.hud_seat_points",seat.getString(),score));
        }
        return new Score(t("format.round",wind(state.getInt("wind")),state.getInt("handNumber"),state.getInt("honba")),
            labels,Arrays.stream(state.getIntArray("dora")).filter(face->face>=0&&face<=36).limit(5).toArray());
    }
    private static int scoreWidth(int screenWidth){return Math.clamp(screenWidth*2/3,108,230);}
    static Panel scorePanel(GuiGraphics g,Font font,Score data,int percent){
        if(data==null)return null;
        int width=Math.max(font.width(data.round),data.dora.length*(ICON_W+ICON_GAP)-ICON_GAP);
        for(String label:data.rows)width=Math.max(width,font.width(label));
        int height=2*PAD+LINE+2+data.rows.size()*LINE+(data.dora.length==0?0:ICON_H+3);
        return panel(g,width,height,true,List.of(),data,new int[0],"",percent);
    }
    static Panel statusPanel(GuiGraphics g,Font font,String text,int[] waits,String note,int percent){
        // The readout never wraps: one forced text line on top, the wait icon row always below it.
        // Overlong text widens the panel and HudPlacement.panelScale shrinks it to fit instead.
        var line=Component.literal(text).getVisualOrderText();
        int width=Math.max(font.width(line),waitRowWidth(font,waits,new String[waits.length],note));
        int height=LINE+2*PAD+(waits.length==0?0:ICON_H+2);
        return panel(g,width,height,false,List.of(line),null,waits,note,percent);
    }
    private static Panel panel(GuiGraphics g,int w,int h,boolean score,List<FormattedCharSequence> lines,Score data,int[] waits,String note,int percent){
        float scale=HudPlacement.panelScale(percent,g.guiWidth(),g.guiHeight(),w,h);
        return new Panel(w,h,score,lines,data,waits,note,scale);
    }

    private static String playerWind(int seat,int dealer,int n){return t("format.seat",seatWind(seat,dealer,n));}
    private static String discardTile(int face,boolean tsumogiri){
        return t("format.discard_origin",tile(face),t(tsumogiri?"hud.discard_drawn":"hud.discard_from_hand"));
    }
    private static String discard(CompoundTag d,int seat,String tileText){
        int n=d.getList("players",Tag.TAG_COMPOUND).size();
        return t("format.last_discard",playerWind(seat,d.getInt("dealer"),n),tileText);
    }
    private static String lastDiscard(CompoundTag d){
        if(!d.contains("lastTile"))return t("hud.no_discard");
        int face=d.getInt("lastTile");
        return discard(d,d.getInt("lastSeat"),d.contains("lastTsumogiri",Tag.TAG_BYTE)?discardTile(face,d.getBoolean("lastTsumogiri")):tile(face));
    }
    private static String riverFocus(CompoundTag d,TableScene.Hit hit){
        if(hit==null||hit.river()==null)return "";
        return discard(d,hit.river().seat(),discardTile(hit.face(),hit.river().tsumogiri()));
    }
    private static Status seatStatus(CompoundTag d,TableScene.Hit hit,boolean selectingRiichi,String riverFocus){
        var players=d.getList("players",Tag.TAG_COMPOUND);int n=players.size(),self=d.getInt("self"),dealer=d.getInt("dealer");
        if(n==0||self<0||self>=n)return new Status("",new int[0],"");
        var seat=players.getCompound(self);
        var base=playerWind(self,dealer,n)+BAR+t("format.points",seat.getInt("points"))+BAR+lastDiscard(d);
        String phase=d.getString("phase");
        if(phase.equals("RESULT")){
            // Hand finished: the readout collapses to just the skip vote; render() prefixes the countdown.
            int need=d.getInt("skipHuman");
            return new Status(need>1?t("hud.skip",d.getInt("skipVoted"),need):"",new int[0],"");
        }
        if(phase.equals("FINAL")){
            String done=d.getBoolean("exhaustive")?(seat.getBoolean("tenpai")?t("result.tenpai_reveal"):t("result.noten_hidden")):outcome(d);
            return new Status(base+BAR+done,new int[0],"");
        }
        int focused=hit==null?-1:hit.face();
        String aimed=!riverFocus.isEmpty()?riverFocus:focused<0?"—":tile(focused);
        String status=t("hud.noten");
        CompoundTag waits=d.getCompound("wait");
        CompoundTag preview=null;
        if(hit!=null&&hit.hand()>=0)for(var tag:d.getList("discardHints",Tag.TAG_COMPOUND)){
            if(tag instanceof CompoundTag option&&option.getInt("index")==hit.hand()){preview=option;break;}
        }
        boolean riichi=seat.getInt("riichi")>0;
        if(preview!=null){
            waits=preview;
            if(selectingRiichi&&!preview.getBoolean("riichi")){status=t("hud.cannot_riichi");waits=new CompoundTag();}
            else if(waits.getIntArray("tiles").length==0)status=t("hud.discard_noten");
            else if(riichi)status=t("hud.riichi_tsumogiri");
            else if(selectingRiichi)status=t("hud.discard_riichi");
            else status=t("hud.discard_tenpai")+(waits.getBoolean("silentRon")?t("hud.dama_suffix"):"")+(preview.getBoolean("riichi")?t("hud.riichi_suffix"):"");
        }else if(waits.getIntArray("tiles").length>0){
            status=riichi?t("action.riichi"):waits.getBoolean("silentRon")?t("hud.dama"):t("hud.tenpai");
        }else if(phase.equals("TURN")&&d.getInt("turn")==self){
            status=hit!=null&&hit.hand()>=0?t("hud.cannot_discard"):t("hud.choose_discard");
        }
        int[] tiles=waits.getIntArray("tiles");
        String note=tiles.length>0&&waits.getBoolean("furiten")?" §c"+t("hud.furiten"):"";
        return new Status(base+BAR+aimed+BAR+status,tiles,note);
    }
}
