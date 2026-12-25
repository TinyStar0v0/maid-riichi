package riichi.mahjong;
import java.util.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.*;
import static riichi.mahjong.ClientTableText.t;
import static riichi.mahjong.TableText.tr;
import net.neoforged.neoforge.network.PacketDistributor;
import riichi.mahjong.rules.BotDifficulty;

final class TableScreen extends Screen {
    private static final int W=472,H=302,WHITE=0xfff7eedc,PALE=0xffb6cfbf,GOLD=0xffe4c17c,INK=0xff0f1f1b,BRONZE=0xff7d6444,FELT=0xff163a30;
    private static final String[] MATCH={"rules.east_only","rules.hanchan","rules.full_match"};
    private record Hit(int x,int y,int w,int h,Runnable click){boolean inside(double a,double b){return a>=x&&a<x+w&&b>=y&&b<y+h;}}
    private final ArrayList<Hit> hits=new ArrayList<>();
    private CompoundTag state;
    private int[] edit;
    private boolean remoteClose;
    private int flags;
    private BotDifficulty difficulty;
    private String notice="";
    private float scale=1,left,top;
    private double mx,my;
    TableScreen(CompoundTag d){super(tr("rules.title"));update(d);}
    long token(){return state.getLong("token");}
    void update(CompoundTag d){
        if(state!=null&&state.getLong("revision")!=d.getLong("revision"))hits.clear();
        state=d;
        if(edit==null||d.getBoolean("saved")){
            edit=d.getIntArray("rules");difficulty=BotDifficulty.fromId(d.getInt("botDifficulty"));
            flags=(d.getBoolean("privacy")?1:0)|(difficulty==BotDifficulty.DEBUG?2:0);
            if(d.getBoolean("exportRecord"))flags|=Wire.EXPORT_RECORD_FLAG;
        }
        if(d.getBoolean("saved"))notice="rules.saved";
    }
    void serverClose(){remoteClose=true;onClose();}
    @Override public boolean isPauseScreen(){return false;}
    @Override protected void renderBlurredBackground(float partialTick){
        // Dim the world with the existing overlay, without applying the vanilla blur.
    }
    @Override public void removed(){if(!remoteClose&&minecraft!=null&&minecraft.getConnection()!=null)request(Wire.CLOSE,0);super.removed();}
    private void request(int op,int arg){int[] r=edit;PacketDistributor.sendToServer(new Wire.Request(BlockPos.of(state.getLong("pos")),token(),state.getLong("revision"),op,arg,r[0],r[1],r[2],r[3],r[4],r[5],flags|(difficulty.id<<2)));}
    private static void panel(GuiGraphics g,int x,int y,int w,int h,int fill,int border){g.fill(x,y,x+w,y+h,border);g.fill(x+1,y+1,x+w-1,y+h-1,fill);}
    private void text(GuiGraphics g,String a,int x,int y,int color){g.drawString(font,a,x,y,color,false);}
    private void center(GuiGraphics g,String a,int x,int y,int color){text(g,a,x-font.width(a)/2,y,color);}
    private void button(GuiGraphics g,String label,int x,int y,int w,int h,boolean active,Runnable click){
        Hit b=new Hit(x,y,w,h,click);boolean hot=active&&b.inside(mx,my);if(active)hits.add(b);
        panel(g,x,y,w,h,!active?0xff253630:hot?0xff397458:0xff24513f,active?hot?GOLD:0xff618069:0xff49574e);
        center(g,font.plainSubstrByWidth(label,w-6),x+w/2,y+(h-8)/2,active?WHITE:0xff839489);
    }
    @Override public void render(GuiGraphics g,int mouseX,int mouseY,float partial){
        scale=Math.min((width-8f)/W,(height-8f)/H);left=(width-W*scale)/2;top=(height-H*scale)/2;
        mx=(mouseX-left)/scale;my=(mouseY-top)/scale;
        hits.clear();g.fill(0,0,width,height,0xb40b1612);var pose=g.pose();pose.pushPose();pose.translate(left,top,0);pose.scale(scale,scale,1);
        g.fill(3,5,W+3,H+5,0xff091611);panel(g,0,0,W,H,INK,BRONZE);panel(g,5,5,W-10,H-10,FELT,0xff315f4e);g.fill(6,6,W-6,30,INK);
        text(g,t("rules.title"),14,14,GOLD);button(g,t("rules.close"),W-58,9,44,16,true,this::onClose);
        config(g);pose.popPose();
    }
    private void config(GuiGraphics g){
        String[] k={"rules.players","rules.match","rules.reds","rules.minimum","rules.points","rules.timer","rules.privacy", state.getBoolean("maidLoaded")?"rules.practice":"rules.bot_difficulty","rules.export_record"};
        String[] v={t(edit[0]==3?"mode.sanma":"mode.yonma"),t(MATCH[edit[1]]),t("rules.tile_count",edit[2]),t("rules.han",edit[3]),t("format.points",edit[4]),t("rules.seconds",edit[5]),t((flags&1)!=0?"rules.privacy_on":"rules.privacy_off"),state.getBoolean("maidLoaded")?t((flags&2)!=0?"rules.practice_on":"rules.practice_off"):t("difficulty."+difficulty.key),
            t(edit[0]!=4?"rules.export_yonma_only":((flags&Wire.EXPORT_RECORD_FLAG)!=0?"common.on":"common.off"))};
        for(int i=0;i<k.length;i++){
            int y=35+24*i,n=i;panel(g,15,y,W-30,22,0xff204a3a,0xff315f4e);text(g,t(k[i]),25,y+7,PALE);
            boolean enabled=i!=8||edit[0]==4;
            button(g,"−",232,y+2,28,18,enabled,()->change(n,-1));center(g,v[i],330,y+7,WHITE);button(g,"+",400,y+2,28,18,enabled,()->change(n,1));
        }
        text(g,t("rules.shift_hint"),16,255,PALE);
        text(g,t(notice.isEmpty()?"rules.timer_hint":notice),16,274,notice.isEmpty()?PALE:GOLD);
        button(g,t("rules.save"),360,266,96,22,true,()->request(Wire.SAVE,0));
    }
    private void change(int i,int delta){
        notice="";switch(i){
            case 0 -> {
                edit[0]=edit[0]==3?4:3;edit[2]=edit[0]-1;edit[4]=edit[0]==3?35000:25000;
                if(edit[0]==3)flags&=~Wire.EXPORT_RECORD_FLAG;
            }
            case 1->edit[1]=Math.floorMod(edit[1]+delta,3);
            case 2->edit[2]=Math.clamp(edit[2]+delta,0,edit[0]-1);
            case 3->edit[3]=Math.clamp(edit[3]+delta,1,4);
            case 4->edit[4]=Math.clamp(edit[4]+delta*(hasShiftDown()?1000:100),1000,100000);
            case 5->edit[5]=Math.clamp(edit[5]+delta*(hasShiftDown()?5:1),5,180);
            case 6->flags^=1;
            case 7->{if(state.getBoolean("maidLoaded"))flags^=2;else difficulty=difficulty.shift(delta);}
            case 8->{if(edit[0]==4)flags^=Wire.EXPORT_RECORD_FLAG;}
        }
    }
    @Override public boolean mouseClicked(double mouseX,double mouseY,int button){
        if(button==0)for(int i=hits.size()-1;i>=0;i--){Hit b=hits.get(i);if(b.inside((mouseX-left)/scale,(mouseY-top)/scale)){b.click.run();return true;}}
        return super.mouseClicked(mouseX,mouseY,button);
    }
}
